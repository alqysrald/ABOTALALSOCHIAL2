package com.influx.app.ui.screens.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.BlogModel
import com.influx.app.data.models.CampaignModel
import com.influx.app.data.models.CreatorModel
import com.influx.app.data.models.EventModel
import com.influx.app.data.repository.DiscoverOverviewData
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.ProfessionalBadge
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.screens.feed.PostCard
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@Composable
fun DiscoverScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val user by viewModel.currentUser.collectAsState()
    val currency by viewModel.currencySymbol.collectAsState()
    val scope = rememberCoroutineScope()

    val niches = listOf("All", "Fashion", "Tech", "Food", "Travel", "Fitness", "Beauty", "Finance")
    var selectedNiche by remember { mutableStateOf("All") }
    var overview by remember { mutableStateOf<DiscoverOverviewData?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    fun load(niche: String) {
        scope.launch {
            isLoading = true
            when (val res = viewModel.modulesRepo.getDiscoverOverview(niche)) {
                is RepoResult.Success -> overview = res.data
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(selectedNiche) { load(selectedNiche) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Niche Filter Chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(niches) { niche ->
                    FilterChip(
                        selected = selectedNiche == niche,
                        onClick = { selectedNiche = niche },
                        label = { Text(niche) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppColors.Primary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        if (isLoading && overview == null) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            }
        } else if (overview != null) {
            val data = overview!!

            // Stats Strip
            item {
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        DiscoverStat(data.creatorsCount.toString(), AppStrings.tr("creators"))
                        DiscoverStat(data.campaignsCount.toString(), AppStrings.tr("open_campaigns"))
                        DiscoverStat(data.dealsCount.toString(), AppStrings.tr("deals_done"))
                    }
                }
            }

            // Promo Banner
            item {
                val isCreator = user?.profileType == "creator"
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(AppColors.BrandBlue, AppColors.Primary)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Text(
                            text = if (isCreator) AppStrings.tr("promote_your_portfolio") else AppStrings.tr("looking_for_influencers"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isCreator) AppStrings.tr("promote_portfolio_desc") else AppStrings.tr("post_brand_campaign_desc"),
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onNavigate(InfluxRoutes.MY_CAMPAIGNS) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = AppColors.BrandBlue),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (isCreator) AppStrings.tr("manage_my_pitches") else AppStrings.tr("manage_campaigns"),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Trending Creators
            if (data.trendingCreators.isNotEmpty()) {
                item {
                    SectionHeader(AppStrings.tr("trending_creators")) { onNavigate(InfluxRoutes.CREATORS) }
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(data.trendingCreators, key = { it.id }) { creator ->
                            CreatorCard(creator = creator, onClick = { onNavigate(InfluxRoutes.profile(creator.id)) })
                        }
                    }
                }
            }

            // Open Campaigns
            if (data.openCampaigns.isNotEmpty()) {
                item {
                    SectionHeader(AppStrings.tr("open_brand_campaigns")) { onNavigate(InfluxRoutes.CAMPAIGNS) }
                }
                items(data.openCampaigns.take(4), key = { "camp_${it.id}" }) { camp ->
                    CampaignCard(campaign = camp, currency = currency, onClick = { onNavigate(InfluxRoutes.CAMPAIGNS) })
                }
            }

            // Influencer Pitches
            if (data.creatorPitches.isNotEmpty()) {
                item {
                    SectionHeader(AppStrings.tr("influencer_pitches")) { onNavigate(InfluxRoutes.CAMPAIGNS) }
                }
                items(data.creatorPitches.take(4), key = { "pitch_${it.id}" }) { pitch ->
                    CampaignCard(campaign = pitch, currency = currency, onClick = { onNavigate(InfluxRoutes.CAMPAIGNS) })
                }
            }

            // Creator Academy Blogs
            if (data.blogs.isNotEmpty()) {
                item {
                    SectionHeader(AppStrings.tr("creator_academy")) { onNavigate(InfluxRoutes.BLOGS) }
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(data.blogs, key = { it.id }) { blog ->
                            DiscoverBlogCard(blog = blog, onClick = { onNavigate(InfluxRoutes.BLOGS) })
                        }
                    }
                }
            }

            // Upcoming Events
            if (data.events.isNotEmpty()) {
                item {
                    SectionHeader(AppStrings.tr("upcoming_webinars_events")) { onNavigate(InfluxRoutes.EVENTS) }
                }
                items(data.events.take(3), key = { "ev_${it.id}" }) { ev ->
                    DiscoverEventCard(event = ev, onClick = { onNavigate(InfluxRoutes.EVENTS) })
                }
            }

            // Community Posts
            if (data.communityPosts.isNotEmpty()) {
                item {
                    SectionHeader(AppStrings.tr("creator_community_feed"), onSeeAll = null)
                }
                items(data.communityPosts, key = { "dpost_${it.id}" }) { post ->
                    PostCard(
                        post = post,
                        currentUserId = user?.id ?: 0,
                        onAuthorClick = { onNavigate(InfluxRoutes.profile(it)) },
                        onPostClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                        onReactionClick = { pid, t -> viewModel.togglePostReaction(pid, t) },
                        onCommentClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                        onShareClick = { viewModel.sharePost(it, null) },
                        onSaveClick = { viewModel.toggleSavePost(it) },
                        onHideClick = { viewModel.hidePost(it) },
                        onReportClick = { viewModel.reportPost(it, "Inappropriate") },
                        onDeleteClick = { viewModel.deletePost(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverStat(value: String, label: String) {
    val ext = LocalInfluxColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = AppColors.Primary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = ext.textSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun SectionHeader(title: String, onSeeAll: (() -> Unit)?) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) {
                Text(AppStrings.tr("see_all"), color = AppColors.Primary)
            }
        }
    }
}

@Composable
private fun CreatorCard(creator: CreatorModel, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(150.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CustomAvatar(imageUrl = creator.fullAvatar, name = creator.name, size = 56.dp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(creator.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.width(3.dp))
                ProfessionalBadge(profileType = creator.profileType, size = 13.dp)
            }
            Text("${creator.followersCount} ${AppStrings.tr("follow")}", color = ext.textSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
fun CampaignCard(campaign: CampaignModel, currency: String, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = AppColors.Primary.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = campaign.niche ?: campaign.type,
                        color = AppColors.Primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (campaign.budgetFrom != null || campaign.budgetTo != null) {
                    Text(
                        text = "$currency${campaign.budgetFrom?.toInt() ?: 0} - $currency${campaign.budgetTo?.toInt() ?: 0}",
                        color = AppColors.Success,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(campaign.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (!campaign.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(campaign.description, color = ext.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DiscoverBlogCard(blog: BlogModel, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(210.dp)
            .clickable(onClick = onClick)
    ) {
        Column {
            AsyncImage(
                model = blog.fullFeaturedImage,
                contentDescription = blog.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(105.dp)
                    .background(ext.divider)
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(blog.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(4.dp))
                Text("${blog.readingTime} min read", color = ext.textSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DiscoverEventCard(event: EventModel, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Event, contentDescription = null, tint = AppColors.Primary)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    text = listOfNotNull(event.startDateFormatted, event.location).joinToString(" • "),
                    color = ext.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
