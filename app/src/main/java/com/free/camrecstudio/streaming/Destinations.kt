package com.free.camrecstudio.streaming

/**
 * Transmitir a varias plataformas a la vez (multistreaming).
 *
 * El vídeo se codifica UNA sola vez y se envía a cada destino por su propia
 * conexión. El teléfono no trabaja el doble, pero sí sube el doble de datos:
 * por eso el máximo es [MAX_DESTINATIONS].
 */
object Destinations {

    /** Plataformas a la vez como máximo (cada una suma internet de subida). */
    const val MAX_DESTINATIONS = 2

    /** Resultado de tocar una plataforma en la pantalla Transmitir. */
    sealed interface Toggle {
        /** La selección cambió: esta es la nueva lista. */
        data class Changed(val selected: List<Platform>) : Toggle

        /** Ya hay [MAX_DESTINATIONS] elegidas: hay que avisar al usuario. */
        data object LimitReached : Toggle
    }

    /**
     * Marca o desmarca [platform]. Respeta el orden en que se eligieron
     * y nunca deja pasar de [MAX_DESTINATIONS].
     */
    fun toggle(selected: List<Platform>, platform: Platform): Toggle = when {
        platform in selected -> Toggle.Changed(selected - platform)
        selected.size >= MAX_DESTINATIONS -> Toggle.LimitReached
        else -> Toggle.Changed(selected + platform)
    }

    /**
     * Estado general a partir del de cada destino:
     *  - EN VIVO si al menos uno lo está (la transmisión sigue en algún sitio),
     *  - CONECTANDO si ninguno está en vivo pero alguno lo intenta,
     *  - CAÍDA solo si se cayeron todos.
     */
    fun overall(states: List<StreamState>): StreamState = when {
        states.isEmpty() -> StreamState.IDLE
        StreamState.LIVE in states -> StreamState.LIVE
        StreamState.CONNECTING in states -> StreamState.CONNECTING
        states.all { it == StreamState.FAILED } -> StreamState.FAILED
        else -> StreamState.STOPPED
    }

    /**
     * Bitrate que debe usar el codificador: el MENOR de lo que pide cada
     * destino en vivo. Con una sola codificación, si no bajáramos al del más
     * lento, ese destino se atrasaría hasta cortarse.
     * Sin destinos en vivo, el máximo (la grabación vuelve a calidad completa).
     */
    fun encoderBitrate(wanted: List<Int>, max: Int): Int =
        (wanted.filter { it > 0 }.minOrNull() ?: max).coerceAtMost(max)
}

/**
 * Un destino ya listo para conectar. [endpoint] lleva la clave dentro:
 * solo vive en memoria y [toString] no la muestra.
 */
data class StreamTarget(val platform: Platform, val endpoint: String) {
    override fun toString() = "StreamTarget(platform=$platform)"
}

/** Cómo va cada destino, para la pantalla En vivo. [error] ya viene sin claves. */
data class DestinationStatus(
    val platform: Platform,
    val state: StreamState,
    val kbps: Int = 0,
    val error: String? = null
)

/**
 * Aviso de un solo uso para la interfaz: un destino falló (o falló todo al arrancar).
 * [reason] ya viene sin claves (SecretRedactor). [platform] es null si falló todo
 * antes de saber qué destino. [othersContinue]: otra plataforma sigue en vivo.
 */
data class StreamProblem(
    val platform: Platform?,
    val keyRejected: Boolean,
    val reason: String,
    val othersContinue: Boolean = false
)
