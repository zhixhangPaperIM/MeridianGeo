package io.meridian.geotz.core.network

import android.content.Context
import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.model.ProxyType
import okhttp3.Cache
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

class Ipv4PreferredDns(
    private val preferIpv4: Boolean,
    private val delegate: Dns = Dns.SYSTEM
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        if (!preferIpv4 || addresses.size <= 1) return addresses
        val (ipv4, others) = addresses.partition { it is Inet4Address }
        return if (ipv4.isNotEmpty()) ipv4 + others else addresses
    }
}

object OkHttpFactory {
    private const val TILE_CACHE_BYTES = 25L * 1024L * 1024L

    fun buildApiClient(settings: AppSettings): OkHttpClient {
        return OkHttpClient.Builder()
            .dns(Ipv4PreferredDns(settings.preferIpv4))
            .applyProxy(settings)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .build()
    }

    fun buildTileClient(context: Context, settings: AppSettings): OkHttpClient {
        val cacheDir = File(context.cacheDir, "map_tiles")
        return OkHttpClient.Builder()
            .cache(Cache(cacheDir, TILE_CACHE_BYTES))
            .dns(Ipv4PreferredDns(settings.preferIpv4))
            .applyProxy(settings)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "MeridianGeo/1.0 (Android)")
                    .build()
                chain.proceed(req)
            }
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun OkHttpClient.Builder.applyProxy(settings: AppSettings): OkHttpClient.Builder {
        if (settings.proxyType == ProxyType.DIRECT) return this
        val host = settings.proxyHost.trim()
        val port = settings.proxyPort
        if (host.isEmpty() || port !in 1..65535) return this
        val javaProxyType = when (settings.proxyType) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS5 -> Proxy.Type.SOCKS
            ProxyType.DIRECT -> return this
        }
        return proxy(Proxy(javaProxyType, InetSocketAddress(host, port)))
    }
}
