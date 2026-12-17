package com.influx.app.ui.screens.feed

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.TrendingHashtagsStrip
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

                // Create Post Card
                item(key = "create_post_card") {
                    CreatePostCard(
                        user = user,
                        showGoLive = features.liveStreaming,
                        onCreatePostClick = { onNavigate(InfluxRoutes.createPost()) },
                        onPhotoVideoClick = { onNavigate(InfluxRoutes.createPost("media")) },
                        onColorPostClick = { onNavigate(InfluxRoutes.createPost("color")) },
                        onGoLiveClick = { onNavigate(InfluxRoutes.LIVE_STREAMS) }
                    )
                }

                // Country Filter Bar
                if (features.countryFilter) {
                    item(key = "filter_bar") {
                        FeedFilterBar(
                            selectedCountry = selectedCountry,
                            onClick = onOpenCountryPicker
                        )
                    }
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
                            CircularProgressIndicator(color = AppColors.Primary)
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
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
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
                            Icon(Icons.Filled.DynamicFeed, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(AppStrings.tr("no_posts_yet"), color = ext.textMain, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { onNavigate(InfluxRoutes.createPost()) },
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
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
                                onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) }
                            )
                            is FeedItem.SuggestedUsersItem -> SuggestedUsersCarousel(
                                users = item.users,
                                onUserClick = { uid -> onNavigate(InfluxRoutes.profile(uid)) }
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
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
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
                                    color = AppColors.Primary,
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
                color = AppColors.Primary,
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
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text(AppStrings.tr("share"))
                }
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
                ) {
                    Text(AppStrings.tr("submit"))
                }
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
    onCreatePostClick: () -> Unit,
    onPhotoVideoClick: () -> Unit,
    onColorPostClick: () -> Unit,
    onGoLiveClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(0.5.dp, ext.divider.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CustomAvatar(imageUrl = user?.avatarFullUrl, name = user?.name ?: "User", size = 42.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    color = if (ext.isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFF1F5F9),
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
                if (showGoLive) {
                    CreateChipButton(
                        icon = Icons.Filled.Videocam,
                        tint = AppColors.Error,
                        label = AppStrings.tr("go_live"),
                        modifier = Modifier.weight(1f),
                        onClick = onGoLiveClick
                    )
                }
                CreateChipButton(
                    icon = Icons.Filled.PhotoLibrary,
                    tint = AppColors.Success,
                    label = AppStrings.tr("photo_video"),
                    modifier = Modifier.weight(1f),
                    onClick = onPhotoVideoClick
                )
                CreateChipButton(
                    icon = Icons.Filled.Palette,
                    tint = AppColors.LivePurple,
                    label = AppStrings.tr("color_post"),
                    modifier = Modifier.weight(1f),
                    onClick = onColorPostClick
                )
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
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, color = ext.textMain, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FeedFilterBar(
    selectedCountry: String,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .border(1.dp, ext.divider, RoundedCornerShape(20.dp))
                .clickable(onClick = onClick)
                .testTag("feed_country_filter_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Public, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedCountry.equals("all", true)) AppStrings.tr("all_countries") else selectedCountry,
                    color = ext.textMain,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SuggestedUsersCarousel(users: List<UserModel>, onUserClick: (Int) -> Unit) {
    val ext = LocalInfluxColors.current
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = AppStrings.tr("people_you_may_know"),
            color = ext.textMain,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(users, key = { it.id }) { u ->
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .width(148.dp)
                        .clickable { onUserClick(u.id) }
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 60.dp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(u.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onUserClick(u.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(AppStrings.tr("view"), fontSize = 12.sp)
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
                    modifier = Modifier
                        .width(170.dp)
                        .clickable { onGroupClick(g.id) }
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
                    modifier = Modifier
                        .width(160.dp)
                        .clickable(onClick = onClick)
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
                    modifier = Modifier
                        .width(156.dp)
                        .clickable(onClick = onClick)
                ) {
                    Column {
                        AsyncImage(
                            model = pr.fullPrimaryImage,
                            contentDescription = pr.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .background(ext.divider)
                        )
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(pr.title, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pr.formattedPrice, color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
                    modifier = Modifier
                        .width(180.dp)
                        .clickable { onStreamClick(stream.uuid) }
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
                                    .background(AppColors.LivePurple.copy(alpha = 0.2f))
                            )
                            Surface(
                                color = Color.Red,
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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(AppStrings.tr("sponsored"), color = AppColors.Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(ad.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (!ad.description.isNullOrBlank()) {
                Text(ad.description, color = ext.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            if (!ad.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = ad.imageUrl,
                    contentDescription = ad.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
            if (!ad.targetUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onOpenUrl(ad.targetUrl) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(AppStrings.tr("learn_more"))
                }
            }
        }
    }
}
