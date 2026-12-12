package com.free.camrecstudio.streaming

import android.content.Context

/**
 * Guarda la configuración de transmisión SOLO en este teléfono
 * (nada se envía a ningún servidor). La clave se guarda únicamente
 * si el usuario marca "Recordar clave".
 */
class StreamPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("stream_prefs", Context.MODE_PRIVATE)

    var platform: Platform
        get() = runCatching {
            Platform.valueOf(prefs.getString(KEY_PLATFORM, Platform.YOUTUBE.name)!!)
        }.getOrDefault(Platform.YOUTUBE)
        set(value) = prefs.edit().putString(KEY_PLATFORM, value.name).apply()

    var customServer: String
        get() = prefs.getString(KEY_CUSTOM_SERVER, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_SERVER, value).apply()

    var rememberKey: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER, false)
        set(value) = prefs.edit().putBoolean(KEY_REMEMBER, value).apply()

    /** La clave solo existe en disco si "recordar" está activo. */
    var streamKey: String
        get() = if (rememberKey) prefs.getString(KEY_STREAM_KEY, "") ?: "" else ""
        set(value) {
            if (rememberKey) {
                prefs.edit().putString(KEY_STREAM_KEY, value).apply()
            } else {
                prefs.edit().remove(KEY_STREAM_KEY).apply()
            }
        }

    companion object {
        private const val KEY_PLATFORM = "platform"
        private const val KEY_CUSTOM_SERVER = "custom_server"
        private const val KEY_REMEMBER = "remember_key"
        private const val KEY_STREAM_KEY = "stream_key"
    }
}