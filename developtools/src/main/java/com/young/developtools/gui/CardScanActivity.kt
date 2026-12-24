package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.common.InputImage
import com.young.developtools.R
import com.young.developtools.data.BankCard
import com.young.developtools.data.BankCardDetails
import com.young.developtools.data.CardExpiry
import com.young.developtools.data.CardNetwork
import com.young.developtools.data.CardType
import com.young.developtools.data.IdCardEmblem
import com.young.developtools.data.IdCardPortrait
import com.young.developtools.data.IssuerBank
import com.young.developtools.data.PartialCardNumber
import com.young.developtools.data.ScanHint
import com.young.developtools.data.cardNetworks
import com.young.developtools.ui.maxContentWidth
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.HeaderBackground
import com.young.developtools.ui.theme.TextBright
import com.young.developtools.ui.theme.TextSubtle
import com.young.developtools.utils.DeveloperMode
import com.young.developtools.utils.GemmaCardReader
import com.young.developtools.utils.ImagePreprocessor
import com.young.developtools.utils.ImageQuality
import com.young.ondeviceai.gui.OnDeviceAiSettingsActivity
import com.young.developtools.viewmodel.AiModelStatus
import com.young.developtools.viewmodel.CardScanUiState
import com.young.developtools.viewmodel.CardScanViewModel
import com.young.developtools.viewmodel.ScanLens
import com.young.developtools.viewmodel.StillPhase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds
import android.util.Size as CameraSize

/** Keep most of the preview in either dimension so the card number stays inside the OCR crop. */
private const val ROI_SCALE = 0.92f

/** OCR input width ceiling: enough for digits, cheap on low-end devices. */
private const val OCR_MAX_WIDTH = 1600

private const val FRAME_INTERVAL_MS = 180L

/**
 * Debug-only live card scanner: CameraX preview + ML Kit Text Recognition v2
 * (Latin for bank cards, bundled Chinese for ID cards), Luhn / GB 11643 checks
 * and cross-frame confirmation. Gallery images go through the same parsers,
 * then fall back to an on-device Gemma model ([GemmaCardReader]) when OCR
 * finds no valid card. On-device only — results are never stored or uploaded.
 */
class CardScanActivity : BaseAircraftActivity() {

    private lateinit var viewModel: CardScanViewModel
    private var clearClipboardJob: Job? = null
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

