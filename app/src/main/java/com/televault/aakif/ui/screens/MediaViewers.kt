package com.televault.aakif.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.SubcomposeAsyncImage
import com.televault.aakif.backup.TeleVaultStreamDataSource
import com.televault.aakif.backup.TeleVaultStreamRegistry
import com.televault.aakif.util.Formatters
import com.televault.aakif.util.PhotoExifHelper
import com.televault.aakif.util.PhotoExifInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed class ActiveMediaViewer {
    data class Video(
        val title: String,
        val uri: Uri,
        val isTeleVaultStream: Boolean,
        val streamBackupId: String? = null
    ) : ActiveMediaViewer()

    data class PhotoGallery(
        val items: List<PhotoViewerItem>,
        val initialIndex: Int
    ) : ActiveMediaViewer()

    data class Pdf(
        val title: String,
        val file: File
    ) : ActiveMediaViewer()

    data class TextCode(
        val title: String,
        val file: File
    ) : ActiveMediaViewer()

    data class Archive(
        val title: String,
        val file: File
    ) : ActiveMediaViewer()

    data class Preparing(
        val title: String,
        val statusText: String,
        val completed: Int = 0,
        val total: Int = 1
    ) : ActiveMediaViewer()
}

data class PhotoViewerItem(
    val key: String,
    val title: String,
    val localUri: String,
    val thumbnailPath: String,
    val cloudBackupId: String,
    val sizeBytes: Long,
    val dateTakenMillis: Long,
    val isFavorite: Boolean,
    val isCloudOnly: Boolean
)

data class AudioTrackItem(
    val title: String,
    val subtitle: String,
    val uri: Uri,
    val isTeleVaultStream: Boolean,
    val streamBackupId: String? = null
)

data class AudioPlayerState(
    val title: String,
    val subtitle: String,
    val uri: Uri,
    val isTeleVaultStream: Boolean,
    val streamBackupId: String? = null,
    val queue: List<AudioTrackItem> = emptyList(),
    val currentIndex: Int = 0
)

