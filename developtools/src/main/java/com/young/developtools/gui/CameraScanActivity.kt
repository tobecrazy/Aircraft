package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.young.developtools.R
import com.young.developtools.objectdetect.Detection
import com.young.developtools.objectdetect.MAX_CONFIDENCE_THRESHOLD
import com.young.developtools.objectdetect.MIN_CONFIDENCE_THRESHOLD
import com.young.developtools.objectdetect.objectLabelRes
import com.young.developtools.objectdetect.ObjectFrameAnalyzer
import com.young.developtools.ui.maxContentWidth
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.TextSubtle
import com.young.developtools.utils.DeveloperMode
import com.young.developtools.viewmodel.CameraScanUiState
import com.young.developtools.viewmodel.CameraScanViewModel
import com.young.developtools.viewmodel.ObjectScanUiState
import com.young.developtools.viewmodel.ScanLens
import com.young.developtools.viewmodel.ScanMode
import kotlin.math.roundToInt

/**
 * Debug-only live camera screen with two pipelines over one CameraX preview:
 * QR scanning through ML Kit, and everyday-object detection through YOLOv8n on
 * OpenCV DNN. The mode toggle swaps the analyzer and the bottom panel; the
 * overlay only exists in object mode.
 */
class CameraScanActivity : BaseAircraftActivity() {

    private lateinit var viewModel: CameraScanViewModel
    private lateinit var objectAnalyzer: ObjectFrameAnalyzer
    private var hasCameraPermission by mutableStateOf(false)

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.resetScan()
        } else {
            viewModel.setError(FoundationR.string.qr_code_tool_camera_permission_denied)
        }
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (!DeveloperMode.isEnabled(this)) {
            finish()
            return
        }
        viewModel = ViewModelProvider(this, CameraScanViewModel.Factory())[CameraScanViewModel::class.java]
    }

    override fun initializeUI() {
        enableEdgeToEdge()
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        // The detector outlives mode switches: reloading a 12 MB ONNX model on
        // every toggle would stall the first frame each time.
        objectAnalyzer = ObjectFrameAnalyzer(
            applicationContext,
            onFrame = viewModel::onObjectFrame,
            onLoading = viewModel::onObjectLoading,
            onError = viewModel::onObjectError,
            isPaused = { viewModel.uiState.value.objectScan.paused },
            mirrorHorizontally = { viewModel.uiState.value.lens == ScanLens.FRONT }
        )
        setContent {
            AircraftTheme {
                val uiState by viewModel.uiState.collectAsState()
                CameraScanScreen(
                    uiState = uiState,
                    hasCameraPermission = hasCameraPermission,
                    analyzer = objectAnalyzer,
                    onBarcodeDetected = viewModel::onBarcodeDetected,
                    onCameraError = { viewModel.setError(FoundationR.string.qr_code_tool_camera_error) },
                    onSwitchLens = viewModel::toggleLens,
                    onLensUnavailable = {
                        viewModel.useRearLens()
                        ThemedMessage.makeText(
                            this,
                            FoundationR.string.camera_scan_front_unavailable,
                            ThemedMessage.LENGTH_SHORT
                        ).show()
                    },
                    onGrantPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onOpenAppSettings = {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", packageName, null)
                            }
                        )
                    },
                    onCopy = ::copyScanResult,
                    onRescan = { viewModel.resetScan() },
                    onModeChange = viewModel::setMode,
                    onTogglePause = viewModel::toggleObjectPause,
                    onObjectConfidenceChange = { value ->
                        viewModel.setObjectConfidence(value)
                        objectAnalyzer.setConfidenceThreshold(value)
                    },
                    onObjectRetry = {
                        objectAnalyzer.retry()
                        viewModel.onObjectRetry()
                    },
                    onBack = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        // Let the lifecycle stop the camera first: a frame delivered after the
        // analyzer executor is shut down would be rejected inside CameraX.
        super.onDestroy()
        if (::objectAnalyzer.isInitialized) objectAnalyzer.shutdown()
    }

    private fun copyScanResult(result: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("QR Result", result))
        ThemedMessage.makeText(this, FoundationR.string.qr_code_tool_copied, ThemedMessage.LENGTH_SHORT).show()
    }
}