    // OpenDocument opens the system file browser, so any folder holding an image is
    // reachable; the media-store photo picker only lists indexed gallery albums.
    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            // Picker cancelled: nothing to read, so live scanning resumes.
            viewModel.cancelImagePick()
            return@registerForActivityResult
        }
        viewModel.setImageRecognitionInProgress(true)
        runCatching {
            // Cap long side at 2048 px: uncapped decode of a 48 MP photo needs ~400 MB.
            // Two-pass sample-size mirrors QRCodeToolActivity's downscale guard.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 2048)
            }
            val bitmap = contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            } ?: error("Could not decode selected image")
            // ML Kit does not apply EXIF orientation for bitmap input — a sideways photo
            // yields no text. Rotate the pixels to landscape ourselves (a card is wider
            // than tall) so OCR lines read correctly.
            val rotationDegrees = readExifRotationDegrees(uri)
            val landscape = ImagePreprocessor.rotateToLandscape(bitmap, rotationDegrees)
            val prepared = if (viewModel.uiState.value.cardType == CardType.BANK_CARD) {
                ImagePreprocessor.enforceMaxLongSide(landscape, maxLongSide = 2048)
            } else {
                ImagePreprocessor.enhanceForOcr(landscape)
            }
            // Ownership of the prepared bitmap transfers to the ViewModel, which
            // recycles it after recognition — recycling here would race the async
            // ML Kit call and the native pipeline would fail to lock pixels.
            if (prepared !== landscape) landscape.recycle()
            if (landscape !== bitmap) bitmap.recycle()
            viewModel.recognizeImage(InputImage.fromBitmap(prepared, 0), prepared)
        }.onFailure {
            // A file that cannot even be decoded must not leave the preview off.
            viewModel.resumeLiveAfterImageRead(FoundationR.string.card_scan_error)
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        var longSide = max(width, height)
        while (longSide > maxDimension * 2 && sampleSize < 32) {
            longSide /= 2
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun readExifRotationDegrees(uri: Uri): Int {
        return runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (!DeveloperMode.isEnabled(this)) {
            finish()
            return
        }
        viewModel = ViewModelProvider(
            this,
            CardScanViewModel.Factory(GemmaCardReader(applicationContext))
        )[CardScanViewModel::class.java]
    }

    override fun onResume() {
        super.onResume()
        // A model may have been imported or deleted on the settings screen meanwhile.
        if (::viewModel.isInitialized) viewModel.refreshAiModel()
    }

    override fun initializeUI() {
        enableEdgeToEdge()
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        setContent {
            AircraftTheme {
                val uiState by viewModel.uiState.collectAsState()
                LaunchedEffect(uiState.messageRes) {
                    uiState.messageRes?.let { res ->
                        ThemedMessage.makeText(this@CardScanActivity, res, ThemedMessage.LENGTH_SHORT).show()
                        viewModel.consumeMessage()
                    }
                }
                CardScanScreen(
                    uiState = uiState,
                    hasCameraPermission = hasCameraPermission,
                    onSelectType = viewModel::selectCardType,
                    onFrame = viewModel::recognizeFrame,
                    onStill = viewModel::recognizeStill,
                    onStillFailed = viewModel::onStillCaptureFailed,
                    onHint = viewModel::setHint,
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
                    onPickImage = {
                        // Live scanning stops before the picker opens, so it is not
                        // running again when the picked image comes back.
                        viewModel.startImagePick()
                        imagePickerLauncher.launch(arrayOf("image/*"))
                    },
                    onManageAiModel = {
                        startActivity(Intent(this, OnDeviceAiSettingsActivity::class.java))
                    },
                    onCopy = ::copySensitiveText,
                    onCompletePartial = viewModel::completePartialBankCard,
                    onRescan = { viewModel.resetScan() },
                    onBack = { finish() }
                )
            }
        }
    }

    private fun copySensitiveText(text: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        // Mark sensitive so keyboard / synced clipboard clients hide it; clear after 60 s.
        clipboard.setPrimaryClip(
            ClipData.newPlainText("Card scan result", text).apply {
                description.extras?.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        )
        clearClipboardJob?.cancel()
        clearClipboardJob = lifecycleScope.launch {
            delay(60_000.milliseconds)
            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        }
        ThemedMessage.makeText(this, FoundationR.string.qr_code_tool_copied, ThemedMessage.LENGTH_SHORT).show()
    }
}


@Composable
private fun CardScanScreen(
    uiState: CardScanUiState,
    hasCameraPermission: Boolean,
    onSelectType: (CardType) -> Unit,
    onFrame: (Bitmap) -> Unit,
    onStill: (Bitmap) -> Unit,
    onStillFailed: () -> Unit,
    onHint: (ScanHint?) -> Unit,
    onCameraError: () -> Unit,
    onSwitchLens: () -> Unit,
    onLensUnavailable: () -> Unit,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPickImage: () -> Unit,
    onManageAiModel: () -> Unit,
    onCopy: (String) -> Unit,
    onCompletePartial: (String) -> Boolean,
    onRescan: () -> Unit,
    onBack: () -> Unit
) {
    val awaitingCompletion = uiState.partialBankCard != null
    // The preview stops once the still is in hand and is read; it resumes if that read fails.
    val recognizingStill = uiState.stillPhase == StillPhase.RECOGNIZING
    // A pick request first takes the preview (and its camera) out of the
    // composition, and only the frame after that opens the picker. Launching
    // from the click handler races that disposal: the camera is still bound
    // while the picked image is decoded and read, and CameraX reopens it when
    // the picker closes.
    var pickPending by remember { mutableStateOf(false) }
    val scanning = hasCameraPermission && uiState.errorRes == null && !uiState.hasResult &&
        !awaitingCompletion && !recognizingStill && !uiState.isGalleryScan && !pickPending
    val idle = !scanning && !uiState.hasResult && !awaitingCompletion && !recognizingStill
    val view = LocalView.current
    val successTone = remember { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var topBarHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    DisposableEffect(successTone) {
        onDispose { successTone.release() }
    }
    LaunchedEffect(uiState.hasResult) {
        if (uiState.hasResult) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            successTone.startTone(ToneGenerator.TONE_PROP_ACK, SUCCESS_TONE_DURATION_MS)
        }
    }
    // Runs after the preview has been disposed, so the camera is already off
    // when the picker opens and stays off while the picked image is read.
    LaunchedEffect(pickPending) {
        if (pickPending) onPickImage()
    }
    // The picker was cancelled or the user went back to live scanning.
    LaunchedEffect(uiState.isGalleryScan) {
        if (!uiState.isGalleryScan) pickPending = false
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BackgroundDark)) {
        val scanFrameBottom = maxHeight / 2 + minOf(maxWidth, maxHeight) * (SCAN_FRAME_SCALE / 2f)
        val footerMaxHeight = (maxHeight - scanFrameBottom).coerceAtLeast(0.dp)
        if (scanning) {
            LivePreview(
                lens = uiState.lens,
                torchEnabled = torchEnabled,
                captureRequest = uiState.stillCaptureRequest,
                onFrame = onFrame,
                onStill = onStill,
                onStillFailed = onStillFailed,
                onHint = onHint,
                onFlashAvailability = { available ->
                    hasFlashUnit = available
                    if (!available) torchEnabled = false
                },
                onLensUnavailable = onLensUnavailable,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (scanning || idle) {
            // Without a live camera the frame stays as a dashed placeholder.
            ScanFrameOverlay(
                active = scanning,
                warning = scanning && uiState.hint != null,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (scanning) {
            ShutterFlash(captureRequest = uiState.stillCaptureRequest, modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BackgroundDark.copy(alpha = 0.94f),
                            BackgroundDark.copy(alpha = 0.7f),
                            Color.Transparent
                        )
                    )
                )
                // Measure the whole bar: with the callback after the padding
                // modifiers it reported the content height only, so the scroll
                // area below started above the bar and its content covered it.
                .onSizeChanged { topBarHeight = with(density) { it.height.toDp() } }
                .statusBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            CardScanHeader(
                onBack = onBack,
                showLensSwitch = scanning,
                lens = uiState.lens,
                onSwitchLens = onSwitchLens,
                showTorchSwitch = scanning && hasFlashUnit,
                torchEnabled = torchEnabled,
                onToggleTorch = { torchEnabled = !torchEnabled }
            )
            ModeSelector(
                selected = uiState.cardType,
                onSelect = onSelectType,
                modifier = Modifier
                    .maxContentWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Space below the scan frame, minus what the Pick button and navigation bar
        // take; at least one status row stays visible on short windows.
        // The keyboard (for completing a partial number) lifts the footer like the navigation bar does.
        val navigationBarHeight = maxOf(
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        )
        val footerViewportHeight = (footerMaxHeight - PICK_BUTTON_RESERVE - navigationBarHeight)
            .coerceAtLeast(MIN_FOOTER_VIEWPORT)
        // With the camera stopped, a result (and its captured image) may use
        // everything between the header and the Pick button, scrolling beyond.
        val resultViewportHeight = (maxHeight - topBarHeight - PICK_BUTTON_RESERVE - navigationBarHeight)
            .coerceAtLeast(MIN_FOOTER_VIEWPORT)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .maxContentWidth()
                .imePadding()
                .navigationBarsPadding()
                // Reserve the fixed Pick button's height outside the scroll viewport,
                // so scrolled content never slides underneath the button.
                .padding(bottom = PICK_BUTTON_RESERVE)
                .heightIn(
                    max = if (scanning || uiState.errorRes != null) footerViewportHeight else resultViewportHeight
                )
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (scanning) {
                ScanStatusPanel(
                    cardType = uiState.cardType,
                    hint = uiState.hint,
                    stillProcessing = uiState.isStillProcessing,
                    cardInView = uiState.cardInView
                )
            }

            AiFallbackStatus(
                status = uiState.aiModel,
                modelName = uiState.aiModelName,
                onManage = onManageAiModel,
            )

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
                    onPrimary = if (hasCameraPermission) onRescan else onOpenAppSettings,
                    iconRes = R.drawable.ic_card_scan_warning,
                    iconTint = MaterialTheme.colorScheme.error,
                )
            }

            if (!hasCameraPermission && uiState.errorRes == null && !uiState.hasResult && !awaitingCompletion &&
                !uiState.isGalleryScan
            ) {
                ErrorCard(
                    message = stringResource(FoundationR.string.card_scan_permission_hint),
                    primaryText = stringResource(FoundationR.string.camera_scan_grant),
                    onPrimary = onGrantPermission,
                    iconRes = R.drawable.ic_card_scan_lock,
                    iconTint = AccentGreen,
                )
            }

            // The preview has stopped: the cropped still stands in for it, first while
            // it is read and then next to the result it produced.
            uiState.capturedCard?.let { captured ->
                when {
                    recognizingStill -> RevealOnEnter { StillRecognizingPanel(captured) }
                    uiState.hasResult || awaitingCompletion -> RevealOnEnter { CapturedCardPreview(captured) }
                }
            }

            uiState.partialBankCard?.let { partial ->
                RevealOnEnter {
                    PartialBankResultCard(
                        partial = partial,
                        fromAi = uiState.partialFromAi,
                        onConfirm = onCompletePartial,
                        onRescan = onRescan
                    )
                }
            }

            uiState.bankCard?.let { card ->
                RevealOnEnter {
                    BankResultCard(
                        card = card,
                        details = uiState.bankDetails,
                        fromAi = uiState.bankCardFromAi,
                        onCopy = { onCopy(card.number) },
                        onRescan = onRescan
                    )
                }
            }

            uiState.idPortrait?.let { portrait ->
                RevealOnEnter {
                    IdPortraitResultCard(
                        portrait = portrait,
                        onCopyId = { onCopy(portrait.idNumber) },
                        onRescan = onRescan
                    )
                }
            }

            uiState.idEmblem?.let { emblem ->
                RevealOnEnter {
                    IdEmblemResultCard(
                        emblem = emblem,
                        onCopyDetails = { onCopy("${emblem.issuer}\n${emblem.validity}".trim()) },
                        onRescan = onRescan
                    )
                }
            }
        }

        // Fixed outside the content Column so it stays glued to the bottom.
        Button(
            onClick = { pickPending = true },
            enabled = !uiState.isImageRecognitionInProgress && !uiState.isStillProcessing && !pickPending,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .maxContentWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_pick_card_image"),
            shape = ButtonShape,
            border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.55f)),
            colors = ButtonDefaults.buttonColors(
                containerColor = HeaderBackground.copy(alpha = 0.94f),
                contentColor = AccentGreen,
                disabledContainerColor = HeaderBackground.copy(alpha = 0.7f),
                disabledContentColor = AccentGreen.copy(alpha = 0.4f)
            )
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_card_scan_image),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(FoundationR.string.card_scan_pick_image),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (uiState.isImageRecognitionInProgress) {
            RecognitionProgressOverlay(aiReading = uiState.isAiRecognitionInProgress)
        }
    }
}

