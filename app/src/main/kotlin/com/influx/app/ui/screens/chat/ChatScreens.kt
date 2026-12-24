package com.influx.app.ui.screens.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.CallLogItem
import com.influx.app.data.models.ChatMessageModel
import com.influx.app.data.models.ConversationModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var selectedBox by remember { mutableStateOf("inbox") }
    var searchQuery by remember { mutableStateOf("") }
    var conversations by remember { mutableStateOf<List<ConversationModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(selectedBox) {
        isLoading = true
        when (val res = viewModel.modulesRepo.getConversations(selectedBox)) {
            is RepoResult.Success -> conversations = res.data
            is RepoResult.Error -> Unit
        }
        isLoading = false
    }

    val filtered = remember(conversations, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) conversations
        else conversations.filter { it.title.lowercase().contains(q) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("chats"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onNavigate(InfluxRoutes.CALL_LOGS) },
                        modifier = Modifier.testTag("chat_call_logs_button")
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = AppStrings.tr("call_logs"))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(AppStrings.tr("search_messenger")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("inbox" to "Inbox", "requests" to "Requests", "spam" to "Spam").forEach { (key, label) ->
                    FilterChip(
                        selected = selectedBox == key,
                        onClick = { selectedBox = key },
                        label = { Text(label) }
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            } else if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(AppStrings.tr("no_conversations_found"), color = ext.textSecondary)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filtered, key = { "${it.kind}_${it.id}" }) { conv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    onNavigate(
                                        InfluxRoutes.chat(
                                            conversationId = conv.id,
                                            title = conv.title,
                                            isRoom = conv.kind == "room",
                                            otherUserId = conv.otherUserId
                                        )
                                    )
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CustomAvatar(
                                imageUrl = conv.avatar,
                                name = conv.title,
                                size = 52.dp,
                                isOnline = conv.isOnline
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = conv.title,
                                        color = ext.textMain,
                                        fontWeight = if (conv.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(conv.lastMessageTime, color = ext.textSecondary, fontSize = 11.sp)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = conv.lastMessageText ?: "",
                                        color = if (conv.unreadCount > 0) ext.textMain else ext.textSecondary,
                                        fontWeight = if (conv.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (conv.unreadCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                                                .clip(CircleShape)
                                                .background(AppColors.Primary)
                                                .padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = conv.unreadCount.toString(),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = ext.divider, modifier = Modifier.padding(start = 80.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    conversationId: Int,
    title: String,
    isRoom: Boolean,
    otherUserId: Int,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()
    val myId = currentUser?.id ?: 0
    val snackbarHostState = remember { SnackbarHostState() }

    var activeConvId by remember { mutableIntStateOf(conversationId) }
    var resolvedPeerId by remember { mutableIntStateOf(otherUserId) }
    var messages by remember { mutableStateOf<List<ChatMessageModel>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var isSending by remember { mutableStateOf(false) }
    val isSelfChat = !isRoom && myId > 0 && resolvedPeerId == myId

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingUri = uri
    }

    LaunchedEffect(activeConvId, otherUserId, myId) {
        if (!isRoom && otherUserId > 0 && myId > 0 && otherUserId == myId) {
            resolvedPeerId = myId
            return@LaunchedEffect
        }
        if (activeConvId <= 0 && otherUserId > 0) {
            when (val started = viewModel.modulesRepo.startConversation(otherUserId)) {
                is RepoResult.Success -> started.data?.let {
                    activeConvId = it.id
                    resolvedPeerId = it.otherUserId
                }
                is RepoResult.Error -> snackbarHostState.showSnackbar(started.message)
            }
        } else if (!isRoom && activeConvId > 0 && resolvedPeerId <= 0) {
            viewModel.modulesRepo.getConversationPeer(activeConvId)?.let { resolvedPeerId = it.id }
        }
        while (isActive) {
            if (activeConvId > 0 && !isSelfChat) {
                val res = viewModel.modulesRepo.getMessages(activeConvId, isRoom)
                if (res is RepoResult.Success) {
                    messages = res.data
                    viewModel.refreshUnreadCounts()
                }
            }
            delay(5000)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                            if (!isRoom && resolvedPeerId > 0) onNavigate(InfluxRoutes.profile(resolvedPeerId))
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!isRoom && !isSelfChat) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val peerId = if (resolvedPeerId > 0) resolvedPeerId
                                    else viewModel.modulesRepo.getConversationPeer(activeConvId)?.id ?: 0
                                    if (peerId <= 0 || peerId == myId) {
                                        snackbarHostState.showSnackbar("لا يمكنك الاتصال بنفسك")
                                        return@launch
                                    }
                                    when (val res = viewModel.modulesRepo.startCall(peerId, "audio")) {
                                        is RepoResult.Success -> onNavigate(
                                            InfluxRoutes.callScreen(
                                                callId = res.data.id,
                                                channel = res.data.channelName,
                                                name = title,
                                                callType = "audio",
                                                incoming = false
                                            )
                                        )
                                        is RepoResult.Error -> snackbarHostState.showSnackbar(res.message)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("chat_audio_call_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "Voice Call", tint = AppColors.Primary)
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val peerId = if (resolvedPeerId > 0) resolvedPeerId
                                    else viewModel.modulesRepo.getConversationPeer(activeConvId)?.id ?: 0
                                    if (peerId <= 0 || peerId == myId) {
                                        snackbarHostState.showSnackbar("لا يمكنك الاتصال بنفسك")
                                        return@launch
                                    }
                                    when (val res = viewModel.modulesRepo.startCall(peerId, "video")) {
                                        is RepoResult.Success -> onNavigate(
                                            InfluxRoutes.callScreen(
                                                callId = res.data.id,
                                                channel = res.data.channelName,
                                                name = title,
                                                callType = "video",
                                                incoming = false
                                            )
                                        )
                                        is RepoResult.Error -> snackbarHostState.showSnackbar(res.message)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("chat_video_call_button")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Video Call", tint = AppColors.Primary)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (isSelfChat) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Block, contentDescription = null, tint = AppColors.Error, modifier = Modifier.size(48.dp))
                    Text("لا يمكنك مراسلة نفسك أو الاتصال بنفسك", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)) {
                        Text("رجوع", color = Color.White)
                    }
                }
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                reverseLayout = true,
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages.reversed(), key = { it.id }) { msg ->
                    ChatBubble(msg = msg)
                }
            }

            if (pendingUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.cardBg)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = pendingUri,
                        contentDescription = "Selected attachment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Attachment ready", color = ext.textMain, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    IconButton(onClick = { pendingUri = null }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove attachment")
                    }
                }
            }

            HorizontalDivider(color = ext.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.cardBg)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Filled.Image, contentDescription = "Attach image", tint = AppColors.Primary)
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(AppStrings.tr("type_message")) },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    enabled = !isSending && (inputText.isNotBlank() || pendingUri != null),
                    onClick = {
                        val txt = inputText.trim()
                        val uri = pendingUri
                        isSending = true
                        scope.launch {
                            val res = viewModel.modulesRepo.sendMessage(
                                context = context,
                                conversationId = activeConvId.takeIf { it > 0 },
                                userId = otherUserId.takeIf { it > 0 },
                                isRoom = isRoom,
                                body = txt,
                                attachmentUri = uri
                            )
                            if (res is RepoResult.Success) {
                                inputText = ""
                                pendingUri = null
                                if (activeConvId > 0) {
                                    val fresh = viewModel.modulesRepo.getMessages(activeConvId, isRoom)
                                    if (fresh is RepoResult.Success) messages = fresh.data
                                }
                            }
                            isSending = false
                        }
                    },
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = AppStrings.tr("send"), tint = AppColors.Primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(msg: ChatMessageModel) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isMine) Arrangement.End else Arrangement.Start
    ) {
        if (!msg.isMine) {
            CustomAvatar(imageUrl = msg.senderAvatar, name = msg.senderName, size = 30.dp)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Surface(
            color = if (msg.isMine) AppColors.Primary else ext.cardBg,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (msg.isMine) 16.dp else 4.dp,
                bottomEnd = if (msg.isMine) 4.dp else 16.dp
            ),
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!msg.fullAttachment.isNullOrBlank()) {
                    AsyncImage(
                        model = msg.fullAttachment,
                        contentDescription = "Message attachment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    if (!msg.body.isNullOrBlank()) Spacer(modifier = Modifier.height(6.dp))
                }
                if (!msg.body.isNullOrBlank()) {
                    Text(
                        text = msg.body,
                        color = if (msg.isMine) Color.White else ext.textMain,
                        fontSize = 14.sp
                    )
                }
                if (msg.time.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = msg.time,
                        color = if (msg.isMine) Color.White.copy(alpha = 0.75f) else ext.textSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallLogsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    var calls by remember { mutableStateOf<List<CallLogItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        calls = viewModel.modulesRepo.getCallLogs()
        isLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("call_logs"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else if (calls.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(AppStrings.tr("no_calls"), color = ext.textSecondary)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                items(calls, key = { it.id }) { call ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomAvatar(imageUrl = call.peerAvatar, name = call.peerName, size = 46.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(call.peerName, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                text = "${call.direction} • ${call.status} ${call.durationText}".trim(),
                                color = ext.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Icon(
                            imageVector = if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = call.callType,
                            tint = AppColors.Primary
                        )
                    }
                    HorizontalDivider(color = ext.divider)
                }
            }
        }
    }
}
