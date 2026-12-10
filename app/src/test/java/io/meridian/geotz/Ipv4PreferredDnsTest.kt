package io.meridian.geotz

import io.meridian.geotz.core.network.Ipv4PreferredDns
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

class Ipv4PreferredDnsTest {

    private val ipv6 = InetAddress.getByAddress("example.com", ByteArray(16) { 0x20 })
    private val ipv4 = InetAddress.getByAddress("example.com", byteArrayOf(1, 2, 3, 4))

    @Test
    fun preferIpv4_placesInet4AheadOfInet6() {
        val delegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(ipv6, ipv4)
        }
        val dns = Ipv4PreferredDns(preferIpv4 = true, delegate = delegate)
        val out = dns.lookup("example.com")
        assertTrue(out[0] is Inet4Address)
        assertTrue(out[1] is Inet6Address)
    }

    @Test
    fun preferIpv4_ipv6OnlyFallsBackCleanly() {
        val delegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(ipv6)
        }
        val dns = Ipv4PreferredDns(preferIpv4 = true, delegate = delegate)
        val out = dns.lookup("example.com")
        assertEquals(listOf(ipv6), out)
    }

    @Test
    fun preferIpv4Disabled_preservesOriginalOrder() {
        val delegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(ipv6, ipv4)
        }
        val dns = Ipv4PreferredDns(preferIpv4 = false, delegate = delegate)
        val out = dns.lookup("example.com")
        assertEquals(listOf(ipv6, ipv4), out)
    }
}
