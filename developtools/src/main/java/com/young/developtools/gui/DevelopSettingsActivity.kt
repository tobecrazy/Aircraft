package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.young.developtools.gui.dialogs.showThemed
import com.young.developtools.R
import com.young.developtools.DevTools
import com.young.developtools.utils.DevUrls
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.aircraftSwitchColors
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.HeaderBackground
import com.young.developtools.ui.theme.NeonDivider
import com.young.developtools.ui.theme.TextBody
import com.young.developtools.ui.theme.TextBright
import com.young.developtools.ui.theme.TextSubtle
import com.young.developtools.utils.DeveloperMode
import com.young.nfctools.gui.NfcCardActivity
import com.young.nfctools.gui.NfcTagActivity
import com.young.developtools.viewmodel.DevelopSettingsViewModel
import com.young.supperbanner.SupperBannerConfig
import com.young.supperbanner.SupperBannerEffect
import com.young.supperbanner.SupperBannerImage
import com.young.supperbanner.SupperBannerItem
import com.young.supperbanner.SupperBannerTransition
import com.young.supperbanner.SupperBannerView

// Panel visuals lifted from develop_settings_hero_bg / develop_settings_panel_bg /
// develop_settings_danger_bg / device_info_gauge_bg / develop_settings_status_*_bg /
// btn_reject_bg and the legacy layout's hardcoded section colors.
private val HeroBorder = Color(0x3300FF88)
private val PanelBg = Color(0x22252A3A)
private val PanelBorder = Color(0x2200FF88)
private val DangerBorder = Color(0x44FF5555)
private val GaugeBg = Color(0x18FFFFFF)
private val StatusActiveBg = Color(0x2600FF88)
private val StatusActiveBorder = Color(0x6600FF88)
private val StatusInactiveBg = Color(0x18FFFFFF)
private val StatusInactiveBorder = Color(0x28FFFFFF)
private val RejectBg = Color(0x1A161A26)
private val DangerRed = Color(0xFFFF5555)
private val ToolsAccent = Color(0xFFFF9F3C)
private val ToolsSectionLabel = Color(0xFFFFC98A)
private val BannerAccent = Color(0xFF4EA1FF)
private val BannerSectionLabel = Color(0xFF8CC6FF)
private val DangerBadgeText = Color(0xFFFF6F7E)
private val CrashSummary = Color(0xFFD3AAB2)
private val RuntimeLabel = Color(0xFF8C97AD)
private val HintMuted = Color(0xFF7F8AA3)
private val SectionLabel = Color(0x66FFFFFF)
private val HeroDivider = Color(0x16FFFFFF)

class DevelopSettingsActivity : BaseAircraftActivity() {

    private lateinit var viewModel: DevelopSettingsViewModel
    private var invincible by mutableStateOf(false)
    private var versionBadgeClickCount = 0

    // NFC screen hands control back when the user prefers the camera scanner.
    private val nfcLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (NfcCardActivity.fallbackRequested(result.resultCode, result.data)) {
            startActivity(Intent(this, CardScanActivity::class.java))
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showQrToolNotification()
        } else {
            ThemedMessage.makeText(this, FoundationR.string.develop_settings_notification_permission_denied, ThemedMessage.LENGTH_SHORT).show()
        }
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (!DeveloperMode.isEnabled(this)) {
            finish()
            return
        }

