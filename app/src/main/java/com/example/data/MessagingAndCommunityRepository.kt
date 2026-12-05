package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AppNotification
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CommunityGroup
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

class MessagingAndCommunityRepository(private val db: FirebaseFirestore) {

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    fun observeChats(userId: String): Flow<List<ChatRoom>> =
        db.collection("chats")
            .whereArrayContains("participantIds", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (Firebase.auth.currentUser != null) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "chats")
                }
                throw error
            }

    fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> =
        db.collection("messages")
            .whereEqualTo("chatId", chatId)
            .whereArrayContains("participantIds", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }

    fun observePublicGroups(): Flow<List<CommunityGroup>> =
        db.collection("groups")
            .whereEqualTo("privacy", "PUBLIC")
            .snapshots()
            .map { snap ->
                snap.toObjects(CommunityGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.membersCount }
            }

    fun observeNotifications(userId: String): Flow<List<AppNotification>> =
        db.collection("notifications")
            .whereEqualTo("recipientId", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

    suspend fun getOrCreateDirectChat(
        currentUser: UserProfile,
        otherUser: UserProfile
    ): Result<String> = try {
        val uid = requireUserId()
        val sortedIds = listOf(uid, otherUser.userId).sorted()
        val chatId = "dm_${sortedIds[0].take(20)}_${sortedIds[1].take(20)}"
        val chatRef = db.collection("chats").document(chatId)
        val existing = chatRef.get().await()
        if (!existing.exists()) {
            chatRef.set(
                mapOf(
                    "chatType" to "DIRECT",
                    "title" to "",
                    "participantIds" to sortedIds,
                    "participantNames" to mapOf(
                        uid to currentUser.displayName,
                        otherUser.userId to otherUser.displayName
                    ),
                    "participantAvatars" to mapOf(
                        uid to (currentUser.avatarBase64.ifBlank { currentUser.avatarUrl }),
                        otherUser.userId to (otherUser.avatarBase64.ifBlank { otherUser.avatarUrl })
                    ),
                    "lastMessage" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUserIds" to emptyList<String>(),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(chatId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "chats")
        Result.failure(e)
    }

    suspend fun createGroupChat(
        currentUser: UserProfile,
        title: String,
        selectedUsers: List<UserProfile>
    ): Result<String> = try {
        val uid = requireUserId()
        val allUsers = (listOf(currentUser) + selectedUsers).distinctBy { it.userId }.take(50)
        val participantIds = allUsers.map { it.userId }
        val names = allUsers.associate { it.userId to it.displayName }
        val avatars = allUsers.associate { it.userId to (it.avatarBase64.ifBlank { it.avatarUrl }) }
        val chatRef = db.collection("chats").document()
        chatRef.set(
            mapOf(
                "chatType" to "GROUP",
                "title" to title.trim().take(100).ifBlank { "Group Chat" },
                "participantIds" to participantIds,
                "participantNames" to names,
                "participantAvatars" to avatars,
                "lastMessage" to "${currentUser.displayName} created the group",
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUserIds" to emptyList<String>(),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(chatRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "chats")
        Result.failure(e)
    }

    suspend fun sendMessage(
        chat: ChatRoom,
        sender: UserProfile,
        messageType: String,
        text: String,
        mediaUrl: String = "",
        imageBase64: String = "",
        audioDurationSec: Long = 0L
    ): Result<Unit> = try {
        val uid = requireUserId()
        val msgRef = db.collection("messages").document()
        val chatRef = db.collection("chats").document(chat.id)
        val preview = when (messageType) {
            "IMAGE" -> "Photo"
            "VIDEO" -> "Video"
            "VOICE" -> "Voice message (${audioDurationSec}s)"
            else -> text.trim().take(120)
        }
        val batch = db.batch()
        batch.set(
            msgRef,
            mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to sender.displayName.take(60),
                "participantIds" to chat.participantIds,
                "messageType" to messageType,
                "text" to text.trim().take(2000),
                "mediaUrl" to mediaUrl.take(1000),
                "imageBase64" to imageBase64.take(350000),
                "audioDurationSec" to audioDurationSec.coerceIn(0L, 600L),
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            chatRef,
            mapOf(
                "lastMessage" to preview,
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUserIds" to FieldValue.arrayRemove(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        chat.participantIds.filter { it != uid }.take(5).forEach { recipientId ->
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to recipientId,
                    "actorId" to uid,
                    "actorName" to sender.displayName.take(60),
                    "actorAvatar" to (sender.avatarBase64.ifBlank { sender.avatarUrl }).take(350000),
                    "type" to "MESSAGE",
                    "targetId" to chat.id,
                    "message" to "${sender.displayName}: $preview".take(300),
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
        handleFirestoreError(e, OperationType.CREATE, "messages")
        Result.failure(e)
    }

    suspend fun setTypingStatus(chatId: String, isTyping: Boolean) {
        try {
            val uid = Firebase.auth.currentUser?.uid ?: return
            val op = if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("chats").document(chatId)
                .update(
                    mapOf(
                        "typingUserIds" to op,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        } catch (_: Exception) {
        }
    }

    suspend fun markMessagesAsRead(messages: List<ChatMessage>) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val unread = messages.filter { it.senderId != uid && uid !in it.readBy }
        if (unread.isEmpty()) return
        try {
            val batch = db.batch()
            unread.take(25).forEach { msg ->
                batch.update(
                    db.collection("messages").document(msg.id),
                    mapOf("readBy" to FieldValue.arrayUnion(uid))
                )
            }
            batch.commit().await()
        } catch (_: Exception) {
        }
    }

    suspend fun createGroup(
        owner: UserProfile,
        name: String,
        description: String,
        category: String,
        groupType: String,
        coverBase64: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanName = name.trim().take(100)
        require(cleanName.length >= 2) { "Group name must be at least 2 characters." }
        db.collection("groups").document().set(
            mapOf(
                "name" to cleanName,
                "description" to description.trim().take(500),
                "category" to category.trim().take(60).ifBlank { "Community" },
                "groupType" to groupType,
                "coverBase64" to coverBase64.take(350000),
                "ownerId" to uid,
                "ownerName" to owner.displayName.take(60),
                "memberIds" to listOf(uid),
                "membersCount" to 1L,
                "privacy" to "PUBLIC",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "groups")
        Result.failure(e)
    }

    suspend fun toggleGroupMembership(group: CommunityGroup): Result<Unit> = try {
        val uid = requireUserId()
        val isMember = uid in group.memberIds
        val ref = db.collection("groups").document(group.id)
        if (isMember && group.ownerId != uid) {
            ref.update(
                mapOf(
                    "memberIds" to FieldValue.arrayRemove(uid),
                    "membersCount" to (group.membersCount - 1L).coerceAtLeast(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else if (!isMember && group.memberIds.size < 200) {
            ref.update(
                mapOf(
                    "memberIds" to FieldValue.arrayUnion(uid),
                    "membersCount" to group.membersCount + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "groups/${group.id}")
        Result.failure(e)
    }

    suspend fun markNotificationSeen(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId)
                .update(mapOf("seen" to true))
                .await()
        } catch (_: Exception) {
        }
    }

    suspend fun markAllNotificationsSeen(notifications: List<AppNotification>) {
        val unseen = notifications.filter { !it.seen }
        if (unseen.isEmpty()) return
        try {
            val batch = db.batch()
            unseen.take(30).forEach { notif ->
                batch.update(db.collection("notifications").document(notif.id), mapOf("seen" to true))
            }
            batch.commit().await()
        } catch (_: Exception) {
        }
    }

    suspend fun submitReport(
        targetId: String,
        targetType: String,
        reason: String,
        details: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("reports").document().set(
            mapOf(
                "reporterId" to uid,
                "targetId" to targetId,
                "targetType" to targetType,
                "reason" to reason.trim().take(100).ifBlank { "Inappropriate content" },
                "details" to details.trim().take(1000),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "reports")
        Result.failure(e)
    }
}
