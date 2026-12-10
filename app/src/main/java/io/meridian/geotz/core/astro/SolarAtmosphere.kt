package io.meridian.geotz.core.astro

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

enum class SolarPhase {
    DAWN,
    DAYLIGHT,
    GOLDEN_HOUR,
    TWILIGHT,
    MIDNIGHT
}

data class SolarState(
    val elevationDeg: Double,
    val azimuthDeg: Double,
    val isRising: Boolean,
    val isDaylight: Boolean,
    val dayArcProgress: Float,
    val phase: SolarPhase
)

data class AtmospherePalette(
    val phase: SolarPhase,
    val isNightSky: Boolean,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val celestialGlow: Color,
    val celestialCore: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val glassFill: Color,
    val glassElevatedFill: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val pillContainer: Color,
    val positiveColor: Color,
    val warningColor: Color,
    val dangerColor: Color
)

object SolarAtmosphere {

    fun calculateSolarState(
        latitude: Double,
        longitude: Double,
        instant: Instant = Instant.now()
    ): SolarState {
        val nowElev = computeElevationAndAzimuth(latitude, longitude, instant)
        val laterElev = computeElevationAndAzimuth(latitude, longitude, instant.plusSeconds(600))
        val isRising = laterElev.first >= nowElev.first
        val elev = nowElev.first
        val azimuth = nowElev.second

        val phase = when {
            elev >= 8.0 -> SolarPhase.DAYLIGHT
            elev in -6.0..8.0 && isRising -> SolarPhase.DAWN
            elev in -2.0..8.0 && !isRising -> SolarPhase.GOLDEN_HOUR
            elev in -12.0..-2.0 -> SolarPhase.TWILIGHT
            else -> SolarPhase.MIDNIGHT
        }

        // Map elevation + rising/setting smoothly onto a [0f, 1f] horizon arc
        val dayArc = if (elev >= -0.83) {
            val normalizedElev = ((elev + 0.83) / 70.0).coerceIn(0.0, 1.0)
            if (isRising) (normalizedElev * 0.5).toFloat() else (1.0 - normalizedElev * 0.5).toFloat()
        } else {
            if (isRising) 0.04f else 0.96f
        }

        return SolarState(
            elevationDeg = elev,
            azimuthDeg = azimuth,
            isRising = isRising,
            isDaylight = elev > -0.83,
            dayArcProgress = dayArc.coerceIn(0f, 1f),
            phase = phase
        )
    }