@Composable
private fun CameraScanScreen(
    uiState: CameraScanUiState,
    hasCameraPermission: Boolean,
    analyzer: ObjectFrameAnalyzer?,
    onBarcodeDetected: (String) -> Unit,
    onCameraError: () -> Unit,
    onSwitchLens: () -> Unit,
    onLensUnavailable: () -> Unit,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onCopy: (String) -> Unit,
    onRescan: () -> Unit,
    onModeChange: (ScanMode) -> Unit,
    onTogglePause: () -> Unit,
    onObjectConfidenceChange: (Float) -> Unit,
    onObjectRetry: () -> Unit,
    onBack: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(BackgroundDark)) {
        if (hasCameraPermission && uiState.errorRes == null && analyzer != null) {
            PreviewStage(
                mode = uiState.mode,
                frameAspect = uiState.objectScan.frameAspect
            ) {
                LivePreview(
                    locked = uiState.result != null,
                    lens = uiState.lens,
                    mode = uiState.mode,
                    analyzer = analyzer,
                    onBarcode = onBarcodeDetected,
                    onLensUnavailable = onLensUnavailable,
                    onCameraError = onCameraError,
                    modifier = Modifier.fillMaxSize()
                )
                if (uiState.mode == ScanMode.OBJECT) {
                    DetectionOverlay(
                        detections = uiState.objectScan.detections,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        ) {
            CameraScanHeader(
                onBack = onBack,
                showLensSwitch = hasCameraPermission &&
                    uiState.errorRes == null &&
                    uiState.result == null,
                lens = uiState.lens,
                onSwitchLens = onSwitchLens
            )
            if (hasCameraPermission && uiState.errorRes == null) {
                ModeToggle(
                    mode = uiState.mode,
                    onModeChange = onModeChange,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .maxContentWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasCameraPermission &&
                uiState.errorRes == null &&
                uiState.mode == ScanMode.QR &&
                uiState.result == null
            ) {
                Text(
                    text = stringResource(FoundationR.string.qr_code_tool_scan_hint),
                    color = TextSubtle,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .background(BackgroundDark.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            uiState.errorRes?.let { res ->
                ErrorCard(
                    message = stringResource(res),
                    primaryText = if (hasCameraPermission) {
                        stringResource(FoundationR.string.camera_scan_retry)
                    } else {
                        stringResource(FoundationR.string.camera_scan_open_settings)
                    },
                    // Retry clears the error so the preview rebinds; it must not
                    // re-request the camera permission the user already granted.
                    onPrimary = if (hasCameraPermission) onRescan else onOpenAppSettings
                )
            }

            if (!hasCameraPermission && uiState.errorRes == null) {
                ErrorCard(
                    message = stringResource(FoundationR.string.camera_scan_permission_hint),
                    primaryText = stringResource(FoundationR.string.camera_scan_grant),
                    onPrimary = onGrantPermission
                )
            }

            when (uiState.mode) {
                ScanMode.QR -> uiState.result?.let { result ->
                    ResultCard(
                        result = result,
                        onCopy = { onCopy(result) },
                        onRescan = onRescan
                    )
                }

                ScanMode.OBJECT -> if (hasCameraPermission && uiState.errorRes == null) {
                    ObjectStatusCard(
                        state = uiState.objectScan,
                        onTogglePause = onTogglePause,
                        onConfidenceChange = onObjectConfidenceChange,
                        onRetry = onObjectRetry
                    )
                }
            }
        }
    }
}

/**
 * Centers a stage whose aspect matches the upright analysis frame. In object
 * mode this is what keeps normalized detection coordinates aligned with the
 * FIT_CENTER preview; QR mode keeps the original full-bleed crop.
 */
@Composable
private fun PreviewStage(
    mode: ScanMode,
    frameAspect: Float,
    content: @Composable () -> Unit
) {
    if (mode == ScanMode.QR) {
        Box(Modifier.fillMaxSize()) { content() }
        return
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val aspect = frameAspect.takeIf { it.isFinite() && it > 0f } ?: (3f / 4f)
        val containerAspect = maxWidth.value / maxHeight.value
        val stageWidth: Dp
        val stageHeight: Dp
        if (containerAspect > aspect) {
            stageHeight = maxHeight
            stageWidth = maxHeight * aspect
        } else {
            stageWidth = maxWidth
            stageHeight = maxWidth / aspect
        }
        Box(Modifier.size(stageWidth, stageHeight)) { content() }
    }
}

@Composable
private fun CameraScanHeader(
    onBack: () -> Unit,
    showLensSwitch: Boolean,
    lens: ScanLens,
    onSwitchLens: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backDescription = stringResource(FoundationR.string.camera_scan_back)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(BackgroundDark.copy(alpha = 0.72f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Text(
                text = "←",
                color = AccentGreen,
                fontSize = 20.sp,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = backDescription
                }
            )
        }
        Text(
            text = stringResource(FoundationR.string.camera_scan_title),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .padding(start = 2.dp)
                .weight(1.0f)
                .maxContentWidth(),
            maxLines = 1
        )
        if (showLensSwitch) {
            val switchLabel = if (lens == ScanLens.BACK) {
                stringResource(FoundationR.string.camera_scan_front)
            } else {
                stringResource(FoundationR.string.camera_scan_rear)
            }
            val switchDescription = if (lens == ScanLens.BACK) {
                stringResource(FoundationR.string.camera_scan_switch_to_front)
            } else {
                stringResource(FoundationR.string.camera_scan_switch_to_rear)
            }
            // Use a content-sized clickable Row rather than IconButton: IconButton
            // forces a 48dp box that is too narrow for the glyph plus the label, which
            // wraps the two-character label onto a second line. Row wraps content and
            // keeps the label on a single line.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .testTag("btn_switch_camera")
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onSwitchLens)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    // Announce "switch to front/rear camera" as one unit instead of
                    // reading the glyph and the label separately.
                    .clearAndSetSemantics {
                        contentDescription = switchDescription
                    }
            ) {
                Text(text = "⇄", color = AccentGreen, fontSize = 14.sp)
                Text(
                    text = switchLabel,
                    color = AccentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ModeToggle(
    mode: ScanMode,
    onModeChange: (ScanMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BackgroundDark.copy(alpha = 0.72f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ModeChip(
            text = stringResource(FoundationR.string.camera_scan_mode_qr),
            selected = mode == ScanMode.QR,
            tag = "btn_mode_qr"
        ) { onModeChange(ScanMode.QR) }
        ModeChip(
            text = stringResource(FoundationR.string.camera_scan_mode_object),
            selected = mode == ScanMode.OBJECT,
            tag = "btn_mode_object"
        ) { onModeChange(ScanMode.OBJECT) }
    }
}

@Composable
private fun ModeChip(
    text: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Text(
        text = text,
        color = if (selected) BackgroundDark else AccentGreen,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) AccentGreen else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun LivePreview(
    locked: Boolean,
    lens: ScanLens,
    mode: ScanMode,
    analyzer: ObjectFrameAnalyzer,
    onBarcode: (String) -> Unit,
    onLensUnavailable: () -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val barcodeScanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }
    var controller by remember { mutableStateOf<LifecycleCameraController?>(null) }

    // FIT_CENTER in object mode keeps the full frame visible, so normalized
    // detection boxes line up with the preview instead of being cropped.
    LaunchedEffect(mode) {
        previewView.scaleType = if (mode == ScanMode.OBJECT) {
            PreviewView.ScaleType.FIT_CENTER
        } else {
            PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(locked, lens, mode) {
        if (locked) {
            controller?.unbind()
            previewView.controller = null
        } else {
            val activity = context as? ComponentActivity
            if (activity != null) {
                val selector = if (lens == ScanLens.FRONT) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val newController = LifecycleCameraController(context).apply {
                    setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                    cameraSelector = selector
                    imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    if (mode == ScanMode.OBJECT) {
                        // Both streams must share 4:3 so the stage aspect and the
                        // preview content are identical after rotation.
                        previewResolutionSelector = FOUR_THREE_SELECTOR
                        imageAnalysisResolutionSelector = ANALYSIS_SELECTOR
                        setImageAnalysisAnalyzer(analyzer.executor, analyzer)
                    } else {
                        setImageAnalysisAnalyzer(
                            ContextCompat.getMainExecutor(context),
                            MlKitAnalyzer(
                                listOf(barcodeScanner),
                                ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                                ContextCompat.getMainExecutor(context)
                            ) { result ->
                                val barcode = result?.getValue(barcodeScanner)?.firstOrNull()
                                    ?: return@MlKitAnalyzer
                                barcode.rawValue?.let(onBarcode)
                            }
                        )
                    }
                }
                // CameraX resolves an available lens for the selector itself; a bind
                // failure on the front lens usually means the device has none, so fall
                // back to the rear lens instead of tearing the preview down.
                runCatching { newController.bindToLifecycle(lifecycleOwner) }
                    .onSuccess {
                        controller = newController
                        previewView.controller = newController
                    }
                    .onFailure {
                        if (lens == ScanLens.FRONT) onLensUnavailable() else onCameraError()
                    }
            }
        }
        onDispose {
            controller?.unbind()
            previewView.controller = null
        }
    }

    AndroidView(modifier = modifier, factory = { previewView })

    DisposableEffect(lifecycleOwner) {
        onDispose {
            previewView.controller = null
            barcodeScanner.close()
        }
    }
}

/**
 * Draws one rounded box per detection plus a `label confidence%` chip. Colors
 * are derived from the class id so a category keeps its color across frames.
 */
@Composable
private fun DetectionOverlay(
    detections: List<Detection>,
    modifier: Modifier = Modifier
) {
    val labelPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            color = android.graphics.Color.rgb(15, 17, 24)
        }
    }
    // Resolve localized names outside the draw lambda: stringResource is composable.
    val localizedLabels = ArrayList<String>(detections.size)
    for (detection in detections) {
        val nameRes = objectLabelRes(detection.label)
        localizedLabels += if (nameRes != null) stringResource(nameRes) else detection.label
    }
    Canvas(modifier = modifier) {
        if (detections.isEmpty()) return@Canvas
        labelPaint.textSize = 11.sp.toPx()
        val metrics = labelPaint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        detections.forEachIndexed { index, detection ->
            val left = detection.left * size.width
            val top = detection.top * size.height
            val right = detection.right * size.width
            val bottom = detection.bottom * size.height
            if (right - left <= 0f || bottom - top <= 0f) return@forEachIndexed
            val color = detectionColor(detection.classId)
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )

            val label = "${localizedLabels[index]} ${(detection.confidence * 100).roundToInt()}%"
            val horizontalPadding = 4.dp.toPx()
            val labelWidth = labelPaint.measureText(label) + horizontalPadding * 2
            val labelHeight = textHeight + 2.dp.toPx()
            val labelLeft = left.coerceAtMost(size.width - labelWidth).coerceAtLeast(0f)
            // Prefer the chip above the box; drop it inside when the box hugs the top.
            val labelTop = if (top - labelHeight >= 0f) top - labelHeight else top
            drawRoundRect(
                color = color.copy(alpha = 0.9f),
                topLeft = Offset(labelLeft, labelTop),
                size = Size(labelWidth, labelHeight),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            drawIntoCanvas { canvas ->
                val baseline = labelTop + labelHeight / 2f - (metrics.ascent + metrics.descent) / 2f
                canvas.nativeCanvas.drawText(label, labelLeft + horizontalPadding, baseline, labelPaint)
            }
        }
    }
}

private fun detectionColor(classId: Int): Color =
    Color.hsv((classId * 47f) % 360f, 0.72f, 1f)

@Composable
private fun ObjectStatusCard(
    state: ObjectScanUiState,
    onTogglePause: () -> Unit,
    onConfidenceChange: (Float) -> Unit,
    onRetry: () -> Unit
) {
    state.errorRes?.let { res ->
        ErrorCard(
            message = stringResource(res),
            primaryText = stringResource(FoundationR.string.camera_scan_retry),
            onPrimary = onRetry
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BackgroundDark.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
            .border(1.dp, AccentGreen.copy(alpha = 0.27f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.loading) {
            Text(
                text = stringResource(FoundationR.string.camera_scan_object_loading),
                color = TextSubtle,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            return@Column
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (state.detections.isEmpty()) {
                    stringResource(FoundationR.string.camera_scan_object_empty)
                } else {
                    stringResource(
                        FoundationR.string.camera_scan_object_stats,
                        state.detections.size,
                        state.fps,
                        state.inferenceMs
                    )
                },
                color = AccentGreen,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            Button(
                onClick = onTogglePause,
                modifier = Modifier.heightIn(min = 40.dp).testTag("btn_object_pause"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen.copy(alpha = 0.18f),
                    contentColor = AccentGreen
                )
            ) {
                Text(
                    text = stringResource(
                        if (state.paused) {
                            FoundationR.string.camera_scan_object_resume
                        } else {
                            FoundationR.string.camera_scan_object_pause
                        }
                    ),
                    fontSize = 12.sp
                )
            }
        }
        Text(
            text = stringResource(FoundationR.string.camera_scan_object_threshold, state.confidenceThreshold),
            color = TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
        Slider(
            value = state.confidenceThreshold,
            onValueChange = onConfidenceChange,
            valueRange = MIN_CONFIDENCE_THRESHOLD..MAX_CONFIDENCE_THRESHOLD,
            steps = 11,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("slider_object_threshold"),
            colors = SliderDefaults.colors(
                thumbColor = AccentGreen,
                activeTrackColor = AccentGreen,
                inactiveTrackColor = AccentGreen.copy(alpha = 0.24f)
            )
        )
        Text(
            text = stringResource(FoundationR.string.camera_scan_object_hint),
            color = TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ErrorCard(
    message: String,
    primaryText: String,
    onPrimary: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BackgroundDark.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
            .border(1.dp, AccentGreen.copy(alpha = 0.27f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = message,
            color = TextSubtle,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Button(
            onClick = onPrimary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_scan_recovery"),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = BackgroundDark
            )
        ) {
            Text(primaryText, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ResultCard(
    result: String,
    onCopy: () -> Unit,
    onRescan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BackgroundDark.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
            .border(1.dp, AccentGreen.copy(alpha = 0.27f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(FoundationR.string.qr_code_tool_scan_result_label),
            color = AccentGreen.copy(alpha = 0.6f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        SelectionContainer {
            Text(
                text = result,
                color = AccentGreen,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onCopy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_copy_scan_result"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = BackgroundDark
                )
            ) {
                Text(stringResource(FoundationR.string.qr_code_tool_copy_result), fontSize = 13.sp)
            }
            Button(
                onClick = onRescan,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_rescan"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen.copy(alpha = 0.18f),
                    contentColor = AccentGreen
                )
            ) {
                Text(stringResource(FoundationR.string.camera_scan_rescan), fontSize = 13.sp)
            }
        }
    }
}

// 640x480 analysis keeps YUV conversion cheap; the preview pins 4:3 to match.
private val ANALYSIS_SELECTOR: ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .setResolutionStrategy(
        ResolutionStrategy(
            android.util.Size(640, 480),
            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
        )
    )
    .build()

private val FOUR_THREE_SELECTOR: ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

@Preview(name = "Camera scan permission", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 860)
@Composable
private fun CameraScanPermissionPreview() {
    AircraftTheme {
        CameraScanScreen(
            uiState = CameraScanUiState(),
            hasCameraPermission = false,
            analyzer = null,
            onBarcodeDetected = {},
            onCameraError = {},
            onSwitchLens = {},
            onLensUnavailable = {},
            onGrantPermission = {},
            onOpenAppSettings = {},
            onCopy = {},
            onRescan = {},
            onModeChange = {},
            onTogglePause = {},
            onObjectConfidenceChange = {},
            onObjectRetry = {},
            onBack = {}
        )
    }
}

@Preview(name = "Camera scan result", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 860)
@Composable
private fun CameraScanResultPreview() {
    AircraftTheme {
        CameraScanScreen(
            uiState = CameraScanUiState(result = "https://example.com/a?b=1"),
            hasCameraPermission = true,
            analyzer = null,
            onBarcodeDetected = {},
            onCameraError = {},
            onSwitchLens = {},
            onLensUnavailable = {},
            onGrantPermission = {},
            onOpenAppSettings = {},
            onCopy = {},
            onRescan = {},
            onModeChange = {},
            onTogglePause = {},
            onObjectConfidenceChange = {},
            onObjectRetry = {},
            onBack = {}
        )
    }
}

@Preview(name = "Camera scan objects", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 860)
@Composable
private fun CameraScanObjectsPreview() {
    AircraftTheme {
        CameraScanScreen(
            uiState = CameraScanUiState(
                mode = ScanMode.OBJECT,
                objectScan = ObjectScanUiState(
                    detections = listOf(
                        Detection("cup", 41, 0.91f, 0.12f, 0.35f, 0.48f, 0.72f),
                        Detection("book", 73, 0.77f, 0.55f, 0.55f, 0.92f, 0.8f)
                    ),
                    fps = 6.4f,
                    inferenceMs = 148
                )
            ),
            hasCameraPermission = true,
            analyzer = null,
            onBarcodeDetected = {},
            onCameraError = {},
            onSwitchLens = {},
            onLensUnavailable = {},
            onGrantPermission = {},
            onOpenAppSettings = {},
            onCopy = {},
            onRescan = {},
            onModeChange = {},
            onTogglePause = {},
            onObjectConfidenceChange = {},
            onObjectRetry = {},
            onBack = {}
        )
    }
}