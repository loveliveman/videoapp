package app.nexttv

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.nexttv.data.CmsCatalog
import app.nexttv.data.LocalLibrary
import app.nexttv.playback.MediaOrientation

private val cinemaColors = lightColorScheme(
    primary = Color(0xFFC9431A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF9E2D2),
    onPrimaryContainer = Color(0xFF481506),
    background = Color(0xFFFAF4E9),
    onBackground = Color(0xFF211D18),
    surface = Color(0xFFFFFCF4),
    onSurface = Color(0xFF211D18),
    surfaceVariant = Color(0xFFF1E5D3),
    onSurfaceVariant = Color(0xFF6C6153),
    secondaryContainer = Color(0xFFF9E2D2),
    onSecondaryContainer = Color(0xFF481506),
    outline = Color(0xFF8B7861),
)

class MainActivity : ComponentActivity() {
    private val model by viewModels<NextTvModel> {
        viewModelFactory {
            initializer { NextTvModel(CmsCatalog(), LocalLibrary(applicationContext)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            MaterialTheme(colorScheme = cinemaColors) {
                NextTv(model, ::setFullscreen)
            }
        }
    }

    private fun setFullscreen(active: Boolean, orientation: MediaOrientation) {
        requestedOrientation = when {
            !active -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            orientation == MediaOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            if (active) {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("首页", Icons.Outlined.Home),
    History("历史", Icons.AutoMirrored.Outlined.List),
    Favorites("收藏", Icons.Outlined.FavoriteBorder),
}

private val dockHeight = 68.dp
private val dockMargin = 16.dp

@Composable
private fun NextTv(model: NextTvModel, onFullscreen: (Boolean, MediaOrientation) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var browse by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val savedScreens = rememberSaveableStateHolder()
    val playback = state.playback

    if (playback != null) {
        var mediaOrientation by remember(playback.film.key, playback.episode?.url) {
            mutableStateOf(MediaOrientation.UNKNOWN)
        }
        BackHandler {
            if (fullscreen) fullscreen = false else model.closePlayback()
        }
        LaunchedEffect(fullscreen, mediaOrientation) {
            onFullscreen(fullscreen, mediaOrientation)
        }
        DisposableEffect(Unit) {
            onDispose { onFullscreen(false, MediaOrientation.UNKNOWN) }
        }
        PlaybackScreen(
            playback = playback,
            fullscreen = fullscreen,
            favorite = state.favorites.any { it.key == playback.film.key },
            onFullscreen = { fullscreen = !fullscreen },
            onBack = model::closePlayback,
            onFavorite = { model.toggleFavorite(playback.film) },
            onEpisode = model::selectEpisode,
            onRetry = { model.open(playback.film) },
            onProgress = { episode, position -> model.saveProgress(playback.film, episode, position) },
            onPlaybackFailed = model::fallbackPlayback,
            onMediaOrientationChanged = { mediaOrientation = it },
        )
        return
    }

    BackHandler(browse || tab != Tab.Home) {
        if (browse) browse = false else tab = Tab.Home
    }
    val showDock = !browse && WindowInsets.ime.getBottom(LocalDensity.current) == 0
    val dockClearance = if (showDock) dockHeight + dockMargin * 2 else 0.dp
    val background = MaterialTheme.colorScheme.background

    Scaffold(containerColor = background) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            Box(Modifier.fillMaxSize().background(background)) {
                savedScreens.SaveableStateProvider(if (browse) "browse" else tab.name) {
                    if (browse) {
                        BrowseScreen(state, { browse = false }, model::browse) { model.open(it) }
                    } else when (tab) {
                        Tab.Home -> HomeScreen(
                            state = state,
                            onSearch = model::search,
                            onClearSearch = model::clearSearch,
                            onSelectCategory = model::selectHomeCategory,
                            onRefresh = model::refreshHome,
                            onLoadMore = model::loadMoreHome,
                            bottomPadding = dockClearance,
                            onFilm = { model.open(it) },
                            onResume = { model.open(it.film, it) },
                        )
                        Tab.History -> HistoryScreen(state.history, dockClearance) { model.open(it.film, it) }
                        Tab.Favorites -> FavoritesScreen(state.favorites, dockClearance) { model.open(it) }
                    }
                }
            }

            if (showDock) GlassNavigation(
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = dockMargin)
                    .widthIn(max = 420.dp).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GlassNavigation(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectorPosition by animateFloatAsState(
        targetValue = selected.ordinal.toFloat(),
        animationSpec = tween(340, easing = CubicBezierEasing(0.2f, 0.9f, 0.22f, 1f)),
        label = "Tab position",
    )
    val glassBrush = remember {
        Brush.verticalGradient(listOf(Color(0xF5FFFCF5), Color(0xF0FBF3E6)))
    }
    BoxWithConstraints(
        modifier.height(dockHeight)
            .shadow(12.dp, CircleShape, ambientColor = Color(0x4D36241B), spotColor = Color(0x4D36241B))
            .clip(CircleShape)
            .background(glassBrush)
            .border(1.dp, Brush.verticalGradient(listOf(Color(0xF5FFFFFF), Color(0x40A6896E))), CircleShape)
            .selectableGroup(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val itemWidth = maxWidth / Tab.entries.size
        val bubbleSize = minOf(56.dp, itemWidth - 6.dp)
        Box(
            Modifier.offset(x = itemWidth * selectorPosition + (itemWidth - bubbleSize) / 2)
                .size(bubbleSize)
                .background(Brush.linearGradient(listOf(Color(0xFFBF5137), Color(0xFF963521))), CircleShape)
                .border(1.dp, Color(0x38FFFFFF), CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            Tab.entries.forEach { tab ->
                val active = selected == tab
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(130), label = "Tab press")
                val color by animateColorAsState(
                    if (active) Color.White else Color(0xFF45382E),
                    tween(160),
                    label = "Tab color",
                )
                Column(
                    Modifier.weight(1f).fillMaxHeight().selectable(
                        selected = active,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(tab) },
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(
                        Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(tab.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = color)
                        Text(
                            tab.label,
                            color = color,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
