package com.young.developtools.viewmodel

import com.young.foundation.AppLog

import com.young.foundation.R as FoundationR

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.young.developtools.R
import com.young.developtools.data.AiBankReading
import com.young.developtools.data.BankCard
import com.young.developtools.data.BankCardDetails
import com.young.developtools.data.CardNetwork
import com.young.developtools.data.BankCardReading
import com.young.developtools.data.BankCardScheme
import com.young.developtools.data.BankCardTextFragment
import com.young.developtools.data.CardType
import com.young.developtools.data.IdCardEmblem
import com.young.developtools.data.IdCardPortrait
import com.young.developtools.data.OcrLine
import com.young.developtools.data.PartialCardNumber
import com.young.developtools.data.ScanHint
import com.young.developtools.data.SlotSymbol
import com.young.developtools.data.birthDateFromIdNumber
import com.young.developtools.data.cardNumberRuns
import com.young.developtools.data.cardNumberRunsWithStitch
import com.young.developtools.data.decodeEmbossedSlots
import com.young.developtools.data.embossedDigitVotes
import com.young.developtools.data.geometrySupportedCardRuns
import com.young.developtools.data.issuedNetwork
import com.young.developtools.data.longestDigitRun
import com.young.developtools.data.mergeBankCardDetails
import com.young.developtools.data.mergeLiveBankCardDetails
import com.young.developtools.data.aiBankCombineTrace
import com.young.developtools.data.aiBankReplyTrace
import com.young.developtools.data.combineAiBankReadings
import com.young.developtools.data.aiIdReplyTrace
import com.young.developtools.data.normalizeOcrDigits
import com.young.developtools.data.parseAiIdEmblemReply
import com.young.developtools.data.parseAiIdPortraitReply
import com.young.developtools.data.parseBankCardDetails
import com.young.developtools.data.parseBankCards
import com.young.developtools.data.parseBankCardsFragmentStitch
import com.young.developtools.data.parseIdCardEmblem
import com.young.developtools.data.parseIdCardNumber
import com.young.developtools.data.parseIdCardPortrait
import com.young.developtools.data.voteBankCardReadings
import com.young.developtools.utils.CardAiReader
import com.young.developtools.utils.CardMarkDetector
import com.young.developtools.utils.CardReadPrompt
import com.young.developtools.utils.CardMarks
import com.young.developtools.utils.DEFAULT_CARD_DETECTION
import com.young.developtools.utils.IdCardPreprocessor
import com.young.developtools.utils.ImagePreprocessor
import com.young.developtools.utils.LOW_CONTRAST_CARD_DETECTION
import com.young.developtools.utils.OpenCvSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

// Gallery angles are coarse because each angle can require multiple on-device OCR passes.
internal val BANK_CARD_GALLERY_ROTATION_ANGLES = (
    listOf(0f, 90f, 270f, 180f, 15f, 345f, 75f, 105f, 255f, 285f, 165f, 195f) +
        (0 until 360 step 15).map(Int::toFloat)
    ).distinct()

private const val GALLERY_ROTATION_CONFIRM_COUNT = 2

data class CardScanUiState(
    val cardType: CardType = CardType.BANK_CARD,
    val bankCard: BankCard? = null,
    val idPortrait: IdCardPortrait? = null,
    val idEmblem: IdCardEmblem? = null,
    val hint: ScanHint? = null,
    val errorRes: Int? = null,
    val lens: ScanLens = ScanLens.BACK,
    val isImageRecognitionInProgress: Boolean = false,
    /** Gallery number read except for a glyph or two, awaiting the user's completion. */
    val partialBankCard: PartialCardNumber? = null,
    /** True when [partialBankCard] is the on-device model's reading awaiting review. */
    val partialFromAi: Boolean = false,
    /** True when [bankCard] came from the on-device model rather than OCR. */
    val bankCardFromAi: Boolean = false,
    /**
     * Expiry, printed networks and issuer read by OCR around the number. Kept
     * apart from [bankCard] so an AI-read or user-completed number keeps them.
     */
    val bankDetails: BankCardDetails? = null,
    val aiModel: AiModelStatus = AiModelStatus.UNAVAILABLE,
    /** File name of the installed model while [aiModel] is READY. */
    val aiModelName: String? = null,
    /** The on-device model is reading a gallery image after OCR found no card. */
    val isAiRecognitionInProgress: Boolean = false,
    /** One-shot message for the screen to show and then [CardScanViewModel.consumeMessage]. */
    val messageRes: Int? = null,
    /**
     * Incremented each time the live scanner wants a full-resolution still; the
     * screen answers with [CardScanViewModel.recognizeStill] or
     * [CardScanViewModel.onStillCaptureFailed].
     */
    val stillCaptureRequest: Int = 0,
    /** Where the live scanner is in capturing and reading a still. */
    val stillPhase: StillPhase = StillPhase.NONE,
    /** The live preview has a located card it is waiting to hold still and sharp. */
    val cardInView: Boolean = false,
    /**
     * The user picked (or is picking) an image file: the live camera stays off
     * until they rescan, switch card type or cancel the picker, so a picked
     * image is never followed by live scanning.
     */
    val isGalleryScan: Boolean = false,
    /**
     * The card image a live result was read from (rectified and upright when
     * the card was located), shown with the result. In memory only: never
     * persisted, logged or shared, and dropped on rescan.
     */
    val capturedCard: Bitmap? = null,
) {
    val hasResult: Boolean
        get() = bankCard != null || idPortrait != null || idEmblem != null

    val isStillProcessing: Boolean
        get() = stillPhase != StillPhase.NONE
}

/**
 * Live scanning is sequential: the preview runs until a card outline is
 * found ([NONE]), stays on while the still is taken ([CAPTURING]), then stops
 * while the cropped still is read ([RECOGNIZING]). A still that yields nothing
 * returns to [NONE] and the preview resumes.
 */
enum class StillPhase { NONE, CAPTURING, RECOGNIZING }

/** Availability of the on-device AI fallback; UNAVAILABLE hides it entirely. */
enum class AiModelStatus { UNAVAILABLE, MISSING, READY }

/**
 * Shared state machine for the bank card and ID card scanner.
 *
 * Live frames never lock on a single reading: ML Kit misreads a glyph often
 * enough that one frame is unreliable, so a candidate must repeat across
 * frames before it is accepted. Bank cards vote on the Luhn-valid number.
 *
 * The ID card mode does not ask the user which side they hold: a frame is
 * parsed as the portrait side first (it must contain a checksum-valid number)
 * and as the national-emblem side only when that fails, so the side is
 * detected from the content itself.
 *
 * The Latin recognizer handles bank cards; ID cards use the bundled Chinese
 * model, which also covers the Latin digits on the number.
 *
 * When a gallery image yields no valid card, [aiReader] (an on-device Gemma
 * model, when installed) reads the image once more; its reply passes the same
 * checksum gates before it is shown. Live frames never use it: one read takes
 * seconds.
 */
class CardScanViewModel(private val aiReader: CardAiReader? = null) : ViewModel() {

    private val _uiState = MutableStateFlow(CardScanUiState())
    val uiState: StateFlow<CardScanUiState> = _uiState.asStateFlow()

    init {
        refreshAiModel()
    }

    // Lazily created so the state machine stays constructible in plain JVM tests,
    // where MlKitContext is never initialized.
    private val latinRecognizerDelegate = lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val chineseRecognizerDelegate = lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    private val latinRecognizer by latinRecognizerDelegate
    private val chineseRecognizer by chineseRecognizerDelegate

    // Cross-frame confirmation buffers. Only validated frames enter a vote.
    private val recentFrameTexts = ArrayDeque<String>()
    private val bankCandidateCounts = mutableMapOf<String, Int>()
    // Details read from the same frames as recentFrameTexts; voted on when the number locks.
    private val recentFrameDetails = ArrayDeque<BankCardDetails>()
    private val idPortraitFrames = ArrayDeque<IdCardPortrait>()
    private val idEmblemFrames = ArrayDeque<IdCardEmblem>()

    /** Set when the LiteRT-LM native library failed to load; the fallback stays hidden. */
    @Volatile
    private var aiRuntimeBroken = false

    /** Numbers AI fallbacks in the trace so reader and ViewModel lines can be matched. */
    private var aiFallbackCount = 0

    /** One recognition at a time; frames arriving meanwhile are dropped. */
    private val recognitionBusy = AtomicBoolean(false)

    private val stillGate = StillCaptureGate()
    private val readiness = CaptureReadiness()
    private var lastDetectionLogAt = 0L

    /** Sharpness of the live frame that triggered the still, to judge the still against. */
    @Volatile
    private var triggerSharpness = 0f

    /** When the in-flight still was requested, so its camera latency can be logged. */
    @Volatile
    private var stillRequestedAt = 0L

    /** Message for a still that yields no result; set when it is rejected as blurred. */
    @Volatile
    private var stillFailureRes = FoundationR.string.card_scan_still_failed
    // Assigned on the camera's still executor, cancelled from the main thread.
    @Volatile
    private var stillJob: Job? = null

    // Redacted stage summary of the last gallery scan. Never contains OCR text,
    // card digits, bitmaps, or hashes; cleared when a scan starts or resets.
    @Volatile
    private var lastScanTrace: List<BankCardScanTraceEntry> = emptyList()

    /** Redacted per-pass diagnostics for manual validation; empty between scans. */
    internal fun scanTrace(): List<BankCardScanTraceEntry> = lastScanTrace

    fun selectCardType(cardType: CardType) {
        if (_uiState.value.cardType == cardType) return
        clearVotes()
        cancelStill()
        _uiState.update {
            CardScanUiState(
                cardType = cardType,
                lens = it.lens,
                aiModel = it.aiModel,
                aiModelName = it.aiModelName,
                stillCaptureRequest = it.stillCaptureRequest,
            )
        }
    }

    /**
     * Live camera path: dispatches the recognized text to the active parser.
     * [detailText] is the full-card OCR of the same frame, read for the expiry,
     * logos and issuer; it differs from [text] when the number came from a
     * number-line crop that no longer shows them.
     */
    fun onTextRecognized(text: String, lines: List<OcrLine> = emptyList(), detailText: String = text) {
        if (_uiState.value.hasResult) return
        if (text.isBlank() && lines.isEmpty()) return
        when (_uiState.value.cardType) {
            CardType.BANK_CARD -> onBankCardText(text, detailText)
            CardType.ID_CARD -> onIdCardLines(lines.ifEmpty { text.toOcrLines() })
        }
    }

    /**
     * Live path: a bank candidate locks on its [STABLE_CONFIRM_COUNT]-th
     * occurrence within the sliding window. Real cards repeat across frames
     * while per-frame digit noise does not. The details shown with it must
     * repeat across frames too ([mergeLiveBankCardDetails]).
     */
    private fun onBankCardText(text: String, detailText: String) {
        if (text.isNotBlank()) {
            recentFrameTexts.addLast(text)
            recentFrameDetails.addLast(parseBankCardDetails(detailText))
            while (recentFrameDetails.size > RECENT_FRAME_LIMIT) recentFrameDetails.removeFirst()
            while (recentFrameTexts.size > RECENT_FRAME_LIMIT) {
                val expired = recentFrameTexts.removeFirst()
                for (candidate in parseBankCards(expired)) {
                    val remaining = (bankCandidateCounts[candidate.number] ?: 1) - 1
                    if (remaining > 0) bankCandidateCounts[candidate.number] = remaining
                    else bankCandidateCounts.remove(candidate.number)
                }
            }
        }
        for (candidate in parseBankCards(text)) {
            val count = (bankCandidateCounts[candidate.number] ?: 0) + 1
            bankCandidateCounts[candidate.number] = count
            if (count >= STABLE_CONFIRM_COUNT) {
                val details = mergeLiveBankCardDetails(recentFrameDetails.toList(), lockPass = null)
                clearVotes()
                stopStillForResult()
                _uiState.update {
                    it.copy(bankCard = candidate, bankDetails = details.takeUnless(BankCardDetails::isEmpty), errorRes = null)
                }
                return
            }
        }
    }

