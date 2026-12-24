package com.young.foundation.ui.dialogs

import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.young.foundation.ui.theme.AIRCRAFT_PREFS_NAME
import com.young.foundation.ui.theme.AIRCRAFT_THEME_KEY
import com.young.foundation.ui.theme.aircraftColorScheme
import com.young.foundation.ui.theme.readAircraftTheme

/** Keeps native alert buttons and accessibility while following the selected accent. */
fun MaterialAlertDialogBuilder.showThemed(
    onDismiss: (() -> Unit)? = null,
    cornerRadiusDp: Float = 20f,
): AlertDialog {
    val prefs = context.applicationContext
        .getSharedPreferences(AIRCRAFT_PREFS_NAME, Context.MODE_PRIVATE)
    val density = context.resources.displayMetrics.density
    val background = GradientDrawable().apply {
        cornerRadius = cornerRadiusDp * density
    }
    val dialog = setBackground(background).create()
    fun applyTheme() {
        val colors = aircraftColorScheme(context, readAircraftTheme(prefs))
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
        if (key == null || key == AIRCRAFT_THEME_KEY) applyTheme()
    }
    dialog.setOnDismissListener {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        onDismiss?.invoke()
    }
    dialog.show()
    prefs.registerOnSharedPreferenceChangeListener(listener)
    applyTheme()
    return dialog
}
