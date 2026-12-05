package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.MessagingAndCommunityRepository
import com.example.model.AppNotification
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class MessagingViewModel(
    private val repo: MessagingAndCommunityRepository,
    private val aiRepo: AiRepository,
    private val currentUserId: String
) : ViewModel() {

    val chatsState: StateFlow<UiState<List<ChatRoom>>> =
        repo.observeChats(currentUserId)
            .map<List<ChatRoom>, UiState<List<ChatRoom>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w("MessagingVM", "Error observing chats", root)
                emit(UiState.Error(root.message ?: "Failed to load chats"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repo.observeNotifications(currentUserId)
            .map<List<AppNotification>, UiState<List<AppNotification>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load notifications"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    val messagesState: StateFlow<List<ChatMessage>> = _selectedChatId
        .flatMapLatest { chatId ->
            if (chatId == null) flowOf(emptyList())
            else repo.observeMessages(chatId, currentUserId)
        }
        .catch { error ->
            if (error is CancellationException &&
                generateSequence<Throwable>(error) { it.cause }.none { it is FirebaseFirestoreException }
            ) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _smartReplies = MutableStateFlow<List<String>>(emptyList())
    val smartReplies: StateFlow<List<String>> = _smartReplies.asStateFlow()

    private val _isLoadingReplies = MutableStateFlow(false)
    val isLoadingReplies: StateFlow<Boolean> = _isLoadingReplies.asStateFlow()

    fun selectChat(chatId: String?) {
        _selectedChatId.value = chatId
        _smartReplies.value = emptyList()
    }

    fun openDirectChat(
        currentUser: UserProfile,
        otherUser: UserProfile,
        onOpened: (String) -> Unit
    ) {
        viewModelScope.launch {
            repo.getOrCreateDirectChat(currentUser, otherUser)
                .onSuccess { chatId ->
                    _selectedChatId.value = chatId
                    onOpened(chatId)
                }
        }
    }

    fun createGroupChat(
        currentUser: UserProfile,
        title: String,
        members: List<UserProfile>,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            repo.createGroupChat(currentUser, title, members)
                .onSuccess { chatId ->
                    _selectedChatId.value = chatId
                    onCreated(chatId)
                }
        }
    }

    fun sendMessage(
        chat: ChatRoom,
        sender: UserProfile,
        messageType: String,
        text: String,
        mediaUrl: String = "",
        imageBase64: String = "",
        audioDurationSec: Long = 0L
    ) {
        viewModelScope.launch {
            _smartReplies.value = emptyList()
            repo.sendMessage(chat, sender, messageType, text, mediaUrl, imageBase64, audioDurationSec)
        }
    }

    fun setTyping(chatId: String, isTyping: Boolean) {
        viewModelScope.launch {
            repo.setTypingStatus(chatId, isTyping)
        }
    }

    fun markMessagesRead(messages: List<ChatMessage>) {
        viewModelScope.launch {
            repo.markMessagesAsRead(messages)
        }
    }

    fun requestSmartReplies(messages: List<ChatMessage>, languageName: String) {
        viewModelScope.launch {
            _isLoadingReplies.value = true
            val contextText = messages.takeLast(6)
                .joinToString("\n") { "${it.senderName}: ${it.text.ifBlank { it.messageType }}" }
                .ifBlank { "Starting a friendly conversation" }
            aiRepo.generateSmartChatReplies(contextText, languageName)
                .onSuccess { _smartReplies.value = it }
            _isLoadingReplies.value = false
        }
    }

    fun markNotificationSeen(id: String) {
        viewModelScope.launch { repo.markNotificationSeen(id) }
    }

    fun markAllNotificationsSeen(list: List<AppNotification>) {
        viewModelScope.launch { repo.markAllNotificationsSeen(list) }
    }
}
