package com.karan.jarvismobile

import android.content.Context

object PrefsManager {
    private const val PREF_NAME = "jarvis_mobile_prefs"
    private const val KEY_PROVIDER = "provider"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_LOCAL_URL = "local_url"

    const val PROVIDER_GROQ = "groq"
    const val PROVIDER_GEMINI = "gemini"
    const val PROVIDER_LOCAL = "local"

    fun saveConfig(context: Context, provider: String, apiKey: String, localUrl: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_PROVIDER, provider)
            .putString(KEY_API_KEY, apiKey.trim())
            .putString(
                KEY_LOCAL_URL,
                localUrl.trim().ifEmpty { "http://127.0.0.1:8080/v1/chat/completions" }
            )
            .apply()
    }

    fun getProvider(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PROVIDER, PROVIDER_GROQ) ?: PROVIDER_GROQ
    }

    fun getApiKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_API_KEY, "") ?: ""
    }

    fun getLocalUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LOCAL_URL, "http://127.0.0.1:8080/v1/chat/completions")
            ?: "http://127.0.0.1:8080/v1/chat/completions"
    }
}