        viewModel = ViewModelProvider(this, DevelopSettingsViewModel.Factory(this))[DevelopSettingsViewModel::class.java]
        invincible = viewModel.isInvincibleModeEnabled()
        DevTools.onInvincibleChanged?.invoke(invincible)
    }

    override fun initializeUI() {
        enableEdgeToEdge()
        setContent {
            AircraftTheme {
                DevelopSettingsScreen(
                    invincible = invincible,
                    onInvincibleChange = ::setInvincibleMode,
                    onVersionBadgeClick = ::onVersionBadgeClick,
                    onBack = { finish() },
                    onOpenRichText = { startActivity(Intent(this, RichTextEditorActivity::class.java)) },
                    onNotificationTest = ::showNotificationConfirmationDialog,
                    onOpenCameraScan = { startActivity(Intent(this, CameraScanActivity::class.java)) },
                    onOpenCardScan = { startActivity(Intent(this, CardScanActivity::class.java)) },
                    onOpenNfc = {
                        nfcLauncher.launch(Intent(this, NfcCardActivity::class.java))
                    },
                    onOpenNfcTag = { startActivity(Intent(this, NfcTagActivity::class.java)) },
                    onOpenApiDebug = { startActivity(Intent(this, ApiDebugToolActivity::class.java)) },
                    onOpenPdfReader = { startActivity(Intent(this, PdfReaderActivity::class.java)) },
                    onOpenBannerItem = { item ->
                        startActivity(ShowImageDetailsActivity.createIntent(this, item))
                    },
                    onTestCrash = ::showCrashConfirmationDialog
                )
            }
        }
    }

    /** Reads the live snapshot state, so rapid taps never act on a stale captured value. */
    private fun onVersionBadgeClick() {
        if (++versionBadgeClickCount % 8 == 0) {
            setInvincibleMode(!invincible)
        }
    }

    private fun setInvincibleMode(enabled: Boolean) {
        viewModel.setInvincibleModeEnabled(enabled)
        DevTools.onInvincibleChanged?.invoke(enabled)
        invincible = enabled

        val msg = if (enabled) FoundationR.string.invincible_mode_on else FoundationR.string.invincible_mode_off
        ThemedMessage.makeText(this, msg, ThemedMessage.LENGTH_SHORT).show()
    }

    private fun showNotificationConfirmationDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(FoundationR.string.develop_settings_notification_dialog_title)
            .setMessage(FoundationR.string.develop_settings_notification_dialog_message)
            .setPositiveButton(FoundationR.string.develop_settings_notification_dialog_ok) { _, _ ->
                createQrToolNotification()
            }
            .setNegativeButton(FoundationR.string.history_cancel, null)
            .showThemed()
    }

    private fun showCrashConfirmationDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(FoundationR.string.develop_settings_crash_dialog_title)
            .setMessage(FoundationR.string.develop_settings_crash_dialog_message)
            .setPositiveButton(FoundationR.string.develop_settings_crash_dialog_confirm) { _, _ ->
                throw RuntimeException("Test Crash")
            }
            .setNegativeButton(FoundationR.string.history_cancel, null)
            .showThemed()
    }

    private fun createQrToolNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        showQrToolNotification()
    }

    private fun showQrToolNotification() {
        val appName = getString(FoundationR.string.app_name)
        val message = getString(FoundationR.string.develop_settings_notification_message, appName)
        val pendingIntent = PendingIntent.getActivity(
            this,
            QR_TOOL_NOTIFICATION_REQUEST_CODE,
            Intent(this, QRCodeToolActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notificationManager = getSystemService(NotificationManager::class.java)

        notificationManager.createNotificationChannel(
            NotificationChannel(
                QR_TOOL_NOTIFICATION_CHANNEL_ID,
                getString(FoundationR.string.develop_settings_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(FoundationR.string.develop_settings_notification_channel_description)
            }
        )

        val notification = NotificationCompat.Builder(this, QR_TOOL_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(FoundationR.string.develop_settings_notification_title))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        notificationManager.notify(QR_TOOL_NOTIFICATION_ID, notification)
    }

    private companion object {
        const val QR_TOOL_NOTIFICATION_CHANNEL_ID = "qr_tool_test_notifications"
        const val QR_TOOL_NOTIFICATION_ID = 1010
        const val QR_TOOL_NOTIFICATION_REQUEST_CODE = 1011
    }
}

@Composable
internal fun DevelopSettingsScreen(
    invincible: Boolean,
    onInvincibleChange: (Boolean) -> Unit,
    onVersionBadgeClick: () -> Unit,
    onBack: () -> Unit,
    onOpenRichText: () -> Unit,
    onNotificationTest: () -> Unit,
    onOpenCameraScan: () -> Unit,
    onOpenCardScan: () -> Unit,
    onOpenNfc: () -> Unit,
    onOpenNfcTag: () -> Unit,
    onOpenApiDebug: () -> Unit,
    onOpenPdfReader: () -> Unit,
    onOpenBannerItem: (SupperBannerItem) -> Unit,
    onTestCrash: () -> Unit
) {
    var autoPlay by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(true) }
    var showIndicator by remember { mutableStateOf(true) }
    var effect by remember { mutableStateOf(SupperBannerEffect.FADE) }
    var transitionInput by remember { mutableStateOf(SupperBannerConfig.DEFAULT_TRANSITION_TIME_MS.toString()) }
    val context = LocalContext.current
    // Resolved in composition so the focus-lost toast stays configuration-aware (lint).
    val transitionAppliedTemplate = stringResource(
        FoundationR.string.develop_settings_supper_banner_transition_applied
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .safeDrawingPadding(),
        // Centers the capped content column below; the header stays full-bleed.
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        DevelopHeader(onBack = onBack)
        NeonDivider()

        Column(
            modifier = Modifier
                .weight(1f)
                // Must stay ahead of any fillMaxWidth below or the cap never applies.
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
        ) {
            HeroPanel(
                invincible = invincible,
                onVersionBadgeClick = onVersionBadgeClick
            )

            SectionHeader(FoundationR.string.develop_settings_section_supper_banner, BannerAccent, BannerSectionLabel)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = PanelBg,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    BadgePill(
                        text = stringResource(FoundationR.string.develop_settings_supper_banner_badge),
                        tint = BannerSectionLabel
                    )

                    Text(
                        text = stringResource(FoundationR.string.develop_settings_supper_banner_title),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 12.dp)
                    )

                    Text(
                        text = stringResource(FoundationR.string.develop_settings_supper_banner_summary),
                        color = TextSubtle,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    EffectDropdown(
                        selected = effect,
                        onSelect = { effect = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                    )

                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .height(190.dp),
                        factory = { bannerContext ->
                            SupperBannerView(bannerContext).apply {
                                setItems(buildBannerItems(bannerContext))
                                setOnBannerClickListener { item, _ -> onOpenBannerItem(item) }
                                setIndicatorCustomizer { indicator, selected, _ ->
                                    indicator.typeface = Typeface.MONOSPACE
                                    indicator.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                                    indicator.setTextColor(
                                        if (selected) android.graphics.Color.parseColor("#061317")
                                        else android.graphics.Color.parseColor("#B8C9E8")
                                    )
                                    indicator.background = GradientDrawable().apply {
                                        shape = GradientDrawable.OVAL
                                        setColor(
                                            if (selected) android.graphics.Color.parseColor("#4EA1FF")
                                            else android.graphics.Color.parseColor("#2E3A4C")
                                        )
                                        setStroke(
                                            2,
                                            android.graphics.Color.parseColor(if (selected) "#D8F0FF" else "#617089")
                                        )
                                    }
                                }
                            }
                        },
                        update = { banner ->
                            // setPageTransformer triggers a relayout, so only rebuild it on a real change.
                            if (banner.tag != effect) {
                                banner.tag = effect
                                banner.setTransition(SupperBannerTransition(effect = effect))
                            }
                            banner.setAutoPlayEnabled(autoPlay)
                            banner.setShowImageInfo(showInfo)
                            banner.setShowIndicator(showIndicator)
                            banner.setTransitionTimeMillis(
                                transitionInput.toLongOrNull()
                                    ?.let(SupperBannerConfig::coerceTransitionTimeMillis)
                                    ?: SupperBannerConfig.DEFAULT_TRANSITION_TIME_MS
                            )
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LabeledSwitch(
                            label = stringResource(FoundationR.string.develop_settings_supper_banner_auto_play),
                            checked = autoPlay,
                            onCheckedChange = { autoPlay = it },
                            modifier = Modifier.weight(1f)
                        )
                        LabeledSwitch(
                            label = stringResource(FoundationR.string.develop_settings_supper_banner_show_info),
                            checked = showInfo,
                            onCheckedChange = { showInfo = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LabeledSwitch(
                            label = stringResource(FoundationR.string.develop_settings_supper_banner_show_indicator),
                            checked = showIndicator,
                            onCheckedChange = { showIndicator = it },
                            modifier = Modifier.weight(1f)
                        )
                        TransitionField(
                            value = transitionInput,
                            onValueChange = { transitionInput = it },
                            onFocusLost = {
                                val coercedTime = SupperBannerConfig.coerceTransitionTimeMillis(
                                    transitionInput.toLongOrNull() ?: SupperBannerConfig.DEFAULT_TRANSITION_TIME_MS
                                )
                                transitionInput = coercedTime.toString()
                                ThemedMessage.makeText(
                                    context,
                                    transitionAppliedTemplate.format(coercedTime),
                                    ThemedMessage.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            SectionHeader(FoundationR.string.develop_settings_section_gameplay, AccentGreen, SectionLabel)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = PanelBg,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("switch_invincible")
                            .toggleable(
                                value = invincible,
                                role = Role.Switch,
                                onValueChange = onInvincibleChange
                            )
                            .semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(FoundationR.string.develop_settings_invincible_title),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = stringResource(FoundationR.string.develop_settings_invincible_description),
                                color = TextSubtle,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        Switch(
                            checked = invincible,
                            onCheckedChange = null,
                            modifier = Modifier.padding(start = 12.dp),
                            colors = aircraftSwitchColors()
                        )
                    }
                    Text(
                        text = stringResource(FoundationR.string.develop_settings_invincible_hint),
                        color = HintMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }

            SectionHeader(FoundationR.string.develop_settings_section_tools, ToolsAccent, ToolsSectionLabel)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("internal_tools_panel"),
                shape = RoundedCornerShape(16.dp),
                color = PanelBg,
                border = BorderStroke(1.dp, PanelBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        text = stringResource(FoundationR.string.internal_tools_card_title),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = stringResource(FoundationR.string.internal_tools_card_summary),
                        color = TextSubtle,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 6.dp)
                    )

                    // Each row names its own tool, so the panel header stays a neutral group label.
                    InternalToolRow(
                        titleRes = FoundationR.string.internal_tool_rich_text_title,
                        summaryRes = FoundationR.string.internal_tool_rich_text_summary,
                        onClick = onOpenRichText,
                        modifier = Modifier.testTag("btn_test_rich_text")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.pdf_reader_button,
                        summaryRes = FoundationR.string.pdf_reader_summary,
                        onClick = onOpenPdfReader,
                        modifier = Modifier.testTag("btn_pdf_reader")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.develop_settings_notification_button,
                        summaryRes = FoundationR.string.develop_settings_notification_summary,
                        onClick = onNotificationTest,
                        modifier = Modifier.testTag("btn_notification")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.develop_settings_camera_scan_button,
                        summaryRes = FoundationR.string.develop_settings_camera_scan_summary,
                        onClick = onOpenCameraScan,
                        modifier = Modifier.testTag("btn_camera_scan")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.develop_settings_card_scan_button,
                        summaryRes = FoundationR.string.develop_settings_card_scan_summary,
                        onClick = onOpenCardScan,
                        modifier = Modifier.testTag("btn_card_scan")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.internal_tool_nfc_title,
                        summaryRes = FoundationR.string.internal_tool_nfc_summary,
                        onClick = onOpenNfc,
                        modifier = Modifier.testTag("btn_nfc_card")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.internal_tool_nfc_tag_title,
                        summaryRes = FoundationR.string.internal_tool_nfc_tag_summary,
                        onClick = onOpenNfcTag,
                        modifier = Modifier.testTag("btn_nfc_tag")
                    )
                    ToolRowDivider()
                    InternalToolRow(
                        titleRes = FoundationR.string.develop_settings_api_debug_button,
                        summaryRes = FoundationR.string.develop_settings_api_debug_summary,
                        onClick = onOpenApiDebug,
                        modifier = Modifier.testTag("btn_api_debug")
                    )
                }
            }

            SectionHeader(FoundationR.string.develop_settings_section_danger, DangerRed, Color(0xFFFF9EA8))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 20.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, DangerBorder)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    BadgePill(
                        text = stringResource(FoundationR.string.develop_settings_danger_badge),
                        tint = DangerBadgeText
                    )
                    Text(
                        text = stringResource(FoundationR.string.develop_settings_crash_title),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                    Text(
                        text = stringResource(FoundationR.string.develop_settings_crash_summary),
                        color = CrashSummary,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    RejectButton(
                        textRes = FoundationR.string.test_crash,
                        onClick = onTestCrash,
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .testTag("btn_test_crash")
                    )
                }
            }
        }
    }
}

/** Same 7-item set as the legacy setupSupperBanner(): five local backgrounds + two network images. */
private fun buildBannerItems(context: android.content.Context): List<SupperBannerItem> {
    val localDescription = context.getString(FoundationR.string.develop_settings_supper_banner_local_description)
    val networkDescription = context.getString(FoundationR.string.develop_settings_supper_banner_network_description)
    return listOf(
        "background.jpg" to R.drawable.background,
        "background_1.jpg" to R.drawable.background_1,
        "background_2.jpg" to R.drawable.background_2,
        "background_3.jpg" to R.drawable.background_3,
        "background_4.jpg" to R.drawable.background_4
    ).map { (name, drawableRes) ->
        SupperBannerItem(
            name = name,
            description = localDescription,
            image = SupperBannerImage.Local(drawableRes)
        )
    } + listOf(
        SupperBannerItem(
            name = "network_TianQi",
            description = networkDescription,
            image = SupperBannerImage.Network(DevUrls.EXAMPLE_IMAGE_PNG)
        ),
        SupperBannerItem(
            name = "network_ContactUs",
            description = networkDescription,
            image = SupperBannerImage.Network(DevUrls.CONTACT_US_QR_CODE)
        )
    )
}

@Composable
private fun DevelopHeader(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(HeaderBackground)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .testTag("btn_back")
                .padding(start = 4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_header_back),
                contentDescription = stringResource(FoundationR.string.history_cancel),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.develop_settings_title),
            modifier = Modifier.align(Alignment.Center),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp
        )
    }
}

