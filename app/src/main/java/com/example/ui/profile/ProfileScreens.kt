package com.example.ui.profile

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.MediaUtils
import com.example.model.FollowRecord
import com.example.model.Post
import com.example.model.UserPrivateSettings
import com.example.model.UserProfile
import com.example.ui.components.AvatarImage
import com.example.ui.components.BusinessBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaContentImage
import com.example.ui.components.PostCard
import com.example.ui.components.ReportContentDialog
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.VividPurple
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyProfileScreen(
    currentUser: UserProfile,
    allPosts: List<Post>,
    savedPostIds: Set<String>,
    userLikes: Map<String, String>,
    followersList: List<FollowRecord>,
    followingList: List<FollowRecord>,
    onOpenSettings: () -> Unit,
    onEditProfile: (
        displayName: String,
        username: String,
        bio: String,
        avatarBase64: String?,
        coverBase64: String?,
        businessPage: Boolean,
        businessCategory: String
    ) -> Unit,
    onLikePost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onSharePost: (Post) -> Unit,
    onSavePost: (String) -> Unit,
    onDeletePost: (Post) -> Unit,
    onHashtagClick: (String) -> Unit,
    onOpenAuthorProfile: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = My Posts, 1 = Saved
    var showEditDialog by remember { mutableStateOf(false) }
    var followModalMode by remember { mutableStateOf<String?>(null) } // "FOLLOWERS" or "FOLLOWING"

    val myPosts = remember(allPosts, currentUser.userId) {
        allPosts.filter { it.authorId == currentUser.userId }
    }
    val savedPosts = remember(allPosts, savedPostIds) {
        allPosts.filter { it.id in savedPostIds }
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        item(key = "profile_header") {
            ProfileHeaderCard(
                user = currentUser,
                postsCount = myPosts.size.toLong(),
                isOwnProfile = true,
                isFollowing = false,
                onFollowersClick = { followModalMode = "FOLLOWERS" },
                onFollowingClick = { followModalMode = "FOLLOWING" },
                primaryAction = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.weight(1f).testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.edit_profile))
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                        }
                    }
                }
            )
        }

        item(key = "profile_tabs") {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("${stringResource(R.string.posts)} (${myPosts.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${stringResource(R.string.saved_posts)} (${savedPosts.size})") }
                )
            }
        }

        val displayed = if (selectedTab == 0) myPosts else savedPosts
        if (displayed.isEmpty()) {
            item(key = "empty_profile_posts") {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        title = if (selectedTab == 0) "No posts yet" else "No saved posts",
                        subtitle = if (selectedTab == 0) "Share your thoughts or photos from the Create tab."
                        else "Bookmark posts you love to revisit them anytime."
                    )
                }
            }
        } else {
            items(displayed, key = { it.id }) { post ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PostCard(
                        post = post,
                        currentUserId = currentUser.userId,
                        isLiked = userLikes.containsKey(post.id),
                        isSaved = post.id in savedPostIds,
                        isFollowingAuthor = false,
                        onAuthorClick = onOpenAuthorProfile,
                        onLikeClick = { onLikePost(post) },
                        onCommentClick = { onOpenComments(post) },
                        onShareClick = { onSharePost(post) },
                        onSaveClick = { onSavePost(post.id) },
                        onFollowClick = {},
                        onHashtagClick = onHashtagClick,
                        onDeleteClick = { onDeletePost(post) },
                        onReportClick = {},
                        onBlockAuthorClick = {}
                    )
                }
            }
        }
    }

    if (showEditDialog) {
        EditProfileDialog(
            user = currentUser,
            onDismiss = { showEditDialog = false },
            onSave = { name, uname, bio, av, cov, biz, cat ->
                onEditProfile(name, uname, bio, av, cov, biz, cat)
                showEditDialog = false
            }
        )
    }

    val mode = followModalMode
    if (mode != null) {
        ModalBottomSheet(onDismissRequest = { followModalMode = null }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    text = if (mode == "FOLLOWERS") stringResource(R.string.followers) else stringResource(R.string.following),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                val records = if (mode == "FOLLOWERS") followersList else followingList
                if (records.isEmpty()) {
                    Text("No connections yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    records.forEach { rec ->
                        val targetId = if (mode == "FOLLOWERS") rec.followerId else rec.followingId
                        val targetName = if (mode == "FOLLOWERS") rec.followerName else rec.followingName
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    followModalMode = null
                                    onOpenAuthorProfile(targetId)
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            AvatarImage(avatarData = "", displayName = targetName, size = 38.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(targetName.ifBlank { targetId }, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileScreen(
    targetUser: UserProfile,
    currentUser: UserProfile,
    posts: List<Post>,
    isFollowing: Boolean,
    isBlocked: Boolean,
    userLikes: Map<String, String>,
    savedPostIds: Set<String>,
    onBack: () -> Unit,
    onFollowToggle: () -> Unit,
    onMessageUser: () -> Unit,
    onBlockToggle: () -> Unit,
    onReportUser: (reason: String, details: String) -> Unit,
    onLikePost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onSharePost: (Post) -> Unit,
    onSavePost: (String) -> Unit,
    onHashtagClick: (String) -> Unit
) {
    var showReportDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("@${targetUser.username}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onBlockToggle) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = stringResource(R.string.block_user),
                            tint = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { showReportDialog = true }) {
                        Icon(Icons.Filled.Flag, contentDescription = stringResource(R.string.report))
                    }
                }
            )
        }
    ) { padding ->
        val userPosts = remember(posts, targetUser.userId) {
            posts.filter { it.authorId == targetUser.userId }
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            item(key = "pub_header") {
                ProfileHeaderCard(
                    user = targetUser,
                    postsCount = userPosts.size.toLong(),
                    isOwnProfile = false,
                    isFollowing = isFollowing,
                    onFollowersClick = {},
                    onFollowingClick = {},
                    primaryAction = {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onFollowToggle,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isFollowing) stringResource(R.string.following) else stringResource(R.string.follow))
                            }
                            OutlinedButton(
                                onClick = onMessageUser,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Message")
                            }
                        }
                    }
                )
            }

            if (targetUser.privateAccount && !isFollowing) {
                item(key = "private_msg") {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            title = "Private Account",
                            subtitle = "Follow @${targetUser.username} to connect."
                        )
                    }
                }
            } else {
                items(userPosts, key = { it.id }) { post ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PostCard(
                            post = post,
                            currentUserId = currentUser.userId,
                            isLiked = userLikes.containsKey(post.id),
                            isSaved = post.id in savedPostIds,
                            isFollowingAuthor = isFollowing,
                            onAuthorClick = {},
                            onLikeClick = { onLikePost(post) },
                            onCommentClick = { onOpenComments(post) },
                            onShareClick = { onSharePost(post) },
                            onSaveClick = { onSavePost(post.id) },
                            onFollowClick = onFollowToggle,
                            onHashtagClick = onHashtagClick,
                            onDeleteClick = {},
                            onReportClick = { showReportDialog = true },
                            onBlockAuthorClick = onBlockToggle
                        )
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        ReportContentDialog(
            targetType = "USER",
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                onReportUser(reason, details)
                showReportDialog = false
            }
        )
    }
}

