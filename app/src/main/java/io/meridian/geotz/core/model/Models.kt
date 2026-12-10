package io.meridian.geotz.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PrivilegeMode {
    ROOT,
    SHIZUKU,
    STANDARD
}

@Serializable
enum class ProxyType {
    DIRECT,
    HTTP,
    SOCKS5
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class MapStyleOption {
    AUTO,
    VOYAGER,
    DARK_MATTER,
    VECTOR_OFFLINE
}

@Serializable
data class IpGeoInfo(
    val ip: String,
    val city: String,
    val region: String,
    val country: String,
    val countryCode: String,
    val isp: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String,
    val utcOffsetLabel: String,
    val providerName: String,
    val latencyMs: Long,
    val fetchedAt: Long
)

@Serializable
data class SavedPlace(
    val id: String,
    val name: String,
    val city: String,
    val country: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String,
    val createdAt: Long
)

@Serializable
data class SyncHistoryItem(
    val id: String,
    val ip: String,
    val city: String,
    val country: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String,
    val privilegeMode: PrivilegeMode,
    val timezoneApplied: Boolean,
    val timestamp: Long
)

@Serializable
data class AppSettings(
    val autoMonitorNetwork: Boolean = false,
    val driftEnabled: Boolean = true,
    val driftRadiusMeters: Float = 35f,
    val updateIntervalSec: Int = 2,
    val preferIpv4: Boolean = true,
    val proxyType: ProxyType = ProxyType.DIRECT,
    val proxyHost: String = "127.0.0.1",
    val proxyPort: Int = 7890,
    val customEndpointUrl: String = "",
    val ipInfoToken: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicAtmosphere: Boolean = true,
    val mapStyle: MapStyleOption = MapStyleOption.AUTO
)

@Serializable
data class ActiveMockState(
    val latitude: Double,
    val longitude: Double,
    val city: String,
    val country: String,
    val countryCode: String,
    val timezoneId: String,
    val ip: String,
    val isp: String,
    val providerName: String,
    val latencyMs: Long,
    val isCustomFineTuned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class TimeZoneApplyResult(
    val applied: Boolean,
    val modeUsed: PrivilegeMode,
    val method: String,
    val actualSystemZoneId: String,
    val needsManualFallback: Boolean,
    val detail: String = ""
)

data class ProviderBenchmark(
    val providerName: String,
    val success: Boolean,
    val latencyMs: Long,
    val ip: String? = null,
    val summary: String? = null,
    val error: String? = null
)

data class PrivilegeDiagnostics(
    val activeMode: PrivilegeMode = PrivilegeMode.STANDARD,
    val rootAvailable: Boolean = false,
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuPermissionGranted: Boolean = false,
    val shizukuUid: Int? = null,
    val mockLocationGranted: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = true
)
