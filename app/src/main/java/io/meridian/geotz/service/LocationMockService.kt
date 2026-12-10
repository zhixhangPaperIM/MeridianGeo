package io.meridian.geotz.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.meridian.geotz.MainActivity
import io.meridian.geotz.MeridianApp
import io.meridian.geotz.R
import io.meridian.geotz.core.location.LocationDriftEngine
import io.meridian.geotz.core.location.MockLocationController
import io.meridian.geotz.core.location.MockLocationResult
import io.meridian.geotz.core.model.ActiveMockState
import io.meridian.geotz.core.model.IpGeoInfo
import io.meridian.geotz.core.model.PrivilegeMode
import io.meridian.geotz.core.model.SyncHistoryItem
import io.meridian.geotz.core.privilege.TimezoneSanitizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.TimeZone
import java.util.UUID

data class ServiceRuntimeState(
    val isRunning: Boolean = false,
    val isSyncing: Boolean = false,
    val anchorLat: Double = 35.6762,
    val anchorLon: Double = 139.6503,
    val driftedLat: Double = 35.6762,
    val driftedLon: Double = 139.6503,
    val cityLabel: String = "",
    val countryLabel: String = "",
    val countryCode: String = "",
    val timezoneId: String = TimeZone.getDefault().id,
    val timezoneApplied: Boolean = false,
    val timezoneNeedsManualFallback: Boolean = false,
    val mockPermissionMissing: Boolean = false,
    val privilegeUsed: PrivilegeMode = PrivilegeMode.STANDARD,
    val ipGeo: IpGeoInfo? = null,
    val lastError: String? = null,
    val autoMonitorActive: Boolean = false,
    val isCustomFineTuned: Boolean = false,
    val lastSyncedAt: Long? = null
)

class LocationMockService : Service() {

