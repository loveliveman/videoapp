package app.nexttv.domain

import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class Source(val name: String, val url: String, val searchable: Boolean = true)

data class Film(
    val id: String,
    val source: Source,
    val title: String,
    val poster: String = "",
    val label: String = "",
) {
    val key: Pair<String, String> get() = source.url to id
    val isDirect: Boolean get() = source.url.isEmpty()
}

data class Episode(val title: String, val url: String) {
    val isHls: Boolean get() = URI(url).path.orEmpty().endsWith(".m3u8", ignoreCase = true)
}
data class FilmDetail(val film: Film, val description: String, val episodes: List<Episode>)
data class WatchRecord(val film: Film, val episode: Episode, val positionMs: Long)

interface Catalog {
    suspend fun search(source: Source, query: String): List<Film>
    suspend fun browse(source: Source, page: Int): CatalogPage
    suspend fun categories(source: Source): List<CatalogCategory> = emptyList()
    suspend fun browse(source: Source, page: Int, categoryId: String?): CatalogPage = browse(source, page)
    suspend fun detail(film: Film): FilmDetail
}

data class CatalogCategory(val id: String, val name: String)
data class CatalogPage(val films: List<Film>, val page: Int, val pageCount: Int)
data class SearchResult(val films: List<Film>, val failedSources: List<String>)

class SearchCatalog(private val catalog: Catalog) {
    suspend operator fun invoke(sources: List<Source>, query: String): SearchResult = coroutineScope {
        val results = sources.filter(Source::searchable).map { source ->
            async {
                try {
                    source to catalog.search(source, query)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    source to null
                }
            }
        }.awaitAll()
        SearchResult(
            films = results.flatMap { it.second.orEmpty() },
            failedSources = results.filter { it.second == null }.map { it.first.name },
        )
    }
}

interface Library {
    fun sources(): List<Source>
    fun saveSources(sources: List<Source>)
    fun history(): List<WatchRecord>
    fun saveProgress(record: WatchRecord)
    fun favorites(): List<Film>
    fun saveFavorites(films: List<Film>)
}

fun isWebUrl(value: String): Boolean {
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    return uri.scheme?.lowercase() in setOf("https", "http") &&
        uri.host != null && uri.rawUserInfo == null
}

fun isPlayableUrl(value: String): Boolean = isWebUrl(value) &&
    URI(value).path.orEmpty().substringAfterLast('.').lowercase() in setOf("mp4", "m3u8")

fun parseEpisodes(groups: List<String>): List<Episode> =
    groups.map { group ->
        group.split('#').mapNotNull { item ->
            val separator = item.indexOf('$')
            val url = if (separator < 0) item.trim() else item.substring(separator + 1).trim()
            if (!isPlayableUrl(url)) return@mapNotNull null
            Episode(if (separator < 0) "" else item.take(separator).trim(), url)
        }.mapIndexed { index, episode ->
            episode.copy(title = episode.title.ifBlank { "第${index + 1}集" })
        }
    }.maxByOrNull(List<Episode>::size).orEmpty()
