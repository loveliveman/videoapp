package app.nexttv.data

import android.content.Context
import app.nexttv.domain.Episode
import app.nexttv.domain.Film
import app.nexttv.domain.Library
import app.nexttv.domain.Source
import app.nexttv.domain.WatchRecord
import org.json.JSONArray
import org.json.JSONObject

class LocalLibrary(context: Context) : Library {
    private val preferences = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    @Volatile
    private var cachedHistory: List<WatchRecord>? = null

    override fun sources(): List<Source> =
        if (preferences.contains("sources")) read("sources", ::sourceFromJson) else defaultSources

    override fun saveSources(sources: List<Source>) = write("sources", sources.map(::sourceJson))

    override fun history(): List<WatchRecord> = cachedHistory ?: synchronized(this) {
        cachedHistory ?: read("history") {
            WatchRecord(
                filmFromJson(it.getJSONObject("film")),
                Episode(it.getString("episode"), it.getString("media")),
                it.getLong("position"),
            )
        }.also { cachedHistory = it }
    }

    override fun saveProgress(record: WatchRecord) {
        val records = synchronized(this) {
            val updated = (listOf(record) + history().filterNot { it.film.key == record.film.key }).take(100)
            cachedHistory = updated
            updated
        }
        write("history", records.map {
            JSONObject()
                .put("film", filmJson(it.film))
                .put("episode", it.episode.title)
                .put("media", it.episode.url)
                .put("position", it.positionMs)
        })
    }

    override fun favorites(): List<Film> = read("favorites", ::filmFromJson)

    override fun saveFavorites(films: List<Film>) = write("favorites", films.map(::filmJson))

    private fun <T> read(key: String, decode: (JSONObject) -> T): List<T> {
        val array = JSONArray(preferences.getString(key, "[]") ?: "[]")
        return List(array.length()) { index -> decode(array.getJSONObject(index)) }
    }

    private fun write(key: String, entries: List<JSONObject>) {
        preferences.edit().putString(key, JSONArray(entries).toString()).apply()
    }

    private fun sourceJson(source: Source) = JSONObject()
        .put("name", source.name)
        .put("url", source.url)
        .put("searchable", source.searchable)

    private fun sourceFromJson(item: JSONObject) = Source(
        item.getString("name"), item.getString("url"), item.getBoolean("searchable"),
    )

    private fun filmJson(film: Film) = JSONObject()
        .put("id", film.id)
        .put("source", sourceJson(film.source))
        .put("title", film.title)
        .put("poster", film.poster)
        .put("label", film.label)

    private fun filmFromJson(item: JSONObject) = Film(
        item.getString("id"),
        sourceFromJson(item.getJSONObject("source")),
        item.getString("title"),
        item.optString("poster"),
        item.optString("label"),
    )

    private val defaultSources = listOf(
        Source("魔都资源", "https://www.mdzyapi.com/api.php/provide/vod"),
        Source("天涯资源", "https://ty.tyyszy5.com/api.php/provide/vod/", searchable = false),
        Source("电影天堂", "https://caiji.dyttzyapi.com/api.php/provide/vod"),
        Source("如意云", "https://cj.rycjapi.com/api.php/provide/vod"),
    )
}
