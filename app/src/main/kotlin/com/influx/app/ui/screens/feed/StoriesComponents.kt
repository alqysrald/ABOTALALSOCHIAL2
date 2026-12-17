package com.influx.app.ui.screens.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.utils.UrlUtils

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
            item {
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
            .width(104.dp)
            .height(175.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ext.cardBg)
            .border(1.dp, ext.divider, RoundedCornerShape(16.dp))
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
                    .weight(0.65f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.35f)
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
                .offset(y = 22.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(AppColors.Primary)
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
    val firstStory = group.stories.firstOrNull()
    val ringColor = if (group.hasUnseen) AppColors.Primary else Color.Gray.copy(alpha = 0.5f)
    val bgHex = firstStory?.bgColor?.let { parseColorSafe(it) } ?: AppColors.Primary

    Box(
        modifier = Modifier
            .width(104.dp)
            .height(175.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgHex)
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
                        colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.65f))
                    )
                )
        )

        Box(
            modifier = Modifier
                .padding(8.dp)
                .size(38.dp)
                .clip(CircleShape)
                .border(2.5.dp, ringColor, CircleShape)
                .padding(2.dp)
        ) {
            CustomAvatar(imageUrl = group.user.avatarFullUrl, name = group.user.name, size = 32.dp)
        }

        Text(
            text = group.user.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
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
    var index by remember { mutableIntStateOf(0) }
    val stories = group.stories
    if (stories.isEmpty()) {
        onDismiss()
        return
    }
    val current = stories[index.coerceIn(0, stories.lastIndex)]
    var replyText by remember { mutableStateOf("") }

    LaunchedEffect(current.id) {
        onViewStory(current.id)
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
                val bg = current.bgColor?.let { parseColorSafe(it) } ?: AppColors.Primary
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg)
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

            // Tap zones left/right
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            if (index > 0) index-- else onDismiss()
                        }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            if (index < stories.lastIndex) index++ else onDismiss()
                        }
                )
            }

            // Top bars + user info
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { i, _ ->
                        LinearProgressIndicator(
                            progress = { if (i <= index) 1f else 0.25f },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CustomAvatar(imageUrl = group.user.avatarFullUrl, name = group.user.name, size = 36.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = group.user.name,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            // Bottom reply bar + quick reactions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.45f))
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
                        Icon(Icons.Filled.Send, contentDescription = "Send", tint = Color.White)
                    }
                    IconButton(onClick = { onReactStory(current.id, "love") }) {
                        Text("❤️", fontSize = 20.sp)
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
