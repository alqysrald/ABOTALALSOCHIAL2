package com.influx.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.influx.app.l10n.AppStrings
import com.influx.app.l10n.LocalAppLanguage
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.screens.admin.AdminDashboardScreen
import com.influx.app.ui.screens.auth.AuthScreen
import com.influx.app.ui.screens.chat.CallLogsScreen
import com.influx.app.ui.screens.chat.CallScreen
import com.influx.app.ui.screens.chat.ChatScreen
import com.influx.app.ui.screens.chat.ConversationsScreen
import com.influx.app.ui.screens.chat.IncomingCallDialog
import com.influx.app.ui.screens.community.*
import com.influx.app.ui.screens.creator.CreatorDashboardScreen
import com.influx.app.ui.screens.discover.DiscoverScreen
import com.influx.app.ui.screens.feed.CreatePostScreen
import com.influx.app.ui.screens.feed.CreateStoryScreen
import com.influx.app.ui.screens.feed.FeedScreen
import com.influx.app.ui.screens.feed.HashtagScreen
import com.influx.app.ui.screens.feed.SinglePostScreen
import com.influx.app.ui.screens.groups.GroupDetailsScreen
import com.influx.app.ui.screens.groups.GroupsTabScreen
import com.influx.app.ui.screens.live.LiveRoomScreen
import com.influx.app.ui.screens.main.MainScreen
import com.influx.app.ui.screens.marketplace.MarketplaceScreen
import com.influx.app.ui.screens.reels.ReelsScreen
import com.influx.app.ui.screens.splash.MaintenanceScreen
import com.influx.app.ui.screens.splash.OnboardingScreen
import com.influx.app.ui.screens.splash.SplashScreen
import com.influx.app.ui.screens.user.*
import com.influx.app.ui.screens.wallet.BadgeShopScreen
import com.influx.app.ui.screens.wallet.WalletScreen
import com.influx.app.ui.screens.watch.WatchScreen
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.DynamicBrandTheme
import com.influx.app.ui.theme.InfluxTheme
import com.influx.app.ui.viewmodel.InfluxViewModel
import com.influx.app.ui.viewmodel.StartupDestination
import java.net.URLDecoder

class MainActivity : ComponentActivity() {
    private val viewModel: InfluxViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialDeepLinkPostId = extractDeepLinkPostId(intent?.data)
        com.influx.app.utils.AppNotificationManager.ensureChannels(this)
        com.influx.app.utils.AppNotificationManager.parseIntent(intent)?.let {
            viewModel.setPendingDeepLink(it)
            com.influx.app.utils.AppNotificationManager.clearIntentExtras(intent)
        }

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val brandConfig by viewModel.brandConfig.collectAsState()
            val customTypeface by viewModel.customTypeface.collectAsState()
            val language by viewModel.language.collectAsState()
            val startupState by viewModel.startupState.collectAsState()
            val appControl by viewModel.appControl.collectAsState()
            val showUpdateDialog by viewModel.showUpdateDialog.collectAsState()
            val context = LocalContext.current

            val dynamicBrandTheme = remember(brandConfig) {
                DynamicBrandTheme(
                    appName = brandConfig.appName,
                    tagline = brandConfig.tagline,
                    logoUrl = brandConfig.logoUrl,
                    primaryHex = brandConfig.primaryHex,
                    secondaryHex = brandConfig.secondaryHex,
                    accentHex = brandConfig.accentHex,
                    fontFamilyKey = brandConfig.fontFamilyKey,
                    customFontUrl = brandConfig.customFontUrl,
                    enableGradients = brandConfig.enableGradients,
                    enableWaves = brandConfig.enableWaves,
                    enableGlass = brandConfig.enableGlass
                )
            }

