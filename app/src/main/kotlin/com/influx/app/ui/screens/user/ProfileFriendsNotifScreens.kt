package com.influx.app.ui.screens.user

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.FriendRequestModel
import com.influx.app.data.models.NotificationModel
import com.influx.app.data.models.PostModel
import com.influx.app.data.models.UserModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.ProfessionalBadge
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.screens.feed.PostCard
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userId: Int?, // null or 0 means current user
    showTopBar: Boolean,
    viewModel: InfluxViewModel,
    onBack: () -> Unit = {},
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()

    val targetId = if (userId == null || userId == 0) currentUser?.id ?: 0 else userId
    val isSelf = targetId == currentUser?.id

    val snackbarHostState = remember { SnackbarHostState() }
    var profileUser by remember { mutableStateOf<UserModel?>(if (isSelf) currentUser else null) }
    var relation by remember { mutableStateOf("none") }
    var posts by remember { mutableStateOf<List<PostModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isUploadingPhoto by remember { mutableStateOf(false) }
    var selectedSubTab by remember { mutableIntStateOf(0) } // 0 = Posts, 1 = Photos, 2 = Videos
    var mediaUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var isFollowing by remember { mutableStateOf(false) }

    // Keep self profile synced instantly after EditProfileScreen saves
    LaunchedEffect(currentUser, isSelf) {
        if (isSelf && currentUser != null) {
            profileUser = currentUser
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                isUploadingPhoto = true
                when (val r = viewModel.repo.updateProfilePhoto(context, uri, "avatar")) {
                    is RepoResult.Success -> {
                        val updated = viewModel.repo.getProfile(targetId.toString())
                        if (updated is RepoResult.Success) profileUser = updated.data.first
                        snackbarHostState.showSnackbar("تم تحديث صورة الملف الشخصي بنجاح")
                    }
                    is RepoResult.Error -> snackbarHostState.showSnackbar(r.message)
                }
                isUploadingPhoto = false
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                isUploadingPhoto = true
                when (val r = viewModel.repo.updateProfilePhoto(context, uri, "cover")) {
                    is RepoResult.Success -> {
                        val updated = viewModel.repo.getProfile(targetId.toString())
                        if (updated is RepoResult.Success) profileUser = updated.data.first
                        snackbarHostState.showSnackbar("تم تحديث صورة الغلاف بنجاح")
                    }
                    is RepoResult.Error -> snackbarHostState.showSnackbar(r.message)
                }
                isUploadingPhoto = false
            }
        }
    }

    LaunchedEffect(targetId, selectedSubTab) {
        if (targetId <= 0) return@LaunchedEffect
        isLoading = true
        when (val res = viewModel.repo.getProfile(targetId.toString())) {
            is RepoResult.Success -> {
                profileUser = res.data.first
                relation = res.data.second
            }
            is RepoResult.Error -> Unit
        }
        if (!isSelf && targetId > 0) {
            isFollowing = viewModel.repo.isFollowingUser(targetId)
        }
        when (selectedSubTab) {
            0 -> {
                val pRes = viewModel.repo.getProfilePosts(targetId)
                if (pRes is RepoResult.Success) posts = pRes.data.first
            }
            1 -> mediaUrls = viewModel.repo.getProfileMedia(targetId, "image").map { it.fullUrl }
            2 -> mediaUrls = viewModel.repo.getProfileMedia(targetId, "video").map { it.fullUrl }
        }
        isLoading = false
    }

    val content: @Composable (Modifier) -> Unit = { mod ->
        LazyColumn(
            modifier = mod
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                val u = profileUser
                Column(modifier = Modifier.fillMaxWidth().background(ext.cardBg)) {
                    Box(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                        AsyncImage(
                            model = u?.coverFullUrl,
                            contentDescription = "صورة الغلاف",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(145.dp)
                                .background(ext.primary.copy(alpha = 0.22f))
                                .clickable(enabled = isSelf) {
                                    coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                        )
                        if (isSelf) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("profile_cover_camera_button")
                                    .clickable {
                                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.PhotoCamera, contentDescription = "تغيير صورة الغلاف", tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text("تغيير الغلاف", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (isUploadingPhoto) {
                            LinearProgressIndicator(
                                color = ext.accentRed,
                                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 16.dp)
                                .size(98.dp)
                                .testTag("profile_avatar_camera_button")
                                .clickable(enabled = isSelf) {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(94.dp)
                                    .clip(CircleShape)
                                    .border(4.dp, ext.cardBg, CircleShape)
                            ) {
                                CustomAvatar(imageUrl = u?.avatarFullUrl, name = u?.name ?: "User", size = 94.dp)
                            }
                            if (isSelf) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(ext.primary)
                                        .border(2.dp, ext.cardBg, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = "تغيير الصورة الشخصية", tint = Color.White, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(u?.name ?: "...", color = ext.textMain, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            if (!u?.profileType.isNullOrBlank() && u?.profileType != "user") {
                                Spacer(modifier = Modifier.width(6.dp))
                                ProfessionalBadge(profileType = u?.profileType, size = 18.dp)
                            }
                        }
                        if (!u?.username.isNullOrBlank()) {
                            Text("@${u?.username}", color = ext.textSecondary, fontSize = 13.sp)
                        }
                        if (!u?.bio.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(u!!.bio!!, color = ext.textMain, fontSize = 14.sp)
                        }

                        // Extra profile info rows (work, education, location, phone, website)
                        val infoGap = 4.dp
                        if (!u?.work.isNullOrBlank() || !u?.education.isNullOrBlank() || !u?.location.isNullOrBlank() || !u?.phone.isNullOrBlank() || !u?.website.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(infoGap)) {
                                if (!u?.work.isNullOrBlank()) {
                                    ProfileInfoLine(Icons.Filled.WorkOutline, u!!.work!!, ext.textSecondary)
                                }
                                if (!u?.education.isNullOrBlank()) {
                                    ProfileInfoLine(Icons.Filled.School, u!!.education!!, ext.textSecondary)
                                }
                                if (!u?.location.isNullOrBlank()) {
                                    ProfileInfoLine(Icons.Filled.LocationOn, u!!.location!!, ext.textSecondary)
                                }
                                if (!u?.phone.isNullOrBlank()) {
                                    ProfileInfoLine(Icons.Filled.Phone, u!!.phone!!, ext.textSecondary)
                                }
                                if (!u?.website.isNullOrBlank()) {
                                    val site = u!!.website!!
                                    ProfileInfoLine(
                                        icon = Icons.Filled.Language,
                                        text = site,
                                        color = ext.primary,
                                        onClick = {
                                            val normalized = if (site.startsWith("http://", true) || site.startsWith("https://", true)) site else "https://$site"
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized))) }
                                        }
                                    )
                                }
                            }
                        }

                        // Interests chips
                        val interests = u?.interests.orEmpty()
                        if (interests.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                interests.forEach { tag ->
                                    Surface(
                                        color = ext.primary.copy(alpha = 0.10f),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.border(1.dp, ext.primary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                    ) {
                                        Text(
                                            text = tag,
                                            color = ext.primary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("${u?.friendsCount ?: 0} ${AppStrings.tr("friends")}", color = ext.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${u?.followersCount ?: 0} ${AppStrings.tr("follow")}", color = ext.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (isSelf) {
                                Button(
                                    onClick = { onNavigate(InfluxRoutes.EDIT_PROFILE) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_edit_button")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(AppStrings.tr("edit_profile"))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            if (targetId == currentUser?.id) return@launch
                                            when (relation) {
                                                "friends" -> viewModel.repo.unfriend(targetId)
                                                "sent", "pending_sent" -> viewModel.repo.cancelFriendRequest(targetId)
                                                "pending_received" -> {
                                                    if (viewModel.repo.acceptFriendRequest(targetId) is RepoResult.Success) {
                                                        relation = "friends"
                                                        return@launch
                                                    }
                                                }
                                                else -> {
                                                    val r = viewModel.repo.sendFriendRequest(targetId)
                                                    if (r is RepoResult.Error) {
                                                        snackbarHostState.showSnackbar(r.message)
                                                        return@launch
                                                    }
                                                }
                                            }
                                            relation = if (relation == "friends" || relation == "sent" || relation == "pending_sent") "none" else "sent"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        when (relation) {
                                            "friends" -> AppStrings.tr("unfriend")
                                            "sent", "pending_sent" -> AppStrings.tr("cancel")
                                            "pending_received" -> AppStrings.tr("accept")
                                            else -> AppStrings.tr("add_friend")
                                        },
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            when (val r = viewModel.repo.toggleFollowUser(targetId)) {
                                                is RepoResult.Success -> {
                                                    isFollowing = r.data
                                                    val delta = if (r.data) 1 else -1
                                                    profileUser = profileUser?.let {
                                                        it.copy(followersCount = (it.followersCount + delta).coerceAtLeast(0))
                                                    }
                                                }
                                                is RepoResult.Error -> snackbarHostState.showSnackbar(r.message)
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("profile_follow_button")
                                ) {
                                    Text(if (isFollowing) "متابع ✓" else "متابعة", maxLines = 1)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            if (targetId == currentUser?.id) return@launch
                                            when (val res = viewModel.modulesRepo.startConversation(targetId)) {
                                                is RepoResult.Success -> res.data?.let {
                                                    onNavigate(InfluxRoutes.chat(it.id, u?.name ?: "Chat", false, targetId))
                                                }
                                                is RepoResult.Error -> snackbarHostState.showSnackbar(res.message)
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, ext.divider, RoundedCornerShape(12.dp))
                                        .testTag("profile_message_button")
                                ) {
                                    Icon(Icons.Filled.ChatBubbleOutline, contentDescription = AppStrings.tr("messages"), tint = ext.primary)
                                }
                            }
                        }
                    }

                    TabRow(selectedTabIndex = selectedSubTab, containerColor = ext.cardBg) {
                        listOf(AppStrings.tr("posts"), AppStrings.tr("photos"), AppStrings.tr("videos")).forEachIndexed { idx, label ->
                            Tab(selected = selectedSubTab == idx, onClick = { selectedSubTab = idx }, text = { Text(label) })
                        }
                    }
                }
            }

            if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AppColors.Primary)
                    }
                }
            } else if (selectedSubTab == 0) {
                items(posts, key = { it.id }) { post ->
                    PostCard(
                        post = post,
                        currentUserId = currentUser?.id ?: 0,
                        onAuthorClick = { onNavigate(InfluxRoutes.profile(it)) },
                        onPostClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                        onReactionClick = { pid, type -> viewModel.togglePostReaction(pid, type) },
                        onCommentClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                        onShareClick = { viewModel.sharePost(it, null) },
                        onSaveClick = { viewModel.toggleSavePost(it) },
                        onHideClick = { viewModel.hidePost(it) },
                        onReportClick = { viewModel.reportPost(it, "Inappropriate") },
                        onDeleteClick = { viewModel.deletePost(it) },
                        onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) }
                    )
                }
            } else {
                items(mediaUrls.chunked(3)) { rowUrls ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowUrls.forEach { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ext.divider)
                            )
                        }
                        repeat(3 - rowUrls.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    if (showTopBar) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(profileUser?.name ?: AppStrings.tr("my_profile"), fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { pad -> content(Modifier.padding(pad)) }
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            content(Modifier)
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
            )
        }
    }
}

