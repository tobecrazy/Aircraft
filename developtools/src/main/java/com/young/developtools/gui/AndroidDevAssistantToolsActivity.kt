package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.system.Os
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.young.developtools.ui.FormFactorPreviews
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.edit
import com.young.developtools.DevTools
import com.young.developtools.R
import com.young.developtools.gui.dialogs.InfoDialogContent
import com.young.developtools.gui.dialogs.setDialogComposeContent
import com.young.developtools.ui.maxContentWidth
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.aircraftSwitchColors
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.NeonDivider
import com.young.developtools.ui.theme.TextBright
import com.young.developtools.utils.DeveloperMode
import com.young.developtools.viewmodel.LogSettingsViewModel
import java.io.File
import androidx.core.net.toUri

// Panel visuals lifted from develop_settings_panel_bg / device_info_gauge_bg /
// the Theme.Aircraft.Common colorPrimary that styled the legacy buttons.
private val PanelBg = Color(0x22252A3A)
private val PanelBorder = Color(0x2200FF88)
private val BadgeBg = Color(0x18FFFFFF)
private val BadgeText = Color(0xFF8CC6FF)
private val ButtonBg = Color(0xFF252A3A)

/** Tag on the module LazyColumn; tests scroll it with performScrollToNode. */
internal const val ModuleListTag = "assistant_module_list"

/**
 * Language-neutral sentinel for a failed probe. The read*Info() helpers stay Context-free so they
 * remain unit-testable; [AndroidDevAssistantToolsActivity.localize] swaps this for the localized
 * word on the way into a dialog.
 */
private const val UNKNOWN = "unknown"

/** Kernel facts for the debug kernel-info module. */
internal data class KernelInfo(
    val release: String,
    val machine: String,
    val fullVersion: String
)

/**
 * Os.uname() first (structured, no permissions), falling back to the os.version
 * system property; /proc/version is best-effort because SELinux blocks it on some devices.
 */
internal fun readKernelInfo(): KernelInfo {
    val uname = runCatching { Os.uname() }.getOrNull()
    if (uname != null) {
        return KernelInfo(
            release = uname.release,
            machine = uname.machine,
            fullVersion = "${uname.sysname} ${uname.release} ${uname.version}"
        )
    }
    val procVersion = runCatching { File("/proc/version").readText().trim() }.getOrNull()
    return KernelInfo(
        release = System.getProperty("os.version") ?: UNKNOWN,
        machine = System.getProperty("os.arch") ?: UNKNOWN,
        fullVersion = procVersion ?: UNKNOWN
    )
}

/** WebView / installed-browser facts for the debug browser-engine module. */
internal data class BrowserEngineInfo(
    val webViewPackage: String,
    val webViewVersion: String,
    val chromiumMajor: String,
    val userAgent: String,
    val defaultBrowser: String,
    val installedBrowsers: List<String>
)

/**
 * Native APIs only: WebView.getCurrentWebViewPackage (API 26+) already reads the provider
 * package, so androidx.webkit is not needed just for that.
 */
@SuppressLint("QueryPermissionsNeeded")
internal fun readBrowserEngineInfo(context: Context): BrowserEngineInfo {
    val webViewPkg = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
    val userAgent = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
    val pm = context.packageManager

    val defaultBrowser = runCatching {
        pm.resolveActivity(
            Intent(Intent.ACTION_VIEW, "https://example.com".toUri()),
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
    }.getOrNull() ?: UNKNOWN

    val installed = runCatching {
        pm.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, "https://example.com".toUri()),
            PackageManager.MATCH_DEFAULT_ONLY
        )
    }.getOrNull().orEmpty()
        .mapNotNull { it.activityInfo?.packageName }
        .distinct()
        .map { pkg ->
            val version = runCatching { pm.getPackageInfo(pkg, 0).versionName }.getOrNull()
            if (version.isNullOrBlank()) pkg else "$pkg ($version)"
        }
        .sorted()

    return BrowserEngineInfo(
        webViewPackage = webViewPkg?.packageName ?: UNKNOWN,
        webViewVersion = webViewPkg?.versionName ?: UNKNOWN,
        chromiumMajor = Regex("""Chrome/(\d+)""").find(userAgent)?.groupValues?.get(1) ?: UNKNOWN,
        userAgent = userAgent,
        defaultBrowser = defaultBrowser,
        installedBrowsers = installed
    )
}