            InfluxTheme(
                themeMode = themeMode,
                brandTheme = dynamicBrandTheme,
                customTypeface = customTypeface
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides language.layoutDirection,
                    LocalAppLanguage provides language
                ) {
                    val authLoading by viewModel.authLoading.collectAsState()
                    val authMessage by viewModel.authMessage.collectAsState()

                    when (startupState) {
                        StartupDestination.Splash -> SplashScreen(
                            appControl = appControl,
                            showUpdateDialog = showUpdateDialog,
                            onDismissUpdate = { viewModel.dismissUpdateDialog() }
                        )
                        StartupDestination.Maintenance -> MaintenanceScreen(
                            message = appControl?.maintenanceMessage.orEmpty(),
                            onRetry = { viewModel.bootstrap() }
                        )
                        StartupDestination.Onboarding -> OnboardingScreen(
                            currentLanguage = language,
                            onLanguageChange = { viewModel.setLanguage(it) },
                            onComplete = { viewModel.completeOnboarding() }
                        )
                        StartupDestination.Auth -> AuthScreen(
                            isLoading = authLoading,
                            authMessage = authMessage,
                            currentLanguage = language,
                            onLanguageChange = { viewModel.setLanguage(it) },
                            onClearMessage = { viewModel.clearAuthMessage() },
                            onLogin = { login, pass -> viewModel.login(login, pass) },
                            onRegister = { name, username, email, pass, conf ->
                                viewModel.register(name, username, email, pass, conf)
                            },
                            onForgotPassword = { email, onDone -> viewModel.forgotPassword(email, onDone) }
                        )
                        StartupDestination.Main -> InfluxMainNavHost(
                            viewModel = viewModel,
                            initialDeepLinkPostId = initialDeepLinkPostId
                        )
                    }

                    if (showUpdateDialog && appControl != null) {
                        val ctrl = appControl!!
                        AlertDialog(
                            onDismissRequest = { if (!ctrl.forceUpdate) viewModel.dismissUpdateDialog() },
                            title = { Text(AppStrings.tr("update_required")) },
                            text = { Text(ctrl.updateMessage) },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val storeUrl = ctrl.storeUrlAndroid
                                        if (!storeUrl.isNullOrBlank()) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(storeUrl)))
                                            }
                                        }
                                        if (!ctrl.forceUpdate) viewModel.dismissUpdateDialog()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                                ) { Text(AppStrings.tr("update_now"), color = Color.White) }
                            },
                            dismissButton = if (!ctrl.forceUpdate) {
                                {
                                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                        Text(AppStrings.tr("continue_anyway"))
                                    }
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.influx.app.utils.AppNotificationManager.parseIntent(intent)?.let {
            viewModel.setPendingDeepLink(it)
            com.influx.app.utils.AppNotificationManager.clearIntentExtras(intent)
        }
    }

    private fun extractDeepLinkPostId(uri: Uri?): Int? {
        if (uri == null) return null
        val segments = uri.pathSegments
        val idx = segments.indexOf("posts")
        if (idx >= 0 && idx + 1 < segments.size) {
            return segments[idx + 1].toIntOrNull()
        }
        return null
    }
}

