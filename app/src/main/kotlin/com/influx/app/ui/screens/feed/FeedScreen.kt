package com.influx.app.ui.screens.feed

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.*
import com.influx.app.data.ranking.FeedSortMode
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.BrandTricolorStrip
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.TrendingHashtagsStrip
import com.influx.app.ui.components.YouTubeHelper
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    viewModel: InfluxViewModel,
    onOpenCountryPicker: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val feedState by viewModel.feedState.collectAsState()
    val user by viewModel.currentUser.collectAsState()
    val features by viewModel.features.collectAsState()
    val selectedCountry by viewModel.selectedCountry.collectAsState()
    val trendingHashtags by viewModel.trendingHashtags.collectAsState()
    val sortMode by viewModel.feedSortMode.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var activeStoryGroup by remember { mutableStateOf<StoryGroup?>(null) }
    var shareTargetPostId by remember { mutableStateOf<Int?>(null) }
    var reportTargetPostId by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to listState.layoutInfo.totalItemsCount
        }.collect { (last, total) ->
            if (total > 3 && last >= total - 3 && feedState.hasMore && !feedState.isLoadingMore) {
                viewModel.loadMoreFeed()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = feedState.isRefreshing,
            onRefresh = { viewModel.refreshFeed(isPullToRefresh = true) },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "tricolor_strip") {
                    BrandTricolorStrip(height = 3.dp)
                }

                // Stories Row
                item(key = "stories_row") {
                    StoriesRow(
                        currentUser = user,
                        stories = feedState.stories,
                        onAddStoryClick = { onNavigate(InfluxRoutes.CREATE_STORY) },
                        onStoryGroupClick = { activeStoryGroup = it }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Create Post Card with Reel + YouTube shortcuts
                item(key = "create_post_card") {
                    CreatePostCard(
                        user = user,
                        showGoLive = features.liveStreaming,
                        showReels = features.reelsSystem,
                        onCreatePostClick = { onNavigate(InfluxRoutes.createPost()) },
                        onPhotoVideoClick = { onNavigate(InfluxRoutes.createPost("media")) },
                        onReelClick = { onNavigate(InfluxRoutes.createPost("reel")) },
                        onYouTubeClick = { onNavigate(InfluxRoutes.createPost("youtube")) },
                        onGoLiveClick = { onNavigate(InfluxRoutes.LIVE_STREAMS) }
                    )
                }

                // Ranking Algorithm Filter Chips + Country Filter
                item(key = "sort_chips_bar") {
                    FeedSortAndCountryBar(
                        selectedMode = sortMode,
                        selectedCountry = selectedCountry,
                        showCountry = features.countryFilter,
                        onSelectMode = { mode ->
                            if (mode == FeedSortMode.REELS && features.reelsSystem) {
                                onNavigate(InfluxRoutes.REELS)
                            } else {
                                viewModel.setFeedSortMode(mode)
                            }
                        },
                        onCountryClick = onOpenCountryPicker
                    )
                }

                // Trending Hashtags Strip
                if (trendingHashtags.isNotEmpty()) {
                    item(key = "trending_hashtags") {
                        TrendingHashtagsStrip(
                            hashtags = trendingHashtags,
                            onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) }
                        )
                    }
                }

                if (feedState.isLoading && feedState.items.isEmpty()) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ext.primary)
                        }
                    }
                } else if (feedState.error != null && feedState.items.isEmpty()) {
                    item(key = "error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(feedState.error!!, color = ext.textSecondary)
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.refreshFeed() },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.primary)
                            ) {
                                Text(AppStrings.tr("retry"))
                            }
                        }
                    }
                } else if (feedState.items.isEmpty()) {
                    item(key = "empty_feed") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.DynamicFeed, contentDescription = null, tint = ext.primary, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(AppStrings.tr("no_posts_yet"), color = ext.textMain, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { onNavigate(InfluxRoutes.createPost()) },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.primary)
                            ) {
                                Text(AppStrings.tr("create_post"), color = Color.White)
                            }
                        }
                    }
                } else {
                    items(
                        items = feedState.items,
                        key = { item ->
                            when (item) {
                                is FeedItem.PostItem -> "post_${item.post.id}"
                                is FeedItem.ReelsCarouselItem -> "reels_carousel"
                                is FeedItem.SuggestedUsersItem -> "sug_users_${item.hashCode()}"
                                is FeedItem.SuggestedGroupsItem -> "sug_groups_${item.hashCode()}"
                                is FeedItem.SuggestedPagesItem -> "sug_pages_${item.hashCode()}"
                                is FeedItem.SuggestedProductsItem -> "sug_products_${item.hashCode()}"
                                is FeedItem.AdFeedItem -> "ad_${item.ad.id}"
                                is FeedItem.LiveStreamsItem -> "live_${item.hashCode()}"
                            }
                        }
                    ) { item ->
                        when (item) {
                            is FeedItem.PostItem -> PostCard(
                                post = item.post,
                                currentUserId = user?.id ?: 0,
                                onAuthorClick = { uid -> onNavigate(InfluxRoutes.profile(uid)) },
                                onPostClick = { pid -> onNavigate(InfluxRoutes.singlePost(pid)) },
                                onReactionClick = { pid, type -> viewModel.togglePostReaction(pid, type) },
                                onCommentClick = { pid -> onNavigate(InfluxRoutes.singlePost(pid)) },
                                onShareClick = { pid -> shareTargetPostId = pid },
                                onSaveClick = { pid -> viewModel.toggleSavePost(pid) },
                                onHideClick = { pid -> viewModel.hidePost(pid) },
                                onReportClick = { pid -> reportTargetPostId = pid },
                                onDeleteClick = { pid -> viewModel.deletePost(pid) },
                                onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) },
                                onMentionClick = { username ->
                                    viewModel.resolveProfileByUsername(username) { uid ->
                                        onNavigate(InfluxRoutes.profile(uid))
                                    }
                                }
                            )
                            is FeedItem.ReelsCarouselItem -> ReelsFeedCarousel(
                                reels = item.reels,
                                onOpenAllReels = { onNavigate(InfluxRoutes.REELS) },
                                onCreateReel = { onNavigate(InfluxRoutes.createPost("reel")) }
                            )
                            is FeedItem.SuggestedUsersItem -> SuggestedUsersCarousel(
                                users = item.users,
                                onUserClick = { uid -> onNavigate(InfluxRoutes.profile(uid)) },
                                onAddFriend = { uid ->
                                    scope.launch {
                                        viewModel.repo.sendFriendRequest(uid)
                                        Toast.makeText(context, "تم إرسال طلب الصداقة", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                            is FeedItem.SuggestedGroupsItem -> SuggestedGroupsCarousel(
                                groups = item.groups,
                                onGroupClick = { gid -> onNavigate(InfluxRoutes.groupDetails(gid)) }
                            )
                            is FeedItem.SuggestedPagesItem -> SuggestedPagesCarousel(
                                pages = item.pages,
                                onClick = { onNavigate(InfluxRoutes.FAN_PAGES) }
                            )
                            is FeedItem.SuggestedProductsItem -> SuggestedProductsCarousel(
                                products = item.products,
                                onClick = { onNavigate(InfluxRoutes.MARKETPLACE) }
                            )
                            is FeedItem.LiveStreamsItem -> LiveStreamsCarousel(
                                streams = item.streams,
                                onStreamClick = { uuid -> onNavigate(InfluxRoutes.liveRoom(uuid)) }
                            )
                            is FeedItem.AdFeedItem -> AdFeedCard(
                                ad = item.ad,
                                onOpenUrl = { url ->
                                    val fixed = if (url.startsWith("http")) url else "https://$url"
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fixed))) }
                                }
                            )
                        }
                    }

                    if (feedState.isLoadingMore) {
                        item(key = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = ext.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating New Posts Banner
        if (feedState.newPostsCount > 0) {
            Surface(
                color = ext.accentRed,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clickable {
                        scope.launch { listState.animateScrollToItem(0) }
                        viewModel.refreshFeed(isPullToRefresh = true)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${feedState.newPostsCount} ${AppStrings.tr("new_posts")}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }

    activeStoryGroup?.let { group ->
        StoryViewerDialog(
            group = group,
            onDismiss = { activeStoryGroup = null },
            onViewStory = { sid -> scope.launch { viewModel.repo.recordStoryView(sid) } },
            onReactStory = { sid, react -> scope.launch { viewModel.repo.reactStory(sid, react) } },
            onReplyStory = { sid, body -> scope.launch { viewModel.repo.replyStory(sid, body) } }
        )
    }

    shareTargetPostId?.let { pid ->
        var shareNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { shareTargetPostId = null },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("share"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = shareNote,
                    onValueChange = { shareNote = it },
                    placeholder = { Text(AppStrings.tr("whats_on_your_mind")) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.sharePost(pid, shareNote.ifBlank { null })
                        shareTargetPostId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary)
                ) { Text(AppStrings.tr("share")) }
            },
            dismissButton = {
                TextButton(onClick = { shareTargetPostId = null }) { Text(AppStrings.tr("cancel")) }
            }
        )
    }

    reportTargetPostId?.let { pid ->
        var reason by remember { mutableStateOf("محتوى مخالف أو مزعج") }
        AlertDialog(
            onDismissRequest = { reportTargetPostId = null },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("report_post"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reportPost(pid, reason)
                        reportTargetPostId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error)
                ) { Text(AppStrings.tr("submit")) }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetPostId = null }) { Text(AppStrings.tr("cancel")) }
            }
        )
    }
}

