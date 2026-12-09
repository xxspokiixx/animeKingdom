package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.example.BuildConfig

data class XtreamCredentials(val url: String, val user: String, val password: String)

object XtreamConfigStore {
    private const val PREFS_NAME = "xtream_credentials"
    private const val KEY_URL = "url"
    private const val KEY_USER = "user"
    private const val KEY_PASSWORD = "password"

    private var bindAttempted = false
    private var preferences: SharedPreferences? = null

    @Synchronized
    fun bind(context: Context) {
        if (bindAttempted) return
        bindAttempted = true
        val appContext = context.applicationContext
        // A broken Keystore must not prevent the app from starting; the BuildConfig
        // fallback in XtreamClient still covers local ADB builds in that case.
        preferences = runCatching {
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                PREFS_NAME,
                masterKeyAlias,
                appContext,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
    }

    fun load(): XtreamCredentials? {
        val prefs = preferences ?: return null
        val url = prefs.getString(KEY_URL, null)?.takeIf { it.isNotBlank() } ?: return null
        val user = prefs.getString(KEY_USER, null)?.takeIf { it.isNotBlank() } ?: return null
        val password = prefs.getString(KEY_PASSWORD, null)?.takeIf { it.isNotBlank() } ?: return null
        return XtreamCredentials(url, user, password)
    }

    fun hasCredentials(): Boolean = load() != null

    fun save(url: String, user: String, password: String) {
        val prefs = preferences ?: return
        prefs.edit()
            .putString(KEY_URL, url.trim())
            .putString(KEY_USER, user.trim())
            .putString(KEY_PASSWORD, password.trim())
            .apply()
    }

    fun clear() {
        preferences?.edit()?.clear()?.apply()
    }
}

private fun buildConfigCredentials(): XtreamCredentials? {
    val credentials = XtreamCredentials(
        BuildConfig.XTREAM_URL,
        BuildConfig.XTREAM_USER,
        BuildConfig.XTREAM_PASSWORD,
    )
    return credentials.takeIf { c ->
        listOf(c.url, c.user, c.password).all { it.isNotBlank() }
    }
}

fun hasXtreamCredentials(context: Context): Boolean {
    XtreamConfigStore.bind(context)
    return XtreamConfigStore.hasCredentials() || buildConfigCredentials() != null
}

fun isXtreamVisible(context: Context): Boolean =
    BuildConfig.XP_SUBRELEASE || hasXtreamCredentials(context)
