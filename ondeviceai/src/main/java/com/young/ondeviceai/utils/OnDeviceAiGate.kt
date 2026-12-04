package com.young.ondeviceai.utils

import android.content.Context
import com.young.ondeviceai.BuildConfig

/**
 * Release-safe gate for the on-device AI settings screen. Debug builds always
 * pass; release builds honor the persistent unlock earned by eight taps on the
 * About page's version badge, the same flag the host's DeveloperMode reads.
 */
object OnDeviceAiGate {
    fun isEnabled(context: Context): Boolean =
        BuildConfig.DEBUG || AiPrefs(context).isDeveloperOptionsUnlocked()
}
