package com.example.resolver.network

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient

object ResolverHttp {
    private val fallbackDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                Dns.SYSTEM.lookup(hostname)
            } catch (primaryError: UnknownHostException) {
                val resolved = runCatching {
                    InetAddress.getAllByName(hostname).toList()
                }.getOrDefault(emptyList())
                if (resolved.isNotEmpty()) resolved else throw primaryError
            }
        }
    }

    fun createClient(): OkHttpClient = OkHttpClient.Builder()
        .dns(fallbackDns)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
}
