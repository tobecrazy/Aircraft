package com.young.developtools.utils

import com.young.foundation.AppLog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import com.young.developtools.data.GlyphInkMap
import com.young.developtools.data.OcrLine
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.geometry.Geometry
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Detection settings for the surface a card is held over. The defaults are
 * tuned for a saturated bank card on a desk; a pale ID card on a light desk
 * differs from the background by only ~20 grey levels, which those defaults
 * deliberately treat as noise.
 */
internal data class CardDetectionTuning(
    val maskDistance: Float,
    val cannyLow: Double,
    val cannyHigh: Double,
    val edgeBlur: Double,
    val edgeSupportDistance: Float,
)

/** Bank cards: a saturated face, and a shadow well above background noise. */
internal val DEFAULT_CARD_DETECTION = CardDetectionTuning(
    maskDistance = 36f,
    cannyLow = 20.0,
    cannyHigh = 60.0,
    edgeBlur = 5.0,
    edgeSupportDistance = 18f,
)

/**
 * Pale ID cards on a light desk: the frame-to-card step can be as small as
 * 20-25 levels, so both the colour mask and the Canny hysteresis move below
 * the bank-card noise floor, and a smaller blur keeps that step from being
 * smoothed away before Canny sees it.
 */
internal val LOW_CONTRAST_CARD_DETECTION = CardDetectionTuning(
    maskDistance = 20f,
    cannyLow = 10.0,
    cannyHigh = 32.0,
    edgeBlur = 3.0,
    edgeSupportDistance = 10f,
)

/**
 * Card-face localization and OCR pre-processing.
 *
 * The scanner no longer assumes the card and its number line are centred in
 * the photo. [localizeCardForOcr] estimates the card quadrilateral from the
 * colour contrast between the card and the surface around it, orders the four
 * corners, and perspective-warps the card into a landscape image with the
 * standard ID-1 aspect ratio. Every later crop is expressed in card-normalized
 * coordinates, so an off-centre or mildly skewed photo is handled the same way
 * as a centred one.
 *
 * Detection uses OpenCV contours when the native library loads and a pure
 * Kotlin connected-component pass otherwise, which keeps unit tests and
 * unsupported ABIs on the same geometry. The Kotlin filters stay as the
 * fallback for the pixel variants: CLAHE for local contrast, and illumination
 * flattening plus stroke thresholding for embossed digits whose ink matches
 * the card face.
 *
 * Nothing here stores or uploads pixels or recognized text.
 */
internal object ImagePreprocessor {

    private const val CLAHE_TILES = 8
    private const val CLIP_RATIO = 0.025f
    private const val EDGE_THRESHOLD = 10
    // Local-mean window for the stroke filters, as a fraction of the crop
    // height. It has to span several glyphs: a window close to one glyph lets
    // the glyph dominate its own mean, which hollows a thick stroke out.
    private const val STROKE_WINDOW_DIVISOR = 4
    private const val MIN_STROKE_WINDOW_RADIUS = 8
    private const val MAX_STROKE_WINDOW_RADIUS = 96
    private const val ILLUMINATION_GAIN = 2f
    // A second, stronger relief for very low-contrast embossing on a bright face.
    private const val ILLUMINATION_GAIN_STRONG = 3.5f
    // On the flattened image the card face sits at this level and raised strokes above it.
    private const val FLATTENED_LEVEL = 128
    // Half the amplification-adjusted noise floor: a stroke only has to clear ~8 grey levels.
    private const val STROKE_LEVEL_DELTA = 16
    // A flattened ROI outside this band has no digit strokes worth thresholding:
    // below it there is nothing, above it almost every pixel deviates, which is
    // an unreadable mess rather than a number. Embossed card faces legitimately
    // deviate a lot, so the upper bound only rejects the hopeless case.
    private const val MIN_STROKE_SIGNAL_RATIO = 0.0015f
    private const val MAX_STROKE_SIGNAL_RATIO = 0.6f

    // Card detection runs on a downscaled copy; 480 px keeps a card edge accurate
    // to a few source pixels without the connected-component pass getting costly.
    private const val CARD_ANALYSIS_LONG_SIDE = 480
    // Sampling grid for the blank-image guard; any channel spread above this
    // range means there is something to recognize.
    private const val CONTENT_SAMPLE_GRID = 64
    private const val CONTENT_MIN_CHANNEL_RANGE = 12
    // A landscape card in a portrait live frame covers at most ~35% of it, and
    // ~8% when held at half the scan frame's width; 5% still leaves a still
    // about 1000 px across the card. False positives are left to edge support.
    private const val MIN_CARD_AREA_RATIO = 0.05f
    // A card's centre must sit in the middle of the frame, where the user aims:
    // within this fraction of the frame size from the centre on either axis.
    private const val CENTRE_TOLERANCE = 0.25f
    // A quad covering nearly the whole image is the frame, or the paper or desk
    // the card lies on, not a card: it carries no localization at all.
    private const val MAX_CARD_AREA_RATIO = 0.85f
    private const val BORDER_TOUCH_RATIO = 0.01f
    // Edge support: probes per side, kept off the rounded corners; each probe
    // reads a profile reaching this fraction of the short side either way.
    private const val EDGE_PROBES_PER_SIDE = 12
    private const val EDGE_PROBE_INSET = 0.15f
    private const val EDGE_PROFILE_POINTS = 5
    private const val EDGE_PROFILE_REACH = 0.012f
    private const val EDGE_SUPPORT_RATIO = 0.6f
    private const val MIN_SUPPORTED_SIDES = 3
    // Aspect band for "looks like an ID-1 card" once perspective is allowed for;
    // wider than ISO's 1.586 but excludes A4 paper seen face-on (1.41) at its edge.
    private const val MIN_CARD_LIKE_ASPECT = 1.35f
    private const val MAX_CARD_LIKE_ASPECT = 1.9f
    private const val MIN_CARD_EDGE_RATIO = 0.12f
    private const val MAX_EDGE_PAIR_RATIO = 1.9f
    private const val MIN_CARD_ASPECT = 1.15f
    private const val MAX_CARD_ASPECT = 3.2f
    private const val MIN_CORNER_ANGLE = 55f
    private const val MAX_CORNER_ANGLE = 125f
    // ISO/IEC 7810 ID-1: 85.60 x 53.98 mm.
    private const val CARD_ASPECT_RATIO = 1.586f
    private const val MIN_RECTIFIED_WIDTH = 640
    // Grow the detected quad slightly so a mask that stops one pixel inside the
    // card edge does not clip the first or last digit.
    private const val RECTIFIED_MARGIN = 0.02f
    // Edge-path card detection (OpenCV only), tuned at CARD_ANALYSIS_LONG_SIDE.
    private const val EDGE_CLOSE_KERNEL = 5.0
    // approxPolyDP tolerances, as fractions of the outline perimeter, tried
    // from tight to loose until a rounded card corner folds into one vertex.
    private val EDGE_POLY_EPSILONS = doubleArrayOf(0.02, 0.04, 0.06, 0.08)
    // The live analysis view inside a 4:3 still: the analyzer keeps 92% of a
    // 16:9 frame, and 16:9 is 75% of 4:3 across the short side (0.92 x 0.75).
    private const val ANALYSIS_VIEW_LONG = 0.92f
    private const val ANALYSIS_VIEW_SHORT = 0.69f
    private const val STILL_VIEW_DETECT_LONG_SIDE = 960

    // Card-normalized rows. A number line normally sits a little below the
    // vertical centre; the band is wide enough to survive layout variation.
    internal val NUMBER_BAND_ROW = NumberRow(0.34f, 0.76f)
    internal val NUMBER_LINE_ROW = NumberRow(0.44f, 0.66f)
    internal val UPPER_NUMBER_LINE_ROW = NumberRow(0.36f, 0.56f)
    internal val LOWER_NUMBER_LINE_ROW = NumberRow(0.56f, 0.76f)
    // Some vertical layouts print the number near the bottom edge.
    internal val BOTTOM_NUMBER_LINE_ROW = NumberRow(0.64f, 0.84f)
    // A line must carry a substantial digit run before its box is trusted as
    // the number row. Eight is enough to beat a date or a BIN label while still
    // matching a number that was read in fragments, and the row is picked by
    // largest digit count, so a short line can never win over a longer one.
    private const val MIN_ROW_DIGITS = 8

    /** A horizontal slice of a card, expressed as fractions of its height. */
    internal data class NumberRow(val topRatio: Float, val bottomRatio: Float) {
        /** Widens the row so a band keeps the line plus some card face around it. */
        fun band(): NumberRow = NumberRow(
            (topRatio - 0.08f).coerceAtLeast(0.20f),
            (bottomRatio + 0.10f).coerceAtMost(0.85f),
        )
    }

    /** Card corners in source-image pixels, ordered clockwise from the top-left. */
    internal data class CardQuad(
        val topLeft: PointF,
        val topRight: PointF,
        val bottomRight: PointF,
        val bottomLeft: PointF,
    ) {
        fun points(): FloatArray = floatArrayOf(
            topLeft.x, topLeft.y,
            topRight.x, topRight.y,
            bottomRight.x, bottomRight.y,
            bottomLeft.x, bottomLeft.y,
        )

        fun scaled(scaleX: Float, scaleY: Float): CardQuad = CardQuad(
            PointF(topLeft.x * scaleX, topLeft.y * scaleY),
            PointF(topRight.x * scaleX, topRight.y * scaleY),
            PointF(bottomRight.x * scaleX, bottomRight.y * scaleY),
            PointF(bottomLeft.x * scaleX, bottomLeft.y * scaleY),
        )

        /** Rotates the corner order so the card's long edge is horizontal. */
        fun landscape(): CardQuad {
            val horizontal = distance(topLeft, topRight) + distance(bottomLeft, bottomRight)
            val vertical = distance(topLeft, bottomLeft) + distance(topRight, bottomRight)
            if (horizontal >= vertical) return this
            return CardQuad(
                topLeft = bottomLeft,
                topRight = topLeft,
                bottomRight = topRight,
                bottomLeft = bottomRight,
            )
        }

        /** Grows the quad outward around its centre to avoid clipping edge digits. */
        fun expanded(fraction: Float): CardQuad {
            val centreX = (topLeft.x + topRight.x + bottomRight.x + bottomLeft.x) / 4f
            val centreY = (topLeft.y + topRight.y + bottomRight.y + bottomLeft.y) / 4f
            fun grow(point: PointF) = PointF(
                point.x + (point.x - centreX) * fraction,
                point.y + (point.y - centreY) * fraction,
            )
            return CardQuad(grow(topLeft), grow(topRight), grow(bottomRight), grow(bottomLeft))
        }

        fun translated(dx: Float, dy: Float): CardQuad = CardQuad(
            PointF(topLeft.x + dx, topLeft.y + dy),
            PointF(topRight.x + dx, topRight.y + dy),
            PointF(bottomRight.x + dx, bottomRight.y + dy),
            PointF(bottomLeft.x + dx, bottomLeft.y + dy),
        )

        /** Long side over short side, averaging opposite edges. */
        fun aspect(): Float {
            val horizontal = (distance(topLeft, topRight) + distance(bottomLeft, bottomRight)) / 2f
            val vertical = (distance(topLeft, bottomLeft) + distance(topRight, bottomRight)) / 2f
            return max(horizontal, vertical) / min(horizontal, vertical).coerceAtLeast(1f)
        }

        /** True when the quad's centre lies in the middle of a [width] x [height] frame. */
        fun isCentred(width: Int, height: Int): Boolean {
            val centreX = (topLeft.x + topRight.x + bottomRight.x + bottomLeft.x) / 4f
            val centreY = (topLeft.y + topRight.y + bottomRight.y + bottomLeft.y) / 4f
            return abs(centreX - width / 2f) <= width * CENTRE_TOLERANCE &&
                abs(centreY - height / 2f) <= height * CENTRE_TOLERANCE
        }

    }

