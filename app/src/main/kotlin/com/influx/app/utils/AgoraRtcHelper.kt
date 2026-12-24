package com.influx.app.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration

/**
 * Thread-safe wrapper over Agora RTC SDK 4.x for Live Streaming & 1-on-1 Audio/Video Calls.
 *
 * Key guarantees:
 * - Validates Agora App ID format (32 hex chars) and translates common SDK errors into clear Arabic messages.
 * - Attaches local VideoCanvas (TextureView or SurfaceView) BEFORE starting camera preview to avoid black screens.
 * - Manages Android AudioManager mode (MODE_IN_COMMUNICATION) and audio focus for reliable two-way audio.
 * - Applies default speaker routing before joinChannel and re-applies speaker/mute state after joining.
 * - Dispatches all callbacks on the Android main thread for safe Jetpack Compose state updates.
 */
class AgoraRtcController(
    context: Context,
    appId: String,
    private val isLiveBroadcast: Boolean,
    private val isBroadcaster: Boolean,
    private val isVideoEnabled: Boolean,
    initialSpeakerEnabled: Boolean = isLiveBroadcast || isVideoEnabled,
    private val onJoined: (Int) -> Unit = {},
    private val onRemoteUserJoined: (Int) -> Unit = {},
    private val onRemoteUserOffline: (Int) -> Unit = {},
    private val onRemoteVideoActive: (Int, Boolean) -> Unit = { _, _ -> },
    private val onLocalVideoReady: (Boolean) -> Unit = {},
    private val onErrorMessage: (String) -> Unit = {}
) {
    companion object {
        private val APP_ID_REGEX = Regex("^[0-9a-fA-F]{32}$")
        private val ENGINE_LOCK = Any()

        fun isValidAppId(appId: String): Boolean = APP_ID_REGEX.matches(appId.trim())

        fun sanitizeChannelName(raw: String): String {
            val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_!\\-]"), "_")
            return cleaned.take(64).ifBlank { "abotalal_room" }
        }

        fun explainError(err: Int): String = when (err) {
            Constants.ERR_INVALID_APP_ID, 101 ->
                "معرّف Agora App ID غير صالح (يجب أن يكون 32 حرفاً hex من لوحة Agora وليس مفتاح LiveKit)."
            Constants.ERR_INVALID_TOKEN, 109, 110 ->
                "مشروع Agora يتطلب Token مؤقت أو App Certificate مفعّل. عطّل App Certificate أو أضف Token من السيرفر."
            Constants.ERR_JOIN_CHANNEL_REJECTED, 17 ->
                "تعذر الانضمام إلى القناة حالياً، يرجى المحاولة مجدداً."
            102 ->
                "اسم قناة البث أو المكالمة غير صالح."
            1005, 1009, 1010 ->
                "تعذر تهيئة جهاز الصوت/الميكروفون. تحقق من عدم استخدامه في تطبيق آخر."
            1501, 1502, 1503 ->
                "تعذر تشغيل الكاميرا. تحقق من صلاحيات الكاميرا وإغلاق التطبيقات الأخرى التي تستخدمها."
            else -> "خطأ في الاتصال بالصوت والفيديو (Agora #$err)"
        }
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioConfigured = false

    @Volatile
    private var destroyed = false
    @Volatile
    private var isJoined = false
    @Volatile
    private var previewStarted = false
    @Volatile
    private var localViewAttached = false
    @Volatile
    private var desiredMuted = false
    @Volatile
    private var desiredVideoMuted = false
    @Volatile
    private var desiredSpeaker = initialSpeakerEnabled

    var engine: RtcEngine? = null
        private set

    init {
        val trimmedId = appId.trim()
        if (trimmedId.isBlank()) {
            postError("لم يتم إعداد Agora App ID بعد من لوحة تحكم المسؤول.")
        } else if (!isValidAppId(trimmedId)) {
            postError(
                "قيمة Agora App ID غير صحيحة (طولها ${trimmedId.length} حرفاً بدلاً من 32 حرفاً hex). " +
                    "تأكد من إدخال Agora App ID من لوحة Agora Console وليس مفتاح LiveKit API Key."
            )
        } else {
            synchronized(ENGINE_LOCK) {
                try {
                    configureAudioFocusAndMode()
                    val handler = object : IRtcEngineEventHandler() {
                        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
                            isJoined = true
                            try {
                                engine?.setEnableSpeakerphone(desiredSpeaker)
                                if (!isLiveBroadcast || isBroadcaster) {
                                    engine?.enableLocalAudio(true)
                                    engine?.muteLocalAudioStream(desiredMuted)
                                    if (isVideoEnabled) {
                                        engine?.enableLocalVideo(true)
                                        engine?.muteLocalVideoStream(desiredVideoMuted)
                                    }
                                }
                            } catch (_: Throwable) {
                            }
                            mainHandler.post { if (!destroyed) onJoined(uid) }
                        }

                        override fun onUserJoined(uid: Int, elapsed: Int) {
                            mainHandler.post { if (!destroyed) onRemoteUserJoined(uid) }
                        }

                        override fun onUserOffline(uid: Int, reason: Int) {
                            mainHandler.post {
                                if (!destroyed) {
                                    onRemoteVideoActive(uid, false)
                                    onRemoteUserOffline(uid)
                                }
                            }
                        }

                        override fun onLocalVideoStateChanged(
                            source: Constants.VideoSourceType?,
                            state: Int,
                            error: Int
                        ) {
                            mainHandler.post {
                                if (destroyed) return@post
                                when (state) {
                                    Constants.LOCAL_VIDEO_STREAM_STATE_CAPTURING,
                                    Constants.LOCAL_VIDEO_STREAM_STATE_ENCODING -> onLocalVideoReady(true)
                                    Constants.LOCAL_VIDEO_STREAM_STATE_FAILED -> {
                                        onLocalVideoReady(false)
                                        if (error != 0) onErrorMessage(explainError(error))
                                    }
                                }
                            }
                        }

                        override fun onRemoteVideoStateChanged(
                            uid: Int,
                            state: Int,
                            reason: Int,
                            elapsed: Int
                        ) {
                            mainHandler.post {
                                if (destroyed) return@post
                                val active = state == Constants.REMOTE_VIDEO_STATE_DECODING ||
                                    state == Constants.REMOTE_VIDEO_STATE_STARTING
                                onRemoteVideoActive(uid, active)
                            }
                        }

                        override fun onConnectionStateChanged(state: Int, reason: Int) {
                            if (state == Constants.CONNECTION_STATE_FAILED) {
                                postError(
                                    when (reason) {
                                        Constants.CONNECTION_CHANGED_INVALID_APP_ID -> explainError(101)
                                        Constants.CONNECTION_CHANGED_INVALID_TOKEN,
                                        Constants.CONNECTION_CHANGED_TOKEN_EXPIRED -> explainError(109)
                                        else -> "فشل الاتصال بغرفة الصوت/الفيديو (السبب #$reason)"
                                    }
                                )
                            }
                        }

                        override fun onError(err: Int) {
                            if (err == 0 || err == Constants.WARN_INVALID_VIEW) return
                            postError(explainError(err))
                        }
                    }

                    val config = RtcEngineConfig().apply {
                        mContext = appContext
                        mAppId = trimmedId
                        mEventHandler = handler
                    }

                    engine = RtcEngine.create(config)?.apply {
                        if (isLiveBroadcast) {
                            setChannelProfile(Constants.CHANNEL_PROFILE_LIVE_BROADCASTING)
                            setClientRole(
                                if (isBroadcaster) Constants.CLIENT_ROLE_BROADCASTER
                                else Constants.CLIENT_ROLE_AUDIENCE
                            )
                        } else {
                            setChannelProfile(Constants.CHANNEL_PROFILE_COMMUNICATION)
                        }

                        setAudioProfile(
                            Constants.AUDIO_PROFILE_DEFAULT,
                            if (isLiveBroadcast) Constants.AUDIO_SCENARIO_GAME_STREAMING
                            else Constants.AUDIO_SCENARIO_DEFAULT
                        )
                        enableAudio()
                        if (!isLiveBroadcast || isBroadcaster) {
                            enableLocalAudio(true)
                            adjustRecordingSignalVolume(100)
                        }
                        adjustPlaybackSignalVolume(100)
                        setDefaultAudioRoutetoSpeakerphone(desiredSpeaker)

                        if (isVideoEnabled) {
                            enableVideo()
                            if (!isLiveBroadcast || isBroadcaster) {
                                enableLocalVideo(true)
                            }
                            setVideoEncoderConfiguration(
                                VideoEncoderConfiguration(
                                    VideoEncoderConfiguration.VD_640x360,
                                    VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_24,
                                    VideoEncoderConfiguration.STANDARD_BITRATE,
                                    VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_ADAPTIVE
                                )
                            )
                        } else {
                            disableVideo()
                        }
                    }
                } catch (e: Throwable) {
                    postError(e.localizedMessage ?: "تعذر تهيئة محرك الصوت والفيديو (Agora)")
                }
            }
        }
    }

    private fun configureAudioFocusAndMode() {
        val am = audioManager ?: return
        try {
            previousAudioMode = am.mode
            if (!isLiveBroadcast || isBroadcaster) {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(
                        if (!isLiveBroadcast || isBroadcaster) AudioAttributes.USAGE_VOICE_COMMUNICATION
                        else AudioAttributes.USAGE_MEDIA
                    )
                    .setContentType(
                        if (!isLiveBroadcast || isBroadcaster) AudioAttributes.CONTENT_TYPE_SPEECH
                        else AudioAttributes.CONTENT_TYPE_MOVIE
                    )
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    if (!isLiveBroadcast || isBroadcaster) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
            audioConfigured = true
        } catch (_: Throwable) {
        }
    }

    private fun releaseAudioFocusAndMode() {
        if (!audioConfigured) return
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
            am.mode = previousAudioMode
            audioConfigured = false
        } catch (_: Throwable) {
        }
    }

    private fun postError(message: String) {
        mainHandler.post {
            if (!destroyed) onErrorMessage(message)
        }
    }

    fun joinChannel(channelName: String, localUid: Int) {
        val rtc = engine ?: return
        if (destroyed) return
        val canPublish = !isLiveBroadcast || isBroadcaster
        val safeChannel = sanitizeChannelName(channelName)
        val opts = ChannelMediaOptions().apply {
            channelProfile = if (isLiveBroadcast) {
                Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
            } else {
                Constants.CHANNEL_PROFILE_COMMUNICATION
            }
            clientRoleType = if (canPublish) {
                Constants.CLIENT_ROLE_BROADCASTER
            } else {
                Constants.CLIENT_ROLE_AUDIENCE
            }
            autoSubscribeAudio = true
            autoSubscribeVideo = isVideoEnabled
            publishMicrophoneTrack = canPublish
            publishCameraTrack = canPublish && isVideoEnabled
        }
        try {
            val code = rtc.joinChannel(null, safeChannel, localUid.coerceAtLeast(1), opts)
            if (code != 0) {
                postError(explainError(code))
            }
        } catch (e: Throwable) {
            postError(e.localizedMessage ?: "تعذر الانضمام إلى الغرفة")
        }
    }

    fun attachLocalVideo(view: View) {
        val rtc = engine ?: return
        if (destroyed || !isVideoEnabled) return
        try {
            val canvas = VideoCanvas(
                view,
                VideoCanvas.RENDER_MODE_HIDDEN,
                0
            )
            rtc.setupLocalVideo(canvas)
            localViewAttached = true
            if ((!isLiveBroadcast || isBroadcaster) && !desiredVideoMuted && !previewStarted) {
                rtc.enableLocalVideo(true)
                rtc.muteLocalVideoStream(false)
                val started = rtc.startPreview()
                if (started == 0) {
                    previewStarted = true
                } else {
                    postError(explainError(started))
                }
            }
        } catch (e: Throwable) {
            postError(e.localizedMessage ?: "تعذر عرض الكاميرا المحلية")
        }
    }

    fun attachRemoteVideo(view: View, remoteUid: Int) {
        val rtc = engine ?: return
        if (destroyed || remoteUid <= 0) return
        try {
            rtc.setupRemoteVideo(VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, remoteUid))
        } catch (e: Throwable) {
            postError(e.localizedMessage ?: "تعذر عرض فيديو الطرف الآخر")
        }
    }

    fun setMuted(muted: Boolean) {
        desiredMuted = muted
        engine?.let { rtc ->
            rtc.enableLocalAudio(!muted || true)
            rtc.muteLocalAudioStream(muted)
        }
    }

    fun setVideoMuted(muted: Boolean) {
        desiredVideoMuted = muted
        val rtc = engine ?: return
        rtc.muteLocalVideoStream(muted)
        if (!muted && isVideoEnabled && (!isLiveBroadcast || isBroadcaster) && localViewAttached) {
            rtc.enableLocalVideo(true)
            if (rtc.startPreview() == 0) previewStarted = true
        }
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        desiredSpeaker = enabled
        engine?.let { rtc ->
            rtc.setDefaultAudioRoutetoSpeakerphone(enabled)
            if (isJoined) {
                rtc.setEnableSpeakerphone(enabled)
            }
        }
    }

    fun switchCamera() {
        val rtc = engine ?: run {
            postError("الكاميرا غير جاهزة للتبديل — تأكد من صحة Agora App ID وصلاحية الكاميرا.")
            return
        }
        if (isLiveBroadcast && !isBroadcaster) return
        try {
            val code = rtc.switchCamera()
            if (code != 0) {
                postError("تعذر تبديل الكاميرا (خطأ #$code)")
            }
        } catch (e: Throwable) {
            postError(e.localizedMessage ?: "تعذر تبديل الكاميرا")
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        synchronized(ENGINE_LOCK) {
            val rtc = engine
            engine = null
            if (rtc != null) {
                try {
                    if (previewStarted) rtc.stopPreview()
                } catch (_: Throwable) {
                }
                try {
                    rtc.leaveChannel()
                } catch (_: Throwable) {
                }
                try {
                    RtcEngine.destroy()
                } catch (_: Throwable) {
                }
            }
            previewStarted = false
            localViewAttached = false
            isJoined = false
            releaseAudioFocusAndMode()
        }
    }
}
