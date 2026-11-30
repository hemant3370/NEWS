package com.hemant.myfeed.data

import org.xmlpull.v1.XmlPullParserException

// Reader-added sources, kept on the device next to the database catalog. Shared contract with iOS: see NEWS-IOS/SYNC.md.

sealed interface SourceCheck {
    data class Valid(val feed: Feed) : SourceCheck
    data class Invalid(val error: SourceError) : SourceCheck
}

/**
 * Checks a source the reader typed in before it is fetched; returns the cleaned feed or the message to show.
 * `existing` is every source currently on screen, database and custom alike.
 */
fun validateCustomSource(name: String, url: String, section: String, existing: List<Feed>): SourceCheck {
    val name = name.trim()
    val section = section.trim()
    var link = url.trim()
    // People paste "example.com/rss"; assume https.
    if (link.isNotEmpty() && "://" !in link) link = "https://$link"
    link = httpsUpgraded(link)

    fun fail(error: SourceError) = SourceCheck.Invalid(error)
    if (name.isEmpty()) return fail(SourceError.NAME_MISSING)
    if (name.length > 40) return fail(SourceError.NAME_TOO_LONG)
    if (section.isEmpty()) return fail(SourceError.SECTION_MISSING)
    if (section.equals(TOP_STORIES, ignoreCase = true) || isComics(section)) return fail(SourceError.SECTION_RESERVED)
    if (!isValidTopic(section)) return fail(SourceError.SECTION_INVALID)
    if (link.isEmpty()) return fail(SourceError.URL_MISSING)
    if (!isWebUrl(link)) return fail(SourceError.URL_INVALID)
    if (existing.any { it.url.equals(link, ignoreCase = true) }) return fail(SourceError.DUPLICATE_URL)
    // Reuse the spelling of a section that already exists, so "world" joins "World".
    val topic = existing.firstOrNull { it.category.equals(section, ignoreCase = true) }?.category ?: section
    if (existing.any { it.category == topic && it.source.equals(name, ignoreCase = true) }) return fail(SourceError.DUPLICATE_NAME)
    return SourceCheck.Valid(Feed(topic, link, name))
}

/** Database list first, then the reader's own sources; a URL the database later adds is shown once. */
fun mergeSources(remote: List<Feed>, custom: List<Feed>): List<Feed> {
    val seen = remote.mapTo(mutableSetOf()) { it.url.lowercase() }
    return remote + custom.filter { seen.add(it.url.lowercase()) }
}

enum class SourceError(val message: String) {
    NAME_MISSING("Give the source a name."),
    NAME_TOO_LONG("Keep the name to 40 characters or fewer."),
    SECTION_MISSING("Choose or type a section."),
    SECTION_RESERVED("That section name is reserved. Choose another."),
    SECTION_INVALID("Section names can be up to 40 characters and can’t contain / or \\."),
    URL_MISSING("Enter the feed’s web address."),
    URL_INVALID("Enter a web address that starts with https://."),
    DUPLICATE_URL("This feed is already in your sections."),
    DUPLICATE_NAME("That section already has a source with this name."),
    UNREACHABLE("Couldn’t reach this feed. Check the address and your connection."),
    NOT_A_FEED("This address isn’t an RSS or Atom feed."),
    EMPTY("This feed has no stories with web links."),
    SAVE_FAILED("Couldn’t save this change. Please try again.");

    companion object {
        /** Maps a failed test fetch to what the reader can act on. */
        fun fromFetchError(error: Throwable): SourceError = when {
            error is XmlPullParserException -> NOT_A_FEED
            error is FeedException && error.reason == FeedError.EMPTY -> EMPTY
            error is FeedException && error.reason != FeedError.UNAVAILABLE -> NOT_A_FEED
            else -> UNREACHABLE
        }
    }
}