@Composable
private fun InfluxMainNavHost(
    viewModel: InfluxViewModel,
    initialDeepLinkPostId: Int?
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val navigate: (String) -> Unit = { route ->
        navController.navigate(route) {
            launchSingleTop = true
        }
    }
    val goBack: () -> Unit = { navController.popBackStack() }
    val incomingCall by viewModel.incomingCall.collectAsState()
    val pendingDeepLink by viewModel.pendingDeepLink.collectAsState()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(initialDeepLinkPostId) {
        if (initialDeepLinkPostId != null && initialDeepLinkPostId > 0) {
            navController.navigate(InfluxRoutes.singlePost(initialDeepLinkPostId))
        }
    }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        viewModel.consumePendingDeepLink()
        if (link.notifId > 0) {
            viewModel.repo.markNotificationRead(link.notifId)
            viewModel.decrementNotifCount()
        }
        when {
            link.type == "call" && link.callId > 0 && link.callChannel.isNotBlank() -> {
                viewModel.dismissIncomingCall()
                navigate(
                    InfluxRoutes.callScreen(
                        callId = link.callId,
                        channel = link.callChannel,
                        name = link.callName.ifBlank { "مستخدم" },
                        callType = link.callType.ifBlank { "audio" },
                        incoming = true
                    )
                )
            }
            link.type == "live_stream" -> {
                val uuid = link.streamUuid.ifBlank {
                    if (link.userId > 0) viewModel.modulesRepo.getActiveLiveStreamForUser(link.userId)?.uuid.orEmpty()
                    else ""
                }
                if (uuid.isNotBlank()) navigate(InfluxRoutes.liveRoom(uuid))
                else navigate(InfluxRoutes.LIVE_STREAMS)
            }
            link.type == "friend_request" -> navigate(InfluxRoutes.friends(0))
            link.type == "friend_accepted" || link.type == "friend_rejected" || link.type == "follow" -> {
                if (link.userId > 0) navigate(InfluxRoutes.profile(link.userId))
                else navigate(InfluxRoutes.friends(2))
            }
            link.postId > 0 -> navigate(InfluxRoutes.singlePost(link.postId))
            link.groupId > 0 -> navigate(InfluxRoutes.groupDetails(link.groupId))
            link.userId > 0 -> navigate(InfluxRoutes.profile(link.userId))
        }
    }

    incomingCall?.let { call ->
        IncomingCallDialog(
            call = call,
            onAccept = {
                viewModel.dismissIncomingCall()
                navigate(
                    InfluxRoutes.callScreen(
                        callId = call.id,
                        channel = call.channelName,
                        name = call.callerName,
                        callType = call.callType,
                        incoming = true
                    )
                )
            },
            onReject = { viewModel.rejectIncomingCall(call.id) }
        )
    }

    NavHost(
        navController = navController,
        startDestination = InfluxRoutes.MAIN,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(InfluxRoutes.MAIN) {
            MainScreen(
                viewModel = viewModel,
                onNavigate = navigate,
                feedContent = { _, onOpenCountryPicker ->
                    FeedScreen(
                        viewModel = viewModel,
                        onOpenCountryPicker = onOpenCountryPicker,
                        onNavigate = navigate
                    )
                },
                discoverContent = {
                    DiscoverScreen(viewModel = viewModel, onNavigate = navigate)
                },
                friendsContent = {
                    FriendsScreen(viewModel = viewModel, onNavigate = navigate)
                },
                watchContent = {
                    WatchScreen(viewModel = viewModel, onNavigate = navigate)
                },
                profileContent = {
                    ProfileScreen(
                        userId = null,
                        showTopBar = false,
                        viewModel = viewModel,
                        onNavigate = navigate
                    )
                },
                notificationsContent = {
                    NotificationsScreen(viewModel = viewModel, onNavigate = navigate)
                },
                groupsContent = {
                    GroupsTabScreen(viewModel = viewModel, onNavigate = navigate)
                }
            )
        }

        composable(
            route = InfluxRoutes.PROFILE,
            arguments = listOf(navArgument("userId") { type = NavType.IntType })
        ) { backStack ->
            val uid = backStack.arguments?.getInt("userId") ?: 0
            ProfileScreen(
                userId = uid,
                showTopBar = true,
                viewModel = viewModel,
                onBack = goBack,
                onNavigate = navigate
            )
        }

        composable(
            route = InfluxRoutes.CREATE_POST,
            arguments = listOf(
                navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("groupId") { type = NavType.IntType; defaultValue = -1 },
                navArgument("pageSlug") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStack ->
            val mode = backStack.arguments?.getString("mode")?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }
            val groupId = backStack.arguments?.getInt("groupId")?.takeIf { it > 0 }
            val pageSlug = backStack.arguments?.getString("pageSlug")?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }?.takeIf { it.isNotBlank() }
            CreatePostScreen(
                viewModel = viewModel,
                initialMode = mode,
                initialGroupId = groupId,
                initialPageSlug = pageSlug,
                onNavigate = navigate,
                onBack = goBack
            )
        }

        composable(
            route = InfluxRoutes.SINGLE_POST,
            arguments = listOf(navArgument("postId") { type = NavType.IntType })
        ) { backStack ->
            val postId = backStack.arguments?.getInt("postId") ?: 0
            SinglePostScreen(
                postId = postId,
                viewModel = viewModel,
                onBack = goBack,
                onNavigateProfile = { uid -> navigate(InfluxRoutes.profile(uid)) },
                onNavigateHashtag = { tag -> navigate(InfluxRoutes.hashtag(tag)) }
            )
        }

        composable(InfluxRoutes.CREATE_STORY) {
            CreateStoryScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.REELS) {
            ReelsScreen(viewModel = viewModel, onNavigate = navigate, onBack = goBack)
        }

        composable(
            route = InfluxRoutes.HASHTAG,
            arguments = listOf(navArgument("tag") { type = NavType.StringType })
        ) { backStack ->
            val rawTag = backStack.arguments?.getString("tag") ?: ""
            val tag = runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
            HashtagScreen(tag = tag, viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.CREATOR_DASHBOARD) {
            CreatorDashboardScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.ADMIN_DASHBOARD) {
            AdminDashboardScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(
            route = InfluxRoutes.LIVE_ROOM,
            arguments = listOf(navArgument("uuid") { type = NavType.StringType })
        ) { backStack ->
            val rawUuid = backStack.arguments?.getString("uuid") ?: ""
            val uuid = runCatching { URLDecoder.decode(rawUuid, "UTF-8") }.getOrDefault(rawUuid)
            LiveRoomScreen(streamUuid = uuid, viewModel = viewModel, onBack = goBack)
        }

        composable(
            route = InfluxRoutes.CALL_SCREEN,
            arguments = listOf(
                navArgument("callId") { type = NavType.IntType },
                navArgument("channel") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType },
                navArgument("callType") { type = NavType.StringType },
                navArgument("incoming") { type = NavType.BoolType }
            )
        ) { backStack ->
            val callId = backStack.arguments?.getInt("callId") ?: 0
            val channel = runCatching {
                URLDecoder.decode(backStack.arguments?.getString("channel") ?: "", "UTF-8")
            }.getOrDefault("")
            val name = runCatching {
                URLDecoder.decode(backStack.arguments?.getString("name") ?: "", "UTF-8")
            }.getOrDefault("مستخدم")
            val callType = backStack.arguments?.getString("callType") ?: "audio"
            val incoming = backStack.arguments?.getBoolean("incoming") ?: false
            CallScreen(
                callId = callId,
                channelName = channel,
                peerName = name,
                callType = callType,
                isIncoming = incoming,
                viewModel = viewModel,
                onBack = goBack
            )
        }

        composable(InfluxRoutes.SEARCH) {
            SearchScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.CONVERSATIONS) {
            ConversationsScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(
            route = InfluxRoutes.CHAT,
            arguments = listOf(
                navArgument("conversationId") { type = NavType.IntType },
                navArgument("title") { type = NavType.StringType },
                navArgument("isRoom") { type = NavType.BoolType },
                navArgument("otherUserId") { type = NavType.IntType }
            )
        ) { backStack ->
            val convId = backStack.arguments?.getInt("conversationId") ?: 0
            val rawTitle = backStack.arguments?.getString("title") ?: "Chat"
            val title = runCatching { URLDecoder.decode(rawTitle, "UTF-8") }.getOrDefault(rawTitle)
            val isRoom = backStack.arguments?.getBoolean("isRoom") ?: false
            val otherUserId = backStack.arguments?.getInt("otherUserId") ?: 0
            ChatScreen(
                conversationId = convId,
                title = title,
                isRoom = isRoom,
                otherUserId = otherUserId,
                viewModel = viewModel,
                onBack = goBack,
                onNavigate = navigate
            )
        }

        composable(InfluxRoutes.CALL_LOGS) {
            CallLogsScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.MARKETPLACE) {
            MarketplaceScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.WALLET) {
            WalletScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.BADGE_SHOP) {
            BadgeShopScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.CAMPAIGNS) {
            CampaignsScreen(myCampaignsOnly = false, viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.MY_CAMPAIGNS) {
            CampaignsScreen(myCampaignsOnly = true, viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.CREATORS) {
            CreatorsScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.BLOGS) {
            BlogsScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.EVENTS) {
            EventsScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.MEMORIES) {
            SavedOrMemoriesPostsScreen(isMemories = true, viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.COMMON_THINGS) {
            CommonThingsScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.SAVED_ITEMS) {
            SavedOrMemoriesPostsScreen(isMemories = false, viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.FORUM) {
            ForumScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.THREADS) {
            ThreadsScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.SUPPORT) {
            SupportScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.SETTINGS) {
            SettingsScreen(
                viewModel = viewModel,
                onBack = goBack,
                onOpenEditProfile = { navigate(InfluxRoutes.EDIT_PROFILE) }
            )
        }

        composable(InfluxRoutes.EDIT_PROFILE) {
            EditProfileScreen(viewModel = viewModel, onBack = goBack)
        }

        composable(InfluxRoutes.FAN_PAGES) {
            FanPagesScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(InfluxRoutes.LIVE_STREAMS) {
            LiveStreamsScreen(viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(
            route = InfluxRoutes.FRIENDS,
            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
        ) { backStack ->
            val tab = backStack.arguments?.getInt("tab") ?: 0
            FriendsScreen(
                viewModel = viewModel,
                onNavigate = navigate,
                initialTab = tab,
                showTopBar = true,
                onBack = goBack
            )
        }

        composable(
            route = InfluxRoutes.GROUP_DETAILS,
            arguments = listOf(navArgument("groupId") { type = NavType.IntType })
        ) { backStack ->
            val gid = backStack.arguments?.getInt("groupId") ?: 0
            GroupDetailsScreen(groupId = gid, viewModel = viewModel, onBack = goBack, onNavigate = navigate)
        }

        composable(
            route = InfluxRoutes.CUSTOM_PAGE,
            arguments = listOf(
                navArgument("slug") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType }
            )
        ) { backStack ->
            val slug = backStack.arguments?.getString("slug") ?: ""
            val rawTitle = backStack.arguments?.getString("title") ?: "Page"
            val title = runCatching { URLDecoder.decode(rawTitle, "UTF-8") }.getOrDefault(rawTitle)
            CustomPageScreen(slug = slug, title = title, viewModel = viewModel, onBack = goBack)
        }
    }
}
