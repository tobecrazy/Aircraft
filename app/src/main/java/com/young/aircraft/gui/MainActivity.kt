package com.young.aircraft.gui

import com.young.foundation.AppLog

import com.young.foundation.R as FoundationR

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.icu.util.ChineseCalendar
import com.young.aircraft.utils.CrashReporter
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.young.aircraft.R
import com.young.aircraft.common.GameStateManager
import com.young.aircraft.data.GameDifficulty
import com.young.aircraft.data.GameState
import com.young.aircraft.data.SettingsRepository
import com.young.aircraft.service.MusicService
import com.young.aircraft.data.AircraftConstants
import com.young.aircraft.ui.GameCoreView
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.themeAccent
import com.young.aircraft.utils.GameInterruptionShield
import com.young.aircraft.utils.HallOfHeroesNameUtils
import com.young.aircraft.gui.dialogs.GameDialogStat
import com.young.aircraft.gui.dialogs.GameDialogContent
import com.young.foundation.ui.dialogs.setDialogComposeContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.young.aircraft.viewmodel.GameViewModel
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds


/**
 * @author Young
 */
class MainActivity : AppCompatActivity() {
    private lateinit var mService: MusicService
    private val hudState = GameHudState()
    private lateinit var coreView: GameCoreView
    private lateinit var viewModel: GameViewModel
    private var exitTime: Long = 0
    private var isExitInProgress = false
    private var isServiceBound = false
    private var savedInterruptionFilter: Int? = null
    // True while an app-owned dialog (level complete / game over / Hall of Heroes) temporarily
    // owns the window focus; the focus-loss auto-pause must not treat that as an occlusion.
    private var isAppDialogShowing = false
    private var showVictoryVideo by mutableStateOf(false)
    private var victoryVideoCompleted = false
    private var showTutorialVideo by mutableStateOf(false)
    private var tutorialVideoFinished = false
    private var showStoryIntro by mutableStateOf(false)
    private var festivalGreeting by mutableStateOf<ChineseFestival?>(null)
    private var storyLevel by mutableIntStateOf(1)
    private var storyEnabled = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(componentName: ComponentName?, service: IBinder?) {
            val binder = service as? MusicService.MusicBinder ?: return
            mService = binder.getService()
            isServiceBound = true
            coreView.musicService = mService
            mService.backgroundSoundPlay()
        }

