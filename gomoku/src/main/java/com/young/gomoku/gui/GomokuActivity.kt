package com.young.gomoku.gui

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.gomoku.ui.GomokuScreen
import com.young.gomoku.ui.GomokuViewModel

class GomokuActivity : BaseGomokuActivity() {

    private lateinit var viewModel: GomokuViewModel

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(this)[GomokuViewModel::class.java]
    }

    override fun initializeUI() {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                GomokuScreen(
                    state = state,
                    onBack = { finish() },
                    onSelectDifficulty = viewModel::onSelectDifficulty,
                    onSelectRule = viewModel::onSelectRule,
                    onSelectHumanStone = viewModel::onSelectHumanStone,
                    onToggleSlowAlert = viewModel::onToggleSlowAlert,
                    onToggleUndoDisabled = viewModel::onToggleUndoDisabled,
                    onToggleLocalModel = viewModel::onToggleLocalModel,
                    onStart = viewModel::startNewGame,
                    onOpenHistory = {
                        startActivity(Intent(this, GomokuHistoryActivity::class.java))
                    },
                    onCellTap = viewModel::onCellTap,
                    onUndo = viewModel::onUndo,
                    onRestart = viewModel::onRestart,
                    onResign = viewModel::onResign,
                    onPause = viewModel::onPauseGame,
                    onResume = viewModel::onResumeGame,
                    onBackToSetup = viewModel::onBackToSetup,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppForeground()
    }

    override fun onPause() {
        viewModel.onAppBackground()
        super.onPause()
    }
}
