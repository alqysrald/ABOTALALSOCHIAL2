package com.influx.app.ui.screens.chat

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.influx.app.R
import com.influx.app.data.models.IncomingCallModel
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.utils.AgoraRtcController
import com.influx.app.utils.LiveKitRtcController
import io.livekit.android.renderer.TextureViewRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun CallScreen(
    callId: Int,
    channelName: String,
    peerName: String,
    callType: String, // audio or video
    isIncoming: Boolean,
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser by viewModel.currentUser.collectAsState()
    val appControl by viewModel.appControl.collectAsState()
    val activeEngine = appControl?.resolvedActiveEngine() ?: "livekit"
    val agoraAppId = appControl?.agoraAppId.orEmpty()
    val isAgoraValid = remember(agoraAppId) { AgoraRtcController.isValidAppId(agoraAppId) }
    val livekitUrl = appControl?.livekitUrl.orEmpty()
    val isLivekitValid = remember(livekitUrl) { LiveKitRtcController.isValidUrl(livekitUrl) }
    val isVideo = callType == "video"

    var callStatus by remember { mutableStateOf(if (isIncoming) "accepted" else "ringing") }
    var secondsElapsed by remember { mutableIntStateOf(0) }
    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(isVideo) }
    var isVideoDisabled by remember { mutableStateOf(!isVideo) }
    var remoteUid by remember { mutableIntStateOf(0) }
    var remoteConnected by remember { mutableStateOf(false) }
    var remoteVideoActive by remember { mutableStateOf(false) }
    var localVideoReady by remember { mutableStateOf(false) }
    var rtcError by remember { mutableStateOf<String?>(null) }
    var rtcController by remember { mutableStateOf<AgoraRtcController?>(null) }
    var livekitController by remember { mutableStateOf<LiveKitRtcController?>(null) }
    var activeKey by remember { mutableStateOf("") }

    val requiredPerms = remember(isVideo) {
        if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)
    }

    var hasPermissions by remember {
        mutableStateOf(
            requiredPerms.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermissions = result.values.all { it }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAppSettings()
        if (!hasPermissions) {
            permLauncher.launch(requiredPerms)
        }
    }

    // Play outgoing ringback tone while waiting for answer
    DisposableEffect(callStatus) {
        var player: MediaPlayer? = null
        if (callStatus == "ringing" && !isIncoming) {
            runCatching {
                player = MediaPlayer.create(context, R.raw.outgoing_call_ring)?.apply {
                    isLooping = true
                    start()
                }
            }
        }
        onDispose {
            runCatching {
                player?.stop()
                player?.release()
            }
        }
    }

    // Poll call status & update timer
    LaunchedEffect(callId) {
        if (isIncoming && callId > 0) {
            viewModel.modulesRepo.updateCallStatus(callId, "accepted")
        }
        while (isActive) {
            if (callId > 0) {
                val remoteStatus = viewModel.modulesRepo.getCallStatus(callId)
                if (remoteStatus == "rejected" || remoteStatus == "ended") {
                    callStatus = remoteStatus
                    delay(700)
                    rtcController?.destroy()
                    rtcController = null
                    livekitController?.destroy()
                    livekitController = null
                    onBack()
                    break
                } else if (remoteStatus == "accepted") {
                    callStatus = "accepted"
                }
            }
            if (callStatus == "accepted" || remoteUid != 0 || remoteConnected) {
                secondsElapsed += 1
            }
            delay(1000)
        }
    }

    LaunchedEffect(hasPermissions, activeEngine, agoraAppId, livekitUrl, channelName, currentUser?.id) {
        if (!hasPermissions) return@LaunchedEffect
        val me = currentUser ?: return@LaunchedEffect
        val desiredKey = "$activeEngine|$channelName|$agoraAppId|$livekitUrl"
        if ((rtcController != null || livekitController != null) && activeKey == desiredKey) return@LaunchedEffect

        rtcController?.destroy()
        rtcController = null
        livekitController?.destroy()
        livekitController = null
        activeKey = ""
        rtcError = null
        remoteUid = 0
        remoteConnected = false
        remoteVideoActive = false
        localVideoReady = false

        when (activeEngine) {
            "none" -> {
                rtcError = "جميع محركات المكالمات معطلة حالياً. فعّل LiveKit أو Agora من لوحة المسؤول."
            }
            "livekit" -> {
                if (!isLivekitValid) {
                    rtcError = "رابط LiveKit WebSocket URL غير صالح. يرجى تحديثه في لوحة المسؤول ← Agora و LiveKit."
                    return@LaunchedEffect
                }
                val tokenRes = viewModel.repo.fetchLiveKitToken(
                    roomName = channelName,
                    identity = "u_${me.id}",
                    participantName = me.name.ifBlank { "مستخدم" },
                    isPublisher = true
                )
                when (tokenRes) {
                    is RepoResult.Error -> rtcError = tokenRes.message
                    is RepoResult.Success -> {
                        val (token, overrideUrl) = tokenRes.data
                        val lk = LiveKitRtcController(
                            context = context,
                            serverUrl = overrideUrl?.takeIf { it.isNotBlank() } ?: livekitUrl,
                            isBroadcaster = true,
                            isVideoEnabled = isVideo,
                            initialSpeakerEnabled = isSpeaker,
                            onRemoteJoined = {
                                remoteConnected = true
                                callStatus = "accepted"
                            },
                            onRemoteLeft = {
                                remoteConnected = false
                                remoteVideoActive = false
                            },
                            onRemoteVideoActive = { active ->
                                remoteVideoActive = active
                                if (active) remoteConnected = true
                            },
                            onLocalVideoReady = { ready -> localVideoReady = ready },
                            onErrorMessage = { msg -> rtcError = msg }
                        )
                        livekitController = lk
                        activeKey = desiredKey
                        lk.connect(token = token, overrideUrl = overrideUrl)
                    }
                }
            }
            else -> { // "agora"
                if (!isAgoraValid) {
                    rtcError = if (agoraAppId.isBlank()) {
                        "محرك Agora مفعّل، يرجى إضافة Agora App ID (32 حرفاً hex) من لوحة المسؤول."
                    } else {
                        "قيمة Agora App ID غير صحيحة (طولها ${agoraAppId.trim().length} حرفاً بدلاً من 32 حرفاً hex)."
                    }
                    return@LaunchedEffect
                }
                val ctrl = AgoraRtcController(
                    context = context,
                    appId = agoraAppId,
                    isLiveBroadcast = false,
                    isBroadcaster = true,
                    isVideoEnabled = isVideo,
                    initialSpeakerEnabled = isSpeaker,
                    onRemoteUserJoined = { uid ->
                        remoteUid = uid
                        remoteConnected = true
                        callStatus = "accepted"
                    },
                    onRemoteUserOffline = { uid ->
                        if (remoteUid == uid) {
                            remoteUid = 0
                            remoteConnected = false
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
                ctrl.setSpeakerEnabled(isSpeaker)
                ctrl.joinChannel(channelName, me.id.coerceAtLeast(1))
                rtcController = ctrl
                activeKey = desiredKey
            }
        }
    }

    fun hangup() {
        rtcController?.destroy()
        rtcController = null
        livekitController?.destroy()
        livekitController = null
        if (callId > 0) {
            scope.launch {
                viewModel.modulesRepo.updateCallStatus(callId, "ended", secondsElapsed)
            }
        }
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            rtcController?.destroy()
            rtcController = null
            livekitController?.destroy()
            livekitController = null
        }
    }

    BackHandler { hangup() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF020617))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val ctrl = rtcController
        val lk = livekitController

        if (isVideo && activeEngine == "livekit" && lk != null) {
            if (remoteVideoActive || remoteConnected) {
                key("lk_remote_$activeKey") {
                    AndroidView(
                        factory = { ctx -> TextureViewRenderer(ctx).also { tv -> lk.attachRemoteVideo(tv) } },
                        update = { tv -> lk.attachRemoteVideo(tv) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (!isVideoDisabled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(width = 114.dp, height = 160.dp)
                        .border(2.dp, AppColors.Primary, RoundedCornerShape(14.dp))
                ) {
                    AndroidView(
                        factory = { ctx -> TextureViewRenderer(ctx).also { tv -> lk.attachLocalVideo(tv) } },
                        update = { tv -> if (!localVideoReady) lk.attachLocalVideo(tv) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else if (isVideo && ctrl != null) {
            if (remoteUid != 0) {
                key("remote_$remoteUid") {
                    AndroidView(
                        factory = { ctx -> TextureView(ctx).also { tv -> ctrl.attachRemoteVideo(tv, remoteUid) } },
                        update = { tv -> ctrl.attachRemoteVideo(tv, remoteUid) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (!isVideoDisabled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(width = 114.dp, height = 160.dp)
                        .border(2.dp, AppColors.Primary, RoundedCornerShape(14.dp))
                ) {
                    AndroidView(
                        factory = { ctx -> TextureView(ctx).also { tv -> ctrl.attachLocalVideo(tv) } },
                        update = { tv -> if (!localVideoReady) ctrl.attachLocalVideo(tv) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Caller Info Center Overlay (shown on audio calls or before remote video starts decoding)
        if (!isVideo || !remoteVideoActive) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CustomAvatar(imageUrl = null, name = peerName, size = 104.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Text(peerName, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                val engineBadge = when (activeEngine) {
                    "livekit" -> "LiveKit Cloud"
                    "agora" -> "Agora RTC"
                    else -> "معطل"
                }
                Text(engineBadge, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                val statusLabel = when {
                    !hasPermissions -> "يرجى السماح بصلاحية الميكروفون والكاميرا"
                    rtcError != null -> "تعذر الاتصال"
                    callStatus == "accepted" || remoteUid != 0 || remoteConnected ->
                        String.format("%02d:%02d", secondsElapsed / 60, secondsElapsed % 60)
                    else -> "جاري الاتصال..."
                }
                Text(statusLabel, color = AppColors.Primary, fontSize = 15.sp, fontWeight = FontWeight.Medium)

                if (!hasPermissions) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { permLauncher.launch(requiredPerms) },
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                    ) {
                        Text("منح الصلاحيات", color = Color.White)
                    }
                }

                if (rtcError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = AppColors.Error.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = rtcError.orEmpty(),
                            color = Color(0xFFFECACA),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        } else if (rtcError != null) {
            Surface(
                color = AppColors.Error.copy(alpha = 0.88f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
            ) {
                Text(
                    text = rtcError.orEmpty(),
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Call Controls Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp, start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallControlButton(
                icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                label = if (isMuted) "كتم" else "الميكروفون",
                bg = if (isMuted) AppColors.Warning else Color.White.copy(alpha = 0.16f)
            ) {
                isMuted = !isMuted
                lk?.setMuted(isMuted)
                ctrl?.setMuted(isMuted)
            }

            CallControlButton(
                icon = if (isSpeaker) Icons.Filled.VolumeUp else Icons.Filled.VolumeDown,
                label = "السماعة",
                bg = if (isSpeaker) AppColors.Primary else Color.White.copy(alpha = 0.16f)
            ) {
                isSpeaker = !isSpeaker
                lk?.setSpeakerEnabled(isSpeaker)
                ctrl?.setSpeakerEnabled(isSpeaker)
            }

            if (isVideo) {
                CallControlButton(
                    icon = if (isVideoDisabled) Icons.Filled.VideocamOff else Icons.Filled.Videocam,
                    label = "الكاميرا",
                    bg = if (isVideoDisabled) AppColors.Warning else Color.White.copy(alpha = 0.16f)
                ) {
                    isVideoDisabled = !isVideoDisabled
                    lk?.setVideoMuted(isVideoDisabled)
                    ctrl?.setVideoMuted(isVideoDisabled)
                }

                CallControlButton(
                    icon = Icons.Filled.Cameraswitch,
                    label = "تبديل",
                    bg = Color.White.copy(alpha = 0.16f)
                ) {
                    when {
                        lk != null -> lk.switchCamera()
                        ctrl != null -> ctrl.switchCamera()
                        else -> rtcError = "الكاميرا غير جاهزة — تحقق من إعدادات ${if (activeEngine == "livekit") "LiveKit" else "Agora"} وصلاحية الكاميرا."
                    }
                }
            }

            CallControlButton(
                icon = Icons.Filled.CallEnd,
                label = "إنهاء",
                bg = AppColors.Error,
                modifier = Modifier.testTag("call_hangup_button")
            ) {
                hangup()
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(bg)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
    }
}

@Composable
fun IncomingCallDialog(
    call: IncomingCallModel,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(call.id) {
        var player: MediaPlayer? = null
        runCatching {
            player = MediaPlayer.create(context, R.raw.rington)?.apply {
                isLooping = true
                start()
            }
        }
        onDispose {
            runCatching {
                player?.stop()
                player?.release()
            }
        }
    }

    AlertDialog(
        onDismissRequest = {},
        containerColor = Color(0xFF0F172A),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                CustomAvatar(imageUrl = call.callerAvatar, name = call.callerName, size = 72.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(call.callerName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text(
                    text = if (call.callType == "video") "مكالمة فيديو واردة..." else "مكالمة صوتية واردة...",
                    color = AppColors.Primary,
                    fontSize = 13.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Success),
                modifier = Modifier.testTag("accept_incoming_call")
            ) {
                Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("رد", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Button(
                onClick = onReject,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error),
                modifier = Modifier.testTag("reject_incoming_call")
            ) {
                Icon(Icons.Filled.CallEnd, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("رفض", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    )
}
