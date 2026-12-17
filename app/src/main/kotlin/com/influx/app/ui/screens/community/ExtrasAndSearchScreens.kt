package com.influx.app.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import com.influx.app.data.models.CustomPageItem
import com.influx.app.data.models.GroupModel
import com.influx.app.data.models.PostModel
import com.influx.app.data.models.TicketModel
import com.influx.app.data.models.UserModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.screens.feed.PostCard
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var tickets by remember { mutableStateOf<List<TicketModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showCreate by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            isLoading = true
            tickets = viewModel.modulesRepo.getTickets()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("support_tickets"), fontWeight = FontWeight.Bold) },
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
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = AppStrings.tr("create_ticket"))
            }
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else if (tickets.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(tickets, key = { it.id }) { t ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.subject, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("${t.category} • ${t.priority} • ${t.createdAt}", color = ext.textSecondary, fontSize = 12.sp)
                            }
                            Surface(
                                color = AppColors.Primary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(t.status, color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var subject by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("General") }
        var priority by remember { mutableStateOf("normal") }
        var message by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("create_ticket"), color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Message") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = subject.isNotBlank() && message.isNotBlank(),
                    onClick = {
                        scope.launch {
                            if (viewModel.modulesRepo.createTicket(subject.trim(), category.trim(), priority, message.trim()) is RepoResult.Success) {
                                showCreate = false
                                load()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text(AppStrings.tr("submit"), color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(AppStrings.tr("cancel")) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedOrMemoriesPostsScreen(
    isMemories: Boolean,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val currentUser by viewModel.currentUser.collectAsState()
    var posts by remember { mutableStateOf<List<PostModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(isMemories) {
        isLoading = true
        posts = if (isMemories) viewModel.modulesRepo.getMemories() else viewModel.modulesRepo.getSavedPosts()
        isLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isMemories) AppStrings.tr("memories") else AppStrings.tr("saved_items"),
                        fontWeight = FontWeight.Bold
                    )
                },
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
        } else if (posts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                    items(posts, key = { it.id }) { post ->
                    PostCard(
                        post = post,
                        currentUserId = currentUser?.id ?: 0,
                        onAuthorClick = { onNavigate(InfluxRoutes.profile(it)) },
                        onPostClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                        onReactionClick = { id, type -> viewModel.togglePostReaction(id, type) },
                        onCommentClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                        onShareClick = { viewModel.sharePost(it, null) },
                        onSaveClick = { viewModel.toggleSavePost(it) },
                        onHideClick = { viewModel.hidePost(it) },
                        onReportClick = { viewModel.reportPost(it, "spam") },
                        onDeleteClick = { viewModel.deletePost(it) },
                        onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommonThingsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<UserModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        users = viewModel.modulesRepo.getCommonUsers()
        isLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("common_things"), fontWeight = FontWeight.Bold) },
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
        } else if (users.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(users, key = { it.id }) { u ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                            .clickable { onNavigate(InfluxRoutes.profile(u.id)) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 48.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.name, color = ext.textMain, fontWeight = FontWeight.Bold)
                                Text(u.bio ?: u.location ?: "@${u.username.orEmpty()}", color = ext.textSecondary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { scope.launch { viewModel.repo.sendFriendRequest(u.id) } },
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                            ) {
                                Text(AppStrings.tr("add_friend"), color = Color.White)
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
fun SearchScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()
    val trendingHashtags by viewModel.trendingHashtags.collectAsState()

    var query by remember { mutableStateOf("") }
    var people by remember { mutableStateOf<List<UserModel>>(emptyList()) }
    var groups by remember { mutableStateOf<List<GroupModel>>(emptyList()) }
    var posts by remember { mutableStateOf<List<PostModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=All, 1=People, 2=Groups, 3=Posts, 4=Hashtags

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            isLoading = true
            when (val res = viewModel.repo.globalSearch(q)) {
                is RepoResult.Success -> {
                    people = res.data.first
                    groups = res.data.second
                    posts = res.data.third
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    val matchingHashtags = remember(query, trendingHashtags) {
        val clean = query.trim().removePrefix("#").lowercase()
        if (clean.isBlank()) trendingHashtags
        else trendingHashtags.filter { it.tag.lowercase().contains(clean) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(AppStrings.tr("search_placeholder")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { runSearch() }) {
                        Icon(Icons.Filled.Search, contentDescription = AppStrings.tr("search"))
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(selectedTabIndex = selectedTab, containerColor = ext.cardBg, edgePadding = 8.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(AppStrings.tr("all")) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("${AppStrings.tr("people")} (${people.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("${AppStrings.tr("groups")} (${groups.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("${AppStrings.tr("posts")} (${posts.size})") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("${AppStrings.tr("hashtags")} (${matchingHashtags.size})") })
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0 || selectedTab == 4) {
                        items(matchingHashtags, key = { "tag_${it.tag}" }) { ht ->
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(InfluxRoutes.hashtag(ht.tag)) }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Tag, contentDescription = null, tint = AppColors.Primary)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("#${ht.tag}", color = AppColors.Primary, fontWeight = FontWeight.Bold)
                                        Text("${ht.postsCount} ${AppStrings.tr("posts")}", color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = ext.textSecondary)
                                }
                            }
                        }
                    }
                    if (selectedTab == 0 || selectedTab == 1) {
                        items(people, key = { "p_${it.id}" }) { u ->
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigate(InfluxRoutes.profile(u.id)) }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 44.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(u.name, color = ext.textMain, fontWeight = FontWeight.Bold)
                                        Text("@${u.username.orEmpty()}", color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (selectedTab == 0 || selectedTab == 2) {
                        items(groups, key = { "g_${it.id}" }) { g ->
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onNavigate(InfluxRoutes.groupDetails(g.id)) }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CustomAvatar(imageUrl = g.fullAvatar, name = g.name, size = 44.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(g.name, color = ext.textMain, fontWeight = FontWeight.Bold)
                                        Text("${g.memberCount} ${AppStrings.tr("members")}", color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (selectedTab == 0 || selectedTab == 3) {
                        items(posts, key = { "post_${it.id}" }) { p ->
                            PostCard(
                                post = p,
                                currentUserId = currentUser?.id ?: 0,
                                onAuthorClick = { onNavigate(InfluxRoutes.profile(it)) },
                                onPostClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                                onReactionClick = { id, type -> viewModel.togglePostReaction(id, type) },
                                onCommentClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                                onShareClick = { viewModel.sharePost(it, null) },
                                onSaveClick = { viewModel.toggleSavePost(it) },
                                onHideClick = { viewModel.hidePost(it) },
                                onReportClick = { viewModel.reportPost(it, "spam") },
                                onDeleteClick = { viewModel.deletePost(it) },
                                onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomPageScreen(
    slug: String,
    title: String,
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    var page by remember { mutableStateOf<CustomPageItem?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(slug) {
        isLoading = true
        page = viewModel.repo.getCustomPageDetail(slug)
        isLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(page?.title?.ifBlank { title } ?: title, fontWeight = FontWeight.Bold) },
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
        } else {
            val cleanText = remember(page?.content) {
                HtmlCompat.fromHtml(page?.content.orEmpty(), HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = cleanText.ifBlank { AppStrings.tr("empty_data") },
                    color = ext.textMain,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            }
        }
    }
}
