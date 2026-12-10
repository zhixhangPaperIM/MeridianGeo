package io.meridian.geotz

import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.network.CustomEndpointProvider
import io.meridian.geotz.core.network.GeoJsProvider
import io.meridian.geotz.core.network.IpApiCoProvider
import io.meridian.geotz.core.network.IpGeoRepository
import io.meridian.geotz.core.network.IpInfoProvider
import io.meridian.geotz.core.network.IpWhoIsProvider
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IpGeoParsersTest {

    @Test
    fun parseIpWhoIs_validPayload_succeeds() {
        val body = """
            {
              "ip": "203.0.113.10",
              "success": true,
              "country": "Japan",
              "country_code": "JP",
              "region": "Tokyo",
              "city": "Shinjuku",
              "latitude": 35.6895,
              "longitude": 139.6917,
              "connection": {"isp": "IIJ"},
              "timezone": {"id": "Asia/Tokyo", "utc": "+09:00"}
            }
        """.trimIndent()
        val geo = IpWhoIsProvider().parse(body, 42L)
        assertEquals("203.0.113.10", geo.ip)
        assertEquals("Shinjuku", geo.city)
        assertEquals("Asia/Tokyo", geo.timezoneId)
        assertEquals("UTC+9", geo.utcOffsetLabel)
        assertEquals(35.6895, geo.latitude, 1e-4)
        assertEquals("IIJ", geo.isp)
    }

    @Test(expected = IllegalStateException::class)
    fun parseIpWhoIs_successFalse_throws() {
        val body = """{"success": false, "message": "rate limit"}"""
        IpWhoIsProvider().parse(body, 10L)
    }

    @Test
    fun parseGeoJs_stringCoordinates_succeeds() {
        val body = """
            {
              "ip": "8.8.8.8",
              "city": "Mountain View",
              "region": "California",
              "country": "United States",
              "country_code": "US",
              "latitude": "37.4056",
              "longitude": "-122.0775",
              "timezone": "America/Los_Angeles",
              "organization_name": "Google LLC"
            }
        """.trimIndent()
        val geo = GeoJsProvider().parse(body, 55L)
        assertEquals(37.4056, geo.latitude, 1e-4)
        assertEquals(-122.0775, geo.longitude, 1e-4)
        assertEquals("America/Los_Angeles", geo.timezoneId)
        assertEquals("Google LLC", geo.isp)
    }

    @Test
    fun parseIpApiCo_and_IpInfo_validPayloads_succeed() {
        val ipApiBody = """
            {
              "ip": "1.1.1.1",
              "city": "London",
              "region": "England",
              "country_name": "United Kingdom",
              "country_code": "GB",
              "latitude": 51.5074,
              "longitude": -0.1278,
              "timezone": "Europe/London",
              "org": "Cloudflare"
            }
        """.trimIndent()
        val geo1 = IpApiCoProvider().parse(ipApiBody, 30L)
        assertEquals("Europe/London", geo1.timezoneId)
        assertEquals("GB", geo1.countryCode)

        val ipInfoBody = """
            {
              "ip": "9.9.9.9",
              "city": "New York",
              "region": "New York",
              "country": "US",
              "loc": "40.7128,-74.0060",
              "org": "AS19281 Quad9",
              "timezone": "America/New_York"
            }
        """.trimIndent()
        val geo2 = IpInfoProvider().parse(ipInfoBody, 35L)
        assertEquals(40.7128, geo2.latitude, 1e-4)
        assertEquals(-74.0060, geo2.longitude, 1e-4)
        assertEquals("America/New_York", geo2.timezoneId)
    }

    @Test
    fun parseCustomEndpoint_supportsShortKeys() {
        val body = """
            {
              "query": "198.51.100.7",
              "city": "Singapore",
              "countryCode": "SG",
              "lat": 1.3521,
              "lng": 103.8198,
              "time_zone": "Asia/Singapore"
            }
        """.trimIndent()
        val geo = CustomEndpointProvider().parse(body, 22L)
        assertEquals("198.51.100.7", geo.ip)
        assertEquals("Asia/Singapore", geo.timezoneId)
        assertEquals(1.3521, geo.latitude, 1e-4)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseProvider_invalidTimezone_rejected() {
        val body = """
            {
              "ip": "1.2.3.4",
              "latitude": "35.0",
              "longitude": "139.0",
              "timezone": "Mars/Olympus;id"
            }
        """.trimIndent()
        GeoJsProvider().parse(body, 10L)
    }

    @Test
    fun repository_fallsBackOnFailureToHealthyProvider() = runTest {
        val failingServer = MockWebServer()
        val healthyServer = MockWebServer()
        failingServer.enqueue(MockResponse().setResponseCode(503).setBody("down"))
        healthyServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ip": "192.0.2.88",
                  "city": "Tokyo",
                  "region": "Tokyo",
                  "country": "Japan",
                  "country_code": "JP",
                  "latitude": "35.6762",
                  "longitude": "139.6503",
                  "timezone": "Asia/Tokyo",
                  "organization_name": "TestNet"
                }
                """.trimIndent()
            )
        )

        val repo = IpGeoRepository(
            providers = listOf(
                IpWhoIsProvider(failingServer.url("/").toString()),
                GeoJsProvider(healthyServer.url("/").toString())
            ),
            clientFactory = { OkHttpClient() }
        )

        val result = repo.fetchCurrentIpGeo(AppSettings())
        assertTrue(result.isSuccess)
        val geo = result.getOrThrow()
        assertEquals("192.0.2.88", geo.ip)
        assertEquals("geojs.io", geo.providerName)
        assertEquals("Asia/Tokyo", geo.timezoneId)

        failingServer.shutdown()
        healthyServer.shutdown()
    }
}
