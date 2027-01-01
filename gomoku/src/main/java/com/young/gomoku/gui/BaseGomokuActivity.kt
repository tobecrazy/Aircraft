package com.young.gomoku.gui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Base class for the module's activities, matching the other tool modules. */
abstract class BaseGomokuActivity : AppCompatActivity() {
    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initializeViewModel(savedInstanceState)
        if (!isFinishing) initializeUI()
    }

    protected abstract fun initializeViewModel(savedInstanceState: Bundle?)

    protected abstract fun initializeUI()
}
