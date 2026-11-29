package com.hemant.myfeed.data

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.Reader

/** Parses RSS and Atom without resolving external entities or accepting executable links. */
class RssParser {
    fun parse(reader: Reader, feed: Feed): List<Article> {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(reader)
        val articles = mutableListOf<Article>()
        var fields: MutableMap<String, String>? = null
        var entryDepth = -1
        var field: String? = null
        var fieldDepth = -1
        val text = StringBuilder()
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.DOCDECL -> error("Document declarations are not supported")
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "item" || name == "entry") {
                        fields = mutableMapOf()
                        entryDepth = parser.depth
                    } else if (fields != null && parser.depth == entryDepth + 1) {
                        field = name
                        fieldDepth = parser.depth
                        text.clear()
                        if (name == "link") {
                            val href = parser.getAttributeValue(null, "href")
                            val rel = parser.getAttributeValue(null, "rel")
                            if (href != null && (rel == null || rel == "alternate")) fields["link"] = href
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> {
                    if (field != null) text.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    if (parser.depth == fieldDepth && field != null) {
                        val value = text.toString().trim()
                        if (value.isNotEmpty()) fields?.set(field, value)
                        field = null
                        fieldDepth = -1
                    }
                    if (parser.depth == entryDepth && fields != null) {
                        val title = plainText(fields["title"].orEmpty())
                        val link = fields["link"].orEmpty().trim()
                        if (title.isNotBlank() && isWebUrl(link)) {
                            articles += Article(title,
                                plainText(fields["description"] ?: fields["summary"] ?: fields["content"].orEmpty()),
                                link, feed.category, feed.source, fields["pubdate"] ?: fields["published"].orEmpty())
                        }
                        fields = null
                        entryDepth = -1
                    }
                }
            }
            parser.nextToken()
        }
        return articles.distinctBy { it.url }.take(80)
    }
}

private fun plainText(value: String): String = value.replace(Regex("<[^>]*>"), " ")
    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
    .replace(Regex("\\s+"), " ").trim()
