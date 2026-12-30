package com.example.resolver.player

import android.net.Uri
import java.io.File

object OfflinePlaybackHelper {

    fun isLocalOrOfflineUri(idOrUri: String): Boolean {
        val v = idOrUri.trim()
        return v.startsWith("content://") ||
            v.startsWith("file://") ||
            v.startsWith("/")
    }

    fun resolvePlayableUri(song: Song): Uri? {
        val id = song.id.trim()
        if (id.startsWith("content://") || id.startsWith("file://")) {
            return Uri.parse(id)
        }
        if (id.startsWith("/")) {
            val f = File(id)
            if (f.exists() && f.length() > 0L) return Uri.fromFile(f)
        }
        val downloaded = OfflineDownloadManager.localFileFor(id)
        if (downloaded != null && downloaded.exists() && downloaded.length() > 0L) {
            return Uri.fromFile(downloaded)
        }
        return null
    }
}
