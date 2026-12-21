package com.influx.app.ui.screens.feed

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.PostModel
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.*
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PostCard(
    post: PostModel,
    currentUserId: Int,
    onAuthorClick: (Int) -> Unit,
    onPostClick: (Int) -> Unit,
    onReactionClick: (Int, String) -> Unit,
    onCommentClick: (Int) -> Unit,
    onShareClick: (Int) -> Unit,
    onSaveClick: (Int) -> Unit,
    onHideClick: (Int) -> Unit,
    onReportClick: (Int) -> Unit,
    onDeleteClick: (Int) -> Unit,
    onHashtagClick: (String) -> Unit = {},
    onMentionClick: (String) -> Unit = {}
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showMenu by remember { mutableStateOf(false) }
    var showReactions by remember { mutableStateOf(false) }
    var showReactionBreakdown by remember { mutableStateOf(false) }
    var burstTrigger by remember { mutableIntStateOf(0) }
    var burstEmoji by remember { mutableStateOf<String?>(null) }

    val activeSpec = remember(post.userReaction) { LuxuryReactions.specFor(post.userReaction) }

    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .border(0.5.dp, ext.divider.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .clickable { onPostClick(post.id) }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.clickable {
                        post.user?.id?.let { onAuthorClick(it) }
                    }
                ) {
                    CustomAvatar(
                        imageUrl = post.user?.avatarFullUrl,
                        name = post.user?.name ?: "User",
                        size = 44.dp,
                        isOnline = post.user?.isOnline == true
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.user?.name ?: "User",
                            color = ext.textMain,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { post.user?.id?.let { onAuthorClick(it) } }
                        )
                        if (post.user?.isCreatorOrAdmin == true || (!post.user?.profileType.isNullOrBlank() && post.user?.profileType != "user")) {
                            Spacer(modifier = Modifier.width(4.dp))
                            ProfessionalBadge(
                                profileType = if (post.user?.role == "admin") "business" else (post.user?.profileType ?: "creator"),
                                size = 15.dp
                            )
                        }
                        if (!post.feeling.isNullOrBlank()) {
                            Text(
                                text = " • ${post.feeling}",
                                color = ext.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!post.groupName.isNullOrBlank()) {
                        Text(
                            text = post.groupName,
                            color = AppColors.Primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    } else if (!post.fanPageName.isNullOrBlank()) {
                        Text(
                            text = post.fanPageName,
                            color = AppColors.Primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.createdAtHuman.orEmpty(),
                            color = ext.textSecondary,
                            fontSize = 11.sp
                        )
                        if (!post.location.isNullOrBlank()) {
                            Text(
                                text = " • 📍 ${post.location}",
                                color = ext.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Post menu", tint = ext.textSecondary)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (post.isSaved) AppStrings.tr("unsave_post") else AppStrings.tr("save_post")) },
                            leadingIcon = { Icon(Icons.Filled.BookmarkBorder, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onSaveClick(post.id)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppStrings.tr("hide_post")) },
                            leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onHideClick(post.id)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(AppStrings.tr("report_post")) },
                            leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onReportClick(post.id)
                            }
                        )
                        if (post.userId == currentUserId) {
                            DropdownMenuItem(
                                text = { Text(AppStrings.tr("delete_post"), color = AppColors.Error) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = AppColors.Error) },
                                onClick = {
                                    showMenu = false
                                    onDeleteClick(post.id)
                                }
                            )
                        }
                    }
                }
            }

            // Content (Colored Post or Regular Text with clickable #hashtags)
            val bgCol = parseColorSafe(post.backgroundColor)
            if (!post.content.isNullOrBlank()) {
                if (bgCol != null && post.media.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 190.dp)
                            .background(bgCol)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        HashtagAnnotatedText(
                            text = post.content,
                            textColor = Color.White,
                            hashtagColor = Color.Yellow,
                            mentionColor = Color(0xFFFFCDD2),
                            fontSize = 20.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            onHashtagClick = onHashtagClick,
                            onMentionClick = onMentionClick
                        )
                    }
                } else {
                    HashtagAnnotatedText(
                        text = post.content,
                        textColor = ext.textMain,
                        hashtagColor = ext.primary,
                        mentionColor = ext.accentRed,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        onHashtagClick = onHashtagClick,
                        onMentionClick = onMentionClick,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            // Embedded YouTube player (auto-detected or explicitly attached)
            val ytId = post.youtubeVideoId
            if (!ytId.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                YouTubeEmbedPlayer(
                    videoId = ytId,
                    height = 220.dp,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }

            // Link preview if available (hide duplicate preview if already rendered as YouTube)
            if (!post.linkPreviewUrl.isNullOrBlank() && ytId.isNullOrBlank()) {
                Surface(
                    color = ext.divider.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(post.linkPreviewUrl))) }
                        }
                ) {
                    Column {
                        if (!post.linkPreviewImage.isNullOrBlank()) {
                            AsyncImage(
                                model = post.linkPreviewImage,
                                contentDescription = post.linkPreviewTitle ?: "Link preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                            )
                        }
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (!post.linkPreviewTitle.isNullOrBlank()) {
                                Text(post.linkPreviewTitle, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            if (!post.linkPreviewDesc.isNullOrBlank()) {
                                Text(post.linkPreviewDesc, color = ext.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text(post.linkPreviewUrl, color = ext.primary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Media gallery
            if (post.media.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                val first = post.media.first()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 360.dp)
                        .background(Color.Black.copy(alpha = 0.05f))
                ) {
                    AsyncImage(
                        model = first.fullUrl,
                        contentDescription = "Post media",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (first.mediaType == "video") {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                    if (post.media.size > 1) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "+${post.media.size - 1}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Shared Post Preview
            if (post.sharedPost != null) {
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .border(1.dp, ext.divider, RoundedCornerShape(12.dp))
                        .clickable { onPostClick(post.sharedPost.id) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CustomAvatar(imageUrl = post.sharedPost.user?.avatarFullUrl, size = 28.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = post.sharedPost.user?.name ?: "User",
                                color = ext.textMain,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        if (!post.sharedPost.content.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HashtagAnnotatedText(
                                text = post.sharedPost.content,
                                textColor = ext.textMain,
                                fontSize = 13.sp,
                                onHashtagClick = onHashtagClick
                            )
                        }
                        post.sharedPost.media.firstOrNull()?.let { sm ->
                            Spacer(modifier = Modifier.height(8.dp))
                            AsyncImage(
                                model = sm.fullUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
            }

            // Stats Row (Stacked Emoji Reactions + Views + Comments + Shares)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReactionSummaryRow(
                    summary = post.reactionSummary,
                    totalLikes = post.likesCount,
                    fallbackReaction = post.userReaction,
                    onClick = { showReactionBreakdown = true }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (post.commentsCount > 0) {
                        Text(
                            text = "${post.commentsCount} ${AppStrings.tr("comments")}",
                            color = ext.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (post.sharesCount > 0) {
                        Text(
                            text = "${post.sharesCount} ${AppStrings.tr("share")}",
                            color = ext.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (post.viewsCount > 0) {
                        Text(
                            text = "${post.viewsCount} 👁️",
                            color = ext.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = ext.divider, modifier = Modifier.padding(horizontal = 14.dp))

            // Actions Bar with Luxury Reaction Picker & Spring Bounce
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    val reactionScale by animateFloatAsState(
                        targetValue = if (post.userReaction != null) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "like_btn_scale"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {
                                    val target = post.userReaction ?: "like"
                                    if (post.userReaction == null) {
                                        burstEmoji = LuxuryReactions.specFor(target)?.emoji ?: "👍"
                                        burstTrigger++
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onReactionClick(post.id, target)
                                },
                                onLongClick = { showReactions = true }
                            )
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.scale(reactionScale)
                        ) {
                            Text(activeSpec?.emoji ?: "👍", fontSize = 17.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeSpec?.let { AppStrings.tr(it.labelKey) } ?: AppStrings.tr("like"),
                                color = activeSpec?.accent ?: ext.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                        ReactionBurstOverlay(emoji = burstEmoji, triggerKey = burstTrigger)
                    }

                    // Quick Reaction Picker trigger button
                    IconButton(
                        onClick = { showReactions = true },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Filled.AddReaction,
                            contentDescription = AppStrings.tr("choose_reaction"),
                            tint = ext.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    PostActionButton(
                        icon = Icons.Filled.ChatBubbleOutline,
                        label = AppStrings.tr("comment"),
                        modifier = Modifier.weight(1f),
                        onClick = { onCommentClick(post.id) }
                    )

                    PostActionButton(
                        icon = Icons.Filled.Share,
                        label = AppStrings.tr("share"),
                        modifier = Modifier.weight(1f),
                        onClick = { onShareClick(post.id) }
                    )
                }

                if (showReactions) {
                    LuxuryReactionPopup(
                        currentReaction = post.userReaction,
                        onSelect = { type ->
                            burstEmoji = LuxuryReactions.specFor(type)?.emoji ?: "👍"
                            burstTrigger++
                            onReactionClick(post.id, type)
                        },
                        onDismiss = { showReactions = false }
                    )
                }
            }
        }
    }

    if (showReactionBreakdown) {
        AlertDialog(
            onDismissRequest = { showReactionBreakdown = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("reactions"), color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val entries = post.reactionSummary.entries.filter { it.value > 0 }.sortedByDescending { it.value }
                    if (entries.isEmpty()) {
                        Text("${post.likesCount} 👍", color = ext.textMain)
                    } else {
                        entries.forEach { (type, count) ->
                            val spec = LuxuryReactions.specFor(type)
                            if (spec != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${spec.emoji}  ${AppStrings.tr(spec.labelKey)}", color = ext.textMain, fontWeight = FontWeight.SemiBold)
                                    Text(count.toString(), color = spec.accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReactionBreakdown = false }) { Text(AppStrings.tr("close")) }
            }
        )
    }
}

@Composable
private fun PostActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = ext.textSecondary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, color = ext.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}
