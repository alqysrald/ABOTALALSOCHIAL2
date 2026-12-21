package com.influx.app.ui.screens.feed

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.CommentModel
import com.influx.app.data.models.FanPageModel
import com.influx.app.data.models.GroupModel
import com.influx.app.data.models.LinkMetadata
import com.influx.app.data.models.PlaceSuggestion
import com.influx.app.data.models.PostModel
import com.influx.app.data.models.UserModel
import com.influx.app.data.repository.InfluxRepository
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.l10n.LocalAppLanguage
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostScreen(
    viewModel: InfluxViewModel,
    initialMode: String? = null,
    initialGroupId: Int? = null,
    initialPageSlug: String? = null,
    onNavigate: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by viewModel.currentUser.collectAsState()
    val trendingHashtags by viewModel.trendingHashtags.collectAsState()

    val bgColors = remember {
        listOf(
            null,
            "#FF5252", "#FF4081", "#E040FB", "#7C4DFF",
            "#536DFE", "#448AFF", "#40C4FF", "#18FFFF",
            "#64FFDA", "#69F0AE", "#B2FF59", "#EEFF41",
            "#FFFF00", "#FFD740", "#FFAB40", "#FF6E40"
        )
    }

    val lang = LocalAppLanguage.current
    val feelings = remember(lang) {
        listOf(
            "😊" to AppStrings.get("feel_happy", lang.code),
            "😇" to AppStrings.get("feel_blessed", lang.code),
            "🥰" to AppStrings.get("feel_loved", lang.code),
            "🤩" to AppStrings.get("feel_excited", lang.code),
            "🔥" to AppStrings.get("feel_motivated", lang.code),
            "🎉" to AppStrings.get("feel_celebrating", lang.code),
            "🤔" to AppStrings.get("feel_thinking", lang.code),
            "😌" to AppStrings.get("feel_relaxed", lang.code),
            "😔" to AppStrings.get("feel_sad", lang.code),
            "😮" to AppStrings.get("feel_surprised", lang.code),
            "😴" to AppStrings.get("feel_tired", lang.code),
            "😡" to AppStrings.get("feel_angry", lang.code)
        )
    }

    var content by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("public") }
    var selectedBgColor by remember { mutableStateOf(if (initialMode == "color") bgColors[1] else null) }
    var feeling by remember { mutableStateOf<Pair<String, String>?>(null) }
    var location by remember { mutableStateOf<String?>(null) }
    var taggedUsers by remember { mutableStateOf<List<UserModel>>(emptyList()) }
    var mediaUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var linkPreview by remember { mutableStateOf<LinkMetadata?>(null) }
    var linkDismissed by remember { mutableStateOf(false) }
    var showAddToPost by remember { mutableStateOf(true) }

    var isReelMode by remember { mutableStateOf(initialMode == "reel") }
    var showYouTubeInput by remember { mutableStateOf(initialMode == "youtube") }
    var youtubeUrlInput by remember { mutableStateOf("") }
    var mentionSuggestions by remember { mutableStateOf<List<UserModel>>(emptyList()) }

    var showPrivacySheet by remember { mutableStateOf(false) }
    var showDestinationSheet by remember { mutableStateOf(false) }
    var showFeelingSheet by remember { mutableStateOf(initialMode == "feeling") }
    var showLocationSheet by remember { mutableStateOf(false) }
    var showTagFriendsSheet by remember { mutableStateOf(false) }

    var selectedGroupId by remember { mutableStateOf(initialGroupId) }
    var selectedPageSlug by remember { mutableStateOf(initialPageSlug) }
    var myGroups by remember { mutableStateOf<List<GroupModel>>(emptyList()) }
    var managedPages by remember { mutableStateOf<List<FanPageModel>>(emptyList()) }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val grpRes = viewModel.modulesRepo.getGroupsLanding()
        if (grpRes is RepoResult.Success) {
            myGroups = grpRes.data.first
        }
        val (_, ownedPages) = viewModel.modulesRepo.getFanPages()
        managedPages = ownedPages
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            mediaUris = mediaUris + uris
            selectedBgColor = null
        }
    }

    // Launch gallery immediately if user tapped "Photo/Video" or "Reel" shortcut
    LaunchedEffect(initialMode) {
        when (initialMode) {
            "media" -> mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            "reel" -> mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        }
    }

    // Auto link preview detection when typing URLs
    val detectedYoutubeId = remember(youtubeUrlInput, content) {
        com.influx.app.ui.components.YouTubeHelper.extractVideoId(youtubeUrlInput)
            ?: com.influx.app.ui.components.YouTubeHelper.extractVideoId(
                com.influx.app.ui.components.YouTubeHelper.extractFirstYouTubeUrl(content)
            )
    }

    LaunchedEffect(content, mediaUris, linkDismissed, detectedYoutubeId) {
        if (linkDismissed || mediaUris.isNotEmpty() || detectedYoutubeId != null) {
            if (detectedYoutubeId != null) linkPreview = null
            return@LaunchedEffect
        }
        val url = InfluxRepository.extractFirstUrl(content)
        if (url != null && linkPreview?.url != url) {
            delay(450)
            linkPreview = viewModel.repo.fetchLinkMetadata(url)
        } else if (url == null) {
            linkPreview = null
        }
    }

    // Live hashtag autocomplete while typing `#word`
    val activeHashtagToken = remember(content) {
        val lastWord = content.split(Regex("\\s+")).lastOrNull().orEmpty()
        if (lastWord.startsWith("#") && lastWord.length >= 2) lastWord.removePrefix("#").lowercase() else null
    }
    val hashtagSuggestions = remember(activeHashtagToken, trendingHashtags) {
        if (activeHashtagToken == null) emptyList()
        else trendingHashtags.filter { it.tag.lowercase().contains(activeHashtagToken) }.take(6)
    }

    // Live @mention autocomplete while typing `@user`
    val activeMentionToken = remember(content) {
        val lastWord = content.split(Regex("\\s+")).lastOrNull().orEmpty()
        if (lastWord.startsWith("@") && lastWord.length >= 2) lastWord.removePrefix("@") else null
    }
    LaunchedEffect(activeMentionToken) {
        val q = activeMentionToken
        if (q.isNullOrBlank()) {
            mentionSuggestions = emptyList()
        } else {
            delay(250)
            mentionSuggestions = viewModel.repo.searchUsersForTagging(q).take(6)
        }
    }

    val hasContent = content.isNotBlank() || mediaUris.isNotEmpty() || !detectedYoutubeId.isNullOrBlank()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isReelMode) "إنشاء ريلز • Reel" else AppStrings.tr("create_post"),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            if (!hasContent) return@Button
                            isSubmitting = true
                            errorMsg = null
                            val resolvedYt = youtubeUrlInput.trim().takeIf { it.isNotBlank() }
                            viewModel.createPost(
                                context = context,
                                content = content.trim(),
                                privacy = privacy,
                                bgColor = if (isReelMode) null else selectedBgColor,
                                feeling = feeling?.let { "${it.first} ${it.second}" },
                                location = location,
                                groupId = selectedGroupId,
                                fanPageSlug = selectedPageSlug,
                                mediaUris = mediaUris,
                                taggedUserIds = taggedUsers.map { it.id },
                                linkMetadata = linkPreview,
                                isReel = isReelMode,
                                youtubeUrl = resolvedYt
                            ) { res ->
                                isSubmitting = false
                                when (res) {
                                    is RepoResult.Success -> onBack()
                                    is RepoResult.Error -> errorMsg = res.message
                                }
                            }
                        },
                        enabled = !isSubmitting && hasContent,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isReelMode) ext.accentRed else ext.primary),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .testTag("publish_post_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Text(if (isReelMode) "نشر الريلز" else AppStrings.tr("publish"), fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            )
        },
        bottomBar = {
            // Fixed Bottom Action Bar matching create_post_page.dart
            Surface(
                color = ext.cardBg,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .border(0.5.dp, ext.divider)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomComposerIcon(
                        icon = Icons.Filled.Movie,
                        color = ext.accentRed,
                        description = "ريلز",
                        onClick = {
                            isReelMode = !isReelMode
                            if (isReelMode) {
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        }
                    )
                    BottomComposerIcon(
                        icon = Icons.Filled.PlayCircleFilled,
                        color = Color(0xFFFF0000),
                        description = "يوتيوب",
                        onClick = { showYouTubeInput = !showYouTubeInput }
                    )
                    BottomComposerIcon(
                        icon = Icons.Filled.PhotoLibrary,
                        color = Color(0xFF22C55E),
                        description = AppStrings.tr("photo_video"),
                        onClick = {
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        }
                    )
                    BottomComposerIcon(
                        icon = Icons.Filled.SentimentSatisfiedAlt,
                        color = Color(0xFFF59E0B),
                        description = AppStrings.tr("feeling"),
                        onClick = { showFeelingSheet = true }
                    )
                    BottomComposerIcon(
                        icon = Icons.Filled.LocationOn,
                        color = Color(0xFFEF4444),
                        description = AppStrings.tr("check_in"),
                        onClick = { showLocationSheet = true }
                    )
                    BottomComposerIcon(
                        icon = Icons.Filled.GroupAdd,
                        color = ext.primary,
                        description = AppStrings.tr("tag_friends"),
                        onClick = { showTagFriendsSheet = true }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { showAddToPost = !showAddToPost }) {
                        Icon(
                            imageVector = if (showAddToPost) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                            contentDescription = "Toggle options",
                            tint = ext.textSecondary
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Author Header + Privacy Selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                CustomAvatar(imageUrl = user?.avatarFullUrl, name = user?.name ?: "User", size = 48.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(user?.name ?: "User", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    val selectedGroupName = myGroups.firstOrNull { it.id == selectedGroupId }?.name
                    val selectedPageName = managedPages.firstOrNull { it.slug == selectedPageSlug }?.name
                    val destLabel = when {
                        selectedGroupId != null -> "${AppStrings.tr("group")}: ${selectedGroupName ?: "#$selectedGroupId"}"
                        !selectedPageSlug.isNullOrBlank() -> "${AppStrings.tr("fan_page")}: ${selectedPageName ?: selectedPageSlug}"
                        else -> AppStrings.tr("personal_feed")
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = AppColors.Primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showPrivacySheet = true }
                                .testTag("privacy_picker_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (privacy) {
                                        "friends" -> Icons.Filled.People
                                        "only_me" -> Icons.Filled.Lock
                                        else -> Icons.Filled.Public
                                    },
                                    contentDescription = AppStrings.tr("who_can_see_post"),
                                    tint = AppColors.Primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = AppStrings.tr(privacy),
                                    color = AppColors.Primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = AppColors.Primary, modifier = Modifier.size(16.dp))
                            }
                        }

                        Surface(
                            color = if (selectedGroupId != null || !selectedPageSlug.isNullOrBlank())
                                AppColors.LivePurple.copy(alpha = 0.14f) else ext.divider.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDestinationSheet = true }
                                .testTag("destination_picker_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when {
                                        selectedGroupId != null -> Icons.Filled.Groups
                                        !selectedPageSlug.isNullOrBlank() -> Icons.Filled.Flag
                                        else -> Icons.Filled.Person
                                    },
                                    contentDescription = AppStrings.tr("post_to"),
                                    tint = if (selectedGroupId != null || !selectedPageSlug.isNullOrBlank()) AppColors.LivePurple else ext.textMain,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = destLabel,
                                    color = if (selectedGroupId != null || !selectedPageSlug.isNullOrBlank()) AppColors.LivePurple else ext.textMain,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Feeling / Location / Tagged meta chips
            if (feeling != null || location != null || taggedUsers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    feeling?.let { f ->
                        item {
                            InputChip(
                                selected = true,
                                onClick = { feeling = null },
                                label = { Text("${f.first} ${f.second}") },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                    if (taggedUsers.isNotEmpty()) {
                        item {
                            InputChip(
                                selected = true,
                                onClick = { showTagFriendsSheet = true },
                                label = {
                                    Text(
                                        if (taggedUsers.size == 1) "${AppStrings.tr("with_friends")} ${taggedUsers[0].name}"
                                        else "${taggedUsers[0].name} +${taggedUsers.size - 1}"
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp).clickable { taggedUsers = emptyList() }
                                    )
                                }
                            )
                        }
                    }
                    location?.let { loc ->
                        item {
                            InputChip(
                                selected = true,
                                onClick = { location = null },
                                label = { Text("📍 $loc") },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(color = AppColors.Error.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp)) {
                    Text(errorMsg!!, color = AppColors.Error, fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Post Text Editor
            val parsedBg = parseColorSafe(selectedBgColor)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (parsedBg != null) 200.dp else 150.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(parsedBg ?: ext.cardBg)
                    .border(1.dp, if (parsedBg == null) ext.divider else Color.Transparent, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                contentAlignment = if (parsedBg != null) Alignment.Center else Alignment.TopStart
            ) {
                TextField(
                    value = content,
                    onValueChange = {
                        content = it
                        if (it.length > 90 && selectedBgColor != null) {
                            selectedBgColor = null
                        }
                    },
                    placeholder = {
                        Text(
                            AppStrings.tr("post_placeholder"),
                            color = if (parsedBg != null) Color.White.copy(alpha = 0.72f) else ext.textSecondary
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = if (parsedBg != null) Color.White else ext.textMain,
                        unfocusedTextColor = if (parsedBg != null) Color.White else ext.textMain
                    ),
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = if (parsedBg != null) 21.sp else 16.sp,
                        fontWeight = if (parsedBg != null) FontWeight.Bold else FontWeight.Normal,
                        textAlign = if (parsedBg != null) TextAlign.Center else TextAlign.Start
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_content_input")
                )
            }

            // Post Mode Switcher: Regular Post vs Reel
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isReelMode,
                    onClick = { isReelMode = false },
                    label = { Text("منشور عادي") },
                    leadingIcon = { Icon(Icons.Filled.Article, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = isReelMode,
                    onClick = { isReelMode = true },
                    label = { Text("فيديو ريلز 🎬") },
                    leadingIcon = { Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = showYouTubeInput,
                    onClick = { showYouTubeInput = !showYouTubeInput },
                    label = { Text("يوتيوب ▶") }
                )
            }

            // Dedicated YouTube URL Input + Live Thumbnail Preview
            AnimatedVisibility(visible = showYouTubeInput || !detectedYoutubeId.isNullOrBlank()) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    OutlinedTextField(
                        value = youtubeUrlInput,
                        onValueChange = { youtubeUrlInput = it },
                        label = { Text("رابط فيديو يوتيوب أو YouTube Shorts") },
                        placeholder = { Text("https://youtu.be/... أو youtube.com/shorts/...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.PlayCircleFilled, contentDescription = null, tint = Color(0xFFFF0000)) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("youtube_url_input")
                    )
                    detectedYoutubeId?.let { vid ->
                        Spacer(modifier = Modifier.height(8.dp))
                        com.influx.app.ui.components.YouTubePreviewCard(
                            videoId = vid,
                            onRemove = {
                                youtubeUrlInput = ""
                                showYouTubeInput = false
                            }
                        )
                    }
                }
            }

            // Live Hashtag Autocomplete Chips
            if (hashtagSuggestions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(hashtagSuggestions, key = { it.tag }) { item ->
                        SuggestionChip(
                            onClick = {
                                val lastSpace = content.lastIndexOfAny(charArrayOf(' ', '\n'))
                                val prefix = if (lastSpace >= 0) content.substring(0, lastSpace + 1) else ""
                                content = "$prefix#${item.tag} "
                            },
                            label = { Text("#${item.tag}", color = ext.primary, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }

            // Live @Mention Autocomplete Chips
            if (mentionSuggestions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(mentionSuggestions, key = { it.id }) { u ->
                        val handle = u.username?.takeIf { it.isNotBlank() } ?: u.name.replace(" ", "_")
                        SuggestionChip(
                            onClick = {
                                val lastSpace = content.lastIndexOfAny(charArrayOf(' ', '\n'))
                                val prefix = if (lastSpace >= 0) content.substring(0, lastSpace + 1) else ""
                                content = "$prefix@$handle "
                                if (u !in taggedUsers) taggedUsers = taggedUsers + u
                                mentionSuggestions = emptyList()
                            },
                            icon = { CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 22.dp) },
                            label = { Text("@$handle", color = ext.accentRed, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }

            // OpenGraph Link Preview Card
            linkPreview?.let { meta ->
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                ) {
                    Box {
                        Column {
                            if (meta.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = meta.imageUrl,
                                    contentDescription = meta.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(140.dp)
                                )
                            }
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(meta.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2)
                                if (meta.description.isNotBlank()) {
                                    Text(meta.description, color = ext.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text(meta.url, color = AppColors.Primary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        IconButton(
                            onClick = {
                                linkDismissed = true
                                linkPreview = null
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove preview", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 17 Background Color Picker (only when no media attached)
            if (mediaUris.isEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(bgColors) { hex ->
                        val col = parseColorSafe(hex) ?: Color.White
                        val selected = selectedBgColor == hex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) AppColors.Primary else ext.divider,
                                    shape = CircleShape
                                )
                                .clickable { selectedBgColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (hex == null) {
                                Icon(Icons.Filled.Block, contentDescription = "None", tint = ext.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Picked Media Previews Grid
            if (mediaUris.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(mediaUris) { uri ->
                        Box(modifier = Modifier.size(116.dp)) {
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            IconButton(
                                onClick = { mediaUris = mediaUris - uri },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Expandable "Add to your post" 2-column grid (matching create_post_page.dart)
            AnimatedVisibility(visible = showAddToPost) {
                Column {
                    Text(
                        text = AppStrings.tr("add_to_your_post"),
                        color = ext.textMain,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GridActionCard(
                            icon = Icons.Filled.PhotoLibrary,
                            label = AppStrings.tr("photo_video"),
                            iconColor = Color(0xFF22C55E),
                            bgTint = Color(0xFF22C55E).copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f),
                            onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
                        )
                        GridActionCard(
                            icon = Icons.Filled.SentimentSatisfiedAlt,
                            label = AppStrings.tr("feeling"),
                            iconColor = Color(0xFFF59E0B),
                            bgTint = Color(0xFFF59E0B).copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f),
                            onClick = { showFeelingSheet = true }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GridActionCard(
                            icon = Icons.Filled.LocationOn,
                            label = AppStrings.tr("check_in"),
                            iconColor = Color(0xFFEF4444),
                            bgTint = Color(0xFFEF4444).copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f),
                            onClick = { showLocationSheet = true }
                        )
                        GridActionCard(
                            icon = Icons.Filled.GroupAdd,
                            label = AppStrings.tr("tag_friends"),
                            iconColor = AppColors.Primary,
                            bgTint = AppColors.Primary.copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f),
                            onClick = { showTagFriendsSheet = true }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GridActionCard(
                            icon = Icons.Filled.Movie,
                            label = "ريلز 🎬",
                            iconColor = ext.accentRed,
                            bgTint = ext.accentRed.copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                isReelMode = true
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        )
                        GridActionCard(
                            icon = Icons.Filled.PlayCircleFilled,
                            label = "يوتيوب",
                            iconColor = Color(0xFFFF0000),
                            bgTint = Color(0xFFFF0000).copy(alpha = 0.14f),
                            modifier = Modifier.weight(1f),
                            onClick = { showYouTubeInput = true }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    GridActionCard(
                        icon = Icons.Filled.Videocam,
                        label = AppStrings.tr("go_live"),
                        iconColor = ext.primary,
                        bgTint = ext.primary.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigate(InfluxRoutes.LIVE_STREAMS) }
                    )
                }
            }
        }
    }

    // Privacy Picker Sheet
    if (showPrivacySheet) {
        ModalBottomSheet(onDismissRequest = { showPrivacySheet = false }, containerColor = ext.cardBg) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(AppStrings.tr("who_can_see_post"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(12.dp))
                listOf(
                    Triple("public", AppStrings.tr("public"), Icons.Filled.Public),
                    Triple("friends", AppStrings.tr("friends"), Icons.Filled.People),
                    Triple("only_me", AppStrings.tr("only_me"), Icons.Filled.Lock)
                ).forEach { (value, label, icon) ->
                    ListItem(
                        headlineContent = { Text(label, fontWeight = FontWeight.SemiBold) },
                        leadingContent = { Icon(icon, contentDescription = null, tint = AppColors.Primary) },
                        trailingContent = {
                            if (privacy == value) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AppColors.Primary)
                        },
                        modifier = Modifier.clickable {
                            privacy = value
                            showPrivacySheet = false
                        }
                    )
                }
            }
        }
    }

    // Destination Picker Sheet (Personal Feed / Groups / Fan Pages)
    if (showDestinationSheet) {
        ModalBottomSheet(onDismissRequest = { showDestinationSheet = false }, containerColor = ext.cardBg) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp)
            ) {
                item {
                    Text(
                        AppStrings.tr("select_destination"),
                        color = ext.textMain,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    ListItem(
                        headlineContent = { Text(AppStrings.tr("personal_feed"), fontWeight = FontWeight.SemiBold) },
                        leadingContent = { Icon(Icons.Filled.Person, contentDescription = null, tint = AppColors.Primary) },
                        trailingContent = {
                            if (selectedGroupId == null && selectedPageSlug.isNullOrBlank()) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AppColors.Primary)
                            }
                        },
                        modifier = Modifier.clickable {
                            selectedGroupId = null
                            selectedPageSlug = null
                            showDestinationSheet = false
                        }
                    )
                }
                if (myGroups.isNotEmpty()) {
                    item {
                        HorizontalDivider(color = ext.divider, modifier = Modifier.padding(vertical = 6.dp))
                        Text(
                            AppStrings.tr("my_groups"),
                            color = ext.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(myGroups, key = { "dest_grp_${it.id}" }) { grp ->
                        ListItem(
                            headlineContent = { Text(grp.name, fontWeight = FontWeight.SemiBold) },
                            leadingContent = { Icon(Icons.Filled.Groups, contentDescription = null, tint = AppColors.LivePurple) },
                            trailingContent = {
                                if (selectedGroupId == grp.id) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AppColors.Primary)
                                }
                            },
                            modifier = Modifier.clickable {
                                selectedGroupId = grp.id
                                selectedPageSlug = null
                                showDestinationSheet = false
                            }
                        )
                    }
                }
                if (managedPages.isNotEmpty()) {
                    item {
                        HorizontalDivider(color = ext.divider, modifier = Modifier.padding(vertical = 6.dp))
                        Text(
                            AppStrings.tr("managed_pages"),
                            color = ext.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(managedPages, key = { "dest_pg_${it.id}" }) { pg ->
                        ListItem(
                            headlineContent = { Text(pg.name, fontWeight = FontWeight.SemiBold) },
                            leadingContent = { Icon(Icons.Filled.Flag, contentDescription = null, tint = AppColors.Primary) },
                            trailingContent = {
                                if (selectedPageSlug == pg.slug) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = AppColors.Primary)
                                }
                            },
                            modifier = Modifier.clickable {
                                selectedPageSlug = pg.slug
                                selectedGroupId = null
                                showDestinationSheet = false
                            }
                        )
                    }
                }
            }
        }
    }

    // Feeling Picker Sheet
    if (showFeelingSheet) {
        ModalBottomSheet(onDismissRequest = { showFeelingSheet = false }, containerColor = ext.cardBg) {
            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text(AppStrings.tr("how_are_you_feeling"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(12.dp))
                feelings.chunked(2).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { item ->
                            Surface(
                                color = if (feeling == item) AppColors.Primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        feeling = item
                                        showFeelingSheet = false
                                    }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.first, fontSize = 22.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(item.second, color = ext.textMain, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Location Check-in Search Sheet (Nominatim + Photon)
    if (showLocationSheet) {
        var locQuery by remember { mutableStateOf(location.orEmpty()) }
        var places by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
        var searchingLoc by remember { mutableStateOf(false) }

        LaunchedEffect(locQuery) {
            if (locQuery.trim().length < 2) {
                places = emptyList()
                return@LaunchedEffect
            }
            delay(350)
            searchingLoc = true
            places = viewModel.repo.searchPlaces(locQuery)
            searchingLoc = false
        }

        ModalBottomSheet(onDismissRequest = { showLocationSheet = false }, containerColor = ext.cardBg) {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text(AppStrings.tr("check_in"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = locQuery,
                    onValueChange = { locQuery = it },
                    placeholder = { Text(AppStrings.tr("search_location")) },
                    leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = AppColors.Primary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (locQuery.isNotBlank()) {
                    TextButton(onClick = {
                        location = locQuery.trim()
                        showLocationSheet = false
                    }) {
                        Text("${AppStrings.tr("use_this_location")}: \"${locQuery.trim()}\"", color = AppColors.Primary, fontWeight = FontWeight.Bold)
                    }
                }
                if (searchingLoc) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AppColors.Primary, modifier = Modifier.size(24.dp))
                    }
                } else {
                    LazyColumn {
                        items(places) { place ->
                            ListItem(
                                leadingContent = { Icon(Icons.Filled.Place, contentDescription = null, tint = Color(0xFFEF4444)) },
                                headlineContent = { Text(place.displayName, color = ext.textMain) },
                                modifier = Modifier.clickable {
                                    location = place.displayName
                                    showLocationSheet = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Tag Friends Sheet
    if (showTagFriendsSheet) {
        var friendQuery by remember { mutableStateOf("") }
        var friendResults by remember { mutableStateOf<List<UserModel>>(emptyList()) }
        var searchingFriends by remember { mutableStateOf(false) }

        LaunchedEffect(friendQuery) {
            delay(250)
            searchingFriends = true
            friendResults = viewModel.repo.searchUsersForTagging(friendQuery)
            searchingFriends = false
        }

        ModalBottomSheet(onDismissRequest = { showTagFriendsSheet = false }, containerColor = ext.cardBg) {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(AppStrings.tr("tag_friends"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = { showTagFriendsSheet = false }) {
                        Text(AppStrings.tr("done"), color = AppColors.Primary, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedTextField(
                    value = friendQuery,
                    onValueChange = { friendQuery = it },
                    placeholder = { Text(AppStrings.tr("search_placeholder")) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (searchingFriends) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AppColors.Primary, modifier = Modifier.size(24.dp))
                    }
                } else {
                    LazyColumn {
                        items(friendResults, key = { it.id }) { u ->
                            val isTagged = taggedUsers.any { it.id == u.id }
                            ListItem(
                                leadingContent = { CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 40.dp) },
                                headlineContent = { Text(u.name, fontWeight = FontWeight.SemiBold) },
                                supportingContent = { Text("@${u.username.orEmpty()}", fontSize = 12.sp) },
                                trailingContent = {
                                    Checkbox(
                                        checked = isTagged,
                                        onCheckedChange = { checked ->
                                            taggedUsers = if (checked) (taggedUsers + u).distinctBy { it.id }
                                            else taggedUsers.filterNot { it.id == u.id }
                                        }
                                    )
                                },
                                modifier = Modifier.clickable {
                                    taggedUsers = if (isTagged) taggedUsers.filterNot { it.id == u.id }
                                    else (taggedUsers + u).distinctBy { it.id }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomComposerIcon(
    icon: ImageVector,
    color: Color,
    description: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = description, tint = color, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun GridActionCard(
    icon: ImageVector,
    label: String,
    iconColor: Color,
    bgTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = iconColor, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                color = ext.textMain,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Filled.Add, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateStoryScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var storyType by remember { mutableStateOf("text") }
    var textContent by remember { mutableStateOf("") }
    var bgColor by remember { mutableStateOf("#3EAFFF") }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            mediaUri = uri
            storyType = "image"
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("add_story"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            isSubmitting = true
                            scope.launch {
                                val res = viewModel.repo.createStory(
                                    context = context,
                                    type = storyType,
                                    content = textContent.ifBlank { null },
                                    bgColor = bgColor,
                                    mediaUri = mediaUri
                                )
                                isSubmitting = false
                                if (res is RepoResult.Success) {
                                    viewModel.refreshFeed(isPullToRefresh = true)
                                    onBack()
                                }
                            }
                        },
                        enabled = !isSubmitting && (textContent.isNotBlank() || mediaUri != null),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Text(AppStrings.tr("publish"), color = Color.White)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(parseColorSafe(bgColor) ?: AppColors.Primary),
                contentAlignment = Alignment.Center
            ) {
                if (mediaUri != null) {
                    AsyncImage(
                        model = mediaUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    TextField(
                        value = textContent,
                        onValueChange = { textContent = it },
                        placeholder = { Text(AppStrings.tr("whats_on_your_mind"), color = Color.White.copy(alpha = 0.7f)) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        textStyle = LocalTextStyle.current.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        modifier = Modifier.fillMaxWidth().padding(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(AppStrings.tr("photo_video"))
                }
                if (mediaUri != null) {
                    OutlinedButton(
                        onClick = {
                            mediaUri = null
                            storyType = "text"
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(AppStrings.tr("text_story"))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SinglePostScreen(
    postId: Int,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigateProfile: (Int) -> Unit,
    onNavigateHashtag: (String) -> Unit = {}
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val user by viewModel.currentUser.collectAsState()

    var post by remember { mutableStateOf<PostModel?>(null) }
    var comments by remember { mutableStateOf<List<CommentModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var commentText by remember { mutableStateOf("") }
    var replyToId by remember { mutableStateOf<Int?>(null) }

    fun reload() {
        scope.launch {
            isLoading = true
            when (val res = viewModel.repo.getPostDetails(postId)) {
                is RepoResult.Success -> {
                    post = res.data.first
                    comments = res.data.second
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(postId) { reload() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("posts"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(color = ext.cardBg, shadowElevation = 8.dp, modifier = Modifier.navigationBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { commentText = it },
                        placeholder = {
                            Text(
                                if (replyToId != null) "${AppStrings.tr("reply")}..." else AppStrings.tr("write_a_comment")
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("single_post_comment_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (commentText.isNotBlank()) {
                                val textToSend = commentText
                                commentText = ""
                                val parent = replyToId
                                replyToId = null
                                scope.launch {
                                    if (viewModel.repo.addComment(postId, textToSend, parent) is RepoResult.Success) {
                                        reload()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("single_post_send_comment")
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = AppStrings.tr("send"), tint = AppColors.Primary)
                    }
                }
            }
        }
    ) { innerPadding ->
        if (isLoading && post == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                post?.let { p ->
                    item {
                        PostCard(
                            post = p,
                            currentUserId = user?.id ?: 0,
                            onAuthorClick = onNavigateProfile,
                            onPostClick = {},
                            onReactionClick = { id, type ->
                                viewModel.togglePostReaction(id, type)
                                scope.launch {
                                    delay(350)
                                    reload()
                                }
                            },
                            onCommentClick = {},
                            onShareClick = { viewModel.sharePost(it, null) },
                            onSaveClick = { viewModel.toggleSavePost(it) },
                            onHideClick = { viewModel.hidePost(it); onBack() },
                            onReportClick = { viewModel.reportPost(it, "محتوى مخالف") },
                            onDeleteClick = { viewModel.deletePost(it); onBack() },
                            onHashtagClick = onNavigateHashtag
                        )
                    }
                }

                item {
                    Text(
                        text = AppStrings.tr("comments"),
                        color = ext.textMain,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                if (comments.isEmpty()) {
                    item {
                        Text(
                            text = AppStrings.tr("no_comments_yet_be_first"),
                            color = ext.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    items(comments, key = { it.id }) { c ->
                        CommentItemRow(
                            comment = c,
                            onReply = { replyToId = c.id },
                            onReact = {
                                scope.launch {
                                    viewModel.repo.reactComment(c.id)
                                    reload()
                                }
                            },
                            onAuthorClick = { c.user?.id?.let(onNavigateProfile) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItemRow(
    comment: CommentModel,
    onReply: () -> Unit,
    onReact: () -> Unit,
    onAuthorClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            CustomAvatar(
                imageUrl = comment.user?.avatarFullUrl,
                name = comment.user?.name ?: "User",
                size = 34.dp,
                modifier = Modifier.clickable(onClick = onAuthorClick)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = comment.user?.name ?: "User",
                            color = ext.textMain,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        if (!comment.content.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(comment.content, color = ext.textMain, fontSize = 14.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "${AppStrings.tr("like")} (${comment.likesCount})",
                        color = if (comment.userReaction != null) AppColors.Primary else ext.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onReact)
                    )
                    Text(
                        text = AppStrings.tr("reply"),
                        color = ext.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onReply)
                    )
                }
            }
        }

        comment.replies.forEach { reply ->
            Row(
                modifier = Modifier.padding(start = 44.dp, top = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                CustomAvatar(imageUrl = reply.user?.avatarFullUrl, name = reply.user?.name ?: "User", size = 26.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Surface(color = ext.cardBg, shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(reply.user?.name ?: "User", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(reply.content.orEmpty(), color = ext.textMain, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
