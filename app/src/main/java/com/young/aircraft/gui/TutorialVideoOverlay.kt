package com.young.aircraft.gui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.young.aircraft.R
import com.young.aircraft.utils.AppLog

private const val TUTORIAL_VIDEO_ASSET = "promo/tutorial_guide.mp4"
private const val TUTORIAL_POSTER_ASSET = "promo/tutorial_poster.png"
private const val TUTORIAL_VIDEO_ASPECT_RATIO = 9f / 16f

/** The onboarding film plays once, when the player first enters level 1. */
internal fun shouldShowTutorialVideo(startLevel: Int, tutorialShown: Boolean): Boolean =
    startLevel == 1 && !tutorialShown

/**
 * Fullscreen, skippable onboarding video shown before the first level-1 run.
 * The player owns its own lifecycle, pauses while the activity is in the
 * background, and reports completion once playback ends, fails, or the user
 * taps skip. Touches outside the skip button are swallowed so the frozen game
 * underneath cannot be used.
 */
@Composable
internal fun TutorialVideoOverlay(
    onFinished: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentOnSkip by rememberUpdatedState(onSkip)
    val videoUri = remember(context) { Uri.parse("asset:///$TUTORIAL_VIDEO_ASSET") }
    val poster = remember(context) { decodeTutorialPoster(context) }
    val accent = MaterialTheme.colorScheme.primary

    val player = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            playWhenReady = true
            prepare()
        }
    }
    var finished by remember { mutableStateOf(false) }
    var firstFrameRendered by remember { mutableStateOf(false) }

    val finish: () -> Unit = remember {
        {
            if (!finished) {
                finished = true
                player.pause()
                currentOnFinished()
            }
        }
    }
    val skip: () -> Unit = remember {
        {
            if (!finished) {
                finished = true
                player.pause()
                currentOnSkip()
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finish()
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLog.w("TutorialVideo", "Tutorial video playback failed", error)
                finish()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (!finished) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Swallow every touch so the frozen game underneath cannot be used.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val (videoWidth, videoHeight) = coverVideoSize(
                    containerWidth = maxWidth.value,
                    containerHeight = maxHeight.value,
                    aspectRatio = TUTORIAL_VIDEO_ASPECT_RATIO
                )
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { player.setVideoTextureView(it) }
                    },
                    modifier = Modifier.size(
                        width = videoWidth.dp,
                        height = videoHeight.dp
                    )
                )
            }
            if (!firstFrameRendered && poster != null) {
                Image(
                    bitmap = poster,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(16.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xB3020611))
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                .clickable(onClick = skip)
                .defaultMinSize(minWidth = 72.dp, minHeight = 44.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .testTag("tutorial_video_skip"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.tutorial_video_skip),
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.5.sp
            )
        }
    }
}

private fun decodeTutorialPoster(context: Context): ImageBitmap? = runCatching {
    context.assets.open(TUTORIAL_POSTER_ASSET).use { stream ->
        BitmapFactory.decodeStream(stream)?.asImageBitmap()
    }
}.onFailure {
    AppLog.w("TutorialVideo", "Failed to decode tutorial poster", it)
}.getOrNull()
