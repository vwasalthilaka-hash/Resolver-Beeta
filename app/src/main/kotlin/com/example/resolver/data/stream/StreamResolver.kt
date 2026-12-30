package com.example.resolver.data.stream

import com.example.resolver.data.innertube.YtmAuth
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class ResolvedStream(
    val videoId: String,
    val url: String,
    val mimeType: String,
    val bitrate: Int,
    val expiresAt: Long,
    val durationMs: Long,
    val headers: Map<String, String> = emptyMap(),
    val via: String = "innertube",
) {
    val cacheKey: String
        get() = if (via == "jiosaavn") "saavn:$videoId:$bitrate"
        else "yt:$videoId:" + (ITAG.find(url)?.groupValues?.get(1) ?: mimeType.substringAfter('/').ifBlank { "audio" })

    private companion object {
        val ITAG = Regex("""[?&]itag=(\d+)""")
    }
}

enum class StreamQuality(val maxKbps: Int) {
    High(Int.MAX_VALUE),
    Medium(Int.MAX_VALUE),
    Low(64),
    ;

    val megabytesPerHour: Int
        get() = when (this) {
            High -> 144
            Medium -> 77
            Low -> 29
        }

    val useJioSaavn: Boolean get() = false

    companion object {
        fun named(name: String?): StreamQuality? = when (name) {
            "Normal" -> Medium
            "DataSaver" -> Low
            "Max" -> High
            "Lossless" -> High
            else -> entries.firstOrNull { it.name == name }
        }
    }
}

open class StreamUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

class BotCheckException(val signedIn: Boolean, val onVpn: Boolean = false) : StreamUnavailableException(
    when {
        onVpn -> "YouTube is blocking this VPN server. Switch to another server, or let Resolver skip the VPN."
        signedIn -> "YouTube wants this connection to prove it isn't a bot, even with your account."
        else -> "YouTube wants this connection to prove it isn't a bot. Try switching networks or signing in."
    },
)