/**
 * Full-screen Media3 ExoPlayer video dialog supporting local URIs and direct
 * TeleVault AES-256-GCM seekable cloud streaming.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoViewerDialog(
    title: String,
    uri: Uri,
    isTeleVaultStream: Boolean,
    streamBackupId: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    val initialOrientation = remember(hostActivity) {
        hostActivity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    var showControls by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var isFillMode by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var playbackErrorMessage by remember { mutableStateOf<String?>(null) }
    var doubleTapFeedback by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var userInteractionNonce by remember { mutableIntStateOf(0) }
    val speedOptions = remember { listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f) }

    val player = remember(uri, isTeleVaultStream) {
        // Tuned LoadControl for fast initial frame, instant -10s replay, and snappy seeking on streamed videos
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                10_000, // minBufferMs
                45_000, // maxBufferMs
                1_200,  // bufferForPlaybackMs (fast start)
                1_800   // bufferForPlaybackAfterRebufferMs (snappy seek recovery)
            )
            .setBackBuffer(15_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val builder = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
        if (isTeleVaultStream) {
            val dsFactory = TeleVaultStreamDataSource.Factory(context)
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
        }
        builder.build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            durationMs = player.duration.coerceAtLeast(0L)
            bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
            if (!isScrubbing) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
            delay(200L)
        }
    }

    // Auto-hide controls after 3.2s during active playback
    LaunchedEffect(showControls, isPlaying, isScrubbing, showSpeedMenu, controlsLocked, playbackErrorMessage, userInteractionNonce) {
        if (showControls && isPlaying && !isScrubbing && !showSpeedMenu && playbackErrorMessage == null) {
            delay(3_200L)
            showControls = false
        }
    }

    // Clear double-tap seek indicator after a brief animation window
    LaunchedEffect(doubleTapFeedback) {
        if (doubleTapFeedback != null) {
            delay(650L)
            doubleTapFeedback = null
        }
    }

    DisposableEffect(hostActivity) {
        onDispose {
            hostActivity?.requestedOrientation = initialOrientation
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playbackErrorMessage = null
                }
                durationMs = player.duration.coerceAtLeast(0L)
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackErrorMessage = error.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unable to play this video. Check your connection and try again."
                showControls = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
            streamBackupId?.let { TeleVaultStreamRegistry.clearSession(it) }
        }
    }

    fun seekByDelta(deltaMs: Long) {
        val maxPos = player.duration.coerceAtLeast(0L)
        val rawTarget = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        val target = if (maxPos > 0L) rawTarget.coerceAtMost(maxPos) else rawTarget
        player.seekTo(target)
        positionMs = target
        userInteractionNonce++
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { containerWidthPx = it.width }
                .pointerInput(controlsLocked, containerWidthPx) {
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                            if (showControls) userInteractionNonce++
                        },
                        onDoubleTap = { offset ->
                            if (!controlsLocked && containerWidthPx > 0) {
                                val isForward = offset.x >= containerWidthPx * 0.5f
                                seekByDelta(if (isForward) 10_000L else -10_000L)
                                val prev = doubleTapFeedback
                                val count = if (prev != null && prev.first == isForward) prev.second + 10 else 10
                                doubleTapFeedback = isForward to count
                            }
                        }
                    )
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        keepScreenOn = true
                        resizeMode = if (isFillMode) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { view ->
                    view.resizeMode = if (isFillMode) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                },
                modifier = Modifier.fillMaxSize()
            )

            // Double-tap seek feedback badges (-10s / +10s)
            AnimatedVisibility(
                visible = doubleTapFeedback != null && doubleTapFeedback?.first == false,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 36.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Text("-${doubleTapFeedback?.second ?: 10}s", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
            AnimatedVisibility(
                visible = doubleTapFeedback != null && doubleTapFeedback?.first == true,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 36.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("+${doubleTapFeedback?.second ?: 10}s", color = Color.White, fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.Forward10, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }

            // Center buffering spinner
            if (isBuffering && playbackErrorMessage == null) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                )
            }

            // Playback error recovery overlay
            if (playbackErrorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Playback error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Playback Interrupted",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = playbackErrorMessage.orEmpty(),
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                playbackErrorMessage = null
                                isBuffering = true
                                player.prepare()
                                player.playWhenReady = true
                            },
                            modifier = Modifier.testTag("video_error_retry")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry Playback")
                        }
                    }
                }
            }

            // Floating unlock pill when controls are locked
            AnimatedVisibility(
                visible = showControls && controlsLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    IconButton(
                        onClick = {
                            controlsLocked = false
                            userInteractionNonce++
                        },
                        modifier = Modifier.testTag("video_unlock_controls")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Unlock controls", tint = Color.White)
                    }
                }
            }

            // Top bar overlay
            AnimatedVisibility(
                visible = showControls && !controlsLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.76f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("video_viewer_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close video", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isTeleVaultStream) {
                            Text(
                                text = "Encrypted stream • Fast buffering",
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            controlsLocked = true
                            showSpeedMenu = false
                        },
                        modifier = Modifier.testTag("video_lock_controls")
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = "Lock controls", tint = Color.White)
                    }
                    Box {
                        val speedLabel = if (playbackSpeed == 1f) "1x" else "${playbackSpeed.toString().trimEnd('0').trimEnd('.')}x"
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    showSpeedMenu = true
                                    userInteractionNonce++
                                }
                                .testTag("video_speed_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 52.dp, height = 48.dp)
                            ) {
                                Text(
                                    text = speedLabel,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showSpeedMenu,
                            onDismissRequest = { showSpeedMenu = false }
                        ) {
                            speedOptions.forEach { speed ->
                                val label = if (speed == 1f) "1x (Normal)" else "${speed.toString().trimEnd('0').trimEnd('.')}x"
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (speed == playbackSpeed) FontWeight.Bold else FontWeight.Normal,
                                            color = if (speed == playbackSpeed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        playbackSpeed = speed
                                        player.setPlaybackSpeed(speed)
                                        showSpeedMenu = false
                                        userInteractionNonce++
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Center Play/Pause & Skip Controls
            AnimatedVisibility(
                visible = showControls && !controlsLocked && !isBuffering && playbackErrorMessage == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    IconButton(
                        onClick = { seekByDelta(-10_000L) },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("video_seek_back_10")
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    IconButton(
                        onClick = {
                            if (player.isPlaying) player.pause() else player.play()
                            userInteractionNonce++
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f))
                            .testTag("video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(
                        onClick = { seekByDelta(10_000L) },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("video_seek_forward_10")
                    ) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }

            // Bottom Scrubbing Seek Bar with Live Buffered Track & Preview Timestamp
            AnimatedVisibility(
                visible = showControls && !controlsLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val safeDuration = durationMs.coerceAtLeast(1L)
                val displayPositionMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
                val sliderValue = if (durationMs > 0L) {
                    (displayPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val bufferedFraction = if (durationMs > 0L) {
                    (bufferedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    // Floating scrub preview timestamp
                    AnimatedVisibility(
                        visible = isScrubbing && durationMs > 0L,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = formatPlaybackMs(displayPositionMs),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LinearProgressIndicator(
                            progress = { bufferedFraction },
                            color = Color.White.copy(alpha = 0.45f),
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Slider(
                            value = sliderValue,
                            enabled = durationMs > 0L,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubFraction = frac
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    val target = (scrubFraction * durationMs).toLong()
                                    player.seekTo(target)
                                    positionMs = target
                                }
                                isScrubbing = false
                                userInteractionNonce++
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_seek_slider")
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = "${formatPlaybackMs(displayPositionMs)} / ${if (durationMs > 0L) formatPlaybackMs(durationMs) else "--:--"}",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                isFillMode = !isFillMode
                                userInteractionNonce++
                            },
                            modifier = Modifier.testTag("video_resize_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = if (isFillMode) "Fit video" else "Fill screen",
                                tint = if (isFillMode) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                val nextLandscape = !isLandscape
                                isLandscape = nextLandscape
                                hostActivity?.requestedOrientation = if (nextLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                }
                                userInteractionNonce++
                            },
                            modifier = Modifier.testTag("video_fullscreen_toggle")
                        ) {
                            Icon(
                                imageVector = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isLandscape) "Exit landscape" else "Landscape fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun formatPlaybackMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, secs) else "%d:%02d".format(mins, secs)
}

/**
 * Persistent audio mini-player bar with expandable full-controls sheet:
 * - Scrubbing seek Slider + buffering indicator
 * - Playback speed selector (0.5x – 2.0x)
 * - Repeat-One toggle + Sleep Timer (15m / 30m / 60m)
 * - Previous / -10s / Play-Pause / +10s / Next & Up-Next queue
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun AudioMiniPlayerBar(
    audio: AudioPlayerState,
    onSelectQueueTrack: (Int) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(audio.uri) { mutableStateOf(true) }
    var isBuffering by remember(audio.uri) { mutableStateOf(false) }
    var positionMs by remember(audio.uri) { mutableLongStateOf(0L) }
    var durationMs by remember(audio.uri) { mutableLongStateOf(0L) }
    var showFullSheet by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var repeatOne by remember { mutableStateOf(false) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepRemainingSec by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val hasQueue = audio.queue.size > 1
    val canPrev = hasQueue && audio.currentIndex > 0
    val canNext = hasQueue && audio.currentIndex < audio.queue.lastIndex

    val player = remember(audio.uri, audio.isTeleVaultStream) {
        val builder = ExoPlayer.Builder(context)
        if (audio.isTeleVaultStream) {
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(TeleVaultStreamDataSource.Factory(context)))
        }
        builder.build().apply {
            setMediaItem(MediaItem.fromUri(audio.uri))
            repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            setPlaybackSpeed(playbackSpeed)
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(repeatOne, player) {
        player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(playbackSpeed, player) {
        player.setPlaybackSpeed(playbackSpeed)
    }

    LaunchedEffect(sleepTimerMinutes) {
        if (sleepTimerMinutes <= 0) {
            sleepRemainingSec = 0L
        } else {
            sleepRemainingSec = sleepTimerMinutes * 60L
            while (sleepRemainingSec > 0L) {
                delay(1000L)
                sleepRemainingSec = (sleepRemainingSec - 1L).coerceAtLeast(0L)
            }
            if (player.isPlaying) {
                player.pause()
            }
            sleepTimerMinutes = 0
        }
    }

    LaunchedEffect(player, hasQueue, audio.currentIndex) {
        while (true) {
            isPlaying = player.isPlaying
            isBuffering = player.playbackState == Player.STATE_BUFFERING
            durationMs = player.duration.coerceAtLeast(0L)
            if (!isScrubbing) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
            if (player.playbackState == Player.STATE_ENDED && !repeatOne && canNext) {
                onSelectQueueTrack(audio.currentIndex + 1)
                break
            }
            delay(350L)
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
            audio.streamBackupId?.let { TeleVaultStreamRegistry.clearSession(it) }
        }
    }

    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    if (showFullSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val speedOptions = remember { listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f) }
        val sleepOptions = remember { listOf(0, 15, 30, 60) }

        ModalBottomSheet(
            onDismissRequest = { showFullSheet = false },
            sheetState = sheetState
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = audio.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = audio.subtitle + if (audio.isTeleVaultStream) " • Encrypted Stream" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showFullSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Minimize player")
                    }
                }

                // Scrubbable Timeline
                val safeDur = durationMs.coerceAtLeast(1L)
                val displayPos = if (isScrubbing) (scrubFraction * safeDur).toLong() else positionMs
                val sliderVal = if (durationMs > 0L) (displayPos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f

                Column {
                    Slider(
                        value = sliderVal,
                        enabled = durationMs > 0L,
                        onValueChange = { frac ->
                            isScrubbing = true
                            scrubFraction = frac
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) {
                                val target = (scrubFraction * durationMs).toLong()
                                player.seekTo(target)
                                positionMs = target
                            }
                            isScrubbing = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audio_full_seek_slider")
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(formatMediaDuration(displayPos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (sleepRemainingSec > 0L) {
                            val m = sleepRemainingSec / 60L
                            val s = sleepRemainingSec % 60L
                            Text("Sleep in %d:%02d".format(m, s), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(formatMediaDuration(durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Transport Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        enabled = canPrev,
                        onClick = { onSelectQueueTrack(audio.currentIndex - 1) },
                        modifier = Modifier.testTag("audio_full_prev")
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track")
                    }
                    IconButton(
                        onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) }
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds")
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable { if (player.isPlaying) player.pause() else player.play() }
                            .testTag("audio_full_play_pause")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            val maxPos = player.duration.coerceAtLeast(0L)
                            val target = player.currentPosition + 10_000L
                            player.seekTo(if (maxPos > 0L) target.coerceAtMost(maxPos) else target)
                        }
                    ) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds")
                    }
                    IconButton(
                        enabled = canNext,
                        onClick = { onSelectQueueTrack(audio.currentIndex + 1) },
                        modifier = Modifier.testTag("audio_full_next")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next track")
                    }
                }

                // Speed, Repeat, Sleep Timer Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    var showSpeedMenu by remember { mutableStateOf(false) }
                    Box {
                        val spLabel = if (playbackSpeed == 1f) "1x" else "${playbackSpeed.toString().trimEnd('0').trimEnd('.')}x"
                        FilterChip(
                            selected = playbackSpeed != 1f,
                            onClick = { showSpeedMenu = true },
                            leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("Speed $spLabel") },
                            modifier = Modifier.testTag("audio_speed_chip")
                        )
                        DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                            speedOptions.forEach { sp ->
                                DropdownMenuItem(
                                    text = { Text("${sp.toString().trimEnd('0').trimEnd('.')}x") },
                                    onClick = {
                                        playbackSpeed = sp
                                        showSpeedMenu = false
                                    }
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = repeatOne,
                        onClick = { repeatOne = !repeatOne },
                        leadingIcon = { Icon(Icons.Rounded.RepeatOne, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("Loop") },
                        modifier = Modifier.testTag("audio_repeat_chip")
                    )

                    var showSleepMenu by remember { mutableStateOf(false) }
                    Box {
                        FilterChip(
                            selected = sleepTimerMinutes > 0,
                            onClick = { showSleepMenu = true },
                            leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text(if (sleepTimerMinutes > 0) "${sleepTimerMinutes}m" else "Sleep") },
                            modifier = Modifier.testTag("audio_sleep_chip")
                        )
                        DropdownMenu(expanded = showSleepMenu, onDismissRequest = { showSleepMenu = false }) {
                            sleepOptions.forEach { mins ->
                                DropdownMenuItem(
                                    text = { Text(if (mins == 0) "Off" else "$mins minutes") },
                                    onClick = {
                                        sleepTimerMinutes = mins
                                        showSleepMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (hasQueue) {
                    Text(
                        text = "Up Next (${audio.queue.size} tracks)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        itemsIndexed(audio.queue, key = { i, item -> "${i}_${item.uri}" }) { idx, track ->
                            val isCurrent = idx == audio.currentIndex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectQueueTrack(idx) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCurrent) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .clickable { showFullSheet = true }
    ) {
        Column {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.secondaryContainer
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${audio.subtitle} • ${formatMediaDuration(positionMs)} / ${formatMediaDuration(durationMs)}" +
                            if (playbackSpeed != 1f) " • ${playbackSpeed}x" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (canNext) {
                    IconButton(onClick = { onSelectQueueTrack(audio.currentIndex + 1) }) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (player.isPlaying) player.pause() else player.play()
                    },
                    modifier = Modifier.testTag("audio_mini_play_pause")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                IconButton(
                    onClick = { showFullSheet = true },
                    modifier = Modifier.testTag("audio_mini_expand")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandLess,
                        contentDescription = "Expand audio player",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("audio_mini_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close audio player",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

/**
 * Pure zoom & pan math helpers for [PhotoViewerDialog], enabling focal double-tap zoom
 * and centroid-anchored pinch-to-zoom without clipping outside image bounds.
 */
