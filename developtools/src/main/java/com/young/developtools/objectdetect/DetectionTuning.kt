package com.young.developtools.objectdetect

/**
 * Score-cutoff bounds for the live detector. Shared by the UI slider and the
 * model so the two cannot drift; the lower bound still admits weak detections,
 * the upper one suppresses the long tail of low-confidence guesses.
 */
internal const val MIN_CONFIDENCE_THRESHOLD = 0.20f
internal const val MAX_CONFIDENCE_THRESHOLD = 0.80f
internal const val DEFAULT_CONFIDENCE_THRESHOLD = 0.45f
