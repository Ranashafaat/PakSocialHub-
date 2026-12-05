package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.FeedRepository
import com.example.model.UiState
import com.example.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CreateViewModel(
    private val feedRepo: FeedRepository,
    private val aiRepo: AiRepository
) : ViewModel() {

    private val _aiState = MutableStateFlow<UiState<String>?>(null)
    val aiState: StateFlow<UiState<String>?> = _aiState.asStateFlow()

    private val _publishState = MutableStateFlow<UiState<String>?>(null)
    val publishState: StateFlow<UiState<String>?> = _publishState.asStateFlow()

    fun clearPublishState() {
        _publishState.value = null
    }

    fun clearAiState() {
        _aiState.value = null
    }

    fun runAiAssistant(
        prompt: String,
        imageBitmap: Bitmap? = null
    ) {
        viewModelScope.launch {
            _aiState.value = UiState.Loading
            try {
                var latest = ""
                aiRepo.streamWritingAssistant(prompt, imageBitmap).collect { streamed ->
                    latest = streamed
                    _aiState.value = UiState.Success(streamed)
                }
                if (latest.isBlank()) {
                    _aiState.value = UiState.Error("AI returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("CreateVM", "AI generation timed out", e)
                _aiState.value = UiState.Error("AI request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CreateVM", "AI generation failed", e)
                _aiState.value = UiState.Error(e.localizedMessage ?: "AI generation failed.")
            }
        }
    }

    fun publishPost(
        author: UserProfile,
        text: String,
        mediaType: String,
        mediaUrl: String,
        imageBase64: String,
        hashtagsRaw: String,
        visibility: String
    ) {
        viewModelScope.launch {
            _publishState.value = UiState.Loading
            val tags = hashtagsRaw.split(",", " ", "#")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            feedRepo.createPost(
                author = author,
                text = text,
                mediaType = mediaType,
                mediaUrl = mediaUrl,
                imageBase64 = imageBase64,
                hashtags = tags,
                visibility = visibility
            ).onSuccess {
                _publishState.value = UiState.Success("Post published!")
            }.onFailure {
                _publishState.value = UiState.Error(it.localizedMessage ?: "Failed to publish post")
            }
        }
    }

    fun publishStory(
        author: UserProfile,
        mediaType: String,
        mediaUrl: String,
        imageBase64: String,
        caption: String,
        backgroundHex: String
    ) {
        viewModelScope.launch {
            _publishState.value = UiState.Loading
            feedRepo.createStory(
                author = author,
                mediaType = mediaType,
                mediaUrl = mediaUrl,
                imageBase64 = imageBase64,
                caption = caption,
                backgroundHex = backgroundHex
            ).onSuccess {
                _publishState.value = UiState.Success("Story shared for 24 hours!")
            }.onFailure {
                _publishState.value = UiState.Error(it.localizedMessage ?: "Failed to share story")
            }
        }
    }

    fun publishReel(
        author: UserProfile,
        videoUrl: String,
        thumbnailBase64: String,
        caption: String,
        audioTitle: String,
        hashtagsRaw: String
    ) {
        viewModelScope.launch {
            _publishState.value = UiState.Loading
            val tags = hashtagsRaw.split(",", " ", "#")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            feedRepo.createReel(
                author = author,
                videoUrl = videoUrl,
                thumbnailBase64 = thumbnailBase64,
                caption = caption,
                audioTitle = audioTitle,
                hashtags = tags
            ).onSuccess {
                _publishState.value = UiState.Success("Reel published!")
            }.onFailure {
                _publishState.value = UiState.Error(it.localizedMessage ?: "Failed to publish reel")
            }
        }
    }
}
