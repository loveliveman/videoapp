package app.nexttv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nexttv.domain.Episode
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import app.nexttv.playback.MediaOrientation
import app.nexttv.playback.VideoSurface

@Composable
fun DirectScreen(bottomPadding: Dp, onPlay: (String) -> Boolean) {
    var url by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionTitle("直链播放")
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; invalid = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("视频地址") },
            placeholder = { Text("https://…/video.m3u8") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            isError = invalid,
            supportingText = { Text(if (invalid) "请输入带 .m3u8 或 .mp4 的有效地址" else "支持 HLS（.m3u8）和 MP4") },
            singleLine = true,
        )
        Button(onClick = { invalid = !onPlay(url) }, enabled = url.isNotBlank()) { Text("播放") }
    }
}

@Composable
fun HistoryScreen(records: List<WatchRecord>, bottomPadding: Dp, onResume: (WatchRecord) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        contentPadding = PaddingValues(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "__header__", contentType = "header") { SectionTitle("观看历史") }
        if (records.isEmpty()) item(key = "__empty__", contentType = "empty") { Text("播放记录会显示在这里") }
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("设置")
        Text("视频源", style = MaterialTheme.typography.titleMedium)
        sources.forEach { source ->
            Text(source.name, style = MaterialTheme.typography.titleSmall)
            Text(
                if (source.searchable) "支持搜索与浏览" else "仅浏览",
                style = MaterialTheme.typography.bodySmall,
            )
            Row {
                TextButton(onClick = { editing = source.url }) { Text("编辑") }
                TextButton(onClick = { removing = source }) { Text("移除") }
            }
        }
        Button(onClick = { editing = "" }) { Text("添加视频源") }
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
            title = { Text("移除${source.name}？") },
            confirmButton = {
                TextButton(onClick = { onRemove(source); removing = null }) { Text("移除") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("取消") } },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (source == null) "添加视频源" else "编辑视频源") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(
                    url, { url = it },
                    label = { Text("CMS 接口地址") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = searchable, onCheckedChange = { searchable = it })
                    Text("参与搜索")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(name, url, searchable) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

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
    onMediaOrientationChanged: (MediaOrientation) -> Unit = {},
) {
    val episode = playback.episode
    var error by remember(episode) { mutableStateOf<String?>(null) }
    var attempt by remember(episode) { mutableIntStateOf(0) }
    val background = if (fullscreen) Color.Black else MaterialTheme.colorScheme.background
    Column(
        Modifier.fillMaxSize().background(background)
            .then(if (fullscreen) Modifier else Modifier.safeDrawingPadding()),
    ) {
        if (episode == null) TextButton(onClick = onBack) { Text("‹ 返回") }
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
                        onMediaOrientationChanged = onMediaOrientationChanged,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                error?.let { message ->
                    Column(
                        Modifier.align(Alignment.Center).background(Color(0xE6211D18)).padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(message, color = Color.White)
                        Button(onClick = { attempt++ }) { Text("重试播放") }
                    }
                }
            }
        }
        if (!fullscreen) LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "__title__", contentType = "header") { SectionTitle(playback.film.title) }
            if (!playback.film.isDirect) item(key = "__source__", contentType = "meta") { Text(playback.film.source.name) }
            if (playback.busy) item(key = "__busy__", contentType = "busy") { CircularProgressIndicator() }
            playback.message?.let { message ->
                item(key = "__message__", contentType = "message") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(message)
                        TextButton(onClick = onRetry) { Text("重试加载详情") }
                    }
                }
            }
            val detail = playback.detail
            if (detail != null) {
                item(key = "__favorite__", contentType = "action") {
                    TextButton(onClick = onFavorite) { Text(if (favorite) "取消收藏" else "收藏影片") }
                }
                if (detail.episodes.isEmpty()) {
                    item(key = "__no_episodes__", contentType = "empty") { Text("该源没有可直接播放的 HLS 或 MP4 剧集") }
                } else {
                    itemsIndexed(
                        items = detail.episodes,
                        key = { index, item -> "${item.url}|$index" },
                        contentType = { _, _ -> "episode" },
                    ) { _, item ->
                        val select = remember(item, onEpisode) { { onEpisode(item) } }
                        FilterChip(
                            selected = item == episode,
                            onClick = select,
                            label = { Text(item.title) },
                        )
                    }
                }
                if (detail.description.isNotBlank()) {
                    item(key = "__description__", contentType = "description") { Text(detail.description) }
                }
            }
        }
    }
}
