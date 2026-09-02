package com.nseintraday.domain.util

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

object MarketTime {
    val IST: ZoneId = ZoneId.of("Asia/Kolkata")
    val KOLKATA: TimeZone = TimeZone.of("Asia/Kolkata")

    fun toIst(epochMs: Long): ZonedDateTime =
        ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs), IST)

    fun sessionMinutes(epochMs: Long): Int {
        val zdt = toIst(epochMs)
        return zdt.hour * 60 + zdt.minute
    }

    fun isTradingWindow(epochMs: Long, startMin: Int, endMin: Int): Boolean {
        val m = sessionMinutes(epochMs)
        return m in startMin..endMin
    }

    fun sessionAnchorMs(epochMs: Long): Long {
        val zdt = toIst(epochMs)
        val anchor = zdt.toLocalDate().atTime(9, 15).atZone(IST)
        return anchor.toInstant().toEpochMilli()
    }

    fun barIndexInSession(epochMs: Long, barMinutes: Int = 5): Int {
        val anchor = sessionAnchorMs(epochMs)
        val diffMin = (epochMs - anchor) / 60_000
        return (diffMin / barMinutes).toInt()
    }

    fun formatIst(epochMs: Long): String {
        val zdt = toIst(epochMs)
        return String.format("%02d:%02d", zdt.hour, zdt.minute)
    }
}

fun wilsonInterval(successes: Int, total: Int, z: Double = 1.96): Pair<Double, Double> {
    if (total == 0) return 0.0 to 0.0
    val p = successes.toDouble() / total
    val z2 = z * z
    val denom = 1 + z2 / total
    val center = (p + z2 / (2 * total)) / denom
    val margin = z * kotlin.math.sqrt((p * (1 - p) + z2 / (4 * total)) / total) / denom
    return (center - margin).coerceAtLeast(0.0) to (center + margin).coerceAtMost(1.0)
}
