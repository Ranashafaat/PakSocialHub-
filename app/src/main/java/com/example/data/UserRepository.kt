package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.FollowRecord
import com.example.model.UserPrivateSettings
import com.example.model.UserProfile
import com.google.firebase.Firebase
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

class UserRepository(private val db: FirebaseFirestore) {

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (Firebase.auth.currentUser != null) {
                    handleFirestoreError(fsErr ?: error, OperationType.GET, "users/$userId")
                }
                throw error
            }

    fun observePublicUsers(limitCount: Long = 50L): Flow<List<UserProfile>> =
        db.collection("users")
            .whereEqualTo("privateAccount", false)
            .limit(limitCount)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (Firebase.auth.currentUser != null) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "users")
                }
                throw error
            }

    fun observePrivateSettings(userId: String): Flow<UserPrivateSettings?> =
        db.collection("users").document(userId)
            .collection("private").document("account")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(UserPrivateSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }

    fun observeFollowingIds(userId: String): Flow<Set<String>> =
        db.collection("followers")
            .whereEqualTo("followerId", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(FollowRecord::class.java).map { it.followingId }.toSet()
            }

    fun observeFollowerRecords(userId: String): Flow<List<FollowRecord>> =
        db.collection("followers")
            .whereEqualTo("followingId", userId)
            .snapshots()
            .map { snap -> snap.toObjects(FollowRecord::class.java) }

    fun observeFollowingRecords(userId: String): Flow<List<FollowRecord>> =
        db.collection("followers")
            .whereEqualTo("followerId", userId)
            .snapshots()
            .map { snap -> snap.toObjects(FollowRecord::class.java) }

    fun observeSavedPostIds(userId: String): Flow<Set<String>> =
        db.collection("users").document(userId).collection("saved")
            .snapshots()
            .map { snap -> snap.documents.map { it.id }.toSet() }

    suspend fun getUserProfile(userId: String): UserProfile? = try {
        db.collection("users").document(userId).get().await()
            .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "users/$userId")
        null
    }

    suspend fun createInitialProfile(
        username: String,
        displayName: String,
        bio: String,
        preferredLanguage: String,
        businessPage: Boolean,
        businessCategory: String,
        avatarUrl: String,
        avatarBase64: String,
        email: String
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9_.]"), "_")
                .take(30).ifBlank { "user_${uid.take(6)}" }
            val safeUsername = if (cleanUsername.length < 3) "${cleanUsername}_pk" else cleanUsername
            val cleanName = displayName.trim().take(60).ifBlank { safeUsername }

            val userRef = db.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("account")
            docPath = userRef.path

            val profileMap = mapOf(
                "userId" to uid,
                "username" to safeUsername,
                "displayName" to cleanName,
                "bio" to bio.trim().take(300),
                "avatarUrl" to avatarUrl.take(1000),
                "avatarBase64" to avatarBase64.take(350000),
                "coverUrl" to "",
                "coverBase64" to "",
                "followersCount" to 0L,
                "followingCount" to 0L,
                "postsCount" to 0L,
                "privateAccount" to false,
                "businessPage" to businessPage,
                "businessCategory" to businessCategory.trim().take(60),
                "preferredLanguage" to preferredLanguage,
                "online" to true,
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val privateMap = mapOf(
                "userId" to uid,
                "email" to email.take(150),
                "blockedUserIds" to emptyList<String>(),
                "notificationsEnabled" to true,
                "showOnlineStatus" to true,
                "allowMessagesFromEveryone" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(userRef, profileMap)
            batch.set(privateRef, privateMap)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarBase64: String?,
        coverBase64: String?,
        privateAccount: Boolean,
        businessPage: Boolean,
        businessCategory: String,
        preferredLanguage: String
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9_.]"), "_")
                .take(30)
            require(cleanUsername.length >= 3) { "Username must be at least 3 characters." }
            val cleanDisplay = displayName.trim().take(60)
            require(cleanDisplay.isNotEmpty()) { "Display name cannot be empty." }

            val updates = mutableMapOf<String, Any>(
                "username" to cleanUsername,
                "displayName" to cleanDisplay,
                "bio" to bio.trim().take(300),
                "privateAccount" to privateAccount,
                "businessPage" to businessPage,
                "businessCategory" to businessCategory.trim().take(60),
                "preferredLanguage" to preferredLanguage,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarBase64 != null) {
                updates["avatarBase64"] = avatarBase64.take(350000)
            }
            if (coverBase64 != null) {
                updates["coverBase64"] = coverBase64.take(350000)
            }
            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(languageCode: String): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("users").document(uid).update(
            mapOf(
                "preferredLanguage" to languageCode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users")
        Result.failure(e)
    }

    suspend fun setOnlineStatus(online: Boolean): Result<Unit> = try {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success(Unit)
        val docRef = db.collection("users").document(uid)
        val snap = docRef.get().await()
        if (snap.exists()) {
            docRef.update(
                mapOf(
                    "online" to online,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users")
        Result.failure(e)
    }

    suspend fun updatePrivacyPreferences(
        privateAccount: Boolean,
        showOnlineStatus: Boolean,
        notificationsEnabled: Boolean,
        allowMessagesFromEveryone: Boolean
    ): Result<Unit> = try {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        val privRef = userRef.collection("private").document("account")
        val batch = db.batch()
        batch.update(
            userRef,
            mapOf(
                "privateAccount" to privateAccount,
                "online" to showOnlineStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            privRef,
            mapOf(
                "userId" to uid,
                "notificationsEnabled" to notificationsEnabled,
                "showOnlineStatus" to showOnlineStatus,
                "allowMessagesFromEveryone" to allowMessagesFromEveryone,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            com.google.firebase.firestore.SetOptions.merge()
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users")
        Result.failure(e)
    }

    suspend fun toggleBlockUser(targetUserId: String, block: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        val privRef = db.collection("users").document(uid).collection("private").document("account")
        val op = if (block) FieldValue.arrayUnion(targetUserId) else FieldValue.arrayRemove(targetUserId)
        privRef.update(
            mapOf(
                "blockedUserIds" to op,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/private")
        Result.failure(e)
    }

    suspend fun toggleFollow(
        currentUser: UserProfile,
        targetUser: UserProfile,
        currentlyFollowing: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid == targetUser.userId) return Result.success(Unit)
        val followId = "${uid}_${targetUser.userId}"
        val followRef = db.collection("followers").document(followId)
        val myRef = db.collection("users").document(uid)
        val targetRef = db.collection("users").document(targetUser.userId)
        return try {
            val batch = db.batch()
            if (currentlyFollowing) {
                batch.delete(followRef)
                val newFollowing = (currentUser.followingCount - 1L).coerceAtLeast(0L)
                val newFollowers = (targetUser.followersCount - 1L).coerceAtLeast(0L)
                batch.update(myRef, mapOf("followingCount" to newFollowing, "updatedAt" to FieldValue.serverTimestamp()))
                batch.update(targetRef, mapOf("followersCount" to newFollowers))
            } else {
                batch.set(
                    followRef,
                    mapOf(
                        "followerId" to uid,
                        "followingId" to targetUser.userId,
                        "followerName" to currentUser.displayName,
                        "followingName" to targetUser.displayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    myRef,
                    mapOf(
                        "followingCount" to currentUser.followingCount + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(targetRef, mapOf("followersCount" to targetUser.followersCount + 1L))
                val notifRef = db.collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientId" to targetUser.userId,
                        "actorId" to uid,
                        "actorName" to currentUser.displayName,
                        "actorAvatar" to (currentUser.avatarBase64.ifBlank { currentUser.avatarUrl }),
                        "type" to "FOLLOW",
                        "targetId" to uid,
                        "message" to "${currentUser.displayName} started following you",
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
            handleFirestoreError(e, OperationType.WRITE, "followers/$followId")
            Result.failure(e)
        }
    }

    suspend fun toggleSavePost(postId: String, currentlySaved: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid).collection("saved").document(postId)
        if (currentlySaved) {
            ref.delete().await()
        } else {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "postId" to postId,
                    "savedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/saved/$postId")
        Result.failure(e)
    }
}
