package com.example.streaming

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import com.example.data.StreamQualityPreset
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/**
 * Real WebRTC peer engine supporting Android MediaProjection screen sharing (sharer)
 * and live remote video track rendering (viewer). Uses free-tier public STUN only;
 * no private TURN secrets or credentials are embedded in the client.
 */
class WebRtcEngine(context: Context) {
    private val appContext = context.applicationContext
    private val eglBase: EglBase = EglBase.create()
    val eglBaseContext: EglBase.Context get() = eglBase.eglBaseContext

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        return PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
            .also { factory = it }
    }

    private fun createPeerConnection(
        onIceCandidate: (IceCandidate) -> Unit,
        onConnectionStateChanged: (PeerConnection.PeerConnectionState) -> Unit,
        onRemoteVideoTrack: ((VideoTrack) -> Unit)? = null
    ): PeerConnection? {
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        return ensureFactory().createPeerConnection(
            config,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate?) {
                    candidate?.let(onIceCandidate)
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    newState?.let(onConnectionStateChanged)
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        onRemoteVideoTrack?.invoke(track)
                    }
                }

                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(channel: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
            }
        )
    }

    fun startSharing(
        projectionPermissionData: Intent,
        qualityPreset: StreamQualityPreset,
        onOfferCreated: (String) -> Unit,
        onIceCandidate: (IceCandidate) -> Unit,
        onConnectionStateChanged: (PeerConnection.PeerConnectionState) -> Unit,
        onProjectionStopped: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopSession()
        try {
            val pcFactory = ensureFactory()
            val pc = createPeerConnection(
                onIceCandidate = onIceCandidate,
                onConnectionStateChanged = onConnectionStateChanged
            ) ?: run {
                onError("Unable to initialize WebRTC peer connection.")
                return
            }
            peerConnection = pc

            val projectionCallback = object : MediaProjection.Callback() {
                override fun onStop() {
                    onProjectionStopped()
                }
            }
            val capturer = ScreenCapturerAndroid(projectionPermissionData, projectionCallback)
            videoCapturer = capturer

            val helper = SurfaceTextureHelper.create("ArmScreenCaptureThread", eglBase.eglBaseContext)
            surfaceTextureHelper = helper

            val source = pcFactory.createVideoSource(capturer.isScreencast)
            videoSource = source
            capturer.initialize(helper, appContext, source.capturerObserver)

            val (width, height, fps) = when (qualityPreset) {
                StreamQualityPreset.AUTO -> Triple(720, 1280, 24)
                StreamQualityPreset.HD_720 -> Triple(720, 1280, 30)
                StreamQualityPreset.FHD_1080 -> Triple(1080, 1920, 30)
            }
            capturer.startCapture(width, height, fps)

            val track = pcFactory.createVideoTrack("arm_screen_video", source)
            localVideoTrack = track
            pc.addTrack(track, listOf("arm_screen_stream"))

            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
            }
            pc.createOffer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        val offer = desc ?: return onError("Empty SDP offer generated.")
                        pc.setLocalDescription(
                            object : SimpleSdpObserver() {
                                override fun onSetSuccess() {
                                    onOfferCreated(offer.description)
                                }

                                override fun onSetFailure(error: String?) {
                                    onError(error ?: "Failed to set local SDP offer.")
                                }
                            },
                            offer
                        )
                    }

                    override fun onCreateFailure(error: String?) {
                        onError(error ?: "Failed to create WebRTC offer.")
                    }
                },
                constraints
            )
        } catch (e: SecurityException) {
            stopSession()
            onError("Screen capture permission was revoked by Android.")
        } catch (e: Exception) {
            stopSession()
            onError(e.localizedMessage ?: "Failed to start screen capture.")
        }
    }

    fun startViewing(
        offerSdp: String,
        onAnswerCreated: (String) -> Unit,
        onIceCandidate: (IceCandidate) -> Unit,
        onRemoteVideoTrack: (VideoTrack) -> Unit,
        onConnectionStateChanged: (PeerConnection.PeerConnectionState) -> Unit,
        onError: (String) -> Unit
    ) {
        stopSession()
        try {
            val pc = createPeerConnection(
                onIceCandidate = onIceCandidate,
                onConnectionStateChanged = onConnectionStateChanged,
                onRemoteVideoTrack = onRemoteVideoTrack
            ) ?: run {
                onError("Unable to initialize WebRTC viewer connection.")
                return
            }
            peerConnection = pc
            pc.addTransceiver(
                org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
            )

            val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
            pc.setRemoteDescription(
                object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        remoteDescriptionSet = true
                        flushPendingCandidates()
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
                        }
                        pc.createAnswer(
                            object : SimpleSdpObserver() {
                                override fun onCreateSuccess(desc: SessionDescription?) {
                                    val answer = desc ?: return onError("Empty SDP answer generated.")
                                    pc.setLocalDescription(
                                        object : SimpleSdpObserver() {
                                            override fun onSetSuccess() {
                                                onAnswerCreated(answer.description)
                                            }

                                            override fun onSetFailure(error: String?) {
                                                onError(error ?: "Failed to set local SDP answer.")
                                            }
                                        },
                                        answer
                                    )
                                }

                                override fun onCreateFailure(error: String?) {
                                    onError(error ?: "Failed to create WebRTC answer.")
                                }
                            },
                            constraints
                        )
                    }

                    override fun onSetFailure(error: String?) {
                        onError(error ?: "Failed to apply remote offer.")
                    }
                },
                remoteOffer
            )
        } catch (e: Exception) {
            stopSession()
            onError(e.localizedMessage ?: "Failed to start WebRTC viewer.")
        }
    }

    fun applyRemoteAnswer(answerSdp: String, onError: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (remoteDescriptionSet) return
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    remoteDescriptionSet = true
                    flushPendingCandidates()
                }

                override fun onSetFailure(error: String?) {
                    onError(error ?: "Failed to apply remote answer.")
                }
            },
            remoteAnswer
        )
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        if (remoteDescriptionSet) {
            peerConnection?.addIceCandidate(ice)
        } else {
            pendingRemoteCandidates.add(ice)
        }
    }

    private fun flushPendingCandidates() {
        val pc = peerConnection ?: return
        pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    fun stopSession() {
        remoteDescriptionSet = false
        pendingRemoteCandidates.clear()
        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        videoCapturer = null

        try {
            localVideoTrack?.dispose()
        } catch (_: Exception) {
        }
        localVideoTrack = null

        try {
            videoSource?.dispose()
        } catch (_: Exception) {
        }
        videoSource = null

        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Exception) {
        }
        surfaceTextureHelper = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null
    }

    fun release() {
        stopSession()
        try {
            factory?.dispose()
        } catch (_: Exception) {
        }
        factory = null
        try {
            eglBase.release()
        } catch (_: Exception) {
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