@Composable
private fun ProfileHeaderCard(
    user: UserProfile,
    postsCount: Long,
    isOwnProfile: Boolean,
    isFollowing: Boolean,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    primaryAction: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                if (user.coverBase64.isNotBlank() || user.coverUrl.isNotBlank()) {
                    MediaContentImage(
                        imageBase64 = user.coverBase64,
                        mediaUrl = user.coverUrl,
                        contentDescription = "Cover photo",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(listOf(RoyalBlue, VividPurple)))
                    )
                }
            }

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Box(modifier = Modifier.offset(y = (-42).dp)) {
                    AvatarImage(
                        avatarData = user.avatarBase64.ifBlank { user.avatarUrl },
                        displayName = user.displayName,
                        size = 84.dp,
                        showOnlineDot = true,
                        online = user.online
                    )
                }

                Column(modifier = Modifier.offset(y = (-28).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(user.displayName, style = MaterialTheme.typography.headlineMedium)
                        if (user.businessPage) {
                            Spacer(modifier = Modifier.width(8.dp))
                            BusinessBadge()
                        }
                    }
                    Text(
                        text = "@${user.username}" + if (user.businessCategory.isNotBlank()) " • ${user.businessCategory}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (user.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(user.bio, style = MaterialTheme.typography.bodyLarge)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceAround,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatColumn(value = postsCount, label = stringResource(R.string.posts))
                        StatColumn(
                            value = user.followersCount,
                            label = stringResource(R.string.followers),
                            modifier = Modifier.clickable(onClick = onFollowersClick)
                        )
                        StatColumn(
                            value = user.followingCount,
                            label = stringResource(R.string.following),
                            modifier = Modifier.clickable(onClick = onFollowingClick)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    primaryAction()
                }
            }
        }
    }
}

