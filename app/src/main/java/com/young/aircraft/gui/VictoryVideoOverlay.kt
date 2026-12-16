package com.young.aircraft.gui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.young.aircraft.utils.AppLog

private const val VICTORY_VIDEO_ASSET = "promo/victory_celebration.mp4"
private const val VICTORY_POSTER_ASSET = "promo/victory_poster.png"
private const val VICTORY_VIDEO_ASPECT_RATIO = 9f / 16f

/** Computes the center-cropped video bounds inside the given container. */
internal fun coverVideoSize(
    containerWidth: Float,
    containerHeight: Float,
    aspectRatio: Float
): Pair<Float, Float> {
    if (containerWidth <= 0f || containerHeight <= 0f || aspectRatio <= 0f) return 0f to 0f
    val containerRatio = containerWidth / containerHeight
    return if (containerRatio > aspectRatio) {
        containerWidth to (containerWidth / aspectRatio)
    } else {
        (containerHeight * aspectRatio) to containerHeight
    }
}

/**
 * Fullscreen, non-dismissible victory video shown after the final level.
 * The player owns its own lifecycle, pauses while the activity is in the
 * background, and reports completion once playback ends or fails.
 */
@Composable
internal fun VictoryVideoOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    val videoUri = remember(context) { Uri.parse("asset:///$VICTORY_VIDEO_ASSET") }
    val poster = remember(context) { decodeVictoryPoster(context) }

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

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finish()
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLog.w("VictoryVideo", "Victory video playback failed", error)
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
            // Swallow every touch so the HUD underneath cannot be used to pause or quit.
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
                aspectRatio = VICTORY_VIDEO_ASPECT_RATIO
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
}

private fun decodeVictoryPoster(context: Context): ImageBitmap? = runCatching {
    context.assets.open(VICTORY_POSTER_ASSET).use { stream ->
        BitmapFactory.decodeStream(stream)?.asImageBitmap()
    }
}.onFailure {
    AppLog.w("VictoryVideo", "Failed to decode victory poster", it)
}.getOrNull()
