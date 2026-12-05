package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.core.AppLanguage
import com.example.data.AiRepository
import com.example.data.FeedRepository
import com.example.data.MessagingAndCommunityRepository
import com.example.data.UserRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.model.Post
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.auth.ProfileSetupScreen
import com.example.ui.auth.WelcomeAuthScreen
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.EmptyStateCard
import com.example.ui.create.CreateScreen
import com.example.ui.explore.ExploreScreen
import com.example.ui.home.HomeScreen
import com.example.ui.messaging.ChatDetailScreen
import com.example.ui.messaging.ChatsListScreen
import com.example.ui.notifications.NotificationsScreen
import com.example.ui.profile.AccountSettingsScreen
import com.example.ui.profile.MyProfileScreen
import com.example.ui.profile.PublicProfileScreen
import com.example.ui.reels.ReelsScreen
import com.example.viewmodel.CreateViewModel
import com.example.viewmodel.FeedViewModel
import com.example.viewmodel.MessagingViewModel
import com.example.viewmodel.SessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val CREATE = "create"
    const val REELS = "reels"
    const val PROFILE = "profile"
    const val MESSAGES = "messages"
    const val CHAT_DETAIL = "chat/{chatId}"
    const val NOTIFICATIONS = "notifications"
    const val SETTINGS = "settings"
    const val USER_PROFILE = "user/{userId}"
}

