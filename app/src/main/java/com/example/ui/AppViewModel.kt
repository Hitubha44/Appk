package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityCategory
import com.example.data.ActivityLogItem
import com.example.data.ActivityOutcome
import com.example.data.DemoDataRepository
import com.example.data.DeviceIdentityManager
import com.example.data.DeviceRole
import com.example.data.MainUiState
import com.example.data.MonitorRepository
import com.example.data.RecordingItem
import com.example.data.StreamQualityPreset
import com.example.data.SupportActionLog
import com.example.data.UserProfileState
import com.example.data.friendlyFirestoreMessage
import com.example.data.toActivityLogItem
import com.example.data.toDeviceItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

import android.content.Context
import android.content.Intent
import com.example.data.StreamSessionDoc
import com.example.streaming.StreamSessionManager
import com.example.streaming.StreamSessionRole

class AppViewModel(
    appContext: Context,
    private val repository: MonitorRepository,
    private val deviceIdentity: DeviceIdentityManager,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String
) : ViewModel() {

    private val streamManager = StreamSessionManager(
        context = appContext.applicationContext,
        repository = repository,
        deviceIdentity = deviceIdentity,
        currentUserId = currentUserId,
        scope = viewModelScope
    )

    private val _uiState = MutableStateFlow(
        MainUiState(
            userProfile = UserProfileState(
                displayName = initialDisplayName.ifBlank { "Owner" },
                email = initialEmail,
                preferredRole = DeviceRole.VIEWER,
                isSignedInDemo = false
            ),
            currentDeviceId = deviceIdentity.deviceId,
            currentDeviceName = deviceIdentity.getDeviceName(),
            isLoadingDevices = true,
            recordings = DemoDataRepository.initialRecordings(),
            permissions = DemoDataRepository.initialPermissions(),
            roadmapPhases = DemoDataRepository.initialRoadmap()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val autoRegisteredPairings = mutableSetOf<String>()

    init {
        bootstrapCloudAccount(initialDisplayName)
        observeCloudData()
        startTimersAndHeartbeat()
    }

    private fun bootstrapCloudAccount(initialName: String) {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialName, DeviceRole.VIEWER)
                .onFailure { error ->
                    _uiState.update {
                        it.copy(cloudError = friendlyFirestoreMessage(error, "Could not load your profile."))
                    }
                }
            val snap = deviceIdentity.captureSnapshot()
            repository.registerOrHeartbeatDevice(currentUserId, snap, _uiState.value.userProfile.preferredRole)
                .onFailure { error ->
                    _uiState.update {
                        it.copy(cloudError = friendlyFirestoreMessage(error, "Could not register this device."))
                    }
                }
        }
    }

    private fun observeCloudData() {
        // Profile stream
        viewModelScope.launch {
            repository.observeProfile(currentUserId)
                .catch { error -> handleStreamError(error, "Failed to sync profile.") }
                .collect { doc ->
                    if (doc != null) {
                        val role = enumValues<DeviceRole>().firstOrNull { it.name == doc.preferredRole } ?: DeviceRole.VIEWER
                        _uiState.update {
                            it.copy(
                                userProfile = it.userProfile.copy(
                                    displayName = doc.displayName.ifBlank { it.userProfile.displayName },
                                    preferredRole = role
                                )
                            )
                        }
                    }
                }
        }

        // Registered devices stream
        viewModelScope.launch {
            repository.observeDevices(currentUserId)
                .catch { error ->
                    _uiState.update { it.copy(isLoadingDevices = false) }
                    handleStreamError(error, "Failed to load devices.")
                }
                .collect { docs ->
                    val items = docs.filter { it.authorized }
                        .map { it.toDeviceItem() }
                        .sortedWith(compareByDescending<com.example.data.DeviceItem> { it.isOnline }.thenBy { it.name })
                    _uiState.update { state ->
                        val nextSelected = if (items.any { it.id == state.selectedDeviceId }) {
                            state.selectedDeviceId
                        } else {
                            items.firstOrNull()?.id.orEmpty()
                        }
                        state.copy(
                            devices = items,
                            selectedDeviceId = nextSelected,
                            isLoadingDevices = false,
                            cloudError = null
                        )
                    }
                }
        }

        // Pairing sessions stream (dual-device live updates!)
        viewModelScope.launch {
            repository.observePairingSessions(currentUserId)
                .catch { error -> handleStreamError(error, "Failed to sync pairing status.") }
                .collect { sessions ->
                    _uiState.update { state ->
                        val activeHost = if (state.pairingCode.isNotBlank()) {
                            sessions.firstOrNull { it.pairingCode == state.pairingCode }
                        } else null
                        val remaining = if (activeHost != null) {
                            ((activeHost.expiresAtMs - System.currentTimeMillis()) / 1000L)
                                .toInt()
                                .coerceAtLeast(0)
                        } else 0
                        state.copy(
                            pairingSessions = sessions,
                            activeHostPairing = activeHost,
                            pairingSecondsRemaining = remaining
                        )
                    }

                    // If this phone was the scanner and host just approved -> ensure this device is registered with target role!
                    sessions.filter {
                        it.status == "APPROVED" &&
                            it.scannerDeviceId == deviceIdentity.deviceId &&
                            it.id !in autoRegisteredPairings
                    }.forEach { approved ->
                        autoRegisteredPairings.add(approved.id)
                        val role = enumValues<DeviceRole>().firstOrNull { it.name == approved.targetRole } ?: DeviceRole.SHARING
                        val snap = deviceIdentity.captureSnapshot()
                        repository.registerOrHeartbeatDevice(currentUserId, snap, role, updateRole = true)
                        _uiState.update {
                            it.copy(snackbarMessage = "Pairing approved by both devices! Added to dashboard.")
                        }
                    }
                }
        }

        // Activity logs stream
        viewModelScope.launch {
            repository.observeActivityLogs(currentUserId)
                .catch { error -> handleStreamError(error, "Failed to load activity logs.") }
                .collect { docs ->
                    _uiState.update { state ->
                        state.copy(activityLogs = docs.map { it.toActivityLogItem() })
                    }
                }
        }

        // WebRTC stream signaling sessions
        viewModelScope.launch {
            repository.observeStreamSessions(currentUserId)
                .catch { error -> handleStreamError(error, "Failed to sync live stream requests.") }
                .collect { sessions ->
                    _uiState.update { state ->
                        val incoming = sessions.firstOrNull {
                            it.sharerDeviceId == deviceIdentity.deviceId &&
                                it.status == "REQUESTED"
                        }
                        state.copy(
                            streamSessions = sessions,
                            pendingShareRequest = incoming
                        )
                    }
                }
        }

        // Local WebRTC runtime state
        viewModelScope.launch {
            streamManager.state.collect { runtime ->
                _uiState.update { state ->
                    state.copy(
                        streamRuntime = runtime,
                        isLivePreviewActive = runtime.role == StreamSessionRole.VIEWER &&
                            runtime.phase == com.example.streaming.LiveStreamPhase.LIVE
                    )
                }
            }
        }
    }

    private fun handleStreamError(error: Throwable, fallback: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        _uiState.update {
            it.copy(cloudError = friendlyFirestoreMessage(firestoreError ?: error, fallback))
        }
    }

    private fun startTimersAndHeartbeat() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(1000L)
                tick++
                _uiState.update { state ->
                    val nextPairing = if (state.pairingSecondsRemaining > 0) state.pairingSecondsRemaining - 1 else 0
                    val nextSupport = if (state.isSupportSessionActive) state.supportElapsedSeconds + 1 else state.supportElapsedSeconds
                    val nextRec = if (state.isRecordingActive) state.recordingElapsedSeconds + 1 else state.recordingElapsedSeconds
                    state.copy(
                        pairingSecondsRemaining = nextPairing,
                        supportElapsedSeconds = nextSupport,
                        recordingElapsedSeconds = nextRec
                    )
                }
                // Presence heartbeat every 60 seconds while app is active
                if (tick % 60 == 0) {
                    sendHeartbeat()
                }
            }
        }
    }

    fun sendHeartbeat() {
        viewModelScope.launch {
            val snap = deviceIdentity.captureSnapshot()
            repository.registerOrHeartbeatDevice(currentUserId, snap, _uiState.value.userProfile.preferredRole)
        }
    }

    suspend fun markOfflineForExit() {
        streamManager.stopActiveStream("STOPPED", "Device owner signed out.")
        repository.markDeviceOffline(currentUserId, deviceIdentity.deviceId)
    }

    // ---- Phase 3 Live Screen Streaming Controls ----

    fun requestLiveStream() {
        val target = _uiState.value.selectedDevice ?: run {
            showMessage("Select a paired Android phone first.")
            return
        }
        if (target.id == deviceIdentity.deviceId) {
            showMessage("Choose a different paired Android phone to view its screen.")
            return
        }
        if (!target.isOnline) {
            showMessage("${target.name} is offline right now.")
            return
        }
        streamManager.startViewerRequest(
            sharerDeviceId = target.id,
            sharerDeviceName = target.name,
            qualityPreset = _uiState.value.qualityPreset
        )
    }

    fun acceptShareRequest(session: StreamSessionDoc, projectionPermissionData: Intent) {
        val preset = enumValues<StreamQualityPreset>()
            .firstOrNull { it.name == session.qualityPreset } ?: StreamQualityPreset.AUTO
        streamManager.acceptIncomingRequest(
            sessionId = session.id,
            viewerDeviceId = session.viewerDeviceId,
            viewerDeviceName = session.viewerDeviceName,
            qualityPreset = preset,
            projectionPermissionData = projectionPermissionData
        )
    }

    fun declineShareRequest(session: StreamSessionDoc) {
        streamManager.declineIncomingRequest(session.id, session.viewerDeviceName)
        showMessage("Declined screen share request from ${session.viewerDeviceName}")
    }

    fun stopLiveStream() {
        streamManager.stopActiveStream("STOPPED", "Session ended by user.")
    }

    fun clearStreamStatus() {
        streamManager.clearStatusMessage()
    }

    override fun onCleared() {
        streamManager.release()
        super.onCleared()
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun setDarkTheme(dark: Boolean) {
        _uiState.update { it.copy(isDarkTheme = dark) }
    }

    fun updateProfile(displayName: String, preferredRole: DeviceRole) {
        val clean = displayName.trim()
        if (clean.isEmpty()) {
            showMessage("Display name cannot be empty")
            return
        }
        viewModelScope.launch {
            repository.updateUserProfile(currentUserId, clean, preferredRole)
                .onSuccess {
                    showMessage("Profile saved to Firebase")
                    sendHeartbeat()
                }
                .onFailure { err ->
                    showMessage(friendlyFirestoreMessage(err, "Failed to save profile."))
                }
        }
    }

    fun selectDevice(deviceId: String) {
        _uiState.update { state ->
            val target = state.devices.firstOrNull { it.id == deviceId }
            val keepLive = if (target?.isOnline == true) state.isLivePreviewActive else false
            state.copy(selectedDeviceId = deviceId, isLivePreviewActive = keepLive)
        }
    }

    fun setPairingRole(role: DeviceRole) {
        _uiState.update { it.copy(pairingRole = role) }
    }

    fun createCloudPairingSession() {
        if (_uiState.value.isPairingBusy) return
        _uiState.update { it.copy(isPairingBusy = true, cloudError = null) }
        viewModelScope.launch {
            val hostSnap = deviceIdentity.captureSnapshot()
            repository.createPairingSession(currentUserId, hostSnap, _uiState.value.pairingRole)
                .onSuccess { code ->
                    _uiState.update {
                        it.copy(
                            pairingCode = code,
                            pairingSecondsRemaining = 300,
                            isPairingBusy = false,
                            snackbarMessage = "New QR pairing code #$code created"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPairingBusy = false,
                            snackbarMessage = friendlyFirestoreMessage(err, "Could not create pairing session.")
                        )
                    }
                }
        }
    }

    fun approvePairingAsScanner(rawCode: String, onCompleted: () -> Unit = {}) {
        if (_uiState.value.isPairingBusy) return
        _uiState.update { it.copy(isPairingBusy = true) }
        viewModelScope.launch {
            val snap = deviceIdentity.captureSnapshot()
            repository.approvePairingAsScanner(currentUserId, rawCode, snap)
                .onSuccess { session ->
                    _uiState.update {
                        it.copy(
                            isPairingBusy = false,
                            snackbarMessage = if (session.status == "APPROVED") {
                                "Paired! Both devices approved."
                            } else {
                                "Approved on this phone. Waiting for host approval."
                            }
                        )
                    }
                    onCompleted()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPairingBusy = false,
                            snackbarMessage = friendlyFirestoreMessage(err, "Pairing failed.")
                        )
                    }
                }
        }
    }

    fun approvePairingAsHost(code: String) {
        if (_uiState.value.isPairingBusy) return
        _uiState.update { it.copy(isPairingBusy = true) }
        viewModelScope.launch {
            repository.approvePairingAsHost(currentUserId, code)
                .onSuccess { session ->
                    _uiState.update {
                        it.copy(
                            isPairingBusy = false,
                            snackbarMessage = if (session.status == "APPROVED") {
                                "Device authorized by both phones!"
                            } else {
                                "Host approval saved. Waiting for second device."
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPairingBusy = false,
                            snackbarMessage = friendlyFirestoreMessage(err, "Could not approve pairing.")
                        )
                    }
                }
        }
    }

    fun rejectPairing(code: String) {
        viewModelScope.launch {
            repository.rejectPairingSession(currentUserId, code)
                .onSuccess { showMessage("Pairing request declined") }
                .onFailure { err -> showMessage(friendlyFirestoreMessage(err, "Could not reject pairing.")) }
        }
    }

    fun revokeDevice(deviceId: String) {
        val target = _uiState.value.devices.firstOrNull { it.id == deviceId } ?: return
        viewModelScope.launch {
            repository.revokeAndRemoveDevice(currentUserId, deviceId, target.name)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isLivePreviewActive = false,
                            isSupportSessionActive = false,
                            snackbarMessage = "Revoked & removed ${target.name}"
                        )
                    }
                }
                .onFailure { err ->
                    showMessage(friendlyFirestoreMessage(err, "Could not revoke device."))
                }
        }
    }

    // ---- Phase 5–8 UI Preview Controls (Explicitly labeled as upcoming phases) ----

    fun toggleLivePreview() {
        val nowActive = !_uiState.value.isLivePreviewActive
        val deviceName = _uiState.value.selectedDevice?.name ?: "Device"
        _uiState.update {
            it.copy(
                isLivePreviewActive = nowActive,
                isReconnecting = false,
                snackbarMessage = if (nowActive) {
                    "Preview UI active (MediaProjection/WebRTC in Phases 5–6)"
                } else {
                    "Screen preview stopped"
                }
            )
        }
        viewModelScope.launch {
            repository.logActivity(
                userId = currentUserId,
                title = if (nowActive) "Live preview opened" else "Live preview stopped",
                deviceName = deviceName,
                detail = "UI preview only; real stream connects in Phases 5–6.",
                category = ActivityCategory.SESSION,
                outcome = if (nowActive) ActivityOutcome.ACTIVE else ActivityOutcome.COMPLETED
            )
        }
    }

    fun triggerReconnectPreview() {
        viewModelScope.launch {
            _uiState.update { it.copy(isReconnecting = true) }
            delay(1200L)
            _uiState.update {
                it.copy(isReconnecting = false, snackbarMessage = "Reconnection preview complete")
            }
        }
    }

    fun setQualityPreset(preset: StreamQualityPreset) {
        _uiState.update { it.copy(qualityPreset = preset) }
    }

    fun toggleSupportSession() {
        val nowActive = !_uiState.value.isSupportSessionActive
        val deviceName = _uiState.value.selectedDevice?.name ?: "Device"
        _uiState.update {
            it.copy(
                isSupportSessionActive = nowActive,
                supportElapsedSeconds = if (nowActive) 0 else it.supportElapsedSeconds,
                supportLogs = if (nowActive) {
                    listOf(
                        SupportActionLog(
                            id = "sup_${System.currentTimeMillis()}",
                            actionName = "Session Approved",
                            detail = "Owner started support session preview (Phase 7).",
                            timestamp = "Just now"
                        )
                    )
                } else it.supportLogs,
                snackbarMessage = if (nowActive) "Support preview started" else "Support preview stopped"
            )
        }
        viewModelScope.launch {
            repository.logActivity(
                userId = currentUserId,
                title = if (nowActive) "Remote support preview started" else "Remote support preview ended",
                deviceName = deviceName,
                detail = "Accessibility service integration arrives in Phase 7.",
                category = ActivityCategory.SESSION,
                outcome = if (nowActive) ActivityOutcome.ACTIVE else ActivityOutcome.COMPLETED
            )
        }
    }

    fun triggerSupportAction(actionName: String, detail: String) {
        if (!_uiState.value.isSupportSessionActive) {
            showMessage("Start a support session first")
            return
        }
        val entry = SupportActionLog(
            id = "sup_${System.currentTimeMillis()}",
            actionName = actionName,
            detail = detail,
            timestamp = formatTimer(_uiState.value.supportElapsedSeconds)
        )
        _uiState.update { it.copy(supportLogs = listOf(entry) + it.supportLogs.take(11)) }
    }

    fun requestStartRecording() {
        if (_uiState.value.isRecordingActive) stopRecording()
        else _uiState.update { it.copy(showRecordingConsentDialog = true) }
    }

    fun dismissRecordingConsent() {
        _uiState.update { it.copy(showRecordingConsentDialog = false) }
    }

    fun confirmStartRecording() {
        _uiState.update {
            it.copy(
                showRecordingConsentDialog = false,
                isRecordingActive = true,
                recordingElapsedSeconds = 0,
                snackbarMessage = "Recording consent logged (local MP4 capture in Phase 8)"
            )
        }
    }

    fun stopRecording() {
        val seconds = _uiState.value.recordingElapsedSeconds.coerceAtLeast(1)
        val deviceName = _uiState.value.selectedDevice?.name ?: "Device"
        val newRec = RecordingItem(
            id = "rec_${System.currentTimeMillis()}",
            deviceName = deviceName,
            fileName = "demo_clip_${_uiState.value.recordings.size + 1}.mp4",
            recordedAt = "Just now",
            durationLabel = formatTimer(seconds),
            sizeLabel = "${(seconds * 0.18f).coerceAtLeast(0.8f).let { String.format(Locale.US, "%.1f", it) }} MB",
            resolution = _uiState.value.qualityPreset.label,
            isLocalOnly = true,
            isDemoData = true
        )
        _uiState.update {
            it.copy(
                isRecordingActive = false,
                recordingElapsedSeconds = 0,
                recordings = listOf(newRec) + it.recordings,
                snackbarMessage = "Saved preview clip entry locally"
            )
        }
    }

    fun deleteRecording(recordingId: String) {
        val target = _uiState.value.recordings.firstOrNull { it.id == recordingId } ?: return
        _uiState.update {
            it.copy(
                recordings = it.recordings.filterNot { r -> r.id == recordingId },
                snackbarMessage = "Deleted ${target.fileName}"
            )
        }
    }

    fun setActivityFilter(category: ActivityCategory?) {
        _uiState.update { it.copy(selectedActivityFilter = category) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        _uiState.update { it.copy(appLockEnabled = enabled) }
    }

    fun setRequireExplicitConsentPrompt(enabled: Boolean) {
        _uiState.update { it.copy(requireExplicitConsentPrompt = enabled) }
    }

    fun setAutoTerminateMinutes(minutes: Int) {
        _uiState.update { it.copy(autoTerminateMinutes = minutes) }
    }

    fun revokeAllDemoSessions() {
        _uiState.update {
            it.copy(
                isLivePreviewActive = false,
                isSupportSessionActive = false,
                isRecordingActive = false,
                snackbarMessage = "All active sessions terminated"
            )
        }
        viewModelScope.launch {
            repository.logActivity(
                userId = currentUserId,
                title = "All sessions terminated",
                deviceName = "All Devices",
                detail = "Owner cleared active sessions from Security Settings.",
                category = ActivityCategory.SECURITY,
                outcome = ActivityOutcome.REVOKED
            )
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearCloudError() {
        _uiState.update { it.copy(cloudError = null) }
    }

    companion object {
        fun formatTimer(totalSeconds: Int): String {
            val mins = totalSeconds / 60
            val secs = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