    private fun computeDeclinationAndEqTime(instant: Instant): Pair<Double, Double> {
        val utc = instant.atZone(ZoneOffset.UTC)
        val dayOfYear = utc.dayOfYear
        val minutes = utc.hour * 60.0 + utc.minute + utc.second / 60.0
        val gamma = (2.0 * PI / 365.0) * (dayOfYear - 1 + (minutes - 720.0) / 1440.0)

        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) -
                0.040849 * sin(2 * gamma)
            )

        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) +
            0.00148 * sin(3 * gamma)

        return decl to eqTime
    }

    private fun computeElevationAndAzimuth(
        latitude: Double,
        longitude: Double,
        instant: Instant
    ): Pair<Double, Double> {
        val utc = instant.atZone(ZoneOffset.UTC)
        val minutesUtc = utc.hour * 60.0 + utc.minute + utc.second / 60.0
        val (decl, eqTime) = computeDeclinationAndEqTime(instant)

        val trueSolarTime = ((minutesUtc + eqTime + 4.0 * longitude) % 1440.0 + 1440.0) % 1440.0
        val hourAngleDeg = trueSolarTime / 4.0 - 180.0
        val ha = Math.toRadians(hourAngleDeg)
        val latRad = Math.toRadians(latitude.coerceIn(-89.9, 89.9))

        val cosZenith = (
            sin(latRad) * sin(decl) +
                cos(latRad) * cos(decl) * cos(ha)
            ).coerceIn(-1.0, 1.0)
        val zenithRad = acos(cosZenith)
        val elevationDeg = 90.0 - Math.toDegrees(zenithRad)

        val sinZenith = sin(zenithRad).coerceAtLeast(1e-6)
        val cosAz = (
            (sin(latRad) * cosZenith - sin(decl)) / (cos(latRad) * sinZenith)
            ).coerceIn(-1.0, 1.0)
        var azDeg = Math.toDegrees(acos(cosAz))
        azDeg = if (hourAngleDeg > 0.0) (azDeg + 180.0) % 360.0 else (540.0 - azDeg) % 360.0

        return elevationDeg to azDeg
    }

    /**
     * Returns (lat, lon) pairs tracing the solar terminator across [-180, +180] longitude,
     * plus whether the dark hemisphere lies south of the curve (true when solar declination > 0).
     */
    fun computeTerminatorCurve(
        instant: Instant = Instant.now(),
        samples: Int = 72
    ): Pair<List<Pair<Double, Double>>, Boolean> {
        val utc = instant.atZone(ZoneOffset.UTC)
        val minutesUtc = utc.hour * 60.0 + utc.minute + utc.second / 60.0
        val (decl, eqTime) = computeDeclinationAndEqTime(instant)
        val tanDecl = tan(decl)
        val safeTanDecl = if (abs(tanDecl) < 1e-3) {
            if (tanDecl >= 0) 1e-3 else -1e-3
        } else {
            tanDecl
        }

        val points = ArrayList<Pair<Double, Double>>(samples + 1)
        for (i in 0..samples) {
            val lon = -180.0 + (360.0 * i) / samples
            val tst = ((minutesUtc + eqTime + 4.0 * lon) % 1440.0 + 1440.0) % 1440.0
            val ha = Math.toRadians(tst / 4.0 - 180.0)
            val latRad = atan2(-cos(ha), safeTanDecl)
            // Keep atan2 in [-PI/2, PI/2]
            val clampedLat = Math.toDegrees(
                asin(sin(latRad).coerceIn(-1.0, 1.0))
            ).coerceIn(-84.5, 84.5)
            points += clampedLat to lon
        }
        return points to (decl >= 0.0)
    }

    fun paletteFor(
        phase: SolarPhase,
        preferDarkTheme: Boolean,
        dynamicAtmosphere: Boolean
    ): AtmospherePalette {
        val effectivePhase = if (dynamicAtmosphere) {
            phase
        } else {
            if (preferDarkTheme) SolarPhase.MIDNIGHT else SolarPhase.DAYLIGHT
        }

        return when (effectivePhase) {
            SolarPhase.DAWN -> if (preferDarkTheme) {
                AtmospherePalette(
                    phase = effectivePhase,
                    isNightSky = true,
                    skyTop = Color(0xFF17182F),
                    skyMid = Color(0xFF332645),
                    skyBottom = Color(0xFF121526),
                    celestialGlow = Color(0x66FB923C),
                    celestialCore = Color(0xFFFED7AA),
                    accentPrimary = Color(0xFFFDBA74),
                    accentSecondary = Color(0xFFF472B6),
                    glassFill = Color(0x28FFFFFF),
                    glassElevatedFill = Color(0x36FFFFFF),
                    glassBorderTop = Color(0x52FFFFFF),
                    glassBorderBottom = Color(0x18FFFFFF),
                    textPrimary = Color(0xFFF8FAFC),
                    textSecondary = Color(0xFFC8CEDF),
                    pillContainer = Color(0x24FFFFFF),
                    positiveColor = Color(0xFF4ADE80),
                    warningColor = Color(0xFFFBBF24),
                    dangerColor = Color(0xFFFB7185)
                )
            } else {
                AtmospherePalette(
                    phase = effectivePhase,
                    isNightSky = false,
                    skyTop = Color(0xFFFCE2D8),
                    skyMid = Color(0xFFEDE2F5),
                    skyBottom = Color(0xFFF6F7FC),
                    celestialGlow = Color(0x70FB923C),
                    celestialCore = Color(0xFFFFEDD5),
                    accentPrimary = Color(0xFFD95F43),
                    accentSecondary = Color(0xFF7C3AED),
                    glassFill = Color(0xB8FFFFFF),
                    glassElevatedFill = Color(0xD9FFFFFF),
                    glassBorderTop = Color(0xF5FFFFFF),
                    glassBorderBottom = Color(0x66FFFFFF),
                    textPrimary = Color(0xFF1A1625),
                    textSecondary = Color(0xFF574F68),
                    pillContainer = Color(0x8FFFFFFF),
                    positiveColor = Color(0xFF15803D),
                    warningColor = Color(0xFFB45309),
                    dangerColor = Color(0xFFBE123C)
                )
            }

            SolarPhase.DAYLIGHT -> if (preferDarkTheme) {
                AtmospherePalette(
                    phase = effectivePhase,
                    isNightSky = true,
                    skyTop = Color(0xFF0A2540),
                    skyMid = Color(0xFF11395E),
                    skyBottom = Color(0xFF091829),
                    celestialGlow = Color(0x5538BDF8),
                    celestialCore = Color(0xFFE0F2FE),
                    accentPrimary = Color(0xFF38BDF8),
                    accentSecondary = Color(0xFF818CF8),
                    glassFill = Color(0x24FFFFFF),
                    glassElevatedFill = Color(0x33FFFFFF),
                    glassBorderTop = Color(0x4DFFFFFF),
                    glassBorderBottom = Color(0x14FFFFFF),
                    textPrimary = Color(0xFFF8FAFC),
                    textSecondary = Color(0xFFB8CDE0),
                    pillContainer = Color(0x22FFFFFF),
                    positiveColor = Color(0xFF34D399),
                    warningColor = Color(0xFFFBBF24),
                    dangerColor = Color(0xFFFB7185)
                )
            } else {
                AtmospherePalette(
                    phase = effectivePhase,
                    isNightSky = false,
                    skyTop = Color(0xFFCDE6FC),
                    skyMid = Color(0xFFE5F1FD),
                    skyBottom = Color(0xFFF5F8FD),
                    celestialGlow = Color(0x7038BDF8),
                    celestialCore = Color(0xFFFEF3C7),
                    accentPrimary = Color(0xFF0284C7),
                    accentSecondary = Color(0xFF4F46E5),
                    glassFill = Color(0xB5FFFFFF),
                    glassElevatedFill = Color(0xDCFFFFFF),
                    glassBorderTop = Color(0xF8FFFFFF),
                    glassBorderBottom = Color(0x70FFFFFF),
                    textPrimary = Color(0xFF0F172A),
                    textSecondary = Color(0xFF475569),
                    pillContainer = Color(0x8CFFFFFF),
                    positiveColor = Color(0xFF15803D),
                    warningColor = Color(0xFFB45309),
                    dangerColor = Color(0xFFBE123C)
                )
            }

            SolarPhase.GOLDEN_HOUR -> if (preferDarkTheme) {
                AtmospherePalette(
                    phase = effectivePhase,
                    isNightSky = true,
                    skyTop = Color(0xFF28192A),
                    skyMid = Color(0xFF472535),
                    skyBottom = Color(0xFF131320),
                    celestialGlow = Color(0x66F59E0B),
                    celestialCore = Color(0xFFFDE68A),
                    accentPrimary = Color(0xFFF59E0B),
                    accentSecondary = Color(0xFFFB7185),
                    glassFill = Color(0x28FFFFFF),
                    glassElevatedFill = Color(0x36FFFFFF),
                    glassBorderTop = Color(0x52FFFFFF),
                    glassBorderBottom = Color(0x16FFFFFF),
                    textPrimary = Color(0xFFFFFBF5),
                    textSecondary = Color(0xFFD8C7CE),
                    pillContainer = Color(0x26FFFFFF),
                    positiveColor = Color(0xFF4ADE80),
                    warningColor = Color(0xFFFBBF24),
                    dangerColor = Color(0xFFFB7185)
                )
            } else {
                AtmospherePalette(
                    phase = effectivePhase,
                    isNightSky = false,
                    skyTop = Color(0xFFFCD9B6),
                    skyMid = Color(0xFFF4DCE8),
                    skyBottom = Color(0xFFF6F5FA),
                    celestialGlow = Color(0x70F59E0B),
                    celestialCore = Color(0xFFFEF3C7),
                    accentPrimary = Color(0xFFD97706),
                    accentSecondary = Color(0xFFDB2777),
                    glassFill = Color(0xBAFFFFFF),
                    glassElevatedFill = Color(0xDDFFFFFF),
                    glassBorderTop = Color(0xF5FFFFFF),
                    glassBorderBottom = Color(0x66FFFFFF),
                    textPrimary = Color(0xFF1F1624),
                    textSecondary = Color(0xFF5B4D5E),
                    pillContainer = Color(0x8FFFFFFF),
                    positiveColor = Color(0xFF15803D),
                    warningColor = Color(0xFFB45309),
                    dangerColor = Color(0xFFBE123C)
                )
            }

            SolarPhase.TWILIGHT -> AtmospherePalette(
                phase = effectivePhase,
                isNightSky = true,
                skyTop = Color(0xFF0E1733),
                skyMid = Color(0xFF1E244D),
                skyBottom = Color(0xFF0A0F21),
                celestialGlow = Color(0x4D818CF8),
                celestialCore = Color(0xFFC7D2FE),
                accentPrimary = Color(0xFF818CF8),
                accentSecondary = Color(0xFF38BDF8),
                glassFill = Color(0x24FFFFFF),
                glassElevatedFill = Color(0x32FFFFFF),
                glassBorderTop = Color(0x4AFFFFFF),
                glassBorderBottom = Color(0x14FFFFFF),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFFB4BFE0),
                pillContainer = Color(0x22FFFFFF),
                positiveColor = Color(0xFF34D399),
                warningColor = Color(0xFFFBBF24),
                dangerColor = Color(0xFFFB7185)
            )

            SolarPhase.MIDNIGHT -> AtmospherePalette(
                phase = effectivePhase,
                isNightSky = true,
                skyTop = Color(0xFF050B16),
                skyMid = Color(0xFF0B182E),
                skyBottom = Color(0xFF060B15),
                celestialGlow = Color(0x4022D3EE),
                celestialCore = Color(0xFFBAE6FD),
                accentPrimary = Color(0xFF38BDF8),
                accentSecondary = Color(0xFFA78BFA),
                glassFill = Color(0x1EFFFFFF),
                glassElevatedFill = Color(0x2CFFFFFF),
                glassBorderTop = Color(0x44FFFFFF),
                glassBorderBottom = Color(0x12FFFFFF),
                textPrimary = Color(0xFFF8FAFC),
                textSecondary = Color(0xFF9FB2CA),
                pillContainer = Color(0x1FFFFFFF),
                positiveColor = Color(0xFF34D399),
                warningColor = Color(0xFFFBBF24),
                dangerColor = Color(0xFFFB7185)
            )
        }
    }
}
