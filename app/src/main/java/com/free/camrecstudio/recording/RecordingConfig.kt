package com.free.camrecstudio.recording

import kotlin.math.roundToInt

/**
 * Constantes de audio y ayuda para calcular el tamaño del vídeo.
 * Los valores de vídeo (resolución, FPS, bitrate) ahora vienen de
 * [com.free.camrecstudio.capture.CaptureSettings].
 */
object RecordingConfig {
    const val AUDIO_BITRATE = 128_000   // 128 kbps para audio
    const val AUDIO_SAMPLE_RATE = 44_100

    /**
     * Escala el tamaño de la pantalla al lado corto objetivo (p. ej. 720 o 1080)
     * manteniendo la proporción, para no deformar el vídeo. Si la pantalla ya es
     * más pequeña, la deja igual. Devuelve anchos/altos pares.
     */
    fun scaleToTarget(width: Int, height: Int, targetShortSide: Int): Pair<Int, Int> {
        val shortSide = minOf(width, height)
        if (shortSide <= targetShortSide) {
            return makeEven(width) to makeEven(height)
        }
        val scale = targetShortSide.toDouble() / shortSide
        val w = (width * scale).roundToInt()
        val h = (height * scale).roundToInt()
        return makeEven(w) to makeEven(h)
    }

    private fun makeEven(value: Int): Int = if (value % 2 == 0) value else value - 1
}