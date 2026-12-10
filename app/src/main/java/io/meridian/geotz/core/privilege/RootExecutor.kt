package io.meridian.geotz.core.privilege

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object RootExecutor {

    private fun execSu(command: String, timeoutSec: Long = 5): Pair<Int, String> {
        return runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return -1 to "timeout"
            }
            process.exitValue() to output.trim()
        }.getOrElse { -1 to (it.message ?: "su failed") }
    }

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        val (code, out) = execSu("id", timeoutSec = 4)
        code == 0 && out.contains("uid=0")
    }

    suspend fun grantMockLocation(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!TimezoneSanitizer.isValidPackageName(packageName)) return@withContext false
        val (code, _) = execSu("appops set $packageName android:mock_location allow")
        code == 0
    }

    suspend fun getSystemTimeZone(): String = withContext(Dispatchers.IO) {
        val (code, out) = execSu("getprop persist.sys.timezone")
        val tz = out.trim()
        if (code == 0 && tz.isNotEmpty()) tz else TimeZone.getDefault().id
    }

    suspend fun setSystemTimeZone(zoneId: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!TimezoneSanitizer.isValidIanaTimeZone(zoneId)) {
            return@withContext false to "invalid_zone"
        }

        val disableAutoCmd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "settings put global auto_time_zone 0 && cmd time_zone_detector set_auto_detection_enabled false && cmd time_zone_detector suggest_manual_time_zone --zone_id $zoneId"
        } else {
            "settings put global auto_time_zone 0"
        }
        execSu(disableAutoCmd)
        Thread.sleep(150)

        var current = readCurrentZoneRaw()
        if (current == zoneId) return@withContext true to "time_zone_detector"

        // Fallback to alarm service transaction and direct prop + broadcast
        execSu("service call alarm 3 s16 $zoneId")
        Thread.sleep(120)
        current = readCurrentZoneRaw()
        if (current == zoneId) return@withContext true to "service_call_alarm"

        execSu("setprop persist.sys.timezone $zoneId && am broadcast -a android.intent.action.TIMEZONE_CHANGED --es time-zone $zoneId")
        Thread.sleep(150)
        current = readCurrentZoneRaw()
        if (current == zoneId) return@withContext true to "setprop_broadcast"

        false to "current=$current"
    }

    suspend fun restoreAutoTimeZone(): Boolean = withContext(Dispatchers.IO) {
        val cmd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "settings put global auto_time_zone 1 && cmd time_zone_detector set_auto_detection_enabled true"
        } else {
            "settings put global auto_time_zone 1"
        }
        val (code, _) = execSu(cmd)
        code == 0
    }

    private fun readCurrentZoneRaw(): String {
        val (code, out) = execSu("getprop persist.sys.timezone")
        val prop = out.trim()
        return if (code == 0 && prop.isNotEmpty()) prop else TimeZone.getDefault().id
    }
}
