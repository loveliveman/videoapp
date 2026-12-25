package app.nexttv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import app.nexttv.domain.HomeCategory
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision

internal val CardShape = RoundedCornerShape(18.dp)
internal val HeroShape = RoundedCornerShape(26.dp)
internal val SearchFieldShape = RoundedCornerShape(16.dp)
internal val DialogShape = RoundedCornerShape(28.dp)
internal val SourceRowShape = RoundedCornerShape(14.dp)
internal val PillShape = RoundedCornerShape(50)
internal val CardBorderColor = Color(0x18211D18)
private val HeroBrush = Brush.linearGradient(
    listOf(Color(0xFF31211B), Color(0xFF5D3324), Color(0xFFA94624)),
)
private val PosterScrimBrush = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Transparent, Color(0xB316120F)),
)
private val PlaceholderPosterBrush = Brush.linearGradient(
    listOf(Color(0xFFEADACB), Color(0xFFDCC7B4)),
)

@Composable
fun HomeScreen(
    state: ScreenState,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCategory: (HomeCategory) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    bottomPadding: Dp,
    onFilm: (Film) -> Unit,
    onResume: (WatchRecord) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val grid = rememberLazyGridState()
    val colors = MaterialTheme.colorScheme
    val submit = {
        if (query.isNotBlank()) {
            focus.clearFocus()
            onSearch(query)
        }
    }
    LaunchedEffect(state.homeCategory, state.search.submitted) {
        if (!state.search.submitted) {
            grid.scrollToItem(0)
        }
    }
    LaunchedEffect(grid, state.search.submitted, state.homeHasMore, state.homeLoadingMore, state.home.busy) {
        if (state.search.submitted) return@LaunchedEffect
        snapshotFlow {
            val info = grid.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to info.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (total > 0 && lastVisible >= total - 4 && state.homeHasMore && !state.homeLoadingMore && !state.home.busy) {
                onLoadMore()
            }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(148.dp),
        state = grid,
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding + 12.dp),
        modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        wide {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Text(
                    "无限观影",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
            }
        }
        wide {
            Column(
                Modifier.fillMaxWidth()
                    .shadow(6.dp, HeroShape, ambientColor = Color(0x4031211B), spotColor = Color(0x4031211B))
                    .clip(HeroShape)
                    .background(HeroBrush)
                    .border(1.dp, Color(0x28FFFFFF), HeroShape)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    "光影特集",
                    fontSize = 24.sp,
                    color = Color(0xFFFFF8F0),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.isBlank() && state.search.submitted) onClearSearch()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("搜索影片名称、演员或关键词", color = Color(0xFF8C7B6B))
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = colors.primary,
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (query.isNotEmpty() || state.search.submitted) {
                                IconButton(
                                    onClick = {
                                        query = ""
                                        focus.clearFocus()
                                        onClearSearch()
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "清除",
                                        tint = Color(0xFF8C7B6B),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            TextButton(
                                onClick = submit,
                                enabled = query.isNotBlank(),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                            ) {
                                Text("搜索", fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    shape = SearchFieldShape,
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFFFCF7),
                        unfocusedContainerColor = Color(0xF5FFF9F0),
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = colors.onSurface,
                        unfocusedTextColor = colors.onSurface,
                        cursorColor = colors.primary,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                )
            }
        }
        if (!state.search.submitted) {
            wide(contentType = "home_categories") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(HomeCategory.entries, key = { it.name }, contentType = { "home_category" }) { category ->
                        val selected = state.homeCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(category) },
                            label = {
                                Text(
                                    category.label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            shape = PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surface,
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
            state.history.firstOrNull()?.let { record ->
                wide {
                    SectionTitle(
                        "继续观看",
                        subtitle = "从上次中断处接着播放",
                    )
                }
                wide { HistoryRow(record) { onResume(record) } }
            }
            wide {
                SectionTitle(
                    if (state.homeCategory == HomeCategory.ALL) "精选片单" else "${state.homeCategory.label}精选",
                    subtitle = if (!state.home.busy && state.home.films.isNotEmpty()) {
                        "汇聚热门内容 · 持续更新"
                    } else null,
                )
            }
            catalogResults(state.home, onFilm)
            if (state.home.message != null && state.home.films.isEmpty()) {
                wide {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Button(onClick = onRefresh, shape = PillShape) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重试加载")
                        }
                    }
                }
            }
            if (state.homeLoadingMore) {
                wide(contentType = "loading_more") {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                "加载更多…",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (!state.home.busy && !state.homeHasMore && state.home.films.isNotEmpty()) {
                wide(contentType = "end_hint") {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "已展示全部内容",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        } else {
            wide {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionTitle(
                        "搜索结果",
                        subtitle = if (!state.search.busy && state.search.films.isNotEmpty()) {
                            "共找到 ${state.search.films.size} 部影片"
                        } else null,
                    )
                    TextButton(
                        onClick = {
                            query = ""
                            focus.clearFocus()
                            onClearSearch()
                        },
                    ) {
                        Text("返回推荐")
                    }
                }
            }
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
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(defaultSource, source) {
        if (source == null && defaultSource != null) onBrowse(defaultSource, 1, null)
    }
    LaunchedEffect(source, state.browseCategoryId, state.browsePage) {
        grid.scrollToItem(0)
    }
    if (picking) {
        Dialog(onDismissRequest = { picking = false }) {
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
                        items(state.sources, key = { it.url }, contentType = { "source" }) { item ->
                            val selected = item == state.browseSource
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .clip(SourceRowShape)
                                    .background(if (selected) colors.primaryContainer else colors.surface)
                                    .border(
                                        1.dp,
                                        if (selected) colors.primary.copy(alpha = 0.3f) else CardBorderColor,
                                        SourceRowShape,
                                    )
                                    .selectable(selected = selected, role = Role.RadioButton, onClick = {
                                        picking = false
                                        onBrowse(item, 1, null)
                                    }).padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    Text(
                                        if (item.searchable) "支持搜索与浏览" else "仅浏览",
                                        color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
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
        columns = GridCells.Adaptive(148.dp),
        state = grid,
        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        wide {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                Text(
                    "资源库",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = { picking = true },
                    enabled = defaultSource != null,
                    shape = PillShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, CardBorderColor),
                ) {
                    Row(
                        Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            state.browseSource?.name ?: "选择视频源",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = colors.primary,
                        )
                    }
                }
            }
        }
        if (defaultSource == null) wide {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Outlined.List,
                title = "还没有视频源",
                subtitle = "请先前往“设置”添加可用的视频源",
            )
        }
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
                            shape = PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surface,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = state.browseCategoryId == null,
                                borderColor = CardBorderColor,
                                selectedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                    items(state.browseCategories, key = { it.id }, contentType = { "category" }) { category ->
                        val selected = state.browseCategoryId == category.id
                        FilterChip(
                            selected = selected,
                            onClick = { if (!selected) onBrowse(source, 1, category.id) },
                            label = { Text(category.name) },
                            shape = PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primary,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surface,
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
        catalogResults(state.browse, onFilm)
        if (source != null && state.browse.message != null) wide {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = { onBrowse(source, state.browsePage, state.browseCategoryId) },
                    shape = PillShape,
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("重试加载")
                }
            }
        }
        val page = state.page
        if (page != null && source != null) wide {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Surface(
                    shape = PillShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, CardBorderColor),
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            enabled = page.page > 1,
                            onClick = { onBrowse(source, page.page - 1, state.browseCategoryId) },
                        ) { Text("上一页") }
                        Text(
                            "${page.page} / ${page.pageCount}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        TextButton(
                            enabled = page.page < page.pageCount,
                            onClick = { onBrowse(source, page.page + 1, state.browseCategoryId) },
                        ) { Text("下一页") }
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(films: List<Film>, bottomPadding: Dp, onFilm: (Film) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(148.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = bottomPadding + 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        wide {
            SectionTitle(
                "我的收藏",
                subtitle = if (films.isNotEmpty()) "已收藏 ${films.size} 部影片" else null,
            )
        }
        if (films.isEmpty()) {
            wide {
                EmptyStateCard(
                    icon = Icons.Filled.FavoriteBorder,
                    title = "暂无收藏影片",
                    subtitle = "在播放页点击收藏按钮，将喜欢的影片保存在这里",
                )
            }
        } else {
            catalogResults(CatalogState(films, submitted = true), onFilm)
        }
    }
}

private fun LazyGridScope.wide(contentType: Any = "wide", content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }, contentType = contentType) { content() }
}

private fun LazyGridScope.catalogResults(state: CatalogState, onFilm: (Film) -> Unit) {
    if (state.busy) wide {
        Box(
            Modifier.fillMaxWidth().padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 3.dp)
                Text(
                    "正在加载影片…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    state.message?.let { message ->
        wide {
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, CardBorderColor),
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                )
            }
        }
    }
    if (state.submitted && !state.busy && state.films.isEmpty() && state.message == null) {
        wide {
            EmptyStateCard(
                icon = Icons.Filled.Search,
                title = "没有找到相关影片",
                subtitle = "尝试更换关键词试试",
            )
        }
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
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = colors.surface,
        border = BorderStroke(1.dp, CardBorderColor),
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                Poster(film, Modifier.fillMaxSize())
                if (film.label.isNotBlank()) {
                    Box(Modifier.fillMaxSize().background(PosterScrimBrush))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xCC1C1612),
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    ) {
                        Text(
                            film.label,
                            color = Color(0xFFFFF5EA),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Column(
                Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    film.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
    Box(modifier.background(PlaceholderPosterBrush), contentAlignment = Alignment.Center) {
        if (request == null || loadFailed) {
            Text(
                film.title.take(1),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                color = Color(0xFF7D5A43),
            )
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
    val colors = MaterialTheme.colorScheme
    val seconds = (record.positionMs / 1000).coerceAtLeast(0)
    val minutes = seconds / 60
    val rem = seconds % 60
    val timeText = remember(minutes, rem) {
        "${minutes.toString().padStart(2, '0')}:${rem.toString().padStart(2, '0')}"
    }
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = colors.surface,
        border = BorderStroke(1.dp, CardBorderColor),
        shadowElevation = 2.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().height(86.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Poster(record.film, Modifier.fillMaxHeight().width(60.dp))
            Column(
                Modifier.weight(1f).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    record.film.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${record.episode.title} · 已看到 $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.padding(end = 14.dp).size(36.dp).clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "继续播放",
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = HeroShape,
        color = colors.surface,
        border = BorderStroke(1.dp, CardBorderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(54.dp).clip(CircleShape).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
