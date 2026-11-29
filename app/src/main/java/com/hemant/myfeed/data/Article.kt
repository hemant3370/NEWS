package com.hemant.myfeed.data

import java.net.URI

data class Article(
    val title: String,
    val summary: String,
    val url: String,
    val category: String,
    val source: String,
    val published: String,
)

data class Feed(val category: String, val url: String, val source: String = "BBC News")

val feeds = listOf(
    Feed("Headlines", "https://feeds.bbci.co.uk/news/rss.xml"),
    Feed("World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
    Feed("Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml"),
    Feed("Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml"),
    Feed("Business", "https://feeds.bbci.co.uk/news/business/rss.xml"),
    Feed("Health", "https://feeds.bbci.co.uk/news/health/rss.xml"),
    Feed("Sports", "https://feeds.bbci.co.uk/sport/rss.xml", "BBC Sport"),
    Feed("Politics", "https://feeds.bbci.co.uk/news/politics/rss.xml"),
    Feed("Culture", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml"),
)

fun isWebUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme in setOf("https", "http") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)

fun filterArticles(articles: List<Article>, query: String): List<Article> {
    val term = query.trim()
    return if (term.isEmpty()) articles else articles.filter {
        it.title.contains(term, ignoreCase = true) || it.summary.contains(term, ignoreCase = true) ||
            it.source.contains(term, ignoreCase = true)
    }
}
