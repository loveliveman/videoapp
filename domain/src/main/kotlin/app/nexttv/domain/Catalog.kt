package app.nexttv.domain

import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class Source(val name: String, val url: String, val searchable: Boolean = true)

data class FilmRef(val source: Source, val id: String)

data class Film(
    val id: String,
    val source: Source,
    val title: String,
    val poster: String = "",
    val label: String = "",
    val typeName: String = "",
    val alternates: List<FilmRef> = emptyList(),
) {
    val key: Pair<String, String> get() = source.url to id
    val isDirect: Boolean get() = source.url.isEmpty()

    fun allCandidates(): List<FilmRef> =
        (listOf(FilmRef(source, id)) + alternates).distinctBy { it.source.url to it.id }
}

data class Episode(val title: String, val url: String) {
    val isHls: Boolean
        get() = runCatching { URI(url).path.orEmpty() }
            .getOrElse { url.substringBefore('?').substringBefore('#') }
            .endsWith(".m3u8", ignoreCase = true)
}

enum class HomeCategory(val label: String) {
    ALL("全部"),
    MOVIE("电影"),
    TV("电视剧"),
    VARIETY("综艺"),
    ANIME("动漫"),
    SHORT("短剧");

    fun matchesCategoryName(name: String): Boolean {
        val text = name.trim()
        if (text.isBlank()) return false
        return when (this) {
            ALL -> true
            SHORT -> text.contains("短剧") || text.contains("爽剧") || text.contains("微剧")
            ANIME -> text.contains("动漫") || text.contains("动画") || text.contains("番剧")
            VARIETY -> text.contains("综艺") || text.contains("晚会") || text.contains("脱口秀")
            MOVIE -> (text.contains("电影") || text.endsWith("片")) &&
                !text.contains("纪录") && !text.contains("动漫") && !text.contains("短剧")
            TV -> (text.contains("剧") || text.contains("连续")) &&
                !text.contains("短剧") && !text.contains("爽剧") && !text.contains("动漫")
        }
    }
}

private val zeroWidthAndPunct = Regex("""[\u200B-\u200D\uFEFF\s·•\-_:：()（）\[\]【】,.，。!！?？'"“”‘’]+""")

fun normalizeFilmTitle(title: String): String =
    title.trim().lowercase().replace(zeroWidthAndPunct, "")

fun mergeFilms(existing: List<Film>, incoming: List<Film>): List<Film> {
    if (incoming.isEmpty()) return existing
    val result = existing.toMutableList()
    val indexByKey = HashMap<String, Int>(result.size + incoming.size)
    result.forEachIndexed { index, film ->
        val norm = normalizeFilmTitle(film.title).ifBlank { "${film.source.url}|${film.id}" }
        indexByKey.putIfAbsent(norm, index)
    }
    for (film in incoming) {
        val norm = normalizeFilmTitle(film.title).ifBlank { "${film.source.url}|${film.id}" }
        val existingIndex = indexByKey[norm]
        if (existingIndex == null) {
            indexByKey[norm] = result.size
            result.add(film)
        } else {
            val current = result[existingIndex]
            val mergedAlternates = (current.allCandidates() + film.allCandidates())
                .distinctBy { it.source.url to it.id }
                .filterNot { it.source.url == current.source.url && it.id == current.id }
            result[existingIndex] = current.copy(
                poster = current.poster.ifBlank { film.poster },
                label = current.label.ifBlank { film.label },
                typeName = current.typeName.ifBlank { film.typeName },
                alternates = mergedAlternates,
            )
        }
    }
    return result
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

fun isPlayableUrl(value: String): Boolean {
    if (!isWebUrl(value)) return false
    val path = runCatching { URI(value).path.orEmpty() }.getOrNull()
        ?: value.substringBefore('?').substringBefore('#')
    return path.substringAfterLast('.').lowercase() in setOf("mp4", "m3u8")
}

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
