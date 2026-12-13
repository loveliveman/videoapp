package app.nexttv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.nexttv.domain.Film
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision

private val CardShape = RoundedCornerShape(16.dp)
private val HeroShape = RoundedCornerShape(24.dp)
private val SearchFieldShape = RoundedCornerShape(18.dp)
private val DialogShape = RoundedCornerShape(28.dp)
private val SourceRowShape = RoundedCornerShape(14.dp)
private val HeroBrush = Brush.linearGradient(
    listOf(Color(0xFFFFD9B7), Color(0xFFF9EBD8), Color(0xFFEEDDDC)),
)

@Composable
fun HomeScreen(
    state: ScreenState,
    onSearch: (String) -> Unit,
    bottomPadding: Dp,
    onBrowse: () -> Unit,
    onFilm: (Film) -> Unit,
    onResume: (WatchRecord) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val grid = rememberLazyGridState()
    val submit = {
        if (query.isNotBlank()) {
            focus.clearFocus()
            onSearch(query)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(145.dp),
        state = grid,
        contentPadding = PaddingValues(bottom = bottomPadding),
        modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        wide {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("无限观影", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onBrowse) { Text("资源库") }
            }
        }
        wide {
            Column(
                Modifier.fillMaxWidth().clip(HeroShape).background(HeroBrush).padding(20.dp),
            ) {
                Text("光影特集", fontSize = 42.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black)
                Text("Cinema Selection", fontSize = 22.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("搜索影片") },
                    shape = SearchFieldShape,
                    singleLine = true,
                    trailingIcon = { TextButton(onClick = submit, enabled = query.isNotBlank()) { Text("搜索") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                )
            }
        }
        if (!state.search.submitted) {
            state.history.firstOrNull()?.let { record ->
                wide { SectionTitle("继续观看") }
                wide { HistoryRow(record) { onResume(record) } }
            }
            wide { OutlinedButton(onClick = onBrowse) { Text("查看视频源片库") } }
        } else {
            wide { SectionTitle("搜索结果") }
            catalogResults(state.search, onFilm)
        }
    }
}

@Composable
fun BrowseScreen(
    state: ScreenState,
    onBack: () -> Unit,
    onBrowse: (Source, Int, String?) -> Unit,
    onFilm: (Film) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val defaultSource = state.sources.firstOrNull { it.name == "天涯资源" }
        ?: state.sources.firstOrNull()
    val source = state.browseSource
    val grid = rememberLazyGridState()
    LaunchedEffect(defaultSource, source) {
        if (source == null && defaultSource != null) onBrowse(defaultSource, 1, null)
    }
    LaunchedEffect(source, state.browseCategoryId, state.browsePage) {
        grid.scrollToItem(0)
    }
    if (picking) {
        Dialog(onDismissRequest = { picking = false }) {
            val colors = MaterialTheme.colorScheme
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
                            "切换浏览源",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = { picking = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "关闭")
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false).selectableGroup(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(state.sources, key = { it.url }, contentType = { "source" }) { source ->
                            val selected = source == state.browseSource
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clip(SourceRowShape)
                                    .background(if (selected) colors.primaryContainer else colors.surface)
                                    .selectable(selected = selected, role = Role.RadioButton, onClick = {
                                        picking = false
                                        onBrowse(source, 1, null)
                                    }).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    source.name,
                                    modifier = Modifier.weight(1f),
                                    color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(145.dp),
        state = grid,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        wide {
            Column {
                TextButton(onClick = onBack) { Text("‹ 返回") }
                OutlinedButton(onClick = { picking = true }, enabled = defaultSource != null) {
                    Text(
                        state.browseSource?.name ?: "选择视频源",
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                }
            }
        }
        if (defaultSource == null) wide { Text("请在设置中添加视频源") }
        if (source != null) wide {
            key(source.url) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "__all__", contentType = "category") {
                        FilterChip(
                            selected = state.browseCategoryId == null,
                            onClick = { if (state.browseCategoryId != null) onBrowse(source, 1, null) },
                            label = { Text("全部") },
                        )
                    }
                    items(state.browseCategories, key = { it.id }, contentType = { "category" }) { category ->
                        val selected = state.browseCategoryId == category.id
                        FilterChip(
                            selected = selected,
                            onClick = { if (!selected) onBrowse(source, 1, category.id) },
                            label = { Text(category.name) },
                        )
                    }
                }
            }
        }
        catalogResults(state.browse, onFilm)
        if (source != null && state.browse.message != null) wide {
            TextButton(onClick = { onBrowse(source, state.browsePage, state.browseCategoryId) }) { Text("重试") }
        }
        val page = state.page
        if (page != null && source != null) wide {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = page.page > 1, onClick = {
                    onBrowse(source, page.page - 1, state.browseCategoryId)
                }) { Text("上一页") }
                Text("${page.page} / ${page.pageCount}")
                TextButton(enabled = page.page < page.pageCount, onClick = {
                    onBrowse(source, page.page + 1, state.browseCategoryId)
                }) { Text("下一页") }
            }
        }
    }
}

@Composable
fun FavoritesScreen(films: List<Film>, bottomPadding: Dp, onFilm: (Film) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(145.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        contentPadding = PaddingValues(bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        wide { SectionTitle("我的收藏") }
        catalogResults(CatalogState(films, submitted = true, message = if (films.isEmpty()) "收藏的影片会显示在这里" else null), onFilm)
    }
}

private fun LazyGridScope.wide(contentType: Any = "wide", content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { content() }
}

private fun LazyGridScope.catalogResults(state: CatalogState, onFilm: (Film) -> Unit) {
    if (state.busy) wide { CircularProgressIndicator(Modifier.size(28.dp)) }
    state.message?.let { message -> wide { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    if (state.submitted && !state.busy && state.films.isEmpty() && state.message == null) {
        wide { Text("没有找到影片") }
    }
    items(
        items = state.films,
        key = { "${it.source.url}|${it.id}" },
        contentType = { "film" },
    ) { film ->
        val click = remember(film, onFilm) { { onFilm(film) } }
        FilmCard(film, click)
    }
}

@Composable
private fun FilmCard(film: Film, onClick: () -> Unit) {
    val subtitle = remember(film.source.name, film.label) {
        when {
            film.source.name.isBlank() -> film.label
            film.label.isBlank() -> film.source.name
            else -> "${film.source.name} · ${film.label}"
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick),
    ) {
        Poster(film, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
        Column(Modifier.padding(10.dp)) {
            Text(film.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Poster(film: Film, modifier: Modifier) {
    val context = LocalContext.current
    var loadFailed by remember(film.poster) { mutableStateOf(false) }
    val request = remember(context, film.poster) {
        if (film.poster.isBlank()) null
        else ImageRequest.Builder(context)
            .data(film.poster)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (request == null || loadFailed) {
            Text(film.title.take(1), fontFamily = FontFamily.Serif, fontSize = 28.sp)
        }
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun HistoryRow(record: WatchRecord, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(80.dp).clip(CardShape)
            .background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(record.film, Modifier.fillMaxHeight().width(54.dp))
        Column(Modifier.padding(horizontal = 12.dp)) {
            Text(record.film.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val seconds = record.positionMs / 1000
            Text(
                "${record.episode.title} · ${seconds / 60}分${seconds % 60}秒",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
}