@Composable
private fun CreatePostCard(
    user: UserModel?,
    showGoLive: Boolean,
    showReels: Boolean,
    onCreatePostClick: () -> Unit,
    onPhotoVideoClick: () -> Unit,
    onReelClick: () -> Unit,
    onYouTubeClick: () -> Unit,
    onGoLiveClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(0.7.dp, ext.divider, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CustomAvatar(imageUrl = user?.avatarFullUrl, name = user?.name ?: "User", size = 42.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    color = if (ext.isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFF1F5FB),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("create_post_prompt")
                        .clickable(onClick = onCreatePostClick)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = AppStrings.tr("whats_on_your_mind"),
                            color = ext.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            HorizontalDivider(color = ext.divider, modifier = Modifier.padding(vertical = 10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                if (showReels) {
                    CreateChipButton(
                        icon = Icons.Filled.Movie,
                        tint = ext.accentRed,
                        label = "ريلز",
                        modifier = Modifier.weight(1f),
                        onClick = onReelClick
                    )
                }
                CreateChipButton(
                    icon = Icons.Filled.PlayCircleFilled,
                    tint = Color(0xFFFF0000),
                    label = "يوتيوب",
                    modifier = Modifier.weight(1f),
                    onClick = onYouTubeClick
                )
                CreateChipButton(
                    icon = Icons.Filled.PhotoLibrary,
                    tint = AppColors.Success,
                    label = "وسائط",
                    modifier = Modifier.weight(1f),
                    onClick = onPhotoVideoClick
                )
                if (showGoLive) {
                    CreateChipButton(
                        icon = Icons.Filled.Videocam,
                        tint = ext.primary,
                        label = "مباشر",
                        modifier = Modifier.weight(1f),
                        onClick = onGoLiveClick
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateChipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, color = ext.textMain, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FeedSortAndCountryBar(
    selectedMode: FeedSortMode,
    selectedCountry: String,
    showCountry: Boolean,
    onSelectMode: (FeedSortMode) -> Unit,
    onCountryClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(FeedSortMode.entries) { mode ->
            val selected = mode == selectedMode
            Surface(
                color = if (selected) ext.primary else ext.cardBg,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(
                        1.dp,
                        if (selected) ext.primary else ext.divider,
                        RoundedCornerShape(20.dp)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSelectMode(mode) }
                    .testTag("feed_sort_${mode.key}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = when (mode) {
                        FeedSortMode.TOP -> Icons.Filled.AutoAwesome
                        FeedSortMode.LATEST -> Icons.Filled.Schedule
                        FeedSortMode.FRIENDS -> Icons.Filled.People
                        FeedSortMode.REELS -> Icons.Filled.Movie
                    }
                    Icon(icon, contentDescription = null, tint = if (selected) Color.White else ext.primary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        mode.labelAr,
                        color = if (selected) Color.White else ext.textMain,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (showCountry) {
            item(key = "country_pill") {
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(1.dp, ext.accentRed.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onCountryClick)
                        .testTag("feed_country_filter_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = null, tint = ext.accentRed, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (selectedCountry.equals("all", true)) AppStrings.tr("all_countries") else selectedCountry,
                            color = ext.textMain,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelsFeedCarousel(
    reels: List<PostModel>,
    onOpenAllReels: () -> Unit,
    onCreateReel: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(ext.cardBg)
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(ext.brandBlue, ext.accentRed))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("الريلز • Reels", color = ext.textMain, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenAllReels) {
                Text("عرض الكل", color = ext.primary, fontWeight = FontWeight.Bold)
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "create_reel_card") {
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(ext.brandBlue, ext.accentRed)))
                        .clickable(onClick = onCreateReel)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.VideoCall, contentDescription = "إنشاء ريلز", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("إنشاء ريلز", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            items(reels, key = { it.id }) { reel ->
                val thumb = reel.media.firstOrNull()?.fullUrl
                    ?: reel.youtubeVideoId?.let { YouTubeHelper.thumbnailUrl(it) }
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0A1020))
                        .clickable(onClick = onOpenAllReels)
                ) {
                    if (!thumb.isNullOrBlank()) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = reel.content ?: "ريلز",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                            )
                    )
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.align(Alignment.Center).size(38.dp)
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            reel.user?.name ?: "مبدع",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Favorite, contentDescription = null, tint = ext.accentRed, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("${reel.likesCount}", color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedUsersCarousel(
    users: List<UserModel>,
    onUserClick: (Int) -> Unit,
    onAddFriend: (Int) -> Unit
) {
    val ext = LocalInfluxColors.current
    val dismissed = remember { mutableStateListOf<Int>() }
    val requested = remember { mutableStateListOf<Int>() }
    val visibleUsers = users.filterNot { it.id in dismissed }
    if (visibleUsers.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(ext.cardBg)
            .padding(vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = ext.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = AppStrings.tr("people_you_may_know"),
                color = ext.textMain,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(visibleUsers, key = { it.id }) { u ->
                val isReq = u.id in requested
                Surface(
                    color = if (ext.isDark) Color.White.copy(alpha = 0.04f) else Color(0xFFF6F9FE),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .width(164.dp)
                        .border(0.8.dp, ext.divider, RoundedCornerShape(16.dp))
                        .clickable { onUserClick(u.id) }
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            IconButton(
                                onClick = { dismissed.add(u.id) },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "إخفاء", tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(top = 6.dp)
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .border(
                                        2.dp,
                                        Brush.linearGradient(listOf(ext.brandBlue, ext.accentRed)),
                                        CircleShape
                                    )
                                    .padding(3.dp)
                            ) {
                                CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 66.dp)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                u.name,
                                color = ext.textMain,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (u.kycStatus == "approved" || u.role == "admin") {
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Filled.Verified, contentDescription = "موثّق", tint = ext.primary, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = u.country?.takeIf { it.isNotBlank() && it != "all" }
                                ?: "${u.followersCount} متابع",
                            color = ext.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                if (!isReq) {
                                    requested.add(u.id)
                                    onAddFriend(u.id)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReq) ext.divider else ext.primary
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp)
                        ) {
                            Text(
                                if (isReq) "تم الطلب ✓" else "إضافة صديق",
                                color = if (isReq) ext.textMain else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedGroupsCarousel(groups: List<GroupModel>, onGroupClick: (Int) -> Unit) {
    val ext = LocalInfluxColors.current
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = AppStrings.tr("suggested_groups"),
            color = ext.textMain,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(groups, key = { it.id }) { g ->
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.width(170.dp).clickable { onGroupClick(g.id) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        CustomAvatar(imageUrl = g.fullAvatar, name = g.name, size = 48.dp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(g.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${g.memberCount} ${AppStrings.tr("members")}", color = ext.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedPagesCarousel(pages: List<FanPageModel>, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = AppStrings.tr("suggested_pages"),
            color = ext.textMain,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(pages, key = { it.id }) { p ->
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.width(160.dp).clickable(onClick = onClick)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        CustomAvatar(imageUrl = p.fullAvatar, name = p.name, size = 46.dp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(p.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.followersCount} ${AppStrings.tr("follow")}", color = ext.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedProductsCarousel(products: List<ProductModel>, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = AppStrings.tr("products_you_may_like"),
            color = ext.textMain,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(products, key = { it.id }) { pr ->
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.width(156.dp).clickable(onClick = onClick)
                ) {
                    Column {
                        AsyncImage(
                            model = pr.fullPrimaryImage,
                            contentDescription = pr.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(100.dp).background(ext.divider)
                        )
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(pr.title, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pr.formattedPrice, color = ext.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStreamsCarousel(streams: List<LiveStreamModel>, onStreamClick: (String) -> Unit) {
    val ext = LocalInfluxColors.current
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = "🔴 ${AppStrings.tr("live_streams_now")}",
            color = ext.textMain,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(streams, key = { it.uuid }) { stream ->
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.width(180.dp).clickable { onStreamClick(stream.uuid) }
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box {
                            AsyncImage(
                                model = stream.fullThumbnailUrl,
                                contentDescription = stream.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ext.accentRed.copy(alpha = 0.2f))
                            )
                            Surface(
                                color = ext.accentRed,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.padding(6.dp)
                            ) {
                                Text("LIVE • ${stream.viewerCount}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(stream.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stream.broadcasterName, color = ext.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdFeedCard(ad: AdModel, onOpenUrl: (String) -> Unit) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(1.dp, Brush.horizontalGradient(listOf(ext.primary.copy(alpha = 0.45f), ext.accentRed.copy(alpha = 0.4f))), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = ext.primary.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        "مُموّل • ${ad.advertiserName ?: "ABOTALAL Ads"}",
                        color = ext.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = ext.accentRed, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(ad.title, color = ext.textMain, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            if (!ad.description.isNullOrBlank()) {
                Text(ad.description, color = ext.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            if (!ad.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                AsyncImage(
                    model = ad.imageUrl,
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp))
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { ad.targetUrl?.takeIf { it.isNotBlank() }?.let(onOpenUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
            ) {
                Text(ad.ctaText, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
