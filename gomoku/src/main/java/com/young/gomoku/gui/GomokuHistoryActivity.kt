package com.young.gomoku.gui

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.gomoku.game.PrefsGomokuStore
import com.young.gomoku.ui.GomokuHistoryScreen

class GomokuHistoryActivity : BaseGomokuActivity() {

    override fun initializeViewModel(savedInstanceState: Bundle?) = Unit

    override fun initializeUI() {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                val records = remember {
                    PrefsGomokuStore(applicationContext).loadRecords()
                }
                GomokuHistoryScreen(
                    records = records,
                    onBack = { finish() },
                )
            }
        }
    }
}
