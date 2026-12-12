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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.nexttv.data.CmsCatalog
import app.nexttv.data.LocalLibrary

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

    private fun setFullscreen(active: Boolean) {
        requestedOrientation = if (active) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
    Direct("直链", Icons.Outlined.PlayArrow),
    History("历史", Icons.AutoMirrored.Outlined.List),
    Favorites("收藏", Icons.Outlined.FavoriteBorder),
    Settings("设置", Icons.Outlined.Settings),
}

private val dockHeight = 68.dp
private val dockMargin = 16.dp

@Composable
private fun NextTv(model: NextTvModel, onFullscreen: (Boolean) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var browse by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val savedScreens = rememberSaveableStateHolder()
    val playback = state.playback

    if (playback != null) {
        BackHandler {
            if (fullscreen) fullscreen = false else model.closePlayback()
        }
        DisposableEffect(fullscreen) {
            onFullscreen(fullscreen)
            onDispose { if (fullscreen) onFullscreen(false) }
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
        )
        return
    }

    BackHandler(browse || tab != Tab.Home) {
        if (browse) browse = false else tab = Tab.Home
    }
    val showDock = !browse && WindowInsets.ime.getBottom(LocalDensity.current) == 0
    val dockClearance = if (showDock) dockHeight + dockMargin * 2 else 0.dp
    val backdrop = rememberGraphicsLayer()
    val background = MaterialTheme.colorScheme.background
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && showDock

    Scaffold(containerColor = background) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            val pageModifier = Modifier.fillMaxSize().background(background)
            Box(
                if (canBlur) pageModifier.drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(backdrop)
                } else pageModifier,
            ) {
                savedScreens.SaveableStateProvider(if (browse) "browse" else tab.name) {
                    if (browse) {
                        BrowseScreen(state, { browse = false }, model::browse) { model.open(it) }
                    } else when (tab) {
                        Tab.Home -> HomeScreen(
                            state, model::search,
                            bottomPadding = dockClearance,
                            onBrowse = { browse = true },
                            onFilm = { model.open(it) },
                            onResume = { model.open(it.film, it) },
                        )
                        Tab.Direct -> DirectScreen(dockClearance, model::direct)
                        Tab.History -> HistoryScreen(state.history, dockClearance) { model.open(it.film, it) }
                        Tab.Favorites -> FavoritesScreen(state.favorites, dockClearance) { model.open(it) }
                        Tab.Settings -> SettingsScreen(state.sources, model::saveSource, model::removeSource, dockClearance)
                    }
                }
            }

            if (showDock) GlassNavigation(
                selected = tab,
                onSelect = { tab = it },
                backdrop = backdrop.takeIf { canBlur },
                background = background,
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
    backdrop: GraphicsLayer?,
    background: Color,
    modifier: Modifier = Modifier,
) {
    val blurred = rememberGraphicsLayer()
    val selectorPosition by animateFloatAsState(
        targetValue = selected.ordinal.toFloat(),
        animationSpec = tween(340, easing = CubicBezierEasing(0.2f, 0.9f, 0.22f, 1f)),
        label = "Tab position",
    )
    val tint = if (backdrop != null) {
        listOf(Color(0xB8FFFAF0), Color(0xD4FFF7EA))
    } else {
        listOf(Color(0xECFFFAF0), Color(0xF2FFF7EA))
    }
    val glass = Modifier.drawWithCache {
        val radius = 16.dp.toPx()
        val overscan = (radius * 2).toInt()
        val bottomMargin = dockMargin.roundToPx()
        val wash = Brush.verticalGradient(tint)
        if (backdrop != null) blurred.renderEffect = BlurEffect(radius, radius)
        onDrawBehind {
            if (backdrop != null && backdrop.size != IntSize.Zero) {
                // Record only the covered area plus spare pixels for the blur at its edges.
                val left = (backdrop.size.width - size.width.toInt()) / 2
                val top = backdrop.size.height - size.height.toInt() - bottomMargin
                blurred.record(
                    density = this,
                    layoutDirection = layoutDirection,
                    size = IntSize(size.width.toInt() + overscan * 2, size.height.toInt() + overscan * 2),
                ) {
                    drawRect(background)
                    translate((overscan - left).toFloat(), (overscan - top).toFloat()) {
                        drawLayer(backdrop)
                    }
                }
                translate(-overscan.toFloat(), -overscan.toFloat()) { drawLayer(blurred) }
            }
            drawRect(wash)
        }
    }
    BoxWithConstraints(
        modifier.height(dockHeight)
            .shadow(8.dp, CircleShape, ambientColor = Color(0x69402B24), spotColor = Color(0x69402B24))
            .clip(CircleShape)
            .then(glass)
            .border(1.dp, Brush.verticalGradient(listOf(Color(0xF2FFFFFF), Color(0x70FFFFFF))), CircleShape)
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
