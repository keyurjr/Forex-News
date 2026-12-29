package com.forexnews.app.data.remote

import com.forexnews.app.domain.Impact
import com.forexnews.app.domain.NewsItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

/**
 * Parses the Forex Factory news page. The markup is heuristic on purpose so it
 * keeps working when the site tweaks class names.
 */
object NewsParser {

    private val idRegex = Regex("""/news/(\d+)""")
    private val sourceRegex = Regex("""From\s+([^\s,|]+)""", RegexOption.IGNORE_CASE)
    private val agoRegex = Regex(
        """(\d+)\s*(second|sec|min|minute|hour|hr|day|week)s?\s*ago""",
        RegexOption.IGNORE_CASE
    )

    fun parse(html: String, now: Long = System.currentTimeMillis()): List<NewsItem> {
        val doc = Jsoup.parse(html)
        val seen = HashSet<String>()
        val out = ArrayList<NewsItem>()

        for (a in doc.select("a[href]")) {
            val href = a.attr("href")
            val match = idRegex.find(href) ?: continue
            val id = match.groupValues[1]
            if (!seen.add(id)) continue

            val title = a.text().trim().ifEmpty { a.attr("title").trim() }
            if (title.length < 8) continue

            val block = a.closest("div, li, article, tr, section") ?: a.parent()
            val blockText = block?.text().orEmpty()
            val source = sourceRegex.find(blockText)?.groupValues?.get(1)?.trim().orEmpty()
            val published = parseAgo(blockText, now)
            val impact = findImpact(block) ?: findImpact(a) ?: Impact.LOW
            val summary = block?.select("p")?.firstOrNull()?.text()?.trim().orEmpty()
            val image = block?.select("img[src]")?.firstOrNull {
                !it.attr("src").contains("/impact/", ignoreCase = true)
            }?.let { absUrl(it.attr("src")) }.orEmpty()

            out += NewsItem(
                id = id,
                title = title,
                url = absUrl(href),
                source = source,
                impact = impact.name,
                publishedMillis = published,
                summary = summary.take(600),
                imageUrl = image
            )
        }

        return out.sortedByDescending { it.publishedMillis }
    }

    private fun parseAgo(text: String, now: Long): Long {
        val m = agoRegex.find(text) ?: return 0L
        val n = m.groupValues[1].toLongOrNull() ?: return 0L
        val unit = m.groupValues[2].lowercase()
        val ms = when (unit) {
            "second", "sec" -> TimeUnit.SECONDS.toMillis(n)
            "min", "minute" -> TimeUnit.MINUTES.toMillis(n)
            "hour", "hr" -> TimeUnit.HOURS.toMillis(n)
            "day" -> TimeUnit.DAYS.toMillis(n)
            "week" -> TimeUnit.DAYS.toMillis(n * 7)
            else -> 0L
        }
        return if (ms == 0L) 0L else now - ms
    }

    private fun findImpact(e: Element?): Impact? {
        if (e == null) return null
        for (img in e.select("img[src]")) {
            val src = img.attr("src").lowercase()
            when {
                src.contains("high") || src.contains("red") -> return Impact.HIGH
                src.contains("medium") || src.contains("orange") -> return Impact.MEDIUM
                src.contains("low") || src.contains("yellow") -> return Impact.LOW
            }
        }
        val cls = e.attr("class").lowercase()
        return when {
            cls.contains("high") || cls.contains("red") -> Impact.HIGH
            cls.contains("medium") || cls.contains("orange") -> Impact.MEDIUM
            cls.contains("low") || cls.contains("yellow") -> Impact.LOW
            else -> null
        }
    }

    private fun absUrl(href: String): String = when {
        href.startsWith("http://") || href.startsWith("https://") -> href
        href.startsWith("/") -> ForexFactoryApi.BASE_URL + href
        else -> ForexFactoryApi.BASE_URL + "/" + href
    }
}
