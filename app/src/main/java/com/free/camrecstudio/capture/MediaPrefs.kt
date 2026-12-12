package com.free.camrecstudio.capture

import android.content.Context

/**
 * Opciones de captura guardadas SOLO en este teléfono.
 * Las comparten la grabación y la transmisión.
 */
class MediaPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("media_prefs", Context.MODE_PRIVATE)

    /** Grabar el micrófono (voz del usuario). */
    var micEnabled: Boolean
        get() = prefs.getBoolean(KEY_MIC, true)
        set(value) = prefs.edit().putBoolean(KEY_MIC, value).apply()

    /** Capturar el audio interno del teléfono (sonido de apps/juegos). Android 10+. */
    var internalAudioEnabled: Boolean
        get() = prefs.getBoolean(KEY_INTERNAL, false)
        set(value) = prefs.edit().putBoolean(KEY_INTERNAL, value).apply()

    companion object {
        private const val KEY_MIC = "mic_enabled"
        private const val KEY_INTERNAL = "internal_audio_enabled"
    }
}