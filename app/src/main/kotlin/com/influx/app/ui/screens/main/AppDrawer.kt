package com.influx.app.ui.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import com.influx.app.data.models.CustomPageItem
import com.influx.app.data.models.FeatureFlags
import com.influx.app.data.models.UserModel
import com.influx.app.l10n.AppLanguage
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.AnimatedBrandWaveHeader
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.LanguagePickerSheet
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalBrandTheme
import com.influx.app.ui.theme.LocalInfluxColors

@Composable
fun AppDrawerContent(
    user: UserModel?,
    features: FeatureFlags,
    customPages: List<CustomPageItem>,
    currentLanguage: AppLanguage,
    themeMode: String,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onSelectTab: (Int) -> Unit,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val brandTheme = LocalBrandTheme.current
    var showLanguageSheet by remember { mutableStateOf(false) }
    val isDark = themeMode == "dark" || ext.isDark

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.widthIn(max = 310.dp)
    ) {
        // Branded animated wave header
        AnimatedBrandWaveHeader(
            height = 178.dp,
            modifier = Modifier
                .clip(RoundedCornerShape(bottomEnd = 28.dp))
                .clickable {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.profile(user?.id ?: 0))
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, Color.White, CircleShape)
                        .padding(2.dp)
                ) {
                    CustomAvatar(
                        imageUrl = user?.avatarFullUrl,
                        name = user?.name ?: "User",
                        size = 64.dp
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = user?.name ?: AppStrings.tr("guest_user"),
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${brandTheme.appName} • ${user?.email ?: AppStrings.tr("connect_with_world")}",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.sp
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item {
                DrawerRow(Icons.Filled.Person, AppStrings.tr("my_profile"), "drawer_profile") {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.profile(user?.id ?: 0))
                }
                DrawerRow(Icons.Filled.Analytics, AppStrings.tr("creator_dashboard"), "drawer_creator_dashboard", tint = AppColors.Primary) {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.CREATOR_DASHBOARD)
                }
                if (user?.isAdmin == true) {
                    DrawerRow(Icons.Filled.AdminPanelSettings, AppStrings.tr("admin_panel"), "drawer_admin_panel", tint = AppColors.LivePurple) {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.ADMIN_DASHBOARD)
                    }
                }
                DrawerRow(Icons.Filled.Call, AppStrings.tr("call_logs"), "drawer_call_logs") {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.CALL_LOGS)
                }
                if (features.reelsSystem) {
                    DrawerRow(Icons.Filled.VideoLibrary, "فيديوهات الريلز", "drawer_reels", tint = ext.accentRed) {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.REELS)
                    }
                }
                if (features.liveStreaming) {
                    DrawerRow(Icons.Filled.LiveTv, "🔴 ${AppStrings.tr("live_streams")}", "drawer_live") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.LIVE_STREAMS)
                    }
                }
                DrawerRow(Icons.Filled.Home, AppStrings.tr("home_feed"), "drawer_home") {
                    onCloseDrawer()
                    onSelectTab(0)
                }
                if (features.creatorCampaigns) {
                    DrawerRow(Icons.Filled.Explore, AppStrings.tr("creator_campaign"), "drawer_discover") {
                        onCloseDrawer()
                        onSelectTab(1)
                    }
                    DrawerRow(Icons.Filled.Campaign, AppStrings.tr("campaigns"), "drawer_campaigns") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.CAMPAIGNS)
                    }
                    DrawerRow(Icons.Filled.WorkOutline, AppStrings.tr("my_campaigns"), "drawer_my_campaigns") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.MY_CAMPAIGNS)
                    }
                    DrawerRow(Icons.Filled.PeopleAlt, AppStrings.tr("discover_creators"), "drawer_creators") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.CREATORS)
                    }
                }
                DrawerRow(Icons.Filled.Search, AppStrings.tr("explore"), "drawer_search") {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.SEARCH)
                }
                if (features.pagesSystem) {
                    DrawerRow(Icons.Filled.Flag, AppStrings.tr("pages_businesses"), "drawer_pages") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.FAN_PAGES)
                    }
                }
                if (features.marketplaceSystem) {
                    DrawerRow(Icons.Filled.ShoppingBag, AppStrings.tr("marketplace"), "drawer_marketplace") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.MARKETPLACE)
                    }
                }
                if (features.walletSystem) {
                    DrawerRow(Icons.Filled.AccountBalanceWallet, AppStrings.tr("wallet"), "drawer_wallet") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.WALLET)
                    }
                }
                if (features.badgeSystem) {
                    DrawerRow(Icons.Filled.Verified, AppStrings.tr("badge_shop"), "drawer_badges") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.BADGE_SHOP)
                    }
                }
                if (features.blogsSystem) {
                    DrawerRow(Icons.Filled.Article, AppStrings.tr("news_and_blogs"), "drawer_blogs") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.BLOGS)
                    }
                }
                if (features.eventsSystem) {
                    DrawerRow(Icons.Filled.Event, AppStrings.tr("events"), "drawer_events") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.EVENTS)
                    }
                }
                if (features.memoriesSystem) {
                    DrawerRow(Icons.Filled.History, AppStrings.tr("memories"), "drawer_memories") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.MEMORIES)
                    }
                }
                if (features.commonThingsSystem) {
                    DrawerRow(Icons.Filled.Diversity3, AppStrings.tr("common_things"), "drawer_common") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.COMMON_THINGS)
                    }
                }
                if (features.savedPostsSystem) {
                    DrawerRow(Icons.Filled.Bookmark, AppStrings.tr("saved_items"), "drawer_saved") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.SAVED_ITEMS)
                    }
                }
                if (features.forumSystem) {
                    DrawerRow(Icons.Filled.Forum, AppStrings.tr("community_forum"), "drawer_forum") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.FORUM)
                    }
                }
                if (features.threadsSystem) {
                    DrawerRow(Icons.Filled.FormatAlignLeft, AppStrings.tr("threads"), "drawer_threads") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.THREADS)
                    }
                }
                DrawerRow(Icons.Filled.SupportAgent, AppStrings.tr("help_and_support"), "drawer_support") {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.SUPPORT)
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = ext.divider)
            }

            if (customPages.isNotEmpty()) {
                items(customPages, key = { it.slug }) { page ->
                    DrawerRow(Icons.Filled.Description, page.title, "drawer_page_${page.slug}") {
                        onCloseDrawer()
                        onNavigate(InfluxRoutes.customPage(page.slug, page.title))
                    }
                }
                item {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = ext.divider)
                }
            }

            item {
                // Language Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("drawer_language_button")
                        .clickable { showLanguageSheet = true }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Language, contentDescription = null, tint = ext.textMain, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(AppStrings.tr("language"), color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("${currentLanguage.flag} ${currentLanguage.displayName}", color = ext.textSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = ext.textSecondary)
                }

                // Theme Switch Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        contentDescription = null,
                        tint = ext.textMain,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = if (isDark) AppStrings.tr("dark_mode") else AppStrings.tr("light_mode"),
                        color = ext.textMain,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = isDark,
                        onCheckedChange = onToggleTheme,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AppColors.Primary),
                        modifier = Modifier.testTag("drawer_theme_switch")
                    )
                }

                DrawerRow(Icons.Filled.Settings, AppStrings.tr("settings"), "drawer_settings") {
                    onCloseDrawer()
                    onNavigate(InfluxRoutes.SETTINGS)
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = ext.divider)

                DrawerRow(Icons.AutoMirrored.Filled.Logout, AppStrings.tr("logout"), "drawer_logout", tint = AppColors.Error) {
                    onCloseDrawer()
                    onLogout()
                }
            }
        }

        Text(
            text = "v${AppConfig.APP_VERSION}",
            color = ext.textSecondary.copy(alpha = 0.6f),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        )
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(
            currentLanguage = currentLanguage,
            onSelect = onSelectLanguage,
            onDismiss = { showLanguageSheet = false }
        )
    }
}

@Composable
private fun DrawerRow(
    icon: ImageVector,
    title: String,
    testTag: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val resolvedTint = tint ?: ext.textMain
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = resolvedTint, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            color = resolvedTint,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(20.dp))
    }
}
