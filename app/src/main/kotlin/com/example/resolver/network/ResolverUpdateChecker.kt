package com.example.resolver.network

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

const val RESOLVER_VERSION_JSON_URL =
    "https://raw.githubusercontent.com/vwasalthilaka-hash/Resolver-Beeta/main/version.json"

private const val RESOLVER_LATEST_RELEASE_URL =
    "https://github.com/vwasalthilaka-hash/Resolver-Beeta/releases/latest"

private const val UPDATE_PREFS_NAME = "resolver_update_prefs"
private const val KEY_DISMISSED_CODE = "dismissed_version_code"

data class ResolverReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun currentVersionCode(context: Context): Int {
    val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo.longVersionCode.toInt()
    } else {
        @Suppress("DEPRECATION")
        pkgInfo.versionCode
    }
}

private fun openDownloadUrl(context: Context, targetUrl: String) {
    val cleanUrl = targetUrl.trim().ifBlank { RESOLVER_LATEST_RELEASE_URL }
    val uri = Uri.parse(cleanUrl)
    val activity = context.findActivity()

    val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    val launched = runCatching {
        if (activity != null) activity.startActivity(viewIntent) else context.startActivity(viewIntent)
        true
    }.getOrDefault(false)

    if (!launched) {
        val fallbackUri = Uri.parse(RESOLVER_LATEST_RELEASE_URL)
        val fallbackIntent = Intent(Intent.ACTION_VIEW, fallbackUri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackOk = runCatching {
            if (activity != null) activity.startActivity(fallbackIntent) else context.startActivity(fallbackIntent)
            true
        }.getOrDefault(false)

        if (!fallbackOk) {
            Toast.makeText(context, "Could not open download link", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun ResolverUpdatePrompt(
    versionJsonUrl: String = RESOLVER_VERSION_JSON_URL,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var remoteRelease by remember { mutableStateOf<ResolverReleaseInfo?>(null) }

    LaunchedEffect(versionJsonUrl) {
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val client = ResolverHttp.createClient()
                val req = okhttp3.Request.Builder().url(versionJsonUrl).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body?.string().orEmpty()
                    val json = JSONObject(body)
                    ResolverReleaseInfo(
                        versionCode = json.optInt("versionCode", -1),
                        versionName = json.optString("versionName", ""),
                        apkUrl = json.optString("apkUrl", ""),
                        notes = json.optString("notes", ""),
                    )
                }
            }.getOrNull()
        }

        if (fetched != null && fetched.versionCode > 0) {
            val localCode = runCatching { currentVersionCode(context) }.getOrDefault(0)
            val dismissedCode = prefs.getInt(KEY_DISMISSED_CODE, -1)
            if (fetched.versionCode > localCode && fetched.versionCode != dismissedCode) {
                remoteRelease = fetched
            }
        }
    }

    val release = remoteRelease
    if (release != null) {
        AlertDialog(
            onDismissRequest = {
                prefs.edit().putInt(KEY_DISMISSED_CODE, release.versionCode).apply()
                remoteRelease = null
            },
            title = { Text("Update Available (${release.versionName})") },
            text = {
                Text(
                    release.notes.ifBlank {
                        "A new Resolver APK is ready on GitHub Releases."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = release.apkUrl
                        remoteRelease = null
                        openDownloadUrl(context, url)
                    },
                ) {
                    Text("Download APK")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        prefs.edit().putInt(KEY_DISMISSED_CODE, release.versionCode).apply()
                        remoteRelease = null
                    },
                ) {
                    Text("Later")
                }
            },
        )
    }
}
