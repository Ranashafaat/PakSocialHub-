package com.example.ui.messaging

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.AppLanguage
import com.example.core.MediaUtils
import com.example.core.VoiceAudioController
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InlineVideoPlayer
import com.example.ui.components.MediaContentImage
import com.example.ui.components.formatRelativeTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsListScreen(
    currentUser: UserProfile,
    chatsState: UiState<List<ChatRoom>>,
    publicUsers: List<UserProfile>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onStartDirectChat: (UserProfile) -> Unit,
    onCreateGroupChat: (title: String, members: List<UserProfile>) -> Unit
) {
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.messages_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showGroupDialog = true }) {
                        Icon(Icons.Filled.GroupAdd, contentDescription = "New group chat")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Filled.AddComment, contentDescription = "New message")
            }
        }
    ) { padding ->
        when (chatsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp).padding(padding)) {
                    EmptyStateCard(title = "Could not load chats", subtitle = chatsState.message)
                }
            }
            is UiState.Success -> {
                if (chatsState.data.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp).padding(padding)) {
                        EmptyStateCard(
                            title = "No conversations yet",
                            subtitle = "Tap + to start a 1-to-1 or group conversation.",
                            actionLabel = "Start Chat",
                            onAction = { showNewChatDialog = true }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize().padding(padding)
                    ) {
                        items(chatsState.data, key = { it.id }) { chat ->
                            val otherUid = chat.participantIds.firstOrNull { it != currentUser.userId }
                            val otherUser = publicUsers.firstOrNull { it.userId == otherUid }
                            val displayTitle = if (chat.chatType == "GROUP") {
                                chat.title.ifBlank { "Group Chat" }
                            } else {
                                chat.participantNames[otherUid] ?: otherUser?.displayName ?: "Member"
                            }
                            val avatar = if (chat.chatType == "GROUP") "" else {
                                chat.participantAvatars[otherUid] ?: otherUser?.avatarBase64 ?: ""
                            }

                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenChat(chat.id) }
                                    .testTag("chat_item_${chat.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    AvatarImage(
                                        avatarData = avatar,
                                        displayName = displayTitle,
                                        size = 50.dp,
                                        showOnlineDot = chat.chatType == "DIRECT",
                                        online = otherUser?.online == true
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(displayTitle, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = formatRelativeTime(chat.lastMessageAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val isSomeoneTyping = chat.typingUserIds.any { it != currentUser.userId }
                                        Text(
                                            text = if (isSomeoneTyping) stringResource(R.string.typing_indicator)
                                            else chat.lastMessage.ifBlank { "Say salam!" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isSomeoneTyping) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatDialog) {
        val others = publicUsers.filter { it.userId != currentUser.userId }
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            title = { Text("Start Direct Chat") },
            text = {
                if (others.isEmpty()) {
                    Text("No other members available yet.")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(others, key = { it.userId }) { user ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNewChatDialog = false
                                        onStartDirectChat(user)
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                AvatarImage(
                                    avatarData = user.avatarBase64.ifBlank { user.avatarUrl },
                                    displayName = user.displayName,
                                    size = 40.dp,
                                    showOnlineDot = true,
                                    online = user.online
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text("@${user.username}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showGroupDialog) {
        val others = publicUsers.filter { it.userId != currentUser.userId }
        var title by remember { mutableStateOf("") }
        val selected = remember { mutableStateListOf<UserProfile>() }

        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            title = { Text("Create Group Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(200.dp)) {
                        items(others, key = { it.userId }) { user ->
                            val checked = selected.any { it.userId == user.userId }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selected.removeAll { it.userId == user.userId }
                                        else selected.add(user)
                                    }
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (checked) selected.removeAll { it.userId == user.userId }
                                        else selected.add(user)
                                    }
                                )
                                Text(user.displayName)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGroupDialog = false
                        onCreateGroupChat(title, selected.toList())
                    },
                    enabled = title.isNotBlank() && selected.isNotEmpty()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    chat: ChatRoom,
    currentUser: UserProfile,
    currentLanguage: AppLanguage,
    messages: List<ChatMessage>,
    publicUsers: List<UserProfile>,
    smartReplies: List<String>,
    isLoadingReplies: Boolean,
    onBack: () -> Unit,
    onSendMessage: (messageType: String, text: String, mediaUrl: String, imageBase64: String, audioDurationSec: Long) -> Unit,
    onSetTyping: (Boolean) -> Unit,
    onMarkMessagesRead: (List<ChatMessage>) -> Unit,
    onRequestSmartReplies: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceController = remember(context) { VoiceAudioController(context) }

    var draft by remember { mutableStateOf("") }
    var isRecording by remember { mutableStateOf(false) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            onSetTyping(false)
            voiceController.stopPlayback()
            if (isRecording) voiceController.stopRecording()
        }
    }

    LaunchedEffect(messages) {
        onMarkMessagesRead(messages)
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val b64 = MediaUtils.compressUriToBase64(context, uri)
                if (b64 != null) {
                    onSendMessage("IMAGE", "", "", b64, 0L)
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onSendMessage("VIDEO", "", uri.toString(), "", 0L)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecording = voiceController.startRecording()
        }
    }

    val otherUid = chat.participantIds.firstOrNull { it != currentUser.userId }
    val otherUser = publicUsers.firstOrNull { it.userId == otherUid }
    val title = if (chat.chatType == "GROUP") {
        chat.title.ifBlank { "Group Chat" }
    } else {
        chat.participantNames[otherUid] ?: otherUser?.displayName ?: "Chat"
    }
    val typingOthers = chat.typingUserIds.any { it != currentUser.userId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarImage(
                            avatarData = if (chat.chatType == "GROUP") "" else (chat.participantAvatars[otherUid] ?: ""),
                            displayName = title,
                            size = 38.dp,
                            showOnlineDot = chat.chatType == "DIRECT",
                            online = otherUser?.online == true
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = when {
                                    typingOthers -> stringResource(R.string.typing_indicator)
                                    chat.chatType == "GROUP" -> "${chat.participantIds.size} participants"
                                    otherUser?.online == true -> stringResource(R.string.online_label)
                                    else -> stringResource(R.string.offline_label)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (typingOthers || otherUser?.online == true) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onRequestSmartReplies) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = "AI Smart Replies")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .imePadding()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == currentUser.userId
                    val isReadByOthers = msg.readBy.any { it != currentUser.userId }
                    Row(
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMine) 16.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 16.dp
                            ),
                            color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                if (!isMine && chat.chatType == "GROUP") {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                when (msg.messageType) {
                                    "IMAGE" -> {
                                        MediaContentImage(
                                            imageBase64 = msg.imageBase64,
                                            mediaUrl = msg.mediaUrl,
                                            contentDescription = "Photo message",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(170.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    "VIDEO" -> {
                                        InlineVideoPlayer(
                                            videoUrl = msg.mediaUrl,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    "VOICE" -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable {
                                                if (playingMsgId == msg.id) {
                                                    voiceController.stopPlayback()
                                                    playingMsgId = null
                                                } else if (msg.mediaUrl.isNotBlank()) {
                                                    playingMsgId = msg.id
                                                    voiceController.playVoiceUri(msg.mediaUrl) {
                                                        playingMsgId = null
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (playingMsgId == msg.id) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                                contentDescription = "Play voice message",
                                                tint = if (isMine) Color.White else MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Voice note • ${msg.audioDurationSec}s",
                                                color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    else -> {
                                        Text(
                                            text = msg.text,
                                            color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(
                                        text = formatRelativeTime(msg.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) Color.White.copy(alpha = 0.75f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isMine) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Filled.DoneAll,
                                            contentDescription = if (isReadByOthers) "Read" else "Sent",
                                            tint = if (isReadByOthers) Color(0xFFA7F3D0) else Color.White.copy(alpha = 0.6f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isLoadingReplies) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generating smart replies…", style = MaterialTheme.typography.labelSmall)
                }
            } else if (smartReplies.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(smartReplies) { reply ->
                        AssistChip(
                            onClick = {
                                onSendMessage("TEXT", reply, "", "", 0L)
                            },
                            label = { Text(reply) }
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Filled.Image, contentDescription = "Send photo")
                    }
                    IconButton(onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }) {
                        Icon(Icons.Filled.Videocam, contentDescription = "Send video")
                    }
                    IconButton(
                        onClick = {
                            if (isRecording) {
                                val (file, sec) = voiceController.stopRecording()
                                isRecording = false
                                if (file != null) {
                                    onSendMessage("VOICE", "", Uri.fromFile(file).toString(), "", sec)
                                }
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    isRecording = voiceController.startRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isRecording) "Stop recording" else "Record voice message",
                            tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onSetTyping(it.isNotBlank())
                        },
                        placeholder = { Text(stringResource(R.string.type_message_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )

                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSendMessage("TEXT", draft, "", "", 0L)
                                draft = ""
                                onSetTyping(false)
                            }
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.send),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
