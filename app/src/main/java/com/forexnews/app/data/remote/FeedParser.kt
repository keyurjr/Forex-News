package com.forexnews.app.data.remote

import com.forexnews.app.domain.FeedItem
import com.forexnews.app.domain.FeedType
import com.forexnews.app.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URI

data class ParsedFeed(
    val title: String,
    val siteUrl: String,
    val type: FeedType,
    val items: List<FeedItem>
)

class FeedParseException(message: String) : Exception(message)

/**
 * Universal source connector: paste any website, RSS/Atom feed, Telegram channel
 * or Instagram profile and it pulls a normalised list of items.
 */
class FeedFetcher(private val client: OkHttpClient) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun detectAndParse(rawUrl: String): ParsedFeed = withContext(Dispatchers.IO) {
        val url = withScheme(rawUrl)
        val lower = url.lowercase()
        when {
            lower.contains("t.me/") -> parseTelegram(url)
            lower.contains("instagram.com") -> parseInstagram(url)
            else -> parseGeneric(url)
        }
    }

    // ---------------------------------------------------------------- Telegram

    private fun parseTelegram(url: String): ParsedFeed {
        val channel = Regex("""t\.me/(?:s/)?([A-Za-z0-9_]+)""")
            .find(url)?.groupValues?.get(1)
            ?: throw FeedParseException("Could not read the Telegram channel name")
        val pageUrl = "https://t.me/s/$channel"
        val html = fetchString(pageUrl)
            ?: throw FeedParseException("Could not load t.me/s/$channel")
        val doc = Jsoup.parse(html)
        val messages = doc.select(".tgme_widget_message")
        if (messages.isEmpty()) {
            throw FeedParseException("No public messages found for @$channel")
        }
        val items = ArrayList<FeedItem>()
        for (message in messages) {
            val post = message.attr("data-post") ?: continue
            val textEl = message.selectFirst(".tgme_widget_message_text") ?: continue
            val text = textEl.text().trim()
            if (text.isEmpty()) continue
            val title = text.lineSequence().first().take(160)
            val dateStr = message.selectFirst(".tgme_widget_message_date")?.attr("datetime")
            val published = TimeUtils.parseIsoOffset(dateStr) ?: 0L
            items += FeedItem(
                feedId = 0L,
                key = post,
                title = title,
                url = "https://t.me/$post",
                publishedMillis = published,
                summary = text.take(500)
            )
        }
        if (items.isEmpty()) {
            throw FeedParseException("Channel @$channel has no readable text posts")
        }
        return ParsedFeed("@$channel", "https://t.me/$channel", FeedType.TELEGRAM, items)
    }

    // --------------------------------------------------------------- Instagram

    private fun parseInstagram(url: String): ParsedFeed {
        val user = Regex("""instagram\.com/([A-Za-z0-9._]+)""")
            .find(url)?.groupValues?.get(1)
            ?: throw FeedParseException("Could not read the Instagram username")
        if (user.equals("p", true) || user.equals("reel", true) || user.equals("stories", true)) {
            throw FeedParseException("Paste an Instagram profile, not a single post")
        }
        val html = fetchString("https://www.instagram.com/$user/")
            ?: throw FeedParseException(
                "Instagram blocked the direct request. Paste an RSS bridge URL for this profile instead."
            )
        val doc = Jsoup.parse(html)
        val script = doc.select("script").firstOrNull { it.data().contains("window._sharedData") }
            ?: throw FeedParseException(
                "Instagram did not expose public posts (login required). Use an RSS bridge URL."
            )
        val raw = runCatching {
            script.data().substringAfter("=").trim().trimEnd(';')
        }.getOrNull()
        val root = runCatching { raw?.let { json.parseToJsonElement(it) } }.getOrNull()
            ?: throw FeedParseException("Could not read Instagram's public data.")
        val timeline = findKey(root, "edge_owner_to_timeline_media")
            ?: throw FeedParseException("No public timeline found for @$user.")
        val edges = timeline.jsonObject["edges"]?.jsonArray
            ?: throw FeedParseException("No public posts found for @$user.")
        val items = ArrayList<FeedItem>()
        for (edge in edges) {
            val node = (edge as? JsonObject)?.get("node") as? JsonObject ?: continue
            val shortcode = (node["shortcode"] as? JsonPrimitive)?.content ?: continue
            val caption = findKey(node, "edge_media_to_caption")
                ?.jsonObject?.get("edges")?.jsonArray
                ?.firstOrNull()?.let { (it as? JsonObject)?.get("node") }
                ?.let { (it as? JsonObject)?.get("text") }
                ?.let { (it as? JsonPrimitive)?.content }.orEmpty()
            val timestamp = (node["taken_at_timestamp"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
            items += FeedItem(
                feedId = 0L,
                key = shortcode,
                title = caption.lineSequence().first().take(160).ifEmpty { "Instagram post by @$user" },
                url = "https://www.instagram.com/p/$shortcode/",
                publishedMillis = timestamp * 1000L,
                summary = caption.take(500)
            )
        }
        if (items.isEmpty()) throw FeedParseException("No public posts could be read for @$user.")
        return ParsedFeed("@$user", "https://www.instagram.com/$user/", FeedType.INSTAGRAM, items)
    }

    private fun findKey(element: JsonElement, key: String): JsonElement? {
        when (element) {
            is JsonObject -> {
                element[key]?.let { return it }
                for ((_, value) in element) {
                    findKey(value, key)?.let { return it }
                }
            }
            is JsonArray -> for (value in element) {
                findKey(value, key)?.let { return it }
            }
            else -> Unit
        }
        return null
    }

    // -------------------------------------------------------------- HTML / RSS

    private fun parseGeneric(url: String): ParsedFeed {
        val body = fetchString(url) ?: throw FeedParseException("Could not load $url")
        if (looksLikeFeed(body)) return parseFeedBody(body, url)

        val doc = Jsoup.parse(body)
        val feedLink = doc.selectFirst(
            "link[type=\"application/rss+xml\"], link[type=\"application/atom+xml\"], " +
                "link[type=\"application/xml\"][rel=\"alternate\"], a[href$=\".xml\"], a[href$=\".rss\"]"
        )
        if (feedLink != null) {
            val feedUrl = abs(feedLink.attr("href"), url)
            val feedBody = fetchString(feedUrl)
            if (feedBody != null && looksLikeFeed(feedBody)) {
                return parseFeedBody(feedBody, feedUrl)
            }
        }
        return parseWebsite(doc, url)
    }

    private fun parseFeedBody(body: String, sourceUrl: String): ParsedFeed {
        val doc = Jsoup.parse(body, "", Parser.xmlParser())
        val root = doc.firstElementChild()
        val isAtom = root?.tagName()?.equals("feed", true) == true
        val host = runCatching { URI(sourceUrl).host }.getOrNull() ?: sourceUrl
        val title = doc.selectFirst("channel > title")?.text()?.trim()
            ?: doc.selectFirst("feed > title")?.text()?.trim()
            ?: host
        val siteUrl = doc.selectFirst("channel > link")?.text()?.trim()?.takeIf { it.startsWith("http") }
            ?: doc.selectFirst("feed > link[href]")?.attr("href")?.trim()
            ?: sourceUrl
        val items = if (isAtom) parseAtom(doc) else parseRss(doc)
        if (items.isEmpty()) throw FeedParseException("The feed loaded but contained no entries")
        return ParsedFeed(title, siteUrl, if (isAtom) FeedType.ATOM else FeedType.RSS, items)
    }

    private fun parseRss(doc: Document): List<FeedItem> {
        val out = ArrayList<FeedItem>()
        for (item in doc.select("item")) {
            val title = item.selectFirst("title")?.text()?.trim().orEmpty()
            if (title.isEmpty()) continue
            val link = (
                item.selectFirst("link")?.text()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: item.selectFirst("link[href]")?.attr("href")?.trim()
                    ?: item.selectFirst("guid")?.text()?.trim()
                ).orEmpty()
            val dateStr = item.selectFirst("pubDate")?.text()
                ?: item.children().firstOrNull { it.tagName().equals("dc:date", true) }?.text()
            val published = TimeUtils.parseRfc822(dateStr)
                ?: TimeUtils.parseIsoInstant(dateStr) ?: 0L
            val encoded = item.children()
                .firstOrNull { it.tagName().equals("content:encoded", true) }?.text()
            val description = item.selectFirst("description")?.text()
            val summary = stripHtml(encoded ?: description ?: "").take(400)
            out += FeedItem(
                feedId = 0L,
                key = link.ifEmpty { title },
                title = title.take(220),
                url = link,
                publishedMillis = published,
                summary = summary
            )
        }
        return out
    }

    private fun parseAtom(doc: Document): List<FeedItem> {
        val out = ArrayList<FeedItem>()
        for (entry in doc.select("entry")) {
            val title = entry.selectFirst("title")?.text()?.trim().orEmpty()
            if (title.isEmpty()) continue
            val link = entry.selectFirst("link[href]")?.attr("href")?.trim().orEmpty()
            val dateStr = entry.selectFirst("published")?.text()
                ?: entry.selectFirst("updated")?.text()
            val published = TimeUtils.parseIsoInstant(dateStr)
                ?: TimeUtils.parseRfc822(dateStr) ?: 0L
            val summary = stripHtml(
                entry.selectFirst("summary")?.text()
                    ?: entry.selectFirst("content")?.text() ?: ""
            ).take(400)
            out += FeedItem(
                feedId = 0L,
                key = link.ifEmpty { title },
                title = title.take(220),
                url = link,
                publishedMillis = published,
                summary = summary
            )
        }
        return out
    }

    private fun parseWebsite(doc: Document, url: String): ParsedFeed {
        val host = runCatching { URI(url).host }.getOrNull() ?: url
        val title = doc.selectFirst("title")?.text()?.trim()?.takeIf { it.isNotEmpty() } ?: host
        val out = ArrayList<FeedItem>()
        val seen = HashSet<String>()
        val candidates = doc.select("article, .post, .entry, .news-item, .story")
        if (candidates.isNotEmpty()) {
            for (candidate in candidates) {
                val a = candidate.selectFirst("a[href]") ?: continue
                addWebsiteItem(a, url, seen, out)
            }
        } else {
            for (a in doc.select("h2 a[href], h3 a[href], h1 a[href], .title a[href]")) {
                addWebsiteItem(a, url, seen, out)
            }
        }
        if (out.isEmpty()) {
            throw FeedParseException(
                "No articles found. If the page needs JavaScript, paste its RSS/Atom feed URL."
            )
        }
        return ParsedFeed(title, url, FeedType.WEBSITE, out)
    }

    private fun addWebsiteItem(
        anchor: Element,
        baseUrl: String,
        seen: MutableSet<String>,
        out: ArrayList<FeedItem>
    ) {
        val href = abs(anchor.attr("href"), baseUrl)
        val text = anchor.text().trim().ifEmpty { anchor.attr("title").trim() }
        if (text.length < 8 || !seen.add(href)) return
        val block = anchor.closest("article, .post, .entry, li, div")
        val summary = block?.select("p")?.firstOrNull()?.text()?.trim()?.take(300).orEmpty()
        out += FeedItem(
            feedId = 0L,
            key = href,
            title = text.take(220),
            url = href,
            publishedMillis = 0L,
            summary = summary
        )
    }

    // ------------------------------------------------------------------ utils

    private fun fetchString(url: String): String? {
        val req = Request.Builder().url(withScheme(url)).headersBrowser().build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    private fun looksLikeFeed(body: String): Boolean {
        val t = body.trimStart()
        return (t.startsWith("<?xml") && (t.contains("<rss") || t.contains("<feed") || t.contains("<rdf:RDF"))) ||
            t.startsWith("<rss") || t.startsWith("<feed")
    }

    private fun stripHtml(value: String): String =
        runCatching { Jsoup.parse(value).text() }
            .getOrDefault(value)
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun abs(href: String, base: String): String = runCatching {
        URI(base).resolve(href).toString()
    }.getOrDefault(href)

    private fun withScheme(url: String): String =
        if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
}