/** Static descriptor of an assistant tool row (state lives in SharedPreferences). */
internal data class AssistantModule(
    val prefKey: String,
    val labelRes: Int,
    val descriptionRes: Int,
    val actionRes: Int
)

class AndroidDevAssistantToolsActivity : BaseAircraftActivity() {

    private lateinit var assistantPrefs: SharedPreferences
    private val logSettingsViewModel: LogSettingsViewModel by viewModels {
        LogSettingsViewModel.Factory(applicationContext)
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (!DeveloperMode.isEnabled(this)) {
            finish()
            return
        }

        assistantPrefs = getSharedPreferences(ASSISTANT_PREFS, MODE_PRIVATE)
        logSettingsViewModel.enabled.value
    }

    override fun initializeUI() {
        enableEdgeToEdge()
        setContent {
            AircraftTheme {
                val logsEnabled by logSettingsViewModel.enabled.collectAsStateWithLifecycle()
                AndroidDevAssistantToolsScreen(
                    initialStates = ASSISTANT_MODULES.associate { it.prefKey to isModuleEnabled(it.prefKey) },
                    logsEnabled = logsEnabled,
                    onBack = { finish() },
                    onToggle = ::setModuleEnabled,
                    onLogsToggle = logSettingsViewModel::onToggle,
                    onOpenModule = ::openModule
                )
            }
        }
    }

    private fun isModuleEnabled(module: String): Boolean = assistantPrefs.getBoolean(module, true)

    private fun setModuleEnabled(module: String, enabled: Boolean) {
        assistantPrefs.edit { putBoolean(module, enabled) }
        val msg =
            if (enabled) FoundationR.string.develop_settings_assistant_module_on
            else FoundationR.string.develop_settings_assistant_module_off
        ThemedMessage.makeText(this, msg, ThemedMessage.LENGTH_SHORT).show()
    }

