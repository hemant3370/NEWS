package com.hemant.myfeed.data

import java.net.URI
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class Article(
    val title: String,
    val summary: String,
    val url: String,
    val category: String,
    val source: String,
    val published: String,
    val image: String = "",
)

data class Feed(val category: String, val url: String, val source: String = "BBC News")

// Built-in fallback, used until the database list arrives or when it is empty.
val defaultFeeds = listOf(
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

// shortcut: the Comics section is recognised by its database name; add a flag in the database if more such sections appear.
fun isComics(category: String): Boolean = category.equals("Comics", ignoreCase = true)

// Sections shown only to readers in one country (ISO 3166 code); every other section is shown everywhere.
private val regionalSections = mapOf("india" to "IN", "cities" to "IN", "us" to "US")

fun forCountry(feeds: List<Feed>, country: String): List<Feed> =
    feeds.filter { regionalSections[it.category.lowercase()]?.equals(country, ignoreCase = true) ?: true }

/** Front-page default: a shuffled mix of every news source, except Comics and the many local Cities feeds. */
const val TOP_STORIES = "Top Stories"

/** Section the front page opens on: Top Stories, unless Comics is all there is. */
fun firstNewsCategory(feeds: List<Feed>): String = if (feeds.any { !isComics(it.category) }) TOP_STORIES else feeds.first().category

/** Sources behind a section; Top Stories draws on every news section. `source` narrows it to one publisher. */
fun feedsFor(category: String, feeds: List<Feed>, source: String? = null): List<Feed> {
    val section = if (category == TOP_STORIES) feeds.filterNot { isComics(it.category) || it.category.equals("Cities", ignoreCase = true) }
        else feeds.filter { it.category == category }
    return if (source == null) section else section.filter { it.source == source }
}

/** Reads the Realtime Database tree {topic: {source: url}}, keeping its order. */
fun parseFeeds(tree: Map<String, Map<String, Any?>>): List<Feed> = tree.flatMap { (category, sources) ->
    val topic = category.trim()
    if (!isValidTopic(topic)) emptyList()
    else sources.mapNotNull { (source, url) ->
        val link = httpsUpgraded((url as? String)?.trim().orEmpty())
        if (source.isBlank() || !isWebUrl(link)) null else Feed(topic, link, source.trim())
    }
}.ifEmpty { defaultFeeds }

/** Topic becomes a cache file name, so no path separators. */
fun isValidTopic(topic: String): Boolean = topic.isNotEmpty() && topic.length <= 40 && topic.none { it == '/' || it == '\\' }

/** Cleartext traffic is disabled, so http links are upgraded to https. */
fun httpsUpgraded(value: String): String = value.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

/** RSS uses RFC 1123 dates, Atom uses ISO 8601; anything else sorts last. */
fun publishedAt(value: String): Instant? = runCatching {
    ZonedDateTime.parse(value.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
}.recoverCatching { OffsetDateTime.parse(value.trim()).toInstant() }.getOrNull()

/** Story images load over https only, since cleartext traffic is disabled. */
fun imageUrl(value: String?): String =
    value?.trim()?.replace("&amp;", "&")?.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        ?.takeIf { isWebUrl(it) }.orEmpty()

/** "5m ago" / "3h ago" / "2d ago"; blank when the feed's date can't be read. */
fun timeAgo(published: String, now: Instant): String {
    val minutes = Duration.between(publishedAt(published) ?: return "", now).toMinutes()
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 48 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

/** Sections drop stories older than six days, Top Stories older than three; Comics and saved stories are never filtered. */
const val SECTION_MAX_HOURS = 6 * 24L
const val TOP_STORIES_MAX_HOURS = 3 * 24L

/** Age limit for a section, or null for none (Comics: strips stay worth reading). */
fun maxAgeHours(category: String): Long? = when {
    isComics(category) -> null
    category == TOP_STORIES -> TOP_STORIES_MAX_HOURS
    else -> SECTION_MAX_HOURS
}

/** Undated stories are kept, since their age is unknown. */
fun isRecent(published: String, now: Instant, maxHours: Long): Boolean =
    publishedAt(published)?.let { Duration.between(it, now).toHours() < maxHours } ?: true

/** Published within the last hour. */
fun isBreaking(published: String, now: Instant): Boolean =
    publishedAt(published)?.let { Duration.between(it, now).toMinutes() in 0..59 } ?: false

/** First three sentences, for the lead story. */
fun leadSummary(summary: String): String = summary.split(Regex("(?<=[.!?])\\s+")).take(3).joinToString(" ")

fun isWebUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme?.lowercase() in setOf("https", "http") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)

fun filterArticles(articles: List<Article>, query: String): List<Article> {
    val term = query.trim()
    return if (term.isEmpty()) articles else articles.filter {
        it.title.contains(term, ignoreCase = true) || it.summary.contains(term, ignoreCase = true) ||
            it.source.contains(term, ignoreCase = true)
    }
}
