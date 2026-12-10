package io.meridian.geotz.core.privilege

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.Process
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class ShizukuUserService : IPrivilegedBridge.Stub {

    @Keep
    constructor()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context)

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun grantMockLocation(packageName: String): Boolean {
        if (!TimezoneSanitizer.isValidPackageName(packageName)) return false
        val res = execArgs(listOf("appops", "set", packageName, "android:mock_location", "allow"))
        return res.first == 0
    }

    override fun setSystemTimeZone(zoneId: String): String {
        if (!TimezoneSanitizer.isValidIanaTimeZone(zoneId)) {
            return "ERR|invalid_zone|${readCurrentZone()}"
        }

        // Disable automatic timezone detection first so time_zone_detector doesn't overwrite us
        execArgs(listOf("settings", "put", "global", "auto_time_zone", "0"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            execArgs(listOf("cmd", "time_zone_detector", "set_auto_detection_enabled", "false"))
        }

        // Strategy A: Direct IAlarmManager binder call inside privileged process
        if (tryAlarmManagerBinder(zoneId)) {
            Thread.sleep(120)
            val verified = readCurrentZone()
            if (verified == zoneId) return "OK|IAlarmManager|$verified"
        }

        // Strategy B: Android 12+ time_zone_detector manual suggestion
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            execArgs(listOf("cmd", "time_zone_detector", "suggest_manual_time_zone", "--zone_id", zoneId))
            Thread.sleep(150)
            val verified = readCurrentZone()
            if (verified == zoneId) return "OK|time_zone_detector|$verified"
        }

        // Strategy C: service call alarm fallback
        execArgs(listOf("service", "call", "alarm", "3", "s16", zoneId))
        Thread.sleep(120)
        var verified = readCurrentZone()
        if (verified == zoneId) return "OK|service_call_alarm|$verified"

        // Strategy D: If Shizuku itself runs as root (uid 0), setprop + broadcast directly
        if (Process.myUid() == 0) {
            execArgs(listOf("setprop", "persist.sys.timezone", zoneId))
            execArgs(
                listOf(
                    "am", "broadcast",
                    "-a", "android.intent.action.TIMEZONE_CHANGED",
                    "--es", "time-zone", zoneId
                )
            )
            Thread.sleep(150)
            verified = readCurrentZone()
            if (verified == zoneId) return "OK|setprop_uid0|$verified"
        }

        return "ERR|rom_restricted|$verified"
    }

    override fun restoreAutoTimeZone(): Boolean {
        val r1 = execArgs(listOf("settings", "put", "global", "auto_time_zone", "1"))
        val r2 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            execArgs(listOf("cmd", "time_zone_detector", "set_auto_detection_enabled", "true"))
        } else {
            0 to ""
        }
        return r1.first == 0 || r2.first == 0
    }

    override fun getSystemTimeZone(): String = readCurrentZone()

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun tryAlarmManagerBinder(zoneId: String): Boolean {
        return runCatching {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            val binder = getService.invoke(null, Context.ALARM_SERVICE) as? IBinder ?: return false
            val stubClass = Class.forName("android.app.IAlarmManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val alarmService = asInterface.invoke(null, binder) ?: return false
            val setTz = alarmService.javaClass.getMethod("setTimeZone", String::class.java)
            setTz.invoke(alarmService, zoneId)
            true
        }.getOrDefault(false)
    }

    private fun readCurrentZone(): String {
        val (code, out) = execArgs(listOf("getprop", "persist.sys.timezone"))
        val prop = out.trim()
        return if (code == 0 && prop.isNotEmpty()) prop else TimeZone.getDefault().id
    }

    private fun execArgs(args: List<String>): Pair<Int, String> {
        return runCatching {
            val process = ProcessBuilder(args)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val finished = process.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return -1 to "timeout"
            }
            process.exitValue() to output.trim()
        }.getOrElse { -1 to (it.message ?: "exec error") }
    }
}
