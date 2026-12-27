package dev.kityr.homeostasis.domain.time

import java.time.Instant
import java.time.ZoneId

fun tzOffsetMinForZone(zone: String?, epochMs: Long): Int {
    if (zone.isNullOrEmpty()) return 0
    return try {
        val rules = ZoneId.of(zone).rules
        val offset = rules.getOffset(Instant.ofEpochMilli(epochMs))
        offset.totalSeconds / 60
    } catch (_: Exception) {
        0
    }
}
