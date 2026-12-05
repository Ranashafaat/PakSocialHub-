package com.example.ui.create

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.MediaUtils
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.MediaContentImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateScreen(
    currentUser: UserProfile,
    currentLanguage: AppLanguage,
    initialTab: Int = 0,
    aiState: UiState<String>?,
    publishState: UiState<String>?,
    onRunAi: (prompt: String, bitmap: Bitmap?) -> Unit,
    onClearAi: () -> Unit,
    onPublishPost: (text: String, mediaType: String, mediaUrl: String, imageBase64: String, hashtagsRaw: String, visibility: String) -> Unit,
    onPublishStory: (mediaType: String, mediaUrl: String, imageBase64: String, caption: String, backgroundHex: String) -> Unit,
    onPublishReel: (videoUrl: String, thumbnailBase64: String, caption: String, audioTitle: String, hashtagsRaw: String) -> Unit,
    onPublishCompleted: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) } // 0 Post, 1 Story, 2 Reel
    var textDraft by remember { mutableStateOf("") }
    var hashtagsDraft by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("PUBLIC") }
    var selectedImageBase64 by remember { mutableStateOf("") }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedVideoUrl by remember { mutableStateOf("") }
    var audioTitle by remember { mutableStateOf("Original Audio") }
    var storyBgHex by remember { mutableStateOf("#4568F5") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = MediaUtils.decodeUriToBitmap(context, uri)
                val b64 = MediaUtils.compressUriToBase64(context, uri)
                if (b64 != null) {
                    selectedImageBase64 = b64
                    selectedBitmap = bmp
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedVideoUrl = uri.toString()
        }
    }

    LaunchedEffect(publishState) {
        if (publishState is UiState.Success) {
            textDraft = ""
            hashtagsDraft = ""
            selectedImageBase64 = ""
            selectedBitmap = null
            selectedVideoUrl = ""
            onClearAi()
            onPublishCompleted(selectedTab)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("Post", "24h Story", "Reel").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3)
                ) {
                    Text(label)
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = {
                        Text(
                            when (selectedTab) {
                                1 -> "Story caption"
                                2 -> "Reel caption"
                                else -> "What is on your mind?"
                            }
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_text_input")
                )

                if (selectedTab != 1) {
                    OutlinedTextField(
                        value = hashtagsDraft,
                        onValueChange = { hashtagsDraft = it },
                        label = { Text("Hashtags (e.g. PakSocialHub, TechPK)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedTab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = visibility == "PUBLIC",
                            onClick = { visibility = "PUBLIC" },
                            label = { Text("Public") }
                        )
                        FilterChip(
                            selected = visibility == "FOLLOWERS",
                            onClick = { visibility = "FOLLOWERS" },
                            label = { Text("Followers Only") }
                        )
                    }
                }

                if (selectedTab == 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Card Color:", style = MaterialTheme.typography.labelLarge)
                        listOf("#4568F5", "#8257E5", "#FF5C77", "#10B981", "#1F2937").forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .clickable { storyBgHex = hex }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (selectedTab == 2) "Cover Photo" else "Pick Photo")
                    }

                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Filled.VideoFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Video")
                    }
                }

                if (selectedTab == 2) {
                    OutlinedTextField(
                        value = selectedVideoUrl,
                        onValueChange = { selectedVideoUrl = it },
                        label = { Text("Video URI or HTTPS Video URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = audioTitle,
                        onValueChange = { audioTitle = it },
                        label = { Text("Audio Track Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedImageBase64.isNotBlank()) {
                    MediaContentImage(
                        imageBase64 = selectedImageBase64,
                        mediaUrl = "",
                        contentDescription = "Selected preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                if (selectedVideoUrl.isNotBlank()) {
                    Text(
                        text = "Video attached: ${selectedVideoUrl.take(48)}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Gemini AI Writing & Caption Assistant Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ai_assistant_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = {
                            val topic = textDraft.ifBlank { "a welcoming community moment in Pakistan" }
                            val prompt = "Write a warm, engaging social media caption in ${currentLanguage.displayName} about: $topic. Include 2 relevant hashtags."
                            onRunAi(prompt, selectedBitmap)
                        },
                        label = { Text(stringResource(R.string.ai_generate_caption)) }
                    )
                    AssistChip(
                        onClick = {
                            val src = textDraft.ifBlank { "Sharing a great update today with friends!" }
                            onRunAi("Polish and improve this social post for clarity and impact while keeping the original language: \"$src\"", null)
                        },
                        label = { Text(stringResource(R.string.ai_polish_post)) }
                    )
                    AssistChip(
                        onClick = {
                            val src = textDraft.ifBlank { "Connect, share, and belong with our community!" }
                            onRunAi("Translate this social post naturally into ${currentLanguage.displayName}: \"$src\"", null)
                        },
                        label = { Text("${stringResource(R.string.ai_translate_post)} (${currentLanguage.nativeName})") }
                    )
                    AssistChip(
                        onClick = {
                            val src = textDraft.ifBlank { "community life, photography, culture" }
                            onRunAi("Suggest 5 concise hashtags (comma-separated, no extra text) for: \"$src\"", null)
                        },
                        label = { Text(stringResource(R.string.ai_suggest_hashtags)) }
                    )
                }

                when (aiState) {
                    is UiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Drafting with Gemini…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is UiState.Success -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(aiState.data, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            if (aiState.data.startsWith("#") || aiState.data.count { it == '#' } >= 3 && aiState.data.length < 120) {
                                                hashtagsDraft = aiState.data
                                            } else {
                                                textDraft = aiState.data
                                            }
                                            onClearAi()
                                        }
                                    ) {
                                        Text("Use Draft")
                                    }
                                    OutlinedButton(onClick = onClearAi) {
                                        Text("Dismiss")
                                    }
                                }
                            }
                        }
                    }
                    is UiState.Error -> {
                        Text(
                            text = aiState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    null -> {}
                }
            }
        }

        if (publishState is UiState.Error) {
            Text(
                text = publishState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        val isPublishing = publishState is UiState.Loading
        val canPublish = when (selectedTab) {
            0 -> textDraft.isNotBlank() || selectedImageBase64.isNotBlank() || selectedVideoUrl.isNotBlank()
            1 -> textDraft.isNotBlank() || selectedImageBase64.isNotBlank() || selectedVideoUrl.isNotBlank()
            else -> textDraft.isNotBlank() || selectedVideoUrl.isNotBlank() || selectedImageBase64.isNotBlank()
        }

        Button(
            onClick = {
                when (selectedTab) {
                    0 -> {
                        val mType = when {
                            selectedVideoUrl.isNotBlank() -> "VIDEO"
                            selectedImageBase64.isNotBlank() -> "IMAGE"
                            else -> "TEXT"
                        }
                        onPublishPost(textDraft, mType, selectedVideoUrl, selectedImageBase64, hashtagsDraft, visibility)
                    }
                    1 -> {
                        val mType = when {
                            selectedVideoUrl.isNotBlank() -> "VIDEO"
                            selectedImageBase64.isNotBlank() -> "IMAGE"
                            else -> "TEXT"
                        }
                        onPublishStory(mType, selectedVideoUrl, selectedImageBase64, textDraft, storyBgHex)
                    }
                    else -> {
                        onPublishReel(selectedVideoUrl, selectedImageBase64, textDraft, audioTitle, hashtagsDraft)
                    }
                }
            },
            enabled = canPublish && !isPublishing,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("publish_button")
        ) {
            if (isPublishing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(stringResource(R.string.publish))
            }
        }
    }
}
