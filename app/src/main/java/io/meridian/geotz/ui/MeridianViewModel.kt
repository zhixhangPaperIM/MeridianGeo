package io.meridian.geotz.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.meridian.geotz.MeridianApp
import io.meridian.geotz.core.astro.SolarAtmosphere
import io.meridian.geotz.core.astro.SolarState
import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.model.IpGeoInfo
import io.meridian.geotz.core.model.PrivilegeDiagnostics
import io.meridian.geotz.core.model.ProviderBenchmark
import io.meridian.geotz.core.model.SavedPlace
import io.meridian.geotz.core.model.SyncHistoryItem
import io.meridian.geotz.service.LocationMockService
import io.meridian.geotz.service.ServiceRuntimeState
import io.meridian.geotz.ui.map.SlippyTileCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class MeridianUiState(
    val settings: AppSettings = AppSettings(),
    val savedPlaces: List<SavedPlace> = emptyList(),
    val history: List<SyncHistoryItem> = emptyList(),
    val serviceState: ServiceRuntimeState = ServiceRuntimeState(),
    val diagnostics: PrivilegeDiagnostics = PrivilegeDiagnostics(),
    val probedGeo: IpGeoInfo? = null,
    val isProbingIp: Boolean = false,
    val isBenchmarking: Boolean = false,
    val benchmarks: List<ProviderBenchmark> = emptyList(),
    val nowInstant: Instant = Instant.now(),
    val deviceZoneId: String = TimeZone.getDefault().id
) {
    val displayLat: Double
        get() = when {
            serviceState.isRunning -> serviceState.anchorLat
            probedGeo != null -> probedGeo.latitude
            else -> 35.6762
        }

    val displayLon: Double
        get() = when {
            serviceState.isRunning -> serviceState.anchorLon
            probedGeo != null -> probedGeo.longitude
            else -> 139.6503
        }

    val displayDriftedLat: Double
        get() = if (serviceState.isRunning) serviceState.driftedLat else displayLat

    val displayDriftedLon: Double
        get() = if (serviceState.isRunning) serviceState.driftedLon else displayLon

    val displayCity: String
        get() = when {
            serviceState.isRunning && serviceState.cityLabel.isNotBlank() -> serviceState.cityLabel
            probedGeo != null -> probedGeo.city
            else -> "Tokyo"
        }

    val displayCountry: String
        get() = when {
            serviceState.isRunning && serviceState.countryLabel.isNotBlank() -> serviceState.countryLabel
            probedGeo != null -> probedGeo.country
            else -> ""
        }

    val displayCountryCode: String
        get() = when {
            serviceState.isRunning && serviceState.countryCode.isNotBlank() -> serviceState.countryCode
            probedGeo != null -> probedGeo.countryCode
            else -> "JP"
        }

    val displayTimezoneId: String
        get() = when {
            serviceState.isRunning -> serviceState.timezoneId
            probedGeo != null -> probedGeo.timezoneId
            else -> deviceZoneId
        }

    val displayIpInfo: IpGeoInfo?
        get() = if (serviceState.isRunning) serviceState.ipGeo ?: probedGeo else probedGeo

    val solarState: SolarState
        get() = SolarAtmosphere.calculateSolarState(displayLat, displayLon, nowInstant)
}

class MeridianViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MeridianApp
    val tileCache: SlippyTileCache = app.tileCache

    private val _probedGeo = MutableStateFlow<IpGeoInfo?>(null)
    private val _isProbingIp = MutableStateFlow(false)
    private val _isBenchmarking = MutableStateFlow(false)
    private val _benchmarks = MutableStateFlow<List<ProviderBenchmark>>(emptyList())
    private val _nowInstant = MutableStateFlow(Instant.now())
    private val _deviceZoneId = MutableStateFlow(TimeZone.getDefault().id)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val tzReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_TIMEZONE_CHANGED) {
                TimeZone.setDefault(null)
                _deviceZoneId.value = TimeZone.getDefault().id
            }
        }
    }

    private val extraStateFlow = combine(
        _probedGeo,
        _isProbingIp,
        _isBenchmarking,
        _benchmarks,
        _nowInstant
    ) { geo, probing, benching, benchList, now ->
        ExtraState(geo, probing, benching, benchList, now)
    }

    private data class ExtraState(
        val probedGeo: IpGeoInfo?,
        val isProbingIp: Boolean,
        val isBenchmarking: Boolean,
        val benchmarks: List<ProviderBenchmark>,
        val nowInstant: Instant
    )

    private val coreFlow = combine(
        app.store.settingsFlow,
        app.store.savedPlacesFlow,
        app.store.historyFlow,
        LocationMockService.runtimeState,
        app.privilegeManager.diagnostics
    ) { settings, places, history, service, diag ->
        CoreState(settings, places, history, service, diag)
    }

    private data class CoreState(
        val settings: AppSettings,
        val savedPlaces: List<SavedPlace>,
        val history: List<SyncHistoryItem>,
        val serviceState: ServiceRuntimeState,
        val diagnostics: PrivilegeDiagnostics
    )

    val uiState: StateFlow<MeridianUiState> = combine(
        coreFlow,
        extraStateFlow,
        _deviceZoneId
    ) { core, extra, devTz ->
        MeridianUiState(
            settings = core.settings,
            savedPlaces = core.savedPlaces,
            history = core.history,
            serviceState = core.serviceState,
            diagnostics = core.diagnostics,
            probedGeo = extra.probedGeo,
            isProbingIp = extra.isProbingIp,
            isBenchmarking = extra.isBenchmarking,
            benchmarks = extra.benchmarks,
            nowInstant = extra.nowInstant,
            deviceZoneId = devTz
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MeridianUiState()
    )

    private val isZh: Boolean
        get() = Locale.getDefault().language == "zh"

    init {
        val filter = IntentFilter(Intent.ACTION_TIMEZONE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(tzReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            app.registerReceiver(tzReceiver, filter)
        }

        viewModelScope.launch {
            while (isActive) {
                _nowInstant.value = Instant.now()
                val tz = TimeZone.getDefault().id
                if (_deviceZoneId.value != tz) _deviceZoneId.value = tz
                delay(1000L)
            }
        }

        viewModelScope.launch {
            app.store.settingsFlow.collect { settings ->
                tileCache.updateClientSettings(settings)
            }
        }

        viewModelScope.launch {
            app.privilegeManager.refreshDiagnostics(recheckRoot = true)
            probeIpOnly(silent = true)
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            app.privilegeManager.refreshDiagnostics(recheckRoot = true)
            TimeZone.setDefault(null)
            _deviceZoneId.value = TimeZone.getDefault().id
        }
    }

    fun probeIpOnly(silent: Boolean = false) {
        if (_isProbingIp.value) return
        viewModelScope.launch {
            _isProbingIp.value = true
            val settings = app.store.currentSettings()
            val res = app.ipGeoRepository.fetchCurrentIpGeo(settings)
            res.onSuccess { geo ->
                _probedGeo.value = geo
                if (!silent) {
                    emitMsg(if (isZh) "已探测出口 IP: ${geo.ip} (${geo.city})" else "Detected IP: ${geo.ip} (${geo.city})")
                }
            }.onFailure { err ->
                if (!silent) {
                    emitMsg(if (isZh) "IP 解析失败: ${err.message}" else "IP lookup failed: ${err.message}")
                }
            }
            _isProbingIp.value = false
        }
    }

    fun syncFromIp() {
        LocationMockService.startSyncFromIp(app)
        viewModelScope.launch {
            delay(400)
            app.privilegeManager.refreshDiagnostics(recheckRoot = false)
        }
    }

    fun applyPlace(place: SavedPlace) {
        LocationMockService.startApplyTarget(
            context = app,
            lat = place.latitude,
            lon = place.longitude,
            city = place.city.ifBlank { place.name },
            country = place.country,
            countryCode = place.countryCode,
            timezoneId = place.timezoneId,
            customFineTuned = false,
            applyTimezone = true
        )
        emitMsg(if (isZh) "正在应用预设: ${place.name}" else "Applying preset: ${place.name}")
    }

    fun applyHistoryItem(item: SyncHistoryItem) {
        LocationMockService.startApplyTarget(
            context = app,
            lat = item.latitude,
            lon = item.longitude,
            city = item.city,
            country = item.country,
            countryCode = item.countryCode,
            timezoneId = item.timezoneId,
            customFineTuned = false,
            applyTimezone = true
        )
        emitMsg(if (isZh) "正在复用历史节点: ${item.city}" else "Reapplying: ${item.city}")
    }

    fun applyFineTunedCoordinates(lat: Double, lon: Double) {
        val current = uiState.value
        LocationMockService.startApplyTarget(
            context = app,
            lat = lat,
            lon = lon,
            city = current.displayCity,
            country = current.displayCountry,
            countryCode = current.displayCountryCode,
            timezoneId = current.displayTimezoneId,
            customFineTuned = true,
            applyTimezone = true
        )
        emitMsg(if (isZh) "已应用微调坐标" else "Fine-tuned coordinates applied")
    }

    fun stopAndRestore() {
        LocationMockService.stopAndRestore(app)
        viewModelScope.launch {
            delay(500)
            TimeZone.setDefault(null)
            _deviceZoneId.value = TimeZone.getDefault().id
            emitMsg(if (isZh) "已恢复真实定位与自动时区" else "Restored real location & auto timezone")
        }
    }

    fun savePlace(
        name: String,
        lat: Double,
        lon: Double,
        city: String,
        country: String,
        countryCode: String,
        timezoneId: String
    ) {
        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { city.ifBlank { "%.3f, %.3f".format(lat, lon) } }
            val place = SavedPlace(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                city = city.ifBlank { cleanName },
                country = country,
                countryCode = countryCode,
                latitude = lat,
                longitude = lon,
                timezoneId = timezoneId,
                createdAt = System.currentTimeMillis()
            )
            app.store.addOrUpdatePlace(place)
            emitMsg(if (isZh) "已收藏: $cleanName" else "Saved: $cleanName")
        }
    }

    fun renamePlace(place: SavedPlace, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            app.store.addOrUpdatePlace(place.copy(name = clean))
            emitMsg(if (isZh) "已重命名为 $clean" else "Renamed to $clean")
        }
    }

    fun deletePlace(id: String) {
        viewModelScope.launch {
            app.store.deletePlace(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            app.store.clearHistory()
            emitMsg(if (isZh) "已清空同步历史" else "Sync history cleared")
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            app.store.updateSettings(transform)
            LocationMockService.refreshMonitor(app)
        }
    }

    fun runBenchmarks() {
        if (_isBenchmarking.value) return
        viewModelScope.launch {
            _isBenchmarking.value = true
            val settings = app.store.currentSettings()
            _benchmarks.value = app.ipGeoRepository.benchmarkAllProviders(settings)
            _isBenchmarking.value = false
        }
    }

    fun requestShizukuPermission() {
        val requested = app.privilegeManager.requestShizukuPermission()
        if (!requested) {
            app.privilegeManager.openShizukuApp()
            emitMsg(if (isZh) "请先在 Shizuku 中启动服务" else "Please start Shizuku service first")
        }
    }

    fun grantMockLocationNow() {
        viewModelScope.launch {
            val ok = app.privilegeManager.ensureMockLocationAppOp()
            if (ok) {
                emitMsg(if (isZh) "已自动授予模拟定位权限" else "Mock location permission granted")
            } else {
                app.privilegeManager.openDeveloperOptions()
                emitMsg(if (isZh) "请在开发者选项中选择本应用为模拟位置应用" else "Select Meridian in Developer Options -> Mock location app")
            }
        }
    }

    fun openShizukuApp() = app.privilegeManager.openShizukuApp()
    fun openDeveloperOptions() = app.privilegeManager.openDeveloperOptions()
    fun openDateTimeSettings() = app.privilegeManager.openDateTimeSettings()
    fun openAppDetailsSettings() = app.privilegeManager.openAppDetailsSettings()

    fun copyText(label: String, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        emitMsg(if (isZh) "已复制 $text" else "Copied $text")
    }

    fun notifyMessage(msg: String) = emitMsg(msg)

    private fun emitMsg(msg: String) {
        _events.tryEmit(msg)
    }

    override fun onCleared() {
        runCatching { app.unregisterReceiver(tzReceiver) }
        super.onCleared()
    }
}
