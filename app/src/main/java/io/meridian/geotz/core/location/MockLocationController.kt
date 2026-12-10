package io.meridian.geotz.core.location

import android.app.AppOpsManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Process
import android.os.SystemClock

sealed interface MockLocationResult {
    data object Success : MockLocationResult
    data object PermissionDenied : MockLocationResult
    data class Error(val message: String) : MockLocationResult
}

class MockLocationController(context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private var registered = false

    fun pushLocation(point: DriftedPoint): MockLocationResult {
        return try {
            ensureProvidersRegistered()
            val nowMs = System.currentTimeMillis()
            val elapsedNs = SystemClock.elapsedRealtimeNanos()

            for (provider in providers) {
                val loc = Location(provider).apply {
                    latitude = point.latitude
                    longitude = point.longitude
                    altitude = point.altitudeMeters
                    accuracy = point.accuracyMeters
                    speed = point.speedMps
                    bearing = point.bearingDeg
                    time = nowMs
                    elapsedRealtimeNanos = elapsedNs
                    bearingAccuracyDegrees = 5.0f
                    speedAccuracyMetersPerSecond = 0.4f
                    verticalAccuracyMeters = 3.5f
                }
                locationManager.setTestProviderLocation(provider, loc)
            }
            MockLocationResult.Success
        } catch (_: SecurityException) {
            registered = false
            MockLocationResult.PermissionDenied
        } catch (t: Throwable) {
            registered = false
            MockLocationResult.Error(t.message ?: "Failed to push mock location")
        }
    }

    fun stop() {
        for (provider in providers) {
            runCatching { locationManager.setTestProviderEnabled(provider, false) }
            runCatching { locationManager.removeTestProvider(provider) }
        }
        registered = false
    }

    private fun ensureProvidersRegistered() {
        if (registered) return
        for (provider in providers) {
            runCatching { locationManager.removeTestProvider(provider) }
            addSingleTestProvider(provider)
            locationManager.setTestProviderEnabled(provider, true)
        }
        registered = true
    }

    private fun addSingleTestProvider(name: String) {
        val isGps = name == LocationManager.GPS_PROVIDER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val props = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasBearingSupport(true)
                .setHasSpeedSupport(true)
                .setHasNetworkRequirement(!isGps)
                .setHasSatelliteRequirement(isGps)
                .setPowerUsage(
                    if (isGps) ProviderProperties.POWER_USAGE_MEDIUM else ProviderProperties.POWER_USAGE_LOW
                )
                .setAccuracy(
                    if (isGps) ProviderProperties.ACCURACY_FINE else ProviderProperties.ACCURACY_COARSE
                )
                .build()
            locationManager.addTestProvider(name, props)
        } else {
            @Suppress("DEPRECATION")
            locationManager.addTestProvider(
                name,
                !isGps,
                isGps,
                false,
                false,
                true,
                true,
                true,
                if (isGps) 2 else 1,
                if (isGps) 1 else 2
            )
        }
    }

    companion object {
        fun isMockLocationAllowed(context: Context): Boolean {
            return runCatching {
                val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_MOCK_LOCATION,
                        Process.myUid(),
                        context.packageName
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_MOCK_LOCATION,
                        Process.myUid(),
                        context.packageName
                    )
                }
                mode == AppOpsManager.MODE_ALLOWED
            }.getOrDefault(false)
        }
    }
}
