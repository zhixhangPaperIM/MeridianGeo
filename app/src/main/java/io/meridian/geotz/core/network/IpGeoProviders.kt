package io.meridian.geotz.core.network

import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.model.IpGeoInfo
import io.meridian.geotz.core.privilege.TimezoneSanitizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale

interface IpGeoProvider {
    val name: String
    fun buildUrl(settings: AppSettings): String?
    fun parse(body: String, latencyMs: Long, nowMs: Long = System.currentTimeMillis()): IpGeoInfo
}

internal object IpGeoParsers {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseRoot(body: String): JsonObject {
        val element = json.parseToJsonElement(body)
        return element.jsonObject
    }

    fun JsonObject.str(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        val v = p.contentOrNull?.trim()
        return if (v.isNullOrEmpty()) null else v
    }

    fun JsonObject.num(key: String): Double? {
        val p = this[key] as? JsonPrimitive ?: return null
        return p.doubleOrNull ?: p.contentOrNull?.trim()?.toDoubleOrNull()
    }

    fun JsonObject.bool(key: String): Boolean? {
        val p = this[key] as? JsonPrimitive ?: return null
        return p.booleanOrNull
    }

    fun JsonObject.obj(key: String): JsonObject? {
        val el: JsonElement = this[key] ?: return null
        return el as? JsonObject
    }

    fun parseLocPair(loc: String?): Pair<Double, Double>? {
        if (loc.isNullOrBlank()) return null
        val parts = loc.split(",")
        if (parts.size != 2) return null
        val lat = parts[0].trim().toDoubleOrNull() ?: return null
        val lon = parts[1].trim().toDoubleOrNull() ?: return null
        return lat to lon
    }

    fun countryNameFromCode(code: String): String {
        if (code.length != 2) return code
        return runCatching {
            Locale.Builder().setRegion(code.uppercase(Locale.US)).build().getDisplayCountry(Locale.getDefault())
                .ifBlank { code }
        }.getOrDefault(code)
    }

    fun buildValidatedGeo(
        ip: String?,
        city: String?,
        region: String?,
        country: String?,
        countryCode: String?,
        isp: String?,
        latitude: Double?,
        longitude: Double?,
        timezoneId: String?,
        providerName: String,
        latencyMs: Long,
        nowMs: Long
    ): IpGeoInfo {
        val cleanIp = ip?.takeIf { it.isNotBlank() } ?: error("$providerName: missing ip")
        val lat = latitude ?: error("$providerName: missing latitude")
        val lon = longitude ?: error("$providerName: missing longitude")
        require(lat.isFinite() && lat in -90.0..90.0) { "$providerName: invalid latitude $lat" }
        require(lon.isFinite() && lon in -180.0..180.0) { "$providerName: invalid longitude $lon" }
        val tz = timezoneId?.trim() ?: error("$providerName: missing timezone")
        require(TimezoneSanitizer.isValidIanaTimeZone(tz)) { "$providerName: invalid timezone $tz" }

        val code = countryCode.orEmpty().uppercase(Locale.US)
        val resolvedCountry = country?.takeIf { it.isNotBlank() }
            ?: if (code.isNotBlank()) countryNameFromCode(code) else "Unknown"
        val resolvedCity = city?.takeIf { it.isNotBlank() }
            ?: region?.takeIf { it.isNotBlank() }
            ?: resolvedCountry

        return IpGeoInfo(
            ip = cleanIp,
            city = resolvedCity,
            region = region.orEmpty(),
            country = resolvedCountry,
            countryCode = code,
            isp = isp.orEmpty(),
            latitude = lat,
            longitude = lon,
            timezoneId = tz,
            utcOffsetLabel = TimezoneSanitizer.formatUtcOffset(tz),
            providerName = providerName,
            latencyMs = latencyMs,
            fetchedAt = nowMs
        )
    }
}

class IpWhoIsProvider(
    private val baseUrl: String = "https://ipwho.is/"
) : IpGeoProvider {
    override val name: String = "ipwho.is"

    override fun buildUrl(settings: AppSettings): String = baseUrl

    override fun parse(body: String, latencyMs: Long, nowMs: Long): IpGeoInfo = with(IpGeoParsers) {
        val root = parseRoot(body)
        if (root.bool("success") == false) {
            error("$name: ${root.str("message") ?: "request unsuccessful"}")
        }
        val tzObj = root.obj("timezone")
        val connObj = root.obj("connection")
        buildValidatedGeo(
            ip = root.str("ip"),
            city = root.str("city"),
            region = root.str("region"),
            country = root.str("country"),
            countryCode = root.str("country_code"),
            isp = connObj?.str("isp") ?: connObj?.str("org"),
            latitude = root.num("latitude"),
            longitude = root.num("longitude"),
            timezoneId = tzObj?.str("id") ?: root.str("timezone"),
            providerName = name,
            latencyMs = latencyMs,
            nowMs = nowMs
        )
    }
}