private const val SUCCESS_TONE_DURATION_MS = 180

/** Height kept free above the navigation bar for the fixed Pick button (48 dp + 16 dp margins, less overlap). */
private val PICK_BUTTON_RESERVE = 74.dp
private val MIN_FOOTER_VIEWPORT = 96.dp

/** Side of the square scan frame relative to the shorter screen edge. */
private const val SCAN_FRAME_SCALE = 0.86f

/** One sweep of the scan line, top to bottom. */
private const val SCAN_LINE_PERIOD_MS = 1800

/** ISO/IEC 7810 ID-1 width / height, shared by bank and ID cards. */
private const val CARD_ASPECT_RATIO = 1.586f

private val PanelShape = RoundedCornerShape(14.dp)
private val ButtonShape = RoundedCornerShape(14.dp)
private val ButtonContentPadding = PaddingValues(horizontal = 12.dp)

private fun CardType.hintRes(): Int = when (this) {
    CardType.BANK_CARD -> FoundationR.string.card_scan_hint_bank
    CardType.ID_CARD -> FoundationR.string.card_scan_hint_id
}

private fun ScanHint.hintRes(): Int = when (this) {
    ScanHint.BLUR -> FoundationR.string.card_scan_hint_blur
    ScanHint.DARK -> FoundationR.string.card_scan_hint_dark
    ScanHint.BRIGHT -> FoundationR.string.card_scan_hint_bright
    ScanHint.GLARE -> FoundationR.string.card_scan_hint_glare
}

/** Brief white flash over the preview each time a still is requested. */
@Composable
private fun ShutterFlash(captureRequest: Int, modifier: Modifier = Modifier) {
    // Requests made before this preview was shown (an earlier scan) do not flash.
    val baseline = remember { captureRequest }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(captureRequest) {
        if (captureRequest > baseline) {
            alpha.snapTo(SHUTTER_FLASH_ALPHA)
            alpha.animateTo(0f, tween(SHUTTER_FLASH_MS))
        }
    }
    Box(
        modifier = modifier.drawBehind {
            if (alpha.value > 0f) drawRect(Color.White.copy(alpha = alpha.value))
        }
    )
}

private const val SHUTTER_FLASH_ALPHA = 0.45f
private const val SHUTTER_FLASH_MS = 320

