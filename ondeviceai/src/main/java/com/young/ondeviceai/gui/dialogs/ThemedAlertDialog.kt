package com.young.ondeviceai.gui.dialogs

import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.young.foundation.ui.theme.aircraftColorScheme
import com.young.ondeviceai.utils.AiPrefs

/** Keeps native alert buttons and accessibility while following the selected accent. */
fun MaterialAlertDialogBuilder.showThemed(onDismiss: (() -> Unit)? = null): AlertDialog {
    val prefs = AiPrefs(context)
    val density = context.resources.displayMetrics.density
    val background = GradientDrawable().apply {
        // Material 3 dialogs use the 28dp extra-large corner radius.
        cornerRadius = 28 * density
    }
    val dialog = setBackground(background).create()
    fun applyTheme() {
        val colors = aircraftColorScheme(context, prefs.getTheme(), extended = true)
        background.setColor(colors.surface.toArgb())
        background.setStroke((1.5f * density).toInt().coerceAtLeast(1), colors.outline.toArgb())
        dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(colors.primary.toArgb())
        dialog.findViewById<TextView>(android.R.id.message)?.setTextColor(colors.onSurface.toArgb())
        val buttonColors = ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(colors.onSurface.copy(alpha = 0.38f).toArgb(), colors.primary.toArgb())
        )
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)
            .forEach { dialog.getButton(it)?.setTextColor(buttonColors) }
    }
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == AiPrefs.KEY_THEME) applyTheme()
    }
    dialog.setOnDismissListener {
        prefs.unregisterListener(listener)
        onDismiss?.invoke()
    }
    dialog.show()
    prefs.registerListener(listener)
    applyTheme()
    return dialog
}
