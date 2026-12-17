package com.influx.app.utils

import android.content.Context
import android.view.SurfaceView
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration

/**
 * Lightweight wrapper over Agora RTC SDK 4.x for Live Streaming & 1-on-1 Audio/Video Calls.
 */
class AgoraRtcController(
    context: Context,
    appId: String,
    private val isLiveBroadcast: Boolean,
    private val isBroadcaster: Boolean,
    private val isVideoEnabled: Boolean,
    private val onJoined: (Int) -> Unit = {},
    private val onRemoteUserJoined: (Int) -> Unit = {},
    private val onRemoteUserOffline: (Int) -> Unit = {},
    private val onErrorMessage: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    var engine: RtcEngine? = null
        private set

    init {
        if (appId.isNotBlank()) {
            try {
                val handler = object : IRtcEngineEventHandler() {
                    override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
                        onJoined(uid)
                    }

                    override fun onUserJoined(uid: Int, elapsed: Int) {
                        onRemoteUserJoined(uid)
                    }

                    override fun onUserOffline(uid: Int, reason: Int) {
                        onRemoteUserOffline(uid)
                    }

                    override fun onError(err: Int) {
                        onErrorMessage("خطأ Agora رقم $err")
                    }
                }
                val config = RtcEngineConfig().apply {
                    mContext = appContext
                    mAppId = appId.trim()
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
                    enableAudio()
                    if (isVideoEnabled) {
                        enableVideo()
                        setVideoEncoderConfiguration(
                            VideoEncoderConfiguration(
                                VideoEncoderConfiguration.VD_640x360,
                                VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_15,
                                VideoEncoderConfiguration.STANDARD_BITRATE,
                                VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_ADAPTIVE
                            )
                        )
                    } else {
                        disableVideo()
                    }
                }
            } catch (e: Throwable) {
                onErrorMessage(e.localizedMessage ?: "تعذر تهيئة محرك Agora")
            }
        }
    }

    fun joinChannel(channelName: String, localUid: Int) {
        val rtc = engine ?: return
        val opts = ChannelMediaOptions().apply {
            channelProfile = if (isLiveBroadcast) {
                Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
            } else {
                Constants.CHANNEL_PROFILE_COMMUNICATION
            }
            clientRoleType = if (!isLiveBroadcast || isBroadcaster) {
                Constants.CLIENT_ROLE_BROADCASTER
            } else {
                Constants.CLIENT_ROLE_AUDIENCE
            }
            autoSubscribeAudio = true
            autoSubscribeVideo = isVideoEnabled
            publishMicrophoneTrack = !isLiveBroadcast || isBroadcaster
            publishCameraTrack = (!isLiveBroadcast || isBroadcaster) && isVideoEnabled
        }
        if ((!isLiveBroadcast || isBroadcaster) && isVideoEnabled) {
            rtc.startPreview()
        }
        rtc.joinChannel(null, channelName, localUid, opts)
    }

    fun attachLocalVideo(surfaceView: SurfaceView) {
        engine?.setupLocalVideo(VideoCanvas(surfaceView, VideoCanvas.RENDER_MODE_HIDDEN, 0))
    }

    fun attachRemoteVideo(surfaceView: SurfaceView, remoteUid: Int) {
        engine?.setupRemoteVideo(VideoCanvas(surfaceView, VideoCanvas.RENDER_MODE_HIDDEN, remoteUid))
    }

    fun setMuted(muted: Boolean) {
        engine?.muteLocalAudioStream(muted)
    }

    fun setVideoMuted(muted: Boolean) {
        engine?.muteLocalVideoStream(muted)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        engine?.setEnableSpeakerphone(enabled)
    }

    fun switchCamera() {
        engine?.switchCamera()
    }

    fun destroy() {
        try {
            engine?.stopPreview()
            engine?.leaveChannel()
        } catch (_: Throwable) {
        }
        engine = null
        try {
            RtcEngine.destroy()
        } catch (_: Throwable) {
        }
    }
}
