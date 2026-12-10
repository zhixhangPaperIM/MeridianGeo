package io.meridian.geotz.core.privilege

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.meridian.geotz.BuildConfig
import io.meridian.geotz.core.location.MockLocationController
import io.meridian.geotz.core.model.PrivilegeDiagnostics
import io.meridian.geotz.core.model.PrivilegeMode
import io.meridian.geotz.core.model.TimeZoneApplyResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.TimeZone

class PrivilegeManager(private val context: Context) {

    companion object {
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SHIZUKU_REQ_CODE = 4201
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _diagnostics = MutableStateFlow(PrivilegeDiagnostics())
    val diagnostics: StateFlow<PrivilegeDiagnostics> = _diagnostics.asStateFlow()

    @Volatile
    private var rootCached: Boolean? = null

    @Volatile
    private var bridgeService: IPrivilegedBridge? = null

    @Volatile
    private var bridgeWaiter: CompletableDeferred<IPrivilegedBridge?>? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context, ShizukuUserService::class.java)
        )
            .daemon(false)
            .processNameSuffix("privileged")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val bridge = IPrivilegedBridge.Stub.asInterface(service)
            bridgeService = bridge
            bridgeWaiter?.complete(bridge)
            scope.launch { refreshDiagnostics(recheckRoot = false) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bridgeService = null
            bridgeWaiter?.complete(null)
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        scope.launch { refreshDiagnostics(recheckRoot = false) }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        bridgeService = null
        scope.launch { refreshDiagnostics(recheckRoot = false) }
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_REQ_CODE) {
            scope.launch {
                refreshDiagnostics(recheckRoot = false)
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    ensureShizukuBound()
                }
            }
        }
    }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
    }

    suspend fun refreshDiagnostics(recheckRoot: Boolean = true): PrivilegeDiagnostics =
        withContext(Dispatchers.IO) {
            val rootOk = if (recheckRoot || rootCached == null) {
                RootExecutor.isRootAvailable().also { rootCached = it }
            } else {
                rootCached ?: false
            }

            val shizukuInstalled = isPackageInstalled(SHIZUKU_PACKAGE)
            val shizukuRunning = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            val shizukuPerm = if (shizukuRunning) {
                runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                    .getOrDefault(false)
            } else {
                false
            }
            val shizukuUid = if (shizukuRunning && shizukuPerm) {
                runCatching { ensureShizukuBound()?.uid }.getOrNull()
            } else {
                null
            }

            val mode = when {
                rootOk -> PrivilegeMode.ROOT
                shizukuRunning && shizukuPerm -> PrivilegeMode.SHIZUKU
                else -> PrivilegeMode.STANDARD
            }

            val mockOk = MockLocationController.isMockLocationAllowed(context)
            val fineLocOk = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

            PrivilegeDiagnostics(
                activeMode = mode,
                rootAvailable = rootOk,
                shizukuInstalled = shizukuInstalled,
                shizukuRunning = shizukuRunning,
                shizukuPermissionGranted = shizukuPerm,
                shizukuUid = shizukuUid,
                mockLocationGranted = mockOk,
                locationPermissionGranted = fineLocOk,
                notificationPermissionGranted = notifOk
            ).also { _diagnostics.value = it }
        }

    suspend fun ensureMockLocationAppOp(): Boolean = withContext(Dispatchers.IO) {
        if (MockLocationController.isMockLocationAllowed(context)) return@withContext true
        val diag = refreshDiagnostics(recheckRoot = rootCached == null)
        val pkg = context.packageName

        if (diag.rootAvailable && RootExecutor.grantMockLocation(pkg)) {
            refreshDiagnostics(recheckRoot = false)
            return@withContext MockLocationController.isMockLocationAllowed(context)
        }
        if (diag.shizukuRunning && diag.shizukuPermissionGranted) {
            val bridge = ensureShizukuBound()
            val ok = runCatching { bridge?.grantMockLocation(pkg) == true }.getOrDefault(false)
            if (ok) {
                refreshDiagnostics(recheckRoot = false)
                return@withContext MockLocationController.isMockLocationAllowed(context)
            }
        }
        MockLocationController.isMockLocationAllowed(context)
    }

    suspend fun applyTimeZone(zoneId: String): TimeZoneApplyResult = withContext(Dispatchers.IO) {
        if (!TimezoneSanitizer.isValidIanaTimeZone(zoneId)) {
            return@withContext TimeZoneApplyResult(
                applied = false,
                modeUsed = _diagnostics.value.activeMode,
                method = "validation",
                actualSystemZoneId = TimeZone.getDefault().id,
                needsManualFallback = false,
                detail = "Invalid timezone ID: $zoneId"
            )
        }

        val diag = refreshDiagnostics(recheckRoot = rootCached == null)

        if (diag.rootAvailable) {
            val (ok, detail) = RootExecutor.setSystemTimeZone(zoneId)
            val actual = RootExecutor.getSystemTimeZone()
            if (ok) {
                return@withContext TimeZoneApplyResult(
                    applied = true,
                    modeUsed = PrivilegeMode.ROOT,
                    method = detail,
                    actualSystemZoneId = actual,
                    needsManualFallback = false
                )
            }
        }

        if (diag.shizukuRunning && diag.shizukuPermissionGranted) {
            val bridge = ensureShizukuBound()
            if (bridge != null) {
                val reply = runCatching { bridge.setSystemTimeZone(zoneId) }.getOrNull().orEmpty()
                val parts = reply.split("|")
                if (parts.firstOrNull() == "OK") {
                    return@withContext TimeZoneApplyResult(
                        applied = true,
                        modeUsed = PrivilegeMode.SHIZUKU,
                        method = parts.getOrNull(1) ?: "Shizuku",
                        actualSystemZoneId = parts.getOrNull(2) ?: zoneId,
                        needsManualFallback = false
                    )
                } else {
                    val actual = parts.getOrNull(2) ?: TimeZone.getDefault().id
                    return@withContext TimeZoneApplyResult(
                        applied = false,
                        modeUsed = PrivilegeMode.SHIZUKU,
                        method = parts.getOrNull(1) ?: "restricted",
                        actualSystemZoneId = actual,
                        needsManualFallback = true,
                        detail = reply
                    )
                }
            }
        }

        TimeZoneApplyResult(
            applied = false,
            modeUsed = diag.activeMode,
            method = "standard_fallback",
            actualSystemZoneId = TimeZone.getDefault().id,
            needsManualFallback = true
        )
    }

    suspend fun restoreAutoTimeZone(): Boolean = withContext(Dispatchers.IO) {
        val diag = refreshDiagnostics(recheckRoot = rootCached == null)
        if (diag.rootAvailable && RootExecutor.restoreAutoTimeZone()) {
            return@withContext true
        }
        if (diag.shizukuRunning && diag.shizukuPermissionGranted) {
            val bridge = ensureShizukuBound()
            if (bridge != null && runCatching { bridge.restoreAutoTimeZone() }.getOrDefault(false)) {
                return@withContext true
            }
        }
        false
    }

    fun requestShizukuPermission(): Boolean {
        return runCatching {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
            if (Shizuku.isPreV11()) return false
            Shizuku.requestPermission(SHIZUKU_REQ_CODE)
            true
        }.getOrDefault(false)
    }

    private suspend fun ensureShizukuBound(): IPrivilegedBridge? {
        bridgeService?.let { existing ->
            if (existing.asBinder().pingBinder()) return existing
            bridgeService = null
        }
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!running || !granted) return null

        val deferred = CompletableDeferred<IPrivilegedBridge?>()
        bridgeWaiter = deferred
        return try {
            withContext(Dispatchers.Main) {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            }
            withTimeoutOrNull(3000L) { deferred.await() }
        } catch (_: Throwable) {
            null
        } finally {
            if (bridgeWaiter === deferred) bridgeWaiter = null
        }
    }

    fun openShizukuApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openDeveloperOptions() {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openDateTimeSettings() {
        val intent = Intent(Settings.ACTION_DATE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun release() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
    }
}