@Composable
fun AppNavigation(
    selectedLanguage: AppLanguage,
    darkModeOverride: Boolean?,
    onLanguageChanged: (AppLanguage) -> Unit,
    onDarkModeChanged: (Boolean?) -> Unit,
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        WelcomeAuthScreen(
            selectedLanguage = selectedLanguage,
            onLanguageSelected = onLanguageChanged,
            onAuthSuccess = {}
        )
    } else {
        key(user.uid) {
            AuthenticatedAppShell(
                currentUserId = user.uid,
                firebaseDisplayName = user.displayName.orEmpty(),
                firebaseEmail = user.email.orEmpty(),
                firebasePhotoUrl = user.photoUrl?.toString().orEmpty(),
                selectedLanguage = selectedLanguage,
                darkModeOverride = darkModeOverride,
                onLanguageChanged = onLanguageChanged,
                onDarkModeChanged = onDarkModeChanged
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    firebaseDisplayName: String,
    firebaseEmail: String,
    firebasePhotoUrl: String,
    selectedLanguage: AppLanguage,
    darkModeOverride: Boolean?,
    onLanguageChanged: (AppLanguage) -> Unit,
    onDarkModeChanged: (Boolean?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val sessionVm: SessionViewModel = viewModel(
        key = "session_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                SessionViewModel(UserRepository(db), currentUserId)
            }
        }
    )

    val profileState by sessionVm.currentUserProfile.collectAsStateWithLifecycle()

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    title = "Profile Load Error",
                    subtitle = state.message,
                    actionLabel = stringResource(R.string.sign_out),
                    onAction = {
                        signOutUser(credentialManager, scope)
                    }
                )
            }
        }
        is UiState.Success -> {
            val userProfile = state.data
            if (userProfile == null) {
                ProfileSetupScreen(
                    initialName = firebaseDisplayName,
                    initialEmail = firebaseEmail,
                    initialPhotoUrl = firebasePhotoUrl,
                    selectedLanguage = selectedLanguage,
                    onLanguageSelected = onLanguageChanged,
                    onCompleteSetup = { uname, dName, bio, langCode, isBiz, bizCat, avBase64 ->
                        sessionVm.createInitialProfile(
                            username = uname,
                            displayName = dName,
                            bio = bio,
                            preferredLanguage = langCode,
                            businessPage = isBiz,
                            businessCategory = bizCat,
                            avatarUrl = firebasePhotoUrl,
                            avatarBase64 = avBase64,
                            email = firebaseEmail
                        )
                    }
                )
            } else {
                MainSocialScaffold(
                    currentUser = userProfile,
                    sessionVm = sessionVm,
                    selectedLanguage = selectedLanguage,
                    darkModeOverride = darkModeOverride,
                    onLanguageChanged = { lang ->
                        onLanguageChanged(lang)
                        sessionVm.updatePreferredLanguage(lang.code)
                    },
                    onDarkModeChanged = onDarkModeChanged,
                    onSignOut = {
                        scope.launch {
                            sessionVm.markOfflineBeforeSignOut()
                            signOutUser(credentialManager, scope)
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainSocialScaffold(
    currentUser: UserProfile,
    sessionVm: SessionViewModel,
    selectedLanguage: AppLanguage,
    darkModeOverride: Boolean?,
    onLanguageChanged: (AppLanguage) -> Unit,
    onDarkModeChanged: (Boolean?) -> Unit,
    onSignOut: () -> Unit
) {
    val uid = currentUser.userId
    val feedVm: FeedViewModel = viewModel(
        key = "feed_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                FeedViewModel(FeedRepository(db), MessagingAndCommunityRepository(db), uid)
            }
        }
    )
    val createVm: CreateViewModel = viewModel(
        key = "create_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CreateViewModel(FeedRepository(db), AiRepository())
            }
        }
    )
    val msgVm: MessagingViewModel = viewModel(
        key = "msg_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MessagingViewModel(MessagingAndCommunityRepository(db), AiRepository(), uid)
            }
        }
    )

    val postsState by feedVm.postsState.collectAsStateWithLifecycle()
    val myPosts by feedVm.myPostsState.collectAsStateWithLifecycle()
    val stories by feedVm.storiesState.collectAsStateWithLifecycle()
    val reelsState by feedVm.reelsState.collectAsStateWithLifecycle()
    val userLikes by feedVm.userLikes.collectAsStateWithLifecycle()
    val groups by feedVm.groupsState.collectAsStateWithLifecycle()
    val activeComments by feedVm.activeComments.collectAsStateWithLifecycle()
    val isRefreshing by feedVm.isRefreshing.collectAsStateWithLifecycle()
    val feedStatus by feedVm.statusMessage.collectAsStateWithLifecycle()

    val privateSettings by sessionVm.privateSettings.collectAsStateWithLifecycle()
    val publicUsers by sessionVm.publicUsers.collectAsStateWithLifecycle()
    val followingIds by sessionVm.followingIds.collectAsStateWithLifecycle()
    val followersList by sessionVm.followersList.collectAsStateWithLifecycle()
    val followingList by sessionVm.followingList.collectAsStateWithLifecycle()
    val savedPostIds by sessionVm.savedPostIds.collectAsStateWithLifecycle()
    val sessionStatus by sessionVm.actionMessage.collectAsStateWithLifecycle()

    val aiState by createVm.aiState.collectAsStateWithLifecycle()
    val publishState by createVm.publishState.collectAsStateWithLifecycle()

    val chatsState by msgVm.chatsState.collectAsStateWithLifecycle()
    val notificationsState by msgVm.notificationsState.collectAsStateWithLifecycle()
    val chatMessages by msgVm.messagesState.collectAsStateWithLifecycle()
    val smartReplies by msgVm.smartReplies.collectAsStateWithLifecycle()
    val isLoadingReplies by msgVm.isLoadingReplies.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedStatus) {
        feedStatus?.let {
            snackbarHostState.showSnackbar(it)
            feedVm.clearStatusMessage()
        }
    }
    LaunchedEffect(sessionStatus) {
        sessionStatus?.let {
            snackbarHostState.showSnackbar(it)
            sessionVm.clearMessage()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var createInitialTab by remember { mutableIntStateOf(0) }
    var exploreHashtagQuery by remember { mutableStateOf("") }
    var modalCommentPost by remember { mutableStateOf<Post?>(null) }

    val blockedSet = remember(privateSettings) { privateSettings?.blockedUserIds.orEmpty().toSet() }
    val unreadNotificationsCount = remember(notificationsState) {
        (notificationsState as? UiState.Success)?.data?.count { !it.seen } ?: 0
    }
    val chatsCount = remember(chatsState) {
        (chatsState as? UiState.Success)?.data?.size ?: 0
    }

    val topLevelRoutes = setOf(Routes.HOME, Routes.EXPLORE, Routes.CREATE, Routes.REELS, Routes.PROFILE)
    val showMainChrome = currentRoute in topLevelRoutes

    val navItems = listOf(
        Triple(Routes.HOME, R.string.nav_home, Icons.Filled.Home to Icons.Outlined.Home),
        Triple(Routes.EXPLORE, R.string.nav_explore, Icons.Filled.Explore to Icons.Outlined.Explore),
        Triple(Routes.CREATE, R.string.nav_create, Icons.Filled.AddCircle to Icons.Outlined.AddCircleOutline),
        Triple(Routes.REELS, R.string.nav_reels, Icons.Filled.PlayCircle to Icons.Outlined.PlayCircleOutline),
        Triple(Routes.PROFILE, R.string.nav_profile, Icons.Filled.Person to Icons.Outlined.Person)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (showMainChrome && currentRoute != Routes.REELS) {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        actions = {
                            IconButton(
                                onClick = { navController.navigate(Routes.NOTIFICATIONS) },
                                modifier = Modifier.testTag("open_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotificationsCount > 0) {
                                            Badge { Text("$unreadNotificationsCount") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (unreadNotificationsCount > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                                        contentDescription = stringResource(R.string.notifications_title)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { navController.navigate(Routes.MESSAGES) },
                                modifier = Modifier.testTag("open_messages_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (chatsCount > 0) {
                                            Badge { Text("$chatsCount") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Message,
                                        contentDescription = stringResource(R.string.messages_title)
                                    )
                                }
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showMainChrome && !isWideScreen) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (route, labelRes, icons) ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = stringResource(labelRes)
                                    )
                                },
                                label = { Text(stringResource(labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("bottom_nav_$route")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (showMainChrome && isWideScreen) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (route, labelRes, icons) ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = stringResource(labelRes)
                                    )
                                },
                                label = { Text(stringResource(labelRes), maxLines = 1) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            currentUser = currentUser,
                            postsState = postsState,
                            stories = stories,
                            userLikes = userLikes,
                            savedPostIds = savedPostIds,
                            followingIds = followingIds,
                            blockedUserIds = blockedSet,
                            publicUsers = publicUsers,
                            activeComments = activeComments,
                            isRefreshing = isRefreshing,
                            onRefresh = feedVm::refreshFeed,
                            onLoadMore = feedVm::loadMorePosts,
                            onNavigateCreatePost = {
                                createInitialTab = 0
                                navController.navigate(Routes.CREATE)
                            },
                            onNavigateCreateStory = {
                                createInitialTab = 1
                                navController.navigate(Routes.CREATE)
                            },
                            onOpenAuthorProfile = { targetUid ->
                                if (targetUid == uid) navController.navigate(Routes.PROFILE)
                                else navController.navigate("user/$targetUid")
                            },
                            onLikePost = { post -> feedVm.toggleLikePost(post, currentUser) },
                            onOpenComments = { post -> feedVm.openComments("POST", post.id) },
                            onCloseComments = feedVm::closeComments,
                            onSendComment = { post, text ->
                                feedVm.addComment("POST", post.id, post.authorId, post.commentsCount, currentUser, text)
                            },
                            onSharePost = feedVm::sharePost,
                            onSavePost = sessionVm::toggleSavePost,
                            onFollowAuthor = { author -> sessionVm.toggleFollow(currentUser, author) },
                            onHashtagClick = { tag ->
                                exploreHashtagQuery = "#$tag"
                                navController.navigate(Routes.EXPLORE)
                            },
                            onDeletePost = feedVm::deletePost,
                            onBlockAuthor = sessionVm::blockUser,
                            onReport = feedVm::submitReport,
                            onMarkStoryViewed = feedVm::markStoryViewed,
                            onReactStory = { story, reaction -> feedVm.reactToStory(story, currentUser, reaction) }
                        )
                    }

                    composable(Routes.EXPLORE) {
                        ExploreScreen(
                            currentUser = currentUser,
                            initialHashtagQuery = exploreHashtagQuery,
                            publicUsers = publicUsers,
                            postsState = postsState,
                            groups = groups,
                            followingIds = followingIds,
                            userLikes = userLikes,
                            savedPostIds = savedPostIds,
                            blockedUserIds = blockedSet,
                            onClearInitialHashtag = { exploreHashtagQuery = "" },
                            onOpenProfile = { targetUid ->
                                if (targetUid == uid) navController.navigate(Routes.PROFILE)
                                else navController.navigate("user/$targetUid")
                            },
                            onFollowUser = { target -> sessionVm.toggleFollow(currentUser, target) },
                            onLikePost = { post -> feedVm.toggleLikePost(post, currentUser) },
                            onOpenComments = { post ->
                                modalCommentPost = post
                                feedVm.openComments("POST", post.id)
                            },
                            onSharePost = feedVm::sharePost,
                            onSavePost = sessionVm::toggleSavePost,
                            onDeletePost = feedVm::deletePost,
                            onBlockAuthor = sessionVm::blockUser,
                            onReportPost = { postId -> feedVm.submitReport(postId, "POST", "Reported from Explore", "") },
                            onCreateGroup = { name, desc, cat, type ->
                                feedVm.createGroup(currentUser, name, desc, cat, type, "")
                            },
                            onToggleGroupMembership = feedVm::toggleGroupMembership
                        )
                    }

                    composable(Routes.CREATE) {
                        CreateScreen(
                            currentUser = currentUser,
                            currentLanguage = selectedLanguage,
                            initialTab = createInitialTab,
                            aiState = aiState,
                            publishState = publishState,
                            onRunAi = createVm::runAiAssistant,
                            onClearAi = createVm::clearAiState,
                            onPublishPost = { text, mType, mUrl, b64, tags, vis ->
                                createVm.publishPost(currentUser, text, mType, mUrl, b64, tags, vis)
                            },
                            onPublishStory = { mType, mUrl, b64, cap, bg ->
                                createVm.publishStory(currentUser, mType, mUrl, b64, cap, bg)
                            },
                            onPublishReel = { vUrl, thumb, cap, audio, tags ->
                                createVm.publishReel(currentUser, vUrl, thumb, cap, audio, tags)
                            },
                            onPublishCompleted = { tab ->
                                createVm.clearPublishState()
                                val dest = if (tab == 2) Routes.REELS else Routes.HOME
                                navController.navigate(dest) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(Routes.REELS) {
                        ReelsScreen(
                            currentUser = currentUser,
                            reelsState = reelsState,
                            userLikes = userLikes,
                            followingIds = followingIds,
                            blockedUserIds = blockedSet,
                            publicUsers = publicUsers,
                            activeComments = activeComments,
                            onNavigateCreateReel = {
                                createInitialTab = 2
                                navController.navigate(Routes.CREATE)
                            },
                            onOpenAuthorProfile = { targetUid ->
                                if (targetUid == uid) navController.navigate(Routes.PROFILE)
                                else navController.navigate("user/$targetUid")
                            },
                            onFollowAuthor = { author -> sessionVm.toggleFollow(currentUser, author) },
                            onLikeReel = feedVm::toggleLikeReel,
                            onOpenComments = { reel -> feedVm.openComments("REEL", reel.id) },
                            onCloseComments = feedVm::closeComments,
                            onSendComment = { reel, text ->
                                feedVm.addComment("REEL", reel.id, reel.authorId, reel.commentsCount, currentUser, text)
                            },
                            onShareReel = feedVm::shareReel,
                            onTrackReelView = feedVm::trackReelView,
                            onReportReel = { reelId, reason, details ->
                                feedVm.submitReport(reelId, "REEL", reason, details)
                            }
                        )
                    }

                    composable(Routes.PROFILE) {
                        val publicPosts = (postsState as? UiState.Success)?.data.orEmpty()
                        val mergedPosts = remember(myPosts, publicPosts) {
                            (myPosts + publicPosts).distinctBy { it.id }
                        }
                        MyProfileScreen(
                            currentUser = currentUser,
                            allPosts = mergedPosts,
                            savedPostIds = savedPostIds,
                            userLikes = userLikes,
                            followersList = followersList,
                            followingList = followingList,
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onEditProfile = { dName, uname, bio, av, cov, biz, cat ->
                                sessionVm.updateProfile(
                                    displayName = dName,
                                    username = uname,
                                    bio = bio,
                                    avatarBase64 = av,
                                    coverBase64 = cov,
                                    privateAccount = currentUser.privateAccount,
                                    businessPage = biz,
                                    businessCategory = cat,
                                    preferredLanguage = selectedLanguage.code
                                )
                            },
                            onLikePost = { post -> feedVm.toggleLikePost(post, currentUser) },
                            onOpenComments = { post ->
                                modalCommentPost = post
                                feedVm.openComments("POST", post.id)
                            },
                            onSharePost = feedVm::sharePost,
                            onSavePost = sessionVm::toggleSavePost,
                            onDeletePost = feedVm::deletePost,
                            onHashtagClick = { tag ->
                                exploreHashtagQuery = "#$tag"
                                navController.navigate(Routes.EXPLORE)
                            },
                            onOpenAuthorProfile = { targetUid ->
                                if (targetUid != uid) navController.navigate("user/$targetUid")
                            }
                        )
                    }

                    composable(Routes.MESSAGES) {
                        ChatsListScreen(
                            currentUser = currentUser,
                            chatsState = chatsState,
                            publicUsers = publicUsers.filter { it.userId !in blockedSet },
                            onBack = { navController.popBackStack() },
                            onOpenChat = { chatId ->
                                msgVm.selectChat(chatId)
                                navController.navigate("chat/$chatId")
                            },
                            onStartDirectChat = { otherUser ->
                                msgVm.openDirectChat(currentUser, otherUser) { chatId ->
                                    navController.navigate("chat/$chatId")
                                }
                            },
                            onCreateGroupChat = { title, members ->
                                msgVm.createGroupChat(currentUser, title, members) { chatId ->
                                    navController.navigate("chat/$chatId")
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.CHAT_DETAIL,
                        arguments = listOf(navArgument("chatId") { type = NavType.StringType })
                    ) { entry ->
                        val chatId = entry.arguments?.getString("chatId").orEmpty()
                        LaunchedEffect(chatId) { msgVm.selectChat(chatId) }
                        val chatRoom = (chatsState as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
                        if (chatRoom != null) {
                            ChatDetailScreen(
                                chat = chatRoom,
                                currentUser = currentUser,
                                currentLanguage = selectedLanguage,
                                messages = chatMessages,
                                publicUsers = publicUsers,
                                smartReplies = smartReplies,
                                isLoadingReplies = isLoadingReplies,
                                onBack = { navController.popBackStack() },
                                onSendMessage = { mType, text, mUrl, b64, dur ->
                                    msgVm.sendMessage(chatRoom, currentUser, mType, text, mUrl, b64, dur)
                                },
                                onSetTyping = { typing -> msgVm.setTyping(chatId, typing) },
                                onMarkMessagesRead = msgVm::markMessagesRead,
                                onRequestSmartReplies = {
                                    msgVm.requestSmartReplies(chatMessages, selectedLanguage.displayName)
                                }
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    composable(Routes.NOTIFICATIONS) {
                        NotificationsScreen(
                            notificationsState = notificationsState,
                            onBack = { navController.popBackStack() },
                            onNotificationClick = { notif ->
                                msgVm.markNotificationSeen(notif.id)
                                when (notif.type) {
                                    "MESSAGE" -> if (notif.targetId.isNotBlank()) {
                                        msgVm.selectChat(notif.targetId)
                                        navController.navigate("chat/${notif.targetId}")
                                    }
                                    "FOLLOW" -> if (notif.actorId.isNotBlank()) {
                                        navController.navigate("user/${notif.actorId}")
                                    }
                                    else -> navController.navigate(Routes.HOME)
                                }
                            },
                            onMarkAllRead = msgVm::markAllNotificationsSeen
                        )
                    }

                    composable(Routes.SETTINGS) {
                        AccountSettingsScreen(
                            currentUser = currentUser,
                            privateSettings = privateSettings,
                            publicUsers = publicUsers,
                            selectedLanguage = selectedLanguage,
                            darkModeOverride = darkModeOverride,
                            onBack = { navController.popBackStack() },
                            onLanguageSelected = onLanguageChanged,
                            onDarkModeChanged = onDarkModeChanged,
                            onSavePrivacy = sessionVm::updatePrivacy,
                            onUnblockUser = sessionVm::unblockUser,
                            onSignOut = onSignOut
                        )
                    }

                    composable(
                        route = Routes.USER_PROFILE,
                        arguments = listOf(navArgument("userId") { type = NavType.StringType })
                    ) { entry ->
                        val targetUid = entry.arguments?.getString("userId").orEmpty()
                        val targetUser = publicUsers.firstOrNull { it.userId == targetUid }
                            ?: UserProfile(userId = targetUid, displayName = "Member", username = targetUid.take(8))
                        val allPosts = (postsState as? UiState.Success)?.data.orEmpty()
                        PublicProfileScreen(
                            targetUser = targetUser,
                            currentUser = currentUser,
                            posts = allPosts,
                            isFollowing = targetUid in followingIds,
                            isBlocked = targetUid in blockedSet,
                            userLikes = userLikes,
                            savedPostIds = savedPostIds,
                            onBack = { navController.popBackStack() },
                            onFollowToggle = { sessionVm.toggleFollow(currentUser, targetUser) },
                            onMessageUser = {
                                msgVm.openDirectChat(currentUser, targetUser) { chatId ->
                                    navController.navigate("chat/$chatId")
                                }
                            },
                            onBlockToggle = {
                                if (targetUid in blockedSet) sessionVm.unblockUser(targetUid)
                                else sessionVm.blockUser(targetUid)
                            },
                            onReportUser = { reason, details ->
                                feedVm.submitReport(targetUid, "USER", reason, details)
                            },
                            onLikePost = { post -> feedVm.toggleLikePost(post, currentUser) },
                            onOpenComments = { post ->
                                modalCommentPost = post
                                feedVm.openComments("POST", post.id)
                            },
                            onSharePost = feedVm::sharePost,
                            onSavePost = sessionVm::toggleSavePost,
                            onHashtagClick = { tag ->
                                exploreHashtagQuery = "#$tag"
                                navController.navigate(Routes.EXPLORE)
                            }
                        )
                    }
                }
            }
        }

        val activeModalPost = modalCommentPost
        if (activeModalPost != null) {
            CommentsBottomSheet(
                comments = activeComments,
                onDismiss = {
                    modalCommentPost = null
                    feedVm.closeComments()
                },
                onSendComment = { text ->
                    feedVm.addComment(
                        "POST",
                        activeModalPost.id,
                        activeModalPost.authorId,
                        activeModalPost.commentsCount,
                        currentUser,
                        text
                    )
                }
            )
        }
    }
}
