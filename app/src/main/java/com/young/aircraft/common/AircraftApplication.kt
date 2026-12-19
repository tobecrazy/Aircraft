package com.young.aircraft.common

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.Manifest
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.view.WindowManager
import com.young.aircraft.BuildConfig
import com.young.aircraft.R
import com.young.aircraft.data.RoomApiHistoryStore
import com.young.developtools.data.LogSettings
import com.young.aircraft.gui.HistoryActivity
import com.young.developtools.DevTools
import com.young.developtools.gui.ShowImageDetailsActivity
import com.young.developtools.service.FlashlightService
import com.young.developtools.utils.DeveloperMode
import com.young.developtools.utils.DevLog
import com.young.ondeviceai.utils.OnDeviceAiHost
import com.young.aircraft.data.GameState
import com.young.aircraft.gui.MainActivity
import com.young.aircraft.gui.MandatoryUpdateActivity
import com.young.aircraft.gui.dialogs.showUpdateAvailableDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.appcompat.app.AlertDialog
import com.young.aircraft.gui.dialogs.showThemed
import com.young.aircraft.utils.AppLog
import com.young.aircraft.utils.CrashReporter
import com.young.aircraft.utils.GameInterruptionShield
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Create by Young
 **/
class AircraftApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var foregroundActivity = WeakReference<Activity>(null)
    // Windows this class made secure, so the policy can lift it once developer options unlock.
    private val securedActivities = WeakHashMap<Activity, Unit>()
    private var optionalPromptedVersion: String? = null
    private var optionalUpdateDialog: AlertDialog? = null
    private var welcomedConfigId: Long? = null
    private var welcomedRepoMessage: String? = null

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            // Log main-thread violations in development without killing the game loop.
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build()
            )
        }
        GameInterruptionShield.restoreAfterProcessDeath(this)
        LogSettings.defaultEnabled = BuildConfig.DEBUG
        AppLog.enabled = BuildConfig.DEBUG
        DevLog.enabled = BuildConfig.DEBUG
        wireDevTools()
        wireOnDeviceAi()
        AircraftRemoteConfig.onConfigActivated = {
            mainHandler.post {
                LauncherIconManager.apply(this, RepoUpdateConfigStore.getAppIconVariant())
                enforceMinimumVersion()
            }
        }
        AircraftRemoteConfig.initialize()
        // Repo JSON is the fallback whenever Remote Config holds no remote value
        // (unreachable or key absent). A Firebase REMOTE value always wins when
        // present, so regions where Firebase works are unaffected.
        RepoUpdateConfigStore.onUpdated = {
            mainHandler.post { enforceMinimumVersion() }
        }
        RepoUpdateConfigStore.refresh(applicationScope)
        // Apply the cached/default value immediately; fetch and real-time updates re-apply later.
        LauncherIconManager.apply(this, RepoUpdateConfigStore.getAppIconVariant())
        val logSettings = LogSettings(this)
        applicationScope.launch {
            logSettings.enabledFlow
                .catch { AppLog.enabled = LogSettings.defaultEnabled }
                .collect { AppLog.enabled = it }
        }
        // Lock portrait on phone-width screens; leave free rotation on large screens
        // (tablets / unfolded foldables), where the platform ignores the lock anyway.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                applyOrientation(activity)
                applyScreenCapturePolicy(activity)
            }
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {
                applyOrientation(activity)
                applyScreenCapturePolicy(activity)
                foregroundActivity = WeakReference(activity)
                enforceMinimumVersion(activity)
            }
            override fun onActivityPaused(activity: Activity) {
                if (foregroundActivity.get() === activity) foregroundActivity.clear()
            }
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    /**
     * Release builds hide content from screenshots unless developer options are
     * unlocked (debug builds always count as unlocked). Re-checked on resume so the
     * unlock takes effect without recreating the activity; only flags this class set
     * are cleared, leaving screens such as the bank-card reader secure on their own.
     */
    private fun applyScreenCapturePolicy(activity: Activity) {
        val keepLive = !BuildConfig.DEBUG && !DeveloperMode.isEnabled(this)
        if (keepLive) {
            activity.window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
            securedActivities[activity] = Unit
        } else if (securedActivities.remove(activity) != null) {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    private fun applyOrientation(activity: Activity) {
        if (activity.resources.configuration.smallestScreenWidthDp < 600) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            // UNSPECIFIED defers to the user's rotation lock / sensor, unlike FULL_USER.
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun enforceMinimumVersion(activity: Activity? = foregroundActivity.get()) {
        if (activity == null || activity.isFinishing) return
        // Suppress all in-app dialogs (forced/optional update, welcome) during combat;
        // the next onActivityResumed after combat re-triggers them so dogfights stay uninterrupted.
        if (activity is MainActivity) return
        val updateRequired = RepoUpdateConfigStore.isCurrentVersionBelowMinimum()
        if (activity is MandatoryUpdateActivity) {
            if (!updateRequired) activity.finish()
            return
        }
        if (!updateRequired) {
            if (!showOptionalUpdatePrompt(activity)) showWelcomeDialog(activity)
            return
        }

        activity.startActivity(
            Intent(activity, MandatoryUpdateActivity::class.java)
        )
    }

    private fun showOptionalUpdatePrompt(activity: Activity): Boolean {
        if (optionalUpdateDialog?.isShowing == true) return true
        if (!RepoUpdateConfigStore.isOptionalUpdateAvailable()) return false
        val latestVersion = RepoUpdateConfigStore.getLatestVersion()
        if (optionalPromptedVersion == latestVersion) return false
        optionalPromptedVersion = latestVersion

        // Dialog rendering lives in a shared helper so the About screen's
        // manual check reuses the exact same prompt.
        optionalUpdateDialog = activity.showUpdateAvailableDialog(latestVersion) {
            optionalUpdateDialog = null
            if (foregroundActivity.get() === activity && !activity.isFinishing) {
                showWelcomeDialog(activity)
            }
        }
        return optionalUpdateDialog != null
    }

    private fun showWelcomeDialog(activity: Activity) {
        if (activity is MandatoryUpdateActivity || activity is MainActivity || activity.isFinishing) return
        if (foregroundActivity.get() !== activity) return
        val localMessage = activity.getString(R.string.welcome_message)
        val tokenConfig = AircraftRemoteConfig.getTokenConfig()
        if (tokenConfig != null && tokenConfig.showWelcome) {
            if (welcomedConfigId == tokenConfig.id) return
            welcomedConfigId = tokenConfig.id
            val message = resolveWelcomeMessage(
                AircraftRemoteConfig.getWelcomeMessage(),
                localMessage
            )
            showWelcomeMessage(activity, message)
            return
        }
        // Firebase token absent or welcome disabled: repo JSON fallback with
        // the same gating (showWelcome), shown once per message per process.
        // A blank message or the {{welcome_message}} placeholder renders the
        // localized bundled string instead of remote text.
        val repo = RepoUpdateConfigStore.cached
        if (repo == null || !repo.showWelcome) return
        val message = resolveWelcomeMessage(repo.welcomeMessage, localMessage)
        if (welcomedRepoMessage == message) return
        welcomedRepoMessage = message
        showWelcomeMessage(activity, message)
    }

    private fun showWelcomeMessage(activity: Activity, message: String) {
        // Best-effort message: skip instead of crashing when the host theme
        // cannot render Material dialogs (e.g. plain test Activities).
        try {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.remote_welcome_title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .setCancelable(true)
                .showThemed()
        } catch (error: IllegalArgumentException) {
            AppLog.w("AircraftApplication", "Host theme cannot show welcome message; skipping")
            CrashReporter.record(error, "dialog" to "welcome_message")
        }
    }

    /**
     * The chat lives in `:ondeviceai`, which cannot reference `:developtools`;
     * this hook is how its generated images reach the shared details screen.
     */
    private fun wireOnDeviceAi() {
        OnDeviceAiHost.openGeneratedImage = { context, image ->
            context.startActivity(
                ShowImageDetailsActivity.createIntent(
                    context,
                    name = image.name,
                    description = image.description,
                    dataUri = image.dataUri,
                )
            )
        }
        OnDeviceAiHost.setFlashlight = { enabled ->
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                "error: camera permission is required; grant it in the flashlight screen first"
            } else {
                val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val hasFlash = runCatching {
                    cameraManager.cameraIdList.any { id ->
                        cameraManager.getCameraCharacteristics(id)
                            .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    }
                }.getOrDefault(false)
                if (!hasFlash) {
                    "error: this device has no available flashlight"
                } else {
                    val command = Intent(this, FlashlightService::class.java).apply {
                        action = if (enabled) FlashlightService.ACTION_TORCH_ON
                        else FlashlightService.ACTION_TORCH_OFF
                    }
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(command)
                        } else {
                            startService(command)
                        }
                    }.fold(
                        onSuccess = { "success" },
                        onFailure = { "error: flashlight request failed (${it.javaClass.simpleName})" },
                    )
                }
            }
        }
    }

    private fun wireDevTools() {
        DevTools.openActivityMonitor = { context ->
            context.startActivity(
                Intent(context, HistoryActivity::class.java)
            )
        }
        DevTools.onInvincibleChanged = { enabled ->
            GameStateManager.isInvincible = enabled
        }
        DevTools.historyStoreProvider = { context ->
            RoomApiHistoryStore(context)
        }
        DevTools.onLogEnabledChanged = { enabled ->
            AppLog.enabled = enabled
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        GameStateManager.emit(GameState.LOW_MEMORY)
    }


}
