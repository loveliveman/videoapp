package app.nexttv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nexttv.domain.Catalog
import app.nexttv.domain.CatalogCategory
import app.nexttv.domain.CatalogPage
import app.nexttv.domain.Episode
import app.nexttv.domain.Film
import app.nexttv.domain.FilmDetail
import app.nexttv.domain.HomeCategory
import app.nexttv.domain.Library
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import app.nexttv.domain.isPlayableUrl
import app.nexttv.domain.isWebUrl
import app.nexttv.domain.mergeFilms
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogState(
    val films: List<Film> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null,
    val submitted: Boolean = false,
)

data class PlaybackState(
    val film: Film,
    val detail: FilmDetail? = null,
    val episode: Episode? = null,
    val resumePosition: Long = 0,
    val busy: Boolean = false,
    val message: String? = null,
    val activeSourceUrl: String? = null,
    val failedSourceUrls: Set<String> = emptySet(),
)

data class ScreenState(
    val sources: List<Source>,
    val history: List<WatchRecord>,
    val favorites: List<Film>,
    val homeCategory: HomeCategory = HomeCategory.ALL,
    val home: CatalogState = CatalogState(),
    val homePage: Int = 1,
    val homeLoadingMore: Boolean = false,
    val homeHasMore: Boolean = true,
    val search: CatalogState = CatalogState(),
    val browse: CatalogState = CatalogState(),
    val page: CatalogPage? = null,
    val browseSource: Source? = null,
    val browseCategories: List<CatalogCategory> = emptyList(),
    val browseCategoryId: String? = null,
    val browsePage: Int = 1,
    val playback: PlaybackState? = null,
)

class NextTvModel(private val catalog: Catalog, private val library: Library) : ViewModel() {
    private val mutableState = MutableStateFlow(ScreenState(library.sources(), library.history(), library.favorites()))
    val state = mutableState.asStateFlow()
    private val sourceCategoriesCache = ConcurrentHashMap<String, List<CatalogCategory>>()
    private var homeJob: Job? = null
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var categoriesJob: Job? = null
    private var detailJob: Job? = null

    init {
        loadHome(HomeCategory.ALL)
    }

    fun selectHomeCategory(category: HomeCategory) {
        if (category == state.value.homeCategory &&
            (state.value.home.films.isNotEmpty() || state.value.home.busy)
        ) {
            return
        }
        loadHome(category)
    }

    fun refreshHome() = loadHome(state.value.homeCategory)

