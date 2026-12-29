package com.forexnews.app.util

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object TimeUtils {

    private val en = Locale.ENGLISH

    fun parseIsoOffset(raw: String?): Long? = runCatching {
        OffsetDateTime.parse(raw?.trim()).toInstant().toEpochMilli()
    }.getOrNull()

    fun parseIsoInstant(raw: String?): Long? = runCatching {
        Instant.parse(raw?.trim()).toEpochMilli()
    }.getOrNull()

    fun parseRfc822(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm zzz",
            "dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ssZ"
        )
        for (p in patterns) {
            val fmt = SimpleDateFormat(p, en)
            fmt.isLenient = true
            runCatching { fmt.parse(raw.trim()) }?.getOrNull()?.let { return it.time }
        }
        return null
    }

    fun formatTime(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("HH:mm", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun formatDateShort(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("EEE, MMM d", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun formatDateFull(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun formatDateTime(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun dayOfWeekShort(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("EEE", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun dayOfMonth(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("d", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun monthShort(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("MMM", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun startOfDay(epochMillis: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun isSameDay(a: Long, b: Long, zone: ZoneId): Boolean =
        Instant.ofEpochMilli(a).atZone(zone).toLocalDate() ==
            Instant.ofEpochMilli(b).atZone(zone).toLocalDate()

    /** Forex Factory weeks run Sunday -> Saturday. */
    fun weekDates(zone: ZoneId, now: Long = System.currentTimeMillis()): List<Long> {
        val today: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val daysFromSunday = today.dayOfWeek.value % 7
        val start = today.minusDays(daysFromSunday.toLong())
        return (0..6).map { start.plusDays(it.toLong()).atStartOfDay(zone).toInstant().toEpochMilli() }
    }

    fun relative(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
        if (epochMillis <= 0L) return ""
        val diff = now - epochMillis
        if (diff < 0) {
            val ahead = -diff
            return when {
                ahead < TimeUnit.MINUTES.toMillis(1) -> "in ${TimeUnit.MILLISECONDS.toSeconds(ahead)}s"
                ahead < TimeUnit.HOURS.toMillis(1) -> "in ${TimeUnit.MILLISECONDS.toMinutes(ahead)}m"
                ahead < TimeUnit.DAYS.toMillis(1) -> "in ${TimeUnit.MILLISECONDS.toHours(ahead)}h"
                else -> "in ${TimeUnit.MILLISECONDS.toDays(ahead)}d"
            }
        }
        return when {
            diff < TimeUnit.MINUTES.toMillis(1) -> "just now"
            diff < TimeUnit.HOURS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toMinutes(diff)}m ago"
            diff < TimeUnit.DAYS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toHours(diff)}h ago"
            diff < TimeUnit.DAYS.toMillis(7) -> "${TimeUnit.MILLISECONDS.toDays(diff)}d ago"
            else -> formatDateShort(epochMillis, ZoneId.systemDefault())
        }
    }

    /** e.g. "dec29.2026" for Forex Factory day URLs. */
    fun ffDayParam(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("MMMdd.yyyy", en)
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))
            .lowercase()

    fun formatMillis(epochMillis: Long): String = SimpleDateFormat("HH:mm:ss", en).format(Date(epochMillis))
}
