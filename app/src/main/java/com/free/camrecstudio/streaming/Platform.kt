package com.free.camrecstudio.streaming

import androidx.annotation.StringRes
import com.free.camrecstudio.R

/**
 * Plataformas de transmisión con su servidor RTMP/RTMPS prellenado.
 * La URL final es: servidor + "/" + clave de transmisión.
 * "Personalizado" deja que el usuario escriba su propio servidor.
 *
 * El nombre visible (labelRes) es un recurso de texto para que se traduzca (ES/EN).
 */
enum class Platform(@StringRes val labelRes: Int, val defaultServer: String) {
    YOUTUBE(R.string.platform_youtube, "rtmp://a.rtmp.youtube.com/live2"),
    TWITCH(R.string.platform_twitch, "rtmp://live.twitch.tv/app"),
    FACEBOOK(R.string.platform_facebook, "rtmps://live-api-s.facebook.com:443/rtmp/"),
    CUSTOM(R.string.platform_custom, "");

    companion object {
        /** Une el servidor con la clave, cuidando la barra "/" intermedia. */
        fun buildEndpoint(server: String, key: String): String {
            val s = server.trim()
            val k = key.trim()
            return if (s.endsWith("/")) s + k else "$s/$k"
        }
    }
}