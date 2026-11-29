package com.hemant.myfeed.data

import org.junit.Assert.*
import org.junit.Test

class RssParserTest {
    private val feed = Feed("World", "https://example.com/rss", "Example")
    private val parser = RssParser()

    @Test fun rssDecodesCdataAndDeduplicatesValidLinks() {
        val xml = """<rss><channel>
            <item><title>A &amp; B</title><description><![CDATA[<p>A useful <b>summary</b>.</p>]]></description><link>https://example.com/a</link><pubDate>Today</pubDate></item>
            <item><title>Duplicate</title><link>https://example.com/a</link></item>
            <item><title>Unsafe</title><link>javascript:alert(1)</link></item>
            <item><title>Missing link</title></item>
        </channel></rss>"""
        val result = parser.parse(xml.reader(), feed)
        assertEquals(1, result.size)
        assertEquals("A & B", result.single().title)
        assertEquals("A useful summary .", result.single().summary)
        assertEquals("World", result.single().category)
    }

    @Test fun atomUsesAlternateLinkAndNestedSummary() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><entry>
            <title>Science</title><link rel="self" href="https://example.com/api"/>
            <link rel="alternate" href="https://example.com/story"/>
            <summary><div>Nested <b>content</b></div></summary><published>2026-11-29</published>
        </entry></feed>"""
        val result = parser.parse(xml.reader(), feed).single()
        assertEquals("https://example.com/story", result.url)
        assertEquals("Nested content", result.summary)
    }

    @Test fun readsImagesFromMediaEnclosureOrHtml() {
        val xml = """<rss xmlns:media="http://search.yahoo.com/mrss/"><channel>
            <item><title>Media</title><link>https://example.com/1</link><media:thumbnail url="http://img.example.com/1.jpg"/></item>
            <item><title>Group</title><link>https://example.com/2</link><media:group><media:content url="https://img.example.com/2.jpg" medium="image"/></media:group></item>
            <item><title>Enclosure</title><link>https://example.com/3</link><enclosure url="https://img.example.com/3.jpg" type="image/jpeg"/></item>
            <item><title>Html</title><link>https://example.com/4</link><description><![CDATA[<p>Hi</p><img src="https://img.example.com/4.jpg?a=1&amp;b=2">]]></description></item>
            <item><title>Video</title><link>https://example.com/5</link><enclosure url="https://example.com/5.mp4" type="video/mp4"/></item>
            <item><title>Unsafe</title><link>https://example.com/6</link><media:thumbnail url="javascript:alert(1)"/></item>
        </channel></rss>"""
        assertEquals(listOf("https://img.example.com/1.jpg", "https://img.example.com/2.jpg", "https://img.example.com/3.jpg",
            "https://img.example.com/4.jpg?a=1&b=2", "", ""), parser.parse(xml.reader(), feed).map { it.image })
    }

    @Test fun declarationsAreRejected() {
        val xml = """<!DOCTYPE rss [<!ENTITY test SYSTEM "file:///etc/passwd">]><rss><channel/></rss>"""
        assertThrows(Exception::class.java) { parser.parse(xml.reader(), feed) }
    }

    @Test fun emptyFeedIsEmpty() { assertTrue(parser.parse("<rss><channel/></rss>".reader(), feed).isEmpty()) }

    @Test fun linksRequireWebSchemeAndHost() {
        assertTrue(isWebUrl("https://example.com/a"))
        listOf("javascript:alert(1)", "file:///a", "https:///missing", "https://user:pass@example.com").forEach {
            assertFalse(it, isWebUrl(it))
        }
    }

    @Test fun searchMatchesCaseInsensitivelyAndTrims() {
        val articles = listOf(Article("New discovery", "A lunar mission", "https://example.com", "Science", "Example", ""))
        assertEquals(articles, filterArticles(articles, " LUNAR "))
        assertEquals(articles, filterArticles(articles, ""))
        assertTrue(filterArticles(articles, "football").isEmpty())
    }
}
