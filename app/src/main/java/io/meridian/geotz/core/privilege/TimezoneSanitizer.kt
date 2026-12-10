package io.meridian.geotz.core.privilege

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

object TimezoneSanitizer {
    private val ZONE_REGEX = Regex("^[A-Za-z0-9_/+\\-]{1,64}$")
    private val PKG_REGEX = Regex("^[a-zA-Z0-9_.]{1,128}$")

    private val availableZones: Set<String> by lazy {
        ZoneId.getAvailableZoneIds()
    }

    fun isValidIanaTimeZone(zoneId: String): Boolean {
        if (!ZONE_REGEX.matches(zoneId)) return false
        return zoneId in availableZones
    }

    fun isValidPackageName(pkg: String): Boolean {
        return PKG_REGEX.matches(pkg)
    }

    fun formatUtcOffset(zoneId: String, now: Instant = Instant.now()): String {
        if (!isValidIanaTimeZone(zoneId)) return "UTC"
        val offset = ZoneId.of(zoneId).rules.getOffset(now)
        val totalSeconds = offset.totalSeconds
        if (totalSeconds == 0) return "UTC+0"
        val sign = if (totalSeconds > 0) "+" else "-"
        val absSec = abs(totalSeconds)
        val hours = absSec / 3600
        val minutes = (absSec % 3600) / 60
        return if (minutes == 0) {
            "UTC$sign$hours"
        } else {
            "UTC$sign$hours:${minutes.toString().padStart(2, '0')}"
        }
    }

    fun formatDeltaFromDevice(
        targetZoneId: String,
        deviceZoneId: String = ZoneId.systemDefault().id,
        now: Instant = Instant.now()
    ): String {
        if (!isValidIanaTimeZone(targetZoneId) || !isValidIanaTimeZone(deviceZoneId)) {
            return "0h"
        }
        val targetSec = ZoneId.of(targetZoneId).rules.getOffset(now).totalSeconds
        val deviceSec = ZoneId.of(deviceZoneId).rules.getOffset(now).totalSeconds
        val diffSec = targetSec - deviceSec
        if (diffSec == 0) return "0h"
        val sign = if (diffSec > 0) "+" else "-"
        val absMin = abs(diffSec) / 60
        val wholeHours = absMin / 60
        val remMin = absMin % 60
        return if (remMin == 0) {
            "$sign${wholeHours}h"
        } else if (remMin == 30) {
            "$sign${wholeHours}.5h"
        } else {
            "$sign${wholeHours}h${remMin}m"
        }
    }
}
