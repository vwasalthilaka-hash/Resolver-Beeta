package com.example.resolver.data.stream

import java.net.Inet4Address
import java.net.InetAddress
import okhttp3.Dns

object SameFamilyDns : Dns {
    private val hosts = listOf("youtube.com", "googlevideo.com", "youtubei.googleapis.com", "ytimg.com")

    override fun lookup(hostname: String): List<InetAddress> {
        val all = Dns.SYSTEM.lookup(hostname)
        if (hosts.none { hostname == it || hostname.endsWith(".$it") }) return all
        val v4 = all.filterIsInstance<Inet4Address>()
        return v4.ifEmpty { all }
    }
}