/** Translucent panel that stays readable on top of the live camera preview. */
@Composable
private fun OverlayPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PanelShape)
            .background(HeaderBackground.copy(alpha = 0.9f))
            .border(1.dp, AccentGreen.copy(alpha = 0.2f), PanelShape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** Live status, the per-mode framing hint and the latest image-quality warning. */
@Composable
private fun ScanStatusPanel(
    cardType: CardType,
    hint: ScanHint?,
    stillProcessing: Boolean,
    cardInView: Boolean,
) {
    OverlayPanel {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("txt_card_scan_status")
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = AccentGreen,
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(
                    when {
                        stillProcessing -> FoundationR.string.card_scan_still_processing
                        cardInView -> FoundationR.string.card_scan_card_steady
                        else -> FoundationR.string.card_scan_scanning
                    }
                ),
                color = AccentGreen,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
        Column {
            Text(
                text = stringResource(cardType.hintRes()),
                color = TextSubtle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
            )
            AnimatedContent(
                targetState = hint,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "scanHint"
            ) { target ->
                if (target != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DoubtfulDigit.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("txt_scan_hint")
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_card_scan_warning),
                            contentDescription = null,
                            tint = DoubtfulDigit,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(target.hintRes()),
                            color = DoubtfulDigit,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognitionProgressOverlay(aiReading: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f)),
        contentAlignment = Alignment.Center,
    ) {
        val shape = RoundedCornerShape(20.dp)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(HeaderBackground)
                .border(1.dp, AccentGreen.copy(alpha = 0.25f), shape)
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = AccentGreen,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(48.dp)
                )
                if (aiReading) {
                    Icon(
                        painter = painterResource(R.drawable.ic_card_scan_ai),
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = stringResource(
                    if (aiReading) FoundationR.string.card_scan_ai_reading else FoundationR.string.card_scan_recognizing_image
                ),
                color = TextBright,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** Segmented bank / ID switch with a sliding selection indicator. */
@Composable
private fun ModeSelector(
    selected: CardType,
    onSelect: (CardType) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = if (selected == CardType.BANK_CARD) 0 else 1
    BoxWithConstraints(
        modifier = modifier
            .clip(PanelShape)
            .background(HeaderBackground.copy(alpha = 0.88f))
            .border(1.dp, AccentGreen.copy(alpha = 0.22f), PanelShape)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / 2
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            label = "modeIndicator"
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                .width(segmentWidth)
                .height(MODE_CHIP_HEIGHT)
                .clip(RoundedCornerShape(10.dp))
                .background(AccentGreen)
        )
        Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            ModeChip(
                labelRes = FoundationR.string.card_scan_mode_bank,
                selected = selected == CardType.BANK_CARD,
                testTag = "btn_mode_bank",
                onClick = { onSelect(CardType.BANK_CARD) },
                modifier = Modifier.weight(1f)
            )
            ModeChip(
                labelRes = FoundationR.string.card_scan_mode_id,
                selected = selected == CardType.ID_CARD,
                testTag = "btn_mode_id",
                onClick = { onSelect(CardType.ID_CARD) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private val MODE_CHIP_HEIGHT = 40.dp

@Composable
private fun ModeChip(
    labelRes: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) BackgroundDark else AccentGreen,
        label = "modeChipText"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(MODE_CHIP_HEIGHT)
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = stringResource(labelRes),
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

/**
 * Orientation-neutral square frame. Active: dimmed surroundings, corner
 * brackets and a sweeping scan line, tinted amber while a quality hint is
 * shown. Inactive: a faint dashed placeholder.
 */
@Composable
private fun ScanFrameOverlay(active: Boolean, warning: Boolean, modifier: Modifier = Modifier) {
    val frameColor by animateColorAsState(
        targetValue = if (warning) DoubtfulDigit else AccentGreen,
        label = "scanFrameColor"
    )
    val sweep = if (active) {
        rememberInfiniteTransition(label = "scanLine").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(SCAN_LINE_PERIOD_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scanLineProgress"
        )
    } else {
        null
    }
    Canvas(modifier = modifier) {
        val frameSide = minOf(size.width, size.height) * SCAN_FRAME_SCALE
        val left = (size.width - frameSide) / 2f
        val top = (size.height - frameSide) / 2f
        val radius = 18.dp.toPx()
        if (active) {
            val hole = Path().apply {
                addRoundRect(RoundRect(left, top, left + frameSide, top + frameSide, CornerRadius(radius)))
            }
            clipPath(hole, clipOp = ClipOp.Difference) {
                drawRect(Color.Black.copy(alpha = 0.5f))
            }
        }
        drawRoundRect(
            color = frameColor.copy(alpha = if (active) 0.3f else 0.22f),
            topLeft = Offset(left, top),
            size = Size(frameSide, frameSide),
            cornerRadius = CornerRadius(radius),
            style = Stroke(
                width = 1.dp.toPx(),
                pathEffect = if (active) {
                    null
                } else {
                    PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))
                }
            )
        )
        drawCornerBrackets(
            left = left,
            top = top,
            side = frameSide,
            arm = frameSide * 0.14f,
            radius = radius,
            color = if (active) frameColor else frameColor.copy(alpha = 0.4f),
            strokeWidth = 4.dp.toPx()
        )
        sweep?.let { progress ->
            val inset = radius
            val y = top + inset + (frameSide - inset * 2) * progress.value
            val glow = 28.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, frameColor.copy(alpha = 0.18f), Color.Transparent),
                    startY = y - glow,
                    endY = y + glow
                ),
                topLeft = Offset(left + inset / 2f, y - glow),
                size = Size(frameSide - inset, glow * 2)
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, frameColor, Color.Transparent),
                    startX = left + inset,
                    endX = left + frameSide - inset
                ),
                start = Offset(left + inset, y),
                end = Offset(left + frameSide - inset, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    side: Float,
    arm: Float,
    radius: Float,
    color: Color,
    strokeWidth: Float
) {
    val right = left + side
    val bottom = top + side
    val path = Path().apply {
        moveTo(left, top + arm)
        lineTo(left, top + radius)
        quadraticTo(left, top, left + radius, top)
        lineTo(left + arm, top)

        moveTo(right - arm, top)
        lineTo(right - radius, top)
        quadraticTo(right, top, right, top + radius)
        lineTo(right, top + arm)

        moveTo(right, bottom - arm)
        lineTo(right, bottom - radius)
        quadraticTo(right, bottom, right - radius, bottom)
        lineTo(right - arm, bottom)

        moveTo(left + arm, bottom)
        lineTo(left + radius, bottom)
        quadraticTo(left, bottom, left, bottom - radius)
        lineTo(left, bottom - arm)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

@Composable
private fun CardScanHeader(
    onBack: () -> Unit,
    showLensSwitch: Boolean,
    lens: ScanLens,
    onSwitchLens: () -> Unit,
    showTorchSwitch: Boolean,
    torchEnabled: Boolean,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_header_back),
                contentDescription = stringResource(FoundationR.string.card_scan_back),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.card_scan_title),
            color = AccentGreen,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_switch_camera")
                    .clip(CircleShape)
                    .background(AccentGreen.copy(alpha = 0.12f))
                    .border(1.dp, AccentGreen.copy(alpha = 0.4f), CircleShape)
                    .clickable(role = Role.Button, onClick = onSwitchLens)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .clearAndSetSemantics {
                        contentDescription = switchDescription
                    }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_card_scan_switch_camera),
                    contentDescription = null,
                    tint = AccentGreen,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = switchLabel,
                    color = AccentGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        if (showTorchSwitch) {
            val torchDescription = stringResource(
                if (torchEnabled) FoundationR.string.card_scan_torch_off else FoundationR.string.card_scan_torch_on
            )
            IconButton(
                onClick = onToggleTorch,
                colors = if (torchEnabled) {
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = AccentGreen,
                        contentColor = BackgroundDark
                    )
                } else {
                    IconButtonDefaults.iconButtonColors(contentColor = AccentGreen)
                }
            ) {
                Icon(
                    painter = painterResource(
                        if (torchEnabled) R.drawable.ic_card_scan_flash_on else R.drawable.ic_card_scan_flash_off
                    ),
                    contentDescription = torchDescription
                )
            }
        }
    }
}

/**
 * Single shared executor for frame analysis. Never shut down: ML Kit delivers
 * task completions/cancellations asynchronously, potentially after
 * `TextRecognizer.close()`, and a terminated executor would reject that
 * dispatch with `RejectedExecutionException` and crash the process.
 */
private object CardScanAnalyzerExecutor {
    val instance: ExecutorService = Executors.newSingleThreadExecutor()
}

/**
 * Decodes and rotates captured stills off the main thread and off the analyzer
 * thread, so a multi-megapixel JPEG decode never stalls preview or analysis.
 * Never shut down, for the same reason as [CardScanAnalyzerExecutor].
 */
private object CardStillExecutor {
    val instance: ExecutorService = Executors.newSingleThreadExecutor()
}

/**
 * Minimum still resolution (8 MP 4:3); the next larger size is taken when the
 * camera has no exact match, since many sensors jump from ~10 MP to 1920x1440.
 */
private val STILL_TARGET_SIZE = CameraSize(3264, 2448)

/** Hard cap on a decoded still's long side, whatever size the camera chose. */
private const val STILL_MAX_LONG_SIDE = 4096

/** Hands a decoded still to [onStill], or reports [onFailed] when capture or decoding failed. */
private fun stillCallback(onStill: (Bitmap) -> Unit, onFailed: () -> Unit) =
    object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val still = try {
                image.toStill()
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            } finally {
                image.close()
            }
            if (still != null) onStill(still) else onFailed()
        }

        override fun onError(exception: ImageCaptureException) {
            onFailed()
        }
    }

