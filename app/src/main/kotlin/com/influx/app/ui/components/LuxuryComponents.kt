package com.influx.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.influx.app.data.models.HashtagItem
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

data class ReactionSpec(
    val type: String,
    val emoji: String,
    val labelKey: String,
    val accent: Color
)

object LuxuryReactions {
    val all = listOf(
        ReactionSpec("like", "👍", "react_like", Color(0xFF3EAFFF)),
        ReactionSpec("love", "❤️", "react_love", Color(0xFFEF4444)),
        ReactionSpec("care", "🤗", "react_care", Color(0xFFF59E0B)),
        ReactionSpec("haha", "😂", "react_haha", Color(0xFFF59E0B)),
        ReactionSpec("wow", "😮", "react_wow", Color(0xFFEAB308)),
        ReactionSpec("sad", "😢", "react_sad", Color(0xFF6366F1)),
        ReactionSpec("angry", "😡", "react_angry", Color(0xFFDC2626))
    )

    fun specFor(type: String?): ReactionSpec? = all.firstOrNull { it.type == type }
}

/**
 * Floating glassmorphic animated reaction dock supporting tap + horizontal hover/drag selection.
 */
@Composable
fun LuxuryReactionPopup(
    currentReaction: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val haptic = LocalHapticFeedback.current
    var dockVisible by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableIntStateOf(-1) }
    var dockWidthPx by remember { mutableIntStateOf(1) }

    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        dockVisible = true
    }

    LaunchedEffect(hoveredIndex) {
        if (hoveredIndex >= 0) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, -135),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visible = dockVisible,
            enter = fadeIn(tween(150)) + scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                initialScale = 0.72f
            ),
            exit = fadeOut(tween(120))
        ) {
            val hoveredSpec = LuxuryReactions.all.getOrNull(hoveredIndex)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                // Floating hovered label pill
                Box(modifier = Modifier.height(30.dp), contentAlignment = Alignment.Center) {
                    if (hoveredSpec != null) {
                        Surface(
                            color = Color(0xFF0F172A).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 6.dp
                        ) {
                            Text(
                                text = "${hoveredSpec.emoji} ${AppStrings.tr(hoveredSpec.labelKey)}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Surface(
                    color = if (ext.isDark) Color(0xFF1E293B).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.97f),
                    shape = RoundedCornerShape(34.dp),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .border(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(
                                    AppColors.Primary.copy(alpha = 0.4f),
                                    Color(0xFFEC4899).copy(alpha = 0.35f),
                                    AppColors.Primary.copy(alpha = 0.4f)
                                )
                            ),
                            RoundedCornerShape(34.dp)
                        )
                        .onSizeChanged { dockWidthPx = it.width.coerceAtLeast(1) }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val idx = ((offset.x / dockWidthPx) * LuxuryReactions.all.size)
                                        .toInt()
                                        .coerceIn(0, LuxuryReactions.all.lastIndex)
                                    hoveredIndex = idx
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val x = change.position.x
                                    val idx = ((x / dockWidthPx) * LuxuryReactions.all.size)
                                        .toInt()
                                        .coerceIn(0, LuxuryReactions.all.lastIndex)
                                    hoveredIndex = idx
                                },
                                onDragEnd = {
                                    val selected = LuxuryReactions.all.getOrNull(hoveredIndex)
                                    hoveredIndex = -1
                                    if (selected != null) {
                                        onSelect(selected.type)
                                        onDismiss()
                                    }
                                },
                                onDragCancel = { hoveredIndex = -1 }
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LuxuryReactions.all.forEachIndexed { index, spec ->
                            var itemVisible by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                delay(index * 28L)
                                itemVisible = true
                            }
                            val isHovered = hoveredIndex == index
                            val isActive = currentReaction == spec.type

                            val entryScale by animateFloatAsState(
                                targetValue = if (!itemVisible) 0.2f else if (isHovered) 1.52f else if (isActive) 1.18f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                label = "react_scale_$index"
                            )
                            val liftY by animateFloatAsState(
                                targetValue = if (isHovered) -14f else 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                label = "react_lift_$index"
                            )

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(42.dp)
                                    .offset { IntOffset(0, liftY.roundToInt()) }
                                    .scale(entryScale)
                                    .clip(CircleShape)
                                    .background(
                                        if (isActive || isHovered) spec.accent.copy(alpha = 0.16f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSelect(spec.type)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = spec.emoji, fontSize = 25.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Animated floating emoji burst displayed after picking a reaction.
 */
@Composable
fun ReactionBurstOverlay(
    emoji: String?,
    triggerKey: Int,
    modifier: Modifier = Modifier
) {
    if (emoji.isNullOrBlank() || triggerKey <= 0) return
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(720, easing = FastOutSlowInEasing))
    }

    if (progress.value < 0.99f) {
        val offsets = listOf(-26f, -10f, 0f, 14f, 28f)
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            offsets.forEachIndexed { idx, xOff ->
                val p = progress.value
                val yOffset = (-18f - p * (55f + idx * 9f)).roundToInt()
                val xOffset = (xOff * (0.4f + p * 0.8f)).roundToInt()
                val alpha = (1f - p * p).coerceIn(0f, 1f)
                val scale = 0.65f + (1f - p) * 0.55f
                Text(
                    text = emoji,
                    fontSize = 18.sp,
                    modifier = Modifier
                        .offset { IntOffset(xOffset, yOffset) }
                        .scale(scale)
                        .alpha(alpha)
                )
            }
        }
    }
}

/**
 * Stacked emoji reaction summary pill + count, clickable to view breakdown.
 */
@Composable
fun ReactionSummaryRow(
    summary: Map<String, Int>,
    totalLikes: Int,
    fallbackReaction: String?,
    onClick: () -> Unit
) {
    if (totalLikes <= 0) return
    val ext = LocalInfluxColors.current
    val topSpecs = remember(summary, fallbackReaction) {
        val sorted = summary.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .mapNotNull { LuxuryReactions.specFor(it.key) }
            .take(3)
        if (sorted.isNotEmpty()) sorted
        else listOfNotNull(LuxuryReactions.specFor(fallbackReaction ?: "like"))
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width((18 + (topSpecs.size - 1) * 13).dp).height(22.dp)) {
            topSpecs.forEachIndexed { index, spec ->
                Box(
                    modifier = Modifier
                        .offset(x = (index * 13).dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(ext.cardBg)
                        .border(1.5.dp, ext.cardBg, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(spec.emoji, fontSize = 12.sp)
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = totalLikes.toString(),
            color = ext.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Parses #hashtags (Arabic & English) into clickable styled spans.
 */
@Composable
fun HashtagAnnotatedText(
    text: String,
    textColor: Color,
    hashtagColor: Color = LocalInfluxColors.current.primary,
    mentionColor: Color = LocalInfluxColors.current.accentRed,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 22.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val socialRegex = remember { Regex("([#@])([\\p{L}\\p{N}_.]{2,64})") }
    val annotated: AnnotatedString = remember(text, hashtagColor, mentionColor, fontWeight) {
        buildAnnotatedString {
            var lastIdx = 0
            socialRegex.findAll(text).forEach { match ->
                if (match.range.first > lastIdx) {
                    append(text.substring(lastIdx, match.range.first))
                }
                val prefix = match.groupValues[1]
                val rawToken = match.value
                val cleanToken = match.groupValues[2]
                val isMention = prefix == "@"
                withLink(
                    LinkAnnotation.Clickable(
                        tag = if (isMention) "mention_$cleanToken" else "hashtag_$cleanToken",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = if (isMention) mentionColor else hashtagColor,
                                fontWeight = FontWeight.Bold,
                                textDecoration = TextDecoration.None
                            )
                        )
                    ) {
                        if (isMention) onMentionClick(cleanToken) else onHashtagClick(cleanToken)
                    }
                ) {
                    append(rawToken)
                }
                lastIdx = match.range.last + 1
            }
            if (lastIdx < text.length) {
                append(text.substring(lastIdx))
            }
        }
    }

    Text(
        text = annotated,
        color = textColor,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = fontWeight,
        textAlign = textAlign,
        modifier = modifier
    )
}

/**
 * Horizontal trending hashtags strip with vibrant pill chips.
 */
@Composable
fun TrendingHashtagsStrip(
    hashtags: List<HashtagItem>,
    onHashtagClick: (String) -> Unit
) {
    if (hashtags.isEmpty()) return
    val ext = LocalInfluxColors.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(hashtags, key = { it.tag }) { item ->
            Surface(
                color = AppColors.Primary.copy(alpha = if (ext.isDark) 0.18f else 0.10f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .border(1.dp, AppColors.Primary.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onHashtagClick(item.tag) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "#${item.tag}",
                        color = AppColors.Primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    if (item.postsCount > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${item.postsCount}",
                            color = ext.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Luxury spring-animated gradient primary button with haptic feedback.
 */
@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    colors: List<Color> = listOf(LocalInfluxColors.current.brandBlue, LocalInfluxColors.current.primary, LocalInfluxColors.current.accentRed)
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "btn_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .heightIn(min = 50.dp)
            .shadow(if (enabled) 6.dp else 0.dp, RoundedCornerShape(15.dp), ambientColor = colors.first())
            .clip(RoundedCornerShape(15.dp))
            .background(
                if (enabled) Brush.horizontalGradient(colors)
                else Brush.horizontalGradient(listOf(Color.Gray.copy(alpha = 0.35f), Color.Gray.copy(alpha = 0.35f)))
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                enabled = enabled && !isLoading
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        } else {
            Text(
                text = text,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
