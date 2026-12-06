package com.young.developtools.data

import android.content.Context
import java.io.File

/**
 * The bank-card bench: a folder of photos plus their expected numbers, used to
 * measure recognition rate without a device log.
 *
 * Two rules shape this class:
 *
 * 1. The folder lives under [Context.getNoBackupFilesDir]. The app ships with
 *    `allowBackup=true`, and Auto Backup includes external files, so bench
 *    photos (and the numbers beside them) must never sit in
 *    `getExternalFilesDir`.
 * 2. The number column of `truth.tsv` holds the full card number: it is the
 *    only way to score a whole-number match or a character error rate. Nothing
 *    copies it into the report, a log, a share intent or a crash report, and the
 *    whole folder is purged after [MAX_AGE_MS] or as soon as bench mode is
 *    turned off.
 *
 * The file format is deliberately plain TSV: it survives a phone restart, can
 * be written by hand through `adb push`, and needs no parser dependency.
 */
internal class BenchStore(val root: File) {

    val imagesDir: File = File(root, IMAGES_DIR)
    val truthFile: File = File(root, TRUTH_FILE)
    val reportFile: File = File(root, REPORT_FILE)

    /** Creates the folder layout and an empty truth file, keeping existing content. */
    fun ensureSkeleton() {
        imagesDir.mkdirs()
        if (!truthFile.exists()) {
            truthFile.writeText("# file<TAB>card number, or - when the photo shows no card\n")
        }
    }

    /**
     * File name to expected number, with null for a photo that must not yield a
     * card. Unknown or blank numbers are skipped so a typo cannot silently mark
     * a photo as a no-card control.
     */
    fun readTruth(): Map<String, String?> {
        if (!truthFile.isFile) return emptyMap()
        val truth = LinkedHashMap<String, String?>()
        truthFile.forEachLine { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine
            val separator = line.indexOf('\t')
            if (separator <= 0) return@forEachLine
            val name = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            when {
                name.isEmpty() -> Unit
                value == NO_CARD_MARK -> truth[name] = null
                value.length in 12..19 && value.all(Char::isDigit) -> truth[name] = value
            }
        }
        return truth
    }

    /** Photos present in the folder, sorted so a report is reproducible. */
    fun images(): List<File> =
        imagesDir.listFiles { file -> file.isFile && file.extension.lowercase() in IMAGE_EXTENSIONS }
            ?.sortedBy { it.name }
            ?: emptyList()

    /** Writes the aggregate line plus one verdict line per photo. Never writes a card number. */
    fun writeReport(report: BenchReport, outcomes: List<BenchOutcome>) {
        root.mkdirs()
        val text = buildString {
            append("# total=").append(report.total)
            append(" correct=").append(report.correct)
            append(" wrong=").append(report.wrong)
            append(" noResult=").append(report.noResult)
            append(" noCardFalsePositives=").append(report.noCardFalsePositives)
            append(" success=").append(report.successRate.ratio.toFixed(3))
            append(" ci=[").append(report.successRate.low.toFixed(3))
            append(",").append(report.successRate.high.toFixed(3)).append("]")
            append(" falseAccept=").append(report.falseAcceptRate.ratio.toFixed(3))
            append(" cer=").append(report.meanCer.toFixed(3))
            append(" medianPasses=").append(report.medianPasses)
            append(" p50ms=").append(report.p50Ms)
            append(" p95ms=").append(report.p95Ms)
            for ((stage, count) in report.failureStages) {
                append(" stage:").append(stage).append("=").append(count)
            }
            append('\n')
            for (outcome in outcomes) {
                append(outcome.fileName).append('\t')
                    .append(ScanMetrics.verdict(outcome).name).append('\t')
                    .append("passes=").append(outcome.passCount).append('\t')
                    .append("ms=").append(outcome.elapsedMs)
                outcome.failureStage?.let { append('\t').append("stage=").append(it) }
                append('\n')
            }
        }
        reportFile.writeText(text)
    }

    /**
     * Deletes bench files older than [maxAgeMs]. Photos kept from an older batch
     * are of no use once the cards have been measured, and a stale number file
     * is the one thing that must not linger.
     */
    fun purge(nowMs: Long, maxAgeMs: Long = MAX_AGE_MS): Int {
        val cutoff = nowMs - maxAgeMs
        var removed = 0
        val files = buildList {
            addAll(images())
            if (truthFile.isFile) add(truthFile)
            if (reportFile.isFile) add(reportFile)
        }
        for (file in files) {
            if (file.lastModified() in 1 until cutoff && file.delete()) removed++
        }
        return removed
    }

    fun deleteAll() {
        imagesDir.listFiles()?.forEach { it.delete() }
        truthFile.delete()
        reportFile.delete()
        imagesDir.delete()
        root.delete()
    }

    private fun Double.toFixed(digits: Int): String = String.format(java.util.Locale.US, "%.${digits}f", this)

    companion object {
        const val DIR = "bench"
        const val IMAGES_DIR = "images"
        const val TRUTH_FILE = "truth.tsv"
        const val REPORT_FILE = "report.tsv"
        const val NO_CARD_MARK = "-"
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

        /** Bench root for this app: excluded from Auto Backup by construction. */
        fun forApp(context: Context): BenchStore = BenchStore(File(context.noBackupFilesDir, DIR))
    }
}
