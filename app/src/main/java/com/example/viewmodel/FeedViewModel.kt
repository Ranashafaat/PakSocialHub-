package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FeedRepository
import com.example.data.MessagingAndCommunityRepository
import com.example.model.Comment
import com.example.model.CommunityGroup
import com.example.model.Post
import com.example.model.Reel
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(
    private val feedRepo: FeedRepository,
    private val communityRepo: MessagingAndCommunityRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _feedLimit = MutableStateFlow(20L)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val postsState: StateFlow<UiState<List<Post>>> = _feedLimit
        .flatMapLatest { limit -> feedRepo.observePublicPosts(limit) }
        .map<List<Post>, UiState<List<Post>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence<Throwable>(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w("FeedVM", "Error observing posts", root)
            emit(UiState.Error(root.message ?: "Failed to load feed"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myPostsState: StateFlow<List<Post>> = feedRepo.observeUserPosts(currentUserId, currentUserId)
        .catch { error ->
            if (error is CancellationException &&
                generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
            ) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storiesState: StateFlow<List<Story>> = feedRepo.observeActiveStories()
        .catch { error ->
            if (error is CancellationException &&
                generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
            ) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val reelsState: StateFlow<UiState<List<Reel>>> = feedRepo.observeReels(30L)
        .map<List<Reel>, UiState<List<Reel>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence<Throwable>(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load reels"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val userLikes: StateFlow<Map<String, String>> = feedRepo.observeUserLikes(currentUserId)
        .catch { error ->
            if (error is CancellationException &&
                generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
            ) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val groupsState: StateFlow<List<CommunityGroup>> = communityRepo.observePublicGroups()
        .catch { error ->
            if (error is CancellationException &&
                generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
            ) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeCommentTarget = MutableStateFlow<Pair<String, String>?>(null)
    val activeComments: StateFlow<List<Comment>> = _activeCommentTarget
        .flatMapLatest { target ->
            if (target == null) flowOf(emptyList())
            else feedRepo.observeComments(target.first, target.second)
        }
        .catch { error ->
            if (error is CancellationException &&
                generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
            ) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun loadMorePosts() {
        _feedLimit.value = (_feedLimit.value + 15L).coerceAtMost(150L)
    }

    fun refreshFeed() {
        viewModelScope.launch {
            _isRefreshing.value = true
            _feedLimit.value = 25L
            delay(450L)
            _isRefreshing.value = false
        }
    }

    fun openComments(targetType: String, targetId: String) {
        _activeCommentTarget.value = targetType to targetId
    }

    fun closeComments() {
        _activeCommentTarget.value = null
    }

    fun toggleLikePost(post: Post, currentUser: UserProfile) {
        viewModelScope.launch {
            val existing = userLikes.value[post.id]
            feedRepo.toggleLikePost(post, currentUser, existing, "LIKE")
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update like" }
        }
    }

    fun addComment(
        targetType: String,
        targetId: String,
        targetAuthorId: String,
        currentCount: Long,
        currentUser: UserProfile,
        text: String
    ) {
        viewModelScope.launch {
            feedRepo.addComment(targetType, targetId, targetAuthorId, currentCount, currentUser, text)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to post comment" }
        }
    }

    fun sharePost(post: Post) {
        viewModelScope.launch {
            feedRepo.incrementPostShare(post)
        }
    }

    fun deletePost(post: Post) {
        viewModelScope.launch {
            feedRepo.deletePost(post)
                .onSuccess { _statusMessage.value = "Post deleted" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun markStoryViewed(story: Story) {
        viewModelScope.launch {
            feedRepo.markStoryViewed(story)
        }
    }

    fun reactToStory(story: Story, currentUser: UserProfile, reaction: String) {
        viewModelScope.launch {
            feedRepo.reactToStory(story, currentUser, reaction)
                .onSuccess { _statusMessage.value = "Reaction sent" }
        }
    }

    fun toggleLikeReel(reel: Reel) {
        viewModelScope.launch {
            val liked = userLikes.value.containsKey(reel.id)
            feedRepo.toggleLikeReel(reel, liked)
        }
    }

    fun trackReelView(reel: Reel) {
        viewModelScope.launch {
            feedRepo.incrementReelView(reel)
        }
    }

    fun shareReel(reel: Reel) {
        viewModelScope.launch {
            feedRepo.incrementReelShare(reel)
        }
    }

    fun createGroup(
        owner: UserProfile,
        name: String,
        description: String,
        category: String,
        groupType: String,
        coverBase64: String
    ) {
        viewModelScope.launch {
            communityRepo.createGroup(owner, name, description, category, groupType, coverBase64)
                .onSuccess { _statusMessage.value = "Created $name" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Creation failed" }
        }
    }

    fun toggleGroupMembership(group: CommunityGroup) {
        viewModelScope.launch {
            communityRepo.toggleGroupMembership(group)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Action failed" }
        }
    }

    fun submitReport(targetId: String, targetType: String, reason: String, details: String) {
        viewModelScope.launch {
            communityRepo.submitReport(targetId, targetType, reason, details)
                .onSuccess { _statusMessage.value = "Report submitted for review" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Report failed" }
        }
    }
}
