package io.meridian.geotz

import io.meridian.geotz.core.location.LocationDriftEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class LocationDriftEngineTest {

    @Test
    fun driftEngine_thousandStepsRemainWithinRadius() {
        val engine = LocationDriftEngine(Random(12345L))
        val anchorLat = 35.6762
        val anchorLon = 139.6503
        val radiusMeters = 45f

        var prevLat = anchorLat
        var prevLon = anchorLon
        repeat(1000) { step ->
            val pt = engine.nextPoint(
                anchorLat = anchorLat,
                anchorLon = anchorLon,
                driftEnabled = true,
                radiusMeters = radiusMeters,
                intervalSec = 2
            )
            assertTrue(pt.latitude.isFinite() && pt.longitude.isFinite())
            val distFromAnchor = LocationDriftEngine.distanceMeters(
                anchorLat, anchorLon, pt.latitude, pt.longitude
            )
            assertTrue(
                "Step $step drifted $distFromAnchor m (> $radiusMeters m)",
                distFromAnchor <= radiusMeters + 1.0
            )
            val stepDelta = LocationDriftEngine.distanceMeters(
                prevLat, prevLon, pt.latitude, pt.longitude
            )
            assertTrue("Step jump too large: $stepDelta m", stepDelta <= radiusMeters * 2.0)
            prevLat = pt.latitude
            prevLon = pt.longitude
        }
    }

    @Test
    fun driftDisabled_returnsExactAnchor() {
        val engine = LocationDriftEngine(Random(42L))
        val pt = engine.nextPoint(51.5074, -0.1278, driftEnabled = false, radiusMeters = 50f, intervalSec = 2)
        assertEquals(51.5074, pt.latitude, 1e-9)
        assertEquals(-0.1278, pt.longitude, 1e-9)
        assertEquals(0f, pt.speedMps, 1e-6f)
    }
}