class GeoJsProvider(
    private val baseUrl: String = "https://get.geojs.io/v1/ip/geo.json"
) : IpGeoProvider {
    override val name: String = "geojs.io"

    override fun buildUrl(settings: AppSettings): String = baseUrl

    override fun parse(body: String, latencyMs: Long, nowMs: Long): IpGeoInfo = with(IpGeoParsers) {
        val root = parseRoot(body)
        buildValidatedGeo(
            ip = root.str("ip"),
            city = root.str("city"),
            region = root.str("region"),
            country = root.str("country"),
            countryCode = root.str("country_code"),
            isp = root.str("organization_name") ?: root.str("organization"),
            latitude = root.num("latitude"),
            longitude = root.num("longitude"),
            timezoneId = root.str("timezone"),
            providerName = name,
            latencyMs = latencyMs,
            nowMs = nowMs
        )
    }
}

class IpApiCoProvider(
    private val baseUrl: String = "https://ipapi.co/json/"
) : IpGeoProvider {
    override val name: String = "ipapi.co"

    override fun buildUrl(settings: AppSettings): String = baseUrl

    override fun parse(body: String, latencyMs: Long, nowMs: Long): IpGeoInfo = with(IpGeoParsers) {
        val root = parseRoot(body)
        if (root.bool("error") == true) {
            error("$name: ${root.str("reason") ?: "rate limited or error"}")
        }
        buildValidatedGeo(
            ip = root.str("ip"),
            city = root.str("city"),
            region = root.str("region"),
            country = root.str("country_name") ?: root.str("country"),
            countryCode = root.str("country_code"),
            isp = root.str("org"),
            latitude = root.num("latitude"),
            longitude = root.num("longitude"),
            timezoneId = root.str("timezone"),
            providerName = name,
            latencyMs = latencyMs,
            nowMs = nowMs
        )
    }
}

class IpInfoProvider(
    private val baseUrl: String = "https://ipinfo.io/json"
) : IpGeoProvider {
    override val name: String = "ipinfo.io"

    override fun buildUrl(settings: AppSettings): String {
        val token = settings.ipInfoToken.trim()
        if (token.isEmpty()) return baseUrl
        val sep = if (baseUrl.contains("?")) "&" else "?"
        return "$baseUrl${sep}token=$token"
    }

    override fun parse(body: String, latencyMs: Long, nowMs: Long): IpGeoInfo = with(IpGeoParsers) {
        val root = parseRoot(body)
        val geoObj = root.obj("geo")
        val locPair = parseLocPair(root.str("loc"))
        val lat = geoObj?.num("latitude") ?: locPair?.first ?: root.num("latitude")
        val lon = geoObj?.num("longitude") ?: locPair?.second ?: root.num("longitude")
        val code = root.str("country_code") ?: root.str("country")
        buildValidatedGeo(
            ip = root.str("ip"),
            city = root.str("city"),
            region = root.str("region"),
            country = root.str("country_name"),
            countryCode = code,
            isp = root.str("org"),
            latitude = lat,
            longitude = lon,
            timezoneId = root.str("timezone"),
            providerName = name,
            latencyMs = latencyMs,
            nowMs = nowMs
        )
    }
}

class CustomEndpointProvider : IpGeoProvider {
    override val name: String = "Custom API"

    override fun buildUrl(settings: AppSettings): String? {
        val url = settings.customEndpointUrl.trim()
        return url.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    override fun parse(body: String, latencyMs: Long, nowMs: Long): IpGeoInfo = with(IpGeoParsers) {
        val root = parseRoot(body)
        val locPair = parseLocPair(root.str("loc"))
        val tzObj = root.obj("timezone")
        val connObj = root.obj("connection")
        val lat = root.num("latitude") ?: root.num("lat") ?: locPair?.first
        val lon = root.num("longitude") ?: root.num("lon") ?: root.num("lng") ?: locPair?.second
        val tz = tzObj?.str("id") ?: root.str("timezone") ?: root.str("time_zone")

        buildValidatedGeo(
            ip = root.str("ip") ?: root.str("query"),
            city = root.str("city"),
            region = root.str("region") ?: root.str("regionName"),
            country = root.str("country_name") ?: root.str("country"),
            countryCode = root.str("country_code") ?: root.str("countryCode"),
            isp = root.str("isp") ?: root.str("org") ?: root.str("organization_name") ?: connObj?.str("isp"),
            latitude = lat,
            longitude = lon,
            timezoneId = tz,
            providerName = name,
            latencyMs = latencyMs,
            nowMs = nowMs
        )
    }
}
