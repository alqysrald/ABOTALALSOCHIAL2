package com.influx.app.ui.screens.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.GroupModel
import com.influx.app.data.models.PostModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.screens.feed.PostCard
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@Composable
fun GroupsTabScreen(
    viewModel: InfluxViewModel,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var myGroups by remember { mutableStateOf<List<GroupModel>>(emptyList()) }
    var suggestedGroups by remember { mutableStateOf<List<GroupModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            isLoading = true
            when (val res = viewModel.modulesRepo.getGroupsLanding()) {
                is RepoResult.Success -> {
                    myGroups = res.data.first
                    suggestedGroups = res.data.second
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header row matching Flutter GroupsScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.cardBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = AppStrings.tr("groups"),
                color = ext.textMain,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            FilledTonalButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("create_group_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(AppStrings.tr("create_group"))
            }
        }
        HorizontalDivider(color = ext.divider)

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (myGroups.isNotEmpty()) {
                    item {
                        Text(
                            text = AppStrings.tr("my_groups"),
                            color = ext.textMain,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(myGroups, key = { "my_${it.id}" }) { group ->
                        GroupRowCard(
                            group = group,
                            isMember = true,
                            onClick = { onNavigate(InfluxRoutes.groupDetails(group.id)) },
                            onAction = { onNavigate(InfluxRoutes.groupDetails(group.id)) }
                        )
                    }
                }

                if (suggestedGroups.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = AppStrings.tr("suggested_groups"),
                            color = ext.textMain,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(suggestedGroups, key = { "sug_${it.id}" }) { group ->
                        GroupRowCard(
                            group = group,
                            isMember = group.isMember,
                            onClick = { onNavigate(InfluxRoutes.groupDetails(group.id)) },
                            onAction = {
                                scope.launch {
                                    if (viewModel.modulesRepo.joinGroup(group.id) is RepoResult.Success) {
                                        reload()
                                    }
                                }
                            }
                        )
                    }
                }

                if (myGroups.isEmpty() && suggestedGroups.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc, privacy ->
                scope.launch {
                    val res = viewModel.modulesRepo.createGroup(name, desc, privacy)
                    if (res is RepoResult.Success) {
                        showCreateDialog = false
                        reload()
                        onNavigate(InfluxRoutes.groupDetails(res.data.id))
                    }
                }
            }
        )
    }
}

@Composable
private fun GroupRowCard(
    group: GroupModel,
    isMember: Boolean,
    onClick: () -> Unit,
    onAction: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CustomAvatar(imageUrl = group.fullAvatar, name = group.name, size = 54.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    color = ext.textMain,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${group.memberCount} ${AppStrings.tr("members")} • ${group.privacy}",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
                if (!group.description.isNullOrBlank()) {
                    Text(
                        text = group.description,
                        color = ext.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (isMember) {
                OutlinedButton(onClick = onAction) {
                    Text(AppStrings.tr("view"))
                }
            } else {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text(AppStrings.tr("join"), color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf("public") }
    val ext = LocalInfluxColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        title = { Text(AppStrings.tr("create_group"), color = ext.textMain, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(AppStrings.tr("full_name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(AppStrings.tr("post_placeholder")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = privacy == "public",
                        onClick = { privacy = "public" },
                        label = { Text(AppStrings.tr("public")) }
                    )
                    FilterChip(
                        selected = privacy == "private",
                        onClick = { privacy = "private" },
                        label = { Text(AppStrings.tr("only_me")) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name.trim(), desc.trim(), privacy) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) {
                Text(AppStrings.tr("submit"), color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(AppStrings.tr("cancel")) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailsScreen(
    groupId: Int,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()

    var group by remember { mutableStateOf<GroupModel?>(null) }
    var posts by remember { mutableStateOf<List<PostModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun loadDetails() {
        scope.launch {
            isLoading = true
            when (val res = viewModel.modulesRepo.getGroupDetails(groupId)) {
                is RepoResult.Success -> {
                    group = res.data.first
                    posts = res.data.second
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(groupId) { loadDetails() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(group?.name ?: AppStrings.tr("groups"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading && group == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            val g = group
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (g != null) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ext.cardBg)
                        ) {
                            AsyncImage(
                                model = g.fullCover ?: g.fullAvatar,
                                contentDescription = g.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .background(AppColors.Primary.copy(alpha = 0.15f))
                            )
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(g.name, color = ext.textMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${g.privacy.uppercase()} • ${g.memberCount} ${AppStrings.tr("members")}",
                                    color = ext.textSecondary,
                                    fontSize = 13.sp
                                )
                                if (!g.description.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(g.description, color = ext.textMain, fontSize = 14.sp)
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                if (g.isMember) viewModel.modulesRepo.leaveGroup(g.id)
                                                else viewModel.modulesRepo.joinGroup(g.id)
                                                loadDetails()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (g.isMember) ext.divider else AppColors.Primary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (g.isMember) AppStrings.tr("joined") else AppStrings.tr("join"),
                                            color = if (g.isMember) ext.textMain else Color.White
                                        )
                                    }
                                    if (g.isMember) {
                                        OutlinedButton(
                                            onClick = { onNavigate(InfluxRoutes.createPost(groupId = g.id)) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(AppStrings.tr("create_post"))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (posts.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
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
                            onReactionClick = { id, type -> viewModel.togglePostReaction(id, type) },
                            onCommentClick = { onNavigate(InfluxRoutes.singlePost(it)) },
                            onShareClick = { viewModel.sharePost(it, null) },
                            onSaveClick = { viewModel.toggleSavePost(it) },
                            onHideClick = { viewModel.hidePost(it) },
                            onReportClick = { viewModel.reportPost(it, "spam") },
                            onDeleteClick = { viewModel.deletePost(it) },
                            onHashtagClick = { tag -> onNavigate(InfluxRoutes.hashtag(tag)) }
                        )
                    }
                }
            }
        }
    }
}
