package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.young.developtools.R
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.viewmodel.CoreUsage
import com.young.developtools.viewmodel.CpuState
import com.young.developtools.viewmodel.DeviceInfoUiState
import com.young.developtools.viewmodel.DeviceInfoViewModel
import com.young.developtools.viewmodel.DeviceStaticInfo
import com.young.developtools.viewmodel.DiskState
import com.young.developtools.viewmodel.MemoryState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Layout checks for the device-info screen under enlarged text. The real screen
 * is rendered so node bounds reflect the laid-out UI instead of a pending tree.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w340dp-h2400dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeviceInfoFontScaleTest {

    @Before
    fun enlargeText() {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration).apply { fontScale = FONT_SCALE }
        app.resources.updateConfiguration(config, app.resources.displayMetrics)
    }

    private fun root(activity: DeviceInfoActivity) =
        activity.window.decorView.findSemanticsOwner()!!.rootSemanticsNode

    /** Two passes: snapshot writes need a choreographer frame, recomposition needs the next. */
    private fun waitForRecomposition() {
        repeat(2) { ShadowLooper.idleMainLooper() }
    }

    @Test
    fun `hero chips wrap and the cpu reading stacks at 200 percent font`() {
        ActivityScenario.launch(DeviceInfoActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                // The Activity refresh loop would overwrite the fabricated state.
                ViewModelProvider(activity, DeviceInfoViewModel.Factory(activity))[DeviceInfoViewModel::class.java]
                    .stopSampling()
                activity.setContent {
                    AircraftTheme {
                        DeviceInfoScreen(uiState = state(), systemInfoWide = false, onBack = {})
                    }
                }
                waitForRecomposition()

                val nodes = findAllNodes(root(activity))
                fun bounds(text: String) =
                    nodes.firstOrNull { it.displayText() == text }
                        ?: error("missing text node: $text")

                val androidChip = bounds("Android 15 (API 35)").boundsInRoot
                val versionChip = bounds("v1.2.9").boundsInRoot
                // Guard against a not-yet-laid-out tree: zero bounds prove nothing.
                assertTrue("chips must be laid out", androidChip.width > 0f && versionChip.width > 0f)

                // Two version chips no longer fit one line at 200%: the second
                // wraps under the first instead of being clipped.
                assertFalse("version chip must not overlap the android chip", androidChip.overlaps(versionChip))
                assertTrue("version chip must wrap below the android chip", versionChip.top >= androidChip.bottom)

                // The reading stacks under the CPU heading, left-aligned.
                val cpuLabel = bounds(activity.getString(FoundationR.string.device_info_cpu)).boundsInRoot
                val overallPct = bounds(activity.getString(FoundationR.string.device_info_fmt_pct_est, 44)).boundsInRoot
                assertTrue("cpu reading must be laid out", overallPct.width > 0f)
                assertTrue("cpu reading must sit below the CPU heading", overallPct.top >= cpuLabel.bottom)
                assertTrue("stacked reading must align left", overallPct.left <= cpuLabel.left + 1f)
            }
        }
    }

    private fun state(): DeviceInfoUiState = DeviceInfoUiState(
        cpu = CpuState(
            overallPct = 44,
            overallPctAvailable = true,
            coreUsages = listOf(CoreUsage(index = 0, pct = 50, freqMhz = 2400, pctAvailable = true)),
            temperature = 40f,
            isEstimate = true
        ),
        memory = MemoryState(pct = 61, pctAvailable = true),
        disk = DiskState(pct = 47, pctAvailable = true),
        staticInfo = DeviceStaticInfo(
            deviceModel = "Pixel 9 Pro Fold",
            androidVersion = "Android 15 (API 35)",
            cpuInfo = "Tensor G4 | 8 cores | arm64-v8a",
            appVersion = "v1.2.9"
        )
    )

    private companion object {
        const val FONT_SCALE = 2f
    }
}
