package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class MonitorRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud devices.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Active account changed. Refusing cross-user operation." }
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun devicesCol(uid: String) = userDoc(uid).collection("devices")
    private fun pairingsCol(uid: String) = userDoc(uid).collection("pairingSessions")
    private fun logsCol(uid: String) = userDoc(uid).collection("activityLogs")
    private fun streamSessionsCol(uid: String) = userDoc(uid).collection("streamSessions")

    // ---- Real-time Snapshot Streams ----

    fun observeProfile(userId: String): Flow<UserProfileDoc?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap -> snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.GET, path, uid) }
        )
    }

    fun observeDevices(userId: String): Flow<List<RegisteredDeviceDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/devices"
        emitAll(
            devicesCol(uid).snapshots()
                .map { snap -> snap.toObjects(RegisteredDeviceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    fun observePairingSessions(userId: String): Flow<List<PairingSessionDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/pairingSessions"
        emitAll(
            pairingsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snap -> snap.toObjects(PairingSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeActivityLogs(userId: String): Flow<List<ActivityLogDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/activityLogs"
        emitAll(
            logsCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap -> snap.toObjects(ActivityLogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    // ---- Profile Operations ----

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        preferredRole: DeviceRole
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifEmpty { "Device Owner" }.take(60)
            val ref = userDoc(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "preferredRole" to preferredRole.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        preferredRole: DeviceRole
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifEmpty {
                throw IllegalArgumentException("Display name cannot be empty.")
            }.take(60)
            userDoc(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "preferredRole" to preferredRole.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Device Registration, Presence & Revocation ----

    suspend fun registerOrHeartbeatDevice(
        userId: String,
        snapshot: LocalDeviceSnapshot,
        role: DeviceRole,
        updateRole: Boolean = false
    ): Result<Unit> {
        val path = "users/$userId/devices/${snapshot.deviceId}"
        return try {
            val uid = requireUserId(userId)
            val ref = devicesCol(uid).document(snapshot.deviceId)
            val existing = ref.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "name" to snapshot.name.take(60),
                    "model" to snapshot.model.take(80),
                    "androidVersion" to snapshot.androidVersion.take(40),
                    "online" to true,
                    "batteryPercent" to snapshot.batteryPercent.coerceIn(0, 100),
                    "charging" to snapshot.charging,
                    "networkType" to snapshot.networkType.take(30),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (updateRole) {
                    updates["role"] = role.name
                }
                ref.update(updates).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "name" to snapshot.name.take(60),
                        "model" to snapshot.model.take(80),
                        "androidVersion" to snapshot.androidVersion.take(40),
                        "role" to role.name,
                        "online" to true,
                        "authorized" to true,
                        "batteryPercent" to snapshot.batteryPercent.coerceIn(0, 100),
                        "charging" to snapshot.charging,
                        "networkType" to snapshot.networkType.take(30),
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logActivity(
                    userId = uid,
                    title = "Device registered",
                    deviceName = snapshot.name,
                    detail = "Registered ${snapshot.model} (${snapshot.androidVersion}) with unique ID.",
                    category = ActivityCategory.PAIRING,
                    outcome = ActivityOutcome.ALLOWED
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markDeviceOffline(userId: String, deviceId: String): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId(userId)
            val ref = devicesCol(uid).document(deviceId)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "online" to false,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeAndRemoveDevice(
        userId: String,
        deviceId: String,
        deviceName: String
    ): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId(userId)
            val ref = devicesCol(uid).document(deviceId)
            // First flip authorized to false for explicit audit transition, then delete doc
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "authorized" to false,
                        "online" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                ref.delete().await()
            }
            logActivity(
                userId = uid,
                title = "Device access revoked",
                deviceName = deviceName,
                detail = "Owner removed authorization and deleted device record.",
                category = ActivityCategory.SECURITY,
                outcome = ActivityOutcome.REVOKED
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Dual-Device Approval Pairing Flow ----

    suspend fun createPairingSession(
        userId: String,
        hostDevice: LocalDeviceSnapshot,
        targetRole: DeviceRole
    ): Result<String> {
        val code = Random.nextInt(100000, 1000000).toString()
        val pairingId = "pair_$code"
        val path = "users/$userId/pairingSessions/$pairingId"
        return try {
            val uid = requireUserId(userId)
            val expiresAtMs = System.currentTimeMillis() + 5 * 60_000L
            pairingsCol(uid).document(pairingId).set(
                mapOf(
                    "userId" to uid,
                    "pairingCode" to code,
                    "hostDeviceId" to hostDevice.deviceId,
                    "hostDeviceName" to hostDevice.name.take(60),
                    "targetRole" to targetRole.name,
                    "hostApproved" to false,
                    "scannerApproved" to false,
                    "status" to "WAITING",
                    "expiresAtMs" to expiresAtMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(
                userId = uid,
                title = "QR pairing session created",
                deviceName = hostDevice.name,
                detail = "Single-use code created (expires in 5 minutes). Waiting for scan & dual approval.",
                category = ActivityCategory.PAIRING,
                outcome = ActivityOutcome.INFO
            )
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approvePairingAsScanner(
        userId: String,
        rawCode: String,
        scannerDevice: LocalDeviceSnapshot
    ): Result<PairingSessionDoc> {
        val code = rawCode.filter { it.isDigit() }.take(6)
        if (code.length != 6) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-digit pairing code."))
        }
        val pairingId = "pair_$code"
        val path = "users/$userId/pairingSessions/$pairingId"
        return try {
            val uid = requireUserId(userId)
            val ref = pairingsCol(uid).document(pairingId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Pairing code #$code was not found on this account."))
            }
            val session = snap.toObject(PairingSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to read pairing session."))
            if (session.expiresAtMs < System.currentTimeMillis()) {
                ref.update(mapOf("status" to "EXPIRED", "updatedAt" to FieldValue.serverTimestamp())).await()
                return Result.failure(IllegalStateException("Pairing code #$code has expired. Generate a new code."))
            }
            if (session.status !in listOf("WAITING", "SCANNED")) {
                return Result.failure(IllegalStateException("Pairing session is already ${session.status}."))
            }
            if (session.hostDeviceId == scannerDevice.deviceId) {
                return Result.failure(IllegalStateException("Open this code on a second Android device signed into your account to complete two-device pairing."))
            }
            val nextStatus = if (session.hostApproved) "APPROVED" else "SCANNED"
            ref.update(
                mapOf(
                    "scannerDeviceId" to scannerDevice.deviceId,
                    "scannerDeviceName" to scannerDevice.name.take(60),
                    "scannerApproved" to true,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val role = enumValues<DeviceRole>().firstOrNull { it.name == session.targetRole } ?: DeviceRole.SHARING
            if (nextStatus == "APPROVED") {
                registerOrHeartbeatDevice(uid, scannerDevice, role, updateRole = true)
            }
            logActivity(
                userId = uid,
                title = if (nextStatus == "APPROVED") "Dual-device pairing approved" else "Pairing scanned — awaiting host approval",
                deviceName = scannerDevice.name,
                detail = "Code #$code confirmed by scanning device.",
                category = ActivityCategory.PAIRING,
                outcome = if (nextStatus == "APPROVED") ActivityOutcome.ALLOWED else ActivityOutcome.ACTIVE
            )
            Result.success(
                session.copy(
                    scannerDeviceId = scannerDevice.deviceId,
                    scannerDeviceName = scannerDevice.name,
                    scannerApproved = true,
                    status = nextStatus
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approvePairingAsHost(
        userId: String,
        code: String
    ): Result<PairingSessionDoc> {
        val cleanCode = code.filter { it.isDigit() }.take(6)
        val pairingId = "pair_$cleanCode"
        val path = "users/$userId/pairingSessions/$pairingId"
        return try {
            val uid = requireUserId(userId)
            val ref = pairingsCol(uid).document(pairingId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Pairing session not found."))
            }
            val session = snap.toObject(PairingSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to read pairing session."))
            if (session.expiresAtMs < System.currentTimeMillis()) {
                ref.update(mapOf("status" to "EXPIRED", "updatedAt" to FieldValue.serverTimestamp())).await()
                return Result.failure(IllegalStateException("Pairing code has expired."))
            }
            if (session.status !in listOf("WAITING", "SCANNED")) {
                return Result.failure(IllegalStateException("Session is already ${session.status}."))
            }
            val nextStatus = if (session.scannerApproved) "APPROVED" else session.status
            ref.update(
                mapOf(
                    "hostApproved" to true,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(
                userId = uid,
                title = if (nextStatus == "APPROVED") "Pairing approved by both devices" else "Host approved — awaiting second device",
                deviceName = session.scannerDeviceName ?: "Pending Device",
                detail = "Host explicitly approved code #$cleanCode.",
                category = ActivityCategory.PAIRING,
                outcome = if (nextStatus == "APPROVED") ActivityOutcome.ALLOWED else ActivityOutcome.ACTIVE
            )
            Result.success(session.copy(hostApproved = true, status = nextStatus))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectPairingSession(userId: String, code: String): Result<Unit> {
        val cleanCode = code.filter { it.isDigit() }.take(6)
        val pairingId = "pair_$cleanCode"
        val path = "users/$userId/pairingSessions/$pairingId"
        return try {
            val uid = requireUserId(userId)
            val ref = pairingsCol(uid).document(pairingId)
            val snap = ref.get().await()
            if (snap.exists()) {
                val status = snap.getString("status")
                if (status in listOf("WAITING", "SCANNED")) {
                    ref.update(
                        mapOf(
                            "status" to "REJECTED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            logActivity(
                userId = uid,
                title = "Pairing request rejected",
                deviceName = "Code #$cleanCode",
                detail = "Owner declined pairing request before completion.",
                category = ActivityCategory.SECURITY,
                outcome = ActivityOutcome.REVOKED
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Authenticated WebRTC Signaling (Phase 3) ----

    fun observeStreamSessions(userId: String): Flow<List<StreamSessionDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/streamSessions"
        emitAll(
            streamSessionsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(15)
                .snapshots()
                .map { snap -> snap.toObjects(StreamSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeStreamSession(userId: String, sessionId: String): Flow<StreamSessionDoc?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/streamSessions/$sessionId"
        emitAll(
            streamSessionsCol(uid).document(sessionId)
                .snapshots()
                .map { snap -> snap.toObject(StreamSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.GET, path, uid) }
        )
    }

    fun observeIceCandidates(
        userId: String,
        sessionId: String,
        subcollection: String
    ): Flow<List<IceCandidateDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/streamSessions/$sessionId/$subcollection"
        emitAll(
            streamSessionsCol(uid).document(sessionId).collection(subcollection)
                .snapshots()
                .map { snap -> snap.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun requestStreamSession(
        userId: String,
        viewerDevice: LocalDeviceSnapshot,
        sharerDeviceId: String,
        sharerDeviceName: String,
        qualityPreset: StreamQualityPreset
    ): Result<String> {
        val sessionId = "sess_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}"
        val path = "users/$userId/streamSessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            if (viewerDevice.deviceId == sharerDeviceId) {
                return Result.failure(IllegalArgumentException("Select a different paired Android phone to stream."))
            }
            // Verify both devices are currently authorized before creating signaling request
            val viewerDoc = devicesCol(uid).document(viewerDevice.deviceId).get().await()
            val sharerDoc = devicesCol(uid).document(sharerDeviceId).get().await()
            if (viewerDoc.getBoolean("authorized") != true || sharerDoc.getBoolean("authorized") != true) {
                return Result.failure(IllegalStateException("Both devices must be paired and authorized before live streaming."))
            }
            streamSessionsCol(uid).document(sessionId).set(
                mapOf(
                    "userId" to uid,
                    "viewerDeviceId" to viewerDevice.deviceId,
                    "viewerDeviceName" to viewerDevice.name.take(60),
                    "sharerDeviceId" to sharerDeviceId,
                    "sharerDeviceName" to sharerDeviceName.take(60),
                    "status" to "REQUESTED",
                    "qualityPreset" to qualityPreset.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(
                userId = uid,
                title = "Live stream requested",
                deviceName = sharerDeviceName,
                detail = "${viewerDevice.name} requested live screen share (${qualityPreset.label}). Waiting for explicit approval.",
                category = ActivityCategory.SESSION,
                outcome = ActivityOutcome.INFO
            )
            Result.success(sessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStreamOffer(userId: String, sessionId: String, offerSdp: String): Result<Unit> {
        val path = "users/$userId/streamSessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            streamSessionsCol(uid).document(sessionId).update(
                mapOf(
                    "offerSdp" to offerSdp.take(32768),
                    "status" to "CONNECTING",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStreamAnswer(userId: String, sessionId: String, answerSdp: String): Result<Unit> {
        val path = "users/$userId/streamSessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            streamSessionsCol(uid).document(sessionId).update(
                mapOf(
                    "answerSdp" to answerSdp.take(32768),
                    "status" to "LIVE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStreamStatus(
        userId: String,
        sessionId: String,
        status: String,
        errorMessage: String? = null
    ): Result<Unit> {
        val path = "users/$userId/streamSessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            val ref = streamSessionsCol(uid).document(sessionId)
            val snap = ref.get().await()
            val current = snap.getString("status")
            if (current in listOf("STOPPED", "REJECTED", "FAILED")) {
                return Result.success(Unit) // Terminal state already locked
            }
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (errorMessage != null) {
                updates["errorMessage"] = errorMessage.take(240)
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        userId: String,
        sessionId: String,
        subcollection: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val path = "users/$userId/streamSessions/$sessionId/$subcollection"
        return try {
            val uid = requireUserId(userId)
            streamSessionsCol(uid).document(sessionId).collection(subcollection).document().set(
                mapOf(
                    "userId" to uid,
                    "sdpMid" to sdpMid.take(128),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 16),
                    "candidate" to candidate.take(2048),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Activity Audit Log ----

    suspend fun logActivity(
        userId: String,
        title: String,
        deviceName: String,
        detail: String,
        category: ActivityCategory,
        outcome: ActivityOutcome
    ): Result<Unit> {
        val path = "users/$userId/activityLogs"
        return try {
            val uid = requireUserId(userId)
            logsCol(uid).document().set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().take(100),
                    "deviceName" to deviceName.trim().take(60),
                    "detail" to detail.trim().take(240),
                    "category" to category.name,
                    "outcome" to outcome.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun logFlowErrorAndRethrow(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exToLog = firestoreError ?: (error as? Exception)
        if (exToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exToLog, op, path)
        }
        throw error
    }
}
