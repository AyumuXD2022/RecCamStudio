package com.free.camrecstudio.capture

import android.content.Context

/**
 * Ajustes de vídeo y funciones, guardados SOLO en este teléfono.
 * Los leen la grabación y la transmisión al iniciar.
 */
class CaptureSettings(context: Context) {

    private val prefs = context.getSharedPreferences("capture_settings", Context.MODE_PRIVATE)

    /** Lado corto de la resolución: 720 (720p) o 1080 (1080p). */
    var resolution: Int
        get() = prefs.getInt(KEY_RESOLUTION, 720)
        set(value) = prefs.edit().putInt(KEY_RESOLUTION, value).apply()

    /** Cuadros por segundo: 30 o 60. */
    var fps: Int
        get() = prefs.getInt(KEY_FPS, 30)
        set(value) = prefs.edit().putInt(KEY_FPS, value).apply()

    /** Bitrate de vídeo en kbps. */
    var videoBitrateKbps: Int
        get() = prefs.getInt(KEY_BITRATE, 4000)
        set(value) = prefs.edit().putInt(KEY_BITRATE, value).apply()

    /** Mostrar la burbuja flotante al grabar/transmitir. */
    var bubbleEnabled: Boolean
        get() = prefs.getBoolean(KEY_BUBBLE, false)
        set(value) = prefs.edit().putBoolean(KEY_BUBBLE, value).apply()

    /** Superponer la cámara frontal (facecam) en una esquina. */
    var facecamEnabled: Boolean
        get() = prefs.getBoolean(KEY_FACECAM, false)
        set(value) = prefs.edit().putBoolean(KEY_FACECAM, value).apply()

    /**
     * Bitrate adaptativo: al transmitir, baja la calidad si la red empeora
     * y la vuelve a subir cuando mejora. Activado por defecto.
     */
    var adaptiveBitrate: Boolean
        get() = prefs.getBoolean(KEY_ADAPTIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_ADAPTIVE, value).apply()

    /** Forma del vídeo: automática (como esté el teléfono al empezar), vertical u horizontal. */
    var orientation: VideoOrientation
        get() = runCatching {
            VideoOrientation.valueOf(prefs.getString(KEY_ORIENTATION, null)!!)
        }.getOrDefault(VideoOrientation.AUTO)
        set(value) = prefs.edit().putString(KEY_ORIENTATION, value.name).apply()

    val videoBitrateBps: Int get() = videoBitrateKbps * 1000

    companion object {
        val RESOLUTIONS = listOf(720, 1080)
        val FPS_OPTIONS = listOf(30, 60)
        val BITRATE_OPTIONS = listOf(2000, 4000, 6000, 8000) // kbps

        private const val KEY_RESOLUTION = "resolution"
        private const val KEY_FPS = "fps"
        private const val KEY_BITRATE = "bitrate"
        private const val KEY_BUBBLE = "bubble_enabled"
        private const val KEY_FACECAM = "facecam_enabled"
        private const val KEY_ADAPTIVE = "adaptive_bitrate"
        private const val KEY_ORIENTATION = "orientation"
    }
}