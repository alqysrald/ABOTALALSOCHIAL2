package com.influx.app.ui.screens.watch

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.influx.app.data.models.WatchVideoModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@Composable
fun WatchScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    var videos by remember { mutableStateOf<List<WatchVideoModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var playingMediaId by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        isLoading = true
        when (val res = viewModel.repo.getWatchFeed(1)) {
            is RepoResult.Success -> videos = res.data.first
            is RepoResult.Error -> Unit
        }
        isLoading = false
    }

    if (isLoading && videos.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.Primary)
        }
        return
    }

    if (videos.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.OndemandVideo, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text(AppStrings.tr("no_videos_yet"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(AppStrings.tr("be_first_share_video"), color = ext.textSecondary, fontSize = 14.sp)
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        items(videos, key = { it.mediaId }) { item ->
            val post = item.post
            Surface(
                color = ext.cardBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .clickable { post.user?.id?.let { onNavigate(InfluxRoutes.profile(it)) } },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomAvatar(imageUrl = post.user?.avatarFullUrl, name = post.user?.name ?: "User", size = 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(post.user?.name ?: "User", color = ext.textMain, fontWeight = FontWeight.Bold)
                            Text("${item.viewsCount} views • ${post.createdAtHuman.orEmpty()}", color = ext.textSecondary, fontSize = 11.sp)
                        }
                    }

                    if (!post.content.isNullOrBlank()) {
                        Text(
                            text = post.content,
                            color = ext.textMain,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        if (playingMediaId == item.mediaId) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val mc = MediaController(ctx)
                                        mc.setAnchorView(this)
                                        setMediaController(mc)
                                        setVideoURI(Uri.parse(item.fullVideoUrl))
                                        start()
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable {
                                        playingMediaId = item.mediaId
                                        scope.launch { viewModel.repo.incrementPostView(post.id) }
                                    }
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(AppColors.Primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(36.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = {
                            scope.launch {
                                val res = viewModel.repo.toggleReaction(post.id, "like")
                                if (res is RepoResult.Success) {
                                    val (reaction, count, summary) = res.data
                                    videos = videos.map { v ->
                                        if (v.mediaId == item.mediaId) {
                                            v.copy(
                                                post = v.post.copy(
                                                    userReaction = reaction,
                                                    likesCount = count,
                                                    reactionSummary = summary
                                                )
                                            )
                                        } else v
                                    }
                                }
                            }
                        }) {
                            Text(
                                text = "👍 ${AppStrings.tr("like")} (${post.likesCount})",
                                color = if (post.userReaction != null) AppColors.Primary else ext.textMain
                            )
                        }
                        TextButton(onClick = { onNavigate(InfluxRoutes.singlePost(post.id)) }) {
                            Text("💬 ${AppStrings.tr("comment")} (${post.commentsCount})")
                        }
                        TextButton(onClick = { viewModel.sharePost(post.id, null) }) {
                            Text("↗ ${AppStrings.tr("share")}")
                        }
                    }
                }
            }
        }
    }
}
