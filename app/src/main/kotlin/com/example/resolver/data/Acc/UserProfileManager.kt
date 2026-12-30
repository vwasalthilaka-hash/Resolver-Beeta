package com.example.resolver.player

import android.content.Context
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

data class UserProfile(
    val email: String,
    val displayName: String,
    val likedIds: MutableSet<String> = linkedSetOf(),
    val recentQueries: MutableList<String> = mutableListOf(),
    val history: MutableList<Song> = mutableListOf(),
)

class UserProfileManager(context: Context) {
    private val prefs = context.getSharedPreferences("resolver_accounts_v1", Context.MODE_PRIVATE)

    fun activeEmail(): String? = prefs.getString("active_email", null)?.trim()?.lowercase()

    fun allAccounts(): List<Pair<String, String>> {
        val arr = JSONArray(prefs.getString("accounts_json", "[]"))
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val email = obj.optString("email").trim().lowercase()
                val name = obj.optString("name").ifBlank { email.substringBefore("@") }
                if (email.isNotBlank()) add(email to name)
            }
        }
    }

    fun signIn(email: String, displayName: String = ""): UserProfile {
        val cleanEmail = email.trim().lowercase()
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@") }

        val accounts = allAccounts().toMutableList()
        if (accounts.none { it.first == cleanEmail }) {
            accounts.add(cleanEmail to cleanName)
            val arr = JSONArray()
            accounts.forEach { (e, n) ->
                arr.put(JSONObject().put("email", e).put("name", n))
            }
            prefs.edit().putString("accounts_json", arr.toString()).apply()
        }
        prefs.edit().putString("active_email", cleanEmail).apply()
        return loadProfile(cleanEmail, cleanName)
    }

    fun signOut() {
        prefs.edit().remove("active_email").apply()
    }

    fun loadProfile(email: String, fallbackName: String = ""): UserProfile {
        val key = "profile_${sha256(email.trim().lowercase())}"
        val raw = prefs.getString(key, null)
        val defaultName = fallbackName.ifBlank { email.substringBefore("@") }
        if (raw.isNullOrBlank()) return UserProfile(email, defaultName)

        return runCatching {
            val obj = JSONObject(raw)
            val liked = linkedSetOf<String>().apply {
                val lArr = obj.optJSONArray("liked") ?: JSONArray()
                for (i in 0 until lArr.length()) add(lArr.optString(i))
            }
            val queries = mutableListOf<String>().apply {
                val qArr = obj.optJSONArray("queries") ?: JSONArray()
                for (i in 0 until qArr.length()) add(qArr.optString(i))
            }
            val hist = mutableListOf<Song>().apply {
                val hArr = obj.optJSONArray("history") ?: JSONArray()
                for (i in 0 until hArr.length()) {
                    val s = hArr.optJSONObject(i) ?: continue
                    val id = s.optString("id")
                    val title = s.optString("title")
                    if (id.isNotBlank() && title.isNotBlank()) {
                        add(
                            Song(
                                id = id,
                                title = title,
                                artistLine = s.optString("artist"),
                                artworkUrl = s.optString("artwork").ifBlank { null },
                            ),
                        )
                    }
                }
            }
            UserProfile(
                email = obj.optString("email", email),
                displayName = obj.optString("name", defaultName),
                likedIds = liked,
                recentQueries = queries,
                history = hist,
            )
        }.getOrElse { UserProfile(email, defaultName) }
    }

    fun saveProfile(profile: UserProfile) {
        val key = "profile_${sha256(profile.email.trim().lowercase())}"
        val histArr = JSONArray()
        profile.history.take(40).forEach { song ->
            histArr.put(
                JSONObject()
                    .put("id", song.id)
                    .put("title", song.title)
                    .put("artist", song.artistLine)
                    .put("artwork", song.artworkUrl ?: ""),
            )
        }
        val obj = JSONObject()
            .put("email", profile.email)
            .put("name", profile.displayName)
            .put("liked", JSONArray(profile.likedIds.toList()))
            .put("queries", JSONArray(profile.recentQueries.take(25)))
            .put("history", histArr)
        prefs.edit().putString(key, obj.toString()).apply()
    }

    fun exportProfileJson(email: String): String {
        val key = "profile_${sha256(email.trim().lowercase())}"
        return prefs.getString(key, "{}") ?: "{}"
    }

    fun importProfileJson(jsonText: String): UserProfile? {
        return runCatching {
            val obj = JSONObject(jsonText)
            val email = obj.optString("email").trim().lowercase()
            if (email.isBlank()) return null
            val name = obj.optString("name").ifBlank { email.substringBefore("@") }
            val profile = signIn(email, name)
            val key = "profile_${sha256(email)}"
            prefs.edit().putString(key, obj.toString()).apply()
            loadProfile(email, name)
        }.getOrNull()
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
