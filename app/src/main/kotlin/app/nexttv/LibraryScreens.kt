package app.nexttv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.nexttv.domain.Episode
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import app.nexttv.playback.MediaOrientation
import app.nexttv.playback.VideoSurface

@Composable
fun DirectScreen(bottomPadding: Dp, onPlay: (String) -> Boolean) {
    var url by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .padding(bottom = bottomPadding + 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionTitle(
            "直链播放",
            subtitle = "粘贴网络视频地址，立即开始播放",
        )
        Surface(
            shape = HeroShape,
            color = colors.surface,
            border = BorderStroke(1.dp, CardBorderColor),
            shadowElevation = 2.dp,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatBadge("HLS · .m3u8")
                    FormatBadge("MP4 · .mp4")
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; invalid = false },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("视频地址") },
                    placeholder = { Text("https://example.com/video.m3u8") },
                    shape = SearchFieldShape,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = invalid,
                    supportingText = {
                        Text(if (invalid) "请输入包含 .m3u8 或 .mp4 的有效 HTTP/HTTPS 地址" else "支持常见的点播与直播流地址")
                    },
                    trailingIcon = {
                        if (url.isNotEmpty()) {
                            IconButton(onClick = { url = ""; invalid = false }) {
                                Icon(Icons.Filled.Close, contentDescription = "清空")
                            }
                        }
                    },
                    singleLine = true,
                )
                Button(
                    onClick = { invalid = !onPlay(url) },
                    enabled = url.isNotBlank(),
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("立即播放", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FormatBadge(label: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = PillShape,
        color = colors.primaryContainer,
    ) {
        Text(
            label,
            color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun HistoryScreen(records: List<WatchRecord>, bottomPadding: Dp, onResume: (WatchRecord) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = bottomPadding + 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "__header__", contentType = "header") {
            SectionTitle(
                "观看历史",
                subtitle = if (records.isNotEmpty()) "最近观看的 ${records.size} 条记录" else null,
            )
        }
        if (records.isEmpty()) {
            item(key = "__empty__", contentType = "empty") {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Outlined.List,
                    title = "暂无观看记录",
                    subtitle = "播放过的影片和进度会自动记录在这里",
                )
            }
        }
        items(
            items = records,
            key = { "${it.film.source.url}|${it.film.id}|${it.episode.url}" },
            contentType = { "history" },
        ) { record ->
            val click = remember(record, onResume) { { onResume(record) } }
            HistoryRow(record, click)
        }
    }
}

@Composable
fun SettingsScreen(
    sources: List<Source>,
    onSave: (String?, String, String, Boolean) -> String?,
    onRemove: (Source) -> Unit,
    bottomPadding: Dp,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Source?>(null) }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .padding(bottom = bottomPadding + 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionTitle(
                "设置",
                subtitle = "管理视频源（当前共 ${sources.size} 个）",
            )
            Button(
                onClick = { editing = "" },
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("添加源", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        if (sources.isEmpty()) {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Outlined.List,
                title = "尚未添加视频源",
                subtitle = "点击右上角“添加源”配置 CMS 视频接口",
            )
        } else {
            sources.forEach { source ->
                Surface(
                    shape = CardShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, CardBorderColor),
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    source.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Surface(
                                    shape = PillShape,
                                    color = if (source.searchable) colors.primaryContainer else colors.surfaceVariant,
                                ) {
                                    Text(
                                        if (source.searchable) "可搜索" else "仅浏览",
                                        color = if (source.searchable) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                source.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { editing = source.url }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "编辑",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(onClick = { removing = source }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "移除",
                                tint = Color(0xFFB33A2B),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    editing?.let { original ->
        key(original) {
            SourceEditor(sources.firstOrNull { it.url == original }, { editing = null }) { name, url, searchable ->
                onSave(original.ifBlank { null }, name, url, searchable).also { error ->
                    if (error == null) editing = null
                }
            }
        }
    }
    removing?.let { source ->
        AlertDialog(
            onDismissRequest = { removing = null },
            shape = DialogShape,
            title = { Text("移除视频源", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold) },
            text = { Text("确定要移除“${source.name}”吗？") },
            confirmButton = {
                Button(
                    onClick = { onRemove(source); removing = null },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB33A2B)),
                ) { Text("移除") }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SourceEditor(
    source: Source?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> String?,
) {
    var name by rememberSaveable { mutableStateOf(source?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(source?.url.orEmpty()) }
    var searchable by rememberSaveable { mutableStateOf(source?.searchable ?: true) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = DialogShape,
            color = colors.surface,
            shadowElevation = 12.dp,
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth().background(
                        Brush.linearGradient(listOf(colors.primaryContainer, colors.surface)),
                    ).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (source == null) "添加视频源" else "编辑视频源",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        name, { name = it; error = null },
                        label = { Text("名称") },
                        shape = SearchFieldShape,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        url, { url = it; error = null },
                        label = { Text("CMS 接口地址") },
                        placeholder = { Text("https://example.com/api.php/provide/vod") },
                        shape = SearchFieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Surface(
                        shape = SourceRowShape,
                        color = colors.surfaceVariant.copy(alpha = 0.6f),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("参与聚合搜索", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("关闭后仅在资源库浏览时使用", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Switch(checked = searchable, onCheckedChange = { searchable = it })
                        }
                    }
                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = PillShape,
                            modifier = Modifier.weight(1f),
                        ) { Text("取消") }
                        Button(
                            onClick = { error = onSave(name, url, searchable) },
                            shape = PillShape,
                            modifier = Modifier.weight(1f),
                        ) { Text("保存") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackScreen(
    playback: PlaybackState,
    fullscreen: Boolean,
    favorite: Boolean,
    onFullscreen: () -> Unit,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onEpisode: (Episode) -> Unit,
    onRetry: () -> Unit,
    onProgress: (Episode, Long) -> Unit,
    onPlaybackFailed: ((Episode) -> Boolean)? = null,
    onMediaOrientationChanged: (MediaOrientation) -> Unit = {},
) {
    val episode = playback.episode
    var error by remember(episode) { mutableStateOf<String?>(null) }
    var attempt by remember(episode) { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val background = if (fullscreen) Color.Black else colors.background
    Column(
        Modifier.fillMaxSize().background(background)
            .then(if (fullscreen) Modifier else Modifier.safeDrawingPadding()),
    ) {
        if (episode == null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, CardBorderColor),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = colors.onSurface,
                        modifier = Modifier.padding(9.dp).size(20.dp),
                    )
                }
            }
        }
        if (episode != null) {
            val size = if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            Box(size.background(Color.Black)) {
                key(attempt) {
                    VideoSurface(
                        episode = episode,
                        title = playback.film.title,
                        resumePosition = playback.resumePosition,
                        fullscreen = fullscreen,
                        onFullscreen = onFullscreen,
                        onBack = if (fullscreen) onFullscreen else onBack,
                        onProgress = onProgress,
                        onError = { error = it },
                        onPlaybackFailed = onPlaybackFailed,
                        onMediaOrientationChanged = onMediaOrientationChanged,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                error?.let { message ->
                    Column(
                        Modifier.align(Alignment.Center)
                            .clip(CardShape)
                            .background(Color(0xEB1F1A16))
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { attempt++ }, shape = PillShape) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重试播放")
                        }
                    }
                }
            }
        }
        if (!fullscreen) LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "__title__", contentType = "header") {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SectionTitle(playback.film.title)
                    }
                    if (playback.detail != null) {
                        Surface(
                            onClick = onFavorite,
                            shape = PillShape,
                            color = if (favorite) colors.primaryContainer else colors.surface,
                            border = BorderStroke(
                                1.dp,
                                if (favorite) colors.primary.copy(alpha = 0.35f) else CardBorderColor,
                            ),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = if (favorite) "取消收藏" else "收藏",
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    if (favorite) "已收藏" else "收藏",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (favorite) colors.onPrimaryContainer else colors.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
            if (playback.busy) item(key = "__busy__", contentType = "busy") {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 3.dp)
                }
            }
            playback.message?.let { message ->
                item(key = "__message__", contentType = "message") {
                    Surface(
                        shape = CardShape,
                        color = colors.surface,
                        border = BorderStroke(1.dp, CardBorderColor),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            Button(onClick = onRetry, shape = PillShape) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("重试加载详情")
                            }
                        }
                    }
                }
            }
            val detail = playback.detail
            if (detail != null) {
                item(key = "__episodes__", contentType = "episodes") {
                    Surface(
                        shape = CardShape,
                        color = colors.surface,
                        border = BorderStroke(1.dp, CardBorderColor),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "选集",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (detail.episodes.isNotEmpty()) {
                                    Text(
                                        "共 ${detail.episodes.size} 集",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                            if (detail.episodes.isEmpty()) {
                                Text(
                                    "暂无可播放剧集",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    detail.episodes.forEach { item ->
                                        val selected = item == episode
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onEpisode(item) },
                                            label = {
                                                Text(
                                                    item.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colors.primary,
                                                selectedLabelColor = Color.White,
                                                containerColor = colors.background,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = CardBorderColor,
                                                selectedBorderColor = Color.Transparent,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (detail.description.isNotBlank()) {
                    item(key = "__description__", contentType = "description") {
                        Surface(
                            shape = CardShape,
                            color = colors.surface,
                            border = BorderStroke(1.dp, CardBorderColor),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "简介",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    detail.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    lineHeight = 22.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
