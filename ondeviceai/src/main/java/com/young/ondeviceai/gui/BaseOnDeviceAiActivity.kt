package com.young.ondeviceai.gui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Base class for the module's activities, matching :developtools' lifecycle shape. */
abstract class BaseOnDeviceAiActivity : AppCompatActivity() {
    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initializeViewModel(savedInstanceState)
        if (!isFinishing) initializeUI()
    }

    protected abstract fun initializeViewModel(savedInstanceState: Bundle?)

    protected abstract fun initializeUI()
}
