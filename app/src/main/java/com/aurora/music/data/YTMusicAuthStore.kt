package com.aurora.music.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.aurora.music.model.YTMusicSessionSummary
import java.security.MessageDigest

class YTMusicAuthStore(context: Context) {
    // Fail closed: if Keystore/EncryptedSharedPreferences fails, keep credentials in-memory ONLY (zero plaintext disk fallback!)
    private val prefs: SharedPreferences? = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "aurora_yt_auth_v1",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    @Volatile private var memCookie: String? = null
    @Volatile private var memVisitor: String? = null
    @Volatile private var memName: String? = null
    @Volatile private var memHandle: String? = null
    @Volatile private var memAvatar: String? = null

    fun getCookieHeader(): String? =
        (prefs?.getString(KEY_COOKIE, null) ?: memCookie)?.takeIf { it.isNotBlank() }

    fun getVisitorData(): String? =
        (prefs?.getString(KEY_VISITOR, null) ?: memVisitor)?.takeIf { it.isNotBlank() }

    fun saveVisitorData(visitorData: String) {
        if (visitorData.isNotBlank()) {
            memVisitor = visitorData
            prefs?.edit()?.putString(KEY_VISITOR, visitorData)?.apply()
        }
    }

    fun saveSession(cookieHeader: String, displayName: String? = null, handle: String? = null, avatarUrl: String? = null) {
        memCookie = cookieHeader
        memName = displayName ?: "Akun YouTube Music"
        memHandle = handle
        memAvatar = avatarUrl
        prefs?.edit()
            ?.putString(KEY_COOKIE, cookieHeader)
            ?.putString(KEY_NAME, memName)
            ?.putString(KEY_HANDLE, handle)
            ?.putString(KEY_AVATAR, avatarUrl)
            ?.apply()
    }

    fun signOut() {
        memCookie = null
        memName = null
        memHandle = null
        memAvatar = null
        prefs?.edit()
            ?.remove(KEY_COOKIE)
            ?.remove(KEY_NAME)
            ?.remove(KEY_HANDLE)
            ?.remove(KEY_AVATAR)
            ?.apply()
    }

    fun getSummary(): YTMusicSessionSummary {
        val cookie = getCookieHeader()
        val hasSapisid = extractCookieValue(cookie, "SAPISID") != null ||
            extractCookieValue(cookie, "__Secure-3PAPISID") != null
        return YTMusicSessionSummary(
            isSignedIn = hasSapisid,
            displayName = prefs?.getString(KEY_NAME, null) ?: memName,
            handle = prefs?.getString(KEY_HANDLE, null) ?: memHandle,
            avatarURL = prefs?.getString(KEY_AVATAR, null) ?: memAvatar,
        )
    }

    fun buildSapisidHashHeader(origin: String = "https://music.youtube.com"): String? {
        val cookie = getCookieHeader() ?: return null
        val sapisid = extractCookieValue(cookie, "SAPISID")
            ?: extractCookieValue(cookie, "__Secure-3PAPISID")
            ?: return null
        val ts = System.currentTimeMillis() / 1000L
        val payload = "$ts $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$hex"
    }

    companion object {
        private const val KEY_COOKIE = "cookie_header"
        private const val KEY_VISITOR = "visitor_data"
        private const val KEY_NAME = "display_name"
        private const val KEY_HANDLE = "handle"
        private const val KEY_AVATAR = "avatar_url"

        fun extractCookieValue(cookieHeader: String?, name: String): String? {
            if (cookieHeader.isNullOrBlank()) return null
            return cookieHeader.split(';')
                .map { it.trim() }
                .firstOrNull { it.startsWith("$name=") }
                ?.substringAfter("$name=")
                ?.takeIf { it.isNotBlank() }
        }
    }
}