        override fun onServiceDisconnected(componentName: ComponentName?) {
            isServiceBound = false
            coreView.musicService = null
        }

    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)

        viewModel = ViewModelProvider(this, GameViewModel.Factory(this))[GameViewModel::class.java]

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (showVictoryVideo) {
                    // Victory playback cannot be skipped or exited.
                    return
                }
                if (showTutorialVideo) {
                    finishTutorialVideo()
                    return
                }
                if (hudState.paused) {
                    hidePauseOverlay()
                } else {
                    exitApp()
                }
            }
        })
        coreView = GameCoreView(this)
        val startLevel = intent.getIntExtra(AircraftConstants.IntentExtras.START_LEVEL, 1)
        val jetPlaneRes = intent.getIntExtra(AircraftConstants.IntentExtras.JET_PLANE_RES, R.drawable.jet_plane_2)
        val jetPlaneIndex = intent.getIntExtra(AircraftConstants.IntentExtras.JET_PLANE_INDEX, 0)
        val startKills = intent.getIntExtra(AircraftConstants.IntentExtras.TOTAL_KILLS, 0)
        coreView.level = startLevel
        coreView.jetPlaneResId = jetPlaneRes
        coreView.jetPlaneIndex = jetPlaneIndex
        showTutorialVideo = shouldShowTutorialVideo(
            startLevel = startLevel,
            tutorialShown = SettingsRepository(this).isTutorialVideoShown()
        )
        storyEnabled = SettingsRepository(this).isStoryEnabled()
        if (showTutorialVideo) {
            // Hold the level countdown until the onboarding film ends or is skipped.
            coreView.pauseGame()
        } else if (storyEnabled) {
            storyLevel = startLevel.coerceIn(1, GameCoreView.MAX_LEVEL)
            showStoryIntro = true
            coreView.pauseGame()
        } else {
            festivalGreeting = todayChineseFestival()
            if (festivalGreeting != null) coreView.pauseGame()
        }
        val difficultyLabel = when (viewModel.getDifficulty()) {
            GameDifficulty.EASY -> getString(FoundationR.string.difficulty_easy)
            GameDifficulty.NORMAL -> getString(FoundationR.string.difficulty_normal)
            GameDifficulty.HARD -> getString(FoundationR.string.difficulty_hard)
        }
        // Read once: themes change only from Settings, which exits the game (same accepted
        // staleness as RichTextEditorActivity.accentArgb).
        val accent = themeAccent(this, SettingsRepository(this).getTheme())
        setContent {
            AircraftTheme {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF020611))
                ) {
                    AndroidView(factory = { coreView }, modifier = Modifier.fillMaxSize())
                    GameHudOverlay(
                        state = hudState,
                        sectorChip = getString(FoundationR.string.game_hud_chip_sector, startLevel),
                        difficultyChip = getString(FoundationR.string.game_hud_chip_difficulty, difficultyLabel),
                        airframeChip = getString(FoundationR.string.game_hud_chip_airframe, jetPlaneIndex + 1),
                        accent = accent,
                        onPause = ::showPauseOverlay,
                        onResume = { hidePauseOverlay() },
                        onQuit = ::quitFromPauseOverlay
                    )
                    AnimatedVisibility(
                        visible = showVictoryVideo,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(300)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        VictoryVideoOverlay(onFinished = ::finishVictoryVideo)
                    }
                    AnimatedVisibility(
                        visible = showTutorialVideo,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(300)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        TutorialVideoOverlay(
                            onFinished = ::finishTutorialVideo,
                            onSkip = ::finishTutorialVideo
                        )
                    }
                    AnimatedVisibility(
                        visible = showStoryIntro,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(180)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        StoryLevelIntro(level = storyLevel, onFinished = ::finishStoryIntro)
                    }
                    festivalGreeting?.let { festival ->
                        FestivalGreeting(festival, onFinished = ::finishFestivalGreeting)
                    }
                }
            }
        }
        coreView.totalKills = startKills
        coreView.onGameOver = {
            val score = viewModel.calculateScore(coreView.totalKills)
            showGameDialog(
                badgeText = getString(FoundationR.string.game_over_badge),
                title = getString(FoundationR.string.game_over_title),
                message = getString(FoundationR.string.game_over_message, coreView.level, score),
                positiveText = getString(FoundationR.string.game_over_save),
                primaryStatValue = coreView.totalKills,
                secondaryStatValue = score,
                onPositive = {
                    lifecycleScope.launch {
                        saveCurrentProgress(level = coreView.level)
                        finish()
                    }
                },
                negativeText = getString(FoundationR.string.game_over_discard),
                onNegative = {
                    lifecycleScope.launch {
                        viewModel.deletePlayerData()
                        finish()
                    }
                }
            )
        }
        coreView.onLevelComplete = { completedLevel ->
            val score = viewModel.calculateScore(coreView.totalKills)
            showGameDialog(
                badgeText = getString(FoundationR.string.level_complete_badge),
                title = getString(FoundationR.string.level_complete, completedLevel),
                message = getString(FoundationR.string.level_complete_message, completedLevel),
                positiveText = getString(FoundationR.string.next_level),
                primaryStatValue = coreView.enemiesDestroyedThisLevel,
                secondaryStatValue = score,
                onPositive = {
                    lifecycleScope.launch {
                        saveCurrentProgress(level = completedLevel + 1)
                        coreView.advanceToNextLevel()
                        if (storyEnabled) {
                            storyLevel = (completedLevel + 1).coerceAtMost(GameCoreView.MAX_LEVEL)
                            showStoryIntro = true
                            coreView.pauseGame()
                        }
                    }
                }
            )
        }
        coreView.onGameWon = {
            if (!victoryVideoCompleted) {
                isAppDialogShowing = true
                showVictoryVideo = true
            }
        }
        hideSystemBars()
        lifecycleScope.launch {
            GameStateManager.gameState.collect { state ->
                when (state) {
                    GameState.LOW_MEMORY -> {
                        coreView.pauseGame()
                        showPauseOverlay()
                        AppLog.d("MainActivity", { "Game paused due to low memory" })
                    }
                    else -> {}
                }
            }
        }
    }

    private fun hideSystemBars() {
        window.insetsController?.let { controller ->
            controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            controller.systemBarsBehavior =
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        // Suppress system notification heads-up when DND access is granted; returns null
        // when unauthorized, falling back to the auto-pause below.
        savedInterruptionFilter = GameInterruptionShield.enter(this)
    }

    override fun onPause() {
        // Any occlusion (notification shade, incoming-call popup, backgrounding) freezes
        // combat first; resuming requires a manual tap to continue.
        if (!isFinishing && !showTutorialVideo) {
            showPauseOverlay()
        }
        GameInterruptionShield.exit(this, savedInterruptionFilter)
        savedInterruptionFilter = null
        super.onPause()
    }

    private fun showPauseOverlay() {
        if (hudState.paused) return
        coreView.pauseGame()
        hudState.paused = true
    }

    private fun hidePauseOverlay(shouldResumeGame: Boolean = true) {
        if (!hudState.paused) return
        hudState.paused = false
        if (shouldResumeGame && festivalGreeting == null) {
            coreView.resumeGame()
        }
    }

    private fun quitFromPauseOverlay() {
        if (isExitInProgress) return
        isExitInProgress = true
        hidePauseOverlay(shouldResumeGame = false)
        autoSaveAndFinish("Failed to save progress from pause overlay")
    }

    private fun showGameDialog(
        badgeText: String,
        title: String,
        message: String,
        positiveText: String,
        primaryStatValue: Int,
        secondaryStatValue: Long,
        onPositive: () -> Unit,
        negativeText: String? = null,
        onNegative: (() -> Unit)? = null
    ) {
        val dialog = AlertDialog.Builder(this)
            .setCancelable(false)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.attributes?.windowAnimations = R.style.DialogAnimation
        dialog.window?.setDimAmount(0.7f)
        isAppDialogShowing = true
        dialog.setOnDismissListener {
            isAppDialogShowing = false
            // Dismissal only clears the dialog state. A HUD pause that engaged
            // while the dialog was up (e.g. the notification shade opened
            // behind it) stays: resuming requires a manual tap to continue.
        }

        dialog.setDialogComposeContent(this) {
            GameDialogContent(
                badgeText = badgeText,
                title = title,
                message = message,
                primaryStat = GameDialogStat(
                    label = getString(FoundationR.string.stat_kills).let { "\u2694 $it" },
                    value = primaryStatValue.toString(),
                    countUp = primaryStatValue > 0
                ),
                secondaryStat = GameDialogStat(
                    label = getString(FoundationR.string.stat_score).let { "\u2605 $it" },
                    value = secondaryStatValue.toString(),
                    countUp = secondaryStatValue > 0
                ),
                positiveText = positiveText,
                onPositive = {
                    dialog.dismiss()
                    onPositive()
                },
                negativeText = negativeText,
                onNegative = onNegative
            )
        }
    }

    private fun finishTutorialVideo() {
        if (tutorialVideoFinished) return
        tutorialVideoFinished = true
        SettingsRepository(this).setTutorialVideoShown(true)
        showTutorialVideo = false
        if (storyEnabled && !hudState.paused) {
            storyLevel = coreView.level.coerceIn(1, GameCoreView.MAX_LEVEL)
            showStoryIntro = true
        } else if (!hudState.paused) {
            showFestivalGreetingOrResume()
        }
    }

    private fun finishStoryIntro() {
        if (!showStoryIntro) return
        showStoryIntro = false
        showFestivalGreetingOrResume()
    }

    private fun showFestivalGreetingOrResume() {
        festivalGreeting = todayChineseFestival()
        if (festivalGreeting == null && !hudState.paused) coreView.resumeGameAfterOverlay()
    }

    private fun finishFestivalGreeting() {
        if (festivalGreeting == null) return
        festivalGreeting = null
        if (!hudState.paused) coreView.resumeGameAfterOverlay()
    }

    private fun finishVictoryVideo() {
        if (victoryVideoCompleted) return
        victoryVideoCompleted = true
        showVictoryVideo = false
        showHallOfHeroesBottomSheet()
    }

    private fun showHallOfHeroesBottomSheet() {
        val dialog = BottomSheetDialog(this, R.style.ThemeOverlay_Aircraft_HallOfHeroesBottomSheet)
        isAppDialogShowing = true
        dialog.setOnDismissListener {
            isAppDialogShowing = false
            if (!isFinishing) {
                hidePauseOverlay()
            }
        }

        fun recordHero(rawName: String) {
            if (!dialog.isShowing) return
            val heroName = HallOfHeroesNameUtils.resolveSubmittedName(
                rawName.ifBlank { null },
                getString(FoundationR.string.hall_of_heroes_anonymous)
            )
            dialog.dismiss()
            lifecycleScope.launch {
                saveCurrentProgress(level = coreView.level, playerName = heroName)
                finish()
            }
        }

        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.behavior.isDraggable = false
        dialog.setOnShowListener {
            dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                ?.apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
        }

        dialog.window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
        dialog.setDialogComposeContent(this) {
            HallOfHeroesContent(
                hint = getString(FoundationR.string.hall_of_heroes_hint),
                onRecord = ::recordHero
            )
        }

        // Entrance animation on the Material sheet frame (was the inflated content root).
        dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.apply {
            alpha = 0f
            translationY = 120f
            animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(350)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun exitApp() {
        if ((System.currentTimeMillis() - exitTime) > 2000) {
            ThemedMessage.makeText(
                this, getString(FoundationR.string.exit_warning_msg),
                ThemedMessage.LENGTH_SHORT
            ).show()
            exitTime = System.currentTimeMillis()
        } else {
            if (isExitInProgress) return
            isExitInProgress = true
            coreView.pauseGame()
            autoSaveAndFinish("Failed to auto-save progress on exit")
        }
    }

    private fun autoSaveAndFinish(logMessage: String) {
        lifecycleScope.launch {
            runCatching {
                if (viewModel.shouldAutoSaveOnExit(coreView.level, coreView.totalKills)) {
                    saveCurrentProgress(level = coreView.level)
                }
            }.onFailure {
                AppLog.e("MainActivity", logMessage, it)
                CrashReporter.record(it, "main_step" to "auto_save_exit")
            }
            finish()
        }
    }

    private suspend fun saveCurrentProgress(level: Int, playerName: String? = null) {
        viewModel.saveAirBattleData(
            level = level,
            totalKills = coreView.totalKills,
            jetPlaneResId = coreView.jetPlaneResId,
            jetPlaneIndex = coreView.jetPlaneIndex,
            playerName = playerName
        )
    }

    override fun onStart() {
        super.onStart()
        if (!isServiceBound) {
            Intent(this, MusicService::class.java).also { intent ->
                bindService(intent, connection, BIND_AUTO_CREATE)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        } else if (!isFinishing && !isAppDialogShowing && !showTutorialVideo) {
            // The game keeps running when the notification shade/system dialog steals focus,
            // so freeze it; resuming requires a manual tap to continue.
            // App-owned dialogs (score sheets) also take the window focus, so they must be
            // excluded here or every level-complete/game-over dialog would engage the
            // pause overlay and freeze the next level after dismissal.
            showPauseOverlay()
        }
    }


    override fun onStop() {
        super.onStop()
        // onPause already restores DND; this is a safety net in case an abnormal path leaks DND state.
        GameInterruptionShield.exit(this, savedInterruptionFilter)
        savedInterruptionFilter = null
        if (isServiceBound) {
            mService.backgroundSoundStop()
            unbindService(connection)
            isServiceBound = false
        }
        coreView.musicService = null
    }

}

internal enum class ChineseFestival(val month: Int, val day: Int) {
    SPRING_FESTIVAL(0, 1),
    DRAGON_BOAT(4, 5),
    MID_AUTUMN(7, 15)
}

internal fun chineseFestivalForLunarDate(month: Int, day: Int, isLeapMonth: Boolean): ChineseFestival? =
    if (isLeapMonth) null else ChineseFestival.entries.firstOrNull { it.month == month && it.day == day }

private fun todayChineseFestival(): ChineseFestival? = ChineseCalendar().run {
    timeInMillis = System.currentTimeMillis()
    chineseFestivalForLunarDate(get(ChineseCalendar.MONTH), get(ChineseCalendar.DAY_OF_MONTH), get(ChineseCalendar.IS_LEAP_MONTH) == 1)
}

@Composable
private fun FestivalGreeting(festival: ChineseFestival, onFinished: () -> Unit) {
    val (title, blessing, symbol, accent, background) = when (festival) {
        ChineseFestival.SPRING_FESTIVAL -> FestivalGreetingStyle(
            FoundationR.string.festival_spring_title, FoundationR.string.festival_spring_blessing,
            "🏮", Color(0xFFFFD45C), Color(0xFF54120D)
        )
        ChineseFestival.DRAGON_BOAT -> FestivalGreetingStyle(
            FoundationR.string.festival_dragon_boat_title, FoundationR.string.festival_dragon_boat_blessing,
            "🐉", Color(0xFF7DE5D1), Color(0xFF073B40)
        )
        ChineseFestival.MID_AUTUMN -> FestivalGreetingStyle(
            FoundationR.string.festival_mid_autumn_title, FoundationR.string.festival_mid_autumn_blessing,
            "🌕", Color(0xFFFFD986), Color(0xFF17274D)
        )
    }
    LaunchedEffect(festival) {
        delay(5_000.milliseconds)
        onFinished()
    }
    Box(Modifier.fillMaxSize().background(Color(0xE8000209)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(0.88f).background(background, RoundedCornerShape(18.dp))
                .border(2.dp, accent, RoundedCornerShape(18.dp)).padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(symbol, fontSize = 48.sp)
            Text(stringResource(title), Modifier.padding(top = 12.dp), color = accent, fontSize = 23.sp,
                fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
            Text(stringResource(blessing), Modifier.padding(top = 16.dp), color = Color.White, fontSize = 18.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 28.sp)
        }
    }
}

private data class FestivalGreetingStyle(
    val title: Int,
    val blessing: Int,
    val symbol: String,
    val accent: Color,
    val background: Color
)

@Composable
private fun StoryLevelIntro(level: Int, onFinished: () -> Unit) {
    val story = stringResource(
        when (level.coerceIn(1, GameCoreView.MAX_LEVEL)) {
            1 -> FoundationR.string.story_1
            2 -> FoundationR.string.story_2
            3 -> FoundationR.string.story_3
            4 -> FoundationR.string.story_4
            5 -> FoundationR.string.story_5
            6 -> FoundationR.string.story_6
            7 -> FoundationR.string.story_7
            8 -> FoundationR.string.story_8
            9 -> FoundationR.string.story_9
            else -> FoundationR.string.story_10
        }
    )
    var shownCharacters by remember(level) { mutableIntStateOf(0) }
    LaunchedEffect(level) {
        while (shownCharacters < story.length) {
            shownCharacters++
            delay(72.milliseconds)
        }
        delay(1_300.milliseconds)
        onFinished()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8000209)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .background(Color(0xE6101422), RoundedCornerShape(8.dp))
                .border(2.dp, Color(0xFFFF3B22), RoundedCornerShape(8.dp))
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(FoundationR.string.story_stage_ready, level),
                color = Color(0xFFFFD64A),
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                style = TextStyle(shadow = Shadow(Color(0xFFFF3B22), blurRadius = 14f))
            )
            Text(
                text = story.take(shownCharacters),
                modifier = Modifier.padding(top = 16.dp),
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                style = TextStyle(shadow = Shadow(Color(0xFFFF3B22), blurRadius = 8f))
            )
        }
    }
}

// ── Hall of Heroes bottom-sheet content (Compose in a BottomSheetDialog shell) ──

private val SheetTopShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)

