package com.hemant.myfeed.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class NewsRepository(context: Context) {
    private val directory = File(context.filesDir, "news").apply { mkdirs() }
    private val parser = RssParser()

    suspend fun cached(category: String): List<Article> {
        val now = java.time.Instant.now()
        val maxHours = maxAgeHours(category) ?: return read("feed-$category.json")
        return read("feed-$category.json").filter { isRecent(it.published, now, maxHours) }
    }
    suspend fun saved(): List<Article> = read("saved.json")
    suspend fun saveBookmarks(articles: List<Article>) = write("saved.json", articles)

    suspend fun fetch(feed: Feed): List<Article> = withContext(Dispatchers.IO) {
        val connection = URL(feed.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("User-Agent", "NEWS/3.0 (Android RSS reader)")
            connection.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
            check(connection.responseCode in 200..299) { "Feed unavailable" }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var count = input.read(buffer)
                while (count != -1) {
                    check(output.size() + count <= 2_000_000) { "Feed too large" }
                    output.write(buffer, 0, count)
                    count = input.read(buffer)
                }
                output.toByteArray()
            }
            check(bytes.size <= 2_000_000) { "Feed too large" }
            val articles = parser.parse(bytes.toString(Charsets.UTF_8).reader(), feed)
            check(articles.isNotEmpty()) { "No stories in this feed" }
            articles
        } finally {
            connection.disconnect()
        }
    }

    /** Fetches every source of one topic, skipping the ones that fail, and merges them newest first. */
    /** `mix`: the newest few from each source, shuffled once here so the order holds until the next refresh. */
    suspend fun fetchTopic(feeds: List<Feed>, category: String, mix: Boolean = false): List<Article> = coroutineScope {
        val results = feeds.map { feed -> async { runCatching { fetch(feed) } } }.awaitAll()
        results.forEach { result -> (result.exceptionOrNull() as? CancellationException)?.let { throw it } }
        val now = java.time.Instant.now()
        val maxHours = maxAgeHours(category)
        val fetched = results.map { result -> result.getOrDefault(emptyList())
            .filter { maxHours == null || isRecent(it.published, now, maxHours) }.sortedByDescending { publishedAt(it.published) } }
        val articles = if (mix) fetched.flatMap { it.take(8) }
            .distinctBy { it.url }.shuffled().take(150)
            else fetched.flatten().distinctBy { it.url }.sortedByDescending { publishedAt(it.published) }.take(150)
        check(articles.isNotEmpty()) { "No stories in this topic" }
        write("feed-$category.json", articles)
        articles
    }

    private suspend fun read(name: String): List<Article> = withContext(Dispatchers.IO) {
        runCatching {
            val array = JSONArray(AtomicFile(File(directory, name)).openRead().bufferedReader().use { it.readText() })
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                Article(item.getString("title"), item.getString("summary"), item.getString("url"),
                    item.getString("category"), item.getString("source"), item.getString("published"), imageUrl(item.optString("image")))
            }.filter { isWebUrl(it.url) }
        }.getOrDefault(emptyList())
    }

    private suspend fun write(name: String, articles: List<Article>) = withContext(Dispatchers.IO) {
        val array = JSONArray()
        articles.forEach { article ->
            array.put(JSONObject().apply {
                put("title", article.title); put("summary", article.summary); put("url", article.url)
                put("category", article.category); put("source", article.source); put("published", article.published); put("image", article.image)
            })
        }
        val file = AtomicFile(File(directory, name))
        val stream = file.startWrite()
        try {
            stream.write(array.toString().toByteArray())
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }
}
