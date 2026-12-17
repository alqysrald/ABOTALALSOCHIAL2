package com.influx.app.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import coil.compose.AsyncImage
import com.influx.app.data.models.BlogModel
import com.influx.app.data.models.EventModel
import com.influx.app.data.models.ForumCategoryModel
import com.influx.app.data.models.ForumTopicModel
import com.influx.app.data.models.ThreadModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlogsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    var blogs by remember { mutableStateOf<List<BlogModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedBlog by remember { mutableStateOf<BlogModel?>(null) }

    LaunchedEffect(Unit) {
        blogs = viewModel.modulesRepo.getBlogs()
        isLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("news_and_blogs"), fontWeight = FontWeight.Bold) },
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
        } else if (blogs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(blogs, key = { it.id }) { blog ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                            .clickable { selectedBlog = blog }
                    ) {
                        Column {
                            if (!blog.fullFeaturedImage.isNullOrBlank()) {
                                AsyncImage(
                                    model = blog.fullFeaturedImage,
                                    contentDescription = blog.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(170.dp)
                                )
                            }
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(blog.category ?: "Article", color = AppColors.Primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(blog.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                if (!blog.excerpt.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(blog.excerpt, color = ext.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${blog.authorName ?: "Editor"} • ${blog.readingTime} min read",
                                    color = ext.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedBlog?.let { b ->
        val cleanText = remember(b.content, b.excerpt) {
            HtmlCompat.fromHtml(b.content ?: b.excerpt.orEmpty(), HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
        }
        AlertDialog(
            onDismissRequest = { selectedBlog = null },
            containerColor = ext.cardBg,
            title = { Text(b.title, color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (!b.fullFeaturedImage.isNullOrBlank()) {
                        AsyncImage(
                            model = b.fullFeaturedImage,
                            contentDescription = b.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Text(cleanText, color = ext.textMain, fontSize = 14.sp, lineHeight = 20.sp)
                }
            },
            confirmButton = { TextButton(onClick = { selectedBlog = null }) { Text(AppStrings.tr("close")) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var discover by remember { mutableStateOf<List<EventModel>>(emptyList()) }
    var attending by remember { mutableStateOf<List<EventModel>>(emptyList()) }
    var hosted by remember { mutableStateOf<List<EventModel>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }

    fun load() {
        scope.launch {
            isLoading = true
            val res = viewModel.modulesRepo.getEvents()
            discover = res.first
            attending = res.second
            hosted = res.third
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("events"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = ext.cardBg) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Discover") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Attending") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Hosted") })
            }
            val list = when (selectedTab) {
                0 -> discover
                1 -> attending
                else -> hosted
            }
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { ev ->
                        Surface(
                            color = ext.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                        ) {
                            Column {
                                if (!ev.fullCoverImage.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ev.fullCoverImage,
                                        contentDescription = ev.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(150.dp)
                                    )
                                }
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("${ev.startDateFormatted.orEmpty()} ${ev.startTimeFormatted.orEmpty()}", color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(ev.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    if (!ev.location.isNullOrBlank()) {
                                        Text(ev.location, color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { scope.launch { viewModel.modulesRepo.attendEvent(ev.id, "going"); load() } },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (ev.userStatus == "going") AppColors.Success else AppColors.Primary
                                            )
                                        ) {
                                            Text("Going (${ev.goingCount})", color = Color.White)
                                        }
                                        OutlinedButton(
                                            onClick = { scope.launch { viewModel.modulesRepo.attendEvent(ev.id, "interested"); load() } }
                                        ) {
                                            Text("Interested (${ev.interestedCount})")
                                        }
                                    }
                                }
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
fun ForumScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var categories by remember { mutableStateOf<List<ForumCategoryModel>>(emptyList()) }
    var topics by remember { mutableStateOf<List<ForumTopicModel>>(emptyList()) }
    var selectedCategoryId by remember { mutableStateOf<Int?>(null) }
    var activeTopic by remember { mutableStateOf<ForumTopicModel?>(null) }
    var showCreateTopic by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    fun load() {
        scope.launch {
            isLoading = true
            val res = viewModel.modulesRepo.getForumData(categoryId = selectedCategoryId)
            categories = res.first
            topics = res.second
            isLoading = false
        }
    }

    LaunchedEffect(selectedCategoryId) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("community_forum"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateTopic = true },
                containerColor = AppColors.Primary,
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New Topic")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(selected = selectedCategoryId == null, onClick = { selectedCategoryId = null }, label = { Text("All") })
                    }
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(selected = selectedCategoryId == cat.id, onClick = { selectedCategoryId = cat.id }, label = { Text(cat.name) })
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            } else if (topics.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(topics, key = { it.id }) { topic ->
                        Surface(
                            color = ext.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                                .clickable {
                                    scope.launch {
                                        activeTopic = viewModel.modulesRepo.getForumTopic(topic.slug) ?: topic
                                    }
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(topic.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(topic.content, color = ext.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "${topic.authorName ?: "Member"} • ${topic.repliesCount} replies • ${topic.viewsCount} views",
                                    color = AppColors.Primary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeTopic?.let { topic ->
        var replyText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeTopic = null },
            containerColor = ext.cardBg,
            title = { Text(topic.title, color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(topic.content, color = ext.textMain, fontSize = 14.sp)
                    HorizontalDivider(color = ext.divider)
                    topic.replies.forEach { r ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(r.authorName, color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(r.content, color = ext.textMain, fontSize = 13.sp)
                        }
                    }
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text(AppStrings.tr("reply")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = replyText.isNotBlank(),
                    onClick = {
                        scope.launch {
                            if (viewModel.modulesRepo.postForumReply(topic.slug, replyText.trim()) is RepoResult.Success) {
                                activeTopic = viewModel.modulesRepo.getForumTopic(topic.slug)
                                replyText = ""
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text(AppStrings.tr("reply"), color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { activeTopic = null }) { Text(AppStrings.tr("close")) } }
        )
    }

    if (showCreateTopic) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        val catId = selectedCategoryId ?: categories.firstOrNull()?.id ?: 1
        AlertDialog(
            onDismissRequest = { showCreateTopic = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("community_forum"), color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Content") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank() && body.isNotBlank(),
                    onClick = {
                        scope.launch {
                            if (viewModel.modulesRepo.createForumTopic(catId, title.trim(), body.trim()) is RepoResult.Success) {
                                showCreateTopic = false
                                load()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text(AppStrings.tr("submit"), color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showCreateTopic = false }) { Text(AppStrings.tr("cancel")) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var threads by remember { mutableStateOf<List<ThreadModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var newThreadText by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            isLoading = true
            threads = viewModel.modulesRepo.getThreads()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("threads"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(ext.cardBg).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newThreadText,
                    onValueChange = { newThreadText = it },
                    placeholder = { Text(AppStrings.tr("post_placeholder")) },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    enabled = newThreadText.isNotBlank(),
                    onClick = {
                        scope.launch {
                            if (viewModel.modulesRepo.createThread(newThreadText.trim()) is RepoResult.Success) {
                                newThreadText = ""
                                load()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text(AppStrings.tr("publish"), color = Color.White) }
            }
            HorizontalDivider(color = ext.divider)

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            } else if (threads.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(threads, key = { it.id }) { th ->
                        Surface(
                            color = ext.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CustomAvatar(imageUrl = th.authorAvatar, name = th.authorName ?: "User", size = 34.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(th.authorName ?: "User", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(th.content, color = ext.textMain, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            if (viewModel.modulesRepo.reactThread(th.id)) load()
                                        }
                                    }
                                ) {
                                    Text("❤️ ${th.likesCount} ${AppStrings.tr("like")}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