@Composable
private fun HallOfHeroesContent(hint: String, onRecord: (String) -> Unit) {
    val colors = androidx.compose.material3.MaterialTheme.colorScheme
    val accent = colors.primary
    val SheetGradient = Brush.verticalGradient(listOf(colors.surfaceContainerHigh, colors.surface))
    val SheetBorder = colors.outline
    val SheetHandle = colors.outline
    val MedalBadgeContainer = colors.primaryContainer
    val MedalBadgeBorder = accent.copy(alpha = 0.4f)
    val MedalBadgeText = accent
    val SheetTitleColor = accent
    val SheetMessageColor = colors.onSurface
    val SheetPromptColor = accent.copy(alpha = 0.8f)
    val InputBackground = colors.surface
    val InputBorder = accent.copy(alpha = 0.4f)
    val InputHintColor = colors.onSurfaceVariant
    val RecordButtonContainer = accent
    val RecordButtonText = colors.onPrimary
    val heroNameState = rememberTextFieldState()
    val heroName = heroNameState.text.toString()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SheetGradient, SheetTopShape)
            .border(1.dp, SheetBorder, SheetTopShape)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 24.dp,
                end = 24.dp,
                top = 14.dp,
                bottom = 28.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 5.dp)
                .background(SheetHandle, RoundedCornerShape(999.dp))
        )

        Text(
            text = stringResource(FoundationR.string.hall_of_heroes_badge),
            color = MedalBadgeText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .padding(top = 18.dp)
                .background(MedalBadgeContainer, RoundedCornerShape(999.dp))
                .border(1.dp, MedalBadgeBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )

        Image(
            painter = painterResource(R.drawable.ic_hall_of_heroes_medal),
            contentDescription = stringResource(FoundationR.string.hall_of_heroes_medal_content_description),
            modifier = Modifier
                .padding(top = 18.dp)
                .size(152.dp)
        )

        Text(
            text = stringResource(FoundationR.string.hall_of_heroes_title),
            color = SheetTitleColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 8.dp)
        )

        Text(
            text = stringResource(FoundationR.string.hall_of_heroes_message),
            color = SheetMessageColor,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .background(Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(FoundationR.string.hall_of_heroes_prompt),
                color = SheetPromptColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .height(50.dp)
                    .background(InputBackground, RoundedCornerShape(18.dp))
                    .border(1.dp, InputBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    state = heroNameState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done
                    ),
                    onKeyboardAction = KeyboardActionHandler { onRecord(heroName) },
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth(),
                    decorator = { inner ->
                        if (heroName.isEmpty()) {
                            Text(
                                text = stringResource(FoundationR.string.hall_of_heroes_name_hint),
                                color = InputHintColor,
                                fontSize = 15.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                )
            }

            Text(
                text = hint,
                color = Color(0x88FFFFFF),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .heightIn(min = 50.dp)
                .background(RecordButtonContainer, RoundedCornerShape(12.dp))
                .clickable { onRecord(heroName) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(FoundationR.string.hall_of_heroes_record_button),
                color = RecordButtonText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(64.dp))
    }
}
