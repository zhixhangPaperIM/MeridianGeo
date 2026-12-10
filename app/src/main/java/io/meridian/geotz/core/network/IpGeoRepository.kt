package io.meridian.geotz.core.network

import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.model.IpGeoInfo
import io.meridian.geotz.core.model.ProviderBenchmark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class IpGeoRepository(
    private val providers: List<IpGeoProvider> = defaultProviders(),
    private val clientFactory: (AppSettings) -> OkHttpClient = { OkHttpFactory.buildApiClient(it) }
) {
    companion object {
        fun defaultProviders(): List<IpGeoProvider> = listOf(
            CustomEndpointProvider(),
            IpWhoIsProvider(),
            GeoJsProvider(),
            IpApiCoProvider(),
            IpInfoProvider()
        )
    }

    suspend fun fetchCurrentIpGeo(settings: AppSettings): Result<IpGeoInfo> {
        val client = clientFactory(settings)
        val errors = mutableListOf<String>()

        for (provider in providers) {
            val url = provider.buildUrl(settings) ?: continue
            val attempt = querySingleProvider(client, provider, url)
            if (attempt.isSuccess) {
                return attempt
            } else {
                errors += "${provider.name}: ${attempt.exceptionOrNull()?.message ?: "unknown error"}"
            }
        }
        return Result.failure(
            IOException(
                if (errors.isEmpty()) "No IP geolocation providers configured"
                else errors.joinToString(" | ")
            )
        )
    }

    suspend fun benchmarkAllProviders(settings: AppSettings): List<ProviderBenchmark> = coroutineScope {
        val client = clientFactory(settings)
        providers.mapNotNull { provider ->
            val url = provider.buildUrl(settings) ?: return@mapNotNull null
            async {
                val res = querySingleProvider(client, provider, url)
                val geo = res.getOrNull()
                if (geo != null) {
                    ProviderBenchmark(
                        providerName = provider.name,
                        success = true,
                        latencyMs = geo.latencyMs,
                        ip = geo.ip,
                        summary = "${geo.city}, ${geo.countryCode.ifBlank { geo.country }} · ${geo.timezoneId}"
                    )
                } else {
                    ProviderBenchmark(
                        providerName = provider.name,
                        success = false,
                        latencyMs = 0L,
                        error = res.exceptionOrNull()?.message ?: "Failed"
                    )
                }
            }
        }.awaitAll()
    }

    private suspend fun querySingleProvider(
        client: OkHttpClient,
        provider: IpGeoProvider,
        url: String
    ): Result<IpGeoInfo> {
        val start = System.nanoTime()
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "MeridianGeo/1.0")
                .build()
            val body = client.newCall(request).awaitString()
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            Result.success(provider.parse(body, elapsedMs))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun Call.awaitString(): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        cont.resumeWithException(IOException("HTTP ${res.code}"))
                        return
                    }
                    val text = res.body?.string()
                    if (text.isNullOrBlank()) {
                        cont.resumeWithException(IOException("Empty response body"))
                    } else {
                        cont.resume(text)
                    }
                }
            }
        })
    }
}
