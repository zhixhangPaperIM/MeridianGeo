package io.meridian.geotz.core.location

import java.util.Random
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class DriftedPoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val altitudeMeters: Double,
    val speedMps: Float,
    val bearingDeg: Float
)

class LocationDriftEngine(
    private val random: Random = Random()
) {
    private var offsetX = 0.0
    private var offsetY = 0.0
    private var lastBearing = 0f

    fun reset() {
        offsetX = 0.0
        offsetY = 0.0
        lastBearing = random.nextFloat() * 360f
    }

    fun nextPoint(
        anchorLat: Double,
        anchorLon: Double,
        driftEnabled: Boolean,
        radiusMeters: Float,
        intervalSec: Int
    ): DriftedPoint {
        val clampedRadius = radiusMeters.coerceIn(5f, 500f).toDouble()
        if (!driftEnabled) {
            offsetX = 0.0
            offsetY = 0.0
            return DriftedPoint(
                latitude = anchorLat,
                longitude = anchorLon,
                accuracyMeters = 5.2f + random.nextFloat() * 2.4f,
                altitudeMeters = 28.0 + (random.nextDouble() - 0.5) * 1.4,
                speedMps = 0f,
                bearingDeg = lastBearing
            )
        }

        val prevX = offsetX
        val prevY = offsetY

        // Ornstein-Uhlenbeck mean reversion so movement feels natural and stays bounded
        val theta = 0.25
        val sigma = clampedRadius * 0.28
        var nextX = prevX * (1.0 - theta) + random.nextGaussian() * sigma
        var nextY = prevY * (1.0 - theta) + random.nextGaussian() * sigma

        val dist = hypot(nextX, nextY)
        if (dist > clampedRadius) {
            val scale = (clampedRadius * 0.96) / dist
            nextX *= scale
            nextY *= scale
        }

        val dx = nextX - prevX
        val dy = nextY - prevY
        val stepMeters = hypot(dx, dy)
        val dt = intervalSec.coerceAtLeast(1).toDouble()
        val speed = (stepMeters / dt).toFloat().coerceIn(0f, 3.2f)
        if (stepMeters > 0.05) {
            val rawBearing = Math.toDegrees(atan2(dx, dy)).toFloat()
            lastBearing = ((rawBearing % 360f) + 360f) % 360f
        }

        offsetX = nextX
        offsetY = nextY

        val latDelta = nextY / METERS_PER_DEGREE_LAT
        val cosLat = cos(Math.toRadians(anchorLat)).coerceAtLeast(0.01)
        val lonDelta = nextX / (METERS_PER_DEGREE_LAT * cosLat)

        return DriftedPoint(
            latitude = (anchorLat + latDelta).coerceIn(-89.999, 89.999),
            longitude = normalizeLongitude(anchorLon + lonDelta),
            accuracyMeters = (4.8f + random.nextFloat() * 6.5f),
            altitudeMeters = 26.0 + sin(nextX * 0.08) * 1.8 + random.nextDouble() * 0.6,
            speedMps = speed,
            bearingDeg = lastBearing
        )
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0
        private const val METERS_PER_DEGREE_LAT = 111_320.0

        fun normalizeLongitude(lon: Double): Double {
            var res = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
            if (res == -180.0 && lon > 0) res = 180.0
            return res
        }

        fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val phi1 = lat1 * PI / 180.0
            val phi2 = lat2 * PI / 180.0
            val dPhi = (lat2 - lat1) * PI / 180.0
            val dLambda = (lon2 - lon1) * PI / 180.0
            val a = sin(dPhi / 2.0) * sin(dPhi / 2.0) +
                cos(phi1) * cos(phi2) * sin(dLambda / 2.0) * sin(dLambda / 2.0)
            val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
            return EARTH_RADIUS_METERS * c
        }
    }
}