    companion object {
        private const val CHANNEL_ID = "meridian_active_sync"
        private const val NOTIF_ID = 1042

        const val ACTION_SYNC_FROM_IP = "io.meridian.geotz.action.SYNC_FROM_IP"
        const val ACTION_APPLY_COORDS = "io.meridian.geotz.action.APPLY_COORDS"
        const val ACTION_STOP_AND_RESTORE = "io.meridian.geotz.action.STOP_AND_RESTORE"
        const val ACTION_UPDATE_MONITOR = "io.meridian.geotz.action.UPDATE_MONITOR"

        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LON = "extra_lon"
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_COUNTRY = "extra_country"
        const val EXTRA_COUNTRY_CODE = "extra_country_code"
        const val EXTRA_TZ = "extra_tz"
        const val EXTRA_CUSTOM_TUNED = "extra_custom_tuned"
        const val EXTRA_APPLY_TZ = "extra_apply_tz"

        private val _runtimeState = MutableStateFlow(ServiceRuntimeState())
        val runtimeState: StateFlow<ServiceRuntimeState> = _runtimeState.asStateFlow()

        fun startSyncFromIp(context: Context) {
            val intent = Intent(context, LocationMockService::class.java).apply {
                action = ACTION_SYNC_FROM_IP
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startApplyTarget(
            context: Context,
            lat: Double,
            lon: Double,
            city: String,
            country: String,
            countryCode: String,
            timezoneId: String,
            customFineTuned: Boolean,
            applyTimezone: Boolean = true
        ) {
            val intent = Intent(context, LocationMockService::class.java).apply {
                action = ACTION_APPLY_COORDS
                putExtra(EXTRA_LAT, lat)
                putExtra(EXTRA_LON, lon)
                putExtra(EXTRA_CITY, city)
                putExtra(EXTRA_COUNTRY, country)
                putExtra(EXTRA_COUNTRY_CODE, countryCode)
                putExtra(EXTRA_TZ, timezoneId)
                putExtra(EXTRA_CUSTOM_TUNED, customFineTuned)
                putExtra(EXTRA_APPLY_TZ, applyTimezone)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopAndRestore(context: Context) {
            val intent = Intent(context, LocationMockService::class.java).apply {
                action = ACTION_STOP_AND_RESTORE
            }
            if (_runtimeState.value.isRunning) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun refreshMonitor(context: Context) {
            if (!_runtimeState.value.isRunning) return
            val intent = Intent(context, LocationMockService::class.java).apply {
                action = ACTION_UPDATE_MONITOR
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val driftEngine = LocationDriftEngine()
    private lateinit var mockController: MockLocationController
    private var loopJob: Job? = null
    private var debounceSyncJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var callbackIgnoreUntilMs: Long = 0L

    private val app by lazy { application as MeridianApp }

    override fun onCreate() {
        super.onCreate()
        mockController = MockLocationController(this)
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground(_runtimeState.value)

        when (intent?.action) {
            ACTION_SYNC_FROM_IP -> {
                serviceScope.launch { performIpSync(isAutoTrigger = false) }
            }

            ACTION_APPLY_COORDS -> {
                debounceSyncJob?.cancel()
                val lat = intent.getDoubleExtra(EXTRA_LAT, _runtimeState.value.anchorLat)
                val lon = intent.getDoubleExtra(EXTRA_LON, _runtimeState.value.anchorLon)
                val city = intent.getStringExtra(EXTRA_CITY).orEmpty()
                val country = intent.getStringExtra(EXTRA_COUNTRY).orEmpty()
                val cc = intent.getStringExtra(EXTRA_COUNTRY_CODE).orEmpty()
                val tz = intent.getStringExtra(EXTRA_TZ).orEmpty().ifBlank { TimeZone.getDefault().id }
                val tuned = intent.getBooleanExtra(EXTRA_CUSTOM_TUNED, false)
                val applyTz = intent.getBooleanExtra(EXTRA_APPLY_TZ, true)
                serviceScope.launch {
                    applyTargetCoordinates(
                        lat = lat,
                        lon = lon,
                        city = city,
                        country = country,
                        countryCode = cc,
                        timezoneId = tz,
                        customFineTuned = tuned,
                        applyTimezone = applyTz,
                        fetchedGeo = _runtimeState.value.ipGeo
                    )
                }
            }

            ACTION_UPDATE_MONITOR -> {
                serviceScope.launch { syncMonitorRegistration() }
            }

            ACTION_STOP_AND_RESTORE -> {
                serviceScope.launch { performStopAndRestore() }
            }
        }
        return START_STICKY
    }

    private suspend fun performIpSync(isAutoTrigger: Boolean) {
        _runtimeState.value = _runtimeState.value.copy(
            isSyncing = true,
            lastError = null,
            mockPermissionMissing = false
        )
        val geo = try {
            val settings = app.store.currentSettings()
            val res = app.ipGeoRepository.fetchCurrentIpGeo(settings)
            val parsed = res.getOrNull()
            if (parsed == null) {
                val msg = res.exceptionOrNull()?.message ?: "IP geolocation lookup failed"
                _runtimeState.value = _runtimeState.value.copy(
                    isSyncing = false,
                    lastError = msg
                )
                updateNotification()
                return
            }
            parsed
        } catch (ce: kotlinx.coroutines.CancellationException) {
            _runtimeState.value = _runtimeState.value.copy(isSyncing = false)
            throw ce
        }

        val current = _runtimeState.value
        if (isAutoTrigger && current.isRunning &&
            current.ipGeo?.ip == geo.ip &&
            current.timezoneId == geo.timezoneId
        ) {
            _runtimeState.value = current.copy(isSyncing = false, ipGeo = geo)
            updateNotification()
            return
        }

        applyTargetCoordinates(
            lat = geo.latitude,
            lon = geo.longitude,
            city = geo.city,
            country = geo.country,
            countryCode = geo.countryCode,
            timezoneId = geo.timezoneId,
            customFineTuned = false,
            applyTimezone = true,
            fetchedGeo = geo
        )
    }

    private suspend fun applyTargetCoordinates(
        lat: Double,
        lon: Double,
        city: String,
        country: String,
        countryCode: String,
        timezoneId: String,
        customFineTuned: Boolean,
        applyTimezone: Boolean,
        fetchedGeo: IpGeoInfo?
    ) {
        val mockGranted = app.privilegeManager.ensureMockLocationAppOp()
        val tzResult = if (applyTimezone && TimezoneSanitizer.isValidIanaTimeZone(timezoneId)) {
            app.privilegeManager.applyTimeZone(timezoneId)
        } else null

        driftEngine.reset()
        val settings = app.store.currentSettings()
        val firstPoint = driftEngine.nextPoint(
            anchorLat = lat,
            anchorLon = lon,
            driftEnabled = settings.driftEnabled,
            radiusMeters = settings.driftRadiusMeters,
            intervalSec = settings.updateIntervalSec
        )

        val pushRes = if (mockGranted) mockController.pushLocation(firstPoint) else MockLocationResult.PermissionDenied
        val mockOk = pushRes is MockLocationResult.Success
        val mockMissing = pushRes is MockLocationResult.PermissionDenied
        val pushErr = (pushRes as? MockLocationResult.Error)?.message

        val now = System.currentTimeMillis()
        val resolvedCity = city.ifBlank { "%.4f, %.4f".format(lat, lon) }

        val tzApplied = tzResult?.applied == true || TimeZone.getDefault().id == timezoneId
        val nextState = _runtimeState.value.copy(
            isRunning = mockOk || tzApplied,
            isSyncing = false,
            anchorLat = lat,
            anchorLon = lon,
            driftedLat = firstPoint.latitude,
            driftedLon = firstPoint.longitude,
            cityLabel = resolvedCity,
            countryLabel = country,
            countryCode = countryCode,
            timezoneId = timezoneId,
            timezoneApplied = tzApplied,
            timezoneNeedsManualFallback = tzResult?.needsManualFallback == true && !tzApplied,
            mockPermissionMissing = mockMissing,
            privilegeUsed = tzResult?.modeUsed ?: app.privilegeManager.diagnostics.value.activeMode,
            ipGeo = fetchedGeo ?: _runtimeState.value.ipGeo,
            lastError = pushErr,
            autoMonitorActive = settings.autoMonitorNetwork,
            isCustomFineTuned = customFineTuned,
            lastSyncedAt = now
        )
        _runtimeState.value = nextState

        app.store.saveActiveState(
            ActiveMockState(
                latitude = lat,
                longitude = lon,
                city = resolvedCity,
                country = country,
                countryCode = countryCode,
                timezoneId = timezoneId,
                ip = fetchedGeo?.ip ?: _runtimeState.value.ipGeo?.ip.orEmpty(),
                isp = fetchedGeo?.isp ?: _runtimeState.value.ipGeo?.isp.orEmpty(),
                providerName = fetchedGeo?.providerName ?: _runtimeState.value.ipGeo?.providerName.orEmpty(),
                latencyMs = fetchedGeo?.latencyMs ?: _runtimeState.value.ipGeo?.latencyMs ?: 0L,
                isCustomFineTuned = customFineTuned,
                updatedAt = now
            )
        )

        app.store.appendHistory(
            SyncHistoryItem(
                id = UUID.randomUUID().toString(),
                ip = fetchedGeo?.ip ?: if (customFineTuned) "Map Pin" else "Preset",
                city = resolvedCity,
                country = country,
                countryCode = countryCode,
                latitude = lat,
                longitude = lon,
                timezoneId = timezoneId,
                privilegeMode = nextState.privilegeUsed,
                timezoneApplied = tzApplied,
                timestamp = now
            )
        )

        if (mockOk) {
            startLocationLoop()
        } else {
            loopJob?.cancel()
        }

        syncMonitorRegistration()
        updateNotification()
        requestTileRefresh()
    }

    private fun startLocationLoop() {
        loopJob?.cancel()
        loopJob = serviceScope.launch {
            while (isActive) {
                val settings = app.store.currentSettings()
                val current = _runtimeState.value
                val point = driftEngine.nextPoint(
                    anchorLat = current.anchorLat,
                    anchorLon = current.anchorLon,
                    driftEnabled = settings.driftEnabled,
                    radiusMeters = settings.driftRadiusMeters,
                    intervalSec = settings.updateIntervalSec
                )
                val res = mockController.pushLocation(point)
                when (res) {
                    MockLocationResult.Success -> {
                        _runtimeState.value = _runtimeState.value.copy(
                            driftedLat = point.latitude,
                            driftedLon = point.longitude,
                            mockPermissionMissing = false
                        )
                    }
                    MockLocationResult.PermissionDenied -> {
                        _runtimeState.value = _runtimeState.value.copy(
                            mockPermissionMissing = true
                        )
                        break
                    }
                    is MockLocationResult.Error -> {
                        _runtimeState.value = _runtimeState.value.copy(
                            lastError = res.message
                        )
                    }
                }
                delay(settings.updateIntervalSec.coerceIn(1, 10) * 1000L)
            }
        }
    }

    private suspend fun syncMonitorRegistration() {
        val settings = app.store.currentSettings()
        if (settings.autoMonitorNetwork && _runtimeState.value.isRunning) {
            registerNetworkCallback()
            _runtimeState.value = _runtimeState.value.copy(autoMonitorActive = true)
        } else {
            unregisterNetworkCallback()
            _runtimeState.value = _runtimeState.value.copy(autoMonitorActive = false)
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        callbackIgnoreUntilMs = SystemClock.elapsedRealtime() + 3500L
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scheduleDebouncedNetworkSync()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scheduleDebouncedNetworkSync()
            }

            override fun onLost(network: Network) {
                scheduleDebouncedNetworkSync()
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(cb) }
        networkCallback = null
        debounceSyncJob?.cancel()
    }

    private fun scheduleDebouncedNetworkSync() {
        if (SystemClock.elapsedRealtime() < callbackIgnoreUntilMs) return
        debounceSyncJob?.cancel()
        debounceSyncJob = serviceScope.launch {
            delay(2500L)
            val settings = app.store.currentSettings()
            if (settings.autoMonitorNetwork && _runtimeState.value.isRunning) {
                performIpSync(isAutoTrigger = true)
            }
        }
    }

    private suspend fun performStopAndRestore() {
        loopJob?.cancel()
        unregisterNetworkCallback()
        mockController.stop()
        app.privilegeManager.restoreAutoTimeZone()
        app.store.saveActiveState(null)

        _runtimeState.value = ServiceRuntimeState(
            isRunning = false,
            timezoneId = TimeZone.getDefault().id
        )
        requestTileRefresh()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun promoteToForeground(state: ServiceRuntimeState) {
        val notif = buildNotification(state)
        val hasLocPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (hasLocPerm) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIF_ID, notif, type)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (hasLocPerm) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(_runtimeState.value))
    }

    private fun buildNotification(state: ServiceRuntimeState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val syncIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, LocationMockService::class.java).apply { action = ACTION_SYNC_FROM_IP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val restoreIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, LocationMockService::class.java).apply { action = ACTION_STOP_AND_RESTORE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val place = state.cityLabel.ifBlank { getString(R.string.app_name) }
        val offset = TimezoneSanitizer.formatUtcOffset(state.timezoneId)
        val title = if (state.isSyncing) {
            "${getString(R.string.app_name)} · ..."
        } else {
            getString(R.string.notif_title_active, place)
        }
        val body = getString(R.string.notif_body_active, state.timezoneId, offset)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_meridian)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, getString(R.string.notif_action_sync), syncIntent)
            .addAction(0, getString(R.string.notif_action_restore), restoreIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, MeridianTileService::class.java)
            )
        }
    }

    override fun onDestroy() {
        loopJob?.cancel()
        unregisterNetworkCallback()
        mockController.stop()
        serviceScope.cancel()
        super.onDestroy()
    }
}
