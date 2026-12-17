package com.influx.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.R
import com.influx.app.data.models.CountryItem
import com.influx.app.data.models.NewsTickerState
import com.influx.app.l10n.AppLanguage
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors

@Composable
fun CustomAvatar(
    imageUrl: String?,
    name: String = "User",
    size: Dp = 40.dp,
    isOnline: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalInfluxColors.current
    Box(modifier = modifier.size(size)) {
        AsyncImage(
            model = imageUrl,
            contentDescription = name,
            placeholder = painterResource(R.drawable.user_avatar),
            error = painterResource(R.drawable.user_avatar),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(ext.divider)
        )
        if (isOnline) {
            Box(
                modifier = Modifier
                    .size((size.value * 0.28f).dp.coerceIn(10.dp, 14.dp))
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(AppColors.Success)
                    .border(2.dp, ext.cardBg, CircleShape)
            )
        }
    }
}

@Composable
fun ProfessionalBadge(
    profileType: String?,
    size: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    when (profileType?.lowercase()) {
        "creator" -> Image(
            painter = painterResource(R.drawable.creator_badge),
            contentDescription = "Creator verified",
            modifier = modifier.size(size)
        )
        "business" -> Image(
            painter = painterResource(R.drawable.business_badge),
            contentDescription = "Business verified",
            modifier = modifier.size(size)
        )
    }
}

@Composable
fun NewsTickerBar(
    ticker: NewsTickerState,
    onItemClick: (String) -> Unit
) {
    if (!ticker.enabled) return
    val textToShow = remember(ticker) {
        if (ticker.type == "blogs" && ticker.blogItems.isNotEmpty()) {
            ticker.blogItems.joinToString("   •   ") { it.first }
        } else {
            ticker.text
        }
    }
    if (textToShow.isBlank()) return

    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.Primary.copy(alpha = 0.08f))
            .clickable {
                val slug = ticker.blogItems.firstOrNull()?.second ?: ticker.link
                if (slug.isNotBlank()) onItemClick(slug)
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Campaign,
            contentDescription = null,
            tint = AppColors.Primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = textToShow,
            color = ext.textMain,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryPickerSheet(
    countries: List<CountryItem>,
    selectedCode: String,
    onSelect: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalInfluxColors.current
    var query by remember { mutableStateOf("") }
    val allLabel = AppStrings.tr("all_countries")

    val allItems = remember(countries, allLabel) {
        listOf(CountryItem("all", allLabel, "🌐")) + countries
    }
    val filtered = remember(allItems, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allItems
        else allItems.filter {
            it.name.lowercase().contains(q) || it.code.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = AppStrings.tr("filter_by_country"),
                style = MaterialTheme.typography.titleMedium,
                color = ext.textMain,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(AppStrings.tr("search_country")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("country_search_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(AppStrings.tr("no_country_found"), color = ext.textSecondary)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(filtered, key = { it.code + it.name }) { item ->
                        val isSelected = item.code.equals(selectedCode, ignoreCase = true)
                        ListTileRow(
                            leadingEmoji = item.flag.ifBlank { "🏳️" },
                            title = item.name,
                            selected = isSelected,
                            onClick = { onSelect(item.code, item.name) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListTileRow(
    leadingEmoji: String,
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = leadingEmoji, fontSize = 22.sp)
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            color = if (selected) AppColors.Primary else ext.textMain,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = AppColors.Primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    currentLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalInfluxColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = AppStrings.tr("select_language"),
                style = MaterialTheme.typography.titleLarge,
                color = ext.textMain,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(14.dp))
            AppLanguage.entries.forEach { lang ->
                ListTileRow(
                    leadingEmoji = lang.flag,
                    title = lang.displayName,
                    selected = lang == currentLanguage,
                    onClick = {
                        onSelect(lang)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
fun ReactionPickerDialog(
    onSelectReaction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val reactions = listOf(
        "like" to "👍",
        "love" to "❤️",
        "care" to "🤗",
        "haha" to "😂",
        "wow" to "😮",
        "sad" to "😢",
        "angry" to "😡"
    )
    val ext = LocalInfluxColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        title = { Text(AppStrings.tr("like"), color = ext.textMain, fontWeight = FontWeight.Bold) },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                reactions.forEach { (type, emoji) ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                onSelectReaction(type)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, fontSize = 26.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(AppStrings.tr("close")) }
        }
    )
}
