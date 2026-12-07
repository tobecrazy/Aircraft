package com.young.nfctools.nfc

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copies card data with the sensitive flag (no clipboard preview) and clears
 * the clipboard after 60 seconds. The delay lives on the main looper so it
 * survives the screen being closed.
 */
object SecureClipboard {

    private const val CLEAR_DELAY_MS = 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private var pendingClear: Runnable? = null

    fun copy(context: Context, label: String, text: String) {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
        manager.setPrimaryClip(clip)

        pendingClear?.let(handler::removeCallbacks)
        val clear = Runnable { manager.clearPrimaryClip() }
        pendingClear = clear
        handler.postDelayed(clear, CLEAR_DELAY_MS)
    }
}
