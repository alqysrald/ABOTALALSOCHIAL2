package com.influx.app.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.RemoteVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoTrack
import io.livekit.android.room.track.CameraPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Dedicated LiveKit Cloud WebRTC controller for voice calls, video calls, and live streaming.
 * Completely independent from Agora RTC — never reads or requires Agora App ID.
 */
class LiveKitRtcController(
    context: Context,
    private val serverUrl: String,
    private val isBroadcaster: Boolean,
    private val isVideoEnabled: Boolean,
    initialSpeakerEnabled: Boolean = true,
    private val onConnected: (() -> Unit)? = null,
    private val onRemoteJoined: ((identity: String) -> Unit)? = null,
    private val onRemoteLeft: ((identity: String) -> Unit)? = null,
    private val onRemoteVideoActive: ((active: Boolean) -> Unit)? = null,
    private val onLocalVideoReady: ((ready: Boolean) -> Unit)? = null,
    private val onErrorMessage: ((message: String) -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioConfigured = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var eventsJob: Job? = null
    private var room: Room? = null

    private var desiredSpeaker = initialSpeakerEnabled
    private var desiredMuted = false
    private var desiredVideoMuted = !isVideoEnabled

    private var localRenderer: TextureViewRenderer? = null
    private var remoteRenderer: TextureViewRenderer? = null
    private var localTrack: LocalVideoTrack? = null
    private var remoteTrack: RemoteVideoTrack? = null
    private var cameraPosition: CameraPosition = CameraPosition.FRONT
    @Volatile
    private var destroyed = false

    private fun postMain(block: () -> Unit) {
        if (destroyed) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { if (!destroyed) block() }
        }
    }

    private fun configureAudioRouting() {
        val am = audioManager ?: return
        if (!audioConfigured) {
            previousAudioMode = am.mode
            audioConfigured = true
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = desiredSpeaker
        }
    }

    private fun restoreAudioRouting() {
        val am = audioManager ?: return
        if (!audioConfigured) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
            am.mode = previousAudioMode
        }
        audioConfigured = false
    }

    fun connect(token: String, overrideUrl: String? = null) {
        if (destroyed) return
        val wsUrl = overrideUrl?.takeIf { it.isNotBlank() } ?: serverUrl.trim()
        if (wsUrl.isBlank() || token.isBlank()) {
            postMain {
                onErrorMessage?.invoke("تعذر الاتصال بخادم LiveKit: الرابط أو التوكن فارغ.")
            }
            return
        }

        configureAudioRouting()

        scope.launch {
            try {
                val r = LiveKit.create(appContext)
                room = r

                localRenderer?.let { safeInitRenderer(r, it) }
                remoteRenderer?.let { safeInitRenderer(r, it) }

                eventsJob?.cancel()
                eventsJob = scope.launch {
                    r.events.collect { event ->
                        when (event) {
                            is RoomEvent.Connected -> {
                                postMain { onConnected?.invoke() }
                            }
                            is RoomEvent.ParticipantConnected -> {
                                postMain { onRemoteJoined?.invoke(event.participant.identity?.value.orEmpty()) }
                            }
                            is RoomEvent.ParticipantDisconnected -> {
                                val id = event.participant.identity?.value.orEmpty()
                                postMain { onRemoteLeft?.invoke(id) }
                            }
                            is RoomEvent.TrackSubscribed -> {
                                val track = event.track
                                if (track is RemoteVideoTrack) {
                                    remoteTrack = track
                                    remoteRenderer?.let { renderer ->
                                        runCatching { track.addRenderer(renderer) }
                                    }
                                    postMain {
                                        onRemoteJoined?.invoke(event.participant.identity?.value.orEmpty())
                                        onRemoteVideoActive?.invoke(true)
                                    }
                                }
                            }
                            is RoomEvent.TrackUnsubscribed -> {
                                val track = event.track
                                if (track is RemoteVideoTrack && track == remoteTrack) {
                                    remoteRenderer?.let { rView -> runCatching { track.removeRenderer(rView) } }
                                    remoteTrack = null
                                    postMain { onRemoteVideoActive?.invoke(false) }
                                }
                            }
                            is RoomEvent.Disconnected -> {
                                val reason = event.error?.localizedMessage
                                if (!reason.isNullOrBlank() && !destroyed) {
                                    postMain { onErrorMessage?.invoke("انقطع الاتصال بخادم LiveKit: $reason") }
                                }
                            }
                            is RoomEvent.FailedToConnect -> {
                                val msg = event.error.localizedMessage ?: "تعذر الاتصال بالغرفة"
                                postMain { onErrorMessage?.invoke("فشل الاتصال بـ LiveKit: $msg") }
                            }
                            else -> Unit
                        }
                    }
                }

                r.connect(url = wsUrl, token = token)
                postMain { onConnected?.invoke() }

                if (isBroadcaster) {
                    r.localParticipant.setMicrophoneEnabled(!desiredMuted)
                    if (isVideoEnabled && !desiredVideoMuted) {
                        r.localParticipant.setCameraEnabled(true)
                        bindLocalTrack(r)
                    }
                }
            } catch (e: Exception) {
                postMain {
                    onErrorMessage?.invoke(
                        "فشل الاتصال بخادم LiveKit: ${e.localizedMessage ?: "تحقق من الرابط والتوكن"}"
                    )
                }
            }
        }
    }

    private fun bindLocalTrack(r: Room) {
        val pub = r.localParticipant.getTrackPublication(Track.Source.CAMERA)
        val track = pub?.track as? LocalVideoTrack ?: return
        localTrack = track
        localRenderer?.let { renderer ->
            runCatching { track.addRenderer(renderer) }
        }
        postMain { onLocalVideoReady?.invoke(true) }
    }

    private fun safeInitRenderer(r: Room, renderer: TextureViewRenderer) {
        runCatching {
            if (renderer.tag != "lk_initialized") {
                r.initVideoRenderer(renderer)
                renderer.tag = "lk_initialized"
            }
        }
    }

    fun attachLocalVideo(renderer: TextureViewRenderer) {
        localRenderer = renderer
        val r = room ?: return
        safeInitRenderer(r, renderer)
        val track = localTrack ?: (r.localParticipant.getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack)
        if (track != null) {
            localTrack = track
            runCatching { track.addRenderer(renderer) }
            postMain { onLocalVideoReady?.invoke(true) }
        }
    }

    fun attachRemoteVideo(renderer: TextureViewRenderer) {
        remoteRenderer = renderer
        val r = room ?: return
        safeInitRenderer(r, renderer)
        remoteTrack?.let { track ->
            runCatching { track.addRenderer(renderer) }
        } ?: run {
            // Try finding any already-subscribed remote video track
            r.remoteParticipants.values.forEach { p ->
                p.videoTrackPublications.forEach { (_, t) ->
                    if (t is VideoTrack && t is RemoteVideoTrack) {
                        remoteTrack = t
                        runCatching { t.addRenderer(renderer) }
                        postMain { onRemoteVideoActive?.invoke(true) }
                        return
                    }
                }
            }
        }
    }

    fun setMuted(muted: Boolean) {
        desiredMuted = muted
        val r = room ?: return
        if (!isBroadcaster) return
        scope.launch {
            runCatching { r.localParticipant.setMicrophoneEnabled(!muted) }
        }
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        desiredSpeaker = enabled
        val am = audioManager ?: return
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = enabled
        }
    }

    fun setVideoMuted(muted: Boolean) {
        desiredVideoMuted = muted
        val r = room ?: return
        if (!isBroadcaster) return
        scope.launch {
            runCatching {
                r.localParticipant.setCameraEnabled(!muted)
                if (!muted) bindLocalTrack(r)
                else postMain { onLocalVideoReady?.invoke(false) }
            }
        }
    }

    fun switchCamera() {
        val track = localTrack
            ?: (room?.localParticipant?.getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack)
        if (track == null) {
            postMain { onErrorMessage?.invoke("الكاميرا غير جاهزة للتبديل بعد.") }
            return
        }
        val target = if (cameraPosition == CameraPosition.FRONT) CameraPosition.BACK else CameraPosition.FRONT
        cameraPosition = target
        runCatching {
            track.switchCamera(position = target)
        }.onFailure { e ->
            postMain { onErrorMessage?.invoke("تعذر تبديل الكاميرا: ${e.localizedMessage ?: ""}") }
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        eventsJob?.cancel()
        eventsJob = null
        runCatching {
            localRenderer?.let { r -> localTrack?.removeRenderer(r) }
            remoteRenderer?.let { r -> remoteTrack?.removeRenderer(r) }
        }
        localTrack = null
        remoteTrack = null
        localRenderer = null
        remoteRenderer = null
        runCatching {
            room?.disconnect()
            room?.release()
        }
        room = null
        restoreAudioRouting()
        scope.cancel()
    }

    companion object {
        fun isValidUrl(url: String): Boolean {
            val clean = url.trim()
            return (clean.startsWith("wss://", ignoreCase = true) || clean.startsWith("ws://", ignoreCase = true)) &&
                clean.length > 8
        }
    }
}