    fun loadHome(category: HomeCategory) {
        homeJob?.cancel()
        val sources = state.value.sources
        if (sources.isEmpty()) {
            mutableState.update {
                it.copy(
                    homeCategory = category,
                    home = CatalogState(message = "暂无可用内容，请稍后重试", submitted = true),
                    homePage = 1,
                    homeLoadingMore = false,
                    homeHasMore = false,
                )
            }
            return
        }
        mutableState.update {
            it.copy(
                homeCategory = category,
                home = CatalogState(busy = true, submitted = true),
                homePage = 1,
                homeLoadingMore = false,
                homeHasMore = true,
            )
        }
        homeJob = viewModelScope.launch {
            val anySuccess = AtomicBoolean(false)
            val anyMore = AtomicBoolean(false)
            coroutineScope {
                sources.map { source ->
                    async {
                        try {
                            val page = fetchSourceCategoryPage(source, category, 1) ?: return@async
                            anySuccess.set(true)
                            if (page.page < page.pageCount) anyMore.set(true)
                            mutableState.update { current ->
                                if (current.homeCategory != category) current
                                else current.copy(
                                    home = CatalogState(
                                        films = mergeFilms(current.home.films, page.films),
                                        busy = current.home.films.isEmpty() && page.films.isEmpty(),
                                        submitted = true,
                                    ),
                                )
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // 静默忽略单个异常源，不向用户暴露来源信息
                        }
                    }
                }.awaitAll()
            }
            mutableState.update { current ->
                if (current.homeCategory != category) current
                else current.copy(
                    home = current.home.copy(
                        busy = false,
                        submitted = true,
                        message = if (!anySuccess.get() && current.home.films.isEmpty()) {
                            "内容暂时加载失败，请检查网络后重试"
                        } else null,
                    ),
                    homePage = 1,
                    homeHasMore = anyMore.get(),
                )
            }
        }
    }

    fun loadMoreHome() {
        val snapshot = state.value
        if (snapshot.home.busy || snapshot.homeLoadingMore || !snapshot.homeHasMore || snapshot.search.submitted) {
            return
        }
        val category = snapshot.homeCategory
        val nextPage = snapshot.homePage + 1
        val sources = snapshot.sources
        if (sources.isEmpty()) return

        mutableState.update { it.copy(homeLoadingMore = true) }
        homeJob = viewModelScope.launch {
            val anyMore = AtomicBoolean(false)
            val addedCount = mutableListOf<Film>()
            val lock = Any()
            coroutineScope {
                sources.map { source ->
                    async {
                        try {
                            val page = fetchSourceCategoryPage(source, category, nextPage) ?: return@async
                            if (page.page < page.pageCount) anyMore.set(true)
                            synchronized(lock) { addedCount.addAll(page.films) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                        }
                    }
                }.awaitAll()
            }
            mutableState.update { current ->
                if (current.homeCategory != category) current
                else current.copy(
                    home = current.home.copy(
                        films = mergeFilms(current.home.films, addedCount),
                    ),
                    homePage = nextPage,
                    homeLoadingMore = false,
                    homeHasMore = anyMore.get() && addedCount.isNotEmpty(),
                )
            }
        }
    }

    private suspend fun fetchSourceCategoryPage(
        source: Source,
        category: HomeCategory,
        page: Int,
    ): CatalogPage? {
        if (category == HomeCategory.ALL) {
            return catalog.browse(source, page, null)
        }
        val categories = sourceCategoriesCache[source.url] ?: try {
            catalog.categories(source).also { sourceCategoriesCache[source.url] = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        val matched = resolveCategoryId(categories, category) ?: return null
        return catalog.browse(source, page, matched)
    }

    private fun resolveCategoryId(categories: List<CatalogCategory>, target: HomeCategory): String? {
        val exact = categories.firstOrNull { it.name.trim() == target.label }
        if (exact != null) return exact.id
        return categories
            .filter { target.matchesCategoryName(it.name) }
            .minByOrNull { it.name.length }
            ?.id
    }

    fun search(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) {
            clearSearch()
            return
        }
        searchJob?.cancel()
        val sources = state.value.sources.filter(Source::searchable)
        if (sources.isEmpty()) {
            mutableState.update { it.copy(search = CatalogState(message = "搜索暂时不可用，请稍后重试", submitted = true)) }
            return
        }
        mutableState.update { it.copy(search = CatalogState(busy = true, submitted = true)) }
        searchJob = viewModelScope.launch {
            val anySuccess = AtomicBoolean(false)
            coroutineScope {
                sources.map { source ->
                    async {
                        try {
                            val found = catalog.search(source, clean)
                            anySuccess.set(true)
                            if (found.isNotEmpty()) {
                                mutableState.update { current ->
                                    if (!current.search.submitted) current
                                    else current.copy(
                                        search = CatalogState(
                                            films = mergeFilms(current.search.films, found),
                                            busy = false,
                                            submitted = true,
                                        ),
                                    )
                                }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // 静默忽略单个异常源
                        }
                    }
                }.awaitAll()
            }
            mutableState.update { current ->
                if (!current.search.submitted) current
                else current.copy(
                    search = current.search.copy(
                        busy = false,
                        submitted = true,
                        message = if (!anySuccess.get() && current.search.films.isEmpty()) {
                            "搜索暂时不可用，请检查网络后重试"
                        } else null,
                    ),
                )
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        mutableState.update { it.copy(search = CatalogState()) }
    }

    fun browse(source: Source, page: Int = 1, categoryId: String? = null) {
        val sourceChanged = source != state.value.browseSource
        browseJob?.cancel()
        mutableState.update {
            it.copy(
                browse = CatalogState(busy = true, submitted = true),
                browseSource = source,
                browseCategories = if (sourceChanged) emptyList() else it.browseCategories,
                browseCategoryId = categoryId,
                browsePage = page,
                page = null,
            )
        }
        if (sourceChanged) {
            categoriesJob?.cancel()
            categoriesJob = viewModelScope.launch {
                val categories = try {
                    catalog.categories(source)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
                mutableState.update { it.copy(browseCategories = categories) }
            }
        }
        browseJob = viewModelScope.launch {
            try {
                val result = catalog.browse(source, page, categoryId)
                mutableState.update { it.copy(browse = CatalogState(result.films, submitted = true), page = result) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(browse = CatalogState(message = "内容加载失败，请重试", submitted = true))
                }
            }
        }
    }

    fun open(film: Film, record: WatchRecord? = null) {
        detailJob?.cancel()
        if (film.isDirect && record != null) {
            mutableState.update { it.copy(playback = PlaybackState(film, episode = record.episode, resumePosition = record.positionMs)) }
            return
        }
        mutableState.update { it.copy(playback = PlaybackState(film, busy = true)) }
        loadCandidate(film, record = record, preferredEpisode = null, failedUrls = emptySet())
    }

    fun fallbackPlayback(failedEpisode: Episode): Boolean {
        val current = state.value.playback ?: return false
        if (current.film.isDirect) return false
        val failedUrl = current.activeSourceUrl ?: current.film.source.url
        val updatedFailed = current.failedSourceUrls + failedUrl
        val remaining = current.film.allCandidates().filterNot { it.source.url in updatedFailed }
        if (remaining.isEmpty()) {
            mutableState.update {
                it.copy(playback = current.copy(failedSourceUrls = updatedFailed))
            }
            return false
        }
        val preferredIndex = current.detail?.episodes?.indexOfFirst { it.url == failedEpisode.url } ?: -1
        mutableState.update {
            it.copy(
                playback = current.copy(
                    episode = null,
                    busy = true,
                    message = null,
                    failedSourceUrls = updatedFailed,
                ),
            )
        }
        loadCandidate(
            film = current.film,
            record = null,
            preferredEpisode = failedEpisode,
            preferredIndex = preferredIndex,
            failedUrls = updatedFailed,
        )
        return true
    }

    private fun loadCandidate(
        film: Film,
        record: WatchRecord?,
        preferredEpisode: Episode?,
        preferredIndex: Int = -1,
        failedUrls: Set<String>,
    ) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val candidates = film.allCandidates().filterNot { it.source.url in failedUrls }
            val tried = failedUrls.toMutableSet()
            var lastDetail: FilmDetail? = null
            for (ref in candidates) {
                tried.add(ref.source.url)
                try {
                    val candidateFilm = film.copy(id = ref.id, source = ref.source)
                    val detail = catalog.detail(candidateFilm)
                    if (detail.episodes.isNotEmpty()) {
                        val previous = record ?: state.value.history.firstOrNull { it.film.key == film.key }
                        val episode = when {
                            preferredEpisode != null -> {
                                detail.episodes.firstOrNull { it.title == preferredEpisode.title }
                                    ?: detail.episodes.getOrNull(preferredIndex)
                                    ?: detail.episodes.firstOrNull()
                            }
                            else -> detail.episodes.firstOrNull { it.url == previous?.episode?.url }
                                ?: detail.episodes.firstOrNull()
                        }
                        val position = if (preferredEpisode != null) {
                            0L
                        } else if (episode?.url == previous?.episode?.url) {
                            previous?.positionMs ?: 0L
                        } else {
                            0L
                        }
                        mutableState.update {
                            it.copy(
                                playback = PlaybackState(
                                    film = film,
                                    detail = detail.copy(film = film),
                                    episode = episode,
                                    resumePosition = position,
                                    activeSourceUrl = ref.source.url,
                                    failedSourceUrls = failedUrls,
                                ),
                            )
                        }
                        return@launch
                    }
                    lastDetail = detail.copy(film = film)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 静默切换至同片名备用来源
                }
            }
            if (lastDetail != null) {
                mutableState.update {
                    it.copy(
                        playback = PlaybackState(
                            film = film,
                            detail = lastDetail,
                            message = "暂无可播放剧集",
                            failedSourceUrls = tried,
                        ),
                    )
                }
            } else {
                mutableState.update {
                    it.copy(
                        playback = PlaybackState(
                            film = film,
                            message = "影片暂时无法播放，请重试",
                            failedSourceUrls = tried,
                        ),
                    )
                }
            }
        }
    }

    fun direct(input: String): Boolean {
        val url = input.trim()
        if (!isPlayableUrl(url)) return false
        val film = Film(url, Source("直链", ""), "直链播放")
        val previous = state.value.history.firstOrNull { it.film.key == film.key }
        val episode = Episode("直链", url)
        detailJob?.cancel()
        mutableState.update { it.copy(playback = PlaybackState(film, episode = episode, resumePosition = previous?.positionMs ?: 0)) }
        return true
    }

    fun selectEpisode(episode: Episode) {
        mutableState.update { current ->
            val playback = current.playback ?: return@update current
            if (episode == playback.episode) return@update current
            current.copy(playback = playback.copy(episode = episode, resumePosition = 0))
        }
    }

    fun closePlayback() {
        detailJob?.cancel()
        mutableState.update { it.copy(playback = null) }
    }

    fun saveProgress(film: Film, episode: Episode, position: Long) {
        val record = WatchRecord(film, episode, position)
        mutableState.update { current ->
            val updated = (listOf(record) + current.history.filterNot { it.film.key == film.key }).take(100)
            current.copy(history = updated)
        }
        viewModelScope.launch(Dispatchers.IO) {
            library.saveProgress(record)
        }
    }

    fun toggleFavorite(film: Film) {
        val items = state.value.favorites
        val changed = if (items.any { it.key == film.key }) items.filterNot { it.key == film.key }
        else listOf(film) + items
        library.saveFavorites(changed)
        mutableState.update { it.copy(favorites = changed) }
    }

    fun saveSource(originalUrl: String?, name: String, url: String, searchable: Boolean): String? {
        val cleanUrl = url.trim()
        if (name.isBlank() || !isWebUrl(cleanUrl)) return "请输入源名称和完整的 HTTP 或 HTTPS 地址"
        val sources = state.value.sources
        if (sources.any { it.url == cleanUrl && it.url != originalUrl }) return "该地址已存在"
        val source = Source(name.trim(), cleanUrl, searchable)
        val changed = if (originalUrl == null) sources + source else sources.map {
            if (it.url == originalUrl) source else it
        }
        updateSources(changed)
        return null
    }

    fun removeSource(source: Source) = updateSources(state.value.sources.filterNot { it.url == source.url })

    private fun updateSources(sources: List<Source>) {
        homeJob?.cancel()
        browseJob?.cancel()
        categoriesJob?.cancel()
        searchJob?.cancel()
        sourceCategoriesCache.clear()
        library.saveSources(sources)
        mutableState.update {
            it.copy(
                sources = sources,
                home = CatalogState(),
                search = CatalogState(),
                browse = CatalogState(),
                page = null,
                browseSource = null,
                browseCategories = emptyList(),
                browseCategoryId = null,
                browsePage = 1,
            )
        }
        loadHome(state.value.homeCategory)
    }
}