    internal fun openModule(prefKey: String) {
        if (!isModuleEnabled(prefKey)) {
            ThemedMessage.makeText(this, FoundationR.string.develop_settings_assistant_module_off, ThemedMessage.LENGTH_SHORT).show()
            return
        }
        when (prefKey) {
            MODULE_SYSTEM_INFO -> startActivity(Intent(this, DeviceInfoActivity::class.java))

            MODULE_QUICK_SETTINGS -> {
                val launched = launchSafely(Intent(Settings.ACTION_SETTINGS)) ||
                    launchSafely(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                if (!launched) {
                    ThemedMessage.makeText(this, FoundationR.string.develop_settings_assistant_unavailable, ThemedMessage.LENGTH_SHORT).show()
                }
            }

            MODULE_APP_BROWSER -> startActivity(Intent(this, AppListActivity::class.java))

            MODULE_CONTACTS -> startActivity(Intent(this, ContactsActivity::class.java))

            MODULE_ACTIVITY_MONITOR -> {
                val opener = DevTools.openActivityMonitor
                if (opener != null) {
                    opener(this)
                } else {
                    ThemedMessage.makeText(this, FoundationR.string.develop_settings_assistant_unavailable, ThemedMessage.LENGTH_SHORT).show()
                }
            }

            MODULE_KERNEL_INFO -> showKernelInfoDialog()

            MODULE_BROWSER_ENGINE -> showBrowserEngineDialog()
        }
    }

    /** Swap the [UNKNOWN] sentinel for the localized word. */
    private fun localize(value: String): String =
        if (value == UNKNOWN) getString(FoundationR.string.develop_settings_assistant_unknown) else value

    private fun showKernelInfoDialog() {
        val info = readKernelInfo()
        showInfoDialog(
            title = getString(FoundationR.string.develop_settings_assistant_kernel_dialog_title),
            body = getString(
                FoundationR.string.develop_settings_assistant_kernel_dialog_message,
                localize(info.release),
                localize(info.machine),
                localize(info.fullVersion)
            )
        )
    }

    private fun showBrowserEngineDialog() {
        val info = readBrowserEngineInfo(this)
        val browsers = info.installedBrowsers.joinToString("\n")
            .ifBlank { getString(FoundationR.string.develop_settings_assistant_browser_none) }
        showInfoDialog(
            title = getString(FoundationR.string.develop_settings_assistant_browser_dialog_title),
            body = getString(
                FoundationR.string.develop_settings_assistant_browser_dialog_message,
                localize(info.webViewPackage),
                localize(info.webViewVersion),
                localize(info.chromiumMajor),
                localize(info.defaultBrowser),
                info.userAgent,
                browsers
            )
        )
    }

    /** Monospace scrollable panel; native message dialogs truncate these dumps. */
    private fun showInfoDialog(title: String, body: String) {
        val dialog = AlertDialog.Builder(this).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.attributes?.windowAnimations = R.style.DialogAnimation
        dialog.window?.setDimAmount(0.7f)
        dialog.setDialogComposeContent(this) {
            InfoDialogContent(
                title = title,
                body = body,
                closeText = getString(android.R.string.ok),
                copyText = getString(FoundationR.string.qr_code_tool_copy),
                copiedText = getString(FoundationR.string.qr_code_tool_copied)
            )
        }
    }

    private fun launchSafely(intent: Intent): Boolean {
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        private const val ASSISTANT_PREFS = "android_dev_assistant_prefs"
        internal const val MODULE_SYSTEM_INFO = "module_system_info"
        internal const val MODULE_QUICK_SETTINGS = "module_quick_settings"
        internal const val MODULE_APP_BROWSER = "module_app_browser"
        internal const val MODULE_CONTACTS = "module_contacts"
        internal const val MODULE_ACTIVITY_MONITOR = "module_activity_monitor"
        internal const val MODULE_KERNEL_INFO = "module_kernel_info"
        internal const val MODULE_BROWSER_ENGINE = "module_browser_engine"

        internal val ASSISTANT_MODULES = listOf(
            AssistantModule(
                prefKey = MODULE_SYSTEM_INFO,
                labelRes = FoundationR.string.develop_settings_assistant_module_system_info,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_system_info,
                actionRes = FoundationR.string.develop_settings_assistant_action_system_info
            ),
            AssistantModule(
                prefKey = MODULE_QUICK_SETTINGS,
                labelRes = FoundationR.string.develop_settings_assistant_module_quick_settings,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_quick_settings,
                actionRes = FoundationR.string.develop_settings_assistant_action_quick_settings
            ),
            AssistantModule(
                prefKey = MODULE_APP_BROWSER,
                labelRes = FoundationR.string.develop_settings_assistant_module_app_browser,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_app_browser,
                actionRes = FoundationR.string.develop_settings_assistant_action_app_browser
            ),
            AssistantModule(
                prefKey = MODULE_CONTACTS,
                labelRes = FoundationR.string.develop_settings_assistant_module_contacts,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_contacts,
                actionRes = FoundationR.string.develop_settings_assistant_action_contacts
            ),
            AssistantModule(
                prefKey = MODULE_ACTIVITY_MONITOR,
                labelRes = FoundationR.string.develop_settings_assistant_module_activity_monitor,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_activity_monitor,
                actionRes = FoundationR.string.develop_settings_assistant_action_activity_monitor
            ),
            AssistantModule(
                prefKey = MODULE_KERNEL_INFO,
                labelRes = FoundationR.string.develop_settings_assistant_module_kernel_info,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_kernel_info,
                actionRes = FoundationR.string.develop_settings_assistant_action_kernel_info
            ),
            AssistantModule(
                prefKey = MODULE_BROWSER_ENGINE,
                labelRes = FoundationR.string.develop_settings_assistant_module_browser_engine,
                descriptionRes = FoundationR.string.android_dev_assistant_tools_browser_engine,
                actionRes = FoundationR.string.develop_settings_assistant_action_browser_engine
            )
        )
    }
}

@Composable
internal fun AndroidDevAssistantToolsScreen(
    initialStates: Map<String, Boolean>,
    logsEnabled: Boolean,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onLogsToggle: (Boolean) -> Unit,
    onOpenModule: (String) -> Unit
) {
    val enabledStates = remember {
        mutableStateMapOf<String, Boolean>().apply { putAll(initialStates) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .safeDrawingPadding()
    ) {
        AssistantHeader(onBack = onBack)
        NeonDivider()

        // Adaptive grid (skill Step 4.1): single column on phones, two+ columns on
        // tablets / unfolded foldables / desktop. Intro + log switch + footer span
        // the full width; module cards flow into the adaptive columns.
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 320.dp),
            modifier = Modifier
                .weight(1f)
                .testTag(ModuleListTag),
            contentPadding = PaddingValues(start = 14.dp, top = 0.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "intro", span = { GridItemSpan(maxLineSpan) }) {
                IntroPanel(Modifier.maxContentWidth())
            }

            item(key = "app_logs", span = { GridItemSpan(maxLineSpan) }) {
                LogSwitchRow(
                    enabled = logsEnabled,
                    onToggle = onLogsToggle,
                    modifier = Modifier.maxContentWidth()
                )
            }

            items(
                count = AndroidDevAssistantToolsActivity.ASSISTANT_MODULES.size,
                key = { AndroidDevAssistantToolsActivity.ASSISTANT_MODULES[it].prefKey }
            ) { index ->
                val module = AndroidDevAssistantToolsActivity.ASSISTANT_MODULES[index]
                ModuleRow(
                    module = module,
                    enabled = enabledStates[module.prefKey] ?: true,
                    onToggle = { value ->
                        enabledStates[module.prefKey] = value
                        onToggle(module.prefKey, value)
                    },
                    onOpenModule = { onOpenModule(module.prefKey) },
                    modifier = Modifier.maxContentWidth()
                )
            }

            item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LogSwitchRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = PanelBg,
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        // Row-level toggle: the title and summary become the switch's label instead of
        // leaving TalkBack with an unlabeled "Switch, off".
        Row(
            modifier = Modifier
                .padding(16.dp)
                // The tag sits on the toggling node, not on the (now passive) Switch.
                .testTag("assistant_switch_app_logs")
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(FoundationR.string.android_dev_assistant_logs_title),
                    color = TextBright,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = stringResource(FoundationR.string.android_dev_assistant_logs_summary),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = null,
                colors = aircraftSwitchColors()
            )
        }
    }
}

