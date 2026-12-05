package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserRepository
import com.example.model.FollowRecord
import com.example.model.UiState
import com.example.model.UserPrivateSettings
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SessionViewModel(
    private val userRepo: UserRepository,
    val currentUserId: String
) : ViewModel() {

    val currentUserProfile: StateFlow<UiState<UserProfile?>> =
        userRepo.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w("SessionVM", "Error observing current profile", root)
                emit(UiState.Error(root.message ?: "Failed to load profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val privateSettings: StateFlow<UserPrivateSettings?> =
        userRepo.observePrivateSettings(currentUserId)
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
                ) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val publicUsers: StateFlow<List<UserProfile>> =
        userRepo.observePublicUsers(80L)
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
                ) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followingIds: StateFlow<Set<String>> =
        userRepo.observeFollowingIds(currentUserId)
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
                ) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val followersList: StateFlow<List<FollowRecord>> =
        userRepo.observeFollowerRecords(currentUserId)
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
                ) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followingList: StateFlow<List<FollowRecord>> =
        userRepo.observeFollowingRecords(currentUserId)
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
                ) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedPostIds: StateFlow<Set<String>> =
        userRepo.observeSavedPostIds(currentUserId)
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
                ) throw error
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        viewModelScope.launch {
            userRepo.setOnlineStatus(true)
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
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
    ): Result<Unit> = userRepo.createInitialProfile(
        username = username,
        displayName = displayName,
        bio = bio,
        preferredLanguage = preferredLanguage,
        businessPage = businessPage,
        businessCategory = businessCategory,
        avatarUrl = avatarUrl,
        avatarBase64 = avatarBase64,
        email = email
    )

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarBase64: String?,
        coverBase64: String?,
        privateAccount: Boolean,
        businessPage: Boolean,
        businessCategory: String,
        preferredLanguage: String
    ) {
        viewModelScope.launch {
            userRepo.updateProfile(
                displayName = displayName,
                username = username,
                bio = bio,
                avatarBase64 = avatarBase64,
                coverBase64 = coverBase64,
                privateAccount = privateAccount,
                businessPage = businessPage,
                businessCategory = businessCategory,
                preferredLanguage = preferredLanguage
            ).onSuccess {
                _actionMessage.value = "Profile updated"
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Failed to update profile"
            }
        }
    }

    fun updatePrivacy(
        privateAccount: Boolean,
        showOnlineStatus: Boolean,
        notificationsEnabled: Boolean,
        allowMessagesFromEveryone: Boolean
    ) {
        viewModelScope.launch {
            userRepo.updatePrivacyPreferences(
                privateAccount = privateAccount,
                showOnlineStatus = showOnlineStatus,
                notificationsEnabled = notificationsEnabled,
                allowMessagesFromEveryone = allowMessagesFromEveryone
            ).onSuccess {
                _actionMessage.value = "Privacy settings saved"
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Update failed"
            }
        }
    }

    fun updatePreferredLanguage(languageCode: String) {
        viewModelScope.launch {
            userRepo.updatePreferredLanguage(languageCode)
        }
    }

    fun toggleFollow(currentUser: UserProfile, targetUser: UserProfile) {
        viewModelScope.launch {
            val isFollowing = targetUser.userId in followingIds.value
            userRepo.toggleFollow(currentUser, targetUser, isFollowing)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Action failed" }
        }
    }

    fun toggleSavePost(postId: String) {
        viewModelScope.launch {
            val saved = postId in savedPostIds.value
            userRepo.toggleSavePost(postId, saved)
                .onSuccess { _actionMessage.value = if (saved) "Removed from saved" else "Saved post" }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Action failed" }
        }
    }

    fun blockUser(targetUserId: String) {
        viewModelScope.launch {
            userRepo.toggleBlockUser(targetUserId, true)
                .onSuccess { _actionMessage.value = "User blocked" }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Block failed" }
        }
    }

    fun unblockUser(targetUserId: String) {
        viewModelScope.launch {
            userRepo.toggleBlockUser(targetUserId, false)
                .onSuccess { _actionMessage.value = "User unblocked" }
        }
    }

    suspend fun markOfflineBeforeSignOut() {
        userRepo.setOnlineStatus(false)
    }
}
