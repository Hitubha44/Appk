package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.PhaseNoticeCard
import com.example.ui.components.SubScreenTopBar
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

@Composable
fun QrScannerScreen(
    isPairingBusy: Boolean,
    onBack: () -> Unit,
    onPairApproved: (code: String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val scanTransition = rememberInfiniteTransition(label = "qr_scan_beam")
    val beamProgress by scanTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beam_y"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubScreenTopBar(
                title = "QR Code Scanner",
                subtitle = "REAL CAMERAX + ZXING SCANNER",
                onBack = onBack,
                actions = {
                    if (hasCameraPermission) {
                        IconButton(
                            onClick = {
                                torchOn = !torchOn
                                cameraRef?.cameraControl?.enableTorch(torchOn)
                            },
                            modifier = Modifier.testTag("qr_torch_toggle")
                        ) {
                            Icon(
                                imageVector = if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = "Toggle flashlight",
                                tint = if (torchOn) Color(0xFFFFB020) else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF060B15)),
                contentAlignment = Alignment.Center
            ) {
                if (hasCameraPermission) {
                    CameraQrPreview(
                        onQrDecoded = { payload ->
                            val extracted = extractPairingCode(payload)
                            if (extracted != null && !showConfirmDialog) {
                                manualCode = extracted
                                showConfirmDialog = true
                            }
                        },
                        onCameraBound = { cameraRef = it }
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Camera permission required",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Grant Camera permission to scan pairing QR codes directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB5CAE8)
                        )
                        OutlinedButton(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.height(48.dp).testTag("request_camera_permission"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF))
                        ) {
                            Text("Enable Camera Scanner", color = Color(0xFF00E5FF))
                        }
                    }
                }

                // Corner brackets & animated beam overlay
                Canvas(modifier = Modifier.size(196.dp)) {
                    val cornerLen = 28.dp.toPx()
                    val stroke = 3.5.dp.toPx()
                    val accent = Color(0xFF00E5FF)

                    drawLine(accent, Offset(0f, 0f), Offset(cornerLen, 0f), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(0f, 0f), Offset(0f, cornerLen), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(size.width, 0f), Offset(size.width - cornerLen, 0f), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(size.width, 0f), Offset(size.width, cornerLen), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(0f, size.height), Offset(cornerLen, size.height), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(0f, size.height), Offset(0f, size.height - cornerLen), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(size.width, size.height), Offset(size.width - cornerLen, size.height), stroke, StrokeCap.Round)
                    drawLine(accent, Offset(size.width, size.height), Offset(size.width, size.height - cornerLen), stroke, StrokeCap.Round)

                    if (hasCameraPermission) {
                        val y = size.height * beamProgress
                        drawLine(
                            brush = Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent)),
                            start = Offset(8.dp.toPx(), y),
                            end = Offset(size.width - 8.dp.toPx(), y),
                            strokeWidth = 3.dp.toPx()
                        )
                    }
                }
            }

            PhaseNoticeCard(
                title = "Two-Device Approval Required",
                message = "Camera access is used only to read pairing QR codes (never stored). Both phones must explicitly tap Approve before pairing finishes."
            )

            // Manual Pairing Code Fallback
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Or Enter 6-Digit Code Manually", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = manualCode,
                        onValueChange = { input -> manualCode = input.filter { it.isDigit() }.take(6) },
                        label = { Text("6-Digit Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("manual_pairing_input")
                    )
                    Button(
                        onClick = { showConfirmDialog = true },
                        enabled = manualCode.length == 6 && !isPairingBusy,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_pair_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        if (isPairingBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Review & Approve Pairing", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            icon = {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            },
            title = { Text("Approve Pairing Code?") },
            text = {
                Text("Submit explicit approval from THIS phone for pairing code #$manualCode? Pairing finishes only after the host device also taps Approve.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onPairApproved(manualCode)
                    },
                    modifier = Modifier.testTag("dialog_confirm_pair")
                ) {
                    Text("Approve Pairing")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CameraQrPreview(
    onQrDecoded: (String) -> Unit,
    onCameraBound: (Camera) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember { MultiFormatReader() }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imgAnalysis ->
                        imgAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            decodeQrFromProxy(imageProxy, reader)?.let { text ->
                                ContextCompat.getMainExecutor(ctx).execute { onQrDecoded(text) }
                            }
                            imageProxy.close()
                        }
                    }
                try {
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                    onCameraBound(cam)
                } catch (_: Exception) {
                    // Graceful fallback when running without camera hardware
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

private fun decodeQrFromProxy(image: ImageProxy, reader: MultiFormatReader): String? {
    return try {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val source = PlanarYUVLuminanceSource(
            bytes,
            plane.rowStride,
            image.height,
            0,
            0,
            image.width,
            image.height,
            false
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val result = reader.decodeWithState(bitmap)
        result?.text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}

private fun extractPairingCode(payload: String): String? {
    val clean = payload.trim()
    if (clean.startsWith("arm://pair/")) {
        val digits = clean.removePrefix("arm://pair/").filter { it.isDigit() }
        if (digits.length == 6) return digits
    }
    val onlyDigits = clean.filter { it.isDigit() }
    return if (onlyDigits.length == 6) onlyDigits else null
}