class StreamResolver(
    private val client: OkHttpClient,
    private val quality: () -> StreamQuality = { StreamQuality.High },
    private val downloadQuality: () -> StreamQuality = { StreamQuality.High },
    private val auth: () -> YtmAuth? = { null },
    private val onVpn: () -> Boolean = { false },
    private val songInfo: (String) -> Pair<String, String>? = { null },
    private val ytPackageOnly: () -> Boolean = { true },
) {
    private class Held(val stream: ResolvedStream, val quality: StreamQuality, @Volatile var playedAt: Long = 0)

    private val cache = ConcurrentHashMap<String, Held>()
    private val walks = ConcurrentHashMap<String, FutureTask<ResolvedStream>>()
    private val json = Json { ignoreUnknownKeys = true }

    internal var fallbackRoute: ((String, StreamQuality) -> ResolvedStream?)? = null

    @Volatile private var winner: Route? = null
    @Volatile private var winnerAt = 0L
    @Volatile private var allFailedAt = 0L

    private val unplayable = ConcurrentHashMap<String, Pair<Long, StreamUnavailableException>>()

    @Volatile private var visitor: String? = null
    @Volatile private var visitorAt = 0L

    private fun currentAuth(): YtmAuth? = auth()

    fun reset() {
        allFailedAt = 0
        winner = null
        visitor = null
        unplayable.clear()
    }

    fun warmUp(unmetered: Boolean) {
        if (unmetered && currentAuth() == null) runCatching { visitor() }
    }

    fun cached(videoId: String): ResolvedStream? {
        val held = cache[videoId] ?: return null
        val now = System.currentTimeMillis()
        if (held.stream.expiresAt - now <= MARGIN_MS) {
            cache.remove(videoId, held)
            return null
        }
        if (held.quality != quality() && now - held.playedAt > PIN_MS) return null
        return held.stream
    }

    fun playing(videoId: String) {
        cache[videoId]?.playedAt = System.currentTimeMillis()
    }

    fun known(videoId: String): ResolvedStream? = cache[videoId]?.stream

    private fun find(videoId: String): ResolvedStream {
        val quality = quality()
        return extract(videoId, quality).also { cache[videoId] = Held(it, quality) }
    }

    fun forget(videoId: String) {
        cache.remove(videoId)
        unplayable.remove(videoId)
    }

    fun invalidateWinner() {
        winner = null
        winnerAt = 0L
    }

    fun resolveBlocking(videoId: String): ResolvedStream {
        cached(videoId)?.let { return it }
        unplayable[videoId]?.let { (at, verdict) ->
            if (System.currentTimeMillis() - at < UNPLAYABLE_MS) throw verdict
            unplayable.remove(videoId)
        }
        val mine = FutureTask { find(videoId) }
        val running = walks.putIfAbsent(videoId, mine)
        if (running == null) {
            try {
                mine.run()
            } finally {
                walks.remove(videoId, mine)
            }
            return try {
                mine.get()
            } catch (e: ExecutionException) {
                throw e.cause ?: e
            }
        }
        return try {
            running.get()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("interrupted while finding $videoId")
        } catch (e: Exception) {
            cached(videoId) ?: find(videoId)
        }
    }

    fun resolveForDownload(videoId: String): ResolvedStream = extract(videoId, downloadQuality())

    suspend fun resolve(videoId: String): ResolvedStream = withContext(Dispatchers.IO) { resolveBlocking(videoId) }

    private fun tryJioSaavn(videoId: String): ResolvedStream? = runCatching {
        val (title, artist) = songInfo(videoId) ?: return null
        val stream = JioSaavnService.resolve(title, artist) ?: return null
        val resolved = ResolvedStream(
            videoId = videoId,
            url = stream.url,
            mimeType = "audio/mp4",
            bitrate = stream.kbps ?: 320,
            expiresAt = System.currentTimeMillis() + 24 * 3600_000L,
            durationMs = 0,
            via = "jiosaavn",
        )
        probeSaavn(resolved)
        resolved
    }.onFailure {
        runCatching { android.util.Log.i("resolver", "jiosaavn: ${it.javaClass.simpleName}: ${it.message?.take(160)}") }
    }.getOrNull()

    private fun probeSaavn(stream: ResolvedStream) {
        val request = Request.Builder().url(stream.url).header("Range", "bytes=0-1").build()
        client.newCall(request).execute().use { r ->
            if (r.code != 206 && r.code != 200) throw StreamUnavailableException("jiosaavn stream answered ${r.code}")
        }
    }

    enum class Route { Account, VisionOs, AndroidVr, IosProducer, Android, TvSimply, WebMusic, Fallback }

    private fun routes(): List<Route> {
        val account = currentAuth()
        val signedIn = account != null
        val packageOnly = ytPackageOnly()
        val ladder = buildList {
            if (signedIn) add(Route.Account)
            add(Route.IosProducer)
            add(Route.VisionOs)
            add(Route.Android)
            add(Route.TvSimply)
            add(Route.WebMusic)
            add(Route.AndroidVr)
            if (!packageOnly) add(Route.Fallback)
        }
        val sticky = winner?.takeIf { System.currentTimeMillis() - winnerAt < STICKY_MS }
        return if (sticky != null) listOf(sticky) + (ladder - sticky) else ladder
    }

    private fun extract(videoId: String, quality: StreamQuality): ResolvedStream {
        unplayable[videoId]?.let { (at, verdict) ->
            if (System.currentTimeMillis() - at < UNPLAYABLE_MS) throw verdict
            unplayable.remove(videoId)
        }
        val packageOnly = ytPackageOnly()
        if (!packageOnly && quality.useJioSaavn) {
            tryJioSaavn(videoId)?.let { return it }
        }
        val account = currentAuth()
        val signedIn = account != null
        val failFastWindow = if (packageOnly) 15_000L else FAIL_FAST_MS
        if (System.currentTimeMillis() - allFailedAt < failFastWindow) {
            val verdict = BotCheckException(signedIn, onVpn())
            unplayable[videoId] = System.currentTimeMillis() to verdict
            throw verdict
        }

        var botCheck = false
        var last: Exception? = null
        val second = buildList {
            if (signedIn) add(Route.Account)
            add(Route.IosProducer)
            add(Route.VisionOs)
            add(Route.Android)
            add(Route.TvSimply)
            add(Route.AndroidVr)
        }

        val tries = routes().map { it to false } + second.map { it to true }
        for ((route, fresh) in tries) {
            if (fresh && !botCheck) break
            if (fresh && route == second.first() && route != Route.Account) {
                visitor(fresh = true, clearOnFail = true)
            }
            try {
                val stream = attempt(route, videoId, quality, fresh = fresh, account = account)
                if (route != Route.Fallback) probe(stream, packageOnly)
                val won = route.takeIf { it != Route.Account && it != Route.Fallback }
                if (won != null && won != winner) {
                    winner = won
                    winnerAt = System.currentTimeMillis()
                }
                allFailedAt = 0
                unplayable.remove(videoId)
                runCatching { android.util.Log.i("resolver", "resolved $videoId via $route${if (fresh) " (fresh)" else ""}") }
                return stream
            } catch (e: Exception) {
                last = e
                if (winner == route) {
                    winner = null
                    winnerAt = 0L
                }
                runCatching { android.util.Log.i("resolver", "route $route${if (fresh) " (fresh)" else ""}: ${e.javaClass.simpleName}: ${e.message?.take(160)}") }
                val bot = isBotCheck(e)
                botCheck = botCheck || bot
            }
        }
        if (botCheck) {
            allFailedAt = System.currentTimeMillis()
            val verdict = BotCheckException(signedIn, onVpn())
            unplayable[videoId] = System.currentTimeMillis() to verdict
            throw verdict
        }
        val verdict = StreamUnavailableException("Couldn't get this song from YouTube: ${last?.message}", last)
        unplayable[videoId] = System.currentTimeMillis() to verdict
        throw verdict
    }

    internal fun viaRoute(route: Route, videoId: String): ResolvedStream =
        attempt(route, videoId, quality(), fresh = false, account = currentAuth())
            .also { if (route != Route.Fallback) probe(it, ytPackageOnly()) }

    private fun isBotCheck(e: Throwable): Boolean = generateSequence(e) { it.cause }.any {
        it is BotWall || it is BotCheckException || (it.message?.contains("not a bot", ignoreCase = true) == true)
    }

    private fun attempt(
        route: Route,
        videoId: String,
        quality: StreamQuality,
        fresh: Boolean,
        account: YtmAuth?,
    ): ResolvedStream = when (route) {
        Route.Fallback -> {
            if (ytPackageOnly()) throw StreamUnavailableException("YT Package mode blocks external fallback")
            fallbackRoute?.invoke(videoId, quality) ?: tryJioSaavn(videoId)
                ?: throw StreamUnavailableException("No fallback stream available")
        }
        Route.Account -> {
            val signed = account ?: throw StreamUnavailableException("Account route requires YtmAuth")
            innerTube(WEB_MUSIC, videoId, quality, signed, visitorId = null)
        }
        Route.VisionOs -> innerTube(VISIONOS, videoId, quality, null, visitorId = if (fresh) null else visitor())
        Route.AndroidVr -> innerTube(ANDROID_VR, videoId, quality, null, visitorId = if (fresh) null else visitor())
        Route.IosProducer -> innerTube(IOS_PRODUCER, videoId, quality, null, visitorId = if (fresh) null else visitor())
        Route.Android -> innerTube(ANDROID, videoId, quality, null, visitorId = if (fresh) null else visitor())
        Route.TvSimply -> innerTube(TV_SIMPLY, videoId, quality, null, visitorId = if (fresh) null else visitor())
        Route.WebMusic -> innerTube(WEB_MUSIC, videoId, quality, null, visitorId = if (fresh) null else visitor())
    }

    private fun <T> pick(byRate: List<T>, quality: StreamQuality, kbps: (T) -> Int): T? =
        byRate.lastOrNull { kbps(it) <= quality.maxKbps } ?: byRate.firstOrNull()

    private fun expiry(url: String): Long =
        EXPIRE.find(url)?.groupValues?.get(1)?.toLongOrNull()?.times(1000) ?: (System.currentTimeMillis() + 5 * 3600_000L)

    private class Client(
        val name: String,
        val version: String,
        val id: Int,
        val host: String,
        val userAgent: String?,
        val extra: Map<String, String> = emptyMap(),
        val androidSdk: Int? = null,
    )

    private class BotWall(reason: String) : Exception(reason)

    private fun visitor(fresh: Boolean = false, clearOnFail: Boolean = false): String? {
        val now = System.currentTimeMillis()
        visitor?.takeIf { !fresh && now - visitorAt < VISITOR_TTL_MS }?.let { return it }
        val id = runCatching {
            val request = Request.Builder().url("https://www.youtube.com/sw.js_data").header("User-Agent", USER_AGENT).build()
            client.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                VISITOR.find(text)?.groupValues?.get(1)
            }
        }.getOrNull()
        if (id != null) {
            visitor = id
            visitorAt = now
            return id
        }
        if (clearOnFail) {
            visitor = null
            visitorAt = 0L
            return null
        }
        return visitor
    }

    private fun innerTube(
        c: Client,
        videoId: String,
        quality: StreamQuality,
        account: YtmAuth?,
        visitorId: String?,
    ): ResolvedStream {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", c.name)
                    put("clientVersion", c.version)
                    put("hl", "en")
                    put("gl", "US")
                    visitorId?.let { put("visitorData", it) }
                    c.extra.forEach { (k, v) -> put(k, v) }
                    c.androidSdk?.let { put("androidSdkVersion", it) }
                }
                account?.profile?.pageId?.let { page -> putJsonObject("user") { put("onBehalfOfUser", page) } }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val origin = "https://${c.host}"
        val request = Request.Builder()
            .url("$origin/youtubei/v1/player?prettyPrint=false")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .header("X-YouTube-Client-Name", c.id.toString())
            .header("X-YouTube-Client-Version", c.version)
            .header("Origin", origin)
            .apply {
                header("User-Agent", c.userAgent ?: USER_AGENT)
                visitorId?.let { header("X-Goog-Visitor-Id", it) }
                account?.sign(this, origin)
            }
            .build()
        val response = client.newCall(request).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw StreamUnavailableException("${c.name} answered ${r.code}")
            json.parseToJsonElement(raw).jsonObject
        }
        val playability = response["playabilityStatus"]?.jsonObject
        val status = playability?.get("status")?.jsonPrimitive?.contentOrNull
        if (status != "OK") {
            val reason = playability?.get("reason")?.jsonPrimitive?.contentOrNull ?: status.orEmpty()
            if (status == "LOGIN_REQUIRED" || reason.contains("bot", ignoreCase = true)) throw BotWall(reason)
            throw StreamUnavailableException("${c.name}: $reason")
        }
        val data = response["streamingData"]?.jsonObject ?: throw StreamUnavailableException("${c.name}: no streams")
        val addressed = { f: JsonObject ->
            val rawUrl = f["url"]?.jsonPrimitive?.contentOrNull
            !rawUrl.isNullOrBlank()
        }
        val formats = (data["adaptiveFormats"] as? JsonArray).orEmpty().map { it.jsonObject }.filter(addressed)
        val audio = formats.filter { it.mime().startsWith("audio/") }
            .sortedBy { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
        val chosen = pick(audio, quality) { (it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0) / 1000 }
            ?: (data["formats"] as? JsonArray).orEmpty().map { it.jsonObject }.filter(addressed).firstOrNull { it.itag() == 18 }
            ?: throw StreamUnavailableException("${c.name}: no audio")
        val url = chosen["url"]?.jsonPrimitive?.contentOrNull ?: throw StreamUnavailableException("stream has no address")
        val duration = (chosen["approxDurationMs"]?.jsonPrimitive?.contentOrNull?.toLongOrNull())
            ?: (response["videoDetails"]?.jsonObject?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()?.times(1000))
            ?: 0
        return ResolvedStream(
            videoId = videoId,
            url = url,
            mimeType = chosen.mime(),
            bitrate = (chosen["bitrate"]?.jsonPrimitive?.intOrNull ?: 0) / 1000,
            expiresAt = expiry(url),
            durationMs = duration,
            headers = headersFor(url, fallbackClient = c.name),
            via = c.name.lowercase() + if (account != null) "+account" else "",
        )
    }

    private fun JsonObject.mime(): String = this["mimeType"]?.jsonPrimitive?.contentOrNull?.substringBefore(';')?.trim().orEmpty()
    private fun JsonObject.itag(): Int = this["itag"]?.jsonPrimitive?.intOrNull ?: 0

    private fun probe(stream: ResolvedStream, packageOnly: Boolean) {
        val size = CLEN.find(stream.url)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val hasPresetRange = stream.url.contains("range=", ignoreCase = true)
        val ranges = buildList {
            if (!hasPresetRange) add("bytes=0-1")
            if (!packageOnly && !hasPresetRange && size > DEEP_PROBE + 2) add("bytes=$DEEP_PROBE-${DEEP_PROBE + 1}")
        }
        for (rangeHeader in ranges) {
            val request = Request.Builder().url(stream.url).header("Range", rangeHeader)
                .apply { stream.headers.forEach { (k, v) -> header(k, v) } }
                .build()
            client.newCall(request).execute().use { r ->
                if (r.code != 206 && r.code != 200) {
                    throw StreamUnavailableException("${stream.via} stream answered ${r.code} on $rangeHeader")
                }
            }
        }
        if (hasPresetRange) {
            val request = Request.Builder().url(stream.url)
                .apply { stream.headers.forEach { (k, v) -> header(k, v) } }
                .build()
            client.newCall(request).execute().use { r ->
                if (r.code != 206 && r.code != 200) {
                    throw StreamUnavailableException("${stream.via} stream answered ${r.code}")
                }
            }
        }
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

        private const val MARGIN_MS = 10 * 60_000L
        private const val PIN_MS = 15 * 60_000L
        private const val STICKY_MS = 30 * 60_000L
        private const val FAIL_FAST_MS = 5 * 60_000L
        private const val VISITOR_TTL_MS = 6 * 3600_000L
        private const val UNPLAYABLE_MS = 10 * 60_000L
        private const val DEEP_PROBE = 1_100_000L
        private val CLEN = Regex("""[?&]clen=(\d+)""")

        private val EXPIRE = Regex("""[?&]expire=(\d+)""")
        private val VISITOR = Regex(""""(Cg[A-Za-z0-9_%-]{20,})"""")
        private val JSON_TYPE = "application/json".toMediaType()

        private const val IOS_AGENT = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"

        fun headersFor(url: String, fallbackClient: String = ""): Map<String, String> {
            val client = CLIENT_PARAM.find(url)?.groupValues?.get(1)?.uppercase()
                .orEmpty()
                .ifBlank { fallbackClient.uppercase() }
            val app = listOf(IOS_PRODUCER, VISIONOS, ANDROID_VR, ANDROID).firstOrNull { it.name == client }
            return when {
                app?.userAgent != null -> mapOf("User-Agent" to app.userAgent)
                client.startsWith("IOS") -> mapOf("User-Agent" to IOS_AGENT)
                client.startsWith("ANDROID") -> mapOf("User-Agent" to ANDROID.userAgent!!)
                else -> web("https://www.youtube.com")
            }
        }

        private fun web(origin: String) = mapOf(
            "User-Agent" to USER_AGENT,
            "Origin" to origin,
            "Referer" to "$origin/",
        )

        private val CLIENT_PARAM = Regex("""[?&]c=([A-Za-z0-9_]+)""")

        private val IOS_PRODUCER = Client(
            name = "IOS_PRODUCER", version = "0.147.945", id = 92, host = "www.youtube.com",
            userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            extra = mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82"),
        )
        private val VISIONOS = Client(
            name = "VISIONOS", version = "1.02", id = 101, host = "www.youtube.com",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            extra = mapOf("deviceMake" to "Apple", "deviceModel" to "RealityDevice17,1", "osName" to "visionOS", "osVersion" to "26.5.23O471"),
        )
        private val ANDROID_VR = Client(
            name = "ANDROID_VR", version = "1.65.10", id = 28, host = "www.youtube.com",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1)",
            extra = mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "osName" to "Android", "osVersion" to "12L"),
            androidSdk = 32,
        )
        private val ANDROID = Client(
            name = "ANDROID", version = "21.26.364", id = 3, host = "www.youtube.com",
            userAgent = "com.google.android.youtube/21.26.364 (Linux; U; Android 11)",
            extra = mapOf("osName" to "Android", "osVersion" to "11"),
            androidSdk = 30,
        )
        private val TV_SIMPLY = Client(
            name = "TVHTML5_SIMPLY", version = "1.0", id = 75, host = "www.youtube.com",
            userAgent = null,
        )
        private val WEB_MUSIC = Client(
            name = "WEB_REMIX", version = "1.20260707.12.00", id = 67, host = "www.youtube.com",
            userAgent = null,
        )
    }
}
