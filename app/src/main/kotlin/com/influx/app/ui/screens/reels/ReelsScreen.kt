package com.influx.app.ui.screens.reels

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.influx.app.data.models.CommentModel
import com.influx.app.data.models.PostModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.HashtagAnnotatedText
import com.influx.app.ui.components.LuxuryReactionPopup
import com.influx.app.ui.components.LuxuryReactions
import com.influx.app.ui.components.YouTubeEmbedPlayer
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    initialPostId: Int? = null
) {
    val ext = LocalInfluxColors.current
    val reels by viewModel.reels.collectAsState()
    val isLoading by viewModel.reelsLoading.collectAsState()
    val scope = rememberCoroutineScope()
    var isMuted by remember { mutableStateOf(false) }
    var activeCommentPostId by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        if (reels.isEmpty()) viewModel.refreshReels()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { viewModel.refreshReels() },
            modifier = Modifier.fillMaxSize()
        ) {
            if (reels.isEmpty() && !isLoading) {
                // Luxury empty state inviting creator to post first Reel
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(ext.brandBlue.copy(alpha = 0.85f), Color.Black, ext.accentRed.copy(alpha = 0.35f))
                            )
                        )
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(46.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("لا توجد مقاطع ريلز بعد", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "كن أول من ينشر فيديو ريلز احترافي أو YouTube Shorts لمجتمع ABOTALAL!",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = { onNavigate(InfluxRoutes.createPost(mode = "reel")) },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.accentRed),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("reels_empty_create_button")
                        ) {
                            Icon(Icons.Filled.VideoCall, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("إنشاء ريلز الآن", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (reels.isNotEmpty()) {
                val startIdx = remember(reels, initialPostId) {
                    initialPostId?.let { id -> reels.indexOfFirst { it.id == id }.takeIf { it >= 0 } } ?: 0
                }
                val pagerState = rememberPagerState(initialPage = startIdx, pageCount = { reels.size })

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().testTag("reels_vertical_pager"),
                    beyondViewportPageCount = 1
                ) { page ->
                    val reel = reels[page]
                    val isActive = pagerState.currentPage == page
                    ReelPageItem(
                        reel = reel,
                        isActive = isActive,
                        isMuted = isMuted,
                        onToggleMute = { isMuted = !isMuted },
                        onReact = { type -> viewModel.toggleReelReaction(reel.id, type) },
                        onSave = { viewModel.toggleReelSave(reel.id) },
                        onOpenComments = { activeCommentPostId = reel.id },
                        onShare = { viewModel.sharePost(reel.id, null) },
                        onFollow = {
                            scope.launch {
                                viewModel.repo.sendFriendRequest(reel.userId)
                            }
                        },
                        onUserClick = { onNavigate(InfluxRoutes.profile(reel.userId)) },
                        onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) },
                        onMentionClick = { username ->
                            viewModel.resolveProfileByUsername(username) { uid ->
                                onNavigate(InfluxRoutes.profile(uid))
                            }
                        }
                    )
                }
            }
        }

        // Top floating overlay header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("reels_back_button")) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = Color.White)
                    }
                }
            }
            Text(
                text = "Reels • الريلز",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            // Create Reel button
            Surface(
                color = ext.accentRed,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onNavigate(InfluxRoutes.createPost(mode = "reel")) }
                    .testTag("reels_create_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إنشاء ريلز", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }

    activeCommentPostId?.let { pid ->
        ReelCommentsSheet(
            postId = pid,
            viewModel = viewModel,
            onDismiss = { activeCommentPostId = null },
            onUserClick = { uid ->
                activeCommentPostId = null
                onNavigate(InfluxRoutes.profile(uid))
            },
            onHashtagClick = { tag ->
                activeCommentPostId = null
                onNavigate(InfluxRoutes.hashtag(tag))
            },
            onMentionClick = { username ->
                activeCommentPostId = null
                viewModel.resolveProfileByUsername(username) { uid ->
                    onNavigate(InfluxRoutes.profile(uid))
                }
            }
        )
    }
}

