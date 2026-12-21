package com.free.camrecstudio.streaming

/** Ayuda a entender los errores de conexión que manda RootEncoder. */
object ConnectionErrors {

    /**
     * true si el servidor parece haber RECHAZADO la clave (o la URL del servidor).
     *
     * Cuando YouTube, Twitch, etc. reciben una clave que no aceptan, no explican
     * nada: simplemente cuelgan justo después de recibirla. RootEncoder lo avisa
     * como "Error configure stream, End of stream" (falló al preparar la conexión
     * porque el servidor cerró).
     *
     * Solo cuenta si NUNCA estuvimos en vivo en esta sesión: si ya transmitimos,
     * la clave funcionaba y el corte es de la red (ahí sí conviene reintentar).
     */
    fun looksLikeKeyRejected(reason: String, everConnected: Boolean): Boolean {
        if (everConnected) return false
        return reason.startsWith("Error configure stream", ignoreCase = true) &&
            reason.contains("End of stream", ignoreCase = true)
    }
}
