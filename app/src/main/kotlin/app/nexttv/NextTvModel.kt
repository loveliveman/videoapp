package app.nexttv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nexttv.domain.Catalog
import app.nexttv.domain.CatalogCategory
import app.nexttv.domain.CatalogPage
import app.nexttv.domain.Episode
import app.nexttv.domain.Film
import app.nexttv.domain.FilmDetail
import app.nexttv.domain.Library
import app.nexttv.domain.SearchCatalog
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import app.nexttv.domain.isPlayableUrl
import app.nexttv.domain.isWebUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
)

data class ScreenState(
    val sources: List<Source>,
    val history: List<WatchRecord>,
    val favorites: List<Film>,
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
    private val searchCatalog = SearchCatalog(catalog)
    private val mutableState = MutableStateFlow(ScreenState(library.sources(), library.history(), library.favorites()))
    val state = mutableState.asStateFlow()
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var categoriesJob: Job? = null
    private var detailJob: Job? = null

    fun search(query: String) {
        if (query.isBlank()) return
        searchJob?.cancel()
        val sources = state.value.sources
        if (sources.none(Source::searchable)) {
            mutableState.update { it.copy(search = CatalogState(message = "请在设置中添加可搜索的视频源", submitted = true)) }
            return
        }
        mutableState.update { it.copy(search = CatalogState(busy = true, submitted = true)) }
        searchJob = viewModelScope.launch {
            val result = searchCatalog(sources, query.trim())
            val failedNames = result.failedSources.joinToString("、")
            val message = when {
                result.failedSources.size == sources.count(Source::searchable) ->
                    "所有搜索源请求失败（$failedNames）。请检查网络或在设置中更换视频源。"
                result.failedSources.isNotEmpty() && result.films.isEmpty() ->
                    "已响应的视频源没有匹配影片。请求失败的源：$failedNames"
                result.failedSources.isNotEmpty() -> "以下视频源未响应或返回异常：$failedNames"
                else -> null
            }
            mutableState.update { it.copy(search = CatalogState(result.films, message = message, submitted = true)) }
        }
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
                    it.copy(browse = CatalogState(message = "视频源加载失败，请切换源或重试", submitted = true))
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
        detailJob = viewModelScope.launch {
            try {
                val detail = catalog.detail(film)
                val previous = record ?: state.value.history.firstOrNull { it.film.key == film.key }
                val resumed = detail.episodes.firstOrNull { it.url == previous?.episode?.url }
                val episode = resumed ?: detail.episodes.firstOrNull()
                val position = if (resumed == null) 0L else previous?.positionMs ?: 0L
                mutableState.update {
                    it.copy(playback = PlaybackState(film, detail, episode, position))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(playback = PlaybackState(film, message = "影片详情加载失败，请重试"))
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
        browseJob?.cancel()
        categoriesJob?.cancel()
        searchJob?.cancel()
        library.saveSources(sources)
        mutableState.update {
            it.copy(
                sources = sources,
                search = CatalogState(),
                browse = CatalogState(),
                page = null,
                browseSource = null,
                browseCategories = emptyList(),
                browseCategoryId = null,
                browsePage = 1,
            )
        }
    }
}

