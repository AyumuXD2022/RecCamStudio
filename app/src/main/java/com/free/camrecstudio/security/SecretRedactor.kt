package com.free.camrecstudio.security

import android.util.Log
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Oculta claves de transmisión en cualquier texto antes de mostrarlo o
 * escribirlo en Logcat.
 *
 * Hace dos cosas:
 *  1. Reemplaza cualquier clave "conocida" (las que la app cargó o usó en
 *     esta sesión, ver [register]) por "[clave oculta]".
 *  2. En cualquier URL rtmp://, rtmps://, rtsp:// o srt:// deja solo el
 *     protocolo y el servidor, y oculta la ruta (donde va la clave):
 *     "rtmps://a.rtmps.youtube.com:443/live2/abcd-1234" ->
 *     "rtmps://a.rtmps.youtube.com:443/[oculto]".
 *     Si la URL trae "usuario:contraseña@" antes del servidor, también se quita.
 *
 * Las claves registradas viven solo en memoria (nunca se escriben a disco).
 */
object SecretRedactor {

    private const val HIDDEN_KEY = "[clave oculta]"
    private const val MASK_CHAR = '•'

    private val knownSecrets = CopyOnWriteArraySet<String>()

    // protocolo :// [usuario:contraseña@, que se quita] servidor (sin "/" ni
    // espacios) y luego la ruta, que se oculta.
    private val STREAM_URL =
        Regex("""(?i)\b(rtmps?|rtsps?|srt)://(?:[^@/\s"']*@)?([^/\s?#"'@]+)[^\s"']*""")

    /** Recuerda (solo en memoria) una clave para ocultarla en logs y errores. */
    fun register(secret: String?) {
        val s = secret?.trim().orEmpty()
        if (s.length >= MIN_SECRET_LENGTH) knownSecrets.add(s)
    }

    /** Olvida una clave (p. ej. al pulsar "Borrar clave"). */
    fun unregister(secret: String?) {
        secret?.trim()?.let { knownSecrets.remove(it) }
    }

    /** Devuelve [text] sin claves ni rutas de URLs de streaming. */
    fun redact(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        var out: String = text
        for (secret in knownSecrets) {
            out = out.replace(secret, HIDDEN_KEY)
        }
        return STREAM_URL.replace(out) { m ->
            "${m.groupValues[1]}://${m.groupValues[2]}/[oculto]"
        }
    }

    /**
     * Máscara para mostrar en pantalla: solo los últimos 4 caracteres visibles.
     * "live_123456789_abcd" -> "•••••••••••••••abcd".
     */
    fun mask(secret: String): String {
        if (secret.length <= VISIBLE_TAIL) return MASK_CHAR.toString().repeat(secret.length)
        return MASK_CHAR.toString().repeat(secret.length - VISIBLE_TAIL) +
            secret.takeLast(VISIBLE_TAIL)
    }

    const val VISIBLE_TAIL = 4
    private const val MIN_SECRET_LENGTH = 4
}

/**
 * Envoltorio de [Log] que pasa SIEMPRE el mensaje (y la traza del error) por
 * [SecretRedactor]. Úsalo en lugar de Log.* en todo el código de la app.
 */
object SafeLog {
    fun e(tag: String, message: String, error: Throwable? = null) {
        Log.e(tag, build(message, error))
    }

    fun w(tag: String, message: String, error: Throwable? = null) {
        Log.w(tag, build(message, error))
    }

    fun i(tag: String, message: String) {
        Log.i(tag, SecretRedactor.redact(message))
    }

    private fun build(message: String, error: Throwable?): String {
        val trace = error?.let { "\n" + Log.getStackTraceString(it) }.orEmpty()
        return SecretRedactor.redact(message + trace)
    }
}
