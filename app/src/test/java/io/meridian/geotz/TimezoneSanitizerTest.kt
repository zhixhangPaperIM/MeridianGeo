package io.meridian.geotz

import io.meridian.geotz.core.privilege.TimezoneSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TimezoneSanitizerTest {

    @Test
    fun validAndInvalidIanaZones() {
        assertTrue(TimezoneSanitizer.isValidIanaTimeZone("Asia/Tokyo"))
        assertTrue(TimezoneSanitizer.isValidIanaTimeZone("America/Los_Angeles"))
        assertTrue(TimezoneSanitizer.isValidIanaTimeZone("Europe/London"))
        assertTrue(TimezoneSanitizer.isValidIanaTimeZone("UTC"))

        assertFalse(TimezoneSanitizer.isValidIanaTimeZone(""))
        assertFalse(TimezoneSanitizer.isValidIanaTimeZone("Asia/Tokyo; id"))
        assertFalse(TimezoneSanitizer.isValidIanaTimeZone("\$(whoami)"))
        assertFalse(TimezoneSanitizer.isValidIanaTimeZone("Invalid/City"))
    }

    @Test
    fun packageValidationAndOffsets() {
        assertTrue(TimezoneSanitizer.isValidPackageName("io.meridian.geotz"))
        assertFalse(TimezoneSanitizer.isValidPackageName("io.meridian.geotz && su"))

        val winter = Instant.parse("2026-01-15T12:00:00Z")
        assertEquals("UTC+9", TimezoneSanitizer.formatUtcOffset("Asia/Tokyo", winter))
        assertEquals("UTC-8", TimezoneSanitizer.formatUtcOffset("America/Los_Angeles", winter))
        assertEquals("UTC+5:30", TimezoneSanitizer.formatUtcOffset("Asia/Kolkata", winter))
        assertEquals("+1h", TimezoneSanitizer.formatDeltaFromDevice("Asia/Tokyo", "Asia/Shanghai", winter))
        assertEquals("0h", TimezoneSanitizer.formatDeltaFromDevice("Asia/Shanghai", "Asia/Shanghai", winter))
    }
}
