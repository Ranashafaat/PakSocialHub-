package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.Comment
import com.example.model.LikeRecord
import com.example.model.Post
import com.example.model.Reel
import com.example.model.Story
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class FeedRepository(private val db: FirebaseFirestore) {

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    fun observePublicPosts(limitCount: Long = 30L): Flow<List<Post>> =
        db.collection("posts")
            .whereEqualTo("visibility", "PUBLIC")
            .limit(limitCount)
            .snapshots()
            .map { snap ->
                snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (Firebase.auth.currentUser != null) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                }
                throw error
            }

    fun observeUserPosts(authorId: String, viewerId: String): Flow<List<Post>> {
        val baseQuery = db.collection("posts").whereEqualTo("authorId", authorId)
        val scopedQuery = if (authorId == viewerId) {
            baseQuery
        } else {
            baseQuery.whereEqualTo("visibility", "PUBLIC")
        }
        return scopedQuery
            .snapshots()
            .map { snap ->
                snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
    }

    fun observeUserLikes(userId: String): Flow<Map<String, String>> =
        db.collection("likes")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(LikeRecord::class.java).associate { it.targetId to it.reaction }
            }

    fun observeComments(targetType: String, targetId: String): Flow<List<Comment>> =
        db.collection("comments")
            .whereEqualTo("targetType", targetType)
            .whereEqualTo("targetId", targetId)
            .snapshots()
            .map { snap ->
                snap.toObjects(Comment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }

    fun observeActiveStories(): Flow<List<Story>> =
        db.collection("stories")
            .whereEqualTo("visibility", "PUBLIC")
            .limit(40L)
            .snapshots()
            .map { snap ->
                val now = Timestamp.now()
                snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { story ->
                        val exp = story.expiresAt
                        exp == null || exp > now
                    }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

    fun observeReels(limitCount: Long = 30L): Flow<List<Reel>> =
        db.collection("reels")
            .whereEqualTo("visibility", "PUBLIC")
            .limit(limitCount)
            .snapshots()
            .map { snap ->
                snap.toObjects(Reel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

    suspend fun createPost(
        author: UserProfile,
        text: String,
        mediaType: String,
        mediaUrl: String,
        imageBase64: String,
        hashtags: List<String>,
        visibility: String,
        groupId: String = ""
    ): Result<Unit> = try {
        val uid = requireUserId()
        val postRef = db.collection("posts").document()
        val cleanTags = hashtags.map { it.trim().removePrefix("#").take(30) }
            .filter { it.isNotBlank() }.distinct().take(10)

        val payload = mapOf(
            "authorId" to uid,
            "authorName" to author.displayName.take(60),
            "authorUsername" to author.username.take(30),
            "authorAvatar" to (author.avatarBase64.ifBlank { author.avatarUrl }).take(350000),
            "text" to text.trim().take(3000),
            "mediaType" to mediaType,
            "mediaUrl" to mediaUrl.trim().take(1000),
            "imageBase64" to imageBase64.take(350000),
            "hashtags" to cleanTags,
            "visibility" to visibility,
            "groupId" to groupId.take(128),
            "likesCount" to 0L,
            "commentsCount" to 0L,
            "sharesCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val batch = db.batch()
        batch.set(postRef, payload)
        batch.update(
            db.collection("users").document(uid),
            mapOf(
                "postsCount" to author.postsCount + 1L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "posts")
        Result.failure(e)
    }

    suspend fun deletePost(post: Post): Result<Unit> = try {
        val uid = requireUserId()
        check(post.authorId == uid) { "Only the author can delete this post." }
        db.collection("posts").document(post.id).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "posts/${post.id}")
        Result.failure(e)
    }

    suspend fun toggleLikePost(
        post: Post,
        currentUser: UserProfile,
        existingReaction: String?,
        newReaction: String = "LIKE"
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val likeId = "${post.id}_${uid}"
        val likeRef = db.collection("likes").document(likeId)
        val postRef = db.collection("posts").document(post.id)
        return try {
            val batch = db.batch()
            if (existingReaction != null && existingReaction == newReaction) {
                batch.delete(likeRef)
                batch.update(postRef, mapOf("likesCount" to (post.likesCount - 1L).coerceAtLeast(0L)))
            } else if (existingReaction != null) {
                batch.update(likeRef, mapOf("reaction" to newReaction))
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "targetId" to post.id,
                        "targetType" to "POST",
                        "userId" to uid,
                        "reaction" to newReaction,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(postRef, mapOf("likesCount" to post.likesCount + 1L))
                if (post.authorId != uid) {
                    val notifRef = db.collection("notifications").document()
                    batch.set(
                        notifRef,
                        mapOf(
                            "recipientId" to post.authorId,
                            "actorId" to uid,
                            "actorName" to currentUser.displayName,
                            "actorAvatar" to (currentUser.avatarBase64.ifBlank { currentUser.avatarUrl }),
                            "type" to "LIKE",
                            "targetId" to post.id,
                            "message" to "${currentUser.displayName} reacted to your post",
                            "seen" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "likes/$likeId")
            Result.failure(e)
        }
    }

    suspend fun addComment(
        targetType: String,
        targetId: String,
        targetAuthorId: String,
        currentCommentsCount: Long,
        currentUser: UserProfile,
        text: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanText = text.trim().take(1000)
        require(cleanText.isNotEmpty()) { "Comment cannot be empty." }
        val commentRef = db.collection("comments").document()
        val parentCollection = if (targetType == "REEL") "reels" else "posts"
        val parentRef = db.collection(parentCollection).document(targetId)

        val batch = db.batch()
        batch.set(
            commentRef,
            mapOf(
                "targetId" to targetId,
                "targetType" to targetType,
                "authorId" to uid,
                "authorName" to currentUser.displayName.take(60),
                "authorAvatar" to (currentUser.avatarBase64.ifBlank { currentUser.avatarUrl }).take(350000),
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(parentRef, mapOf("commentsCount" to currentCommentsCount + 1L))
        if (targetAuthorId != uid) {
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                mapOf(
                    "recipientId" to targetAuthorId,
                    "actorId" to uid,
                    "actorName" to currentUser.displayName,
                    "actorAvatar" to (currentUser.avatarBase64.ifBlank { currentUser.avatarUrl }),
                    "type" to "COMMENT",
                    "targetId" to targetId,
                    "message" to "${currentUser.displayName} commented: ${cleanText.take(60)}",
                    "seen" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "comments")
        Result.failure(e)
    }

    suspend fun incrementPostShare(post: Post): Result<Unit> = try {
        requireUserId()
        db.collection("posts").document(post.id)
            .update(mapOf("sharesCount" to post.sharesCount + 1L))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "posts/${post.id}")
        Result.failure(e)
    }

    suspend fun createStory(
        author: UserProfile,
        mediaType: String,
        mediaUrl: String,
        imageBase64: String,
        caption: String,
        backgroundHex: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
        db.collection("stories").document().set(
            mapOf(
                "authorId" to uid,
                "authorName" to author.displayName.take(60),
                "authorAvatar" to (author.avatarBase64.ifBlank { author.avatarUrl }).take(350000),
                "mediaType" to mediaType,
                "mediaUrl" to mediaUrl.take(1000),
                "imageBase64" to imageBase64.take(350000),
                "caption" to caption.trim().take(500),
                "backgroundHex" to backgroundHex.take(16),
                "visibility" to "PUBLIC",
                "viewerIds" to emptyList<String>(),
                "reactionsCount" to 0L,
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "stories")
        Result.failure(e)
    }

    suspend fun markStoryViewed(story: Story): Result<Unit> = try {
        val uid = requireUserId()
        if (uid !in story.viewerIds && story.viewerIds.size < 200) {
            db.collection("stories").document(story.id)
                .update(mapOf("viewerIds" to FieldValue.arrayUnion(uid)))
                .await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "stories/${story.id}")
        Result.failure(e)
    }

    suspend fun reactToStory(story: Story, currentUser: UserProfile, reaction: String): Result<Unit> = try {
        val uid = requireUserId()
        val likeId = "${story.id}_${uid}"
        val batch = db.batch()
        batch.set(
            db.collection("likes").document(likeId),
            mapOf(
                "targetId" to story.id,
                "targetType" to "STORY",
                "userId" to uid,
                "reaction" to reaction,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            db.collection("stories").document(story.id),
            mapOf("reactionsCount" to story.reactionsCount + 1L)
        )
        if (story.authorId != uid) {
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to story.authorId,
                    "actorId" to uid,
                    "actorName" to currentUser.displayName,
                    "actorAvatar" to (currentUser.avatarBase64.ifBlank { currentUser.avatarUrl }),
                    "type" to "STORY_REACTION",
                    "targetId" to story.id,
                    "message" to "${currentUser.displayName} reacted $reaction to your story",
                    "seen" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "stories/${story.id}")
        Result.failure(e)
    }

    suspend fun createReel(
        author: UserProfile,
        videoUrl: String,
        thumbnailBase64: String,
        caption: String,
        audioTitle: String,
        hashtags: List<String>
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanTags = hashtags.map { it.trim().removePrefix("#").take(30) }
            .filter { it.isNotBlank() }.distinct().take(10)
        db.collection("reels").document().set(
            mapOf(
                "authorId" to uid,
                "authorName" to author.displayName.take(60),
                "authorUsername" to author.username.take(30),
                "authorAvatar" to (author.avatarBase64.ifBlank { author.avatarUrl }).take(350000),
                "videoUrl" to videoUrl.trim().take(1000),
                "thumbnailBase64" to thumbnailBase64.take(350000),
                "caption" to caption.trim().take(1000),
                "audioTitle" to audioTitle.trim().take(100).ifBlank { "Original Audio" },
                "hashtags" to cleanTags,
                "visibility" to "PUBLIC",
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "sharesCount" to 0L,
                "viewsCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "reels")
        Result.failure(e)
    }

    suspend fun toggleLikeReel(reel: Reel, currentlyLiked: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        val likeId = "${reel.id}_${uid}"
        val likeRef = db.collection("likes").document(likeId)
        val reelRef = db.collection("reels").document(reel.id)
        val batch = db.batch()
        if (currentlyLiked) {
            batch.delete(likeRef)
            batch.update(reelRef, mapOf("likesCount" to (reel.likesCount - 1L).coerceAtLeast(0L)))
        } else {
            batch.set(
                likeRef,
                mapOf(
                    "targetId" to reel.id,
                    "targetType" to "REEL",
                    "userId" to uid,
                    "reaction" to "LOVE",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(reelRef, mapOf("likesCount" to reel.likesCount + 1L))
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "reels/${reel.id}")
        Result.failure(e)
    }

    suspend fun incrementReelView(reel: Reel): Result<Unit> = try {
        requireUserId()
        db.collection("reels").document(reel.id)
            .update(mapOf("viewsCount" to reel.viewsCount + 1L))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun incrementReelShare(reel: Reel): Result<Unit> = try {
        requireUserId()
        db.collection("reels").document(reel.id)
            .update(mapOf("sharesCount" to reel.sharesCount + 1L))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