@Composable
private fun HeroPanel(invincible: Boolean, onVersionBadgeClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .border(1.dp, HeroBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BadgePill(text = stringResource(FoundationR.string.develop_settings_debug_badge), tint = AccentGreen)
            Spacer(modifier = Modifier.width(8.dp))
            BadgePill(
                text = stringResource(FoundationR.string.device_info_fmt_version, DevTools.hostVersionName(LocalContext.current)),
                tint = TextBright,
                onClick = onVersionBadgeClick,
                modifier = Modifier.testTag("version_badge")
            )
        }

        Text(
            text = stringResource(FoundationR.string.develop_settings_title),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 14.dp)
        )

        Text(
            text = stringResource(FoundationR.string.develop_settings_banner_summary),
            color = TextBody,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 8.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .height(1.dp)
                .background(HeroDivider)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(FoundationR.string.develop_settings_runtime_label),
                    color = RuntimeLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.15.sp
                )
                Text(
                    text = stringResource(
                        if (invincible) {
                            FoundationR.string.develop_settings_invincible_runtime_on
                        } else {
                            FoundationR.string.develop_settings_invincible_runtime_off
                        }
                    ),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            val active = invincible
            Text(
                text = stringResource(
                    if (active) {
                        FoundationR.string.develop_settings_invincible_status_on
                    } else {
                        FoundationR.string.develop_settings_invincible_status_off
                    }
                ),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .background(
                        if (active) StatusActiveBg else StatusInactiveBg,
                        RoundedCornerShape(12.dp)
                    )
                    .border(
                        1.dp,
                        if (active) StatusActiveBorder else StatusInactiveBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun BadgePill(
    text: String,
    tint: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // The tap target is the outer box (48dp only when tappable, so plain badges stay
    // compact); the visible pill keeps its own size and stays centered inside it.
    Box(
        modifier = modifier.then(
            if (onClick != null) {
                Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp)
            } else {
                Modifier
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .background(GaugeBg, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SectionHeader(titleRes: Int, barColor: Color, labelColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(barColor)
        )
        Text(
            text = stringResource(titleRes),
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.2.sp,
            modifier = Modifier
                .padding(start = 8.dp)
                .semantics { heading() }
        )
    }
}

@Composable
private fun LabeledSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    // The whole row toggles: TalkBack reads the label and the on/off state as one node,
    // and the 48dp minimum keeps the target reachable when the label wraps.
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TextBright,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = aircraftSwitchColors()
        )
    }
}

@Composable
private fun EffectDropdown(
    selected: SupperBannerEffect,
    onSelect: (SupperBannerEffect) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        Surface(
            onClick = { expanded = true },
            color = HeaderBackground,
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, if (expanded) BannerAccent else Color(0xFF3A4658)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(FoundationR.string.develop_settings_supper_banner_effect),
                    color = TextBright,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(effectLabel(selected)),
                    color = BannerAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(maxWidth)
        ) {
            SupperBannerEffect.entries.forEach { effect ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(effectLabel(effect)),
                            color = if (effect == selected) BannerAccent else Color.White,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    onClick = {
                        onSelect(effect)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun effectLabel(effect: SupperBannerEffect): Int = when (effect) {
    SupperBannerEffect.NONE -> FoundationR.string.develop_settings_supper_banner_effect_none
    SupperBannerEffect.FADE -> FoundationR.string.develop_settings_supper_banner_effect_fade
    SupperBannerEffect.ZOOM_OUT -> FoundationR.string.develop_settings_supper_banner_effect_zoom_out
    SupperBannerEffect.DEPTH -> FoundationR.string.develop_settings_supper_banner_effect_depth
    SupperBannerEffect.CUBE -> FoundationR.string.develop_settings_supper_banner_effect_cube
    SupperBannerEffect.ROTATION_GATE -> FoundationR.string.develop_settings_supper_banner_effect_rotation_gate
    SupperBannerEffect.COVERFLOW -> FoundationR.string.develop_settings_supper_banner_effect_coverflow
    SupperBannerEffect.STACK -> FoundationR.string.develop_settings_supper_banner_effect_stack
    SupperBannerEffect.PARALLAX -> FoundationR.string.develop_settings_supper_banner_effect_parallax
    SupperBannerEffect.ACCORDION -> FoundationR.string.develop_settings_supper_banner_effect_accordion
    SupperBannerEffect.SHADER -> FoundationR.string.develop_settings_supper_banner_effect_shader
}

@Composable
private fun TransitionField(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusLost: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter(Char::isDigit)) },
        modifier = modifier.onFocusChanged { focus -> if (!focus.isFocused) onFocusLost() },
        placeholder = { Text(stringResource(FoundationR.string.develop_settings_supper_banner_transition_hint)) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = Color.White,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = BannerAccent,
            unfocusedBorderColor = Color(0xFF3A4658),
            cursorColor = BannerAccent
        )
    )
}

/**
 * One tappable tool entry inside the Internal Tools panel: the whole row is the target and the
 * chevron only hints that it navigates. Every row carries its own title and summary.
 */
@Composable
private fun InternalToolRow(
    titleRes: Int,
    summaryRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Role.Button keeps TalkBack from announcing the row as plain text; the 56dp minimum
            // holds the 48dp touch target even when a summary collapses to one short line.
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(titleRes),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = stringResource(summaryRes),
                color = TextSubtle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Text(
            text = "\u203A",
            color = AccentGreen,
            fontSize = 20.sp,
            fontFamily = FontFamily.Monospace,
            // Decorative: TalkBack must not read the glyph, the row title carries the meaning.
            modifier = Modifier
                .padding(start = 10.dp)
                .clearAndSetSemantics {}
        )
    }
}

@Composable
private fun ToolRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(HeroDivider)
    )
}

@Composable
private fun RejectButton(textRes: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, DangerRed),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = RejectBg,
            contentColor = DangerRed
        )
    ) {
        Text(
            text = stringResource(textRes),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.15.sp
        )
    }
}
