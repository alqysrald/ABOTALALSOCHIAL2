package com.influx.app.ui.screens.feed

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.influx.app.data.models.StoryGroup
import com.influx.app.data.models.UserModel
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.utils.UrlUtils
import kotlinx.coroutines.delay

@Composable
fun StoriesRow(
    currentUser: UserModel?,
    stories: List<StoryGroup>,
    onAddStoryClick: () -> Unit,
    onStoryGroupClick: (StoryGroup) -> Unit
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "add_story") {
                AddStoryCard(currentUser = currentUser, onClick = onAddStoryClick)
            }
            items(stories, key = { it.user.id }) { group ->
                StoryGroupCard(group = group, onClick = { onStoryGroupClick(group) })
            }
        }
    }
}

@Composable
private fun AddStoryCard(
    currentUser: UserModel?,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Box(
        modifier = Modifier
            .width(108.dp)
            .height(180.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ext.cardBg)
            .border(
                1.2.dp,
                Brush.verticalGradient(listOf(ext.primary.copy(alpha = 0.55f), ext.accentRed.copy(alpha = 0.45f))),
                RoundedCornerShape(18.dp)
            )
            .testTag("add_story_card")
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = currentUser?.avatarFullUrl ?: UrlUtils.avatarFallbackUrl("User"),
                contentDescription = AppStrings.tr("add_story"),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.66f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.34f)
                    .background(ext.cardBg)
                    .padding(top = 18.dp, bottom = 6.dp, start = 6.dp, end = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = AppStrings.tr("add_story"),
                    color = ext.textMain,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 24.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(ext.brandBlue, ext.primary, ext.accentRed))
                )
                .border(2.5.dp, ext.cardBg, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun StoryGroupCard(
    group: StoryGroup,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val firstStory = group.stories.firstOrNull()
    val bgHex = firstStory?.bgColor?.let { parseColorSafe(it) } ?: ext.brandBlue

    val infinite = rememberInfiniteTransition(label = "story_ring")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "ring_angle"
    )

    val ringBrush = if (group.hasUnseen) {
        Brush.sweepGradient(listOf(ext.brandBlue, ext.primary, Color.White, ext.accentRed, ext.brandBlue))
    } else {
        Brush.linearGradient(listOf(Color.Gray.copy(alpha = 0.55f), Color.Gray.copy(alpha = 0.35f)))
    }

    Box(
        modifier = Modifier
            .width(108.dp)
            .height(180.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bgHex)
            .border(
                width = if (group.hasUnseen) 1.5.dp else 0.5.dp,
                brush = ringBrush,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
    ) {
        if (firstStory?.fullMediaUrl != null) {
            AsyncImage(
                model = firstStory.fullMediaUrl,
                contentDescription = group.user.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!firstStory?.content.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(bgHex, ext.accentRed.copy(alpha = 0.65f))))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = firstStory?.content.orEmpty(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
        )

        // Animated rotating Blue-White-Red ring around avatar
        Box(
            modifier = Modifier
                .padding(8.dp)
                .size(42.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .rotate(if (group.hasUnseen) angle else 0f)
                    .clip(CircleShape)
                    .border(2.5.dp, ringBrush, CircleShape)
            )
            CustomAvatar(imageUrl = group.user.avatarFullUrl, name = group.user.name, size = 34.dp)
        }

        if (group.stories.size > 1) {
            Surface(
                color = ext.accentRed.copy(alpha = 0.9f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    "${group.stories.size}",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Text(
            text = group.user.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        )
    }
}

@Composable
fun StoryViewerDialog(
    group: StoryGroup,
    onDismiss: () -> Unit,
    onViewStory: (Int) -> Unit,
    onReactStory: (Int, String) -> Unit,
    onReplyStory: (Int, String) -> Unit
) {
    val ext = LocalInfluxColors.current
    var index by remember { mutableIntStateOf(0) }
    val stories = group.stories
    if (stories.isEmpty()) {
        onDismiss()
        return
    }
    val current = stories[index.coerceIn(0, stories.lastIndex)]
    var replyText by remember { mutableStateOf("") }
    var isPaused by remember { mutableStateOf(false) }
    var progress by remember(current.id) { mutableFloatStateOf(0f) }
    var sentEmoji by remember { mutableStateOf<String?>(null) }

    // Auto-advancing 5s segmented story timer
    LaunchedEffect(current.id, isPaused) {
        onViewStory(current.id)
        val stepMs = 50L
        val totalMs = 5000L
        while (progress < 1f) {
            if (!isPaused) {
                delay(stepMs)
                progress = (progress + stepMs.toFloat() / totalMs).coerceAtMost(1f)
            } else {
                delay(80L)
            }
        }
        if (index < stories.lastIndex) {
            index++
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(sentEmoji) {
        if (sentEmoji != null) {
            delay(900)
            sentEmoji = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
        ) {
            if (current.fullMediaUrl != null) {
                AsyncImage(
                    model = current.fullMediaUrl,
                    contentDescription = group.user.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val bg = current.bgColor?.let { parseColorSafe(it) } ?: ext.brandBlue
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(bg, ext.accentRed.copy(alpha = 0.72f))))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = current.content.orEmpty(),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Tap zones + press-and-hold pause
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(current.id) {
                        detectTapGestures(
                            onPress = {
                                isPaused = true
                                tryAwaitRelease()
                                isPaused = false
                            },
                            onTap = { offset ->
                                if (offset.x < size.width / 3f) {
                                    if (index > 0) index-- else onDismiss()
                                } else {
                                    if (index < stories.lastIndex) index++ else onDismiss()
                                }
                            }
                        )
                    }
            ) {}

            // Reaction floating toast feedback
            if (sentEmoji != null) {
                Text(
                    text = sentEmoji!!,
                    fontSize = 54.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Top segmented auto-advancing progress bars + user info
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { i, _ ->
                        val p = when {
                            i < index -> 1f
                            i == index -> progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { p },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.30f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CustomAvatar(imageUrl = group.user.avatarFullUrl, name = group.user.name, size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.user.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        if (isPaused) {
                            Text("متوقف مؤقتاً", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                    }
                }
            }

            // Bottom quick reactions + reply bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                    .padding(12.dp)
            ) {
                if (!current.content.isNullOrBlank() && current.fullMediaUrl != null) {
                    Text(
                        text = current.content,
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                // Quick emoji reaction strip
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("love" to "❤️", "haha" to "😂", "wow" to "😮", "fire" to "🔥", "clap" to "👏").forEach { (key, emoji) ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable {
                                    sentEmoji = emoji
                                    onReactStory(current.id, key)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text(AppStrings.tr("reply"), color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (replyText.isNotBlank()) {
                                onReplyStory(current.id, replyText)
                                replyText = ""
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = Color.White)
                    }
                }
            }
        }
    }
}

fun parseColorSafe(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = when (clean.length) {
            6 -> "FF$clean".toLong(16)
            8 -> clean.toLong(16)
            else -> return null
        }
        Color(value)
    } catch (_: Exception) {
        null
    }
}
