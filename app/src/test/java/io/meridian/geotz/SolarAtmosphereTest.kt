package io.meridian.geotz

import io.meridian.geotz.core.astro.SolarAtmosphere
import io.meridian.geotz.core.astro.SolarPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SolarAtmosphereTest {

    @Test
    fun solarElevation_londonNoonVsMidnight() {
        // June 21 solstice ~12:00 UTC in London (lat 51.5, lon 0) -> high sun
        val noon = Instant.parse("2026-06-21T12:00:00Z")
        val noonState = SolarAtmosphere.calculateSolarState(51.5074, -0.1278, noon)
        assertTrue(noonState.isDaylight)
        assertTrue("Expected high noon elevation, got ${noonState.elevationDeg}", noonState.elevationDeg > 55.0)
        assertEquals(SolarPhase.DAYLIGHT, noonState.phase)

        // Midnight UTC in London -> deep night
        val midnight = Instant.parse("2026-06-21T00:00:00Z")
        val nightState = SolarAtmosphere.calculateSolarState(51.5074, -0.1278, midnight)
        assertFalse(nightState.isDaylight)
        assertTrue("Expected negative midnight elevation, got ${nightState.elevationDeg}", nightState.elevationDeg < -12.0)
        assertEquals(SolarPhase.MIDNIGHT, nightState.phase)
    }

    @Test
    fun terminatorCurve_hasExpectedBoundsAndCount() {
        val (curve, _) = SolarAtmosphere.computeTerminatorCurve(Instant.parse("2026-12-10T09:00:00Z"), samples = 72)
        assertEquals(73, curve.size)
        assertEquals(-180.0, curve.first().second, 1e-6)
        assertEquals(180.0, curve.last().second, 1e-6)
        curve.forEach { (lat, lon) ->
            assertTrue(lat in -85.0..85.0)
            assertTrue(lon in -180.0..180.0)
        }
    }
}
