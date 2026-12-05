package com.example.ui.reels

import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.Comment
import com.example.model.Reel
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarImage
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaContentImage
import com.example.ui.components.ReportContentDialog
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.VividPurple

@Composable
fun ReelsScreen(
    currentUser: UserProfile,
    reelsState: UiState<List<Reel>>,
    userLikes: Map<String, String>,
    followingIds: Set<String>,
    blockedUserIds: Set<String>,
    publicUsers: List<UserProfile>,
    activeComments: List<Comment>,
    onNavigateCreateReel: () -> Unit,
    onOpenAuthorProfile: (String) -> Unit,
    onFollowAuthor: (UserProfile) -> Unit,
    onLikeReel: (Reel) -> Unit,
    onOpenComments: (Reel) -> Unit,
    onCloseComments: () -> Unit,
    onSendComment: (Reel, String) -> Unit,
    onShareReel: (Reel) -> Unit,
    onTrackReelView: (Reel) -> Unit,
    onReportReel: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    var commentingReel by remember { mutableStateOf<Reel?>(null) }
    var reportingReelId by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
    ) {
        when (reelsState) {
            is UiState.Loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            is UiState.Error -> {
                EmptyStateCard(
                    title = "Reels unavailable",
                    subtitle = reelsState.message,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                )
            }
            is UiState.Success -> {
                val reels = reelsState.data.filter { it.authorId !in blockedUserIds }
                if (reels.isEmpty()) {
                    EmptyStateCard(
                        title = "No Reels Yet",
                        subtitle = "Share the first vertical short video with PakSocialHub!",
                        actionLabel = "Create Reel",
                        onAction = onNavigateCreateReel,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                } else {
                    val pagerState = rememberPagerState(pageCount = { reels.size })
                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("reels_vertical_pager")
                    ) { page ->
                        val reel = reels[page]
                        val isCurrentPage = pagerState.currentPage == page
                        LaunchedEffect(reel.id, isCurrentPage) {
                            if (isCurrentPage) {
                                onTrackReelView(reel)
                            }
                        }

                        var paused by remember(reel.id) { mutableStateOf(false) }
                        var videoRef by remember { mutableStateOf<VideoView?>(null) }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable {
                                    val vv = videoRef
                                    if (vv != null) {
                                        if (vv.isPlaying) {
                                            vv.pause()
                                            paused = true
                                        } else {
                                            vv.start()
                                            paused = false
                                        }
                                    }
                                }
                        ) {
                            if (reel.videoUrl.isNotBlank()) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            setVideoURI(Uri.parse(reel.videoUrl))
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = true
                                                if (isCurrentPage && !paused) start()
                                            }
                                            setOnErrorListener { _, _, _ -> true }
                                            videoRef = this
                                        }
                                    },
                                    update = { vv ->
                                        videoRef = vv
                                        if (isCurrentPage && !paused && !vv.isPlaying) {
                                            vv.start()
                                        } else if ((!isCurrentPage || paused) && vv.isPlaying) {
                                            vv.pause()
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (reel.thumbnailBase64.isNotBlank()) {
                                MediaContentImage(
                                    imageBase64 = reel.thumbnailBase64,
                                    mediaUrl = "",
                                    contentDescription = reel.caption,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.verticalGradient(listOf(RoyalBlue, VividPurple)))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VideoLibrary,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier.size(96.dp)
                                    )
                                }
                            }

                            if (paused) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Paused",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .size(72.dp)
                                        .align(Alignment.Center)
                                )
                            }

                            // Bottom gradient scrim
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                        )
                                    )
                            )

                            // Right action column
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 14.dp, bottom = 24.dp)
                            ) {
                                val liked = userLikes.containsKey(reel.id)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(onClick = { onLikeReel(reel) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Favorite,
                                            contentDescription = stringResource(R.string.like),
                                            tint = if (liked) CoralAccent else Color.White,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Text("${reel.likesCount}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(onClick = {
                                        commentingReel = reel
                                        onOpenComments(reel)
                                    }) {
                                        Icon(
                                            imageVector = Icons.Filled.ChatBubble,
                                            contentDescription = stringResource(R.string.comment),
                                            tint = Color.White,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Text("${reel.commentsCount}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(onClick = {
                                        onShareReel(reel)
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_TEXT, "Watch ${reel.authorName}'s Reel on PakSocialHub: ${reel.caption}")
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Reel"))
                                    }) {
                                        Icon(
                                            imageVector = Icons.Filled.Share,
                                            contentDescription = stringResource(R.string.share),
                                            tint = Color.White,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Text("${reel.sharesCount}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }

                                if (reel.authorId != currentUser.userId) {
                                    IconButton(onClick = { reportingReelId = reel.id }) {
                                        Icon(
                                            imageVector = Icons.Filled.Flag,
                                            contentDescription = stringResource(R.string.report),
                                            tint = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }

                            // Creator info & caption
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth(0.8f)
                                    .padding(start = 16.dp, bottom = 24.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { onOpenAuthorProfile(reel.authorId) }
                                    ) {
                                        AvatarImage(
                                            avatarData = reel.authorAvatar,
                                            displayName = reel.authorName,
                                            size = 40.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = reel.authorName,
                                                color = Color.White,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "@${reel.authorUsername} • ${reel.viewsCount} views",
                                                color = Color.White.copy(alpha = 0.78f),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    if (reel.authorId != currentUser.userId) {
                                        Spacer(modifier = Modifier.width(10.dp))
                                        val isFollowing = reel.authorId in followingIds
                                        val authorObj = publicUsers.firstOrNull { it.userId == reel.authorId }
                                            ?: UserProfile(
                                                userId = reel.authorId,
                                                displayName = reel.authorName,
                                                username = reel.authorUsername
                                            )
                                        Button(
                                            onClick = { onFollowAuthor(authorObj) },
                                            shape = RoundedCornerShape(18.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isFollowing) Color.White.copy(alpha = 0.25f) else RoyalBlue
                                            )
                                        ) {
                                            Text(
                                                text = if (isFollowing) stringResource(R.string.following) else stringResource(R.string.follow),
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                if (reel.caption.isNotBlank()) {
                                    Text(
                                        text = reel.caption,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                if (reel.hashtags.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = reel.hashtags.joinToString(" ") { "#$it" },
                                        color = Color(0xFFA7B8FF),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.Black.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MusicNote,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = reel.audioTitle,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall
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

    val currentReel = commentingReel
    if (currentReel != null) {
        CommentsBottomSheet(
            comments = activeComments,
            onDismiss = {
                commentingReel = null
                onCloseComments()
            },
            onSendComment = { text -> onSendComment(currentReel, text) }
        )
    }

    val repId = reportingReelId
    if (repId != null) {
        ReportContentDialog(
            targetType = "REEL",
            onDismiss = { reportingReelId = null },
            onSubmit = { reason, details ->
                onReportReel(repId, reason, details)
                reportingReelId = null
            }
        )
    }
}
