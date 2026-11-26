package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.helios.data.AuditBaselineEntity
import com.example.helios.sensory.StagedMediaItem
import com.example.ui.DrawerAuditUiState
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.BackgroundCanvas
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PeachContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.QuarantineCrimsonBg
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopDrawerAuditSheet(
    auditState: DrawerAuditUiState,
    latestBaseline: AuditBaselineEntity?,
    ring0Count: Int,
    ring1Count: Int,
    resolveFile: (String) -> File,
    onDismiss: () -> Unit,
    onStageUris: (List<Uri>, String) -> Unit,
    onStageCameraBytes: (ByteArray, String) -> Unit,
    onToggleHudOverlay: (Boolean) -> Unit,
    onRunAudit: (StagedMediaItem, String, String) -> Unit,
    onPinMorningBaseline: () -> Unit,
    onGenerateLostToolsReport: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var bayOrBoxId by remember { mutableStateOf("Bay-1") }
    var drawerNumber by remember { mutableStateOf("D1") }
    var selectedPath by remember { mutableStateOf<String?>(null) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var cameraPermissionError by remember { mutableStateOf<String?>(null) }

    val selectedItem = remember(auditState.stagedItems, selectedPath) {
        auditState.stagedItems.firstOrNull { it.virtualPath == selectedPath }
            ?: auditState.stagedItems.firstOrNull()
    }

    LaunchedEffect(auditState.stagedItems) {
        if (selectedPath == null && auditState.stagedItems.isNotEmpty()) {
            selectedPath = auditState.stagedItems.first().virtualPath
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onStageUris(uris, "Photo Picker")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionError = null
            showCameraScanner = true
        } else {
            cameraPermissionError = "Camera permission is required for live Drawer Pause keyframe capture. You can still pick photos or videos with zero permissions."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shop Tool Drawer Audit",
                        style = MaterialTheme.typography.headlineMedium,
                        color = PrimaryTeal
                    )
                    Text(
                        text = "Zero-permission Photo Picker, CameraX Drawer Pause keyframes & 9-Col BLAKE3 Diff",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Drawer Audit")
                }
            }

            // Bay / Box & Drawer Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = bayOrBoxId,
                    onValueChange = { bayOrBoxId = it },
                    label = { Text("Bay / Box ID") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_bay_input")
                )
                OutlinedTextField(
                    value = drawerNumber,
                    onValueChange = { drawerNumber = it },
                    label = { Text("Drawer #") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("drawer_number_input")
                )
            }

            // Capture Controls: Photo Picker + CameraX Drawer Pause
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_drawer_media_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp), tint = PrimaryTeal)
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Media")
                }

                Button(
                    onClick = {
                        if (showCameraScanner) {
                            showCameraScanner = false
                        } else {
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                cameraPermissionError = null
                                showCameraScanner = true
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showCameraScanner) AccentPeach else SecondaryAzure
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("toggle_camera_scanner_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showCameraScanner) "Close Cam" else "Drawer Cam")
                }
            }

            if (!cameraPermissionError.isNullOrBlank()) {
                Surface(
                    color = PeachContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, AccentPeach),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cameraPermissionError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Active CameraX Drawer Pause Keyframe Capture Panel
            if (showCameraScanner) {
                DrawerPauseCameraPanel(
                    hudEnabled = auditState.hudOverlayEnabled,
                    ring0Count = ring0Count,
                    ring1Count = ring1Count,
                    lastCid = selectedItem?.cidPrefix12 ?: "standby",
                    lastRoute = selectedItem?.routeLabel ?: "MRL 256-D Ready",
                    onToggleHud = onToggleHudOverlay,
                    onCapturedJpeg = { bytes ->
                        onStageCameraBytes(bytes, "$bayOrBoxId · Drawer $drawerNumber")
                    }
                )
            }

            // Staged Keyframes Strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Staged Keyframes (${auditState.stagedItems.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (selectedItem != null) {
                        Text(
                            text = "blake3:${selectedItem.cidPrefix12}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedEmerald
                        )
                    }
                }

                if (auditState.stagedItems.isEmpty()) {
                    Surface(
                        color = SurfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No keyframes staged yet. Pick shop drawer photos/videos, use Android Share -> Helios Agent, or pause over an open drawer with Drawer Cam.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(auditState.stagedItems, key = { it.virtualPath }) { item ->
                            val isSelected = selectedItem?.virtualPath == item.virtualPath
                            val border = if (isSelected) BorderStroke(2.dp, PrimaryTeal) else BorderStroke(1.dp, HairlineBorder)
                            Surface(
                                color = if (isSelected) TealContainer.copy(alpha = 0.45f) else SurfaceCard,
                                shape = MaterialTheme.shapes.small,
                                border = border,
                                modifier = Modifier
                                    .width(136.dp)
                                    .clickable { selectedPath = item.virtualPath }
                            ) {
                                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AsyncImage(
                                        model = resolveFile(item.virtualPath),
                                        contentDescription = "Staged keyframe ${item.label}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(82.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SurfaceContainer)
                                    )
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.cidPrefix12} · ${item.routeLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryAzure,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Gemini 4 Vision Audit CTA
            Button(
                onClick = {
                    selectedItem?.let { onRunAudit(it, bayOrBoxId, drawerNumber) }
                },
                enabled = selectedItem != null && !auditState.isAuditing,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("run_drawer_vision_audit_button")
            ) {
                if (auditState.isAuditing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Auditing Drawer with Gemini 4…")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Run Gemini 4 Vision Audit -> tool_audit.csv")
                }
            }

            HorizontalDivider(color = HairlineBorder)

            // Two-Pass R1 Inventory Diff Section
            Surface(
                color = SurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Two-Pass R1 Inventory Diff",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    if (latestBaseline != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                text = "${latestBaseline.label} · ${latestBaseline.itemCount} tools · R1:${latestBaseline.r1RootHex}",
                                style = MaterialTheme.typography.labelSmall,
                                color = VerifiedEmerald
                            )
                        }
                    } else {
                        Text(
                            text = "No Morning R1 Baseline pinned yet. Audit a drawer first, then pin the Morning pass before running an Afternoon diff.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPinMorningBaseline,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pin_morning_baseline_button")
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryTeal)
                            Spacer(Modifier.width(6.dp))
                            Text("Pin Morning R1")
                        }
                        Button(
                            onClick = onGenerateLostToolsReport,
                            enabled = latestBaseline != null,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPeach),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("diff_lost_tools_button")
                        ) {
                            Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Afternoon Diff")
                        }
                    }
                }
            }

            if (!auditState.statusMessage.isNullOrBlank()) {
                val isErr = auditState.statusMessage.contains("error", ignoreCase = true)
                Surface(
                    color = if (isErr) QuarantineCrimsonBg else VerifiedEmeraldBg,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isErr) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isErr) QuarantineCrimson else VerifiedEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = auditState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) QuarantineCrimson else VerifiedEmerald
                        )
                    }
                }
            }

            if (auditState.lostRows.isNotEmpty()) {
                Surface(
                    color = QuarantineCrimsonBg,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, QuarantineCrimson),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Flagged Missing / Loaned Tools (${auditState.lostRows.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = QuarantineCrimson
                        )
                        auditState.lostRows.take(5).forEach { row ->
                            Text(
                                text = "• ${row.bayOrBoxId} ${row.drawerNumber}: ${row.toolName} (${row.sizeOrSpec}) — ${row.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Done")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DrawerPauseCameraPanel(
    hudEnabled: Boolean,
    ring0Count: Int,
    ring1Count: Int,
    lastCid: String,
    lastRoute: String,
    onToggleHud: (Boolean) -> Unit,
    onCapturedJpeg: (ByteArray) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var pauseProgress by remember { mutableFloatStateOf(0f) }
    var motionDelta by remember { mutableFloatStateOf(0f) }
    var isTakingPhoto by remember { mutableStateOf(false) }

    fun fireCapture() {
        if (isTakingPhoto) return
        isTakingPhoto = true
        val mainExecutor = ContextCompat.getMainExecutor(context)
        imageCapture.takePicture(
            mainExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val buffer = image.planes.firstOrNull()?.buffer
                        if (buffer != null) {
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            onCapturedJpeg(bytes)
                        }
                    } finally {
                        image.close()
                        isTakingPhoto = false
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isTakingPhoto = false
                }
            }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var boundProvider: ProcessCameraProvider? = null

        var prevLumaSamples: IntArray? = null
        var stableStartMs = 0L
        var capturedThisPause = false
        var lastCaptureMs = 0L

        val analyzer = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build().apply {
                setAnalyzer(analysisExecutor) { image ->
                    try {
                        val yPlane = image.planes.firstOrNull()?.buffer
                        if (yPlane != null) {
                            val limit = yPlane.remaining()
                            val step = (limit / 256).coerceAtLeast(1)
                            val samples = IntArray(minOf(256, limit / step + 1))
                            var sIdx = 0
                            var pos = 0
                            while (pos < limit && sIdx < samples.size) {
                                samples[sIdx++] = yPlane.get(pos).toInt() and 0xFF
                                pos += step
                            }

                            val prev = prevLumaSamples
                            val delta = if (prev != null && prev.size == samples.size && samples.isNotEmpty()) {
                                var sumDiff = 0
                                for (i in 0 until sIdx) {
                                    sumDiff += abs(samples[i] - prev[i])
                                }
                                sumDiff.toFloat() / sIdx.coerceAtLeast(1)
                            } else {
                                12f
                            }
                            prevLumaSamples = samples

                            val now = System.currentTimeMillis()
                            if (delta > 11f) {
                                stableStartMs = 0L
                                capturedThisPause = false
                            } else if (delta < 7.5f) {
                                if (stableStartMs == 0L) stableStartMs = now
                            }

                            val progress = if (stableStartMs > 0L) {
                                ((now - stableStartMs).toFloat() / 1000f).coerceIn(0f, 1f)
                            } else {
                                0f
                            }

                            if (progress >= 1f && !capturedThisPause && (now - lastCaptureMs) > 3000L) {
                                capturedThisPause = true
                                lastCaptureMs = now
                                mainExecutor.execute { fireCapture() }
                            }

                            mainExecutor.execute {
                                motionDelta = delta
                                pauseProgress = progress
                            }
                        }
                    } finally {
                        image.close()
                    }
                }
            }

        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                boundProvider = provider
                val preview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                    analyzer
                )
            }
        }, mainExecutor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    Surface(
        color = BackgroundCanvas,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SecondaryAzure),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
                if (hudEnabled) {
                    Surface(
                        color = SurfaceCard.copy(alpha = 0.88f),
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "R0:$ring0Count · R1:$ring1Count · $lastRoute · blake3:$lastCid",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryTeal,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    color = SurfaceCard.copy(alpha = 0.88f),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (pauseProgress >= 0.99f) "Drawer Pause Locked!" else "Hold steady 1s (${(pauseProgress * 100).toInt()}% · Δ${"%.1f".format(motionDelta)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pauseProgress >= 0.99f) VerifiedEmerald else SecondaryAzure,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { pauseProgress },
                color = if (pauseProgress >= 0.99f) VerifiedEmerald else PrimaryTeal,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = hudEnabled,
                    onClick = { onToggleHud(!hudEnabled) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TealContainer,
                        selectedLabelColor = PrimaryTeal
                    ),
                    leadingIcon = {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Telemetry HUD") }
                )
                Button(
                    onClick = { fireCapture() },
                    enabled = !isTakingPhoto,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("snap_drawer_keyframe_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Snap Frame")
                }
            }
        }
    }
}
