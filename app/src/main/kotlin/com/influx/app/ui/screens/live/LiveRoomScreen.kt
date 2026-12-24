package com.influx.app.ui.screens.live

import android.Manifest
import android.content.pm.PackageManager
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.influx.app.data.models.LiveCommentModel
import com.influx.app.data.models.LiveStreamModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import com.influx.app.utils.AgoraRtcController
import com.influx.app.utils.LiveKitRtcController
import io.livekit.android.renderer.TextureViewRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveRoomScreen(
    streamUuid: String,
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()
    val appControl by viewModel.appControl.collectAsState()
    val currency by viewModel.currencySymbol.collectAsState()
    val activeEngine = appControl?.resolvedActiveEngine() ?: "livekit"
    val agoraAppId = appControl?.agoraAppId.orEmpty()
    val isAgoraValid = remember(agoraAppId) { AgoraRtcController.isValidAppId(agoraAppId) }
    val livekitUrl = appControl?.livekitUrl.orEmpty()
    val isLivekitValid = remember(livekitUrl) { LiveKitRtcController.isValidUrl(livekitUrl) }

    var stream by remember { mutableStateOf<LiveStreamModel?>(null) }
    var comments by remember { mutableStateOf<List<LiveCommentModel>>(emptyList()) }
    var commentText by remember { mutableStateOf("") }
    var showGiftSheet by remember { mutableStateOf(false) }
    var giftBanner by remember { mutableStateOf<String?>(null) }

    var remoteUid by remember { mutableIntStateOf(0) }
    var remoteParticipantKey by remember { mutableStateOf("") }
    var remoteVideoActive by remember { mutableStateOf(false) }
    var localVideoReady by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(true) }
    var rtcError by remember { mutableStateOf<String?>(null) }
    var rtcController by remember { mutableStateOf<AgoraRtcController?>(null) }
    var livekitController by remember { mutableStateOf<LiveKitRtcController?>(null) }
    var controllerKey by remember { mutableStateOf("") }

    val isHost = stream != null && currentUser != null && stream?.userId == currentUser?.id

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermissions = result.values.all { it }
    }

    LaunchedEffect(streamUuid) {
        viewModel.refreshAppSettings()
        stream = viewModel.modulesRepo.getLiveStreamByUuid(streamUuid)
        val hostMode = stream != null && currentUser != null && stream?.userId == currentUser?.id
        if (hostMode && !hasPermissions) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
        while (isActive) {
            comments = viewModel.modulesRepo.getLiveComments(streamUuid)
            stream = viewModel.modulesRepo.getLiveStreamByUuid(streamUuid) ?: stream
            delay(3500)
        }
    }

    LaunchedEffect(isHost) {
        if (isHost && !hasPermissions) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    // Initialize strictly the selected active RTC engine (LiveKit OR Agora — never mix them)
    LaunchedEffect(stream?.channelName, currentUser?.id, activeEngine, agoraAppId, livekitUrl, hasPermissions, isHost) {
        val st = stream ?: return@LaunchedEffect
        val me = currentUser ?: return@LaunchedEffect
        if (isHost && !hasPermissions) return@LaunchedEffect

        val desiredKey = "$activeEngine|${st.channelName}|$isHost|$agoraAppId|$livekitUrl"
        if ((rtcController != null || livekitController != null) && controllerKey == desiredKey) return@LaunchedEffect

        rtcController?.destroy()
        rtcController = null
        livekitController?.destroy()
        livekitController = null
        controllerKey = ""
        rtcError = null
        remoteUid = 0
        remoteParticipantKey = ""
        remoteVideoActive = false
        localVideoReady = false

        when (activeEngine) {
            "none" -> {
                rtcError = "جميع محركات البث والمكالمات معطلة حالياً. فعّل LiveKit أو Agora من لوحة المسؤول."
            }
            "livekit" -> {
                if (!isLivekitValid) {
                    rtcError = "رابط LiveKit WebSocket URL غير صالح. يرجى تحديثه في لوحة المسؤول ← Agora و LiveKit."
                    return@LaunchedEffect
                }
                val tokenRes = viewModel.repo.fetchLiveKitToken(
                    roomName = st.channelName,
                    identity = "u_${me.id}",
                    participantName = me.name.ifBlank { "مستخدم" },
                    isPublisher = isHost
                )
                when (tokenRes) {
                    is RepoResult.Error -> {
                        rtcError = tokenRes.message
                    }
                    is RepoResult.Success -> {
                        val (token, overrideUrl) = tokenRes.data
                        val lk = LiveKitRtcController(
                            context = context,
                            serverUrl = overrideUrl?.takeIf { it.isNotBlank() } ?: livekitUrl,
                            isBroadcaster = isHost,
                            isVideoEnabled = true,
                            initialSpeakerEnabled = isSpeaker,
                            onRemoteJoined = { id -> remoteParticipantKey = id },
                            onRemoteLeft = { id ->
                                if (remoteParticipantKey == id) {
                                    remoteParticipantKey = ""
                                    remoteVideoActive = false
                                }
                            },
                            onRemoteVideoActive = { active -> remoteVideoActive = active },
                            onLocalVideoReady = { ready -> localVideoReady = ready },
                            onErrorMessage = { msg -> rtcError = msg }
                        )
                        livekitController = lk
                        controllerKey = desiredKey
                        lk.connect(token = token, overrideUrl = overrideUrl)
                    }
                }
            }
            else -> { // "agora"
                if (!isAgoraValid) {
                    rtcError = if (agoraAppId.isBlank()) {
                        "محرك Agora مفعّل، يرجى إضافة Agora App ID (32 حرفاً hex) من لوحة تحكم المسؤول."
                    } else {
                        "قيمة Agora App ID غير صالحة (طولها ${agoraAppId.trim().length} حرفاً بدلاً من 32 حرفاً hex)."
                    }
                    return@LaunchedEffect
                }
                val ctrl = AgoraRtcController(
                    context = context,
                    appId = agoraAppId,
                    isLiveBroadcast = true,
                    isBroadcaster = isHost,
                    isVideoEnabled = true,
                    initialSpeakerEnabled = isSpeaker,
                    onRemoteUserJoined = { uid -> remoteUid = uid },
                    onRemoteUserOffline = { uid ->
                        if (remoteUid == uid) {
                            remoteUid = 0
                            remoteVideoActive = false
                        }
                    },
                    onRemoteVideoActive = { uid, active ->
                        if (uid == remoteUid || remoteUid == 0) {
                            if (active) remoteUid = uid
                            remoteVideoActive = active
                        }
                    },
                    onLocalVideoReady = { ready -> localVideoReady = ready },
                    onErrorMessage = { msg -> rtcError = msg }
                )
                rtcController = ctrl
                controllerKey = desiredKey
                ctrl.joinChannel(st.channelName, me.id.coerceAtLeast(1))
            }
        }
    }

    fun leaveAndClose() {
        val wasHost = isHost
        rtcController?.destroy()
        rtcController = null
        livekitController?.destroy()
        livekitController = null
        controllerKey = ""
        if (wasHost) {
            scope.launch { viewModel.modulesRepo.endLiveStream(streamUuid) }
        }
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            rtcController?.destroy()
            rtcController = null
            livekitController?.destroy()
            livekitController = null
            controllerKey = ""
        }
    }

    BackHandler { leaveAndClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val ctrl = rtcController
        val lk = livekitController
        val hasEngine = ctrl != null || lk != null

        // Video Layer using TextureView / TextureViewRenderer to avoid Compose Z-order black-screen issues
        if (activeEngine == "livekit" && lk != null) {
            if (isHost) {
                key(controllerKey) {
                    AndroidView(
                        factory = { ctx -> TextureViewRenderer(ctx).also { tv -> lk.attachLocalVideo(tv) } },
                        update = { tv -> if (!localVideoReady) lk.attachLocalVideo(tv) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (remoteVideoActive || remoteParticipantKey.isNotBlank()) {
                key("$controllerKey|$remoteParticipantKey") {
                    AndroidView(
                        factory = { ctx -> TextureViewRenderer(ctx).also { tv -> lk.attachRemoteVideo(tv) } },
                        update = { tv -> lk.attachRemoteVideo(tv) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else if (ctrl != null && isAgoraValid) {
            if (isHost) {
                key(controllerKey) {
                    AndroidView(
                        factory = { ctx -> TextureView(ctx).also { tv -> ctrl.attachLocalVideo(tv) } },
                        update = { tv -> if (!localVideoReady) ctrl.attachLocalVideo(tv) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (remoteUid != 0) {
                key("$controllerKey|$remoteUid") {
                    AndroidView(
                        factory = { ctx -> TextureView(ctx).also { tv -> ctrl.attachRemoteVideo(tv, remoteUid) } },
                        update = { tv -> ctrl.attachRemoteVideo(tv, remoteUid) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Fallback/Waiting Backdrop
        val engineConfigOk = when (activeEngine) {
            "livekit" -> isLivekitValid && rtcError == null
            "agora" -> isAgoraValid && rtcError == null
            else -> false
        }
        val showBackdrop = !hasEngine || (!isHost && !remoteVideoActive)
        if (showBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF090D16))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    CustomAvatar(
                        imageUrl = stream?.fullBroadcasterAvatar,
                        name = stream?.broadcasterName ?: "Live",
                        size = 86.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stream?.title ?: "بث مباشر",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (isHost && !hasPermissions) {
                        Button(
                            onClick = {
                                permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                        ) {
                            Text("السماح بالكاميرا والميكروفون", color = Color.White)
                        }
                    } else if (!engineConfigOk || rtcError != null) {
                        Surface(
                            color = AppColors.Warning.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = rtcError ?: "جاري التحقق من إعدادات ${if (activeEngine == "livekit") "LiveKit" else "Agora"}...",
                                color = Color(0xFFFDE68A),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "جاري الاتصال بغرفة البث (${if (activeEngine == "livekit") "LiveKit" else "Agora"})...",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Top Overlay Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CustomAvatar(
                        imageUrl = stream?.fullBroadcasterAvatar,
                        name = stream?.broadcasterName ?: "Host",
                        size = 34.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stream?.broadcasterName ?: "...",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color.Red))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "مباشر • ${stream?.viewerCount ?: 1} • ❤️ ${stream?.totalReactionsCount ?: 0}",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (isHost) {
                IconButton(
                    onClick = {
                        when {
                            lk != null -> lk.switchCamera()
                            ctrl != null -> ctrl.switchCamera()
                            else -> rtcError = "تعذر تبديل الكاميرا قبل تهيئة البث."
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .testTag("live_switch_camera_button")
                ) {
                    Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        lk?.setMuted(isMuted)
                        ctrl?.setMuted(isMuted)
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .testTag("live_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = "Mute mic",
                        tint = if (isMuted) AppColors.Error else Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            } else {
                IconButton(
                    onClick = {
                        isSpeaker = !isSpeaker
                        lk?.setSpeakerEnabled(isSpeaker)
                        ctrl?.setSpeakerEnabled(isSpeaker)
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = if (isSpeaker) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                        contentDescription = "Speaker",
                        tint = if (isSpeaker) Color.White else AppColors.Warning
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            IconButton(
                onClick = { leaveAndClose() },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isHost) AppColors.Error else Color.Black.copy(alpha = 0.55f))
                    .testTag("live_close_button")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close live", tint = Color.White)
            }
        }

        // Visible RTC Error Banner even while host camera layer is mounted
        if (rtcError != null && !showBackdrop) {
            Surface(
                color = AppColors.Error.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = rtcError.orEmpty(),
                    color = Color.White,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Gift confirmation toast
        giftBanner?.let { banner ->
            Surface(
                color = AppColors.LivePurple.copy(alpha = 0.92f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            ) {
                Text(
                    text = banner,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            LaunchedEffect(banner) {
                delay(2600)
                giftBanner = null
            }
        }

        // Bottom Live Comments + Input + Gift & Heart Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(12.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(comments, key = { it.id }) { c ->
                    Surface(
                        color = if (c.isGift) AppColors.LivePurple.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.48f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CustomAvatar(imageUrl = c.userAvatar, name = c.userName, size = 24.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${c.userName}: ",
                                color = AppColors.Primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = c.content,
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = { Text("اكتب تعليقاً في البث...", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color.White.copy(alpha = 0.14f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.1f),
                        focusedBorderColor = AppColors.Primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.weight(1f).testTag("live_comment_input")
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        val txt = commentText.trim()
                        if (txt.isNotBlank()) {
                            commentText = ""
                            scope.launch {
                                viewModel.modulesRepo.postLiveComment(streamUuid, txt)
                                comments = viewModel.modulesRepo.getLiveComments(streamUuid)
                            }
                        }
                    },
                    modifier = Modifier.clip(CircleShape).background(AppColors.Primary)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = { showGiftSheet = true },
                    modifier = Modifier.clip(CircleShape).background(AppColors.LivePurple)
                ) {
                    Icon(Icons.Filled.CardGiftcard, contentDescription = "Send gift", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        scope.launch {
                            viewModel.modulesRepo.incrementLiveHeart(streamUuid)
                            stream = stream?.let { it.copy(totalReactionsCount = it.totalReactionsCount + 1) }
                        }
                    },
                    modifier = Modifier.clip(CircleShape).background(AppColors.Error)
                ) {
                    Icon(Icons.Filled.Favorite, contentDescription = "Heart", tint = Color.White)
                }
            }
        }
    }

    if (showGiftSheet) {
        val ext = LocalInfluxColors.current
        ModalBottomSheet(
            onDismissRequest = { showGiftSheet = false },
            containerColor = ext.cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("إرسال هدية للمبدع", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        Triple("🌹 وردة", 1.0, "وردة"),
                        Triple("🔥 شعلة", 5.0, "شعلة"),
                        Triple("💎 ماسة", 20.0, "ماسة"),
                        Triple("👑 تاج", 50.0, "تاج")
                    ).forEach { (label, price, giftName) ->
                        Surface(
                            color = AppColors.Primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, AppColors.Primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                .clickable {
                                    scope.launch {
                                        when (val r = viewModel.modulesRepo.sendLiveGift(streamUuid, price, giftName)) {
                                            is RepoResult.Success -> {
                                                giftBanner = "🎁 تم إرسال $label ($currency$price)"
                                                showGiftSheet = false
                                                comments = viewModel.modulesRepo.getLiveComments(streamUuid)
                                            }
                                            is RepoResult.Error -> {
                                                giftBanner = r.message
                                                showGiftSheet = false
                                            }
                                        }
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ext.textMain)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("$currency${price.toInt()}", color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
