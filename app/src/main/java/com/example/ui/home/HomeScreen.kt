package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Comment
import com.example.model.Post
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarImage
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PostCard
import com.example.ui.components.ReportContentDialog
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.VividPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    currentUser: UserProfile,
    postsState: UiState<List<Post>>,
    stories: List<Story>,
    userLikes: Map<String, String>,
    savedPostIds: Set<String>,
    followingIds: Set<String>,
    blockedUserIds: Set<String>,
    publicUsers: List<UserProfile>,
    activeComments: List<Comment>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onNavigateCreatePost: () -> Unit,
    onNavigateCreateStory: () -> Unit,
    onOpenAuthorProfile: (String) -> Unit,
    onLikePost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onCloseComments: () -> Unit,
    onSendComment: (Post, String) -> Unit,
    onSharePost: (Post) -> Unit,
    onSavePost: (String) -> Unit,
    onFollowAuthor: (UserProfile) -> Unit,
    onHashtagClick: (String) -> Unit,
    onDeletePost: (Post) -> Unit,
    onBlockAuthor: (String) -> Unit,
    onReport: (targetId: String, targetType: String, reason: String, details: String) -> Unit,
    onMarkStoryViewed: (Story) -> Unit,
    onReactStory: (Story, String) -> Unit
) {
    var commentingPost by remember { mutableStateOf<Post?>(null) }
    var reportingTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var activeStoryIndex by remember { mutableStateOf<Int?>(null) }

    val visibleStories = remember(stories, blockedUserIds) {
        stories.filter { it.authorId !in blockedUserIds }
    }

    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 2
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "stories_tray") {
                StoriesTray(
                    currentUser = currentUser,
                    stories = visibleStories,
                    onAddStoryClick = onNavigateCreateStory,
                    onStoryClick = { idx -> activeStoryIndex = idx }
                )
            }

            when (postsState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "error") {
                        EmptyStateCard(
                            title = "Could not load feed",
                            subtitle = postsState.message,
                            actionLabel = stringResource(R.string.retry),
                            onAction = onRefresh
                        )
                    }
                }
                is UiState.Success -> {
                    val filteredPosts = postsState.data.filter { it.authorId !in blockedUserIds }
                    if (filteredPosts.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateCard(
                                title = stringResource(R.string.feed_empty_title),
                                subtitle = stringResource(R.string.feed_empty_subtitle),
                                actionLabel = stringResource(R.string.create_post_cta),
                                onAction = onNavigateCreatePost
                            )
                        }
                    } else {
                        items(filteredPosts, key = { it.id }) { post ->
                            val authorObj = publicUsers.firstOrNull { it.userId == post.authorId }
                                ?: UserProfile(
                                    userId = post.authorId,
                                    displayName = post.authorName,
                                    username = post.authorUsername,
                                    avatarUrl = post.authorAvatar
                                )
                            PostCard(
                                post = post,
                                currentUserId = currentUser.userId,
                                isLiked = userLikes.containsKey(post.id),
                                isSaved = post.id in savedPostIds,
                                isFollowingAuthor = post.authorId in followingIds,
                                onAuthorClick = onOpenAuthorProfile,
                                onLikeClick = { onLikePost(post) },
                                onCommentClick = {
                                    commentingPost = post
                                    onOpenComments(post)
                                },
                                onShareClick = { onSharePost(post) },
                                onSaveClick = { onSavePost(post.id) },
                                onFollowClick = { onFollowAuthor(authorObj) },
                                onHashtagClick = onHashtagClick,
                                onDeleteClick = { onDeletePost(post) },
                                onReportClick = { reportingTarget = post.id to "POST" },
                                onBlockAuthorClick = { onBlockAuthor(post.authorId) }
                            )
                        }
                    }
                }
            }
        }
    }

    val currentCommentPost = commentingPost
    if (currentCommentPost != null) {
        CommentsBottomSheet(
            comments = activeComments,
            onDismiss = {
                commentingPost = null
                onCloseComments()
            },
            onSendComment = { text ->
                onSendComment(currentCommentPost, text)
            }
        )
    }

    val reportPair = reportingTarget
    if (reportPair != null) {
        ReportContentDialog(
            targetType = reportPair.second,
            onDismiss = { reportingTarget = null },
            onSubmit = { reason, details ->
                onReport(reportPair.first, reportPair.second, reason, details)
                reportingTarget = null
            }
        )
    }

    val storyIdx = activeStoryIndex
    if (storyIdx != null && storyIdx in visibleStories.indices) {
        StoryViewerDialog(
            stories = visibleStories,
            initialIndex = storyIdx,
            currentUserId = currentUser.userId,
            publicUsers = publicUsers,
            onDismiss = { activeStoryIndex = null },
            onMarkViewed = onMarkStoryViewed,
            onReact = onReactStory
        )
    }
}

@Composable
private fun StoriesTray(
    currentUser: UserProfile,
    stories: List<Story>,
    onAddStoryClick: () -> Unit,
    onStoryClick: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                text = stringResource(R.string.stories_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "add_story") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(72.dp)
                            .clickable(onClick = onAddStoryClick)
                            .testTag("add_story_button")
                    ) {
                        Box(modifier = Modifier.size(64.dp)) {
                            AvatarImage(
                                avatarData = currentUser.avatarBase64.ifBlank { currentUser.avatarUrl },
                                displayName = currentUser.displayName,
                                size = 64.dp
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(RoyalBlue)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.add_story),
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.add_story),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                items(stories.size, key = { idx -> stories[idx].id }) { index ->
                    val story = stories[index]
                    val seen = currentUser.userId in story.viewerIds
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(72.dp)
                            .clickable { onStoryClick(index) }
                            .testTag("story_item_${story.id}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(68.dp)
                                .border(
                                    width = 2.5.dp,
                                    brush = if (seen) {
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.outline,
                                                MaterialTheme.colorScheme.outline
                                            )
                                        )
                                    } else {
                                        Brush.linearGradient(listOf(RoyalBlue, VividPurple))
                                    },
                                    shape = CircleShape
                                )
                                .padding(4.dp)
                        ) {
                            AvatarImage(
                                avatarData = story.authorAvatar,
                                displayName = story.authorName,
                                size = 58.dp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = story.authorName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