    /**
     * Side detection lives here rather than in the UI: the portrait side is the
     * only one that can produce a checksum-valid number, so trying it first is
     * enough to tell the two sides apart.
     */
    private fun onIdCardLines(lines: List<OcrLine>) {
        val portrait = parseIdCardPortrait(lines)
        if (portrait != null) {
            idPortraitFrames.addLast(portrait)
            while (idPortraitFrames.size > FRAME_WINDOW) idPortraitFrames.removeFirst()
            val sameNumber = idPortraitFrames.filter { it.idNumber == portrait.idNumber }
            if (sameNumber.size < STABLE_CONFIRM_COUNT) return
            val merged = mergePortrait(sameNumber, portrait.idNumber)
            clearVotes()
            stopStillForResult()
            _uiState.update { it.copy(idPortrait = merged, errorRes = null) }
            return
        }

        val emblem = parseIdCardEmblem(lines) ?: return
        idEmblemFrames.addLast(emblem)
        while (idEmblemFrames.size > FRAME_WINDOW) idEmblemFrames.removeFirst()
        val sameValidity = idEmblemFrames.count {
            it.validFrom == emblem.validFrom && it.validTo == emblem.validTo
        }
        if (sameValidity < STABLE_CONFIRM_COUNT) return
        val merged = mergeEmblem(idEmblemFrames.toList())
        clearVotes()
        stopStillForResult()
        _uiState.update { it.copy(idEmblem = merged, errorRes = null) }
    }

    /**
     * Majority vote per field; ties go to the longer reading, which favours the
     * complete address/name over a truncated frame.
     */
    private fun mergePortrait(frames: List<IdCardPortrait>, idNumber: String): IdCardPortrait {
        fun pick(selector: (IdCardPortrait) -> String): String =
            frames.map(selector)
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .entries
                .maxWithOrNull(compareBy({ it.value }, { it.key.length }))
                ?.key
                .orEmpty()

        return IdCardPortrait(
            name = pick { it.name },
            gender = pick { it.gender },
            ethnicity = pick { it.ethnicity },
            birth = birthDateFromIdNumber(idNumber).orEmpty(),
            address = pick { it.address },
            idNumber = idNumber,
        )
    }

    private fun mergeEmblem(frames: List<IdCardEmblem>): IdCardEmblem {
        val issuer = frames.map { it.issuer }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .maxByOrNull { it.value }
            ?.key
            .orEmpty()
        val validity = frames.filter { it.validFrom.isNotBlank() }
            .groupingBy { it.validFrom to it.validTo }
            .eachCount()
            .entries
            .maxByOrNull { it.value }
            ?.key
        return IdCardEmblem(
            issuer = issuer,
            validFrom = validity?.first.orEmpty(),
            validTo = validity?.second.orEmpty(),
        )
    }

