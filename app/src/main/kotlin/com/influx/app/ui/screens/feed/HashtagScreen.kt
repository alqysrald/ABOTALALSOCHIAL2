package com.influx.app.ui.screens.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.data.models.PostModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HashtagScreen(
    tag: String,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()
    val cleanTag = remember(tag) { tag.removePrefix("#").trim() }

    var posts by remember { mutableStateOf<List<PostModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }

    fun load(pull: Boolean = false) {
        scope.launch {
            if (pull) isRefreshing = true else isLoading = true
            when (val res = viewModel.repo.getPostsByHashtag(cleanTag)) {
                is RepoResult.Success -> posts = res.data.first
                is RepoResult.Error -> Unit
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(cleanTag) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("#$cleanTag", fontWeight = FontWeight.ExtraBold, color = AppColors.Primary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { load(pull = true) },
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item(key = "hashtag_header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .background(
                                Brush.horizontalGradient(listOf(AppColors.BrandBlue, Color(0xFF0284C7))),
                                RoundedCornerShape(18.dp)
                            )
                            .padding(18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Tag, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("#$cleanTag", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "${posts.size} ${AppStrings.tr("posts")}",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                if (isLoading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = AppColors.Primary)
                        }
                    }
                } else if (posts.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                        }
                    }
                } else {
                    items(posts, key = { it.id }) { post ->
                        PostCard(
                            post = post,
                            currentUserId = currentUser?.id ?: 0,
                            onAuthorClick = { onNavigate(InfluxRoutes.profile(it)) },
                            onPostClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                            onReactionClick = { id, type ->
                                viewModel.togglePostReaction(id, type)
                                load(pull = true)
                            },
                            onCommentClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                            onShareClick = { viewModel.sharePost(it, null) },
                            onSaveClick = { viewModel.toggleSavePost(it) },
                            onHideClick = { viewModel.hidePost(it); load(pull = true) },
                            onReportClick = { viewModel.reportPost(it, "spam") },
                            onDeleteClick = { viewModel.deletePost(it); load(pull = true) },
                            onHashtagClick = { nextTag ->
                                if (!nextTag.equals(cleanTag, ignoreCase = true)) {
                                    onNavigate(InfluxRoutes.hashtag(nextTag))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
