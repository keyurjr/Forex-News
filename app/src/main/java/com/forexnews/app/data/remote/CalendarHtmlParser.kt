package com.forexnews.app.data.remote

import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Impact
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Best-effort parser for Forex Factory day pages. Used when the user browses a
 * day outside the current week. The weekly JSON export is the primary source.
 */
object CalendarHtmlParser {

    private val ET = ZoneId.of("America/New_York")

    private val months = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12
    )

    /** @param dayParam e.g. "dec29.2026" */
    fun parse(html: String, dayParam: String): List<CalEvent> {
        val date = parseDayParam(dayParam) ?: return emptyList()
        val doc = Jsoup.parse(html)
        val out = ArrayList<CalEvent>()

        for (row in doc.select("tr")) {
            val timeCell = row.selectFirst(".calendar__time, td.calendar__time") ?: continue
            val timeText = timeCell.text().trim()
            val currency = (row.selectFirst(".calendar__currency")?.text() ?: "").trim().uppercase()
            if (currency.isEmpty()) continue
            val title = (row.selectFirst(".calendar__event")?.text() ?: "").trim()
            if (title.isEmpty()) continue

            val impact = impactOf(row.selectFirst(".calendar__impact"))
            val actual = row.selectFirst(".calendar__actual")?.text()?.trim().orEmpty()
            val forecast = row.selectFirst(".calendar__forecast")?.text()?.trim().orEmpty()
            val previous = row.selectFirst(".calendar__previous")?.text()?.trim().orEmpty()
            val epoch = resolveTime(date, timeText) ?: continue
            val id = "$currency|$epoch|${title.hashCode()}"

            out += CalEvent(
                id = id,
                title = title,
                country = currency,
                epochMillis = epoch,
                impact = impact.name,
                forecast = forecast,
                previous = previous,
                actual = actual
            )
        }
        return out
    }

    private fun impactOf(element: Element?): Impact {
        if (element == null) return Impact.LOW
        for (img in element.select("img[src]")) {
            val src = img.attr("src").lowercase()
            when {
                src.contains("high") || src.contains("red") -> return Impact.HIGH
                src.contains("medium") || src.contains("orange") -> return Impact.MEDIUM
                src.contains("low") || src.contains("yellow") -> return Impact.LOW
            }
        }
        val cls = element.attr("class").lowercase()
        return when {
            cls.contains("high") || cls.contains("red") -> Impact.HIGH
            cls.contains("medium") || cls.contains("orange") -> Impact.MEDIUM
            else -> Impact.LOW
        }
    }

    private fun resolveTime(date: LocalDate, timeText: String): Long? {
        val match = Regex("""(\d{1,2}):(\d{2})""").find(timeText) ?: run {
            // All-day / tentative events
            return ZonedDateTime.of(date, java.time.LocalTime.MIDNIGHT, ET).toInstant().toEpochMilli()
        }
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour > 23 || minute > 59) return null
        return ZonedDateTime.of(
            date,
            java.time.LocalTime.of(hour, minute),
            ET
        ).toInstant().toEpochMilli()
    }

    private fun parseDayParam(param: String): LocalDate? {
        val m = Regex("""([A-Za-z]{3})(\d{1,2})\.(\d{4})""", RegexOption.IGNORE_CASE)
            .find(param) ?: return null
        val month = months[m.groupValues[1].lowercase(Locale.ENGLISH)] ?: return null
        val day = m.groupValues[2].toInt()
        val year = m.groupValues[3].toInt()
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }
}