@Composable
private fun StatColumn(value: Long, label: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(6.dp)) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EditProfileDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        username: String,
        bio: String,
        avatarBase64: String?,
        coverBase64: String?,
        businessPage: Boolean,
        businessCategory: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(user.displayName) }
    var username by remember { mutableStateOf(user.username) }
    var bio by remember { mutableStateOf(user.bio) }
    var businessPage by remember { mutableStateOf(user.businessPage) }
    var businessCategory by remember { mutableStateOf(user.businessCategory) }
    var newAvatar by remember { mutableStateOf<String?>(null) }
    var newCover by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { newAvatar = MediaUtils.compressUriToBase64(context, uri) }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { newCover = MediaUtils.compressUriToBase64(context, uri) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_profile)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(if (newAvatar != null) "Avatar Ready" else "Change Avatar")
                    }
                    OutlinedButton(onClick = {
                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(if (newCover != null) "Cover Ready" else "Change Cover")
                    }
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Business Page")
                    Switch(checked = businessPage, onCheckedChange = { businessPage = it })
                }
                if (businessPage) {
                    OutlinedTextField(
                        value = businessCategory,
                        onValueChange = { businessCategory = it },
                        label = { Text("Business Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(displayName, username, bio, newAvatar, newCover, businessPage, businessCategory) },
                enabled = displayName.isNotBlank() && username.trim().length >= 3
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountSettingsScreen(
    currentUser: UserProfile,
    privateSettings: UserPrivateSettings?,
    publicUsers: List<UserProfile>,
    selectedLanguage: AppLanguage,
    darkModeOverride: Boolean?,
    onBack: () -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onDarkModeChanged: (Boolean?) -> Unit,
    onSavePrivacy: (
        privateAccount: Boolean,
        showOnlineStatus: Boolean,
        notificationsEnabled: Boolean,
        allowMessagesFromEveryone: Boolean
    ) -> Unit,
    onUnblockUser: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var privateAccount by remember(currentUser.privateAccount) { mutableStateOf(currentUser.privateAccount) }
    var showOnline by remember(privateSettings?.showOnlineStatus) {
        mutableStateOf(privateSettings?.showOnlineStatus ?: currentUser.online)
    }
    var notifEnabled by remember(privateSettings?.notificationsEnabled) {
        mutableStateOf(privateSettings?.notificationsEnabled ?: true)
    }
    var allowAllMsgs by remember(privateSettings?.allowMessagesFromEveryone) {
        mutableStateOf(privateSettings?.allowMessagesFromEveryone ?: true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.language_title), style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = lang == selectedLanguage,
                                onClick = { onLanguageSelected(lang) },
                                label = { Text("${lang.nativeName}${if (lang.isRtl) " (RTL)" else ""}") }
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.dark_mode_title), style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = darkModeOverride == true,
                            onCheckedChange = { onDarkModeChanged(it) }
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Privacy & Safety", style = MaterialTheme.typography.titleMedium)
                    SettingSwitchRow(
                        label = stringResource(R.string.private_account_title),
                        checked = privateAccount,
                        onCheckedChange = {
                            privateAccount = it
                            onSavePrivacy(privateAccount, showOnline, notifEnabled, allowAllMsgs)
                        }
                    )
                    SettingSwitchRow(
                        label = stringResource(R.string.online_status_title),
                        checked = showOnline,
                        onCheckedChange = {
                            showOnline = it
                            onSavePrivacy(privateAccount, showOnline, notifEnabled, allowAllMsgs)
                        }
                    )
                    SettingSwitchRow(
                        label = "In-app Notifications",
                        checked = notifEnabled,
                        onCheckedChange = {
                            notifEnabled = it
                            onSavePrivacy(privateAccount, showOnline, notifEnabled, allowAllMsgs)
                        }
                    )
                    SettingSwitchRow(
                        label = "Allow messages from everyone",
                        checked = allowAllMsgs,
                        onCheckedChange = {
                            allowAllMsgs = it
                            onSavePrivacy(privateAccount, showOnline, notifEnabled, allowAllMsgs)
                        }
                    )
                }
            }

            val blocked = privateSettings?.blockedUserIds.orEmpty()
            if (blocked.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.blocked_users_title), style = MaterialTheme.typography.titleMedium)
                        blocked.forEach { uid ->
                            val user = publicUsers.firstOrNull { it.userId == uid }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(user?.displayName ?: uid)
                                TextButton(onClick = { onUnblockUser(uid) }) {
                                    Text(stringResource(R.string.unblock_user))
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out))
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
