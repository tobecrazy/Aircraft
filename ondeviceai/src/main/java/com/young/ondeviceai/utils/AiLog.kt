package com.young.ondeviceai.utils

import android.util.Log
import com.young.ondeviceai.BuildConfig

/**
 * Module-local logging switch, shaped like the app's AppLog/developtools'
 * DevLog. Debug builds start enabled; release builds start silent. Messages
 * must stay redacted: the card scanner's AI trace carries counts, timings and
 * file names only, never reply text or card data.
 */
object AiLog {
    @Volatile
    @JvmField
    var enabled = BuildConfig.DEBUG

    fun i(tag: String, msg: String, tr: Throwable? = null) {
        if (enabled) Log.i(tag, msg, tr)
    }

    // Overload, not a trailing throwable: the message lambda must stay last so
    // `AiLog.d(tag) { ... }` keeps binding to it.
    fun d(tag: String, msg: () -> String) {
        if (enabled) Log.d(tag, msg())
    }

    fun d(tag: String, msg: String, tr: Throwable? = null) {
        if (enabled) Log.d(tag, msg, tr)
    }

    fun e(tag: String, msg: String, tr: Throwable? = null) {
        if (enabled) Log.e(tag, msg, tr)
    }

    fun w(tag: String, msg: String, tr: Throwable? = null) {
        if (enabled) Log.w(tag, msg, tr)
    }

    fun v(tag: String, msg: String, tr: Throwable? = null) {
        if (enabled) Log.v(tag, msg, tr)
    }
}
