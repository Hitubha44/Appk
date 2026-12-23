package com.example.streaming

import android.content.Context
import android.content.Intent
import com.example.data.ActivityCategory
import com.example.data.ActivityOutcome
import com.example.data.DeviceIdentityManager
import com.example.data.MonitorRepository
import com.example.data.StreamQualityPreset
import com.example.data.friendlyFirestoreMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection

/**
 * Coordinates WebRTC screen sharing (MediaProjection + ScreenShareService) with
 * authenticated Cloud Firestore signaling between two paired, authorized Android devices.
 */
class StreamSessionManager(
    context: Context,
    private val repository: MonitorRepository,
    private val deviceIdentity: DeviceIdentityManager,
    private val currentUserId: String,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val rtcEngine = WebRtcEngine(appContext)

    private val _state = MutableStateFlow(
        StreamRuntimeState(eglBaseContext = rtcEngine.eglBaseContext)
    )
    val state: StateFlow<StreamRuntimeState> = _state.asStateFlow()

    private var sessionJob: Job? = null
    private var iceJob: Job? = null
    private var timeoutJob: Job? = null
    private val appliedIceIds = mutableSetOf<String>()
    private var viewerStartedOffer = false
    private var sharerAppliedAnswer = false

    init {
        // Wire notification's "Stop Sharing" button straight into session teardown
        ScreenShareService.onStopRequestedCallback = { stoppedSessionId ->
            if (stoppedSessionId == null || stoppedSessionId == _state.value.activeSessionId) {
                scope.launch { stopActiveStream("STOPPED", "Screen sharing stopped from notification.") }
            }
        }
    }

    /** Viewer side: request to watch another paired and authorized phone's live screen. */
    fun startViewerRequest(
        sharerDeviceId: String,
        sharerDeviceName: String,
        qualityPreset: StreamQualityPreset
    ) {
        scope.launch {
            teardownLocalOnly()
            _state.update {
                it.copy(
                    role = StreamSessionRole.VIEWER,
                    phase = LiveStreamPhase.REQUESTING,
                    peerDeviceId = sharerDeviceId,
                    peerDeviceName = sharerDeviceName,
                    statusMessage = "Sending secure request to $sharerDeviceName...",
                    errorMessage = null,
                    remoteVideoTrack = null
                )
            }
            val viewerSnap = deviceIdentity.captureSnapshot()
            repository.requestStreamSession(
                userId = currentUserId,
                viewerDevice = viewerSnap,
                sharerDeviceId = sharerDeviceId,
                sharerDeviceName = sharerDeviceName,
                qualityPreset = qualityPreset
            ).onSuccess { sessionId ->
                _state.update {
                    it.copy(
                        activeSessionId = sessionId,
                        phase = LiveStreamPhase.AWAITING_CONSENT,
                        statusMessage = "Waiting for $sharerDeviceName to approve screen capture..."
                    )
                }
                observeSessionAsViewer(sessionId, sharerDeviceName)
                startConsentTimeout(sessionId)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        phase = LiveStreamPhase.ERROR,
                        errorMessage = friendlyFirestoreMessage(err, "Unable to request live stream."),
                        statusMessage = null
                    )
                }
            }
        }
    }

    /** Sharer side: start MediaProjection + foreground service ONLY after user grants official Android consent. */
    fun acceptIncomingRequest(
        sessionId: String,
        viewerDeviceId: String,
        viewerDeviceName: String,
        qualityPreset: StreamQualityPreset,
        projectionPermissionData: Intent
    ) {
        scope.launch {
            teardownLocalOnly()
            _state.update {
                it.copy(
                    activeSessionId = sessionId,
                    role = StreamSessionRole.SHARER,
                    phase = LiveStreamPhase.CONNECTING,
                    peerDeviceId = viewerDeviceId,
                    peerDeviceName = viewerDeviceName,
                    statusMessage = "Starting foreground screen share for $viewerDeviceName...",
                    errorMessage = null,
                    remoteVideoTrack = null,
                    isForegroundServiceActive = true
                )
            }
            try {
                ScreenShareService.start(appContext, sessionId, viewerDeviceName)
            } catch (e: Exception) {
                failSession(sessionId, e.localizedMessage ?: "Could not start foreground notification service.")
                return@launch
            }

            rtcEngine.startSharing(
                projectionPermissionData = projectionPermissionData,
                qualityPreset = qualityPreset,
                onOfferCreated = { offerSdp ->
                    scope.launch {
                        repository.updateStreamOffer(currentUserId, sessionId, offerSdp)
                            .onSuccess {
                                _state.update {
                                    it.copy(
                                        phase = LiveStreamPhase.CONNECTING,
                                        statusMessage = "Offer sent — connecting to $viewerDeviceName..."
                                    )
                                }
                            }
                            .onFailure { err ->
                                failSession(sessionId, friendlyFirestoreMessage(err, "Failed to publish WebRTC offer."))
                            }
                    }
                },
                onIceCandidate = { ice ->
                    scope.launch {
                        repository.addIceCandidate(
                            userId = currentUserId,
                            sessionId = sessionId,
                            subcollection = "offerCandidates",
                            sdpMid = ice.sdpMid.orEmpty(),
                            sdpMLineIndex = ice.sdpMLineIndex,
                            candidate = ice.sdp
                        )
                    }
                },
                onConnectionStateChanged = { connState ->
                    handlePeerStateChange(sessionId, connState)
                },
                onProjectionStopped = {
                    scope.launch {
                        stopActiveStream("STOPPED", "Screen capture stopped because permission was revoked.")
                    }
                },
                onError = { msg ->
                    scope.launch { failSession(sessionId, msg) }
                }
            )

            repository.logActivity(
                userId = currentUserId,
                title = "Screen sharing started",
                deviceName = viewerDeviceName,
                detail = "User approved MediaProjection dialog and started foreground service.",
                category = ActivityCategory.SESSION,
                outcome = ActivityOutcome.ACTIVE
            )
            observeSessionAsSharer(sessionId)
            observeRemoteIce(sessionId, "answerCandidates")
        }
    }

    fun declineIncomingRequest(sessionId: String, viewerName: String) {
        scope.launch {
            repository.updateStreamStatus(currentUserId, sessionId, "REJECTED", "Declined by sharing device owner.")
            repository.logActivity(
                userId = currentUserId,
                title = "Screen share request declined",
                deviceName = viewerName,
                detail = "Owner rejected incoming view request.",
                category = ActivityCategory.SECURITY,
                outcome = ActivityOutcome.REVOKED
            )
        }
    }

    fun stopActiveStream(terminalStatus: String = "STOPPED", reason: String? = null) {
        val currentSessionId = _state.value.activeSessionId
        val peerName = _state.value.peerDeviceName.ifBlank { "Paired Device" }
        scope.launch {
            teardownLocalOnly()
            if (!currentSessionId.isNullOrBlank()) {
                repository.updateStreamStatus(currentUserId, currentSessionId, terminalStatus, reason)
                repository.logActivity(
                    userId = currentUserId,
                    title = if (terminalStatus == "FAILED") "Live stream failed" else "Live stream ended",
                    deviceName = peerName,
                    detail = reason ?: "Session closed and MediaProjection released.",
                    category = ActivityCategory.SESSION,
                    outcome = if (terminalStatus == "FAILED") ActivityOutcome.REVOKED else ActivityOutcome.COMPLETED
                )
            }
            _state.update {
                StreamRuntimeState(
                    phase = if (terminalStatus == "FAILED") LiveStreamPhase.ERROR else LiveStreamPhase.STOPPED,
                    statusMessage = reason ?: "Screen sharing stopped.",
                    errorMessage = if (terminalStatus == "FAILED") reason else null,
                    eglBaseContext = rtcEngine.eglBaseContext
                )
            }
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(errorMessage = null, statusMessage = null, phase = if (it.activeSessionId == null) LiveStreamPhase.IDLE else it.phase) }
    }

    fun release() {
        ScreenShareService.onStopRequestedCallback = null
        teardownLocalOnly()
        rtcEngine.release()
    }

    private fun observeSessionAsViewer(sessionId: String, sharerName: String) {
        sessionJob?.cancel()
        sessionJob = scope.launch {
            repository.observeStreamSession(currentUserId, sessionId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    failSession(sessionId, friendlyFirestoreMessage(error, "Lost signaling connection."))
                }
                .collect { doc ->
                    if (doc == null) return@collect
                    when (doc.status) {
                        "REJECTED" -> {
                            teardownLocalOnly()
                            _state.update {
                                StreamRuntimeState(
                                    phase = LiveStreamPhase.STOPPED,
                                    errorMessage = "$sharerName declined the screen share request.",
                                    eglBaseContext = rtcEngine.eglBaseContext
                                )
                            }
                        }
                        "STOPPED" -> {
                            teardownLocalOnly()
                            _state.update {
                                StreamRuntimeState(
                                    phase = LiveStreamPhase.STOPPED,
                                    statusMessage = doc.errorMessage ?: "Screen sharing ended by $sharerName.",
                                    eglBaseContext = rtcEngine.eglBaseContext
                                )
                            }
                        }
                        "FAILED" -> {
                            teardownLocalOnly()
                            _state.update {
                                StreamRuntimeState(
                                    phase = LiveStreamPhase.ERROR,
                                    errorMessage = doc.errorMessage ?: "Remote screen share failed.",
                                    eglBaseContext = rtcEngine.eglBaseContext
                                )
                            }
                        }
                        "CONNECTING" -> {
                            timeoutJob?.cancel()
                            val offer = doc.offerSdp
                            if (!offer.isNullOrBlank() && !viewerStartedOffer) {
                                viewerStartedOffer = true
                                _state.update {
                                    it.copy(
                                        phase = LiveStreamPhase.CONNECTING,
                                        statusMessage = "Establishing encrypted WebRTC video stream..."
                                    )
                                }
                                rtcEngine.startViewing(
                                    offerSdp = offer,
                                    onAnswerCreated = { answerSdp ->
                                        scope.launch {
                                            repository.updateStreamAnswer(currentUserId, sessionId, answerSdp)
                                                .onFailure { err ->
                                                    failSession(sessionId, friendlyFirestoreMessage(err, "Failed to send WebRTC answer."))
                                                }
                                        }
                                    },
                                    onIceCandidate = { ice ->
                                        scope.launch {
                                            repository.addIceCandidate(
                                                userId = currentUserId,
                                                sessionId = sessionId,
                                                subcollection = "answerCandidates",
                                                sdpMid = ice.sdpMid.orEmpty(),
                                                sdpMLineIndex = ice.sdpMLineIndex,
                                                candidate = ice.sdp
                                            )
                                        }
                                    },
                                    onRemoteVideoTrack = { track ->
                                        _state.update {
                                            it.copy(
                                                phase = LiveStreamPhase.LIVE,
                                                remoteVideoTrack = track,
                                                statusMessage = "Live stream connected"
                                            )
                                        }
                                    },
                                    onConnectionStateChanged = { connState ->
                                        handlePeerStateChange(sessionId, connState)
                                    },
                                    onError = { msg ->
                                        scope.launch { failSession(sessionId, msg) }
                                    }
                                )
                                observeRemoteIce(sessionId, "offerCandidates")
                            }
                        }
                        "LIVE" -> {
                            timeoutJob?.cancel()
                            if (_state.value.phase != LiveStreamPhase.LIVE) {
                                _state.update {
                                    it.copy(
                                        phase = LiveStreamPhase.CONNECTING,
                                        statusMessage = "Waiting for first video frame..."
                                    )
                                }
                            }
                        }
                    }
                }
        }
    }

    private fun observeSessionAsSharer(sessionId: String) {
        sessionJob?.cancel()
        sessionJob = scope.launch {
            repository.observeStreamSession(currentUserId, sessionId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    failSession(sessionId, friendlyFirestoreMessage(error, "Signaling disconnected."))
                }
                .collect { doc ->
                    if (doc == null) return@collect
                    when (doc.status) {
                        "STOPPED", "REJECTED", "FAILED" -> {
                            teardownLocalOnly()
                            _state.update {
                                StreamRuntimeState(
                                    phase = if (doc.status == "FAILED") LiveStreamPhase.ERROR else LiveStreamPhase.STOPPED,
                                    statusMessage = doc.errorMessage ?: "Viewer ended screen sharing.",
                                    errorMessage = if (doc.status == "FAILED") doc.errorMessage else null,
                                    eglBaseContext = rtcEngine.eglBaseContext
                                )
                            }
                        }
                        "LIVE" -> {
                            val answer = doc.answerSdp
                            if (!answer.isNullOrBlank() && !sharerAppliedAnswer) {
                                sharerAppliedAnswer = true
                                rtcEngine.applyRemoteAnswer(answer) { msg ->
                                    scope.launch { failSession(sessionId, msg) }
                                }
                            }
                        }
                    }
                }
        }
    }

    private fun observeRemoteIce(sessionId: String, subcollection: String) {
        iceJob?.cancel()
        iceJob = scope.launch {
            repository.observeIceCandidates(currentUserId, sessionId, subcollection)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { candidates ->
                    candidates.forEach { cand ->
                        if (cand.id.isNotBlank() && appliedIceIds.add(cand.id)) {
                            rtcEngine.addRemoteIceCandidate(
                                sdpMid = cand.sdpMid,
                                sdpMLineIndex = cand.sdpMLineIndex.toInt(),
                                candidateSdp = cand.candidate
                            )
                        }
                    }
                }
        }
    }

    private fun handlePeerStateChange(sessionId: String, state: PeerConnection.PeerConnectionState) {
        when (state) {
            PeerConnection.PeerConnectionState.CONNECTED -> {
                _state.update {
                    it.copy(
                        phase = LiveStreamPhase.LIVE,
                        statusMessage = "Encrypted peer-to-peer stream active",
                        errorMessage = null
                    )
                }
            }
            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                _state.update {
                    it.copy(
                        phase = LiveStreamPhase.RECONNECTING,
                        statusMessage = "Connection interrupted — attempting to recover..."
                    )
                }
            }
            PeerConnection.PeerConnectionState.FAILED -> {
                scope.launch {
                    failSession(sessionId, "Direct WebRTC connection failed (symmetric NAT/firewall may require a TURN server).")
                }
            }
            PeerConnection.PeerConnectionState.CLOSED -> {
                if (_state.value.activeSessionId == sessionId) {
                    teardownLocalOnly()
                }
            }
            else -> Unit
        }
    }

    private fun startConsentTimeout(sessionId: String) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(45_000L)
            if (_state.value.activeSessionId == sessionId && _state.value.phase == LiveStreamPhase.AWAITING_CONSENT) {
                failSession(sessionId, "No response from the other phone within 45 seconds.")
            }
        }
    }

    private suspend fun failSession(sessionId: String, message: String) {
        teardownLocalOnly()
        repository.updateStreamStatus(currentUserId, sessionId, "FAILED", message)
        _state.update {
            StreamRuntimeState(
                phase = LiveStreamPhase.ERROR,
                errorMessage = message,
                eglBaseContext = rtcEngine.eglBaseContext
            )
        }
    }

    private fun teardownLocalOnly() {
        timeoutJob?.cancel()
        timeoutJob = null
        sessionJob?.cancel()
        sessionJob = null
        iceJob?.cancel()
        iceJob = null
        appliedIceIds.clear()
        viewerStartedOffer = false
        sharerAppliedAnswer = false
        ScreenShareService.stop(appContext)
        rtcEngine.stopSession()
    }
}
