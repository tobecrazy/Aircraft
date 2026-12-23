package com.young.foundation

import android.util.Log

object AppLog {
    @Volatile
    @JvmField
    var enabled = BuildConfig.DEBUG

    fun i(tag: String, msg: String, tr: Throwable? = null) { if (enabled) Log.i(tag, msg, tr) }
    fun d(tag: String, msg: () -> String) { if (enabled) Log.d(tag, msg()) }
    fun d(tag: String, msg: String, tr: Throwable? = null) { if (enabled) Log.d(tag, msg, tr) }
    fun e(tag: String, msg: String, tr: Throwable? = null) { if (enabled) Log.e(tag, msg, tr) }
    fun w(tag: String, msg: String, tr: Throwable? = null) { if (enabled) Log.w(tag, msg, tr) }
    fun v(tag: String, msg: String, tr: Throwable? = null) { if (enabled) Log.v(tag, msg, tr) }
}
