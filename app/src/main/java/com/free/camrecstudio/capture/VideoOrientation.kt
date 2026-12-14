package com.free.camrecstudio.capture

import androidx.annotation.StringRes
import com.free.camrecstudio.R

/**
 * Forma del vídeo grabado/transmitido.
 *
 *  - AUTO: según cómo esté el teléfono al EMPEZAR (el tamaño del codificador no
 *    puede cambiar a mitad de una grabación).
 *  - PORTRAIT: vídeo alto (Shorts, TikTok, Reels).
 *  - LANDSCAPE: vídeo ancho (YouTube, Twitch, juegos).
 *
 * Si el contenido no coincide con la forma elegida, Android no lo deforma:
 * lo encaja con franjas negras.
 */
enum class VideoOrientation(@param:StringRes val labelRes: Int) {
    AUTO(R.string.orientation_auto),
    PORTRAIT(R.string.orientation_portrait),
    LANDSCAPE(R.string.orientation_landscape);

    /**
     * Ajusta el tamaño de la pantalla (ancho, alto) a esta orientación,
     * conservando la proporción de la pantalla: solo intercambia los lados.
     */
    fun apply(width: Int, height: Int): Pair<Int, Int> {
        val long = maxOf(width, height)
        val short = minOf(width, height)
        return when (this) {
            AUTO -> width to height
            PORTRAIT -> short to long
            LANDSCAPE -> long to short
        }
    }
}
