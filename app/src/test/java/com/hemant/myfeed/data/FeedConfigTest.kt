package com.hemant.myfeed.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class FeedConfigTest {
    @Test fun readsTopicsInOrderAndDropsBadEntries() {
        val tree = linkedMapOf<String, Map<String, Any?>>(
            "World" to linkedMapOf("BBC" to "http://example.com/world", "CNN" to "https://example.com/cnn",
                "Bad" to "javascript:alert(1)", "Number" to 42L, " " to "https://example.com/blank"),
            "../evil" to mapOf("X" to "https://example.com/evil"),
            "Comics" to mapOf("XKCD" to "https://xkcd.com/atom.xml"),
        )
        assertEquals(listOf(Feed("World", "https://example.com/world", "BBC"), Feed("World", "https://example.com/cnn", "CNN"),
            Feed("Comics", "https://xkcd.com/atom.xml", "XKCD")), parseFeeds(tree))
    }

    @Test fun fallsBackToDefaultsWhenEmpty() {
        assertEquals(defaultFeeds, parseFeeds(emptyMap()))
        assertEquals(defaultFeeds, parseFeeds(mapOf("World" to mapOf("Bad" to "ftp://x"))))
    }

    @Test fun readsRssAndAtomDates() {
        assertEquals(Instant.parse("2026-11-28T10:00:00Z"), publishedAt("Sat, 28 Nov 2026 10:00:00 GMT"))
        assertEquals(Instant.parse("2026-11-28T10:00:00Z"), publishedAt("2026-11-28T12:00:00+02:00"))
        assertNull(publishedAt("yesterday"))
    }

    @Test fun formatsAgeAndBreaking() {
        val now = Instant.parse("2026-11-29T12:00:00Z")
        assertEquals("5m ago", timeAgo("2026-11-29T11:55:00Z", now))
        assertEquals("3h ago", timeAgo("Sun, 29 Nov 2026 09:00:00 GMT", now))
        assertEquals("2d ago", timeAgo("2026-11-27T11:00:00Z", now))
        assertEquals("", timeAgo("someday", now))
        assertEquals(true, isBreaking("2026-11-29T11:30:00Z", now))
        assertEquals(false, isBreaking("2026-11-29T10:30:00Z", now))
        assertEquals(true, isRecent("2026-11-27T13:00:00Z", now, TOP_STORIES_MAX_HOURS))
        assertEquals(false, isRecent("2026-11-26T11:00:00Z", now, TOP_STORIES_MAX_HOURS))
        assertEquals(true, isRecent("2026-11-24T13:00:00Z", now, SECTION_MAX_HOURS))
        assertEquals(false, isRecent("2026-11-23T11:00:00Z", now, SECTION_MAX_HOURS))
        assertEquals(true, isRecent("no date", now, SECTION_MAX_HOURS))
        assertEquals(null, maxAgeHours("Comics"))
        assertEquals(TOP_STORIES_MAX_HOURS, maxAgeHours(TOP_STORIES))
        assertEquals(SECTION_MAX_HOURS, maxAgeHours("World"))
    }

    @Test fun leadSummaryKeepsThreeSentences() {
        assertEquals("One. Two? Three!", leadSummary("One. Two? Three! Four."))
        assertEquals("No full stop", leadSummary("No full stop"))
    }

    @Test fun frontPageSkipsComics() {
        val feeds = listOf(Feed("Comics", "https://a.example/c"), Feed("World", "https://a.example/w"))
        assertEquals(TOP_STORIES, firstNewsCategory(feeds))
        assertEquals(feeds.drop(1), feedsFor(TOP_STORIES, feeds))
        assertEquals(feeds.drop(1), feedsFor(TOP_STORIES, feeds + Feed("Cities", "https://a.example/d")))
        assertEquals(emptyList<Feed>(), forCountry(listOf(Feed("Cities", "https://a.example/d")), "US"))
        assertEquals(feeds.take(1), feedsFor("Comics", feeds))
        assertEquals("Comics", firstNewsCategory(feeds.take(1)))
    }

    @Test fun indiaSectionOnlyInIndia() {
        val feeds = listOf(Feed("India", "https://a.example/i"), Feed("World", "https://a.example/w"))
        assertEquals(feeds, forCountry(feeds, "in"))
        assertEquals(feeds.drop(1), forCountry(feeds, "US"))
        assertEquals(feeds.drop(1), forCountry(feeds, ""))
    }

    @Test fun usSectionOnlyInUs() {
        val feeds = listOf(Feed("US", "https://a.example/u"), Feed("World", "https://a.example/w"))
        assertEquals(feeds, forCountry(feeds, "us"))
        assertEquals(feeds.drop(1), forCountry(feeds, "IN"))
    }

    @Test fun narrowsASectionToOneSource() {
        val feeds = listOf(Feed("World", "https://a.example/1", "BBC"), Feed("World", "https://a.example/2", "CNN"),
            Feed("Science", "https://a.example/3", "BBC"))
        assertEquals(listOf(feeds[0]), feedsFor("World", feeds, "BBC"))
        assertEquals(listOf(feeds[0], feeds[2]), feedsFor(TOP_STORIES, feeds, "BBC"))
        assertEquals(emptyList<Feed>(), feedsFor("World", feeds, "Gone"))
        assertEquals(feeds.take(2), feedsFor("World", feeds, null))
    }
}
