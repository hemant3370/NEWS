package com.hemant.myfeed.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class NewsRepository(context: Context) {
    private val directory = File(context.filesDir, "news").apply { mkdirs() }
    private val parser = RssParser()

    suspend fun cached(category: String): List<Article> = read("feed-$category.json")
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
            write("feed-${feed.category}.json", articles)
            articles
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun read(name: String): List<Article> = withContext(Dispatchers.IO) {
        runCatching {
            val array = JSONArray(AtomicFile(File(directory, name)).openRead().bufferedReader().use { it.readText() })
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                Article(item.getString("title"), item.getString("summary"), item.getString("url"),
                    item.getString("category"), item.getString("source"), item.getString("published"))
            }.filter { isWebUrl(it.url) }
        }.getOrDefault(emptyList())
    }

    private suspend fun write(name: String, articles: List<Article>) = withContext(Dispatchers.IO) {
        val array = JSONArray()
        articles.forEach { article ->
            array.put(JSONObject().apply {
                put("title", article.title); put("summary", article.summary); put("url", article.url)
                put("category", article.category); put("source", article.source); put("published", article.published)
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
