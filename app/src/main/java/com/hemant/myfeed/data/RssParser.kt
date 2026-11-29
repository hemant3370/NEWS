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
                    if (fields != null && isImageTag(parser, name)) {
                        if (fields["image"] == null) imageUrl(parser.getAttributeValue(null, "url")).ifEmpty { null }?.let { fields["image"] = it }
                    } else if (name == "item" || name == "entry") {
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
                                link, feed.category, feed.source, fields["pubdate"] ?: fields["published"].orEmpty(),
                                fields["image"] ?: listOf("description", "encoded", "content", "summary")
                                    .map { firstImage(fields[it]) }.firstOrNull { it.isNotEmpty() }.orEmpty())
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

private const val MEDIA_RSS = "http://search.yahoo.com/mrss/"

/** media:content / media:thumbnail (any depth, e.g. inside media:group) and image enclosures. */
private fun isImageTag(parser: XmlPullParser, name: String): Boolean {
    val type = parser.getAttributeValue(null, "type").orEmpty()
    return when {
        parser.namespace == MEDIA_RSS && name == "thumbnail" -> true
        parser.namespace == MEDIA_RSS && name == "content" ->
            type.startsWith("image/") || parser.getAttributeValue(null, "medium") == "image" || type.isEmpty()
        name == "enclosure" -> type.startsWith("image/")
        else -> false
    }
}

private fun firstImage(html: String?): String =
    imageUrl(html?.let { Regex("""<img[^>]+src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) })

private fun plainText(value: String): String = value.replace(Regex("<[^>]*>"), " ")
    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
    .replace(Regex("\\s+"), " ").trim()
