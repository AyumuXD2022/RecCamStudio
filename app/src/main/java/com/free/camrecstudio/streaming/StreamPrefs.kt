package com.free.camrecstudio.streaming

import android.content.Context

/**
 * Configuración de transmisión que NO es secreta (plataforma elegida,
 * servidores editados, si grabar también). Se guarda SOLO en este teléfono.
 *
 * Las claves de transmisión NO van aquí: van cifradas en [StreamKeyStore].
 * Este archivo también se excluye de los respaldos, por si el usuario pega
 * una URL que ya incluye la clave en el servidor personalizado.
 */
class StreamPrefs(context: Context) {

    private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    var platform: Platform
        get() = runCatching {
            Platform.valueOf(prefs.getString(KEY_PLATFORM, Platform.YOUTUBE.name)!!)
        }.getOrDefault(Platform.YOUTUBE)
        set(value) = prefs.edit().putString(KEY_PLATFORM, value.name).apply()

    /**
     * Plataformas elegidas la última vez (1 o 2, en el orden en que se marcaron).
     * Versiones anteriores solo guardaban una: entonces se usa [platform].
     */
    var platforms: List<Platform>
        get() {
            val saved = prefs.getString(KEY_PLATFORMS, null) ?: return listOf(platform)
            return saved.split(',')
                .mapNotNull { runCatching { Platform.valueOf(it) }.getOrNull() }
                .distinct()
                .take(Destinations.MAX_DESTINATIONS)
        }
        set(value) {
            prefs.edit().putString(KEY_PLATFORMS, value.joinToString(",") { it.name }).apply()
        }

    /** Servidor guardado para una plataforma editable (Kick o Personalizado). */
    fun server(platform: Platform): String {
        if (!platform.serverEditable) return platform.defaultServer
        // "custom_server" es la clave antigua: se mantiene para Personalizado.
        val key = if (platform == Platform.CUSTOM) KEY_CUSTOM_SERVER else "server_${platform.name}"
        return prefs.getString(key, null) ?: platform.defaultServer
    }

    fun setServer(platform: Platform, server: String) {
        if (!platform.serverEditable) return
        val key = if (platform == Platform.CUSTOM) KEY_CUSTOM_SERVER else "server_${platform.name}"
        prefs.edit().putString(key, server.trim()).apply()
    }

    var rememberKey: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER, false)
        set(value) = prefs.edit().putBoolean(KEY_REMEMBER, value).apply()

    /** "Grabar también en el teléfono" al transmitir. */
    var alsoRecord: Boolean
        get() = prefs.getBoolean(KEY_ALSO_RECORD, false)
        set(value) = prefs.edit().putBoolean(KEY_ALSO_RECORD, value).apply()

    /**
     * Versiones anteriores guardaban la clave EN TEXTO PLANO aquí.
     * Devuelve esa clave (si existe) SIN borrarla: se borra con
     * [clearLegacyPlainKey] solo después de guardarla cifrada, para no perderla
     * si el cifrado falla.
     */
    fun legacyPlainKey(): String? =
        prefs.getString(KEY_LEGACY_STREAM_KEY, null)?.takeIf { it.isNotBlank() }

    /** Borra la clave antigua en texto plano (si existe). */
    fun clearLegacyPlainKey() {
        if (prefs.contains(KEY_LEGACY_STREAM_KEY)) {
            prefs.edit().remove(KEY_LEGACY_STREAM_KEY).commit()
        }
    }

    companion object {
        const val FILE_NAME = "stream_prefs"
        private const val KEY_PLATFORM = "platform"
        private const val KEY_PLATFORMS = "platforms"
        private const val KEY_CUSTOM_SERVER = "custom_server"
        private const val KEY_REMEMBER = "remember_key"
        private const val KEY_ALSO_RECORD = "also_record"
        private const val KEY_LEGACY_STREAM_KEY = "stream_key"
    }
}