internal object PhotoZoomTransformMath {
    fun clampOffset(
        offset: Offset,
        scale: Float,
        containerWidth: Float,
        containerHeight: Float
    ): Offset {
        if (scale <= 1.02f || containerWidth <= 0f || containerHeight <= 0f) return Offset.Zero
        val maxPanX = (containerWidth * (scale - 1f)) / 2f
        val maxPanY = (containerHeight * (scale - 1f)) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxPanX, maxPanX),
            y = offset.y.coerceIn(-maxPanY, maxPanY)
        )
    }

    fun computeDoubleTapTarget(
        currentScale: Float,
        tapOffset: Offset,
        containerWidth: Float,
        containerHeight: Float,
        zoomInScale: Float = 2.5f
    ): Pair<Float, Offset> {
        if (currentScale > 1.15f) return 1f to Offset.Zero
        val cx = containerWidth / 2f
        val cy = containerHeight / 2f
        val raw = Offset(
            x = (cx - tapOffset.x) * (zoomInScale - 1f),
            y = (cy - tapOffset.y) * (zoomInScale - 1f)
        )
        return zoomInScale to clampOffset(raw, zoomInScale, containerWidth, containerHeight)
    }

    fun computePinchPanTransform(
        currentScale: Float,
        currentOffset: Offset,
        zoomChange: Float,
        panChange: Offset,
        centroid: Offset,
        containerWidth: Float,
        containerHeight: Float,
        minScale: Float = 1f,
        maxScale: Float = 4.5f
    ): Pair<Float, Offset> {
        val nextScale = (currentScale * zoomChange).coerceIn(minScale, maxScale)
        if (nextScale <= 1.01f) return 1f to Offset.Zero
        val scaleFactor = if (currentScale > 0f) nextScale / currentScale else 1f
        val cx = containerWidth / 2f
        val cy = containerHeight / 2f
        val centroidFromCenter = Offset(centroid.x - cx, centroid.y - cy)
        val rawOffset = Offset(
            x = currentOffset.x * scaleFactor + centroidFromCenter.x * (1f - scaleFactor) + panChange.x,
            y = currentOffset.y * scaleFactor + centroidFromCenter.y * (1f - scaleFactor) + panChange.y
        )
        return nextScale to clampOffset(rawOffset, nextScale, containerWidth, containerHeight)
    }
}

