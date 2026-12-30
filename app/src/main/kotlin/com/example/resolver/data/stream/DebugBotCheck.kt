package com.example.resolver.data.stream

import android.content.Context
import java.io.File
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

internal object DebugBotCheck {
    private const val WALL = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""

    private fun mode(context: Context): String? =
        File(context.filesDir, "debug-botcheck").takeIf { it.exists() }?.readText()?.trim()

    fun wrap(context: Context, http: OkHttpClient): OkHttpClient = http.newBuilder().addInterceptor { chain ->
        val request = chain.request()
        if (mode(context) == "all" && request.url.encodedPath.endsWith("/youtubei/v1/player")) {
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(WALL.toResponseBody("application/json".toMediaType()))
                .build()
        } else {
            chain.proceed(request)
        }
    }.build()

    fun attach(context: Context, resolver: StreamResolver) {
        resolver.fallbackRoute = { _, _ ->
            if (mode(context) != null) throw BotCheckException(signedIn = false)
            null
        }
    }
}
