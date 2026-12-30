package com.example.resolver.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.ui.theme.GlassBorder
import com.example.resolver.ui.theme.SoftWarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private object ArtworkCache {
    val memory = object : LruCache<String, Bitmap>(64) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun diskFile(cacheDir: File, key: String): File {
        val dir = File(cacheDir, "art_cache").apply { if (!exists()) mkdirs() }
        val md = MessageDigest.getInstance("MD5").digest(key.toByteArray())
        val hex = md.joinToString("") { "%02x".format(it) }
        return File(dir, "$hex.jpg")
    }
}

fun resolveHighResArtworkUrl(videoId: String, rawUrl: String?): String? {
    if (!rawUrl.isNullOrBlank()) {
        val cleaned = rawUrl
            .replace("/default.jpg", "/hqdefault.jpg")
            .replace("/mqdefault.jpg", "/hqdefault.jpg")
            .replace("=w60-h60", "=w544-h544")
            .replace("=w120-h120", "=w544-h544")
        if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) {
            return cleaned
        }
    }
    val id = videoId.trim()
    if (
        id.isNotBlank() &&
        !id.startsWith("content://") &&
        !id.startsWith("file://") &&
        !id.startsWith("local_")
    ) {
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }
    return null
}

@Composable
fun ClearCoverArt(
    videoId: String,
    artworkUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    radius: Dp = 18.dp,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(radius)
    val targetUrl = remember(videoId, artworkUrl) { resolveHighResArtworkUrl(videoId, artworkUrl) }
    val cacheKey = remember(videoId, targetUrl) { "${videoId}_${targetUrl.orEmpty()}" }

    var bitmap by remember(cacheKey) { mutableStateOf(ArtworkCache.memory.get(cacheKey)) }
    var done by remember(cacheKey) { mutableStateOf(bitmap != null) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) {
            done = true
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            if (!artworkUrl.isNullOrBlank()) {
                if (artworkUrl.startsWith("file://")) {
                    val f = File(Uri.parse(artworkUrl).path.orEmpty())
                    if (f.exists()) return@withContext BitmapFactory.decodeFile(f.absolutePath)
                } else if (artworkUrl.startsWith("content://")) {
                    runCatching {
                        context.contentResolver.openInputStream(Uri.parse(artworkUrl))?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    }.getOrNull()?.let { return@withContext it }
                }
            }

            val disk = ArtworkCache.diskFile(context.cacheDir, cacheKey)
            if (disk.exists() && disk.length() > 512L) {
                runCatching { BitmapFactory.decodeFile(disk.absolutePath) }.getOrNull()?.let {
                    return@withContext it
                }
            }

            val candidates = buildList {
                if (targetUrl != null) add(targetUrl)
                if (
                    videoId.isNotBlank() &&
                    !videoId.startsWith("content://") &&
                    !videoId.startsWith("file://") &&
                    !videoId.startsWith("local_")
                ) {
                    add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                }
            }.distinct()

            for (url in candidates) {
                val bmp = runCatching {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3500
                        readTimeout = 4500
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Resolver/1.0 (Android)")
                    }
                    if (conn.responseCode !in 200..299) {
                        conn.disconnect()
                        null
                    } else {
                        val bytes = conn.inputStream.use { it.readBytes() }
                        conn.disconnect()
                        if (bytes.size < 512) null
                        else {
                            runCatching { FileOutputStream(disk).use { it.write(bytes) } }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                    }
                }.getOrNull()
                if (bmp != null && bmp.width >= 48) return@withContext bmp
            }
            null
        }
        if (decoded != null) {
            ArtworkCache.memory.put(cacheKey, decoded)
            bitmap = decoded
        }
        done = true
    }

    Surface(
        modifier = modifier.clip(shape),
        shape = shape,
        color = Color(0xFF14151D),
        border = BorderStroke(1.dp, GlassBorder.copy(alpha = 0.7f)),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF28222C), Color(0xFF151621), Color(0xFF0B0C12)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val initial = contentDescription
                        ?.trim()
                        ?.firstOrNull { it.isLetterOrDigit() }
                        ?.uppercaseChar()
                        ?.toString()
                        ?: "R"
                    Text(
                        text = if (done) initial else "·",
                        color = SoftWarm.copy(alpha = if (done) 0.9f else 0.5f),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
fun CoverArt(
    videoId: String,
    artworkUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    radius: Dp = 18.dp,
) {
    ClearCoverArt(
        videoId = videoId,
        artworkUrl = artworkUrl,
        contentDescription = contentDescription,
        modifier = modifier,
        radius = radius,
    )
}