@Composable
private fun ProfileInfoLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color,
    onClick: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (onClick != null) Modifier.minimumInteractiveComponentSize().clickable(onClick = onClick) else Modifier
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text, color = color, fontSize = 13.sp, fontWeight = if (onClick != null) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit,
    initialTab: Int = 0,
    showTopBar: Boolean = false,
    onBack: () -> Unit = {}
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()
    val myId = currentUser?.id ?: 0

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) } // 0 Requests, 1 Suggestions, 2 Friends
    var requests by remember { mutableStateOf<List<FriendRequestModel>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<UserModel>>(emptyList()) }
    var friends by remember { mutableStateOf<List<UserModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(myId) {
        isLoading = true
        requests = viewModel.repo.getFriendRequests().filter { it.senderId != myId }
        suggestions = viewModel.repo.getFriendSuggestions().filter { it.id != myId }
        if (myId > 0) friends = viewModel.repo.getFriends(myId).filter { it.id != myId }
        isLoading = false
    }

    val bodyContent: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = ext.cardBg) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("${AppStrings.tr("friend_requests")} (${requests.size})", maxLines = 1) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(AppStrings.tr("suggestions"), maxLines = 1) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("${AppStrings.tr("friends")} (${friends.size})", maxLines = 1) })
            }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (selectedTab) {
                    0 -> {
                        if (requests.isEmpty()) {
                            item { EmptyCenterText(AppStrings.tr("empty_data")) }
                        } else {
                            items(requests, key = { it.id }) { req ->
                                Surface(color = ext.cardBg, shape = RoundedCornerShape(14.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp)
                                            .clickable { onNavigate(InfluxRoutes.profile(req.senderId)) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CustomAvatar(imageUrl = req.sender.avatarFullUrl, name = req.sender.name, size = 48.dp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(req.sender.name, color = ext.textMain, fontWeight = FontWeight.Bold)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            if (viewModel.repo.acceptFriendRequest(req.senderId) is RepoResult.Success) {
                                                                requests = requests - req
                                                                friends = friends + req.sender
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) { Text(AppStrings.tr("accept")) }
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            if (viewModel.repo.rejectFriendRequest(req.senderId) is RepoResult.Success) {
                                                                requests = requests - req
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) { Text(AppStrings.tr("decline")) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        items(suggestions, key = { it.id }) { u ->
                            Surface(color = ext.cardBg, shape = RoundedCornerShape(14.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                        .clickable { onNavigate(InfluxRoutes.profile(u.id)) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 46.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(u.name, color = ext.textMain, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                if (viewModel.repo.sendFriendRequest(u.id) is RepoResult.Success) {
                                                    suggestions = suggestions - u
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text(AppStrings.tr("add_friend")) }
                                }
                            }
                        }
                    }
                    else -> {
                        items(friends, key = { it.id }) { f ->
                            Surface(color = ext.cardBg, shape = RoundedCornerShape(14.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                        .clickable { onNavigate(InfluxRoutes.profile(f.id)) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CustomAvatar(imageUrl = f.avatarFullUrl, name = f.name, size = 46.dp, isOnline = f.isOnline)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(f.name, color = ext.textMain, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                if (viewModel.repo.unfriend(f.id) is RepoResult.Success) {
                                                    friends = friends - f
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text(AppStrings.tr("unfriend")) }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showTopBar) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text(AppStrings.tr("friends"), fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { pad -> bodyContent(Modifier.padding(pad)) }
    } else {
        bodyContent(Modifier)
    }
}

@Composable
fun NotificationsScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("all") }
    var items by remember { mutableStateOf<List<NotificationModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun load(f: String, clearBadgeAfterLoad: Boolean = false) {
        scope.launch {
            isLoading = true
            when (val res = viewModel.repo.getNotifications(1, f)) {
                is RepoResult.Success -> {
                    val loaded = res.data.first.distinctBy { it.id }
                    items = loaded
                    if (clearBadgeAfterLoad) {
                        viewModel.markAllNotificationsReadAndClear()
                    }
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    var hasOpenedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(filter) {
        val shouldClear = !hasOpenedOnce && filter == "all"
        hasOpenedOnce = true
        load(filter, clearBadgeAfterLoad = shouldClear)
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.cardBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == "all",
                    onClick = { filter = "all" },
                    label = { Text(AppStrings.tr("all_notifications")) }
                )
                FilterChip(
                    selected = filter == "unread",
                    onClick = { filter = "unread" },
                    label = { Text(AppStrings.tr("unread_only")) }
                )
            }
            TextButton(onClick = {
                scope.launch {
                    viewModel.repo.markAllNotificationsRead()
                    viewModel.setNotificationsUnreadZero()
                    load(filter)
                }
            }) {
                Text(AppStrings.tr("mark_all_read"), fontSize = 12.sp)
            }
        }

        if (isLoading && items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else if (items.isEmpty()) {
            EmptyCenterText(AppStrings.tr("no_notifications_found"))
        } else {
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(items, key = { it.id }) { notif ->
                    val bg = if (notif.isUnread) AppColors.Primary.copy(alpha = 0.08f) else ext.cardBg
                    val (badgeIcon, badgeColor) = when (notif.type) {
                        "reaction", "like" -> Icons.Filled.Favorite to AppColors.Error
                        "comment" -> Icons.Filled.Comment to AppColors.Primary
                        "share" -> Icons.Filled.Share to Color(0xFF0EA5E9)
                        "follow" -> Icons.Filled.PersonAdd to Color(0xFF8B5CF6)
                        "friend_request" -> Icons.Filled.GroupAdd to AppColors.Warning
                        "friend_accepted" -> Icons.Filled.HowToReg to AppColors.Success
                        "friend_rejected" -> Icons.Filled.PersonOff to ext.textSecondary
                        "live_stream" -> Icons.Filled.LiveTv to Color.Red
                        "story_reply" -> Icons.Filled.AutoStories to Color(0xFFEC4899)
                        else -> Icons.Filled.Notifications to AppColors.Primary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .clickable {
                                if (notif.isUnread) {
                                    scope.launch { viewModel.repo.markNotificationRead(notif.id) }
                                    viewModel.decrementNotifCount()
                                    items = items.map { if (it.id == notif.id) it.copy(isUnread = false) else it }
                                }
                                when {
                                    notif.type == "live_stream" -> {
                                        scope.launch {
                                            val active = notif.userId?.let { viewModel.modulesRepo.getActiveLiveStreamForUser(it) }
                                            if (active != null && active.uuid.isNotBlank()) {
                                                onNavigate(InfluxRoutes.liveRoom(active.uuid))
                                            } else {
                                                onNavigate(InfluxRoutes.LIVE_STREAMS)
                                            }
                                        }
                                    }
                                    notif.type == "friend_request" -> onNavigate(InfluxRoutes.friends(0))
                                    notif.type == "friend_accepted" || notif.type == "friend_rejected" || notif.type == "follow" -> {
                                        if (notif.userId != null && notif.userId > 0) onNavigate(InfluxRoutes.profile(notif.userId))
                                        else onNavigate(InfluxRoutes.friends(2))
                                    }
                                    notif.postId != null && notif.postId > 0 -> onNavigate(InfluxRoutes.singlePost(notif.postId))
                                    notif.groupId != null && notif.groupId > 0 -> onNavigate(InfluxRoutes.groupDetails(notif.groupId))
                                    notif.userId != null && notif.userId > 0 -> onNavigate(InfluxRoutes.profile(notif.userId))
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(48.dp)) {
                            CustomAvatar(imageUrl = notif.fullActorAvatar, name = notif.actorName, size = 44.dp)
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(badgeColor)
                                    .border(1.5.dp, ext.cardBg, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(badgeIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${notif.actorName} ${notif.message}".trim(), color = ext.textMain, fontSize = 14.sp)
                            Text(notif.time, color = ext.textSecondary, fontSize = 11.sp)
                        }
                        if (notif.isUnread) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.Primary)
                            )
                        }
                    }
                    HorizontalDivider(color = ext.divider)
                }
            }
        }
    }
}

@Composable
private fun EmptyCenterText(text: String) {
    val ext = LocalInfluxColors.current
    Box(
        modifier = Modifier.fillMaxWidth().padding(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = ext.textSecondary)
    }
}