    /**
     * Live frame handoff. Takes ownership of [bitmap]: it is recycled once the
     * frame is checked, or immediately when it is dropped. Frames only look for
     * the card outline; the card is read from the still taken once it is found.
     */
    fun recognizeFrame(bitmap: Bitmap) {
        val state = _uiState.value
        if (state.hasResult || state.stillPhase == StillPhase.RECOGNIZING || state.isGalleryScan) {
            bitmap.recycle()
            return
        }
        if (!recognitionBusy.compareAndSet(false, true)) {
            bitmap.recycle()
            return
        }
        viewModelScope.launch {
            try {
                val (check, detection) = withContext(Dispatchers.Default) {
                    checkLiveFrame(bitmap) to ImagePreprocessor.lastDetectionTrace
                }
                onLiveCardDetection(check)
                val now = SystemClock.elapsedRealtime()
                if (AppLog.enabled && now - lastDetectionLogAt >= DETECTION_LOG_INTERVAL_MS) {
                    lastDetectionLogAt = now
                    // Detector stages, mark positions and a sharpness figure: no pixels, text or card data.
                    val state = _uiState.value
                    AppLog.d(TRACE_TAG) {
                        "detect ${bitmap.width}x${bitmap.height} hint=${state.hint} $detection " +
                            "marks=${check.marks?.trace() ?: "-"} sharp=${check.sharpness.toInt()} " +
                            "inView=${state.cardInView} phase=${state.stillPhase} " +
                            "requests=${state.stillCaptureRequest}"
                    }
                }
            } finally {
                recognitionBusy.set(false)
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    /**
     * Asks the screen for a full-resolution still once [StillCaptureGate] sees
     * a sharp card outline in consecutive frames. The analysis frame is a
     * 1080p crop; the still gives the card several times the pixels.
     */
    private fun onLiveCardDetection(check: LiveFrameCheck) {
        if (_uiState.value.hasResult) return
        // ID cards carry no bank marks; they only have to hold still and sharp.
        val marksFound = _uiState.value.cardType == CardType.ID_CARD || check.marks?.found == true
        val ready = readiness.observe(check.corners, check.sharpness, marksFound)
        val sharp = _uiState.value.hint != ScanHint.BLUR
        val request = stillGate.onFrame(ready, sharp, SystemClock.elapsedRealtime())
        if (request) {
            triggerSharpness = check.sharpness
            stillRequestedAt = SystemClock.elapsedRealtime()
        }
        val cardInView = check.corners != null
        _uiState.update {
            when {
                request -> it.copy(
                    stillCaptureRequest = it.stillCaptureRequest + 1,
                    stillPhase = StillPhase.CAPTURING,
                    cardInView = cardInView,
                )
                // The camera never answered and the gate let the request expire.
                it.stillPhase == StillPhase.CAPTURING && !stillGate.isInFlight ->
                    it.copy(stillPhase = StillPhase.NONE, cardInView = cardInView)
                it.cardInView != cardInView -> it.copy(cardInView = cardInView)
                else -> it
            }
        }
    }

    /**
     * Locates the card in a live frame and, when found, rectifies a small copy
     * to look for bank-card marks and measure sharpness. Corners are fractions
     * of the frame so the drift between frames does not depend on its size.
     */
    private fun checkLiveFrame(frame: Bitmap): LiveFrameCheck {
        // A pale ID card on a light desk has a much weaker outline than a bank
        // card; detection uses a low-contrast profile for it and the bank default
        // otherwise, so neither mode pays for the other's scene.
        val tuning = if (_uiState.value.cardType == CardType.ID_CARD) {
            LOW_CONTRAST_CARD_DETECTION
        } else {
            DEFAULT_CARD_DETECTION
        }
        val quad = runCatching { ImagePreprocessor.detectCardQuad(frame, tuning) }.getOrNull()
            ?: return LiveFrameCheck(null, null, 0f)
        val corners = quad.points().also { points ->
            for (index in points.indices) {
                points[index] /= if (index % 2 == 0) frame.width.toFloat() else frame.height.toFloat()
            }
        }
        val card = runCatching {
            ImagePreprocessor.rectifyCard(frame, quad, CardMarkDetector.SHARPNESS_WIDTH, margin = 0f)
        }.getOrNull() ?: return LiveFrameCheck(corners, null, 0f)
        return try {
            // ID cards carry no bank marks; searching for them every frame is wasted work.
            val marks = if (shouldSearchBankMarks(_uiState.value.cardType)) CardMarkDetector.find(card) else null
            LiveFrameCheck(corners, marks, CardMarkDetector.sharpness(card))
        } finally {
            card.recycle()
        }
    }

    /**
     * Reads a still the screen captured for [CardScanUiState.stillCaptureRequest].
     * Takes ownership of [bitmap] (full resolution, in sensor orientation: the
     * card is rectified to landscape and both upright hypotheses are read). The card is
     * located and rectified on the full still, then read with the gallery
     * passes; ID cards with the Chinese recognizer. Only a validated result is
     * shown: a still that reads nothing just lets live scanning continue.
     */
    fun recognizeStill(bitmap: Bitmap) {
        stillGate.onAnswered()
        val cardType = _uiState.value.cardType
        val requestWait = stillRequestedAt.takeIf { it > 0L }
            ?.let { SystemClock.elapsedRealtime() - it }
        stillRequestedAt = 0L
        AppLog.d(TRACE_TAG) {
            "still answer ${cardType.name} after=${requestWait ?: -1L}ms " +
                "source=${bitmap.width}x${bitmap.height}"
        }
        if (_uiState.value.hasResult) {
            bitmap.recycle()
            finishStill()
            return
        }
        // The still is in hand: the screen stops the preview while it is read.
        stillFailureRes = FoundationR.string.card_scan_still_failed
        _uiState.update { it.copy(stillPhase = StillPhase.RECOGNIZING, cardInView = false) }
        stillJob = viewModelScope.launch(Dispatchers.Default) {
            val startedAt = SystemClock.elapsedRealtime()
            var cancelled = false
            try {
                when (cardType) {
                    CardType.BANK_CARD -> {
                        val outcome = recognizeBankCardFromGallery(bitmap, still = true)
                        try {
                            // As for a gallery photo: no number, or only one inferred from
                            // fragments, goes to the on-device model (views exist only when it is ready).
                            if (outcome.aiViews.isNotEmpty() &&
                                needsAiBankRead(_uiState.value.bankCard != null, outcome.origin)
                            ) {
                                withAiOverlay { readBankCardWithAi(outcome.aiViews, outcome.origin, outcome.unionPayCard) }
                            }
                        } finally {
                            outcome.aiViews.forEach { (_, view) -> if (!view.isRecycled) view.recycle() }
                        }
                    }
                    CardType.ID_CARD -> recognizeIdCardStill(bitmap)
                }
            } catch (cancellation: CancellationException) {
                cancelled = true
                throw cancellation
            } catch (_: Exception) {
                // Reported below like any still that read nothing.
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
                AppLog.d(TRACE_TAG) {
                    "still ${cardType.name} done ms=${SystemClock.elapsedRealtime() - startedAt} " +
                        "result=${_uiState.value.hasResult}"
                }
                // An unread still is not kept: only a result's card stays in memory.
                // The preview resumes; a rescan or mode switch needs no message.
                _uiState.update {
                    when {
                        // A result, or a near miss for the user to complete: the preview stays stopped.
                        it.hasResult || it.partialBankCard != null -> it
                        cancelled -> it.copy(capturedCard = null)
                        else -> it.copy(capturedCard = null, messageRes = stillFailureRes)
                    }
                }
                finishStill()
            }
        }
    }

    /**
     * Keeps the cropped still card in memory before it is read; the screen
     * shows it in place of the stopped preview while it is recognized. A result
     * replaces it with the upright copy, and [recognizeStill] drops it when no
     * result comes of it.
     */
    private suspend fun keepStillCapture(card: Bitmap) {
        val snapshot = withContext(Dispatchers.Default) { ImagePreprocessor.previewSnapshot(card, 0f) }
        _uiState.update { if (it.hasResult) it else it.copy(capturedCard = snapshot) }
    }

    /** The on-device model can read a card now. */
    private fun isAiReady(): Boolean =
        aiReader != null && !aiRuntimeBroken && _uiState.value.aiModel == AiModelStatus.READY

    /** Runs a still's AI read under the same full-screen progress as a gallery photo. */
    private suspend fun withAiOverlay(read: suspend () -> Unit) {
        _uiState.update { it.copy(isImageRecognitionInProgress = true) }
        try {
            read()
        } finally {
            _uiState.update { it.copy(isImageRecognitionInProgress = false) }
        }
    }

    /** The camera could not take the requested still; live scanning continues. */
    fun onStillCaptureFailed() {
        stillGate.onAnswered()
        val requestWait = stillRequestedAt.takeIf { it > 0L }
            ?.let { SystemClock.elapsedRealtime() - it }
        stillRequestedAt = 0L
        AppLog.d(TRACE_TAG) { "still capture failed after=${requestWait ?: -1L}ms" }
        finishStill()
    }

    private fun finishStill() {
        stillGate.finish(SystemClock.elapsedRealtime())
        // The next still needs a fresh hold: the last one did not read.
        readiness.reset()
        _uiState.update { it.copy(stillPhase = StillPhase.NONE) }
    }

    /**
     * True when the rectified still [card] came out clearly blurrier than the
     * live frame that triggered it (the hand moved during capture); such a
     * still is not worth the OCR passes. Records why for the screen.
     */
    private fun isBlurredStill(card: Bitmap): Boolean {
        val stillSharpness = CardMarkDetector.sharpness(card)
        val blurred = triggerSharpness > 0f && stillSharpness < triggerSharpness * STILL_SHARPNESS_FLOOR
        AppLog.d(TRACE_TAG) {
            "still sharp=${stillSharpness.toInt()} trigger=${triggerSharpness.toInt()} blurred=$blurred"
        }
        if (blurred) stillFailureRes = FoundationR.string.card_scan_still_blurry
        return blurred
    }

    private fun cancelStill() {
        stillJob?.cancel()
        stillJob = null
        stillGate.reset()
        readiness.reset()
        _uiState.update { it.copy(stillPhase = StillPhase.NONE, cardInView = false) }
    }

    /** A live frame produced the result: scanning stops, so a still being read is no longer needed. */
    private fun stopStillForResult() {
        if (stillJob?.isActive == true) cancelStill()
    }

    /**
     * ID card still: the rectified card at the standard ID-1 size, read with the
     * Chinese recognizer. The card is destriped first (its light blue guilloche
     * pattern survives as dark noise otherwise) and OCR runs on the destriped
     * card, the raw one and a binary copy, in that order. A portrait side whose
     * number failed the checksum is re-read from its printed number band instead
     * of rotating the whole card, so a usual upright card costs one full pass.
     * An upside-down side is retried at 180 degrees, and only a card that reads
     * neither way goes to the on-device model. An emblem side needs a validity
     * date, since it has no checksum to vouch for it.
     */
    private suspend fun recognizeIdCardStill(source: Bitmap) {
        val startedAt = SystemClock.elapsedRealtime()
        val region = withContext(Dispatchers.Default) {
            ImagePreprocessor.rectifyStillCard(
                source,
                IdCardPreprocessor.CARD_WIDTH,
                LOW_CONTRAST_CARD_DETECTION,
            )
        }
        if (region == null) {
            AppLog.d(TRACE_TAG) {
                "id no card source=${source.width}x${source.height} " +
                    "stage=${ImagePreprocessor.lastDetectionStage} " +
                    "detect=${ImagePreprocessor.lastDetectionTrace}"
            }
            return
        }
        val card = region.bitmap
        AppLog.d(TRACE_TAG) {
            "id rectified card=${card.width}x${card.height} " +
                "ms=${SystemClock.elapsedRealtime() - startedAt} " +
                "openCv=${OpenCvSupport.isAvailable()}"
        }
        keepStillCapture(card)
        try {
            if (isBlurredStill(card)) return
            for (orientation in floatArrayOf(0f, 180f)) {
                val orientationStartedAt = SystemClock.elapsedRealtime()
                val oriented = if (orientation == 0f) {
                    card
                } else {
                    withContext(Dispatchers.Default) {
                        ImagePreprocessor.rotateForOcr(card, orientation, IdCardPreprocessor.CARD_WIDTH)
                    }
                }
                try {
                    val reading = readIdCard(oriented)
                    AppLog.d(TRACE_TAG) {
                        "id orient=${orientation.toInt()} ${reading?.trace() ?: "miss"} " +
                            "ms=${SystemClock.elapsedRealtime() - orientationStartedAt}"
                    }
                    if (reading == null) continue
                    val snapshot = ImagePreprocessor.previewSnapshot(oriented, 0f)
                    _uiState.update {
                        if (it.hasResult || it.cardType != CardType.ID_CARD) {
                            it
                        } else {
                            it.copy(
                                idPortrait = reading.portrait,
                                idEmblem = reading.emblem,
                                capturedCard = snapshot,
                                errorRes = null,
                            )
                        }
                    }
                    return
                } finally {
                    if (oriented !== card && !oriented.isRecycled) oriented.recycle()
                }
            }
            // OCR read neither side: the on-device model reads the card, as for a gallery photo.
            if (isAiReady()) {
                val aiStartedAt = SystemClock.elapsedRealtime()
                var aiOutcome = "none"
                withAiOverlay {
                    val reply = readWithAi(card, CardType.ID_CARD, "still")
                    if (reply != null) {
                        val portrait = parseAiIdPortraitReply(reply)
                        val emblem = if (portrait == null) parseAiIdEmblemReply(reply) else null
                        AppLog.d(AI_TAG) { aiIdReplyTrace(reply) }
                        if (portrait != null || emblem != null) {
                            aiOutcome = if (portrait != null) "portrait" else "emblem"
                            _uiState.update {
                                if (it.hasResult || it.cardType != CardType.ID_CARD) {
                                    it
                                } else {
                                    it.copy(idPortrait = portrait, idEmblem = emblem, errorRes = null)
                                }
                            }
                        }
                    }
                }
                AppLog.d(TRACE_TAG) {
                    "id ai=$aiOutcome ms=${SystemClock.elapsedRealtime() - aiStartedAt}"
                }
            }
        } finally {
            if (!card.isRecycled) card.recycle()
        }
    }

    /**
     * Reads one upright ID card. Runs the full-card pass on the destriped card,
     * the raw card and its binary copy; a portrait side that read text but no
     * valid number is asked for the number band before giving up, which avoids
     * the 180-degree retry and the model for a single bad digit.
     */
    private suspend fun readIdCard(card: Bitmap): IdCardReading? {
        val variantsStartedAt = SystemClock.elapsedRealtime()
        val variants = withContext(Dispatchers.Default) { IdCardPreprocessor.variants(card) }
        AppLog.d(TRACE_TAG) {
            "id variants=${variants.size} ms=${SystemClock.elapsedRealtime() - variantsStartedAt}"
        }
        try {
            var recovered = false
            val passes = listOfNotNull(
                variants.getOrNull(0)?.let { "flat" to it },
                "raw" to card,
                variants.getOrNull(1)?.let { "binary" to it },
            )
            for ((label, pass) in passes) {
                val passStartedAt = SystemClock.elapsedRealtime()
                val lines = chineseLines(pass)
                val markers = idPortraitMarkers(lines)
                val portrait = parseIdCardPortrait(lines)
                val emblem = if (portrait == null) {
                    parseIdCardEmblem(lines)?.takeIf { it.validFrom.isNotBlank() }
                } else {
                    null
                }
                val reading = when {
                    portrait != null -> IdCardReading(portrait, null)
                    emblem != null -> IdCardReading(null, emblem)
                    !recovered && markers.isNotEmpty() -> {
                        recovered = true
                        readIdNumberBand(card)?.let { number ->
                            parseIdCardPortrait(lines, knownIdNumber = number)?.let { IdCardReading(it, null) }
                        }
                    }
                    else -> null
                }
                AppLog.d(TRACE_TAG) {
                    "id pass=$label ms=${SystemClock.elapsedRealtime() - passStartedAt} " +
                        "lines=${lines.size} chars=${lines.sumOf { it.text.length }} " +
                        "markers=${markers.joinToString("|")} " +
                        "${reading?.trace() ?: "miss"}"
                }
                if (reading != null) return reading
            }
            return null
        } finally {
            variants.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /** Chinese OCR lines of [bitmap], with the position boxes the ID parser needs. */
    private suspend fun chineseLines(bitmap: Bitmap): List<OcrLine> {
        val text = chineseRecognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        return text.toOcrLines().ifEmpty { text.text.toOcrLines() }
    }

    /** The number band alone, read large; null when it holds no checksum-valid run. */
    private suspend fun readIdNumberBand(card: Bitmap): String? {
        val startedAt = SystemClock.elapsedRealtime()
        val bands = withContext(Dispatchers.Default) { IdCardPreprocessor.numberBand(card) }
        AppLog.d(TRACE_TAG) {
            "id band crops=${bands.size} ms=${SystemClock.elapsedRealtime() - startedAt} " +
                "size=${bands.firstOrNull()?.let { "${it.width}x${it.height}" } ?: "-"}"
        }
        try {
            for ((index, band) in bands.withIndex()) {
                val passStartedAt = SystemClock.elapsedRealtime()
                val lines = chineseLines(band)
                val number = parseIdCardNumber(lines)
                AppLog.d(TRACE_TAG) {
                    "id band pass=$index ms=${SystemClock.elapsedRealtime() - passStartedAt} " +
                        "lines=${lines.size} chars=${lines.sumOf { it.text.length }} " +
                        "valid=${number != null}"
                }
                if (number != null) return number
            }
            return null
        } finally {
            bands.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /** The portrait labels found in [lines]; their presence proves the card is upright. */
    private fun idPortraitMarkers(lines: List<OcrLine>): List<String> {
        val joined = lines.joinToString("") { it.text }
        return ID_PORTRAIT_MARKERS.filter { joined.contains(it) }
    }

    /**
     * Gallery path: recognize text from an image, then parse it for the active
     * card type. Takes ownership of [ownedBitmap] when non-null — it is recycled
     * in the `finally` AFTER recognition completes, because `InputImage` holds a
     * reference (no copy) and recycling early makes ML Kit fail to lock pixels.
     */
    fun recognizeImage(image: InputImage, ownedBitmap: Bitmap? = null) {
        val cardType = _uiState.value.cardType
        _uiState.update {
            it.copy(
                isImageRecognitionInProgress = true,
                errorRes = null,
                partialBankCard = null,
                partialFromAi = false,
                bankCardFromAi = false,
                bankDetails = null,
                capturedCard = null,
            )
        }
        lastScanTrace = emptyList()
        viewModelScope.launch(Dispatchers.Default) {
            try {
                if (ownedBitmap != null && !ImagePreprocessor.hasVisualContent(ownedBitmap)) {
                    _uiState.update {
                        it.copy(
                            errorRes = if (cardType == CardType.BANK_CARD) {
                                FoundationR.string.card_scan_no_card
                            } else {
                                FoundationR.string.card_scan_no_id
                            },
                        )
                    }
                    return@launch
                }
                when (cardType) {
                    CardType.BANK_CARD -> {
                        if (ownedBitmap == null) {
                            val visionText = recognizerFor(cardType).process(image).await()
                            val accepted = BankCardRotationConfirmer()
                                .observe(visionText.text, 0f, BankCardOcrPass.FULL)
                            _uiState.update {
                                it.copy(
                                    bankCard = accepted.firstOrNull(),
                                    bankDetails = parseBankCardDetails(visionText.text)
                                        .takeUnless(BankCardDetails::isEmpty),
                                    errorRes = if (accepted.isEmpty()) {
                                        FoundationR.string.card_scan_no_card
                                    } else {
                                        null
                                    },
                                )
                            }
                        } else {
                            val outcome = recognizeBankCardFromGallery(ownedBitmap)
                            try {
                                if (needsAiBankRead(_uiState.value.bankCard != null, outcome.origin)) {
                                    readBankCardWithAi(outcome.aiViews + ("photo" to ownedBitmap), outcome.origin)
                                }
                            } finally {
                                outcome.aiViews.forEach { (_, view) -> if (!view.isRecycled) view.recycle() }
                            }
                        }
                    }
                    CardType.ID_CARD -> {
                        val startedAt = SystemClock.elapsedRealtime()
                        val visionText = recognizerFor(cardType).process(image).await()
                        val text = visionText.text
                        val parseLines = visionText.toOcrLines().ifEmpty { text.toOcrLines() }
                        var portrait = parseIdCardPortrait(parseLines)
                        var emblem = if (portrait == null) parseIdCardEmblem(parseLines) else null
                        if (portrait == null && emblem == null && ownedBitmap != null) {
                            readWithAi(ownedBitmap, cardType, "lines${parseLines.size}")?.let { reply ->
                                portrait = parseAiIdPortraitReply(reply)
                                emblem = if (portrait == null) parseAiIdEmblemReply(reply) else null
                                AppLog.d(AI_TAG) { aiIdReplyTrace(reply) }
                            }
                        }
                        AppLog.d(TRACE_TAG) {
                            "id gallery ms=${SystemClock.elapsedRealtime() - startedAt} " +
                                "lines=${parseLines.size} chars=${parseLines.sumOf { it.text.length }} " +
                                "markers=${idPortraitMarkers(parseLines).joinToString("|")} " +
                                IdCardReading(portrait, emblem).trace()
                        }
                        _uiState.update {
                            it.copy(
                                idPortrait = portrait,
                                idEmblem = emblem,
                                errorRes = if (portrait == null && emblem == null) {
                                    FoundationR.string.card_scan_no_id
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(errorRes = FoundationR.string.card_scan_error) }
            } finally {
                if (ownedBitmap?.isRecycled == false) ownedBitmap.recycle()
                val state = _uiState.value
                // Only a still-active gallery read resumes the camera; a reset,
                // a cancelled picker or a card-type switch already did.
                val missed = state.cardType == cardType && state.isGalleryScan &&
                    !state.hasResult && state.partialBankCard == null
                if (missed) {
                    resumeLiveAfterImageRead(state.errorRes ?: FoundationR.string.card_scan_no_card)
                } else {
                    _uiState.update { it.copy(isImageRecognitionInProgress = false) }
                }
            }
        }
    }

    /**
     * A picked image is done and yielded nothing: hand the screen back to the
     * camera, showing the failure as a one-shot message instead of a blocking
     * card that would leave the preview stopped. A result (or a number waiting
     * for the user) keeps the preview stopped as before.
     */
    fun resumeLiveAfterImageRead(messageRes: Int) {
        _uiState.update { state ->
            if (state.hasResult || state.partialBankCard != null) {
                state
            } else {
                state.copy(
                    isGalleryScan = false,
                    isImageRecognitionInProgress = false,
                    errorRes = null,
                    messageRes = messageRes,
                )
            }
        }
    }

    /**
     * Gallery bank-card path: localize and rectify the card, run the raw pass
     * first, and only then the bounded enhancement variants. A card that was
     * not localized keeps the rotation sweep as its fallback. All temporary
     * bitmaps are recycled as soon as their awaited ML Kit task completes.
     *
     * Also crops the located number line for a possible AI read; the caller
     * owns and recycles [GalleryBankOutcome.aiViews].
     */
    private suspend fun recognizeBankCardFromGallery(source: Bitmap, still: Boolean = false): GalleryBankOutcome {
        val confirmer = BankCardRotationConfirmer()
        val aiViews = mutableListOf<Pair<String, Bitmap>>()
        var aiViewsFromLine = false
        var handedOver = false
        val trace = mutableListOf<BankCardScanTraceEntry>()
        var cards: List<BankCard> = emptyList()
        val partials = mutableListOf<PartialCardNumber>()
        // One image: a single reading of a detail is enough, unlike the live vote.
        val detailReadings = mutableListOf<BankCardDetails>()
        // Upright direction of the card, for the Chinese issuer pass.
        var detailOrientation: Float? = null
        // A live still is only worth reading when it shows a card; it is located on
        // the full-resolution still so the rectified card keeps its pixels.
        val region = withContext(Dispatchers.Default) {
            if (still) {
                ImagePreprocessor.rectifyStillCard(source, MAX_OCR_LONG_SIDE)
            } else {
                ImagePreprocessor.localizeCardForOcr(source, MAX_OCR_LONG_SIDE)
            }
        }
        if (still) {
            // Geometry only: where the card was found, never pixels or text.
            AppLog.d(TRACE_TAG) {
                "still source=${source.width}x${source.height} " +
                    "quad=${region?.quad?.normalizedTrace(source.width, source.height) ?: "none"} " +
                    "card=${region?.bitmap?.let { "${it.width}x${it.height}" } ?: "-"} " +
                    "detect=${ImagePreprocessor.lastDetectionStage.name.lowercase()} " +
                    ImagePreprocessor.lastDetectionTrace
            }
        }
        if (region == null) return GalleryBankOutcome(null, emptyList())
        val card = region.bitmap.let { original ->
            // Only downscale to the cap; upscaling a low-res photo just blurs
            // strokes and makes ML Kit worse. Number-line crops upscale their
            // narrow strip via scaleToCap, which is enough for small glyphs.
            ImagePreprocessor.enforceMaxLongSide(original, MAX_OCR_LONG_SIDE).also {
                if (it !== original) original.recycle()
            }
        }
        if (still) keepStillCapture(card)
        // A still goes to the on-device model like a gallery photo when OCR cannot settle it.
        val stillAi = still && isAiReady()
        try {
            // A rectified card is already landscape; only its upright direction
            // is unknown, so 0 and 180 degrees cover it. An unrectified source
            // keeps the single pass and defers to the rotation sweep.
            if (still && isBlurredStill(card)) {
                handedOver = true
                return GalleryBankOutcome(null, aiViews)
            }
            // A still's bank marks say which way up the card is; read that way first.
            val stillMarks = if (still) CardMarkDetector.find(card) else null
            AppLog.d(TRACE_TAG) { "still marks=${stillMarks?.trace() ?: "-"}" }
            val upsideDown = stillMarks?.uprightRotation == 180f
            val orientations = when {
                !region.rectified -> floatArrayOf(0f)
                upsideDown -> floatArrayOf(180f, 0f)
                else -> floatArrayOf(0f, 180f)
            }
            // A live still is bounded: live frames keep scanning meanwhile, and a
            // card the raw passes cannot read rarely yields to the full variant list.
            val deadline = if (still) SystemClock.elapsedRealtime() + STILL_OCR_BUDGET_MS else Long.MAX_VALUE
            fun withinBudget() = SystemClock.elapsedRealtime() < deadline
            for (orientation in orientations) {
                if (!withinBudget()) break
                val oriented = if (orientation == 0f) {
                    card
                } else {
                    withContext(Dispatchers.Default) {
                        ImagePreprocessor.rotateForOcr(card, orientation, MAX_OCR_LONG_SIDE)
                    }
                }
                try {
                    val full = runBankPass(
                        bitmap = oriented,
                        recognizer = latinRecognizer,
                        pass = BankCardOcrPass.FULL,
                        rotation = orientation,
                        crop = null,
                        confirmer = confirmer,
                        trace = trace,
                    )
                    cards = full.accepted
                    detailReadings += parseBankCardDetails(full.text.text)
                    // Crops follow the orientation whose OCR found the digit line, so
                    // an upside-down card hands the model upright digits.
                    val line = cardDigitLine(full.text)
                    if (line != null && detailOrientation == null) detailOrientation = orientation
                    if ((!still || stillAi) && !aiViewsFromLine && (line != null || aiViews.isEmpty())) {
                        aiViews.forEach { (_, view) -> view.recycle() }
                        aiViews.clear()
                        aiViews += withContext(Dispatchers.Default) {
                            aiNumberViews(oriented, line, region.rectified)
                        }
                        aiViewsFromLine = line != null
                    }
                    if (cards.isEmpty() && withinBudget()) {
                        cards = runEmbossedSlotPass(oriented, full.text, orientation, trace, partials)
                    }
                    if (cards.isEmpty() && withinBudget()) {
                        val enhanced = withContext(Dispatchers.Default) {
                            ImagePreprocessor.enhanceForOcr(oriented, MAX_OCR_LONG_SIDE)
                        }
                        try {
                            val enhancedPass = runBankPass(
                                bitmap = enhanced,
                                recognizer = latinRecognizer,
                                pass = BankCardOcrPass.ENHANCED_FULL,
                                rotation = orientation,
                                crop = null,
                                confirmer = confirmer,
                                trace = trace,
                            )
                            cards = enhancedPass.accepted
                            detailReadings += parseBankCardDetails(enhancedPass.text.text)
                        } finally {
                            if (!enhanced.isRecycled) enhanced.recycle()
                        }
                    }
                    // Silver-embossed: min(R,G,B) → CLAHE → soft/binary
                    // variants. Much better than standard grayscale for
                    // silver/white digits on coloured backgrounds.
                    if (cards.isEmpty() && withinBudget()) {
                        val silverVariants = withContext(Dispatchers.Default) {
                            ImagePreprocessor.enhanceForOcrSilverEmbossed(oriented, MAX_OCR_LONG_SIDE)
                        }
                        for ((idx, variant) in silverVariants.withIndex()) {
                            try {
                                cards = runBankPass(
                                    bitmap = variant,
                                    recognizer = latinRecognizer,
                                    pass = SILVER_PASS_NAMES.getOrElse(idx) {
                                        BankCardOcrPass.SILVER_SOFT_FULL
                                    },
                                    rotation = orientation,
                                    crop = null,
                                    confirmer = confirmer,
                                    trace = trace,
                                ).accepted
                                if (cards.isNotEmpty()) break
                            } finally {
                                if (!variant.isRecycled) variant.recycle()
                            }
                        }
                    }
                    if (cards.isEmpty() && withinBudget()) {
                        val row = ImagePreprocessor.numberRowFromLines(
                            full.text.toOcrLines(),
                            oriented.width,
                            oriented.height,
                        )
                        cards = runBankRowPasses(oriented, row, orientation, confirmer, trace)
                    }
                    if (cards.isEmpty()) cards = confirmer.vote(orientation)
                } finally {
                    if (oriented !== card && !oriented.isRecycled) oriented.recycle()
                }
                if (cards.isNotEmpty()) {
                    detailOrientation = orientation
                    break
                }
            }

            // A rectified card that still produced nothing may have been warped
            // from an imprecise quad, so the full-image rotation route stays as
            // the last resort instead of failing the scan outright.
            var fallbackRotation: Float? = null
            // A still was rectified; the sweep is for photos where no card was found.
            if (cards.isEmpty() && !still) {
                val fallback = runBankRotationFallback(source, confirmer, trace, partials, detailReadings)
                cards = fallback.cards
                fallbackRotation = fallback.rotation
            }
            // Last resort: pool stitched readings across all rotations and
            // vote. A card that only produced 1-2 stitched runs per rotation
            // may have 4+ readings total when every rotation is counted.
            if (cards.isEmpty() && !still) {
                cards = confirmer.voteAllRotations()
            }
            // Log vote diagnostics: how many readings per length were collected.
            if (AppLog.enabled && cards.isEmpty()) {
                confirmer.logReadingStats()
            }
            // A still that read no number shows nothing, so its details are not needed.
            if (!still || cards.isNotEmpty()) {
                detailReadings += if (fallbackRotation != null) {
                    readIssuerPass(source, fallbackRotation)
                } else {
                    readIssuerPass(card, detailOrientation ?: 0f)
                }
            }
            val details = mergeBankCardDetails(detailReadings, minVotes = 1)
            lastScanTrace = trace
            val selectedCandidate = cards.firstOrNull()?.let(confirmer::candidateTrace)
            // Redacted trace only: pass names, counts and run lengths. No OCR
            // text, card digits, pixels or hashes are ever logged.
            logOcrTrace(region.rectified, trace, selectedCandidate)
            if (still) {
                val first = cards.firstOrNull()
                // A stitched or voted number can pass Luhn and still be wrong. With the
                // on-device model ready it is shown and re-read like a gallery photo's,
                // and a near miss is kept for it too; without the model a still is
                // simply retaken instead.
                val stillCard = if (stillAi) first else first?.takeIf { isTrustedStillReading(selectedCandidate?.origin) }
                val stillPartial = if (stillAi && first == null) {
                    partials.minWithOrNull(compareBy({ p -> p.unreadCount }, { p -> p.uncertain.size }))
                } else {
                    null
                }
                val upright = detailOrientation ?: if (upsideDown) 180f else 0f
                if (stillCard != null || stillAi) {
                    // The rectified card, turned the way the number was (or would be) read.
                    val snapshot = ImagePreprocessor.previewSnapshot(card, upright)
                    _uiState.update {
                        if (it.hasResult || it.cardType != CardType.BANK_CARD) {
                            it
                        } else {
                            it.copy(
                                bankCard = stillCard,
                                bankDetails = details.takeUnless(BankCardDetails::isEmpty),
                                partialBankCard = stillPartial,
                                partialFromAi = false,
                                capturedCard = snapshot,
                                errorRes = null,
                            )
                        }
                    }
                }
                // The whole upright card is the model's last view, like the photo for the gallery.
                if (stillAi) aiViews += "card" to ImagePreprocessor.previewSnapshot(card, upright, MAX_OCR_LONG_SIDE)
                handedOver = true
                val unionPayCard = stillMarks?.unionPay != null || CardNetwork.UNIONPAY in details.printedNetworks
                return GalleryBankOutcome(selectedCandidate?.origin, aiViews, unionPayCard)
            }
            _uiState.update {
                it.copy(
                    bankCard = cards.firstOrNull(),
                    bankDetails = details.takeUnless(BankCardDetails::isEmpty),
                    // Fewest unread glyphs first, then fewest doubtful ones.
                    partialBankCard = if (cards.isEmpty()) {
                        partials.minWithOrNull(compareBy({ p -> p.unreadCount }, { p -> p.uncertain.size }))
                    } else {
                        null
                    },
                    errorRes = if (cards.isEmpty() && partials.isEmpty()) FoundationR.string.card_scan_no_card else null,
                )
            }
            handedOver = true
            return GalleryBankOutcome(selectedCandidate?.origin, aiViews)
        } finally {
            if (!handedOver) aiViews.forEach { (_, view) -> view.recycle() }
            if (card !== source && !card.isRecycled) card.recycle()
        }
    }

    /**
     * Band, binary band and number-line variants on a card image. Rows are
     * card-normalized; an OCR-derived row is preferred when the full pass saw
     * the number, otherwise three nearby rows are tried.
     */
    private suspend fun runBankRowPasses(
        card: Bitmap,
        row: ImagePreprocessor.NumberRow?,
        rotation: Float,
        confirmer: BankCardRotationConfirmer,
        trace: MutableList<BankCardScanTraceEntry>,
    ): List<BankCard> {
        suspend fun runVariant(
            recognizer: TextRecognizer,
            pass: BankCardOcrPass,
            bounds: IntArray,
            create: () -> Bitmap,
        ): List<BankCard> {
            val bitmap = withContext(Dispatchers.Default) { create() }
            return try {
                runBankPass(bitmap, recognizer, pass, rotation, bounds, confirmer, trace).accepted
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

        val bandRow = row?.band() ?: ImagePreprocessor.NUMBER_BAND_ROW
        val bandBounds = ImagePreprocessor.rowCropBounds(card.width, card.height, bandRow)
        var cards = runVariant(latinRecognizer, BankCardOcrPass.NUMBER_BAND, bandBounds) {
            ImagePreprocessor.prepareBankCardNumberBandForOcr(card, MAX_OCR_LONG_SIDE, bandRow)
        }
        if (cards.isNotEmpty()) return cards

        cards = runVariant(latinRecognizer, BankCardOcrPass.BINARY_NUMBER_BAND, bandBounds) {
            ImagePreprocessor.prepareBankCardNumberBandBinaryForOcr(card, MAX_OCR_LONG_SIDE, bandRow)
        }
        if (cards.isNotEmpty()) return cards

        // A derived row is only a hint. If it came from a fragment it can be
        // off by a third of the card, so the default rows are still tried.
        val rows = buildList {
            if (row != null) add(row)
            add(ImagePreprocessor.NUMBER_LINE_ROW)
            add(ImagePreprocessor.UPPER_NUMBER_LINE_ROW)
            add(ImagePreprocessor.LOWER_NUMBER_LINE_ROW)
            add(ImagePreprocessor.BOTTOM_NUMBER_LINE_ROW)
        }.distinct()
        for (lineRow in rows) {
            val rawPass = when (lineRow) {
                ImagePreprocessor.UPPER_NUMBER_LINE_ROW -> BankCardOcrPass.UPPER_NUMBER_LINE_RAW
                ImagePreprocessor.LOWER_NUMBER_LINE_ROW -> BankCardOcrPass.LOWER_NUMBER_LINE_RAW
                ImagePreprocessor.BOTTOM_NUMBER_LINE_ROW -> BankCardOcrPass.BOTTOM_NUMBER_LINE_RAW
                else -> BankCardOcrPass.NUMBER_LINE_RAW
            }
            val linePass = when (lineRow) {
                ImagePreprocessor.UPPER_NUMBER_LINE_ROW -> BankCardOcrPass.UPPER_NUMBER_LINE
                ImagePreprocessor.LOWER_NUMBER_LINE_ROW -> BankCardOcrPass.LOWER_NUMBER_LINE
                ImagePreprocessor.BOTTOM_NUMBER_LINE_ROW -> BankCardOcrPass.BOTTOM_NUMBER_LINE
                else -> BankCardOcrPass.NUMBER_LINE
            }
            val adaptivePass = when (lineRow) {
                ImagePreprocessor.UPPER_NUMBER_LINE_ROW ->
                    BankCardOcrPass.UPPER_ADAPTIVE_NUMBER_LINE
                ImagePreprocessor.LOWER_NUMBER_LINE_ROW ->
                    BankCardOcrPass.LOWER_ADAPTIVE_NUMBER_LINE
                ImagePreprocessor.BOTTOM_NUMBER_LINE_ROW ->
                    BankCardOcrPass.BOTTOM_ADAPTIVE_NUMBER_LINE
                else -> BankCardOcrPass.ADAPTIVE_NUMBER_LINE
            }
            val bounds = ImagePreprocessor.rowCropBounds(card.width, card.height, lineRow)

            // Unfiltered first: if the embossing already has contrast, filters
            // can only remove information the recognizer would have used.
            cards = runVariant(latinRecognizer, rawPass, bounds) {
                ImagePreprocessor.prepareBankCardNumberLineRawForOcr(
                    card, MAX_OCR_LONG_SIDE, lineRow
                )
            }
            if (cards.isNotEmpty()) return cards

            cards = runVariant(latinRecognizer, linePass, bounds) {
                ImagePreprocessor.prepareBankCardNumberLineForOcr(card, MAX_OCR_LONG_SIDE, lineRow)
            }
            if (cards.isNotEmpty()) return cards

            val adaptive = withContext(Dispatchers.Default) {
                ImagePreprocessor.prepareBankCardNumberLineAdaptiveForOcr(
                    card, MAX_OCR_LONG_SIDE, lineRow
                )
            }
            if (adaptive != null) {
                try {
                    cards = runBankPass(
                        bitmap = adaptive,
                        recognizer = latinRecognizer,
                        pass = adaptivePass,
                        rotation = rotation,
                        crop = bounds,
                        confirmer = confirmer,
                        trace = trace,
                    ).accepted
                } finally {
                    if (!adaptive.isRecycled) adaptive.recycle()
                }
                if (cards.isNotEmpty()) return cards
            }
        }

        // Very low-contrast embossing: one stronger relief on the primary row.
        val primaryRow = rows.first()
        val primaryBounds = ImagePreprocessor.rowCropBounds(card.width, card.height, primaryRow)
        cards = runVariant(latinRecognizer, BankCardOcrPass.STRONG_NUMBER_LINE, primaryBounds) {
            ImagePreprocessor.prepareBankCardNumberLineStrongForOcr(
                card, MAX_OCR_LONG_SIDE, primaryRow
            )
        }
        if (cards.isNotEmpty()) return cards

        // The bundled Chinese model segments low-contrast strokes differently
        // and also covers Latin digits, so it gets the last word on the primary line.
        return runVariant(
            chineseRecognizer,
            BankCardOcrPass.CHINESE_NUMBER_LINE,
            primaryBounds,
        ) {
            ImagePreprocessor.prepareBankCardNumberLineForOcr(card, MAX_OCR_LONG_SIDE, primaryRow)
        }
    }

    /**
     * Rotation fallback for a photo where the card outline was not found.
     * The raw pass runs at every angle; the heavier row variants only at the
     * cardinal angles, so the sweep stays bounded.
     */
    private suspend fun runBankRotationFallback(
        source: Bitmap,
        confirmer: BankCardRotationConfirmer,
        trace: MutableList<BankCardScanTraceEntry>,
        partials: MutableList<PartialCardNumber>,
        detailReadings: MutableList<BankCardDetails>,
    ): RotationFallbackResult {
        for (rotation in BANK_CARD_GALLERY_ROTATION_ANGLES) {
            val raw = withContext(Dispatchers.Default) {
                ImagePreprocessor.rotateForOcr(source, rotation, MAX_OCR_LONG_SIDE)
            }
            try {
                val full = runBankPass(
                    bitmap = raw,
                    recognizer = latinRecognizer,
                    pass = BankCardOcrPass.FULL,
                    rotation = rotation,
                    crop = null,
                    confirmer = confirmer,
                    trace = trace,
                )
                var cards = full.accepted
                detailReadings += parseBankCardDetails(full.text.text)
                if (cards.isEmpty() && rotation % 90f == 0f) {
                    cards = runEmbossedSlotPass(raw, full.text, rotation, trace, partials)
                }
                if (cards.isEmpty() && rotation % 90f == 0f) {
                    // One row only: the full sweep already spends a raw pass on
                    // every angle, so the heavier variants stay bounded.
                    cards = runBankRowPasses(
                        raw,
                        ImagePreprocessor.NUMBER_LINE_ROW,
                        rotation,
                        confirmer,
                        trace,
                    )
                }
                if (cards.isEmpty()) cards = confirmer.vote(rotation)
                if (cards.isNotEmpty()) return RotationFallbackResult(cards, rotation)
            } finally {
                if (raw !== source && !raw.isRecycled) raw.recycle()
            }
        }
        return RotationFallbackResult(emptyList(), rotation = null)
    }

    /**
     * Chinese OCR of the whole card at [orientation], read only for details:
     * the Latin passes cannot read Chinese bank names or the 银联 logo.
     */
    private suspend fun readIssuerPass(card: Bitmap, orientation: Float): BankCardDetails {
        val oriented = if (orientation == 0f) {
            card
        } else {
            withContext(Dispatchers.Default) { ImagePreprocessor.rotateForOcr(card, orientation, MAX_OCR_LONG_SIDE) }
        }
        return try {
            parseBankCardDetails(chineseRecognizer.process(InputImage.fromBitmap(oriented, 0)).await().text)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // Details are optional: a failed pass must not fail the number scan.
            BankCardDetails()
        } finally {
            if (oriented !== card && !oriented.isRecycled) oriented.recycle()
        }
    }

    /**
     * Re-reads the embossed number line through several shadow maps and votes
     * per glyph slot. Needed when the card artwork behind the digits (a map, a
     * photo) makes every whole-line reading drop or misread a few glyphs. A
     * line read except for a glyph or two is added to [partials] for the user.
     */
    private suspend fun runEmbossedSlotPass(
        card: Bitmap,
        text: Text,
        rotation: Float,
        trace: MutableList<BankCardScanTraceEntry>,
        partials: MutableList<PartialCardNumber>,
    ): List<BankCard> {
        val line = text.textBlocks
            .flatMap { it.lines }
            .filter { abs(it.angle) < MAX_SLOT_LINE_ANGLE && it.cornerPoints?.size == 4 }
            .maxByOrNull { line -> line.text.count { embossedDigitVotes(it).isNotEmpty() } }
            ?: return emptyList()
        if (line.text.count(Char::isDigit) < MIN_SLOT_LINE_DIGITS) return emptyList()
        val corners = line.cornerPoints ?: return emptyList()
        val glyphHeight = line.elements
            .flatMap { it.symbols }
            .mapNotNull { it.boundingBox?.height() }
            .sorted()
            .let { it.getOrNull(it.size / 2) }
            ?: return emptyList()
        val strip = withContext(Dispatchers.Default) {
            ImagePreprocessor.numberLineStrip(
                card = card,
                centerX = corners.map { it.x }.average().toFloat(),
                centerY = corners.map { it.y }.average().toFloat(),
                angleDegrees = line.angle,
                glyphHeight = glyphHeight,
            )
        }
        val variants = withContext(Dispatchers.Default) { ImagePreprocessor.embossedShadowVariants(strip) }
        val readings = mutableListOf<List<SlotSymbol>>()
        val ink = variants.getOrNull(INK_MAP_VARIANT)?.let(ImagePreprocessor::glyphInkMap)
        try {
            if (ink == null) return emptyList()
            for (variant in listOf(strip) + variants) {
                for (anchored in booleanArrayOf(false, true)) {
                    val input = if (anchored) ImagePreprocessor.withOrientationAnchor(variant) else variant
                    try {
                        val result = latinRecognizer.process(InputImage.fromBitmap(input, 0)).await()
                        val stripTop = if (anchored) variant.height else 0
                        readings += result.textBlocks
                            .flatMap { it.lines }
                            .filter { abs(it.angle) < MAX_SLOT_LINE_ANGLE }
                            .flatMap { it.elements }
                            .flatMap { it.symbols }
                            .mapNotNull { symbol ->
                                val box = symbol.boundingBox ?: return@mapNotNull null
                                val char = symbol.text.singleOrNull() ?: return@mapNotNull null
                                if (box.centerY() < stripTop) return@mapNotNull null
                                SlotSymbol(char, box.exactCenterX())
                            }
                    } finally {
                        if (input !== variant) input.recycle()
                    }
                }
            }
        } finally {
            variants.forEach(Bitmap::recycle)
            strip.recycle()
        }
        val decode = decodeEmbossedSlots(readings, ink)
        decode.partial?.let { partials += it }
        val cards = decode.number?.let { decoded -> parseBankCards(decoded).filter { it.number == decoded } }.orEmpty()
        trace += BankCardScanTraceEntry(
            pass = BankCardOcrPass.EMBOSSED_SLOTS,
            rotation = rotation,
            sourceWidth = card.width,
            sourceHeight = card.height,
            crop = null,
            blockCount = readings.count { it.isNotEmpty() },
            lineCount = readings.size,
            digitRunLengths = emptyList(),
            longestDigitRun = readings.maxOfOrNull { it.size } ?: 0,
            candidateCount = cards.size,
            acceptedCount = cards.size,
            fragmentLengths = readings.map { it.size }.sortedDescending(),
        )
        return cards
    }

    /** One OCR pass plus its redacted trace entry. Never records OCR text. */
    private suspend fun runBankPass(
        bitmap: Bitmap,
        recognizer: TextRecognizer,
        pass: BankCardOcrPass,
        rotation: Float,
        crop: IntArray?,
        confirmer: BankCardRotationConfirmer,
        trace: MutableList<BankCardScanTraceEntry>,
        lineGuided: Boolean = false,
    ): BankPassOutcome {
        val passStartedAt = SystemClock.elapsedRealtime()
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val passElapsedMs = SystemClock.elapsedRealtime() - passStartedAt
        // Compact redacted diagnostics: only the card-number line (most digits).
        // Never records OCR text itself.

        val spatialRuns = geometrySupportedCardRuns(text.toOcrLines().map {
            BankCardTextFragment(it.text, it.left, it.top, it.right, it.bottom)
        })
        val parsed = bankCardCandidates(text, spatialRuns)
        val readings = bankCardReadings(text, spatialRuns)
        var accepted = confirmer.observe(
            candidates = parsed,
            readings = readings,
            rotation = rotation,
            pass = pass,
        )
        // Per-fragment digit counts: every consecutive-digit chunk in the
        // normalized text, sorted descending. Redacted: lengths only, never
        // the digits themselves.
        val normalized = normalizeOcrDigits(text.text)
        val fragments = Regex("""\d+""").findAll(normalized)
            .map { it.value.length }
            .sortedDescending()
            .toList()
        trace += BankCardScanTraceEntry(
            pass = pass,
            rotation = rotation,
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            crop = crop?.toList(),
            blockCount = text.textBlocks.size,
            lineCount = text.textBlocks.sumOf { it.lines.size },
            digitRunLengths = cardNumberRuns(text.text).map(String::length),
            longestDigitRun = longestDigitRun(text.text),
            candidateCount = parsed.size,
            acceptedCount = accepted.size,
            fragmentLengths = fragments,
            candidates = parsed.map(confirmer::candidateTrace),
            elapsedMs = passElapsedMs,
        )
        // A card-length run that still failed validation means the recognizer
        // found the number line but dropped or misread part of it. Re-read that
        // strip alone, enlarged, rather than trying more blind crops.
        val uprightFullPass = pass == BankCardOcrPass.FULL && rotation % 90f == 0f
        if (!lineGuided && accepted.isEmpty() && (uprightFullPass || readings.isNotEmpty())) {
            val line = cardDigitLine(text)
            if (line != null) {
                accepted = runLineGuidedPass(bitmap, recognizer, rotation, line, confirmer, trace)
            }
        }
        return BankPassOutcome(text, accepted)
    }

    /**
     * Bounding box of the digit lines that together read a card number, or null
     * when they carry too few digits to be one.
     *
     * A long embossed number is regularly split across several OCR lines — a
     * tilted print line, a reflection gap, a hologram — so requiring a single
     * line to hold the whole run finds nothing. Digit-bearing lines are instead
     * clustered by vertical proximity and the cluster with the most digits wins;
     * the expiry date sits far enough below to stay in its own cluster.
     */
    private fun cardDigitLine(text: Text): Rect? {
        val candidates = text.textBlocks
            .flatMap { it.lines }
            .mapNotNull { line -> line.boundingBox?.let { box -> line to box } }
            .filter { (line, _) -> line.text.count(Char::isDigit) >= MIN_GUIDED_LINE_DIGITS }
            .sortedBy { (_, box) -> (box.top + box.bottom) / 2f }
        if (candidates.isEmpty()) return null

        val clusters = mutableListOf<MutableList<Pair<Text.Line, Rect>>>()
        for (candidate in candidates) {
            val cluster = clusters.lastOrNull()
            val previous = cluster?.lastOrNull()
            val gapLimit = if (previous == null) {
                0f
            } else {
                max(previous.second.height(), candidate.second.height())
                    .coerceAtLeast(1) * GUIDED_CLUSTER_GAP
            }
            val centre = (candidate.second.top + candidate.second.bottom) / 2f
            val previousCentre = previous?.let { (it.second.top + it.second.bottom) / 2f }
            if (cluster != null && previousCentre != null && centre - previousCentre <= gapLimit) {
                cluster += candidate
            } else {
                clusters += mutableListOf(candidate)
            }
        }

        val best = clusters.maxByOrNull { cluster ->
            cluster.sumOf { (line, _) -> line.text.count(Char::isDigit) }
        } ?: return null
        if (best.sumOf { (line, _) -> line.text.count(Char::isDigit) } < MIN_GUIDED_CLUSTER_DIGITS) {
            return null
        }
        return Rect(
            best.minOf { (_, box) -> box.left },
            best.minOf { (_, box) -> box.top },
            best.maxOf { (_, box) -> box.right },
            best.maxOf { (_, box) -> box.bottom },
        )
    }

    /** Re-reads one located number line, raw first and then flattened. */
    private suspend fun runLineGuidedPass(
        source: Bitmap,
        recognizer: TextRecognizer,
        rotation: Float,
        line: Rect,
        confirmer: BankCardRotationConfirmer,
        trace: MutableList<BankCardScanTraceEntry>,
    ): List<BankCard> {
        var accepted: List<BankCard> = emptyList()
        for (flatten in booleanArrayOf(false, true)) {
            val crop = withContext(Dispatchers.Default) {
                ImagePreprocessor.cropLineForOcr(source, line, MAX_OCR_LONG_SIDE, flatten)
            }
            try {
                accepted = runBankPass(
                    bitmap = crop,
                    recognizer = recognizer,
                    pass = if (flatten) {
                        BankCardOcrPass.LINE_GUIDED_FLAT
                    } else {
                        BankCardOcrPass.LINE_GUIDED
                    },
                    rotation = rotation,
                    crop = intArrayOf(0, line.top, source.width, line.bottom),
                    confirmer = confirmer,
                    trace = trace,
                    lineGuided = true,
                ).accepted
            } finally {
                if (crop !== source && !crop.isRecycled) crop.recycle()
            }
            if (accepted.isNotEmpty()) break
        }
        return accepted
    }

    /**
     * AI read after the OCR pipeline found no valid number, or found one only
     * by stitching fragments ([ocrOrigin]). [views] are read in order (number
     * line crops first: a whole photo shrinks embossed digits until the model
     * drops one) and combined by [combineAiBankReadings], stopping at the
     * first verified result. A verified result replaces a disagreeing inferred
     * OCR number; an unverified one never replaces an OCR card and replaces an
     * OCR partial only when it leaves the user fewer digits to check.
     */
    private suspend fun readBankCardWithAi(
        views: List<Pair<String, Bitmap>>,
        ocrOrigin: BankCardCandidateOrigin?,
        unionPayCard: Boolean = false,
    ) {
        val ocrCard = _uiState.value.bankCard
        val ocrPartial = _uiState.value.partialBankCard
        val trigger = if (ocrCard != null) "inferred(${ocrOrigin?.name})" else ocrPartial.ocrTraceLabel()
        val replies = mutableListOf<String>()
        var combined: AiBankReading? = null
        for ((name, view) in views) {
            val reply = readWithAi(view, CardType.BANK_CARD, "$trigger view=$name") ?: break
            AppLog.d(AI_TAG) {
                "view=$name skill=${CardReadPrompt.VERSION} ${aiBankReplyTrace(reply, ocrPartial)}"
            }
            replies += reply
            combined = checkAgainstUnionPayMark(combineAiBankReadings(replies, ocrPartial), unionPayCard)
            if (combined is AiBankReading.Verified) break
        }
        if (replies.isEmpty()) return
        val decision = when (val reading = combined) {
            is AiBankReading.Verified -> when {
                ocrCard == null -> {
                    _uiState.update {
                        it.copy(
                            bankCard = reading.card,
                            bankCardFromAi = true,
                            partialBankCard = null,
                            partialFromAi = false,
                            errorRes = null,
                        )
                    }
                    "card"
                }
                reading.card.number == ocrCard.number -> "confirmedOcr"
                else -> {
                    _uiState.update { it.copy(bankCard = reading.card, bankCardFromAi = true) }
                    "replacedOcr(ocrLen=${ocrCard.number.length},ocrScheme=${ocrCard.scheme.name})"
                }
            }
            is AiBankReading.NeedsReview -> when {
                ocrCard != null -> if (reading.partial.text == ocrCard.number) "confirmedOcr" else "keptOcr"
                else -> {
                    val ocrDoubts = ocrPartial?.let { it.unreadCount + it.uncertain.size }
                    if (ocrDoubts == null || reading.partial.uncertain.size <= ocrDoubts) {
                        _uiState.update {
                            it.copy(partialBankCard = reading.partial, partialFromAi = true, errorRes = null)
                        }
                        "aiReview"
                    } else {
                        "keptOcrPartial(ocrDoubts=$ocrDoubts)"
                    }
                }
            }
            null -> when {
                ocrCard != null -> "keptOcr"
                ocrPartial != null -> "keptOcrPartial"
                else -> "none"
            }
        }
        AppLog.d(AI_TAG) { "${aiBankCombineTrace(replies, ocrPartial)} shown=$decision" }
    }

    /**
     * One on-device model read; null when the model is not ready or the read
     * failed. The reply is card data: it is never logged.
     */
    private suspend fun readWithAi(bitmap: Bitmap, cardType: CardType, ocrLabel: String): String? {
        val reader = aiReader ?: return null
        val status = _uiState.value.aiModel
        if (status != AiModelStatus.READY) {
            AppLog.d(AI_TAG) { "fallback ${cardType.name} skipped ocr=$ocrLabel aiStatus=${status.name}" }
            return null
        }
        val scan = ++aiFallbackCount
        val startedAt = SystemClock.elapsedRealtime()
        AppLog.d(AI_TAG) {
            "fallback ${cardType.name} #$scan start ocr=$ocrLabel model=${_uiState.value.aiModelName} " +
                "image=${bitmap.width}x${bitmap.height}"
        }
        _uiState.update { it.copy(isAiRecognitionInProgress = true) }
        return try {
            reader.read(bitmap, cardType).also { reply ->
                AppLog.d(AI_TAG) {
                    "fallback ${cardType.name} #$scan done reply=${reply != null} " +
                        "ms=${SystemClock.elapsedRealtime() - startedAt}"
                }
            }
        } catch (cancellation: CancellationException) {
            AppLog.d(AI_TAG) {
                "fallback ${cardType.name} #$scan cancelled ms=${SystemClock.elapsedRealtime() - startedAt}"
            }
            throw cancellation
        } catch (error: Exception) {
            AppLog.w(
                AI_TAG,
                "fallback ${cardType.name} #$scan failed ms=${SystemClock.elapsedRealtime() - startedAt} " +
                    error.javaClass.simpleName,
            )
            _uiState.update { it.copy(messageRes = FoundationR.string.card_scan_ai_failed) }
            null
        } catch (error: LinkageError) {
            aiRuntimeBroken = true
            AppLog.w(AI_TAG, "fallback ${cardType.name} #$scan native runtime unavailable: ${error.javaClass.simpleName}")
            // The native runtime did not load on this device; stop offering the fallback.
            _uiState.update {
                it.copy(aiModel = AiModelStatus.UNAVAILABLE, messageRes = FoundationR.string.card_scan_ai_failed)
            }
            null
        } finally {
            _uiState.update { it.copy(isAiRecognitionInProgress = false) }
            // The reader may have skipped a model that failed to load.
            refreshAiModel(reader)
        }
    }

    /**
     * Re-reads which model the reader would load. The screen calls this on
     * resume, because models are imported or deleted on the on-device AI model
     * settings screen (or copied in with adb) while this one is in the back stack.
     */
    fun refreshAiModel() {
        val reader = aiReader ?: return
        if (!reader.isSupported) return
        viewModelScope.launch(Dispatchers.IO) { refreshAiModel(reader) }
    }

    private fun refreshAiModel(reader: CardAiReader) {
        if (aiRuntimeBroken) return
        val model = reader.installedModel()
        _uiState.update {
            it.copy(
                aiModel = if (model != null) AiModelStatus.READY else AiModelStatus.MISSING,
                aiModelName = model?.name,
            )
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    /**
     * Accepts the user's completion of [CardScanUiState.partialBankCard] when it
     * passes the same Luhn and scheme-length checks as a recognized number.
     */
    fun completePartialBankCard(input: String): Boolean {
        if (_uiState.value.partialBankCard == null || input.any { !it.isDigit() }) return false
        val card = parseBankCards(input).firstOrNull { it.number == input } ?: return false
        _uiState.update {
            it.copy(bankCard = card, bankCardFromAi = false, partialBankCard = null, partialFromAi = false, errorRes = null)
        }
        return true
    }

    /**
     * The image picker is opening: live scanning stops now, and any still being
     * taken or read is dropped, so the picked image is the only thing read.
     */
    fun startImagePick() {
        cancelStill()
        clearVotes()
        _uiState.update { it.copy(isGalleryScan = true, cardInView = false, hint = null) }
    }

    /** The picker closed without an image: back to live scanning. */
    fun cancelImagePick() {
        _uiState.update { if (it.isImageRecognitionInProgress) it else it.copy(isGalleryScan = false) }
    }

    fun setImageRecognitionInProgress(inProgress: Boolean) {
        _uiState.update { it.copy(isImageRecognitionInProgress = inProgress) }
    }

    fun resetScan() {
        clearVotes()
        cancelStill()
        lastScanTrace = emptyList()
        _uiState.update {
            it.copy(
                bankCard = null,
                partialBankCard = null,
                partialFromAi = false,
                bankCardFromAi = false,
                bankDetails = null,
                capturedCard = null,
                isGalleryScan = false,
                idPortrait = null,
                idEmblem = null,
                hint = null,
                errorRes = null,
            )
        }
    }

    private fun clearVotes() {
        recentFrameTexts.clear()
        recentFrameDetails.clear()
        bankCandidateCounts.clear()
        idPortraitFrames.clear()
        idEmblemFrames.clear()
    }

    /** Advisory only: a hint never blocks recognition. */
    fun setHint(hint: ScanHint?) {
        if (_uiState.value.hint == hint) return
        _uiState.update { it.copy(hint = hint) }
    }

    fun setError(res: Int?) {
        _uiState.update { it.copy(errorRes = res) }
    }

    fun toggleLens() {
        _uiState.update {
            it.copy(lens = if (it.lens == ScanLens.FRONT) ScanLens.BACK else ScanLens.FRONT)
        }
    }

    fun useRearLens() {
        _uiState.update { it.copy(lens = ScanLens.BACK) }
    }

    private fun recognizerFor(cardType: CardType): TextRecognizer =
        if (cardType == CardType.BANK_CARD) latinRecognizer else chineseRecognizer

    override fun onCleared() {
        if (latinRecognizerDelegate.isInitialized()) latinRecognizer.close()
        if (chineseRecognizerDelegate.isInitialized()) chineseRecognizer.close()
        aiReader?.close()
    }

    class Factory(private val aiReader: CardAiReader? = null) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CardScanViewModel(aiReader) as T
        }
    }

    private companion object {
        const val RECENT_FRAME_LIMIT = 30
        const val FRAME_WINDOW = 12
        const val STABLE_CONFIRM_COUNT = 3
        const val MAX_OCR_LONG_SIDE = 2048
        // Time a live still may spend on OCR variants before giving up.
        const val STILL_OCR_BUDGET_MS = 8_000L
        const val DETECTION_LOG_INTERVAL_MS = 1_000L
        // A still this much less sharp than its trigger frame was taken mid-motion.
        const val STILL_SHARPNESS_FLOOR = 0.6f
        // A line needs a few digits to count as a fragment of the number; the
        // cluster it joins must then carry enough of them to be worth cropping.
        const val MIN_GUIDED_LINE_DIGITS = 2
        const val MIN_GUIDED_CLUSTER_DIGITS = 8
        // Line centres further apart than this many line heights are separate
        // rows (the expiry date), not fragments of one number.
        const val GUIDED_CLUSTER_GAP = 0.75f
        const val MAX_SLOT_LINE_ANGLE = 30f
        const val MIN_SLOT_LINE_DIGITS = 6
        // Shadow variant with the cleanest glyph ink: smaller median window, light blur.
        const val INK_MAP_VARIANT = 2
        // Labels only the portrait side prints; reading one fixes the orientation.
        val ID_PORTRAIT_MARKERS = arrayOf("姓名", "性别", "民族", "住址", "公民身份号码")
    }
}

/** Maps ML Kit blocks to the position-aware lines the ID parser needs. */
private fun Text.toOcrLines(): List<OcrLine> = textBlocks.flatMap { block ->
    block.lines.mapNotNull { line ->
        val box = line.boundingBox ?: return@mapNotNull null
        OcrLine(line.text, box.left, box.top, box.right, box.bottom)
    }
}

/** Plain-text fallback for callers that only have the concatenated OCR text. */
private fun String.toOcrLines(): List<OcrLine> =
    split('\n').filter { it.isNotBlank() }.mapIndexed { index, text ->
        OcrLine(text = text, top = index, bottom = index + 1)
    }

/** One live frame's card check: corners as frame fractions, marks and sharpness of the card. */
private class LiveFrameCheck(val corners: FloatArray?, val marks: CardMarks?, val sharpness: Float)

/** One ID-card pass: the portrait or the emblem side, whichever parsed. */
private class IdCardReading(val portrait: IdCardPortrait?, val emblem: IdCardEmblem?)

/** Redacted outcome for the debug trace: which fields were read, never their values. */
private fun IdCardReading.trace(): String {
    val portrait = this.portrait
    if (portrait != null) {
        val fields = listOfNotNull(
            "name".takeIf { portrait.name.isNotBlank() },
            "sex".takeIf { portrait.gender.isNotBlank() },
            "nation".takeIf { portrait.ethnicity.isNotBlank() },
            "birth".takeIf { portrait.birth.isNotBlank() },
            "addr".takeIf { portrait.address.isNotBlank() },
            "num".takeIf { portrait.idNumber.isNotBlank() },
        )
        return "portrait[${fields.joinToString(",")}]"
    }
    val emblem = this.emblem
    if (emblem != null) {
        val issuer = emblem.issuer.isNotBlank()
        val validity = emblem.validFrom.isNotBlank() || emblem.validTo.isNotBlank()
        return "emblem[issuer=$issuer validity=$validity]"
    }
    return "none"
}

/** Result of one OCR pass: the full ML Kit text plus any confirmed candidates. */
private data class BankPassOutcome(val text: Text, val accepted: List<BankCard>)

/** Cards found by the rotation sweep and the angle that read them (null when none did). */
private data class RotationFallbackResult(val cards: List<BankCard>, val rotation: Float?)

private const val TRACE_TAG = "CardScanTrace"
private const val AI_TAG = "CardScanAi"

/**
 * Whether a gallery bank scan goes to the on-device model: always when OCR
 * accepted no card, and also when its card was stitched or voted from
 * fragments rather than read as one run. Such an inferred number passes the
 * checksum often enough to be wrong (a 19-digit UnionPay number read as a
 * 16-digit Mastercard), so the model reads the card too.
 */
internal fun needsAiBankRead(ocrHasCard: Boolean, ocrOrigin: BankCardCandidateOrigin?): Boolean =
    !ocrHasCard || ocrOrigin in INFERRED_ORIGINS

/**
 * Whether a live frame should be searched for bank-card marks. Only bank cards
 * carry them: an ID card has neither a UnionPay logo nor an EMV chip, and the
 * per-frame scan over the rectified crop is not free.
 */
internal fun shouldSearchBankMarks(cardType: CardType): Boolean = cardType == CardType.BANK_CARD

/**
 * Holds a model reading against the card's own UnionPay mark: a number the
 * model "verified" by checksum and IIN alone is downgraded to a full review
 * when the card shows the UnionPay logo but the number is not a UnionPay one.
 * A model that drops digits can land on a Luhn-valid number of another
 * network; a co-branded card only costs the user a check.
 */
internal fun checkAgainstUnionPayMark(reading: AiBankReading?, unionPayCard: Boolean): AiBankReading? {
    if (!unionPayCard || reading !is AiBankReading.Verified) return reading
    if (issuedNetwork(reading.card.number) == CardNetwork.UNIONPAY) return reading
    val digits = reading.card.number.toList()
    return AiBankReading.NeedsReview(PartialCardNumber(digits, digits.indices.toSet()))
}

/**
 * Whether a live still's number may be shown: not stitched or voted from
 * fragments. Unlike a gallery photo there is no AI re-read for a still, but
 * another still is a moment away, so an inferred number is dropped instead.
 */
internal fun isTrustedStillReading(origin: BankCardCandidateOrigin?): Boolean = origin !in INFERRED_ORIGINS

private val INFERRED_ORIGINS = setOf(
    BankCardCandidateOrigin.SAME_LINE_STITCH,
    BankCardCandidateOrigin.CROSS_LINE_STITCH,
    BankCardCandidateOrigin.VOTE,
)

/** Result of the gallery OCR pipeline: provenance of the accepted card plus owned AI crops. */
private class GalleryBankOutcome(
    val origin: BankCardCandidateOrigin?,
    val aiViews: List<Pair<String, Bitmap>>,
    /** The card carries the UnionPay logo (or 银联 text), so its number should be UnionPay's. */
    val unionPayCard: Boolean = false,
)

/**
 * Number-line crops for the AI read, most zoomed first: a strip around the
 * OCR-located digit line padded to [AI_STRIP_PAD] line heights (the line box
 * can sit off the embossing, so a tight crop cuts glyphs), then the fixed
 * number band of a rectified card. Without a located line the card's upright
 * direction is unknown, so the band is also offered turned 180 degrees.
 * Tuned on a real embossed UnionPay photo: the whole photo dropped a digit,
 * both crops read all 19. Owned by the caller.
 */
private fun aiNumberViews(card: Bitmap, line: Rect?, rectified: Boolean): List<Pair<String, Bitmap>> = buildList {
    fun crop(top: Int, bottom: Int): Bitmap {
        val cropped = Bitmap.createBitmap(card, 0, top, card.width, bottom - top)
        // createBitmap returns the source itself for a full-size crop, which
        // the caller must not recycle.
        return if (cropped === card) card.copy(card.config ?: Bitmap.Config.ARGB_8888, false) else cropped
    }
    if (line != null && line.height() > 0) {
        val pad = (line.height() * AI_STRIP_PAD).roundToInt()
        val top = (line.top - pad).coerceIn(0, card.height - 1)
        val bottom = (line.bottom + pad).coerceIn(top + 1, card.height)
        add("strip" to crop(top, bottom))
    }
    if (rectified) {
        val bounds = ImagePreprocessor.rowCropBounds(card.width, card.height, ImagePreprocessor.NUMBER_BAND_ROW)
        val band = crop(bounds[1], bounds[3])
        add("band" to band)
        if (line == null) {
            val turned = Bitmap.createBitmap(
                band, 0, 0, band.width, band.height,
                Matrix().apply { postRotate(180f) }, true,
            )
            add("band180" to turned)
        }
    }
}

private const val AI_STRIP_PAD = 1.5f

/** Redacted OCR state that triggered the AI fallback: counts only, never digits. */
private fun PartialCardNumber?.ocrTraceLabel(): String =
    if (this == null) "none" else "partial(len=${digits.size},unread=$unreadCount,doubt=${uncertain.size})"


/**
 * Logs the full redacted OCR trace to logcat. Each pass gets its own log line
 * so the full trace is filterable by [TRACE_TAG]. No OCR text, card digits,
 * pixels or hashes are ever logged.
 */
/** Corners as fractions of the source, clockwise from top-left: geometry only. */
private fun ImagePreprocessor.CardQuad.normalizedTrace(width: Int, height: Int): String =
    points().toList().chunked(2).joinToString(" ") { (x, y) ->
        String.format(java.util.Locale.ROOT, "%.2f,%.2f", x / width, y / height)
    }

private fun logOcrTrace(
    rectified: Boolean,
    trace: List<BankCardScanTraceEntry>,
    selectedCandidate: BankCardCandidateTrace?,
) {
    if (!AppLog.enabled) return
    val selected = selectedCandidate?.let {
        " result=${it.origin.name}/${it.length}/${it.scheme}/passes=${it.acceptedPassCount}"
    }.orEmpty()
    AppLog.i(
        TRACE_TAG,
        "rectified=$rectified detect=${ImagePreprocessor.lastDetectionStage.name.lowercase()} " +
            "passes=${trace.size} " +
            "ocrMs=${trace.sumOf { it.elapsedMs }} " +
            "text=${trace.count { it.blockCount > 0 }} " +
            "runs=${trace.count { it.digitRunLengths.isNotEmpty() }} " +
            "maxDigits=${trace.maxOfOrNull { it.longestDigitRun } ?: 0} " +
            "cand=${trace.sumOf { it.candidateCount }}$selected",
    )
    // Only log passes with ≥6 digits — the rest carry no useful signal.
    for (entry in trace) {
        if (entry.fragmentLengths.sum() < 6 && entry.candidateCount == 0) continue
        AppLog.d(TRACE_TAG) {
            buildString {
                append(entry.pass.name)
                append(" rot=").append(entry.rotation.toInt())
                append(" ms=").append(entry.elapsedMs)
                append(" max=").append(entry.longestDigitRun)
                if (entry.digitRunLengths.isNotEmpty()) append(" runs=").append(entry.digitRunLengths)
                append(" cand=").append(entry.candidateCount)
                if (entry.acceptedCount > 0) append(" ok=").append(entry.acceptedCount)
                append(" frags=").append(entry.fragmentLengths)
                    .append(" sum=").append(entry.fragmentLengths.sum())
                for (candidate in entry.candidates) {
                    append(" ").append(candidate.origin.name)
                        .append(":").append(candidate.length)
                        .append("/").append(candidate.scheme)
                }
            }
        }
    }
}

internal enum class BankCardCandidateOrigin { CONTIGUOUS, SAME_LINE_STITCH, CROSS_LINE_STITCH, VOTE }

internal data class BankCardCandidateTrace(
    val origin: BankCardCandidateOrigin,
    val length: Int,
    val scheme: String,
    val acceptedPassCount: Int,
)

/**
 * Redacted diagnostics for one gallery pass. Deliberately excludes OCR text,
 * card digits, bitmap pixels, and stable hashes of either.
 */
internal data class BankCardScanTraceEntry(
    val pass: BankCardOcrPass,
    val rotation: Float,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val crop: List<Int>?,
    val blockCount: Int,
    val lineCount: Int,
    val digitRunLengths: List<Int>,
    val longestDigitRun: Int,
    val candidateCount: Int,
    val acceptedCount: Int,
    /** Lengths of every consecutive-digit fragment (no minimum), sorted descending. */
    val fragmentLengths: List<Int> = emptyList(),
    val candidates: List<BankCardCandidateTrace> = emptyList(),
    /** Wall time of this pass, for the per-stage latency budget. */
    val elapsedMs: Long = 0,
)

internal data class BankCardOcrCandidate(
    val card: BankCard,
    val origin: BankCardCandidateOrigin,
)

private fun bankCardCandidates(text: Text, spatialRuns: List<String>): List<BankCardOcrCandidate> {
    val lines = text.textBlocks.flatMap { it.lines }
    if (lines.isEmpty()) {
        val contiguous = parseBankCards(text.text).map {
            BankCardOcrCandidate(it, BankCardCandidateOrigin.CONTIGUOUS)
        }
        if (contiguous.isNotEmpty()) return contiguous
        // Fallback: stitch digit fragments separated by misread characters.
        return parseBankCardsFragmentStitch(text.text).map {
            BankCardOcrCandidate(it, BankCardCandidateOrigin.CROSS_LINE_STITCH)
        }
    }
    val candidates = mutableListOf<BankCardOcrCandidate>()
    for (line in lines) {
        parseBankCards(line.text).forEach {
            candidates += BankCardOcrCandidate(it, BankCardCandidateOrigin.CONTIGUOUS)
        }
        val fragments = line.elements.mapNotNull { element ->
            val box = element.boundingBox ?: return@mapNotNull null
            BankCardTextFragment(element.text, box.left, box.top, box.right, box.bottom)
        }
        geometrySupportedCardRuns(fragments).flatMap(::parseBankCards).forEach {
            candidates += BankCardOcrCandidate(it, BankCardCandidateOrigin.SAME_LINE_STITCH)
        }
    }
    spatialRuns.flatMap(::parseBankCards).forEach {
        candidates += BankCardOcrCandidate(it, BankCardCandidateOrigin.CROSS_LINE_STITCH)
    }
    // Fallback: stitch digit fragments on each line when standard parsing
    // found nothing. Embossed numbers on patterned backgrounds often lose
    // 1-2 digits to misreads outside the confusion map, leaving the number
    // fragmented across a single OCR line.
    if (candidates.isEmpty()) {
        for (line in lines) {
            parseBankCardsFragmentStitch(line.text).forEach {
                candidates += BankCardOcrCandidate(it, BankCardCandidateOrigin.CROSS_LINE_STITCH)
            }
        }
    }
    return candidates
        .distinctBy { it.card.number }
        .sortedWith(
            compareByDescending<BankCardOcrCandidate> { it.origin == BankCardCandidateOrigin.CONTIGUOUS }
                .thenByDescending { it.card.number.length }
        )
}

private fun bankCardReadings(text: Text, spatialRuns: List<String>): List<String> {
    val lines = text.textBlocks.flatMap { it.lines }
    val perLine = lines.flatMap { line ->
        cardNumberRunsWithStitch(line.text) + geometrySupportedCardRuns(
            line.elements.mapNotNull { element ->
                val box = element.boundingBox ?: return@mapNotNull null
                BankCardTextFragment(element.text, box.left, box.top, box.right, box.bottom)
            }
        ).flatMap(::cardNumberRunsWithStitch)
    }
    val crossLine = spatialRuns.flatMap(::cardNumberRunsWithStitch)
    return (perLine + crossLine).distinct()
}

internal class BankCardRotationConfirmer {
    private val rotationsByCandidate = mutableMapOf<String, MutableSet<Float>>()
    private val passesByCandidateAndRotation = mutableMapOf<String, MutableMap<Float, MutableSet<BankCardOcrPass>>>()
    private val readingsByRotation = mutableMapOf<Float, MutableList<BankCardReading>>()
    private val originsByCandidate = mutableMapOf<String, BankCardCandidateOrigin>()
    private val votedPassCounts = mutableMapOf<String, Int>()

    fun observe(
        candidates: List<BankCardOcrCandidate>,
        readings: List<String>,
        rotation: Float,
        pass: BankCardOcrPass,
    ): List<BankCard> {
        readingsByRotation.getOrPut(rotation) { mutableListOf() } += readings.map {
            BankCardReading(it, pass.name)
        }
        return candidates.filter { ocrCandidate ->
            val candidate = ocrCandidate.card
            val currentOrigin = originsByCandidate[candidate.number]
            if (currentOrigin == null || ocrCandidate.origin == BankCardCandidateOrigin.CONTIGUOUS) {
                originsByCandidate[candidate.number] = ocrCandidate.origin
            }
            val rotations = rotationsByCandidate.getOrPut(candidate.number) { mutableSetOf() }
            rotations.add(rotation)
            val passes = passesByCandidateAndRotation
                .getOrPut(candidate.number) { mutableMapOf() }
                .getOrPut(rotation) { mutableSetOf() }
            passes.add(pass)
            if (candidate.scheme == BankCardScheme.UNKNOWN) {
                passes.size >= 2
            } else {
                rotations.size >= GALLERY_ROTATION_CONFIRM_COUNT || passes.size >= 2
            }
        }.map { it.card }
    }

    fun observe(text: String, rotation: Float, pass: BankCardOcrPass): List<BankCard> =
        observe(
            candidates = parseBankCards(text).map { BankCardOcrCandidate(it, BankCardCandidateOrigin.CONTIGUOUS) },
            readings = cardNumberRuns(text),
            rotation = rotation,
            pass = pass,
        )

    /**
     * Per-position majority over every reading taken at [rotation], then Luhn.
     * Recovers a number no single pass read cleanly, which is the usual outcome
     * for long embossed numbers.
     */
    fun vote(rotation: Float): List<BankCard> {
        val readings = readingsByRotation[rotation].orEmpty()
        val number = voteBankCardReadings(readings) ?: return emptyList()
        return parseBankCards(number).onEach {
            originsByCandidate[it.number] = BankCardCandidateOrigin.VOTE
            votedPassCounts[it.number] = readings.map { reading -> reading.source }.distinct().size
        }
    }

    /**
     * Cross-rotation vote: pools readings from ALL rotations and votes across
     * them. This collects more readings for cards where each rotation only
     * produces 1-2 stitched runs (too few for a per-rotation vote to reach
     * [MIN_VOTE_READINGS]).
     */
    fun voteAllRotations(): List<BankCard> {
        val allReadings = readingsByRotation.values.flatten()
        val number = voteBankCardReadings(allReadings) ?: return emptyList()
        return parseBankCards(number).onEach {
            originsByCandidate[it.number] = BankCardCandidateOrigin.VOTE
            votedPassCounts[it.number] = allReadings.map { reading -> reading.source }.distinct().size
        }
    }

    /** Redacted vote diagnostics: reading count per source and length. */
    fun logReadingStats() {
        val allReadings = readingsByRotation.values.flatten()
        AppLog.d(TRACE_TAG) {
            val lengths = allReadings.groupingBy { it.number.length }.eachCount().toSortedMap()
            "vote: total=${allReadings.size} sources=${allReadings.distinctBy { it.source }.size} lengths=$lengths"
        }
    }

    fun candidateTrace(candidate: BankCardOcrCandidate): BankCardCandidateTrace =
        candidateTrace(candidate.card, candidate.origin)

    fun candidateTrace(candidate: BankCard): BankCardCandidateTrace =
        candidateTrace(candidate, originsByCandidate[candidate.number] ?: BankCardCandidateOrigin.CONTIGUOUS)

    private fun candidateTrace(candidate: BankCard, origin: BankCardCandidateOrigin): BankCardCandidateTrace {
        val passCount = passesByCandidateAndRotation[candidate.number]
            ?.values
            ?.flatten()
            ?.distinct()
            ?.size
            ?: 0
        return BankCardCandidateTrace(
            origin = originsByCandidate[candidate.number] ?: origin,
            length = candidate.number.length,
            scheme = candidate.scheme.name,
            acceptedPassCount = maxOf(passCount, votedPassCounts[candidate.number] ?: 0),
        )
    }
}

internal enum class BankCardOcrPass {
    FULL,
    ENHANCED_FULL,
    NUMBER_BAND,
    BINARY_NUMBER_BAND,
    NUMBER_LINE_RAW,
    NUMBER_LINE,
    ADAPTIVE_NUMBER_LINE,
    UPPER_NUMBER_LINE_RAW,
    UPPER_NUMBER_LINE,
    UPPER_ADAPTIVE_NUMBER_LINE,
    LOWER_NUMBER_LINE_RAW,
    LOWER_NUMBER_LINE,
    LOWER_ADAPTIVE_NUMBER_LINE,
    BOTTOM_NUMBER_LINE_RAW,
    BOTTOM_NUMBER_LINE,
    BOTTOM_ADAPTIVE_NUMBER_LINE,
    STRONG_NUMBER_LINE,
    CHINESE_NUMBER_LINE,
    LINE_GUIDED,
    LINE_GUIDED_FLAT,
    SILVER_SOFT_FULL,
    SILVER_BINARY_FULL,
    SILVER_AGGRESSIVE_FULL,
    SILVER_ADAPTIVE_FULL,
    EMBOSSED_SLOTS,
}

/** Maps the index in the [ImagePreprocessor.enhanceForOcrSilverEmbossed] result list to a pass name. */
private val SILVER_PASS_NAMES = arrayOf(
    BankCardOcrPass.SILVER_SOFT_FULL,
    BankCardOcrPass.SILVER_BINARY_FULL,
    BankCardOcrPass.SILVER_AGGRESSIVE_FULL,
    BankCardOcrPass.SILVER_ADAPTIVE_FULL,
)
