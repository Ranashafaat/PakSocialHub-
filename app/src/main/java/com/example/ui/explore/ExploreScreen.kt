package com.example.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CommunityGroup
import com.example.model.Post
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarImage
import com.example.ui.components.BusinessBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PostCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    currentUser: UserProfile,
    initialHashtagQuery: String,
    publicUsers: List<UserProfile>,
    postsState: UiState<List<Post>>,
    groups: List<CommunityGroup>,
    followingIds: Set<String>,
    userLikes: Map<String, String>,
    savedPostIds: Set<String>,
    blockedUserIds: Set<String>,
    onClearInitialHashtag: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onFollowUser: (UserProfile) -> Unit,
    onLikePost: (Post) -> Unit,
    onOpenComments: (Post) -> Unit,
    onSharePost: (Post) -> Unit,
    onSavePost: (String) -> Unit,
    onDeletePost: (Post) -> Unit,
    onBlockAuthor: (String) -> Unit,
    onReportPost: (String) -> Unit,
    onCreateGroup: (name: String, description: String, category: String, groupType: String) -> Unit,
    onToggleGroupMembership: (CommunityGroup) -> Unit
) {
    var searchQuery by remember(initialHashtagQuery) { mutableStateOf(initialHashtagQuery) }
    var selectedSection by remember { mutableStateOf(0) } // 0 = Discover, 1 = People, 2 = Groups & Pages
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    val allPosts = (postsState as? UiState.Success)?.data.orEmpty().filter { it.authorId !in blockedUserIds }
    val trendingTags = remember(allPosts) {
        val fromPosts = allPosts.flatMap { it.hashtags }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(8)
        if (fromPosts.isNotEmpty()) fromPosts else listOf("PakSocialHub", "Pakistan", "TechPK", "Food", "Travel", "Cricket")
    }

    val cleanQuery = searchQuery.trim().removePrefix("#").lowercase()
    val filteredUsers = remember(publicUsers, cleanQuery, blockedUserIds) {
        publicUsers.filter { u ->
            u.userId !in blockedUserIds &&
                (cleanQuery.isBlank() ||
                    u.displayName.lowercase().contains(cleanQuery) ||
                    u.username.lowercase().contains(cleanQuery) ||
                    u.bio.lowercase().contains(cleanQuery))
        }
    }
    val filteredPosts = remember(allPosts, cleanQuery) {
        allPosts.filter { p ->
            cleanQuery.isBlank() ||
                p.text.lowercase().contains(cleanQuery) ||
                p.authorName.lowercase().contains(cleanQuery) ||
                p.hashtags.any { it.lowercase().contains(cleanQuery) }
        }
    }
    val filteredGroups = remember(groups, cleanQuery) {
        groups.filter { g ->
            cleanQuery.isBlank() ||
                g.name.lowercase().contains(cleanQuery) ||
                g.category.lowercase().contains(cleanQuery) ||
                g.description.lowercase().contains(cleanQuery)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    if (it.isBlank()) onClearInitialHashtag()
                },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            onClearInitialHashtag()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("explore_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Posts", "People", "Groups & Pages").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedSection == idx,
                        onClick = { selectedSection = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3)
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (selectedSection == 0) {
                item(key = "hashtags_row") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        trendingTags.forEach { tag ->
                            FilterChip(
                                selected = cleanQuery == tag.lowercase(),
                                onClick = {
                                    searchQuery = if (cleanQuery == tag.lowercase()) "" else "#$tag"
                                },
                                label = { Text("#$tag") }
                            )
                        }
                    }
                }
                if (filteredPosts.isEmpty()) {
                    item(key = "no_posts") {
                        EmptyStateCard(
                            title = "No matching posts",
                            subtitle = "Try another keyword or hashtag."
                        )
                    }
                } else {
                    items(filteredPosts, key = { it.id }) { post ->
                        val authorObj = publicUsers.firstOrNull { it.userId == post.authorId }
                            ?: UserProfile(userId = post.authorId, displayName = post.authorName, username = post.authorUsername)
                        PostCard(
                            post = post,
                            currentUserId = currentUser.userId,
                            isLiked = userLikes.containsKey(post.id),
                            isSaved = post.id in savedPostIds,
                            isFollowingAuthor = post.authorId in followingIds,
                            onAuthorClick = onOpenProfile,
                            onLikeClick = { onLikePost(post) },
                            onCommentClick = { onOpenComments(post) },
                            onShareClick = { onSharePost(post) },
                            onSaveClick = { onSavePost(post.id) },
                            onFollowClick = { onFollowUser(authorObj) },
                            onHashtagClick = { tag -> searchQuery = "#$tag" },
                            onDeleteClick = { onDeletePost(post) },
                            onReportClick = { onReportPost(post.id) },
                            onBlockAuthorClick = { onBlockAuthor(post.authorId) }
                        )
                    }
                }
            } else if (selectedSection == 1) {
                if (filteredUsers.isEmpty()) {
                    item(key = "no_users") {
                        EmptyStateCard(
                            title = "No people found",
                            subtitle = "Search by name, handle, or bio."
                        )
                    }
                } else {
                    items(filteredUsers, key = { it.userId }) { user ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProfile(user.userId) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                AvatarImage(
                                    avatarData = user.avatarBase64.ifBlank { user.avatarUrl },
                                    displayName = user.displayName,
                                    size = 50.dp,
                                    showOnlineDot = true,
                                    online = user.online
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = user.displayName,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (user.businessPage) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            BusinessBadge()
                                        }
                                    }
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (user.bio.isNotBlank()) {
                                        Text(
                                            text = user.bio,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (user.userId != currentUser.userId) {
                                    val isFollowing = user.userId in followingIds
                                    OutlinedButton(onClick = { onFollowUser(user) }) {
                                        Text(if (isFollowing) stringResource(R.string.following) else stringResource(R.string.follow))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "create_group_cta") {
                    Button(
                        onClick = { showCreateGroupDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create Group or Business Page")
                    }
                }
                if (filteredGroups.isEmpty()) {
                    item(key = "no_groups") {
                        EmptyStateCard(
                            title = stringResource(R.string.groups_pages_title),
                            subtitle = "Launch a community group or business page for your audience."
                        )
                    }
                } else {
                    items(filteredGroups, key = { it.id }) { group ->
                        val isMember = currentUser.userId in group.memberIds
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    imageVector = if (group.groupType == "BUSINESS_PAGE") Icons.Filled.Storefront else Icons.Filled.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(group.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${if (group.groupType == "BUSINESS_PAGE") "Business Page" else "Community Group"} • ${group.category} • ${group.membersCount} members",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (group.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(group.description, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { onToggleGroupMembership(group) },
                                    enabled = group.ownerId != currentUser.userId
                                ) {
                                    Text(
                                        when {
                                            group.ownerId == currentUser.userId -> "Owner"
                                            isMember -> "Joined"
                                            else -> "Join"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, desc, cat, type ->
                onCreateGroup(name, desc, cat, type)
                showCreateGroupDialog = false
            }
        )
    }
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, category: String, groupType: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Community") }
    var groupType by remember { mutableStateOf("GROUP") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Group / Business Page") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = groupType == "GROUP",
                        onClick = { groupType = "GROUP" },
                        label = { Text("Group") }
                    )
                    FilterChip(
                        selected = groupType == "BUSINESS_PAGE",
                        onClick = { groupType = "BUSINESS_PAGE" },
                        label = { Text("Business Page") }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description, category, groupType) },
                enabled = name.trim().length >= 2
            ) {
                Text(stringResource(R.string.publish))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