/**
 * Full-screen swipeable Photo Viewer with silky HorizontalPager paging,
 * focal double-tap & pinch zoom, collapsible gradient overlays,
 * and an inline translucent EXIF information overlay + full metadata sheet.
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoViewerDialog(
    items: List<PhotoViewerItem>,
    initialIndex: Int,
    onToggleFavorite: (PhotoViewerItem) -> Unit,
    onDownloadCloudItem: (PhotoViewerItem) -> Unit,
    onRequestOriginalHd: (PhotoViewerItem, onLoaded: (String) -> Unit, onError: (String) -> Unit) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })
    var showControls by remember { mutableStateOf(true) }
    var showExifOverlay by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var currentPageZoomed by remember { mutableStateOf(false) }
    var currentPageScale by remember { mutableFloatStateOf(1f) }
    var resetZoomSignal by remember { mutableIntStateOf(0) }
    val favoriteOverrides = remember { mutableStateMapOf<String, Boolean>() }
    val resolvedOriginalUris = remember { mutableStateMapOf<String, String>() }
    val loadingOriginalKeys = remember { mutableStateMapOf<String, Boolean>() }
    val originalErrorKeys = remember { mutableStateMapOf<String, String>() }

    fun triggerOriginalLoad(target: PhotoViewerItem, force: Boolean = false) {
        if (target.localUri.isNotBlank() || target.cloudBackupId.isBlank()) return
        if (!force && (resolvedOriginalUris.containsKey(target.key) || loadingOriginalKeys[target.key] == true)) return
        loadingOriginalKeys[target.key] = true
        originalErrorKeys.remove(target.key)
        onRequestOriginalHd(
            target,
            { originalUri ->
                resolvedOriginalUris[target.key] = originalUri
                loadingOriginalKeys[target.key] = false
                originalErrorKeys.remove(target.key)
            },
            { err ->
                loadingOriginalKeys[target.key] = false
                originalErrorKeys[target.key] = err
            }
        )
    }

    LaunchedEffect(pagerState.currentPage, items) {
        val current = items.getOrNull(pagerState.currentPage)
        if (current != null && current.localUri.isBlank() && current.cloudBackupId.isNotBlank()) {
            triggerOriginalLoad(current)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("photo_lightbox_dialog")
        ) {
            if (items.isNotEmpty()) {
                HorizontalPager(
                    state = pagerState,
                    key = { items[it].key },
                    beyondViewportPageCount = 1,
                    userScrollEnabled = !currentPageZoomed,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("photo_lightbox_pager")
                ) { page ->
                    val item = items[page]
                    var scale by remember(item.key) { mutableFloatStateOf(1f) }
                    var offset by remember(item.key) { mutableStateOf(Offset.Zero) }
                    var containerSize by remember(item.key) { mutableStateOf(IntSize.Zero) }
                    var activeAnimJob by remember(item.key) { mutableStateOf<Job?>(null) }

                    fun animateTransformTo(targetScale: Float, targetOffset: Offset) {
                        activeAnimJob?.cancel()
                        val startScale = scale
                        val startOffset = offset
                        activeAnimJob = scope.launch {
                            val anim = Animatable(0f)
                            anim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                    dampingRatio = Spring.DampingRatioNoBouncy
                                )
                            ) {
                                scale = lerp(startScale, targetScale, value)
                                offset = Offset(
                                    x = lerp(startOffset.x, targetOffset.x, value),
                                    y = lerp(startOffset.y, targetOffset.y, value)
                                )
                                if (pagerState.currentPage == page) {
                                    currentPageScale = scale
                                    currentPageZoomed = scale > 1.03f
                                }
                            }
                            if (pagerState.currentPage == page) {
                                currentPageScale = targetScale
                                currentPageZoomed = targetScale > 1.03f
                            }
                        }
                    }

                    LaunchedEffect(pagerState.currentPage, resetZoomSignal) {
                        if (pagerState.currentPage != page && scale > 1f) {
                            activeAnimJob?.cancel()
                            scale = 1f
                            offset = Offset.Zero
                        } else if (pagerState.currentPage == page && resetZoomSignal > 0 && scale > 1.02f) {
                            animateTransformTo(1f, Offset.Zero)
                        } else if (pagerState.currentPage == page) {
                            currentPageScale = scale
                            currentPageZoomed = scale > 1.03f
                        }
                    }

                    val resolvedUri = resolvedOriginalUris[item.key].orEmpty()
                    val fullResUri = item.localUri.ifBlank { resolvedUri }
                    val hasThumb = item.thumbnailPath.isNotBlank() && File(item.thumbnailPath).exists()
                    val isLoadingHd = loadingOriginalKeys[item.key] == true

                    val activeModel: Any = when {
                        fullResUri.isNotBlank() -> Uri.parse(fullResUri)
                        hasThumb -> File(item.thumbnailPath)
                        item.thumbnailPath.isNotBlank() -> File(item.thumbnailPath)
                        else -> ""
                    }
                    val isShowingFullRes = fullResUri.isNotBlank()

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { containerSize = it }
                            .pointerInput(item.key) {
                                detectTapGestures(
                                    onTap = { showControls = !showControls },
                                    onDoubleTap = { tap ->
                                        val (targetScale, targetOffset) = PhotoZoomTransformMath.computeDoubleTapTarget(
                                            currentScale = scale,
                                            tapOffset = tap,
                                            containerWidth = containerSize.width.toFloat(),
                                            containerHeight = containerSize.height.toFloat()
                                        )
                                        animateTransformTo(targetScale, targetOffset)
                                    }
                                )
                            }
                            .pointerInput(item.key) {
                                // Only intercept pan/pinch when multi-touch or already zoomed so HorizontalPager handles 1x swipe smoothly!
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pointerCount = event.changes.count { it.pressed }
                                        val zoomed = scale > 1.03f
                                        if (pointerCount >= 2 || zoomed) {
                                            activeAnimJob?.cancel()
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val centroid = event.calculateCentroid(useCurrent = false)
                                            val fallbackCenter = Offset(
                                                containerSize.width / 2f,
                                                containerSize.height / 2f
                                            )
                                            val (nextScale, nextOffset) = PhotoZoomTransformMath.computePinchPanTransform(
                                                currentScale = scale,
                                                currentOffset = offset,
                                                zoomChange = zoomChange,
                                                panChange = panChange,
                                                centroid = if (centroid == Offset.Unspecified) fallbackCenter else centroid,
                                                containerWidth = containerSize.width.toFloat(),
                                                containerHeight = containerSize.height.toFloat()
                                            )
                                            scale = nextScale
                                            offset = nextOffset
                                            if (pagerState.currentPage == page) {
                                                currentPageScale = nextScale
                                                currentPageZoomed = nextScale > 1.03f
                                            }
                                            event.changes.forEach { if (it.position != it.previousPosition) it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })

                                    if (scale in 1.001f..1.05f) {
                                        animateTransformTo(1f, Offset.Zero)
                                    }
                                }
                            }
                    ) {
                        val transformMod = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }

                        // Always paint cached low-res thumbnail behind while Ultra HD original downloads/crossfades in
                        if (hasThumb && !isShowingFullRes) {
                            SubcomposeAsyncImage(
                                model = File(item.thumbnailPath),
                                contentDescription = item.title,
                                contentScale = ContentScale.Fit,
                                modifier = transformMod
                            )
                        }

                        Crossfade(
                            targetState = if (isShowingFullRes) fullResUri else if (hasThumb) item.thumbnailPath else "",
                            label = "photo_progressive_hd"
                        ) { target ->
                            val targetModel: Any = when {
                                target.startsWith("content://") || target.startsWith("file://") -> Uri.parse(target)
                                target.isNotBlank() -> File(target)
                                else -> activeModel
                            }
                            SubcomposeAsyncImage(
                                model = targetModel,
                                contentDescription = item.title,
                                contentScale = ContentScale.Fit,
                                loading = {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        if (hasThumb) {
                                            SubcomposeAsyncImage(
                                                model = File(item.thumbnailPath),
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                color = Color.White.copy(alpha = 0.8f),
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(36.dp)
                                            )
                                        }
                                    }
                                },
                                error = {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BrokenImage,
                                            contentDescription = "Unable to load image",
                                            tint = Color.White.copy(alpha = 0.55f),
                                            modifier = Modifier.size(48.dp)
                                        )
                                    }
                                },
                                modifier = transformMod
                            )
                        }

                        // Subtle center indicator only when upgrading from low-quality preview with no local thumb
                        if (isLoadingHd && !hasThumb && !isShowingFullRes) {
                            CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.85f),
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }

                val currentRaw = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
                val isFav = favoriteOverrides[currentRaw.key] ?: currentRaw.isFavorite
                val current = currentRaw.copy(isFavorite = isFav)

                var exifInfo by remember(current.key) { mutableStateOf<PhotoExifInfo?>(null) }
                LaunchedEffect(current.key) {
                    exifInfo = withContext(Dispatchers.IO) {
                        PhotoExifHelper.readPhotoExifInfo(
                            context = context,
                            localUri = current.localUri,
                            fallbackPath = current.thumbnailPath
                        )
                    }
                }

                // Top gradient overlay bar
                AnimatedVisibility(
                    visible = showControls,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.78f),
                                        Color.Black.copy(alpha = 0.38f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("photo_lightbox_close_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close photo viewer", tint = Color.White)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = current.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitleText = buildString {
                                    append("${pagerState.currentPage + 1} / ${items.size}")
                                    if (current.sizeBytes > 0L) append(" • ${Formatters.formatBytes(current.sizeBytes)}")
                                    exifInfo?.resolutionLabel?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                                }
                                Text(
                                    text = subtitleText,
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { showExifOverlay = !showExifOverlay },
                                modifier = Modifier.testTag("photo_lightbox_info_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = if (showExifOverlay) "Hide EXIF overlay" else "Show EXIF overlay",
                                    tint = if (showExifOverlay) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                        }

                        // Quality badge pill (Google Photos style: Preview -> Loading Ultra HD... -> Original HD)
                        val curResolved = resolvedOriginalUris[current.key].orEmpty()
                        val curHasFullRes = current.localUri.isNotBlank() || curResolved.isNotBlank()
                        val curLoadingHd = loadingOriginalKeys[current.key] == true
                        val curError = originalErrorKeys[current.key].orEmpty()
                        if (current.cloudBackupId.isNotBlank() || curLoadingHd || curError.isNotBlank()) {
                            val badgeLabel = when {
                                curLoadingHd -> "Loading Ultra HD..."
                                curHasFullRes -> "Original HD"
                                curError.isNotBlank() -> "Preview • Tap for HD"
                                else -> "Cloud Preview"
                            }
                            val badgeColor = when {
                                curHasFullRes && !curLoadingHd -> Color(0xFF16A34A).copy(alpha = 0.82f)
                                curError.isNotBlank() -> Color(0xFFDC2626).copy(alpha = 0.82f)
                                else -> Color.Black.copy(alpha = 0.62f)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = !curHasFullRes && !curLoadingHd) {
                                        triggerOriginalLoad(current, force = true)
                                    }
                                    .testTag("photo_quality_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    if (curLoadingHd) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (curHasFullRes) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = badgeLabel,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (currentPageZoomed) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.68f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(top = 4.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { resetZoomSignal++ }
                                    .testTag("photo_zoom_reset_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ZoomOutMap,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${String.format(java.util.Locale.US, "%.1f", currentPageScale)}× • Tap to reset",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom container: Translucent EXIF Info Overlay + Quick-Action Bar
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    AnimatedVisibility(
                        visible = showControls && showExifOverlay,
                        enter = slideInVertically { it / 2 } + fadeIn(),
                        exit = slideOutVertically { it / 2 } + fadeOut()
                    ) {
                        PhotoExifOverlayCard(
                            item = current,
                            exifInfo = exifInfo,
                            onOpenFullSheet = { showInfoSheet = true },
                            onDismissOverlay = { showExifOverlay = false },
                            modifier = Modifier
                                .padding(horizontal = 14.dp)
                                .testTag("photo_exif_overlay")
                        )
                    }

                    AnimatedVisibility(
                        visible = showControls,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.55f),
                                            Color.Black.copy(alpha = 0.84f)
                                        )
                                    )
                                )
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    favoriteOverrides[current.key] = !isFav
                                    onToggleFavorite(current)
                                },
                                modifier = Modifier.testTag("photo_lightbox_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFav) "Remove favorite" else "Favorite",
                                    tint = if (isFav) Color(0xFFFF4D6D) else Color.White
                                )
                            }
                            if (current.cloudBackupId.isNotBlank()) {
                                IconButton(
                                    onClick = { onDownloadCloudItem(current) },
                                    modifier = Modifier.testTag("photo_lightbox_download_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Download from cloud", tint = Color.White)
                                }
                            }
                            IconButton(
                                onClick = { showExifOverlay = !showExifOverlay },
                                modifier = Modifier.testTag("photo_lightbox_exif_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = if (showExifOverlay) "Hide EXIF overlay" else "Show EXIF overlay",
                                    tint = if (showExifOverlay) MaterialTheme.colorScheme.primary else Color.White
                                )
                            }
                        }
                    }
                }

                // Full Metadata Bottom Sheet (when user taps "Details" on the EXIF overlay)
                if (showInfoSheet) {
                    ModalBottomSheet(
                        onDismissRequest = { showInfoSheet = false },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 28.dp)
                                .testTag("photo_exif_sheet")
                        ) {
                            Text(
                                text = current.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = exifInfo?.dateCaptured?.takeIf { it.isNotBlank() }
                                    ?: Formatters.formatTimestamp(current.dateTakenMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider()

                            val ex = exifInfo
                            if (ex != null && (ex.cameraMakeModel.isNotBlank() || ex.exposureSummary.isNotBlank() || ex.resolutionLabel.isNotBlank())) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        if (ex.cameraMakeModel.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.CameraAlt,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Column {
                                                    Text(ex.cameraMakeModel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                    if (ex.lensModel.isNotBlank()) {
                                                        Text(ex.lensModel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                        if (ex.resolutionLabel.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.PhotoSizeSelectLarge,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "${ex.resolutionLabel} • ${ex.megapixelsLabel} • ${Formatters.formatBytes(current.sizeBytes)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        if (ex.exposureSummary.isNotBlank()) {
                                            Text(
                                                text = ex.exposureSummary,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (ex.latitude != null && ex.longitude != null) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.LocationOn,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = String.format(java.util.Locale.US, "%.5f, %.5f", ex.latitude, ex.longitude),
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "File Size: ${Formatters.formatBytes(current.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (current.isCloudOnly || current.cloudBackupId.isNotBlank()) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        current.isCloudOnly -> "Stored in Telegram Saved Messages (Cloud-Only)"
                                        current.cloudBackupId.isNotBlank() -> "On Device + Encrypted Cloud Backup"
                                        else -> "On Device only"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (current.cloudBackupId.isNotBlank()) {
                                Text(
                                    text = "Backup ID: ${current.cloudBackupId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoExifOverlayCard(
    item: PhotoViewerItem,
    exifInfo: PhotoExifInfo?,
    onOpenFullSheet: () -> Unit,
    onDismissOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xE011141A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = Color(0xFF8AB4F8),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = exifInfo?.cameraMakeModel?.takeIf { it.isNotBlank() } ?: "Photo EXIF Info",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val lensOrDate = exifInfo?.lensModel?.takeIf { it.isNotBlank() }
                        ?: exifInfo?.dateCaptured?.takeIf { it.isNotBlank() }
                        ?: Formatters.formatTimestamp(item.dateTakenMillis)
                    Text(
                        text = lensOrDate,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onOpenFullSheet,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("photo_exif_more_details_button")
                ) {
                    Text("Details", color = Color(0xFF8AB4F8), fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onDismissOverlay) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Hide EXIF overlay",
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            val exposureTokens = listOfNotNull(
                exifInfo?.aperture?.takeIf { it.isNotBlank() },
                exifInfo?.shutterSpeed?.takeIf { it.isNotBlank() },
                exifInfo?.iso?.takeIf { it.isNotBlank() },
                exifInfo?.focalLength?.takeIf { it.isNotBlank() }
            )
            if (exposureTokens.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 8.dp)
                ) {
                    exposureTokens.forEach { token ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        ) {
                            Text(
                                text = token,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            val dimsLine = buildString {
                exifInfo?.resolutionLabel?.takeIf { it.isNotBlank() }?.let { append(it) }
                exifInfo?.megapixelsLabel?.takeIf { it.isNotBlank() }?.let {
                    if (isNotEmpty()) append(" • ")
                    append(it)
                }
                if (item.sizeBytes > 0L) {
                    if (isNotEmpty()) append(" • ")
                    append(Formatters.formatBytes(item.sizeBytes))
                }
            }
            if (dimsLine.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoSizeSelectLarge,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = dimsLine,
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (exifInfo?.dateCaptured?.isNotBlank() == true && exifInfo.lensModel.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = exifInfo.dateCaptured,
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (exifInfo?.latitude != null && exifInfo.longitude != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = Color(0xFF81C995),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = String.format(java.util.Locale.US, "%.5f, %.5f", exifInfo.latitude, exifInfo.longitude),
                        color = Color.White.copy(alpha = 0.84f),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}



@Composable
fun PreparingViewerDialog(
    title: String,
    statusText: String,
    completed: Int,
    total: Int,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                CircularProgressIndicator()
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (total > 0) {
                    LinearProgressIndicator(
                        progress = { (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

fun formatMediaDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val hrs = min / 60L
    return if (hrs > 0) "%d:%02d:%02d".format(hrs, min % 60L, sec) else "%d:%02d".format(min, sec)
}
