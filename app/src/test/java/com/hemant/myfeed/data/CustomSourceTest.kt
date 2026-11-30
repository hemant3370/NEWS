package com.hemant.myfeed.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

class CustomSourceTest {
    private val existing = listOf(Feed("World", "https://feeds.example.com/world.xml", "BBC"))

    private fun check(name: String = "Reuters", url: String = "https://example.com/rss", section: String = "World") =
        validateCustomSource(name, url, section, existing)

    private fun valid(section: String = "World", name: String = "Reuters") =
        SourceCheck.Valid(Feed(section, "https://example.com/rss", name))

    private fun invalid(error: SourceError) = SourceCheck.Invalid(error)

    @Test fun cleansAndAcceptsAValidSource() {
        assertEquals(valid(), check("  Reuters ", url = " example.com/rss ", section = " world "))
        assertEquals(valid(), check(url = "http://example.com/rss"))
        assertEquals(valid("Space"), check(section = "Space"))
    }

    @Test fun rejectsMissingOrOversizedFields() {
        assertEquals(invalid(SourceError.NAME_MISSING), check(" "))
        assertEquals(invalid(SourceError.NAME_TOO_LONG), check("a".repeat(41)))
        assertEquals(invalid(SourceError.SECTION_MISSING), check(section = ""))
        assertEquals(invalid(SourceError.SECTION_INVALID), check(section = "a/b"))
        assertEquals(invalid(SourceError.SECTION_INVALID), check(section = "s".repeat(41)))
        assertEquals(invalid(SourceError.URL_MISSING), check(url = ""))
    }

    @Test fun rejectsReservedSections() {
        assertEquals(invalid(SourceError.SECTION_RESERVED), check(section = "top stories"))
        assertEquals(invalid(SourceError.SECTION_RESERVED), check(section = "Comics"))
    }

    @Test fun rejectsUnsafeOrBrokenAddresses() {
        for (url in listOf("javascript:alert(1)", "file:///etc/hosts", "ftp://example.com/rss", "https://user:pw@example.com/rss", "https://")) {
            assertEquals(url, invalid(SourceError.URL_INVALID), check(url = url))
        }
    }

    @Test fun rejectsDuplicates() {
        assertEquals(invalid(SourceError.DUPLICATE_URL), check(url = "HTTPS://feeds.example.com/world.xml"))
        assertEquals(invalid(SourceError.DUPLICATE_URL), check(url = "http://feeds.example.com/world.xml"))
        assertEquals(invalid(SourceError.DUPLICATE_NAME), check("bbc"))
        // The same name in another section is fine.
        assertEquals(valid("Space", "BBC"), check("BBC", section = "Space"))
    }

    @Test fun mergeKeepsDatabaseFirstAndDropsRepeats() {
        val custom = listOf(Feed("Space", "https://a.example/1", "A"), Feed("World", "HTTPS://feeds.example.com/world.xml", "Copy"))
        assertEquals(existing + custom[0], mergeSources(existing, custom))
    }

    @Test fun fetchErrorsBecomeReaderMessages() {
        assertEquals(SourceError.NOT_A_FEED, SourceError.fromFetchError(XmlPullParserException("bad")))
        assertEquals(SourceError.NOT_A_FEED, SourceError.fromFetchError(FeedException(FeedError.DECLARATION)))
        assertEquals(SourceError.EMPTY, SourceError.fromFetchError(FeedException(FeedError.EMPTY)))
        assertEquals(SourceError.UNREACHABLE, SourceError.fromFetchError(IOException("offline")))
    }
}