/** Metering region for the pre-capture focus, as a fraction of the preview. */
private const val FOCUS_POINT_SIZE = 0.3f
private const val FOCUS_HOLD_SECONDS = 3L

/**
 * Decodes a captured JPEG still, bounded. Returns a new bitmap owned by the
 * caller. Deliberately not rotated upright: the card is rectified to landscape
 * and read at 0 and 180 degrees anyway, and skipping the rotation avoids a
 * second full-resolution copy.
 */
private fun ImageProxy.toStill(): Bitmap {
    val source = toBitmap()
    return ImagePreprocessor.enforceMaxLongSide(source, STILL_MAX_LONG_SIDE).also {
        if (it !== source) source.recycle()
    }
}

/**
 * Crops a small border from every analyzed frame before OCR, preserving both
 * card orientations without cutting off the ends of the card number.
 *
 * Frames are throttled and only one capture is in flight at a time; the
 * ViewModel independently drops frames while a recognition is running.
 */
private class CardFrameAnalyzer(
    private val onFrame: (Bitmap) -> Unit,
    private val onHint: (ScanHint?) -> Unit,
) : ImageAnalysis.Analyzer {

    private val capturing = AtomicBoolean(false)
    private var lastFrameAt = 0L

    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastFrameAt < FRAME_INTERVAL_MS || !capturing.compareAndSet(false, true)) {
            image.close()
            return
        }
        lastFrameAt = now
        try {
            val bitmap = image.toCroppedCardBitmap()
            onHint(ImageQuality.check(bitmap))
            onFrame(bitmap)
        } catch (_: Exception) {
            // A malformed frame must not tear down the analysis pipeline.
        } finally {
            image.close()
            capturing.set(false)
        }
    }
}

/**
 * Rotates to upright, then crops a centered card-aspect region. Returns a new
 * bitmap owned by the caller; the intermediate image is recycled.
 */
private fun ImageProxy.toCroppedCardBitmap(): Bitmap {
    val source = toBitmap()
    val rotation = imageInfo.rotationDegrees
    val upright = if (rotation == 0) {
        source
    } else {
        Bitmap.createBitmap(
            source, 0, 0, source.width, source.height,
            Matrix().apply { postRotate(rotation.toFloat()) }, true
        ).also { if (it !== source) source.recycle() }
    }
    val cropWidth = (upright.width * ROI_SCALE).toInt().coerceAtLeast(1)
    val cropHeight = (upright.height * ROI_SCALE).toInt().coerceAtLeast(1)
    val left = (upright.width - cropWidth) / 2
    val top = (upright.height - cropHeight) / 2
    val cropped = Bitmap.createBitmap(upright, left, top, cropWidth, cropHeight)
    if (cropped !== upright) upright.recycle()
    if (cropped.width <= OCR_MAX_WIDTH) return cropped
    val scaledHeight = (cropped.height * OCR_MAX_WIDTH.toFloat() / cropped.width).toInt()
    val scaled = cropped.scale(OCR_MAX_WIDTH, scaledHeight)
    cropped.recycle()
    return scaled
}

