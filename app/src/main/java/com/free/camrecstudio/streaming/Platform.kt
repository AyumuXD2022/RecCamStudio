package com.free.camrecstudio.streaming

import androidx.annotation.StringRes
import com.free.camrecstudio.R

/**
 * Plataformas de transmisión con su servidor prellenado.
 * La URL final es: servidor + "/" + clave de transmisión.
 *
 * Usamos RTMPS (cifrado con TLS) siempre que la plataforma lo admite, para que
 * la clave no viaje en texto plano por la red.
 *
 * @param serverEditable el usuario puede cambiar el servidor (Kick da uno
 *   distinto según la cuenta; "Personalizado" no tiene ninguno).
 */
enum class Platform(
    @param:StringRes val labelRes: Int,
    val defaultServer: String,
    val serverEditable: Boolean = false
) {
    YOUTUBE(R.string.platform_youtube, "rtmps://a.rtmps.youtube.com:443/live2"),

    // Servidor global de Twitch con RTMPS (url_template_secure en https://ingest.twitch.tv/ingests).
    TWITCH(R.string.platform_twitch, "rtmps://ingest.global-contribute.live-video.net:443/app"),
    FACEBOOK(R.string.platform_facebook, "rtmps://live-api-s.facebook.com:443/rtmp/"),

    // El servidor de Kick puede variar por cuenta: se prellena y se deja editar.
    KICK(
        R.string.platform_kick,
        "rtmps://fa723fc1b171.global-contribute.live-video.net:443/app",
        serverEditable = true
    ),
    CUSTOM(R.string.platform_custom, "", serverEditable = true);

    companion object {
        /** Une el servidor con la clave, cuidando la barra "/" intermedia. */
        fun buildEndpoint(server: String, key: String): String {
            val s = server.trim()
            val k = key.trim()
            return if (s.endsWith("/")) s + k else "$s/$k"
        }

        /** true si el servidor usa una conexión sin cifrar (rtmp:// en vez de rtmps://). */
        fun isUnencrypted(server: String): Boolean =
            server.trim().startsWith("rtmp://", ignoreCase = true)
    }
}
