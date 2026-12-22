package com.beats.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** Keeps the ACE Music key encrypted on the phone, plus a few simple preferences. */
class SettingsStore(context: Context) {

    private val secure: SharedPreferences = createSecure(context)
    private val plain: SharedPreferences = context.getSharedPreferences("beats_prefs", Context.MODE_PRIVATE)

    private val _apiKey = MutableStateFlow(secure.getString(KEY_API, "").orEmpty())
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _baseUrl = MutableStateFlow(plain.getString(KEY_URL, DEFAULT_URL) ?: DEFAULT_URL)
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    private val _theme = MutableStateFlow(
        runCatching { ThemeMode.valueOf(plain.getString(KEY_THEME, ThemeMode.DARK.name).orEmpty()) }
            .getOrDefault(ThemeMode.DARK),
    )
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    fun setApiKey(value: String) {
        val key = value.trim()
        secure.edit().putString(KEY_API, key).apply()
        _apiKey.value = key
    }

    /** Returns false when the address is not a secure (https) address. */
    fun setBaseUrl(value: String): Boolean {
        val url = value.trim().trimEnd('/')
        if (!url.startsWith("https://") || url.length < 12) return false
        plain.edit().putString(KEY_URL, url).apply()
        _baseUrl.value = url
        return true
    }

    fun resetBaseUrl() {
        plain.edit().putString(KEY_URL, DEFAULT_URL).apply()
        _baseUrl.value = DEFAULT_URL
    }

    fun setTheme(mode: ThemeMode) {
        plain.edit().putString(KEY_THEME, mode.name).apply()
        _theme.value = mode
    }

    companion object {
        const val DEFAULT_URL = "https://api.acemusic.ai"
        private const val KEY_API = "ace_api_key"
        private const val KEY_URL = "ace_base_url"
        private const val KEY_THEME = "theme"

        private fun createSecure(context: Context): SharedPreferences = try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "beats_secure",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // A few phones cannot use encrypted storage. The app-private file is still hidden from other apps.
            context.getSharedPreferences("beats_secure_fallback", Context.MODE_PRIVATE)
        }
    }
}