    /**
     * Result of [localizeCardForOcr]. [rectified] is true when [bitmap] is a
     * perspective-corrected card; when false it is the bounded source and the
     * caller should fall back to the rotation sweep.
     */
    internal data class CardRegion(
        val bitmap: Bitmap,
        val rectified: Boolean,
        val quad: CardQuad?,
    )

    /**
     * Whether [source] carries any visible variation. A uniform image (a
     * covered lens or an accidental blank screenshot) cannot hold a card or its
     * digits, so callers skip the expensive OCR sweep instead of running dozens
     * of passes that can only come back empty.
     */
    internal fun hasVisualContent(source: Bitmap): Boolean {
        if (source.width <= 0 || source.height <= 0) return false
        val stepX = max(1, source.width / CONTENT_SAMPLE_GRID)
        val stepY = max(1, source.height / CONTENT_SAMPLE_GRID)
        var minR = 255
        var maxR = 0
        var minG = 255
        var maxG = 0
        var minB = 255
        var maxB = 0
        for (y in 0 until source.height step stepY) {
            for (x in 0 until source.width step stepX) {
                val color = source.getPixel(x, y)
                val r = Color.red(color)
                val g = Color.green(color)
                val b = Color.blue(color)
                if (r < minR) minR = r
                if (r > maxR) maxR = r
                if (g < minG) minG = g
                if (g > maxG) maxG = g
                if (b < minB) minB = b
                if (b > maxB) maxB = b
                if (
                    maxR - minR > CONTENT_MIN_CHANNEL_RANGE ||
                    maxG - minG > CONTENT_MIN_CHANNEL_RANGE ||
                    maxB - minB > CONTENT_MIN_CHANNEL_RANGE
                ) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Estimates the card quadrilateral and warps it to a landscape image.
     * Returns the bounded source unchanged when no reliable card is found.
     * The caller owns [CardRegion.bitmap] and recycles it when it is not the
     * original [source].
     */
    internal fun localizeCardForOcr(source: Bitmap, maxLongSide: Int): CardRegion {
        val bounded = enforceMaxLongSide(source, maxLongSide)
        val quad = runCatching { detectCardQuad(bounded) }.getOrNull()
        val rectified = quad?.let {
            runCatching { rectifyCard(bounded, it, maxLongSide) }.getOrNull()
        }
        return if (rectified != null) {
            if (bounded !== source && bounded !== rectified) bounded.recycle()
            CardRegion(rectified, true, quad)
        } else {
            CardRegion(bounded, false, null)
        }
    }

    /**
     * Crops the card out of a full-resolution camera still: corners located,
     * perspective corrected, no margin, so the result is the card and nothing
     * around it. The corners are found and the warp is sampled on the full [source], and
     * only the warped card is capped at [maxLongSide], so a card that fills part
     * of an 8 MP photo keeps up to [maxLongSide] pixels across instead of the
     * fraction left after bounding the whole photo first. Null when no card is
     * found: a still is only worth reading as a card. The caller owns
     * [CardRegion.bitmap]; [source] stays the caller's too.
     */
    internal fun rectifyStillCard(
        source: Bitmap,
        maxLongSide: Int,
        tuning: CardDetectionTuning = DEFAULT_CARD_DETECTION,
    ): CardRegion? {
        val quad = runCatching {
            detectCardQuad(source, tuning) ?: detectCardQuadInAnalysisView(source, tuning)
        }.getOrNull() ?: return null
        val rectified = runCatching { rectifyCard(source, quad, maxLongSide, margin = 0f) }.getOrNull()
            ?: return null
        return CardRegion(rectified, true, quad)
    }

    /**
     * Retries detection inside the part of a 4:3 still the live analysis frame
     * saw (a 16:9 band, less the analyzer's border), where the card that
     * triggered the capture is. The wider still adds background at the sides
     * that can mislead both detectors. Coordinates map back to [source].
     */
    private fun detectCardQuadInAnalysisView(
        source: Bitmap,
        tuning: CardDetectionTuning,
    ): CardQuad? {
        val small = enforceMaxLongSide(source, STILL_VIEW_DETECT_LONG_SIDE)
        try {
            val landscape = small.width >= small.height
            val cropWidth = (small.width * if (landscape) ANALYSIS_VIEW_LONG else ANALYSIS_VIEW_SHORT).roundToInt()
            val cropHeight = (small.height * if (landscape) ANALYSIS_VIEW_SHORT else ANALYSIS_VIEW_LONG).roundToInt()
            val left = (small.width - cropWidth) / 2
            val top = (small.height - cropHeight) / 2
            val crop = Bitmap.createBitmap(small, left, top, cropWidth, cropHeight)
            try {
                val quad = detectCardQuad(crop, tuning) ?: return null
                val scale = source.width.toFloat() / small.width
                return quad.translated(left.toFloat(), top.toFloat()).scaled(scale, scale)
            } finally {
                if (crop !== small) crop.recycle()
            }
        } finally {
            if (small !== source) small.recycle()
        }
    }

    /**
     * Finds the largest card-like quadrilateral in [source]. Coordinates are in
     * source pixels; null when no candidate passes the shape checks. The quad is
     * then completed to the card's real outline when the mask stopped inside it
     * (see [completedToCard]), so callers crop the whole card.
     */
    /**
     * Redacted outcome of the last [detectCardQuad] call: which detector
     * stopped where, as counts and reason codes. Geometry only, no pixels or
     * text; read for the live scanner's debug trace.
     */
    @Volatile
    internal var lastDetectionTrace: String = ""

    /** Which detector produced the last quad, for the redacted scan trace. */
    internal enum class DetectionStage { MASK, EDGE, NONE }

    @Volatile
    internal var lastDetectionStage: DetectionStage = DetectionStage.NONE

    internal fun detectCardQuad(
        source: Bitmap,
        tuning: CardDetectionTuning = DEFAULT_CARD_DETECTION,
    ): CardQuad? {
        lastDetectionStage = DetectionStage.NONE
        if (source.width < 32 || source.height < 32) return null
        val analysis = enforceMaxLongSide(source, CARD_ANALYSIS_LONG_SIDE)
        try {
            val width = analysis.width
            val height = analysis.height
            val pixels = IntArray(width * height)
            analysis.getPixels(pixels, 0, width, 0, 0, width, height)
            val trace = StringBuilder()
            val mask = buildCardMask(pixels, width, height, tuning.maskDistance)
            // The card must reach the middle of the frame. When the border
            // median is the card itself (a frame-filling photo), the mask marks
            // the background instead and the centre is empty, so warping would
            // capture the table rather than the card.
            val opened = mask?.let { openMask(it, width, height) }
            val cleaned = opened?.takeIf { isCentreCovered(it, width, height) }
            val openCvQuad = if (cleaned != null && OpenCvSupport.isAvailable()) {
                runCatching { openCvLargestQuad(cleaned, width, height) }.getOrNull()
            } else {
                null
            }
            // Redacted outcome of one candidate: its shape failure or its edge support.
            fun describe(quad: CardQuad?): String = when (quad) {
                null -> "none"
                else -> plausibilityFailure(quad, width, height)
                    ?: "sup${edgeSupportSides(pixels, width, height, quad, tuning.edgeSupportDistance)}"
            }
            // A contour that fails the shape checks must not shadow the Kotlin
            // component result: both read the same mask, but they can disagree
            // on which blob is largest when a shadow touches the card.
            val isCard = { quad: CardQuad ->
                isPlausibleCardQuad(quad, width, height) &&
                    hasEdgeSupport(pixels, width, height, quad, tuning.edgeSupportDistance)
            }
            val kotlinQuad = if (openCvQuad?.let(isCard) == true) null else cleaned?.let { kotlinLargestQuad(it, width, height) }
            val maskQuad = openCvQuad?.takeIf(isCard) ?: kotlinQuad?.takeIf(isCard)
            trace.append(
                when {
                    mask == null -> "mask=none"
                    cleaned == null -> "mask=offCentre"
                    else -> "mask cv=${describe(openCvQuad)} kt=${describe(kotlinQuad)}"
                }
            )
            // The colour mask fails when the card is close to its background or a
            // hand breaks the border sample; its outline edges usually survive.
            val edgeQuad = if (maskQuad == null && OpenCvSupport.isAvailable()) {
                trace.append(" edge ")
                runCatching {
                    openCvEdgeQuad(analysis, trace, tuning) {
                        hasEdgeSupport(pixels, width, height, it, tuning.edgeSupportDistance)
                    }
                }.getOrNull()
            } else {
                null
            }
            if (maskQuad == null && !OpenCvSupport.isAvailable()) trace.append(" edge=noOpenCv")
            val stage = when {
                maskQuad != null -> DetectionStage.MASK
                edgeQuad != null -> DetectionStage.EDGE
                else -> DetectionStage.NONE
            }
            lastDetectionStage = stage
            lastDetectionTrace = trace.append(" -> ").append(stage.name.lowercase()).toString()
            // The blob is the card only when it is card-shaped; a mask that lost
            // the half of the card which matched the background leaves a
            // rectangle over the rest, and the crop is rebuilt from the card's
            // own geometry rather than from that last edge.
            val quad = (maskQuad ?: edgeQuad ?: return null).completedToCard(width, height)
            return quad.scaled(
                source.width.toFloat() / width,
                source.height.toFloat() / height,
            )
        } finally {
            if (analysis !== source) analysis.recycle()
        }
    }

    /**
     * The card's outline, rebuilt from its own localization when the colour mask
     * stopped inside the card.
     *
     * The mask marks a pixel as card by its distance from the background, so it
     * ends where the card's own colour comes close to the background's: this
     * card's navy ocean is within the mask distance of a dark desk, and the blob
     * that survives is a clean rectangle over the card's upper part. Its long
     * sides are still the card's real left and right edges, and they carry the
     * card's width and direction; the short side is therefore rebuilt as
     * `width / CARD_ASPECT_RATIO` instead of trusting the edge the blob happened
     * to stop at.
     *
     * The long side farther from the frame centre is kept as the anchor: the
     * card is aimed at the middle of the frame, so the part the mask lost is the
     * one nearer to it. A quad already inside the card-like aspect band is
     * returned unchanged, so a complete card that is merely foreshortened still
     * goes through [rectifyCard]'s perspective correction untouched.
     */
    internal fun CardQuad.completedToCard(frameWidth: Int, frameHeight: Int): CardQuad {
        if (aspect() <= MAX_CARD_LIKE_ASPECT) return this
        val corners = listOf(topLeft, topRight, bottomRight, bottomLeft)
        val horizontal = distance(topLeft, topRight) + distance(bottomLeft, bottomRight)
        val vertical = distance(topLeft, bottomLeft) + distance(topRight, bottomRight)
        // Side indices: 0 = top, 1 = right, 2 = bottom, 3 = left.
        val longSides = if (horizontal >= vertical) listOf(0 to 1, 2 to 3) else listOf(1 to 2, 3 to 0)
        fun midpoint(side: Pair<Int, Int>) = PointF(
            (corners[side.first].x + corners[side.second].x) / 2f,
            (corners[side.first].y + corners[side.second].y) / 2f,
        )
        val width = longSides.map { (start, end) -> distance(corners[start], corners[end]) }.average().toFloat()
        val target = width / CARD_ASPECT_RATIO
        val firstMid = midpoint(longSides[0])
        val secondMid = midpoint(longSides[1])
        val current = distance(firstMid, secondMid)
        if (current <= 0f || target <= current) return this
        val frameCentre = PointF(frameWidth / 2f, frameHeight / 2f)
        val anchor = if (distance(firstMid, frameCentre) >= distance(secondMid, frameCentre)) 0 else 1
        val anchorMid = midpoint(longSides[anchor])
        val movedSide = longSides[1 - anchor]
        val movedMid = midpoint(movedSide)
        val dx = (movedMid.x - anchorMid.x) / current
        val dy = (movedMid.y - anchorMid.y) / current
        val shift = target - current
        val moved = corners.toMutableList()
        for (index in listOf(movedSide.first, movedSide.second)) {
            moved[index] = PointF(corners[index].x + dx * shift, corners[index].y + dy * shift)
        }
        return CardQuad(moved[0], moved[1], moved[2], moved[3])
    }

    /**
     * Perspective-warps [quad] onto a landscape bitmap. Returns null when the
     * transform cannot be built; the caller then keeps the unrectified source.
     */
    internal fun rectifyCard(
        source: Bitmap,
        quad: CardQuad,
        maxLongSide: Int,
        margin: Float = RECTIFIED_MARGIN,
    ): Bitmap? {
        val landscape = quad.landscape().let { if (margin > 0f) it.expanded(margin) else it }
        val top = distance(landscape.topLeft, landscape.topRight)
        val bottom = distance(landscape.bottomLeft, landscape.bottomRight)
        val left = distance(landscape.topLeft, landscape.bottomLeft)
        val right = distance(landscape.topRight, landscape.bottomRight)
        val longEdge = maxOf((top + bottom) / 2f, (left + right) / 2f)
        val minimumWidth = MIN_RECTIFIED_WIDTH.coerceAtMost(maxLongSide)
        val width = longEdge.roundToInt().coerceIn(minimumWidth, maxLongSide)
        val height = (width / CARD_ASPECT_RATIO).roundToInt().coerceAtLeast(1)
        val points = landscape.points()
        return if (OpenCvSupport.isAvailable()) {
            runCatching { openCvWarp(source, points, width, height) }.getOrNull()
        } else {
            matrixWarp(source, points, width, height)
        }
    }

    /**
     * Picks the row of the OCR line that most looks like the card number, or
     * null when no line carries enough digits. Used to refine the line crop
     * after a successful full-card pass.
     */
    internal fun numberRowFromLines(
        lines: List<OcrLine>,
        cardWidth: Int,
        cardHeight: Int,
    ): NumberRow? {
        if (cardWidth <= 0 || cardHeight <= 0) return null
        val best = lines.asSequence()
            .filter { it.bottom > it.top && it.text.count(Char::isDigit) >= MIN_ROW_DIGITS }
            .maxByOrNull { it.text.count(Char::isDigit) } ?: return null
        val center = ((best.top + best.bottom) / 2f) / cardHeight
        if (center !in 0.15f..0.85f) return null
        // ML Kit's line box can merge neighbouring rows, so its height is an
        // upper bound on the glyph size, not the glyph size. Padding by 1.3x and
        // capping at a fifth of the card turned that into a 40% strip that read
        // worse than the whole card. Keep the crop tight around the line.
        val half = (((best.bottom - best.top).toFloat() / cardHeight) * 1.3f)
            .coerceIn(0.07f, 0.10f)
        val top = (center - half).coerceIn(0.15f, 0.80f)
        val bottom = (center + half).coerceIn(top + 0.05f, 0.85f)
        return NumberRow(top, bottom)
    }

    /** Pixel bounds of [row] inside a card image, as left/top/right/bottom. */
    internal fun rowCropBounds(cardWidth: Int, cardHeight: Int, row: NumberRow): IntArray {
        val top = (cardHeight * row.topRatio).roundToInt().coerceIn(0, cardHeight - 1)
        val bottom = (cardHeight * row.bottomRatio).roundToInt().coerceIn(top + 1, cardHeight)
        return intArrayOf(0, top, cardWidth, bottom)
    }

    /**
     * Crops a padded strip around an OCR line box and enlarges it to the size cap.
     *
     * A pass that already read part of the number has located the line, which is
     * better information than any fixed card ratio. Re-reading just that strip,
     * larger, is the cheapest way to pick up the digits the first pass dropped.
     * A fragment identifies the baseline, not the horizontal extent of the PAN.
     */
    internal fun cropLineForOcr(
        source: Bitmap,
        line: Rect,
        maxLongSide: Int,
        flatten: Boolean,
    ): Bitmap {
        val padY = (line.height() * 0.45f).roundToInt().coerceAtLeast(2)
        val top = (line.top - padY).coerceIn(0, source.height - 1)
        val bottom = (line.bottom + padY).coerceIn(top + 1, source.height)
        val crop = Bitmap.createBitmap(source, 0, top, source.width, bottom - top)
        val scaled = scaleToCap(crop, maxLongSide)
        if (scaled !== crop && crop !== source) crop.recycle()
        if (!flatten) return scaled
        return flattenIllumination(scaled).also { if (it !== scaled && scaled !== source) scaled.recycle() }
    }

    /**
     * Crops the number band and enlarges it to the size cap, with no filtering.
     *
     * The band is the widest crop that still excludes the card's other rows, so
     * it survives a number printed away from the usual line. It stays
     * unfiltered on purpose: equalisation on a band that is mostly one flat card
     * face is close to the identity, and on a reflective face it amplifies the
     * artwork into text-shaped noise the recognizer then reports as text.
     */
    internal fun prepareBankCardNumberBandForOcr(
        source: Bitmap,
        maxLongSide: Int,
        row: NumberRow = NUMBER_BAND_ROW,
    ): Bitmap = cropBandAtCap(source, maxLongSide, row)

    /** Makes a locally thresholded edge image for embossed digits with little color contrast. */
    internal fun prepareBankCardNumberBandBinaryForOcr(
        source: Bitmap,
        maxLongSide: Int,
        row: NumberRow = NUMBER_BAND_ROW,
    ): Bitmap {
        val scaled = cropBandAtCap(source, maxLongSide, row)
        return adaptiveThresholdBitmap(scaled, EDGE_THRESHOLD)
            .also { if (it !== scaled) scaled.recycle() }
    }

    /** Crops [row] and scales the long side to [maxLongSide]. Does not recycle [source]. */
    private fun cropBandAtCap(source: Bitmap, maxLongSide: Int, row: NumberRow): Bitmap {
        val bounded = enforceMaxLongSide(source, maxLongSide)
        val band = cropRow(bounded, row)
        if (bounded !== source && bounded !== band) bounded.recycle()
        return scaleToCap(band, maxLongSide).also { if (it !== band) band.recycle() }
    }

    /** Tight number-line crop at the size cap, with no filtering. */
    internal fun prepareBankCardNumberLineRawForOcr(
        source: Bitmap,
        maxLongSide: Int,
        row: NumberRow = NUMBER_LINE_ROW,
    ): Bitmap = enlargeNumberLine(source, maxLongSide, row)

    /**
     * Same as [prepareBankCardNumberLineForOcr] but with a stronger relief for
     * very low-contrast embossing on a bright card face. Clipping is expected;
     * the point is to make the stroke direction visible to the recognizer.
     */
    internal fun prepareBankCardNumberLineStrongForOcr(
        source: Bitmap,
        maxLongSide: Int,
        row: NumberRow = NUMBER_LINE_ROW,
    ): Bitmap {
        val enlarged = enlargeNumberLine(source, maxLongSide, row)
        val result = flattenIllumination(enlarged, ILLUMINATION_GAIN_STRONG)
        if (result !== enlarged) enlarged.recycle()
        return result
    }

    /**
     * Crops the number line, enlarges it to the size cap, then flattens the
     * card face's own brightness variation.
     *
     * Embossed digits tinted close to the card face have almost no contrast on
     * the raw crop, and the part of the number that crosses a printed graphic
     * (a map, a hologram, a light patch) has less. CLAHE cannot recover that —
     * on a band that is mostly one flat colour its equalisation table is close
     * to the identity. Subtracting a blurred copy and amplifying the difference
     * turns every stroke into a relief against a uniform mid-grey, whatever the
     * background brightness.
     *
     * Returns a NEW bitmap; [source] is untouched.
     */
    internal fun prepareBankCardNumberLineForOcr(
        source: Bitmap,
        maxLongSide: Int,
        row: NumberRow = NUMBER_LINE_ROW,
    ): Bitmap {
        val enlarged = enlargeNumberLine(source, maxLongSide, row)
        val result = flattenIllumination(enlarged)
        if (result !== enlarged) enlarged.recycle()
        return result
    }

    /**
     * Binarized counterpart of [prepareBankCardNumberLineForOcr]: after
     * flattening, the card face sits at [FLATTENED_LEVEL] and only the strokes
     * deviate from it, in either direction (a raised digit is brighter than the
     * face, its shadowed edge darker). Because the background window is far
     * wider than a stroke, the stroke centre keeps most of the deviation and
     * comes out solid rather than outlined.
     *
     * Returns null when the flattened ROI has no usable stroke signal, so the
     * caller can skip an OCR pass that would only see amplified card artwork.
     * Otherwise returns a NEW bitmap; [source] is untouched.
     */
    internal fun prepareBankCardNumberLineAdaptiveForOcr(
        source: Bitmap,
        maxLongSide: Int,
        row: NumberRow = NUMBER_LINE_ROW,
    ): Bitmap? {
        val enlarged = enlargeNumberLine(source, maxLongSide, row)
        val flattened = flattenIllumination(enlarged)
        if (flattened !== enlarged) enlarged.recycle()
        if (!hasUsableStrokeSignal(flattened)) {
            flattened.recycle()
            return null
        }
        val result = strokeThreshold(flattened)
        if (result !== flattened) flattened.recycle()
        return result
    }

    /** Samples the flattened ROI: too few or too many deviations mean no digit strokes. */
    private fun hasUsableStrokeSignal(source: Bitmap): Boolean {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return false
        val stepX = (width / 240).coerceAtLeast(1)
        val stepY = (height / 240).coerceAtLeast(1)
        var sampled = 0
        var strokes = 0
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                if (abs(Color.red(source.getPixel(x, y)) - FLATTENED_LEVEL) > STROKE_LEVEL_DELTA) {
                    strokes++
                }
                sampled++
                x += stepX
            }
            y += stepY
        }
        if (sampled == 0) return false
        val ratio = strokes.toFloat() / sampled
        return ratio in MIN_STROKE_SIGNAL_RATIO..MAX_STROKE_SIGNAL_RATIO
    }

    /** Crops [row], then scales the long side to [maxLongSide]. */
    private fun enlargeNumberLine(source: Bitmap, maxLongSide: Int, row: NumberRow): Bitmap {
        val bounded = enforceMaxLongSide(source, maxLongSide)
        val line = cropRow(bounded, row)
        if (bounded !== source && bounded !== line) bounded.recycle()
        return scaleToCap(line, maxLongSide).also { if (it !== line) line.recycle() }
    }

    /** Scales the long side to [maxLongSide], up or down. Does not recycle [source]. */
    private fun scaleToCap(source: Bitmap, maxLongSide: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest == maxLongSide) return source
        val scale = maxLongSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    private fun cropRow(source: Bitmap, row: NumberRow): Bitmap {
        val bounds = rowCropBounds(source.width, source.height, row)
        return Bitmap.createBitmap(
            source,
            bounds[0],
            bounds[1],
            bounds[2] - bounds[0],
            bounds[3] - bounds[1],
        )
    }

    // ---------------------------------------------------------------------
    // Card detection
    // ---------------------------------------------------------------------

    /**
     * Marks pixels whose colour differs from the border median. The border is
     * sampled on all four sides so a card that touches one edge does not
     * dominate the estimate; the median rejects a card corner that reaches
     * into the ring.
     */
    private fun buildCardMask(
        pixels: IntArray,
        width: Int,
        height: Int,
        backgroundDistance: Float,
    ): ByteArray? {
        val border = (minOf(width, height) / 24).coerceIn(2, 24)
        val redHistogram = IntArray(256)
        val greenHistogram = IntArray(256)
        val blueHistogram = IntArray(256)
        var samples = 0

        fun sample(x: Int, y: Int) {
            val color = pixels[y * width + x]
            redHistogram[Color.red(color)]++
            greenHistogram[Color.green(color)]++
            blueHistogram[Color.blue(color)]++
            samples++
        }

        for (y in 0 until border) {
            for (x in 0 until width) {
                sample(x, y)
                sample(x, height - 1 - y)
            }
        }
        for (x in 0 until border) {
            for (y in border until height - border) {
                sample(x, y)
                sample(width - 1 - x, y)
            }
        }
        if (samples == 0) return null

        val backgroundRed = medianFromHistogram(redHistogram, samples)
        val backgroundGreen = medianFromHistogram(greenHistogram, samples)
        val backgroundBlue = medianFromHistogram(blueHistogram, samples)
        val thresholdSq = backgroundDistance * backgroundDistance

        val mask = ByteArray(pixels.size)
        var cardPixels = 0
        for (index in pixels.indices) {
            val color = pixels[index]
            val red = Color.red(color) - backgroundRed
            val green = Color.green(color) - backgroundGreen
            val blue = Color.blue(color) - backgroundBlue
            if (red * red + green * green + blue * blue >= thresholdSq) {
                mask[index] = 1
                cardPixels++
            }
        }
        if (cardPixels < pixels.size * MIN_CARD_AREA_RATIO) return null
        return mask
    }

    private fun medianFromHistogram(histogram: IntArray, total: Int): Int {
        val target = total / 2
        var cumulative = 0
        for (value in histogram.indices) {
            cumulative += histogram[value]
            if (cumulative > target) return value
        }
        return 0
    }

    /** 3x3 opening: drops isolated texture without eroding the card away. */
    private fun openMask(mask: ByteArray, width: Int, height: Int): ByteArray {
        if (width < 3 || height < 3) return mask
        val eroded = ByteArray(mask.size)
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                if (mask[index].toInt() == 0) continue
                if (mask[index - 1].toInt() != 0 &&
                    mask[index + 1].toInt() != 0 &&
                    mask[index - width].toInt() != 0 &&
                    mask[index + width].toInt() != 0
                ) {
                    eroded[index] = 1
                }
            }
        }
        val dilated = ByteArray(mask.size)
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                if (eroded[index].toInt() != 0 ||
                    eroded[index - 1].toInt() != 0 ||
                    eroded[index + 1].toInt() != 0 ||
                    eroded[index - width].toInt() != 0 ||
                    eroded[index + width].toInt() != 0
                ) {
                    dilated[index] = 1
                }
            }
        }
        return dilated
    }

    /** True when any foreground pixel sits near the frame centre. */
    private fun isCentreCovered(mask: ByteArray, width: Int, height: Int): Boolean {
        // 20% of the short side tolerates an off-centre card while still
        // rejecting the background margin of a frame-filling photo.
        val radius = (minOf(width, height) * 0.20f).roundToInt().coerceAtLeast(4)
        val centreX = width / 2
        val centreY = height / 2
        val left = (centreX - radius).coerceAtLeast(0)
        val right = (centreX + radius).coerceAtMost(width - 1)
        val top = (centreY - radius).coerceAtLeast(0)
        val bottom = (centreY + radius).coerceAtMost(height - 1)
        for (y in top..bottom) {
            for (x in left..right) {
                if (mask[y * width + x].toInt() != 0) return true
            }
        }
        return false
    }

    /** OpenCV path: largest external contour, reduced to its four extreme points. */
    private fun openCvLargestQuad(mask: ByteArray, width: Int, height: Int): CardQuad? {
        val binary = Mat(height, width, CvType.CV_8UC1)
        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        try {
            val scaled = ByteArray(mask.size) {
                if (mask[it].toInt() != 0) 255.toByte() else 0
            }
            binary.put(0, 0, scaled)
            Imgproc.findContours(
                binary,
                contours,
                hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE,
            )
            var largest: MatOfPoint? = null
            var largestArea = 0.0
            for (contour in contours) {
                // A card in view does not reach the frame edge; background the mask
                // also marked (a hand, the desk) usually does and would swallow it.
                val box = Geometry.boundingRect(contour)
                if (box.x <= 1 || box.y <= 1 || box.x + box.width >= width - 1 || box.y + box.height >= height - 1) {
                    continue
                }
                val area = Geometry.contourArea(contour)
                if (area > largestArea) {
                    largestArea = area
                    largest = contour
                }
            }
            val points = largest?.toArray() ?: return null
            if (points.size < 4) return null
            val accumulator = QuadAccumulator()
            points.forEach { accumulator.add(it.x.toFloat(), it.y.toFloat()) }
            return accumulator.toQuad()
        } finally {
            contours.forEach { it.release() }
            hierarchy.release()
            binary.release()
        }
    }

    /**
     * Edge path for when the colour mask finds no card: Canny edges on a
     * blurred grey copy, closed so a rounded corner or a finger over the edge
     * does not break the outline, then every contour that simplifies
     * (`approxPolyDP`) to a convex four-to-six-point polygon is a candidate.
     * Candidates must be centred in the frame, which keeps a monitor or book
     * edge off to the side from being taken for the card. Among those, the
     * innermost card-shaped one wins, so a card held over paper or a book is
     * preferred to the larger rectangle around it.
     */
    private fun openCvEdgeQuad(
        analysis: Bitmap,
        trace: StringBuilder,
        tuning: CardDetectionTuning,
        supported: (CardQuad) -> Boolean,
    ): CardQuad? {
        val width = analysis.width
        val height = analysis.height
        val rgba = Mat()
        val gray = Mat()
        val edges = Mat()
        val hierarchy = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(EDGE_CLOSE_KERNEL, EDGE_CLOSE_KERNEL))
        val contours = ArrayList<MatOfPoint>()
        try {
            Utils.bitmapToMat(analysis, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(tuning.edgeBlur, tuning.edgeBlur), 0.0)
            // Low fixed thresholds: a light card on white paper changes by only
            // 20-40 grey levels at its edge. Brightness-scaled thresholds put that
            // out of reach on a bright desk; the blur keeps sensor noise below them,
            // and shape plus edge support filter the extra contours.
            Imgproc.Canny(gray, edges, tuning.cannyLow, tuning.cannyHigh)
            Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE, kernel)
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            val minPerimeter = 2.0 * (width + height) * MIN_CARD_EDGE_RATIO
            val candidates = mutableListOf<Pair<CardQuad, Float>>()
            var polygons = 0
            val shapes = mutableListOf<String>()
            var offCentre = 0
            var unsupported = 0
            val shapeFailures = mutableMapOf<String, Int>()
            for (contour in contours) {
                val points = contour.toArray()
                if (points.size < 4) continue
                val hullIndices = MatOfInt()
                var hull: MatOfPoint2f? = null
                try {
                    // The hull bridges what breaks a card outline in practice: a
                    // finger, glare or printing that touches the edge.
                    Geometry.convexHull(contour, hullIndices)
                    val hullPoints = hullIndices.toArray().map { points[it] }
                    if (hullPoints.size < 4) continue
                    val curve = MatOfPoint2f(*hullPoints.toTypedArray())
                    hull = curve
                    val perimeter = Geometry.arcLength(curve, true)
                    if (perimeter < minPerimeter) continue
                    val corners = simplifyToCorners(curve, perimeter)
                    polygons++
                    val accumulator = QuadAccumulator()
                    corners.forEach { accumulator.add(it.x.toFloat(), it.y.toFloat()) }
                    val quad = accumulator.toQuad() ?: continue
                    if (AppLog.enabled) shapes += String.format(
                        Locale.ROOT,
                        "%.1f%%/r%.2f%s",
                        polygonArea(listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)) * 100f /
                            (width * height),
                        quad.aspect(),
                        if (quad.isCentred(width, height)) "/c" else "",
                    )
                    val failure = plausibilityFailure(quad, width, height)
                    if (failure != null) {
                        shapeFailures[failure] = (shapeFailures[failure] ?: 0) + 1
                        continue
                    }
                    if (!quad.isCentred(width, height)) {
                        offCentre++
                        continue
                    }
                    if (!supported(quad)) {
                        unsupported++
                        continue
                    }
                    candidates += quad to polygonArea(listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft))
                } finally {
                    hullIndices.release()
                    hull?.release()
                }
            }
            trace.append("contours=${contours.size} polys=$polygons ${shapes.sortedDescending().take(6)} shape=$shapeFailures ")
                .append("offCentre=$offCentre unsupported=$unsupported ok=${candidates.size}")
            // A card lying on paper, a book or a screen nests inside that object's
            // outline: the innermost card-shaped candidate is the card itself.
            return candidates.filter { (quad, _) -> quad.aspect() in MIN_CARD_LIKE_ASPECT..MAX_CARD_LIKE_ASPECT }
                .minByOrNull { it.second }?.first
                ?: candidates.maxByOrNull { it.second }?.first
        } finally {
            contours.forEach { it.release() }
            rgba.release()
            gray.release()
            edges.release()
            hierarchy.release()
            kernel.release()
        }
    }

    /**
     * Reduces a convex outline to its corners: the tightest `approxPolyDP`
     * tolerance that leaves four to six points (a rounded or chipped corner
     * may keep an extra one), else the minimum-area rectangle around it.
     */
    private fun simplifyToCorners(hull: MatOfPoint2f, perimeter: Double): Array<Point> {
        for (epsilon in EDGE_POLY_EPSILONS) {
            val approx = MatOfPoint2f()
            try {
                Geometry.approxPolyDP(hull, approx, perimeter * epsilon, true)
                val simplified = approx.toArray()
                if (simplified.size in 4..6) return simplified
                if (simplified.size < 4) break
            } finally {
                approx.release()
            }
        }
        val box = Array(4) { Point() }
        Geometry.minAreaRect(hull).points(box)
        return box
    }

    /** Kotlin path: 4-connected components, largest one reduced to its extremes. */
    private fun kotlinLargestQuad(mask: ByteArray, width: Int, height: Int): CardQuad? {
        val labels = IntArray(mask.size) { -1 }
        val stack = IntArray(mask.size)
        var label = 0
        var bestLabel = -1
        var bestSize = 0

        for (start in mask.indices) {
            if (mask[start].toInt() == 0 || labels[start] != -1) continue
            var top = 0
            stack[top++] = start
            labels[start] = label
            var size = 0
            var touchesBorder = false
            while (top > 0) {
                val index = stack[--top]
                size++
                val x = index % width
                val y = index / width
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) touchesBorder = true
                if (x > 0) {
                    val next = index - 1
                    if (mask[next].toInt() != 0 && labels[next] == -1) {
                        labels[next] = label
                        stack[top++] = next
                    }
                }
                if (x < width - 1) {
                    val next = index + 1
                    if (mask[next].toInt() != 0 && labels[next] == -1) {
                        labels[next] = label
                        stack[top++] = next
                    }
                }
                if (y > 0) {
                    val next = index - width
                    if (mask[next].toInt() != 0 && labels[next] == -1) {
                        labels[next] = label
                        stack[top++] = next
                    }
                }
                if (y < height - 1) {
                    val next = index + width
                    if (mask[next].toInt() != 0 && labels[next] == -1) {
                        labels[next] = label
                        stack[top++] = next
                    }
                }
            }
            // As in the OpenCV path: background reaching the frame edge is not the card.
            if (!touchesBorder && size > bestSize) {
                bestSize = size
                bestLabel = label
            }
            label++
        }
        if (bestLabel < 0) return null

        val accumulator = QuadAccumulator()
        for (index in mask.indices) {
            if (labels[index] == bestLabel) {
                accumulator.add((index % width).toFloat(), (index / width).toFloat())
            }
        }
        return accumulator.toQuad()
    }

    /** Collects the four extreme points of a convex point set. */
    private class QuadAccumulator {
        private var topLeft: PointF? = null
        private var topRight: PointF? = null
        private var bottomRight: PointF? = null
        private var bottomLeft: PointF? = null
        private var minSum = Float.MAX_VALUE
        private var maxSum = -Float.MAX_VALUE
        private var minDifference = Float.MAX_VALUE
        private var maxDifference = -Float.MAX_VALUE

        fun add(x: Float, y: Float) {
            val sum = x + y
            val difference = x - y
            if (sum < minSum) {
                minSum = sum
                topLeft = PointF(x, y)
            }
            if (sum > maxSum) {
                maxSum = sum
                bottomRight = PointF(x, y)
            }
            if (difference > maxDifference) {
                maxDifference = difference
                topRight = PointF(x, y)
            }
            if (difference < minDifference) {
                minDifference = difference
                bottomLeft = PointF(x, y)
            }
        }

        fun toQuad(): CardQuad? {
            val topLeft = topLeft ?: return null
            val topRight = topRight ?: return null
            val bottomRight = bottomRight ?: return null
            val bottomLeft = bottomLeft ?: return null
            return CardQuad(topLeft, topRight, bottomRight, bottomLeft)
        }
    }

    /**
     * True when the image really changes across at least three of the quad's
     * sides (one may be under a finger). A card edge is a step, or at least a
     * thin outline; vignetting, a lamp's falloff or a shadow is a gradient that
     * changes little across a few pixels, so a quad traced around one by the
     * colour mask is rejected. Each side is probed at evenly spaced points away
     * from the rounded corners, with a short profile across the side; a probe
     * counts when any two profile samples differ by the tuning's support distance.
     */
    private fun hasEdgeSupport(
        pixels: IntArray,
        width: Int,
        height: Int,
        quad: CardQuad,
        distance: Float,
    ): Boolean = edgeSupportSides(pixels, width, height, quad, distance) >= MIN_SUPPORTED_SIDES

    private fun edgeSupportSides(
        pixels: IntArray,
        width: Int,
        height: Int,
        quad: CardQuad,
        distance: Float,
    ): Int {
        val corners = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        val reach = (minOf(width, height) * EDGE_PROFILE_REACH).coerceAtLeast(2f)
        val thresholdSq = distance * distance
        val profile = IntArray(EDGE_PROFILE_POINTS)
        var supportedSides = 0
        for (side in corners.indices) {
            val start = corners[side]
            val end = corners[(side + 1) % corners.size]
            val length = distance(start, end)
            if (length < 1f) continue
            val normalX = -(end.y - start.y) / length
            val normalY = (end.x - start.x) / length
            var probes = 0
            var strong = 0
            for (step in 0 until EDGE_PROBES_PER_SIDE) {
                val t = EDGE_PROBE_INSET + (1f - 2 * EDGE_PROBE_INSET) * step / (EDGE_PROBES_PER_SIDE - 1)
                val x = start.x + (end.x - start.x) * t
                val y = start.y + (end.y - start.y) * t
                var inBounds = true
                for (point in 0 until EDGE_PROFILE_POINTS) {
                    val along = reach * (2f * point / (EDGE_PROFILE_POINTS - 1) - 1f)
                    val px = (x + normalX * along).roundToInt()
                    val py = (y + normalY * along).roundToInt()
                    if (px !in 0 until width || py !in 0 until height) {
                        inBounds = false
                        break
                    }
                    profile[point] = pixels[py * width + px]
                }
                if (!inBounds) continue
                probes++
                if (profileHasStep(profile, thresholdSq)) strong++
            }
            if (probes > 0 && strong >= probes * EDGE_SUPPORT_RATIO) supportedSides++
        }
        return supportedSides
    }

    private fun profileHasStep(profile: IntArray, thresholdSq: Float): Boolean {
        for (first in profile.indices) {
            for (second in first + 1 until profile.size) {
                val red = Color.red(profile[first]) - Color.red(profile[second])
                val green = Color.green(profile[first]) - Color.green(profile[second])
                val blue = Color.blue(profile[first]) - Color.blue(profile[second])
                if (red * red + green * green + blue * blue >= thresholdSq) return true
            }
        }
        return false
    }

    private fun isPlausibleCardQuad(quad: CardQuad, width: Int, height: Int): Boolean =
        plausibilityFailure(quad, width, height) == null

    /** Why [quad] is not card-shaped, for the redacted detection trace; null when it is. */
    private fun plausibilityFailure(quad: CardQuad, width: Int, height: Int): String? {
        val points = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        if (points.any { it.x < -2f || it.x > width + 2f || it.y < -2f || it.y > height + 2f }) {
            return "bounds"
        }
        val area = polygonArea(points)
        if (area < width * height * MIN_CARD_AREA_RATIO) return "small"
        if (area > width * height * MAX_CARD_AREA_RATIO) return "large"
        // A card in view has all four corners inside the frame. A corner on the
        // border means the card runs off the image (or the quad is background the
        // mask marked), so the crop would not be the whole card.
        val margin = (minOf(width, height) * BORDER_TOUCH_RATIO).coerceAtLeast(2f)
        if (points.any { it.x <= margin || it.x >= width - margin || it.y <= margin || it.y >= height - margin }) {
            return "border"
        }

        val top = distance(quad.topLeft, quad.topRight)
        val right = distance(quad.topRight, quad.bottomRight)
        val bottom = distance(quad.bottomLeft, quad.bottomRight)
        val left = distance(quad.topLeft, quad.bottomLeft)
        val minEdge = minOf(top, right, bottom, left)
        if (minEdge < minOf(width, height) * MIN_CARD_EDGE_RATIO) return "short"
        if (max(top, bottom) / min(top, bottom).coerceAtLeast(1f) > MAX_EDGE_PAIR_RATIO) return "skew"
        if (max(left, right) / min(left, right).coerceAtLeast(1f) > MAX_EDGE_PAIR_RATIO) return "skew"

        val averageWidth = (top + bottom) / 2f
        val averageHeight = (left + right) / 2f
        val aspect = max(averageWidth, averageHeight) /
            min(averageWidth, averageHeight).coerceAtLeast(1f)
        if (aspect !in MIN_CARD_ASPECT..MAX_CARD_ASPECT) return "aspect"

        val angles = listOf(
            angleAt(quad.bottomLeft, quad.topLeft, quad.topRight),
            angleAt(quad.topLeft, quad.topRight, quad.bottomRight),
            angleAt(quad.topRight, quad.bottomRight, quad.bottomLeft),
            angleAt(quad.bottomRight, quad.bottomLeft, quad.topLeft),
        )
        return if (angles.all { it in MIN_CORNER_ANGLE..MAX_CORNER_ANGLE }) null else "angle"
    }

    private fun polygonArea(points: List<PointF>): Float {
        var sum = 0f
        for (index in points.indices) {
            val current = points[index]
            val next = points[(index + 1) % points.size]
            sum += current.x * next.y - next.x * current.y
        }
        return abs(sum) / 2f
    }

    private fun angleAt(previous: PointF, corner: PointF, next: PointF): Float {
        val firstX = previous.x - corner.x
        val firstY = previous.y - corner.y
        val secondX = next.x - corner.x
        val secondY = next.y - corner.y
        val magnitude = hypot(firstX, firstY) * hypot(secondX, secondY)
        if (magnitude == 0f) return 0f
        val cosine = ((firstX * secondX + firstY * secondY) / magnitude).coerceIn(-1f, 1f)
        return acos(cosine) * 180f / Math.PI.toFloat()
    }

    private fun distance(first: PointF, second: PointF): Float =
        hypot(first.x - second.x, first.y - second.y)

    // ---------------------------------------------------------------------
    // Perspective warp
    // ---------------------------------------------------------------------

    private fun matrixWarp(source: Bitmap, srcPoints: FloatArray, width: Int, height: Int): Bitmap? {
        val dstPoints = floatArrayOf(
            0f, 0f,
            (width - 1).toFloat(), 0f,
            (width - 1).toFloat(), (height - 1).toFloat(),
            0f, (height - 1).toFloat(),
        )
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(srcPoints, 0, dstPoints, 0, 4)) return null
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        // White, not transparent: a transparent edge becomes black in ML Kit.
        output.eraseColor(Color.WHITE)
        Canvas(output).drawBitmap(
            source,
            matrix,
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        return output
    }

    private fun openCvWarp(source: Bitmap, srcPoints: FloatArray, width: Int, height: Int): Bitmap {
        val src = Mat(4, 1, CvType.CV_32FC2)
        val dst = Mat(4, 1, CvType.CV_32FC2)
        val rgba = Mat()
        val warped = Mat()
        var transform: Mat? = null
        try {
            src.put(0, 0, srcPoints)
            dst.put(
                0,
                0,
                floatArrayOf(
                    0f, 0f,
                    (width - 1).toFloat(), 0f,
                    (width - 1).toFloat(), (height - 1).toFloat(),
                    0f, (height - 1).toFloat(),
                ),
            )
            val perspective = Geometry.getPerspectiveTransform(src, dst)
            transform = perspective
            Utils.bitmapToMat(source, rgba)
            Imgproc.warpPerspective(
                rgba,
                warped,
                perspective,
                Size(width.toDouble(), height.toDouble()),
                Imgproc.INTER_LINEAR,
                Core.BORDER_CONSTANT,
                Scalar(255.0, 255.0, 255.0, 255.0),
            )
            return warped.toBitmap()
        } finally {
            src.release()
            dst.release()
            transform?.release()
            rgba.release()
            warped.release()
        }
    }

    // ---------------------------------------------------------------------
    // Pixel filters
    // ---------------------------------------------------------------------

    /** Integral-image local-mean threshold: strokes become black on white. */
    /**
     * Adaptive threshold over an already-grayscale buffer: a pixel darker than
     * its local mean by [bias] becomes black, everything else white. Used by
     * the ID-card variants, where strokes must stay dark and the card face
     * light; the bank-card filters use their own deviation rule below.
     */
    internal fun adaptiveThresholdGray(
        gray: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        bias: Int,
    ): Bitmap {
        val stride = width + 1
        val integral = LongArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0L
            for (x in 0 until width) {
                rowSum += gray[y * width + x]
                integral[(y + 1) * stride + x + 1] = integral[y * stride + x + 1] + rowSum
            }
        }
        val output = IntArray(gray.size)
        for (y in 0 until height) {
            val top = (y - radius).coerceAtLeast(0)
            val bottom = (y + radius + 1).coerceAtMost(height)
            for (x in 0 until width) {
                val left = (x - radius).coerceAtLeast(0)
                val right = (x + radius + 1).coerceAtMost(width)
                val sum = integral[bottom * stride + right] - integral[top * stride + right] -
                    integral[bottom * stride + left] + integral[top * stride + left]
                val mean = sum.toFloat() / ((right - left) * (bottom - top))
                output[y * width + x] = if (gray[y * width + x] < mean - bias) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, width, 0, 0, width, height)
        }
    }

    private fun adaptiveThresholdBitmap(source: Bitmap, threshold: Int): Bitmap {
        val width = source.width
        val height = source.height
        val radius = strokeWindowRadius(source)
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = IntArray(pixels.size) { index ->
            val color = pixels[index]
            (0.2126f * Color.red(color) + 0.7152f * Color.green(color) +
                0.0722f * Color.blue(color)).roundToInt()
        }
        val stride = width + 1
        val integral = LongArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0L
            for (x in 0 until width) {
                rowSum += gray[y * width + x]
                integral[(y + 1) * stride + x + 1] = integral[y * stride + x + 1] + rowSum
            }
        }
        val output = IntArray(gray.size)
        for (y in 0 until height) for (x in 0 until width) {
            val left = (x - radius).coerceAtLeast(0)
            val right = (x + radius + 1).coerceAtMost(width)
            val top = (y - radius).coerceAtLeast(0)
            val bottom = (y + radius + 1).coerceAtMost(height)
            val localSum = integral[bottom * stride + right] - integral[top * stride + right] -
                integral[bottom * stride + left] + integral[top * stride + left]
            val localMean = localSum / ((right - left) * (bottom - top))
            output[y * width + x] = if (abs(gray[y * width + x] - localMean) >= threshold) {
                Color.BLACK
            } else {
                Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, width, 0, 0, width, height)
        }
    }

    /**
     * Local-mean window radius for the stroke filters.
     *
     * Derived from the crop height, which tracks glyph size on a
     * card-normalized crop. A fixed radius is smaller than a single embossed
     * digit once the crop is enlarged to the size cap, so the window sat inside
     * the stroke and its mean became the stroke's own tone; thick digits then
     * came out as hollow outlines the recognizer could not read.
     */
    private fun strokeWindowRadius(source: Bitmap): Int =
        (source.height / STROKE_WINDOW_DIVISOR)
            .coerceIn(MIN_STROKE_WINDOW_RADIUS, MAX_STROKE_WINDOW_RADIUS)

    /** Grayscale minus its blurred self, amplified around mid-grey. */
    private fun flattenIlluminationBitmap(
        source: Bitmap,
        gain: Float = ILLUMINATION_GAIN,
    ): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = IntArray(pixels.size) { index ->
            val color = pixels[index]
            (0.2126f * Color.red(color) + 0.7152f * Color.green(color) +
                0.0722f * Color.blue(color)).roundToInt()
        }
        val radius = strokeWindowRadius(source)
        val stride = width + 1
        val integral = LongArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0L
            for (x in 0 until width) {
                rowSum += gray[y * width + x]
                integral[(y + 1) * stride + x + 1] = integral[y * stride + x + 1] + rowSum
            }
        }
        val output = IntArray(gray.size)
        for (y in 0 until height) for (x in 0 until width) {
            val left = (x - radius).coerceAtLeast(0)
            val right = (x + radius + 1).coerceAtMost(width)
            val top = (y - radius).coerceAtLeast(0)
            val bottom = (y + radius + 1).coerceAtMost(height)
            val localSum = integral[bottom * stride + right] - integral[top * stride + right] -
                integral[bottom * stride + left] + integral[top * stride + left]
            val localMean = localSum.toFloat() / ((right - left) * (bottom - top))
            val flattened = FLATTENED_LEVEL + (gray[y * width + x] - localMean) * gain
            val level = flattened.roundToInt().coerceIn(0, 255)
            output[y * width + x] = Color.rgb(level, level, level)
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, width, 0, 0, width, height)
        }
    }

    /** Thresholds a flattened image around its card-face level, both polarities. */
    private fun strokeThresholdBitmap(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            val deviation = abs(Color.red(pixels[i]) - FLATTENED_LEVEL)
            pixels[i] = if (deviation > STROKE_LEVEL_DELTA) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    /**
     * Native filter with a per-call Kotlin fallback: a native failure must
     * degrade one variant, not abort the whole scan.
     */
    private fun flattenIllumination(source: Bitmap, gain: Float = ILLUMINATION_GAIN): Bitmap {
        if (OpenCvSupport.isAvailable()) {
            runCatching { openCvFlattenIllumination(source, gain) }.getOrNull()?.let { return it }
        }
        return flattenIlluminationBitmap(source, gain)
    }

    /** Native stroke threshold with the same per-call Kotlin fallback. */
    private fun strokeThreshold(source: Bitmap): Bitmap {
        if (OpenCvSupport.isAvailable()) {
            runCatching { openCvStrokeThreshold(source) }.getOrNull()?.let { return it }
        }
        return strokeThresholdBitmap(source)
    }

    /** OpenCV counterpart of [flattenIlluminationBitmap]. */
    private fun openCvFlattenIllumination(
        source: Bitmap,
        gain: Float = ILLUMINATION_GAIN,
    ): Bitmap {
        val rgba = Mat()
        val gray = Mat()
        val background = Mat()
        val flattened = Mat()
        try {
            Utils.bitmapToMat(source, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            val radius = strokeWindowRadius(source)
            val window = (radius * 2 + 1).toDouble()
            // Box blur, not Gaussian: it matches the integral-image window the
            // Kotlin fallback uses, so both paths separate strokes the same way.
            Imgproc.blur(gray, background, Size(window, window))
            Core.addWeighted(
                gray,
                gain.toDouble(),
                background,
                -gain.toDouble(),
                FLATTENED_LEVEL.toDouble(),
                flattened
            )
            return flattened.toBitmap()
        } finally {
            rgba.release()
            gray.release()
            background.release()
            flattened.release()
        }
    }

    /** OpenCV counterpart of [strokeThresholdBitmap]. */
    private fun openCvStrokeThreshold(source: Bitmap): Bitmap {
        val rgba = Mat()
        val gray = Mat()
        val deviation = Mat()
        val binary = Mat()
        try {
            Utils.bitmapToMat(source, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Core.absdiff(gray, Scalar(FLATTENED_LEVEL.toDouble()), deviation)
            Imgproc.threshold(
                deviation,
                binary,
                STROKE_LEVEL_DELTA.toDouble(),
                255.0,
                Imgproc.THRESH_BINARY_INV
            )
            return binary.toBitmap()
        } finally {
            rgba.release()
            gray.release()
            deviation.release()
            binary.release()
        }
    }

    /**
     * Cuts the number line out of [card] as a level strip spanning the card's
     * full width, scaled so glyphs are [EMBOSSED_GLYPH_HEIGHT] px tall. The
     * fixed glyph height is what makes the shadow-filter windows below valid
     * for every photo resolution. Returns a new bitmap owned by the caller.
     */
    internal fun numberLineStrip(
        card: Bitmap,
        centerX: Float,
        centerY: Float,
        angleDegrees: Float,
        glyphHeight: Int,
    ): Bitmap {
        val scale = minOf(
            EMBOSSED_GLYPH_HEIGHT / glyphHeight.coerceAtLeast(1).toFloat(),
            MAX_STRIP_WIDTH / card.width.toFloat(),
        )
        val halfHeight = glyphHeight * STRIP_HALF_HEIGHT_RATIO
        val width = (card.width * scale).roundToInt().coerceAtLeast(1)
        val height = (halfHeight * 2 * scale).roundToInt().coerceAtLeast(1)
        val matrix = Matrix().apply {
            postTranslate(-centerX, -centerY)
            postRotate(-angleDegrees)
            postTranslate(centerX, halfHeight)
            postScale(scale, scale)
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { strip ->
            Canvas(strip).apply {
                drawColor(Color.WHITE)
                drawBitmap(card, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
    }

    /**
     * Shadow maps of an embossed [strip] from [numberLineStrip]: the median
     * background minus the luminance, inverted to dark glyphs on white.
     *
     * A median window wider than an embossed stroke erases the stroke but keeps
     * the straight step edges of printed artwork, so the difference holds the
     * relief shadows and little of a map or photo printed behind the digits.
     * Two windows, two contrast stretches and three blurs give the slot decoder
     * independent readings. Empty when OpenCV is unavailable.
     */
    internal fun embossedShadowVariants(strip: Bitmap): List<Bitmap> {
        if (!OpenCvSupport.isAvailable()) return emptyList()
        val rgba = Mat()
        val gray = Mat()
        val results = mutableListOf<Bitmap>()
        return try {
            Utils.bitmapToMat(strip, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            for (window in SHADOW_MEDIAN_WINDOWS) {
                val background = Mat()
                val shadow = Mat()
                try {
                    Imgproc.medianBlur(gray, background, window)
                    Core.subtract(background, gray, shadow)
                    for (blur in SHADOW_BLURS) {
                        val smoothed = Mat()
                        try {
                            if (blur > 0) {
                                Imgproc.GaussianBlur(shadow, smoothed, Size(blur.toDouble(), blur.toDouble()), 0.0)
                            } else {
                                shadow.copyTo(smoothed)
                            }
                            for (percentile in SHADOW_STRETCH_PERCENTILES) {
                                val ceiling = percentileOf(smoothed, percentile).coerceAtLeast(1)
                                val stretched = Mat()
                                val rgbaOut = Mat()
                                try {
                                    smoothed.convertTo(stretched, -1, 255.0 / ceiling, 0.0)
                                    Core.bitwise_not(stretched, stretched)
                                    Imgproc.cvtColor(stretched, rgbaOut, Imgproc.COLOR_GRAY2RGBA)
                                    results += rgbaOut.toBitmap()
                                } finally {
                                    stretched.release()
                                    rgbaOut.release()
                                }
                            }
                        } finally {
                            smoothed.release()
                        }
                    }
                } finally {
                    background.release()
                    shadow.release()
                }
            }
            results
        } catch (error: Exception) {
            results.forEach(Bitmap::recycle)
            emptyList()
        } finally {
            rgba.release()
            gray.release()
        }
    }

    /**
     * Stacks a printed upright label above [line]. ML Kit picks one reading
     * direction per image, and a lone strip of embossed 0/3/8 glyphs is close
     * to symmetric, so it is often read upside down; the label pins the
     * direction. The strip starts at y = [line] height in the result.
     */
    internal fun withOrientationAnchor(line: Bitmap): Bitmap =
        Bitmap.createBitmap(line.width, line.height * 2, Bitmap.Config.ARGB_8888).also { out ->
            Canvas(out).apply {
                drawColor(Color.WHITE)
                drawBitmap(line, 0f, line.height.toFloat(), null)
                drawText(
                    ORIENTATION_ANCHOR_TEXT,
                    line.height * 0.2f,
                    line.height * 0.7f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.BLACK
                        textSize = line.height * 0.45f
                    },
                )
            }
        }

    /**
     * Ink map of a shadow variant from [embossedShadowVariants] (dark glyphs on
     * white), for [decodeEmbossedSlots]. Glyphs fill the middle of a
     * [numberLineStrip], 1 / (2 * [STRIP_HALF_HEIGHT_RATIO]) of its height.
     */
    internal fun glyphInkMap(shadow: Bitmap): GlyphInkMap {
        val pixels = IntArray(shadow.width * shadow.height)
        shadow.getPixels(pixels, 0, shadow.width, 0, 0, shadow.width, shadow.height)
        val glyphHalf = shadow.height / (4 * STRIP_HALF_HEIGHT_RATIO)
        return GlyphInkMap(
            width = shadow.width,
            height = shadow.height,
            ink = FloatArray(pixels.size) { 255f - Color.red(pixels[it]) },
            glyphTop = (shadow.height / 2f - glyphHalf).roundToInt().coerceIn(0, shadow.height - 1),
            glyphBottom = (shadow.height / 2f + glyphHalf).roundToInt().coerceIn(1, shadow.height),
        )
    }

    private fun percentileOf(gray: Mat, percentile: Double): Int {
        val bytes = ByteArray((gray.total() * gray.channels()).toInt())
        gray.get(0, 0, bytes)
        val histogram = IntArray(256)
        for (value in bytes) histogram[value.toInt() and 0xFF]++
        val target = (bytes.size * percentile).toLong()
        var seen = 0L
        for (level in 0..255) {
            seen += histogram[level]
            if (seen >= target) return level
        }
        return 255
    }

    private const val EMBOSSED_GLYPH_HEIGHT = 125f
    private const val STRIP_HALF_HEIGHT_RATIO = 0.8f
    private const val MAX_STRIP_WIDTH = 2400f
    private const val ORIENTATION_ANCHOR_TEXT = "CARD NUMBER"
    // Tuned at a 125 px glyph: a quarter to a third of the glyph height.
    private val SHADOW_MEDIAN_WINDOWS = intArrayOf(25, 41)
    private val SHADOW_BLURS = intArrayOf(0, 3, 5)
    private val SHADOW_STRETCH_PERCENTILES = doubleArrayOf(0.97, 0.99)

    private fun Mat.toBitmap(): Bitmap =
        Bitmap.createBitmap(cols(), rows(), Bitmap.Config.ARGB_8888).also {
            Utils.matToBitmap(this, it)
        }

    /**
     * Rotate so the card's long edge is horizontal. Returns a NEW bitmap;
     * [source] is untouched — the caller keeps owning it and recycles it.
     * When [rotationDegrees] is 0 the source is returned as-is.
     */
    internal fun rotateToLandscape(source: Bitmap, rotationDegrees: Int): Bitmap {
        return rotate(source, rotationDegrees.toFloat())
    }

    /** Rotates by any angle. Returns [source] unchanged when the angle is zero. */
    internal fun rotate(source: Bitmap, rotationDegrees: Float): Bitmap {
        if (rotationDegrees % 360f == 0f) return source
        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /** Rotates and bounds the result, recycling only intermediate bitmaps. */
    internal fun rotateForOcr(source: Bitmap, rotationDegrees: Float, maxLongSide: Int): Bitmap {
        val rotated = rotate(source, rotationDegrees)
        val bounded = enforceMaxLongSide(rotated, maxLongSide)
        if (rotated !== source && bounded !== rotated) rotated.recycle()
        return bounded
    }

    /**
     * A display copy of the card a result was read from, turned by
     * [rotationDegrees] to the orientation OCR read it in and bounded to
     * [maxLongSide]. Always a new bitmap, so the scan pipeline can recycle
     * [source]; the copy lives only in memory for the result screen.
     */
    internal fun previewSnapshot(source: Bitmap, rotationDegrees: Float, maxLongSide: Int = PREVIEW_LONG_SIDE): Bitmap {
        val oriented = rotateForOcr(source, rotationDegrees, maxLongSide)
        return if (oriented === source) source.copy(Bitmap.Config.ARGB_8888, false) else oriented
    }

    private const val PREVIEW_LONG_SIDE = 1024

    /**
     * Scale so the long side is exactly [targetLongSide], up or down.
     * Returns [bitmap] unchanged when already at the target size.
     * Does NOT recycle [bitmap]; the caller keeps owning it.
     */
    internal fun scaleToLongSide(bitmap: Bitmap, targetLongSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest == targetLongSide) return bitmap
        val scale = targetLongSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    /**
     * Downscale so the long side is at most [maxLongSide], keeping aspect.
     * Does NOT recycle [bitmap]; the caller keeps owning it.
     */
    internal fun enforceMaxLongSide(bitmap: Bitmap, maxLongSide: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxLongSide) return bitmap
        val scale = maxLongSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap, (w * scale).roundToInt(), (h * scale).roundToInt(), true
        )
    }

    /**
     * Returns a NEW bitmap with the card-digit contrast boosted for OCR.
     * Caller owns recycling of [source] (untouched) and the result.
     */
    internal fun enhanceForOcr(source: Bitmap, maxLongSide: Int = 2048): Bitmap {
        val input = enforceMaxLongSide(source, maxLongSide)
        val w = input.width
        val h = input.height
        val src = IntArray(w * h)
        input.getPixels(src, 0, w, 0, 0, w, h)

        for (i in src.indices) {
            val color = src[i]
            src[i] = (0.2126f * Color.red(color) + 0.7152f * Color.green(color) +
                0.0722f * Color.blue(color)).roundToInt().coerceIn(0, 255)
        }
        val grayscale = src.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val index = y * w + x
            val value = grayscale[index]
            val localMean = (grayscale[index - 1] + grayscale[index + 1] +
                grayscale[index - w] + grayscale[index + w]) / 4f
            src[index] = (value + (value - localMean) * 0.75f).roundToInt().coerceIn(0, 255)
        }

        val tileW = minOf(CLAHE_TILES, w)
        val tileH = minOf(CLAHE_TILES, h)
        val tileLuts = Array(tileW * tileH) { t ->
            val tx = t % tileW
            val ty = t / tileW
            val x0 = tx * w / tileW
            val y0 = ty * h / tileH
            val x1 = (tx + 1) * w / tileW
            val y1 = (ty + 1) * h / tileH
            // Clip histogram at CLIP_RATIO to stop one specular highlight dominating.
            val hist = IntArray(256)
            for (y in y0 until y1) for (x in x0 until x1) hist[src[y * w + x]]++
            val total = (x1 - x0) * (y1 - y0)
            val clip = (total * CLIP_RATIO).toInt().coerceAtLeast(1)
            var excess = 0
            for (i in 0..255) if (hist[i] > clip) { excess += hist[i] - clip; hist[i] = clip }
            val redistribute = excess / 256
            var remainder = excess % 256
            var cumulative = 0
            val lut = IntArray(256)
            for (v in 0..255) {
                cumulative += hist[v] + redistribute + if (remainder-- > 0) 1 else 0
                lut[v] = (cumulative.toFloat() / total * 255f).roundToInt().coerceIn(0, 255)
            }
            lut
        }

        val out = IntArray(w * h)
        for (y in 0 until h) {
            val gridY = (y + 0.5f) * tileH / h - 0.5f
            val floorY = kotlin.math.floor(gridY).toInt()
            val ty = floorY.coerceIn(0, tileH - 1)
            val tyNext = (floorY + 1).coerceIn(0, tileH - 1)
            val fy = if (floorY in 0 until tileH - 1) gridY - floorY else 0f
            for (x in 0 until w) {
                val gridX = (x + 0.5f) * tileW / w - 0.5f
                val floorX = kotlin.math.floor(gridX).toInt()
                val tx = floorX.coerceIn(0, tileW - 1)
                val txNext = (floorX + 1).coerceIn(0, tileW - 1)
                val fx = if (floorX in 0 until tileW - 1) gridX - floorX else 0f
                val v = src[y * w + x]
                val a = tileLuts[ty * tileW + tx][v]
                val b = tileLuts[ty * tileW + txNext][v]
                val c = tileLuts[tyNext * tileW + tx][v]
                val d = tileLuts[tyNext * tileW + txNext][v]
                val top = (a * (1 - fx) + b * fx).roundToInt()
                val bottom = (c * (1 - fx) + d * fx).roundToInt()
                val boosted = (top * (1 - fy) + bottom * fy).roundToInt()
                out[y * w + x] = Color.rgb(boosted, boosted, boosted)
            }
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        // enforceMaxLongSide no longer recycles, so we own the scaled copy.
        if (input !== source) input.recycle()
        return result
    }

    // -----------------------------------------------------------------
    // Silver-embossed digit preprocessing
    // -----------------------------------------------------------------

    private const val OCR_BORDER_PX = 32
    private const val SILVER_MIN_BLOB_RATIO = 0.0008

    /**
     * Preprocessing for silver or white embossed digits on a coloured card.
     *
     * Standard grayscale averages colour channels, which loses contrast when
     * the card background is saturated (blue, green, gold). Silver/white text
     * has high values in ALL channels; a coloured background has at least one
     * low channel. `min(R,G,B)` extracts the "silver brightness": it stays
     * high for silver text and drops to the lowest channel of the background,
     * maximising the gap.
     *
     * Pipeline:
     * 1. Upscale to [maxLongSide] so each glyph has enough pixels.
     * 2. `min(R,G,B)` → single-channel "silver brightness" image.
     * 3. OpenCV CLAHE (clip=3.0, 8×8 tiles) for local contrast.
     * 4. Light Gaussian blur to suppress embossing speckle.
     * 5. Two output variants:
     *    - Soft: inverted grayscale (black text on white), retains detail.
     *    - Binary: Otsu threshold + small-blob removal + invert + white border.
     *
     * Returns up to 2 bitmaps (soft, binary). The caller owns them.
     * Falls back to Kotlin min-channel extraction when OpenCV is unavailable.
     */
    internal fun enhanceForOcrSilverEmbossed(
        source: Bitmap,
        maxLongSide: Int = 2048,
    ): List<Bitmap> {
        // Only downscale; upscaling a low-res card just blurs strokes.
        val input = enforceMaxLongSide(source, maxLongSide)
        return if (OpenCvSupport.isAvailable()) {
            val result = runCatching { openCvSilverEmbossed(input) }.getOrNull()
            if (input !== source) input.recycle()
            result ?: kotlinSilverEmbossed(source, maxLongSide)
        } else {
            if (input !== source) input.recycle()
            kotlinSilverEmbossed(source, maxLongSide)
        }
    }

    /**
     * OpenCV path: min(R,G,B) → CLAHE → Gaussian → soft + binary variants,
     * plus morphological-gradient and illumination-normalized variants for
     * very low-contrast embossing on gradient backgrounds.
     *
     * Returns up to 4 bitmaps:
     * 0. Soft inverted (standard CLAHE clip=3.0)
     * 1. Otsu binary (standard CLAHE clip=3.0)
     * 2. Morphological gradient (edge extraction of embossed strokes)
     * 3. Illumination-normalized binary (gradient-free, then Otsu)
     */
    private fun openCvSilverEmbossed(input: Bitmap): List<Bitmap> {
        val rgba = Mat()
        val rgb = Mat()
        try {
            Utils.bitmapToMat(input, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)

            // min(R,G,B) → silver brightness
            val channels = ArrayList<Mat>()
            Core.split(rgb, channels)
            val silver = Mat()
            Core.min(channels[0], channels[1], silver)
            Core.min(silver, channels[2], silver)
            channels.forEach { it.release() }

            val results = mutableListOf<Bitmap>()

            // --- Standard CLAHE (clip=3.0) variants ---
            val enhanced = Mat()
            Imgproc.createCLAHE(3.0, Size(8.0, 8.0)).apply(silver, enhanced)
            Imgproc.GaussianBlur(enhanced, enhanced, Size(3.0, 3.0), 0.0)

            // Variant A: soft inverted (black text on white, retains gradients)
            val soft = Mat()
            Core.bitwise_not(enhanced, soft)
            results += addOcrBorderMat(soft).toBitmap()
            soft.release()

            // Variant B: Otsu binary + small-blob removal + invert + border
            val binary = Mat()
            Imgproc.threshold(
                enhanced, binary, 0.0, 255.0,
                Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU,
            )
            removeSmallBlobsMat(binary, (binary.total() * SILVER_MIN_BLOB_RATIO).toInt())
            Core.bitwise_not(binary, binary)
            results += addOcrBorderMat(binary).toBitmap()
            binary.release()

            // --- Variant C: morphological gradient ---
            // Embossed digits catch light along their raised edges even when
            // the digit interior blends into the card face. The morphological
            // gradient (dilate − erode) extracts exactly those edge highlights,
            // producing a clean outline the recognizer can read as a glyph.
            val morphGrad = Mat()
            val kernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE, Size(3.0, 3.0),
            )
            Imgproc.morphologyEx(enhanced, morphGrad, Imgproc.MORPH_GRADIENT, kernel)
            kernel.release()
            // Normalize to full 0-255 range so faint gradients become visible.
            Core.normalize(morphGrad, morphGrad, 0.0, 255.0, Core.NORM_MINMAX)
            // Invert: OCR expects dark text on light background.
            Core.bitwise_not(morphGrad, morphGrad)
            results += addOcrBorderMat(morphGrad).toBitmap()
            morphGrad.release()
            enhanced.release()

            // --- Variant D: illumination-normalized ---
            // Dividing the silver channel by its own heavily blurred copy
            // cancels the background gradient (a blue card whose left side is
            // darker than the right becomes uniformly grey). CLAHE on the
            // flat result then treats every digit equally, and Otsu no longer
            // loses digits on the dark end of the gradient.
            val blurBig = Mat()
            // Large kernel ≫ digit size so digits vanish into the blur,
            // leaving only the slow illumination gradient.
            Imgproc.GaussianBlur(silver, blurBig, Size(ILLUM_NORM_BLUR, ILLUM_NORM_BLUR), 0.0)
            val silverFloat = Mat()
            val blurFloat = Mat()
            silver.convertTo(silverFloat, CvType.CV_32F)
            blurBig.convertTo(blurFloat, CvType.CV_32F, 1.0, 1.0) // +1 avoids div-by-zero
            blurBig.release()
            val divided = Mat()
            Core.divide(silverFloat, blurFloat, divided, 255.0)
            silverFloat.release()
            blurFloat.release()
            val normalized = Mat()
            divided.convertTo(normalized, CvType.CV_8U)
            divided.release()
            // CLAHE on the now-flat image.
            val normEnhanced = Mat()
            Imgproc.createCLAHE(4.0, Size(8.0, 8.0)).apply(normalized, normEnhanced)
            normalized.release()
            // Otsu threshold + blob removal + invert.
            val normBin = Mat()
            Imgproc.threshold(
                normEnhanced, normBin, 0.0, 255.0,
                Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU,
            )
            normEnhanced.release()
            removeSmallBlobsMat(normBin, (normBin.total() * SILVER_MIN_BLOB_RATIO).toInt())
            Core.bitwise_not(normBin, normBin)
            results += addOcrBorderMat(normBin).toBitmap()
            normBin.release()

            silver.release()
            return results
        } finally {
            rgba.release()
            rgb.release()
        }
    }

    // Gaussian kernel size for the illumination-normalization divisor.
    // Must be odd. Large enough to blur out digit strokes entirely so only
    // the slow background gradient remains (~51 at 2048px long side).
    private const val ILLUM_NORM_BLUR = 51.0

    /** Remove white connected components smaller than [minArea] pixels. */
    private fun removeSmallBlobsMat(bw: Mat, minArea: Int) {
        val labels = Mat()
        val stats = Mat()
        val centroids = Mat()
        try {
            val n = Imgproc.connectedComponentsWithStats(bw, labels, stats, centroids, 8)
            for (i in 1 until n) {
                val data = IntArray(5)
                stats.get(i, 0, data)
                if (data[Imgproc.CC_STAT_AREA] < minArea) {
                    val mask = Mat()
                    Core.compare(labels, Scalar(i.toDouble()), mask, Core.CMP_EQ)
                    bw.setTo(Scalar(0.0), mask)
                    mask.release()
                }
            }
        } finally {
            labels.release()
            stats.release()
            centroids.release()
        }
    }

    /** Adds a white border around a grayscale Mat for OCR edge tolerance. */
    private fun addOcrBorderMat(m: Mat, px: Int = OCR_BORDER_PX): Mat {
        val out = Mat()
        Core.copyMakeBorder(m, out, px, px, px, px, Core.BORDER_CONSTANT, Scalar(255.0))
        return out
    }

    /**
     * Kotlin fallback: extracts min(R,G,B), runs the custom CLAHE, and
     * returns a single soft-inverted variant (no blob removal without
     * OpenCV connected-components).
     */
    private fun kotlinSilverEmbossed(source: Bitmap, maxLongSide: Int): List<Bitmap> {
        val input = enforceMaxLongSide(source, maxLongSide)
        val w = input.width
        val h = input.height
        val pixels = IntArray(w * h)
        input.getPixels(pixels, 0, w, 0, 0, w, h)

        // min(R,G,B) extraction
        val src = IntArray(w * h)
        for (i in src.indices) {
            val color = pixels[i]
            src[i] = minOf(Color.red(color), Color.green(color), Color.blue(color))
        }

        // Local contrast sharpening
        val grayscale = src.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val idx = y * w + x
            val value = grayscale[idx]
            val localMean = (grayscale[idx - 1] + grayscale[idx + 1] +
                grayscale[idx - w] + grayscale[idx + w]) / 4f
            src[idx] = (value + (value - localMean) * 0.75f).roundToInt().coerceIn(0, 255)
        }

        // Custom CLAHE
        val tileW = minOf(CLAHE_TILES, w)
        val tileH = minOf(CLAHE_TILES, h)
        val tileLuts = Array(tileW * tileH) { t ->
            val tx = t % tileW; val ty = t / tileW
            val x0 = tx * w / tileW; val y0 = ty * h / tileH
            val x1 = (tx + 1) * w / tileW; val y1 = (ty + 1) * h / tileH
            val hist = IntArray(256)
            for (y in y0 until y1) for (x in x0 until x1) hist[src[y * w + x]]++
            val total = (x1 - x0) * (y1 - y0)
            val clip = (total * CLIP_RATIO).toInt().coerceAtLeast(1)
            var excess = 0
            for (i in 0..255) if (hist[i] > clip) { excess += hist[i] - clip; hist[i] = clip }
            val redistribute = excess / 256; var remainder = excess % 256
            var cumulative = 0
            val lut = IntArray(256)
            for (v in 0..255) {
                cumulative += hist[v] + redistribute + if (remainder-- > 0) 1 else 0
                lut[v] = (cumulative.toFloat() / total * 255f).roundToInt().coerceIn(0, 255)
            }
            lut
        }

        // Apply CLAHE and invert (black text on white)
        val border = OCR_BORDER_PX
        val outW = w + border * 2; val outH = h + border * 2
        val out = IntArray(outW * outH) { Color.WHITE }
        for (y in 0 until h) {
            val gridY = (y + 0.5f) * tileH / h - 0.5f
            val floorY = kotlin.math.floor(gridY).toInt()
            val ty = floorY.coerceIn(0, tileH - 1)
            val tyNext = (floorY + 1).coerceIn(0, tileH - 1)
            val fy = if (floorY in 0 until tileH - 1) gridY - floorY else 0f
            for (x in 0 until w) {
                val gridX = (x + 0.5f) * tileW / w - 0.5f
                val floorX = kotlin.math.floor(gridX).toInt()
                val tx = floorX.coerceIn(0, tileW - 1)
                val txNext = (floorX + 1).coerceIn(0, tileW - 1)
                val fx = if (floorX in 0 until tileW - 1) gridX - floorX else 0f
                val v = src[y * w + x]
                val a = tileLuts[ty * tileW + tx][v]
                val b = tileLuts[ty * tileW + txNext][v]
                val c = tileLuts[tyNext * tileW + tx][v]
                val d = tileLuts[tyNext * tileW + txNext][v]
                val top = (a * (1 - fx) + b * fx).roundToInt()
                val bottom = (c * (1 - fx) + d * fx).roundToInt()
                val boosted = 255 - (top * (1 - fy) + bottom * fy).roundToInt().coerceIn(0, 255)
                out[(y + border) * outW + (x + border)] = Color.rgb(boosted, boosted, boosted)
            }
        }
        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, outW, 0, 0, outW, outH)
        if (input !== source) input.recycle()
        return listOf(result)
    }
}

/**
 * Loads the OpenCV native library at most once.
 *
 * Loading is deferred to the first caller, which is always a preprocessing
 * coroutine on `Dispatchers.Default` — never the camera analyzer thread — so a
 * frame is not blocked by the native load. When the load fails (unit tests,
 * an ABI whose `.so` was not packaged) every caller falls back to the
 * pure-Kotlin filters, which is why no variant depends on OpenCV succeeding.
 */
internal object OpenCvSupport {

    private val lock = Any()

    @Volatile
    private var loaded: Boolean? = null

    fun isAvailable(): Boolean {
        loaded?.let { return it }
        return synchronized(lock) {
            loaded ?: runCatching { OpenCVLoader.initLocal() }
                .getOrDefault(false)
                .also { loaded = it }
        }
    }
}
