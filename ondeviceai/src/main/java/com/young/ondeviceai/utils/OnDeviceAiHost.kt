package com.young.ondeviceai.utils

import android.content.Context

/**
 * An image this module produced (today only a QR code), ready for the host's
 * image-details screen.
 *
 * [dataUri] is a base64 PNG `data:` URI so the image crosses an Intent without
 * touching disk; [description] is the text the bubble encoded.
 */
data class GeneratedImage(
    val name: String,
    val description: String,
    val dataUri: String,
)

/**
 * Host bridge for screens that live outside this module.
 *
 * `:ondeviceai` must not depend on `:app` or `:developtools`, so the host wires
 * the screens it can open. Every hook is optional: unwired, the module keeps
 * working and the affordance does nothing.
 */
object OnDeviceAiHost {
    /**
     * Opens the app's image-details screen for [image]. Wired by
     * `AircraftApplication` to `ShowImageDetailsActivity`; null when the host
     * provides no viewer.
     */
    var openGeneratedImage: ((Context, GeneratedImage) -> Unit)? = null

    /** Requests flashlight control from the host module that owns its service. */
    var setFlashlight: ((Boolean) -> String)? = null
}
