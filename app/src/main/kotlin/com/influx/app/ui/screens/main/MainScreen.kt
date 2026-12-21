package com.influx.app.ui.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.config.AppConfig
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.BrandTricolorStrip
import com.influx.app.ui.components.CountryPickerSheet
import com.influx.app.ui.components.NewsTickerBar
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalBrandTheme
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

private enum class MainTabKind(val icon: ImageVector, val labelKey: String) {
    FEED(Icons.Filled.Home, "home_feed"),
    DISCOVER(Icons.Filled.Explore, "creator_campaign"),
    FRIENDS(Icons.Filled.People, "friends"),
    WATCH(Icons.Filled.OndemandVideo, "videos"),
    PROFILE(Icons.Filled.Person, "my_profile"),
    NOTIFICATIONS(Icons.Filled.Notifications, "notifications"),
    GROUPS(Icons.Filled.Groups, "groups")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit,
    feedContent: @Composable (onOpenDrawer: () -> Unit, onOpenCountryPicker: () -> Unit) -> Unit,
    discoverContent: @Composable () -> Unit,
    friendsContent: @Composable () -> Unit,
    watchContent: @Composable () -> Unit,
    profileContent: @Composable () -> Unit,
    notificationsContent: @Composable () -> Unit,
    groupsContent: @Composable () -> Unit
) {
    val ext = LocalInfluxColors.current
    val brandTheme = LocalBrandTheme.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val user by viewModel.currentUser.collectAsState()
    val features by viewModel.features.collectAsState()
    val language by viewModel.language.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val customPages by viewModel.customPages.collectAsState()
    val newsTicker by viewModel.newsTicker.collectAsState()
    val countries by viewModel.countries.collectAsState()
    val selectedCountry by viewModel.selectedCountry.collectAsState()
    val hasChosenCountry by viewModel.hasChosenCountry.collectAsState()
    val unreadNotifCount by viewModel.unreadNotifCount.collectAsState()
    val unreadMsgCount by viewModel.unreadMsgCount.collectAsState()
    val selectedTabIndex by viewModel.mainTabIndex.collectAsState()

    var showCreateSheet by remember { mutableStateOf(false) }
    var showCountrySheet by remember { mutableStateOf(false) }

    LaunchedEffect(hasChosenCountry) {
        if (!hasChosenCountry) {
            showCountrySheet = true
        }
    }

    val activeTabs = remember(features) {
        buildList {
            add(MainTabKind.FEED)
            if (features.creatorCampaigns) add(MainTabKind.DISCOVER)
            add(MainTabKind.FRIENDS)
            if (features.watchSystem) add(MainTabKind.WATCH)
            add(MainTabKind.PROFILE)
            add(MainTabKind.NOTIFICATIONS)
            if (features.groupsSystem) add(MainTabKind.GROUPS)
        }
    }

    val safeTabIdx = selectedTabIndex.coerceIn(0, (activeTabs.size - 1).coerceAtLeast(0))

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawerContent(
                user = user,
                features = features,
                customPages = customPages,
                currentLanguage = language,
                themeMode = themeMode,
                onSelectLanguage = { viewModel.setLanguage(it) },
                onToggleTheme = { dark -> viewModel.setThemeMode(if (dark) "dark" else "light") },
                onSelectTab = { idx -> viewModel.selectMainTab(idx.coerceIn(0, activeTabs.lastIndex)) },
                onNavigate = onNavigate,
                onLogout = { viewModel.logout() },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column(modifier = Modifier.background(ext.cardBg).statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("main_menu_button")
                        ) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = ext.textMain)
                        }

                        Text(
                            text = brandTheme.appName.ifBlank { AppConfig.APP_NAME },
                            color = ext.primary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.6).sp,
                            modifier = Modifier.weight(1f)
                        )

                        if (features.reelsSystem) {
                            HeaderActionCircle(
                                icon = Icons.Filled.VideoLibrary,
                                description = "ريلز",
                                testTag = "header_reels_button",
                                onClick = { onNavigate(InfluxRoutes.REELS) }
                            )
                        }
                        if (features.marketplaceSystem) {
                            HeaderActionCircle(
                                icon = Icons.Filled.ShoppingBag,
                                description = AppStrings.tr("marketplace"),
                                testTag = "header_marketplace_button",
                                onClick = { onNavigate(InfluxRoutes.MARKETPLACE) }
                            )
                        }
                        HeaderActionCircle(
                            icon = Icons.Filled.Add,
                            description = AppStrings.tr("create_post"),
                            testTag = "header_create_button",
                            onClick = { showCreateSheet = true }
                        )
                        HeaderActionCircle(
                            icon = Icons.Filled.Search,
                            description = AppStrings.tr("search"),
                            testTag = "header_search_button",
                            onClick = { onNavigate(InfluxRoutes.SEARCH) }
                        )
                        if (features.chatSystem) {
                            HeaderActionCircle(
                                icon = Icons.Filled.ChatBubbleOutline,
                                description = AppStrings.tr("messages"),
                                badgeCount = unreadMsgCount,
                                testTag = "header_chat_button",
                                onClick = { onNavigate(InfluxRoutes.CONVERSATIONS) }
                            )
                        }
                    }

                    // Facebook-style Top TabBar
                    TabRow(
                        selectedTabIndex = safeTabIdx,
                        containerColor = ext.cardBg,
                        contentColor = ext.primary,
                        indicator = { tabPositions ->
                            if (safeTabIdx < tabPositions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[safeTabIdx]),
                                    height = 3.dp,
                                    color = ext.primary
                                )
                            }
                        },
                        divider = { BrandTricolorStrip(height = 2.dp) }
                    ) {
                        activeTabs.forEachIndexed { index, kind ->
                            val selected = index == safeTabIdx
                            Tab(
                                selected = selected,
                                onClick = { viewModel.selectMainTab(index) },
                                modifier = Modifier.testTag("main_tab_${kind.name.lowercase()}"),
                                icon = {
                                    Box {
                                        Icon(
                                            imageVector = kind.icon,
                                            contentDescription = AppStrings.tr(kind.labelKey),
                                            tint = if (selected) ext.primary else ext.textSecondary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        if (kind == MainTabKind.NOTIFICATIONS && unreadNotifCount > 0) {
                                            CountBadge(
                                                count = unreadNotifCount,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 8.dp, y = (-6).dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (features.newsTicker) {
                    NewsTickerBar(
                        ticker = newsTicker,
                        onItemClick = { onNavigate(InfluxRoutes.BLOGS) }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeTabs[safeTabIdx]) {
                        MainTabKind.FEED -> feedContent(
                            { scope.launch { drawerState.open() } },
                            { showCountrySheet = true }
                        )
                        MainTabKind.DISCOVER -> discoverContent()
                        MainTabKind.FRIENDS -> friendsContent()
                        MainTabKind.WATCH -> watchContent()
                        MainTabKind.PROFILE -> profileContent()
                        MainTabKind.NOTIFICATIONS -> notificationsContent()
                        MainTabKind.GROUPS -> groupsContent()
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            containerColor = ext.cardBg,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp)
            ) {
                CreateSheetItem(Icons.Filled.EditNote, AppStrings.tr("create_post"), AppStrings.tr("share_thoughts_community")) {
                    showCreateSheet = false
                    onNavigate(InfluxRoutes.createPost())
                }
                CreateSheetItem(Icons.Filled.CameraAlt, AppStrings.tr("add_story"), AppStrings.tr("share_photo_video_disappears")) {
                    showCreateSheet = false
                    onNavigate(InfluxRoutes.CREATE_STORY)
                }
                if (features.reelsSystem) {
                    CreateSheetItem(Icons.Filled.VideoLibrary, "إنشاء ريلز", "شارك فيديو قصير بتمرير سلس") {
                        showCreateSheet = false
                        onNavigate(InfluxRoutes.createPost(mode = "reel"))
                    }
                    CreateSheetItem(Icons.Filled.PlayCircle, "عرض الريلز", "شاهد فيديوهات الريلز الرائجة") {
                        showCreateSheet = false
                        onNavigate(InfluxRoutes.REELS)
                    }
                }
                if (features.liveStreaming) {
                    CreateSheetItem(Icons.Filled.Videocam, "🔴 ${AppStrings.tr("go_live")}", AppStrings.tr("go_live_subtitle")) {
                        showCreateSheet = false
                        onNavigate(InfluxRoutes.LIVE_STREAMS)
                    }
                }
                if (features.groupsSystem) {
                    CreateSheetItem(Icons.Filled.Groups, AppStrings.tr("create_group"), AppStrings.tr("start_new_community")) {
                        showCreateSheet = false
                        val grpIdx = activeTabs.indexOf(MainTabKind.GROUPS)
                        if (grpIdx >= 0) viewModel.selectMainTab(grpIdx)
                    }
                }
                if (features.marketplaceSystem) {
                    CreateSheetItem(Icons.Filled.ShoppingBag, AppStrings.tr("sell_something"), AppStrings.tr("list_item_marketplace")) {
                        showCreateSheet = false
                        onNavigate(InfluxRoutes.MARKETPLACE)
                    }
                }
                if (features.pagesSystem) {
                    CreateSheetItem(Icons.Filled.Flag, AppStrings.tr("pages_businesses"), AppStrings.tr("suggested_pages")) {
                        showCreateSheet = false
                        onNavigate(InfluxRoutes.FAN_PAGES)
                    }
                }
            }
        }
    }

    if (showCountrySheet) {
        CountryPickerSheet(
            countries = countries,
            selectedCode = selectedCountry,
            onSelect = { code, _ ->
                viewModel.selectCountry(code)
                showCountrySheet = false
            },
            onDismiss = {
                viewModel.dismissCountryPrompt()
                showCountrySheet = false
            }
        )
    }
}

@Composable
private fun HeaderActionCircle(
    icon: ImageVector,
    description: String,
    testTag: String,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Box(modifier = Modifier.padding(start = 4.dp)) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (ext.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = description, tint = ext.textMain, modifier = Modifier.size(20.dp))
            }
        }
        if (badgeCount > 0) {
            CountBadge(
                count = badgeCount,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
            )
        }
    }
}

@Composable
private fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Red)
            .border(1.5.dp, Color.White, RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CreateSheetItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(ext.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = ext.primary, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(title, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, color = ext.textSecondary, fontSize = 12.sp)
        }
    }
}