@Composable
private fun AssistantHeader(onBack: () -> Unit) {

    Box(modifier = Modifier.fillMaxWidth()) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .testTag("btn_back")
                .padding(start = 4.dp)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_header_back),
                contentDescription = stringResource(FoundationR.string.history_cancel),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.android_dev_assistant_tools_title),
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 56.dp, vertical = 8.dp),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun IntroPanel(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        shape = RoundedCornerShape(16.dp),
        color = PanelBg,
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(FoundationR.string.develop_settings_assistant_badge),
                color = BadgeText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(BadgeBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )

            Text(
                text = stringResource(FoundationR.string.android_dev_assistant_tools_summary),
                color = TextBright,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun ModuleRow(
    module: AssistantModule,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenModule: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = PanelBg,
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("assistant_switch_${module.prefKey}")
                    .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
            Text(
                text = stringResource(module.labelRes),
                color = TextBright,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = enabled,
                onCheckedChange = null,
                colors = aircraftSwitchColors()
            )
        }

        Text(
            text = stringResource(module.descriptionRes),
            color = Color.White,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 6.dp)
        )

        ActionButton(
            text = stringResource(module.actionRes),
            enabled = enabled,
            onClick = onOpenModule,
            modifier = Modifier
                .padding(top = 10.dp)
                .testTag("assistant_open_${module.prefKey}")
        )
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            // A minimum, not a fixed height: at large font scales the label needs
            // more than 38dp and a fixed height would clip it.
            .heightIn(min = 38.dp),
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = ButtonBg,
            contentColor = Color.White
        )
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.15.sp,
            textAlign = TextAlign.Center
        )
    }
}

@FormFactorPreviews
@Composable
private fun AndroidDevAssistantToolsScreenPreview() {
    AircraftTheme {
        AndroidDevAssistantToolsScreen(
            initialStates = AndroidDevAssistantToolsActivity.ASSISTANT_MODULES.associate { it.prefKey to true },
            logsEnabled = true,
            onBack = {},
            onToggle = { _, _ -> },
            onLogsToggle = {},
            onOpenModule = {}
        )
    }
}