@Composable
private fun LivePreview(
    lens: ScanLens,
    torchEnabled: Boolean,
    captureRequest: Int,
    onFrame: (Bitmap) -> Unit,
    onStill: (Bitmap) -> Unit,
    onStillFailed: () -> Unit,
    onHint: (ScanHint?) -> Unit,
    onFlashAvailability: (Boolean) -> Unit,
    onLensUnavailable: () -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val currentOnFrame = rememberUpdatedState(onFrame)
    val currentOnHint = rememberUpdatedState(onHint)
    val currentOnFlashAvailability = rememberUpdatedState(onFlashAvailability)
    val currentOnStill = rememberUpdatedState(onStill)
    val currentOnStillFailed = rememberUpdatedState(onStillFailed)
    // Only requests made while this preview is bound are answered; an older one
    // has already expired in the ViewModel.
    var handledRequest by remember { mutableIntStateOf(captureRequest) }
    var controller by remember { mutableStateOf<LifecycleCameraController?>(null) }
    val analyzerExecutor = CardScanAnalyzerExecutor.instance

    DisposableEffect(lens) {
        val activity = context as? ComponentActivity
        if (activity != null) {
            val selector = if (lens == ScanLens.FRONT) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val newController = LifecycleCameraController(context).apply {
                setEnabledUseCases(CameraController.IMAGE_ANALYSIS or CameraController.IMAGE_CAPTURE)
                // Stills are taken while a card is held up: latency matters more than
                // the multi-frame quality mode, and the torch (not flash) lights it.
                imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF
                setImageCaptureResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                STILL_TARGET_SIZE,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()
                )
                cameraSelector = selector
                // Default analysis resolution is too low for small card glyphs:
                // pin it to full 1080p so each stroke survives the crop.
                val analysisSize = CameraSize(1920, 1080)
                // 16:9 explicitly: the default 4:3 strategy turns 1920x1080 into
                // 1920x1440, which exceeds the PREVIEW stream size, and the
                // guaranteed stream combinations then cap the still at that size too.
                setImageAnalysisResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                analysisSize,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()
                )
                setImageAnalysisAnalyzer(
                    analyzerExecutor,
                    CardFrameAnalyzer(
                        onFrame = { bitmap -> currentOnFrame.value(bitmap) },
                        onHint = { hint -> currentOnHint.value(hint) }
                    )
                )
            }
            runCatching { newController.bindToLifecycle(lifecycleOwner) }
                .onSuccess {
                    controller = newController
                    previewView.controller = newController
                    currentOnFlashAvailability.value(newController.cameraInfo?.hasFlashUnit() == true)
                }
                .onFailure {
                    if (lens == ScanLens.FRONT) onLensUnavailable() else onCameraError()
                }
        }
        onDispose {
            controller?.enableTorch(false)
            controller?.unbind()
            previewView.controller = null
        }
    }

    LaunchedEffect(captureRequest, controller) {
        val boundController = controller ?: return@LaunchedEffect
        if (captureRequest <= handledRequest) return@LaunchedEffect
        handledRequest = captureRequest
        val capture = {
            boundController.takePicture(
                CardStillExecutor.instance,
                stillCallback(onStill = { currentOnStill.value(it) }, onFailed = { currentOnStillFailed.value() })
            )
        }
        // Focus and expose on the card (it is centred to be detected) before the
        // still, so the shot is not taken while focus is still hunting.
        val focusPoint = previewView.meteringPointFactory.createPoint(
            previewView.width / 2f,
            previewView.height / 2f,
            FOCUS_POINT_SIZE
        )
        val focus = boundController.cameraControl?.startFocusAndMetering(
            FocusMeteringAction.Builder(focusPoint, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .setAutoCancelDuration(FOCUS_HOLD_SECONDS, TimeUnit.SECONDS)
                .build()
        )
        if (focus == null) {
            capture()
        } else {
            // Taken whether focus locked or not: a failed focus still leaves a usable shot.
            focus.addListener({ capture() }, ContextCompat.getMainExecutor(context))
        }
    }

    DisposableEffect(torchEnabled, controller) {
        controller?.takeIf { it.cameraInfo?.hasFlashUnit() == true }?.enableTorch(torchEnabled)
        onDispose { }
    }

    AndroidView(modifier = modifier, factory = { previewView })

    DisposableEffect(lifecycleOwner) {
        onDispose {
            previewView.controller = null
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    primaryText: String,
    onPrimary: () -> Unit,
    iconRes: Int,
    iconTint: Color,
    detail: String? = null
) {
    ResultCardContainer {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.15f))
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = message,
                color = TextSubtle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
        }
        detail?.let {
            Text(
                text = it,
                color = TextSubtle.copy(alpha = 0.7f),
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Button(
            onClick = onPrimary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_scan_recovery"),
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = BackgroundDark
            )
        ) {
            Text(primaryText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The cropped still, shown in place of the stopped preview while it is read. */
@Composable
private fun StillRecognizingPanel(capture: Bitmap) {
    OverlayPanel {
        CapturedCardPreview(capture)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .testTag("txt_still_recognizing")
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = AccentGreen,
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(FoundationR.string.card_scan_recognizing_image),
                color = AccentGreen,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * The card image a live result was read from. In memory only, like the
 * result itself; release builds also block screenshots of this screen.
 */
@Composable
private fun CapturedCardPreview(captured: Bitmap) {
    val image = remember(captured) { captured.asImageBitmap() }
    val shape = RoundedCornerShape(16.dp)
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = image,
            contentDescription = stringResource(FoundationR.string.card_scan_captured_image),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .aspectRatio(captured.width.toFloat() / captured.height.coerceAtLeast(1))
                .clip(shape)
                .border(1.dp, AccentGreen.copy(alpha = 0.45f), shape)
                .testTag("img_captured_card")
        )
    }
}

/** Fades and slides a result card in the first time it is composed. */
@Composable
private fun RevealOnEnter(content: @Composable () -> Unit) {
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(220)) + slideInVertically(tween(280)) { it / 3 },
        label = "resultReveal"
    ) {
        content()
    }
}

@Composable
private fun ResultCardContainer(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(HeaderBackground.copy(alpha = 0.96f))
            .border(1.dp, AccentGreen.copy(alpha = 0.3f), shape)
            .padding(16.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun ResultLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 12.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(AccentGreen)
        )
        Text(
            text = text,
            color = AccentGreen.copy(alpha = 0.75f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun ResultField(labelRes: Int, value: String, highlight: Boolean = false) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlight) {
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccentGreen.copy(alpha = 0.1f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                } else {
                    Modifier.padding(vertical = 2.dp)
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            color = AccentGreen.copy(alpha = 0.6f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
            modifier = Modifier
                .weight(0.34f)
                .padding(top = 2.dp)
        )
        SelectionContainer(modifier = Modifier.weight(0.66f)) {
            Text(
                text = value,
                color = if (highlight) AccentGreen else TextBright,
                fontSize = if (highlight) 15.sp else 13.sp,
                lineHeight = if (highlight) 19.sp else 17.sp,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun BankResultCard(
    card: BankCard,
    details: BankCardDetails?,
    fromAi: Boolean,
    onCopy: () -> Unit,
    onRescan: () -> Unit
) {
    ResultCardContainer {
        BankCardFace(card = card, details = details, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (fromAi) {
            AiReviewBanner(
                text = stringResource(FoundationR.string.card_scan_ai_review_title),
                textTag = "txt_card_from_ai"
            )
        }
        ResultButtons(
            primaryText = stringResource(FoundationR.string.card_scan_copy_number),
            primaryTag = "btn_copy_card_number",
            primaryIconRes = R.drawable.ic_card_scan_copy,
            onPrimary = onCopy,
            onRescan = onRescan
        )
    }
}

/**
 * The recognized number laid out on an ID-1 sized card face, with the issuing
 * bank, networks and expiry where a real card prints them. Details OCR did
 * not read are left out rather than guessed.
 */
@Composable
private fun BankCardFace(card: BankCard, details: BankCardDetails?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val accent = AccentGreen
    val networks = remember(card.number, details) { cardNetworks(card.number, details) }
    Column(
        modifier = modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth()
            .aspectRatio(CARD_ASPECT_RATIO)
            .clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), HeaderBackground, BackgroundDark)))
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val issuer = details?.issuer
            if (issuer != null) {
                Text(
                    text = issuer.displayName(),
                    color = TextBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("txt_card_issuer")
                )
            } else {
                Text(
                    text = stringResource(FoundationR.string.card_scan_bank_number_label),
                    color = accent.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (networks.isNotEmpty()) {
                Text(
                    text = networks.map { it.displayName() }.joinToString(" · "),
                    color = TextBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("txt_card_networks")
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardChip()
            SelectionContainer {
                BasicText(
                    text = card.formatted,
                    style = TextStyle(
                        color = accent,
                        fontSize = 20.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    ),
                    maxLines = 1,
                    // 19-digit numbers must stay on one line on narrow phones.
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 20.sp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "•••• " + card.last4,
                color = TextSubtle,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                modifier = Modifier.weight(1f)
            )
            details?.expiry?.let { expiry -> ExpiryLabel(expiry) }
        }
    }
}

/** `VALID THRU MM/YY`, with a warning tag once the printed month has passed. */
@Composable
private fun ExpiryLabel(expiry: CardExpiry) {
    val expired = remember(expiry) { expiry.isExpired() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {}
    ) {
        Text(
            text = stringResource(FoundationR.string.card_scan_field_expiry),
            color = AccentGreen.copy(alpha = 0.7f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
        SelectionContainer {
            Text(
                text = expiry.formatted,
                color = if (expired) DoubtfulDigit else TextBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("txt_card_expiry")
            )
        }
        if (expired) {
            Text(
                text = stringResource(FoundationR.string.card_scan_expired),
                color = BackgroundDark,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(DoubtfulDigit)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
                    .testTag("txt_card_expired")
            )
        }
    }
}

@Composable
private fun IssuerBank.displayName(): String = when (this) {
    is IssuerBank.Known -> stringResource(nameRes)
    is IssuerBank.Printed -> name
}

@Composable
private fun CardNetwork.displayName(): String =
    if (this == CardNetwork.UNIONPAY) stringResource(FoundationR.string.card_scan_network_unionpay) else brandName

@Composable
private fun CardChip() {
    Canvas(modifier = Modifier.size(width = 36.dp, height = 26.dp)) {
        val radius = CornerRadius(5.dp.toPx())
        drawRoundRect(
            brush = Brush.linearGradient(listOf(ChipGoldLight, ChipGoldDark)),
            cornerRadius = radius
        )
        val line = 1.dp.toPx()
        drawLine(ChipGoldDark, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), line)
        drawLine(ChipGoldDark, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), line)
        drawLine(ChipGoldDark, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), line)
    }
}

private val ChipGoldLight = Color(0xFFE9CF7E)
private val ChipGoldDark = Color(0xFFA88732)

@Composable
private fun AiReviewBanner(text: String, textTag: String? = null) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DoubtfulDigit.copy(alpha = 0.12f))
            .border(1.dp, DoubtfulDigit.copy(alpha = 0.35f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_card_scan_ai),
            contentDescription = null,
            tint = DoubtfulDigit,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            color = DoubtfulDigit,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            modifier = if (textTag != null) Modifier.testTag(textTag) else Modifier
        )
    }
}

/**
 * State of the on-device AI fallback: ready (with the model name) or missing,
 * each with a link to the model settings screen where models are imported and
 * deleted. Hidden when the device cannot run the model.
 */
@Composable
private fun AiFallbackStatus(
    status: AiModelStatus,
    modelName: String?,
    onManage: () -> Unit,
) {
    if (status == AiModelStatus.UNAVAILABLE) return
    val ready = status == AiModelStatus.READY
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HeaderBackground.copy(alpha = 0.85f))
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
            .testTag("card_scan_ai_status"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_card_scan_ai),
            contentDescription = null,
            tint = if (ready) AccentGreen else TextSubtle.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = if (ready) {
                stringResource(FoundationR.string.card_scan_ai_ready, modelName.orEmpty().removeSuffix(".litertlm"))
            } else {
                stringResource(FoundationR.string.card_scan_ai_missing)
            },
            color = if (ready) AccentGreen else TextSubtle,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onManage,
            modifier = Modifier.testTag("btn_manage_ai_model"),
            colors = ButtonDefaults.textButtonColors(contentColor = AccentGreen)
        ) {
            Text(stringResource(FoundationR.string.card_scan_ai_manage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * A gallery number read except for a glyph or two: unread digits show as `?`
 * and doubtful ones are highlighted. Also shows an unverified on-device AI
 * reading ([fromAi]). The completed number must pass the same Luhn and
 * scheme-length checks as a recognized one.
 */
@Composable
private fun PartialBankResultCard(
    partial: PartialCardNumber,
    fromAi: Boolean,
    onConfirm: (String) -> Boolean,
    onRescan: () -> Unit
) {
    var input by remember(partial) { mutableStateOf(partial.text) }
    var invalid by remember(partial) { mutableStateOf(false) }
    val doubtful = SpanStyle(color = DoubtfulDigit, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
    ResultCardContainer {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (fromAi) R.drawable.ic_card_scan_ai else R.drawable.ic_card_scan_warning
                ),
                contentDescription = null,
                tint = DoubtfulDigit,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(
                    if (fromAi) FoundationR.string.card_scan_ai_review_title else FoundationR.string.card_scan_partial_title
                ),
                color = DoubtfulDigit,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Text(
            text = buildAnnotatedString {
                partial.digits.forEachIndexed { index, digit ->
                    if (digit == null || index in partial.uncertain) {
                        withStyle(doubtful) { append(digit ?: '?') }
                    } else {
                        append(digit)
                    }
                }
            },
            color = AccentGreen,
            fontSize = 18.sp,
            letterSpacing = 1.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(BackgroundDark.copy(alpha = 0.6f))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("txt_partial_card_number")
        )
        Text(
            text = stringResource(FoundationR.string.card_scan_partial_hint),
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace
        )
        OutlinedTextField(
            value = input,
            onValueChange = { value ->
                input = value.filter { it.isDigit() || it == '?' }.take(MAX_CARD_DIGITS)
                invalid = false
            },
            singleLine = true,
            isError = invalid,
            supportingText = if (invalid) {
                { Text(stringResource(FoundationR.string.card_scan_partial_invalid)) }
            } else {
                null
            },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp, letterSpacing = 0.5.sp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = AccentGreen,
                unfocusedBorderColor = AccentGreen.copy(alpha = 0.5f),
                cursorColor = AccentGreen
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_partial_card_number")
        )
        ResultButtons(
            primaryText = stringResource(FoundationR.string.card_scan_partial_confirm),
            primaryTag = "btn_confirm_partial_number",
            onPrimary = { invalid = !onConfirm(input) },
            onRescan = onRescan
        )
    }
}

private val DoubtfulDigit = Color(0xFFFFC107)
private const val MAX_CARD_DIGITS = 19

@Composable
private fun IdPortraitResultCard(
    portrait: IdCardPortrait,
    onCopyId: () -> Unit,
    onRescan: () -> Unit
) {
    ResultCardContainer {
        ResultLabel(stringResource(FoundationR.string.card_scan_id_label))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ResultField(FoundationR.string.card_scan_field_name, portrait.name)
            ResultField(FoundationR.string.card_scan_field_gender, portrait.gender)
            ResultField(FoundationR.string.card_scan_field_ethnicity, portrait.ethnicity)
            ResultField(FoundationR.string.card_scan_field_birth, portrait.birth)
            ResultField(FoundationR.string.card_scan_field_address, portrait.address)
            ResultField(FoundationR.string.card_scan_field_id_number, portrait.idNumber, highlight = true)
        }
        ResultButtons(
            primaryText = stringResource(FoundationR.string.card_scan_copy_id),
            primaryTag = "btn_copy_id_number",
            primaryIconRes = R.drawable.ic_card_scan_copy,
            onPrimary = onCopyId,
            onRescan = onRescan
        )
    }
}

@Composable
private fun IdEmblemResultCard(
    emblem: IdCardEmblem,
    onCopyDetails: () -> Unit,
    onRescan: () -> Unit
) {
    ResultCardContainer {
        ResultLabel(stringResource(FoundationR.string.card_scan_id_label))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ResultField(FoundationR.string.card_scan_field_issuer, emblem.issuer)
            ResultField(FoundationR.string.card_scan_field_validity, emblem.validity)
        }
        ResultButtons(
            primaryText = stringResource(FoundationR.string.card_scan_copy_details),
            primaryTag = "btn_copy_id_details",
            primaryIconRes = R.drawable.ic_card_scan_copy,
            onPrimary = onCopyDetails,
            onRescan = onRescan
        )
    }
}

@Composable
private fun ResultButtons(
    primaryText: String,
    primaryTag: String,
    onPrimary: () -> Unit,
    onRescan: () -> Unit,
    primaryIconRes: Int? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onPrimary,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag(primaryTag),
            shape = ButtonShape,
            contentPadding = ButtonContentPadding,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = BackgroundDark
            )
        ) {
            if (primaryIconRes != null) {
                Icon(
                    painter = painterResource(primaryIconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onRescan,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_rescan"),
            shape = ButtonShape,
            contentPadding = ButtonContentPadding,
            border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentGreen)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_card_scan_refresh),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(FoundationR.string.card_scan_rescan),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview(name = "Card scan permission", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 860)
@Composable
private fun CardScanPermissionPreview() {
    AircraftTheme {
        CardScanScreen(
            uiState = CardScanUiState(),
            hasCameraPermission = false,
            onSelectType = {},
            onFrame = {},
            onStill = {},
            onStillFailed = {},
            onHint = {},
            onCameraError = {},
            onSwitchLens = {},
            onLensUnavailable = {},
            onGrantPermission = {},
            onOpenAppSettings = {},
            onPickImage = {},
            onManageAiModel = {},
            onCopy = {},
            onCompletePartial = { false },
            onRescan = {},
            onBack = {}
        )
    }
}
