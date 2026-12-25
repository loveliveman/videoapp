package app.nexttv.data

import android.text.Html
import app.nexttv.domain.Catalog
import app.nexttv.domain.CatalogCategory
import app.nexttv.domain.CatalogPage
import app.nexttv.domain.Film
import app.nexttv.domain.FilmDetail
import app.nexttv.domain.Source
import app.nexttv.domain.parseEpisodes
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class CmsCatalog : Catalog {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
    private val jsonp = Regex("""^[\w$.]+\s*\(([\s\S]*)\)\s*;?$""")
    private val userAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"

    override suspend fun search(source: Source, query: String): List<Film> =
        films(request(source, "wd" to query), source)

    override suspend fun categories(source: Source): List<CatalogCategory> {
        val entries = request(source).get("class")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return emptyList()
        return entries.mapNotNull { entry ->
            if (!entry.isJsonObject) return@mapNotNull null
            val item = entry.asJsonObject
            val id = item.text("type_id").trim()
            val name = item.text("type_name").trim()
            if (id.isBlank() || name.isBlank()) null else CatalogCategory(id, name)
        }.distinctBy(CatalogCategory::id)
    }

    override suspend fun browse(source: Source, page: Int): CatalogPage = browse(source, page, null)

    override suspend fun browse(source: Source, page: Int, categoryId: String?): CatalogPage {
        val response = request(source, "pg" to page.toString(), categoryId)
        val pageCount = response.text("pagecount").toIntOrNull()?.coerceAtLeast(1) ?: 1
        return CatalogPage(films(response, source), page, pageCount)
    }

    override suspend fun detail(film: Film): FilmDetail {
        val response = request(film.source, "ids" to film.id)
        val item = response.getAsJsonArray("list").firstOrNull()?.asJsonObject
            ?: throw IOException("找不到影片详情")
        val media = item.get("vod_play_url")
        val groups = when {
            media == null || media.isJsonNull -> emptyList()
            media.isJsonArray -> media.asJsonArray.map { it.asString }
            else -> media.asString.split("$$$")
        }
        return FilmDetail(
            film = film,
            description = Html.fromHtml(item.text("vod_content"), Html.FROM_HTML_MODE_COMPACT)
                .toString().trim(),
            episodes = parseEpisodes(groups),
        )
    }

    private suspend fun request(
        source: Source,
        parameter: Pair<String, String>? = null,
        categoryId: String? = null,
    ): JsonObject {
        val url = source.url.toHttpUrl().newBuilder()
            .apply {
                if (parameter != null) {
                    setQueryParameter("ac", "detail")
                    setQueryParameter(parameter.first, parameter.second)
                }
                if (categoryId != null) setQueryParameter("t", categoryId)
            }
            .build()
        val origin = "${url.scheme}://${url.host}" +
            if (url.port != -1 && url.port != 80 && url.port != 443) ":${url.port}" else ""
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.5")
            .header("Referer", "$origin/")
            .build()
        val body = suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        val result = runCatching {
                            if (!it.isSuccessful) throw IOException("视频源返回 HTTP ${it.code}")
                            it.body?.string() ?: throw IOException("视频源返回空响应")
                        }
                        continuation.resumeWith(result)
                    }
                }
            })
        }
        return withContext(Dispatchers.Default) {
            val raw = body.trim().removePrefix("\uFEFF").trim()
            val payload = jsonp.matchEntire(raw)?.groupValues?.get(1) ?: raw
            val parsed = JsonParser.parseString(payload)
            if (!parsed.isJsonObject ||
                (parameter != null && parsed.asJsonObject.get("list")?.isJsonArray != true)
            ) {
                throw IOException("视频源返回了不兼容的数据")
            }
            parsed.asJsonObject
        }
    }

    private fun films(response: JsonObject, source: Source): List<Film> =
        response.getAsJsonArray("list").mapNotNull { entry ->
            if (!entry.isJsonObject) return@mapNotNull null
            val item = entry.asJsonObject
            val id = item.text("vod_id").takeIf(String::isNotBlank) ?: return@mapNotNull null
            Film(
                id = id,
                source = source,
                title = item.text("vod_name").trim().ifBlank { "未命名影片" },
                poster = item.text("vod_pic"),
                label = item.text("vod_remarks").ifBlank { item.text("vod_year") },
                typeName = item.text("type_name"),
            )
        }

    private fun JsonObject.text(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
}