@Composable
private fun ReelPageItem(
    reel: PostModel,
    isActive: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onReact: (String) -> Unit,
    onSave: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onFollow: () -> Unit,
    onUserClick: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var showHeartBurst by remember { mutableStateOf(false) }
    var showReactionDock by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var followed by remember { mutableStateOf(false) }

    val videoMedia = remember(reel) { reel.media.firstOrNull { it.mediaType == "video" } }
    val imageFallback = remember(reel) { reel.media.firstOrNull()?.fullUrl }
    val youtubeId = reel.youtubeVideoId

    val reactSpec = remember(reel.userReaction) { LuxuryReactions.specFor(reel.userReaction) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(reel.id) {
                detectTapGestures(
                    onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onReact("love")
                        showHeartBurst = true
                        scope.launch {
                            delay(750)
                            showHeartBurst = false
                        }
                    },
                    onTap = {
                        if (youtubeId == null) isPaused = !isPaused
                    }
                )
            }
    ) {
        // Background Video / YouTube Short / Image fallback
        when {
            videoMedia != null -> {
                val mediaUrl = videoMedia.fullUrl
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(mediaUrl))
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                val vol = if (isMuted) 0f else 1f
                                mp.setVolume(vol, vol)
                                if (isActive && !isPaused) start()
                            }
                            setOnErrorListener { _, _, _ -> true }
                        }
                    },
                    update = { view ->
                        runCatching {
                            if (isActive && !isPaused) {
                                if (!view.isPlaying) view.start()
                            } else {
                                if (view.isPlaying) view.pause()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            !youtubeId.isNullOrBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(ext.brandBlue.copy(0.45f), Color.Black, ext.accentRed.copy(0.3f)))),
                    contentAlignment = Alignment.Center
                ) {
                    YouTubeEmbedPlayer(
                        videoId = youtubeId,
                        height = 360.dp,
                        autoStart = false,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
            !imageFallback.isNullOrBlank() -> {
                AsyncImage(
                    model = imageFallback,
                    contentDescription = reel.content ?: "ريلز",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(ext.brandBlue, Color(0xFF0A1020), ext.accentRed)))
                )
            }
        }

        // Bottom readability scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
        )

        // Pause indicator
        if (isPaused && videoMedia != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "متابعة", tint = Color.White, modifier = Modifier.size(44.dp))
            }
        }

        // Double-tap heart burst animation
        AnimatedVisibility(
            visible = showHeartBurst,
            enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(tween(120)),
            exit = scaleOut(tween(240)) + fadeOut(tween(240)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color(0xFFEF4444),
                modifier = Modifier.size(110.dp)
            )
        }

        // Right-side floating Facebook-style action rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 36.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Creator Avatar + Follow plus badge
            Box(contentAlignment = Alignment.BottomCenter) {
                AsyncImage(
                    model = reel.user?.avatarFullUrl,
                    contentDescription = reel.user?.name ?: "صانع المحتوى",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                        .clickable(onClick = onUserClick)
                )
                if (!followed) {
                    Box(
                        modifier = Modifier
                            .offset(y = 8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(ext.accentRed)
                            .border(1.5.dp, Color.White, CircleShape)
                            .clickable {
                                followed = true
                                onFollow()
                                Toast.makeText(context, "تم إرسال طلب المتابعة", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "متابعة", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Like button with reaction dock on long-press
            Box(contentAlignment = Alignment.Center) {
                if (showReactionDock) {
                    LuxuryReactionPopup(
                        currentReaction = reel.userReaction,
                        onSelect = { onReact(it) },
                        onDismiss = { showReactionDock = false }
                    )
                }
                val heartScale by animateFloatAsState(
                    targetValue = if (reel.userReaction != null) 1.18f else 1f,
                    animationSpec = spring(Spring.DampingRatioMediumBouncy),
                    label = "reel_react_scale"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .pointerInput(reel.id) {
                            detectTapGestures(
                                onTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onReact("like")
                                },
                                onLongPress = { showReactionDock = true }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .scale(heartScale)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.38f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (reactSpec != null && reactSpec.type != "like") {
                            Text(reactSpec.emoji, fontSize = 24.sp)
                        } else {
                            Icon(
                                if (reel.userReaction != null) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "إعجاب",
                                tint = if (reel.userReaction != null) ext.accentRed else Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = reel.likesCount.toString(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Comments
            ReelRailAction(
                icon = Icons.Filled.ChatBubble,
                label = reel.commentsCount.toString(),
                contentDesc = "التعليقات",
                onClick = onOpenComments
            )

            // Share / Repost
            ReelRailAction(
                icon = Icons.AutoMirrored.Filled.Send,
                label = reel.sharesCount.toString(),
                contentDesc = "مشاركة",
                onClick = {
                    onShare()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, reel.content ?: "شاهد هذا الريلز على ABOTALAL!")
                    }
                    runCatching { context.startActivity(Intent.createChooser(shareIntent, "مشاركة الريلز")) }
                }
            )

            // Save / Bookmark
            ReelRailAction(
                icon = if (reel.isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                label = if (reel.isSaved) "محفوظ" else "حفظ",
                contentDesc = "حفظ",
                tint = if (reel.isSaved) Color(0xFFFBBF24) else Color.White,
                onClick = onSave
            )

            // Mute toggle (for uploaded videos)
            if (videoMedia != null) {
                IconButton(onClick = onToggleMute) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = "الصوت",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Bottom-start overlay: User Account + Caption + Audio Track
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 14.dp, bottom = 28.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onUserClick)
            ) {
                Text(
                    text = reel.user?.name ?: "مبدع ABOTALAL",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (reel.user?.kycStatus == "approved" || reel.user?.role == "admin") {
                    Spacer(Modifier.width(5.dp))
                    Icon(Icons.Filled.Verified, contentDescription = "موثّق", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                }
            }
            if (!reel.user?.username.isNullOrBlank()) {
                Text(
                    text = "@${reel.user?.username}",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(onClick = onUserClick)
                )
            }
            Spacer(Modifier.height(8.dp))
            if (!reel.content.isNullOrBlank()) {
                HashtagAnnotatedText(
                    text = reel.content,
                    textColor = Color.White,
                    hashtagColor = Color(0xFF60A5FA),
                    mentionColor = Color(0xFFFCA5A5),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    onHashtagClick = onHashtagClick,
                    onMentionClick = onMentionClick
                )
                Spacer(Modifier.height(10.dp))
            }
            // Audio Track pill
            Surface(
                color = Color.Black.copy(alpha = 0.42f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (youtubeId != null) "YouTube Shorts • ${reel.user?.name ?: "ABOTALAL"}"
                        else "الصوت الأصلي • ${reel.user?.name ?: "ABOTALAL"}",
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ReelRailAction(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = contentDesc, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelCommentsSheet(
    postId: Int,
    viewModel: InfluxViewModel,
    onDismiss: () -> Unit,
    onUserClick: (Int) -> Unit,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf<List<CommentModel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(postId) {
        loading = true
        when (val res = viewModel.repo.getPostDetails(postId)) {
            is RepoResult.Success -> comments = res.data.second
            is RepoResult.Error -> Unit
        }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                "التعليقات (${comments.size})",
                color = ext.textMain,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            HorizontalDivider(color = ext.divider)
            if (loading) {
                Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ext.primary)
                }
            } else if (comments.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text("لا توجد تعليقات بعد. كن أول من يعلّق!", color = ext.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    items(comments, key = { it.id }) { c ->
                        Row(verticalAlignment = Alignment.Top) {
                            AsyncImage(
                                model = c.user?.avatarFullUrl,
                                contentDescription = c.user?.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { c.user?.id?.let(onUserClick) }
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (ext.isDark) Color.White.copy(0.06f) else Color(0xFFF1F5FB))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    c.user?.name ?: "مستخدم",
                                    color = ext.textMain,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.clickable { c.user?.id?.let(onUserClick) }
                                )
                                Spacer(Modifier.height(2.dp))
                                HashtagAnnotatedText(
                                    text = c.content.orEmpty(),
                                    textColor = ext.textMain,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    onHashtagClick = onHashtagClick,
                                    onMentionClick = onMentionClick
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = ext.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("اكتب تعليقاً أو @إشارة...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = input.isNotBlank() && !sending,
                    onClick = {
                        val txt = input.trim()
                        if (txt.isEmpty()) return@IconButton
                        sending = true
                        scope.launch {
                            val res = viewModel.repo.addComment(postId, txt, null)
                            if (res is RepoResult.Success) {
                                comments = comments + res.data
                                input = ""
                            }
                            sending = false
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = ext.primary)
                }
            }
        }
    }
}
