package com.influx.app.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.CampaignModel
import com.influx.app.data.models.CreatorModel
import com.influx.app.data.models.FanPageModel
import com.influx.app.data.models.LiveStreamModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.ProfessionalBadge
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampaignsScreen(
    myCampaignsOnly: Boolean,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currency by viewModel.currencySymbol.collectAsState()

    var campaigns by remember { mutableStateOf<List<CampaignModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showCreate by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            isLoading = true
            campaigns = if (myCampaignsOnly) {
                viewModel.modulesRepo.getMyCampaigns()
            } else {
                viewModel.modulesRepo.getCampaigns()
            }
            isLoading = false
        }
    }

    LaunchedEffect(myCampaignsOnly) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (myCampaignsOnly) AppStrings.tr("my_campaigns") else AppStrings.tr("campaigns"),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = AppColors.Primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("campaign_create_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create campaign")
            }
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else if (campaigns.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(campaigns, key = { it.id }) { c ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                c.user?.let { u ->
                                    CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 36.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = u.name,
                                        color = ext.textMain,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).clickable { onNavigate(InfluxRoutes.profile(u.id)) }
                                    )
                                } ?: Spacer(modifier = Modifier.weight(1f))
                                Surface(
                                    color = AppColors.Primary.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = c.niche ?: c.type,
                                        color = AppColors.Primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(c.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            if (!c.description.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(c.description, color = ext.textSecondary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            if (c.budgetFrom != null || c.budgetTo != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val budgetStr = listOfNotNull(c.budgetFrom, c.budgetTo).joinToString(" - ") { "$currency${it.toInt()}" }
                                Text("Budget: $budgetStr", color = AppColors.Success, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateCampaignDialog(
            onDismiss = { showCreate = false },
            onSubmit = { title, type, niche, desc, from, to ->
                scope.launch {
                    val res = viewModel.modulesRepo.createCampaign(title, type, niche, desc, from, to)
                    if (res is RepoResult.Success) {
                        showCreate = false
                        load()
                    }
                }
            }
        )
    }
}

@Composable
private fun CreateCampaignDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, String, Double?, Double?) -> Unit
) {
    val ext = LocalInfluxColors.current
    var title by remember { mutableStateOf("") }
    var niche by remember { mutableStateOf("Tech") }
    var type by remember { mutableStateOf("campaign") }
    var desc by remember { mutableStateOf("") }
    var budgetFrom by remember { mutableStateOf("") }
    var budgetTo by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        title = { Text(AppStrings.tr("campaigns"), color = ext.textMain, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == "campaign", onClick = { type = "campaign" }, label = { Text("Brand") })
                    FilterChip(selected = type == "portfolio", onClick = { type = "portfolio" }, label = { Text("Pitch") })
                }
                OutlinedTextField(value = niche, onValueChange = { niche = it }, label = { Text("Niche") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = budgetFrom,
                        onValueChange = { budgetFrom = it },
                        label = { Text("Min Budget") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = budgetTo,
                        onValueChange = { budgetTo = it },
                        label = { Text("Max Budget") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSubmit(title.trim(), type, niche.trim(), desc.trim(), budgetFrom.toDoubleOrNull(), budgetTo.toDoubleOrNull())
                },
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) { Text(AppStrings.tr("submit"), color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(AppStrings.tr("cancel")) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    var creators by remember { mutableStateOf<List<CreatorModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        when (val res = viewModel.modulesRepo.getDiscoverOverview()) {
            is RepoResult.Success -> creators = res.data.trendingCreators
            is RepoResult.Error -> Unit
        }
        isLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("discover_creators"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else if (creators.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(creators, key = { it.id }) { creator ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                            .clickable { onNavigate(InfluxRoutes.profile(creator.id)) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CustomAvatar(imageUrl = creator.fullAvatar, name = creator.name, size = 52.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(creator.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    ProfessionalBadge(profileType = creator.profileType, size = 15.dp)
                                }
                                Text(creator.work ?: "@${creator.username.orEmpty()}", color = ext.textSecondary, fontSize = 12.sp)
                                Text("${creator.followersCount} followers • ${creator.postsCount} posts", color = AppColors.Primary, fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = { onNavigate(InfluxRoutes.profile(creator.id)) }) {
                                Text(AppStrings.tr("view"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FanPagesScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var allPages by remember { mutableStateOf<List<FanPageModel>>(emptyList()) }
    var myPages by remember { mutableStateOf<List<FanPageModel>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            isLoading = true
            val res = viewModel.modulesRepo.getFanPages(query.trim().ifBlank { null })
            allPages = res.first
            myPages = res.second
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("pages_businesses"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = AppColors.Primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("create_fan_page_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = AppStrings.tr("create_page"))
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(AppStrings.tr("search")) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = { load() }, colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)) {
                    Text(AppStrings.tr("search"), color = Color.White)
                }
            }

            TabRow(selectedTabIndex = selectedTab, containerColor = ext.cardBg) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(AppStrings.tr("suggested_pages")) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("${AppStrings.tr("managed_pages")} (${myPages.size})") })
            }

            val list = if (selectedTab == 0) allPages else myPages
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            } else if (list.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list, key = { it.id }) { page ->
                        Surface(
                            color = ext.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CustomAvatar(imageUrl = page.fullAvatar, name = page.name, size = 50.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(page.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        if (page.isVerified) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = AppColors.Primary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text("${page.followersCount} • ${page.categoryName ?: ""}", color = ext.textSecondary, fontSize = 12.sp)
                                }
                                if (page.canManage) {
                                    OutlinedButton(
                                        onClick = { onNavigate(InfluxRoutes.createPost(pageSlug = page.slug)) },
                                        modifier = Modifier.padding(end = 6.dp)
                                    ) {
                                        Text(AppStrings.tr("publish"), fontSize = 12.sp)
                                    }
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            if (viewModel.modulesRepo.toggleFollowFanPage(page.slug) is RepoResult.Success) {
                                                load()
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (page.isFollowing) ext.divider else AppColors.Primary
                                    )
                                ) {
                                    Text(
                                        text = if (page.isFollowing) AppStrings.tr("joined") else AppStrings.tr("follow"),
                                        color = if (page.isFollowing) ext.textMain else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var pageName by remember { mutableStateOf("") }
        var pageCategory by remember { mutableStateOf("Creator") }
        var pageDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("create_page"), color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pageName,
                        onValueChange = { pageName = it },
                        label = { Text(AppStrings.tr("full_name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pageCategory,
                        onValueChange = { pageCategory = it },
                        label = { Text(AppStrings.tr("fan_page")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pageDesc,
                        onValueChange = { pageDesc = it },
                        label = { Text(AppStrings.tr("post_placeholder")) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pageName.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val res = viewModel.modulesRepo.createFanPage(pageName.trim(), pageCategory.trim(), pageDesc.trim())
                            if (res is RepoResult.Success) {
                                showCreateDialog = false
                                load()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text(AppStrings.tr("submit"), color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(AppStrings.tr("cancel")) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveStreamsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    var streams by remember { mutableStateOf<List<LiveStreamModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showStartDialog by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            isLoading = true
            streams = viewModel.repo.getActiveLiveStreams()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("🔴 ${AppStrings.tr("live_streams")}", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { load() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = AppStrings.tr("retry"))
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showStartDialog = true },
                containerColor = AppColors.Error,
                contentColor = Color.White,
                modifier = Modifier.testTag("start_live_fab")
            ) {
                Icon(Icons.Filled.Videocam, contentDescription = AppStrings.tr("go_live"))
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.tr("go_live"), fontWeight = FontWeight.Bold)
            }
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else if (streams.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.LiveTv, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { showStartDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error)
                    ) {
                        Text(AppStrings.tr("go_live"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(streams, key = { it.id }) { stream ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                            .clickable {
                                if (stream.uuid.isNotBlank()) {
                                    onNavigate(InfluxRoutes.liveRoom(stream.uuid))
                                } else if (stream.userId > 0) {
                                    onNavigate(InfluxRoutes.profile(stream.userId))
                                }
                            }
                    ) {
                        Column {
                            Box(modifier = Modifier.fillMaxWidth().height(180.dp).background(Color.Black)) {
                                AsyncImage(
                                    model = stream.fullThumbnailUrl.ifBlank { stream.fullBroadcasterAvatar },
                                    contentDescription = stream.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = Color.Red,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                                ) {
                                    Text(
                                        text = "LIVE • ${stream.viewerCount}",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CustomAvatar(imageUrl = stream.fullBroadcasterAvatar, name = stream.broadcasterName, size = 40.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(stream.title, color = ext.textMain, fontWeight = FontWeight.Bold)
                                    Text(stream.broadcasterName, color = ext.textSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStartDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("عام") }
        var isStarting by remember { mutableStateOf(false) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isStarting) showStartDialog = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("go_live"), color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان البث المباشر") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("live_title_input")
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("التصنيف") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    errMsg?.let { Text(it, color = AppColors.Error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isStarting && title.isNotBlank(),
                    onClick = {
                        scope.launch {
                            isStarting = true
                            errMsg = null
                            when (val res = viewModel.modulesRepo.startLiveStream(title.trim(), category.trim())) {
                                is RepoResult.Success -> {
                                    showStartDialog = false
                                    onNavigate(InfluxRoutes.liveRoom(res.data.uuid))
                                }
                                is RepoResult.Error -> errMsg = res.message
                            }
                            isStarting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error)
                ) {
                    Text(if (isStarting) "..." else "ابدأ البث الآن", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(enabled = !isStarting, onClick = { showStartDialog = false }) {
                    Text(AppStrings.tr("cancel"))
                }
            }
        )
    }
}
