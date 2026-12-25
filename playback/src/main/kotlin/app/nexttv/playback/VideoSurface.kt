package app.nexttv.playback

import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.media3.common.C
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.nexttv.domain.Episode
import java.net.URI
import kotlinx.coroutines.delay

enum class MediaOrientation {
    UNKNOWN,
    LANDSCAPE,
    PORTRAIT,
}

internal fun resolveMediaOrientation(videoSize: VideoSize): MediaOrientation {
    if (videoSize.width <= 0 || videoSize.height <= 0) return MediaOrientation.UNKNOWN
    val swapped = videoSize.unappliedRotationDegrees % 180 != 0
    val effectiveWidth = if (swapped) videoSize.height else videoSize.width
    val effectiveHeight = if (swapped) videoSize.width else videoSize.height
    return if (effectiveHeight > effectiveWidth) {
        MediaOrientation.PORTRAIT
    } else {
        MediaOrientation.LANDSCAPE
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(
    episode: Episode,
    title: String,
    resumePosition: Long,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    onBack: () -> Unit,
    onProgress: (Episode, Long) -> Unit,
    onError: (String?) -> Unit,
    onPlaybackFailed: ((Episode) -> Boolean)? = null,
    onMediaOrientationChanged: (MediaOrientation) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dataSourceFactory = remember {
        DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
    }
    val player = remember {
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }
    val save by rememberUpdatedState(onProgress)
    val reportError by rememberUpdatedState(onError)
    val reportFallback by rememberUpdatedState(onPlaybackFailed)
    val reportOrientation by rememberUpdatedState(onMediaOrientationChanged)
    val activeEpisode = remember { mutableStateOf<Episode?>(null) }
    var canSave by remember { mutableStateOf(false) }

    fun checkpoint() {
        val current = activeEpisode.value ?: return
        if (!canSave) return
        val position = if (player.playbackState == Player.STATE_ENDED) 0 else player.currentPosition
        save(current, position.coerceAtLeast(0))
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val current = activeEpisode.value
                val httpStatus = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                Log.w(
                    "NextTvPlayback",
                    "Playback failed code=${error.errorCodeName} http=${httpStatus ?: "n/a"} url=${current?.url} cause=${error.cause?.message}",
                    error,
                )
                if (current != null && reportFallback?.invoke(current) == true) {
                    return
                }
                val reason = if (httpStatus != null) "HTTP $httpStatus" else error.errorCodeName
                reportError("播放失败（$reason），请重试或选择其他剧集")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) canSave = true
                if (playbackState == Player.STATE_ENDED) checkpoint()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) checkpoint()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                reportOrientation(resolveMediaOrientation(videoSize))
            }
        }
        player.addListener(listener)
        onDispose {
            checkpoint()
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(episode) {
        checkpoint()
        canSave = false
        activeEpisode.value = episode
        reportOrientation(MediaOrientation.UNKNOWN)
        reportError(null)
        val origin = runCatching {
            val uri = URI(episode.url)
            val port = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            if (uri.scheme != null && uri.host != null) "${uri.scheme}://${uri.host}$port/" else null
        }.getOrNull()
        val headers = buildMap {
            put("Accept", "*/*")
            if (origin != null) put("Referer", origin)
        }
        dataSourceFactory.setDefaultRequestProperties(headers)
        val item = MediaItem.Builder().setUri(episode.url)
        if (episode.isHls) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        player.setMediaItem(item.build(), resumePosition)
        player.prepare()
        player.play()
        while (true) {
            delay(5_000)
            if (player.isPlaying) checkpoint()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        checkpoint()
        player.pause()
    }

    var controlsVisible by remember(episode) { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var readyToPlay by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0) }
    var duration by remember { mutableLongStateOf(0) }
    var preview by remember(episode) { mutableStateOf<Long?>(null) }
    var previousSpeed by remember(episode) { mutableStateOf<Float?>(null) }
    var sliderPosition by remember(episode) { mutableStateOf<Float?>(null) }
    val actionableControls = rememberUpdatedState(controlsVisible)

    fun restoreSpeed() {
        previousSpeed?.let(player::setPlaybackSpeed)
        previousSpeed = null
    }

    fun seekTo(target: Long) {
        player.seekTo(target)
        position = target
    }

    LaunchedEffect(player, episode) {
        while (true) {
            playing = player.isPlaying
            buffering = player.playbackState == Player.STATE_BUFFERING
            readyToPlay = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            position = player.currentPosition
            duration = player.duration.takeUnless { it == C.TIME_UNSET }?.coerceAtLeast(0) ?: 0
            delay(120)
        }
    }

    LaunchedEffect(controlsVisible, playing, preview, previousSpeed, sliderPosition != null) {
        if (controlsVisible && playing && preview == null && previousSpeed == null && sliderPosition == null) {
            delay(3_000)
            controlsVisible = false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        restoreSpeed()
    }

    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(-1, -1)
                    useController = false
                    this.player = player
                    keepScreenOn = true
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier.matchParentSize()
                .semantics { contentDescription = "视频画面" }
                .pointerInput(player, episode) {
                    detectTapGestures(
                        onTap = { controlsVisible = !actionableControls.value },
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                restoreSpeed()
                            }
                        },
                        onLongPress = {
                            if (player.isPlaying) {
                                previousSpeed = player.playbackParameters.speed
                                player.setPlaybackSpeed(2f)
                            }
                        },
                    )
                }
                .pointerInput(player, episode) {
                    var dragOffset = 0f
                    var initialPosition = 0L
                    var dragDuration = 0L
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragDuration = player.duration
                            if (dragDuration > 0 && player.isCurrentMediaItemSeekable) {
                                initialPosition = player.currentPosition
                                dragOffset = 0f
                                preview = initialPosition
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            if (preview != null) {
                                change.consume()
                                dragOffset += amount
                                val range = minOf(dragDuration, 180_000L)
                                val delta = (dragOffset / size.width * range).toLong()
                                preview = (initialPosition + delta).coerceIn(0L, dragDuration)
                            }
                        },
                        onDragEnd = {
                            preview?.let(::seekTo)
                            preview = null
                        },
                        onDragCancel = { preview = null },
                    )
                },
        )
        if (buffering) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center).size(28.dp),
            )
        }
        if (controlsVisible) {
            PlaybackControls(
                title = title,
                fullscreen = fullscreen,
                readyToPlay = readyToPlay,
                canSeek = player.isCurrentMediaItemSeekable,
                position = sliderPosition?.let { (it * duration).toLong() } ?: preview ?: position,
                duration = duration,
                onBack = onBack,
                onFullscreen = onFullscreen,
                onPlayPause = {
                    if (readyToPlay) player.pause()
                    else {
                        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                        player.play()
                    }
                },
                onScrub = { sliderPosition = it },
                onScrubFinished = {
                    sliderPosition?.let { seekTo((it * duration).toLong()) }
                    sliderPosition = null
                },
            )
        }
        val gestureLabel = preview?.let { "${playbackTime(it)} / ${playbackTime(duration)}" }
            ?: if (previousSpeed != null) "2× 播放中" else null
        if (gestureLabel != null) {
            Text(
                gestureLabel,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.align(Alignment.Center)
                    .background(Color(0xDC191612), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

private fun playbackTime(positionMs: Long): String {
    val seconds = positionMs.coerceAtLeast(0) / 1_000
    val hours = seconds / 3_600
    val minutes = (seconds / 60 % 60).toString().padStart(2, '0')
    val remainder = (seconds % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:$minutes:$remainder" else "$minutes:$remainder"
}

@Composable
private fun BoxScope.PlaybackControls(
    title: String,
    fullscreen: Boolean,
    readyToPlay: Boolean,
    canSeek: Boolean,
    position: Long,
    duration: Long,
    onBack: () -> Unit,
    onFullscreen: () -> Unit,
    onPlayPause: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
) {
    val cornerInsets = if (fullscreen) Modifier.safeDrawingPadding() else Modifier
    Box(Modifier.matchParentSize().then(cornerInsets)) {
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("‹ 返回", color = Color.White) }
            Text(
                title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
                .padding(horizontal = 12.dp),
        ) {
            if (duration > 0 && canSeek) {
                Slider(
                    value = (position.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = onScrub,
                    onValueChangeFinished = onScrubFinished,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color(0xFFFF7655),
                        inactiveTrackColor = Color(0x66FFFFFF),
                    ),
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                        .semantics { contentDescription = "播放进度" },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onPlayPause,
                ) { Text(if (readyToPlay) "暂停" else "播放", color = Color.White) }
                Text(
                    if (duration > 0) "${playbackTime(position)} / ${playbackTime(duration)}"
                    else playbackTime(position),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onFullscreen) {
                    Text(if (fullscreen) "退出全屏" else "全屏", color = Color.White)
                }
            }
        }
    }
}

@Preview(name = "播放器 · 竖屏", widthDp = 390, heightDp = 220, showBackground = true)
@Composable
private fun PortraitPlaybackPreview() {
    PlaybackControlsPreview(fullscreen = false)
}

@Preview(name = "播放器 · 横屏", widthDp = 720, heightDp = 405, showBackground = true)
@Composable
private fun LandscapePlaybackPreview() {
    PlaybackControlsPreview(fullscreen = true)
}

@Composable
private fun PlaybackControlsPreview(fullscreen: Boolean) {
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(42_000L) }
    val duration = 95_000L
    MaterialTheme {
        Box(Modifier.fillMaxSize().background(Color(0xFF211D18))) {
            PlaybackControls(
                title = "光影特集",
                fullscreen = fullscreen,
                readyToPlay = playing,
                canSeek = true,
                position = position,
                duration = duration,
                onBack = {},
                onFullscreen = {},
                onPlayPause = { playing = !playing },
                onScrub = { position = (it * duration).toLong() },
                onScrubFinished = {},
            )
        }
    }
}
