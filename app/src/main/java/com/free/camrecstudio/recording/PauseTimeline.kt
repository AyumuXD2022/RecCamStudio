package com.free.camrecstudio.recording

/**
 * Lleva la cuenta del tiempo pausado de una grabación y decide qué trozos
 * (de audio o vídeo) se pueden escribir en el MP4.
 *
 * El problema que evita: al pausar, el codificador de audio se queda con unos
 * pocos trozos "atascados" dentro y los entrega al reanudar, con la hora de
 * ANTES de la pausa. RootEncoder les resta todo el tiempo pausado y quedan en
 * el pasado (antes del último trozo escrito). Android no admite eso: descarta
 * TODA la pista de audio del MP4.
 *
 * Solución: calcular la misma hora final que usará RootEncoder
 * (hora del trozo − tiempo pausado) y dejar pasar solo trozos que vayan
 * hacia adelante, por separado para cada pista. Se pierden unos milisegundos
 * de justo antes de la pausa, nada más.
 *
 * Lógica pura (sin Android) para poder probarla. Los tiempos van en microsegundos.
 */
class PauseTimeline {

    @Volatile private var pausedAtUs: Long? = null
    @Volatile private var pausedTotalUs = 0L
    @Volatile private var lastVideoUs = Long.MIN_VALUE
    @Volatile private var lastAudioUs = Long.MIN_VALUE

    enum class Track { VIDEO, AUDIO }

    /** Empieza una grabación nueva. */
    fun reset() {
        pausedAtUs = null
        pausedTotalUs = 0L
        lastVideoUs = Long.MIN_VALUE
        lastAudioUs = Long.MIN_VALUE
    }

    /**
     * La grabación se pausa en [nowUs]. [isRecording]: si el grabador estaba
     * grabando de verdad (si no, RootEncoder ignora la pausa y aquí también).
     */
    fun onPause(nowUs: Long, isRecording: Boolean) {
        if (isRecording && pausedAtUs == null) pausedAtUs = nowUs
    }

    /** La grabación se reanuda en [nowUs]: suma el tramo pausado. */
    fun onResume(nowUs: Long) {
        val since = pausedAtUs ?: return
        pausedTotalUs += (nowUs - since).coerceAtLeast(0L)
        pausedAtUs = null
    }

    /**
     * true si el trozo con hora [ptsUs] puede escribirse: su hora final
     * (sin el tiempo pausado) va después del último trozo de la misma pista.
     */
    fun accept(track: Track, ptsUs: Long): Boolean {
        val finalUs = ptsUs - pausedTotalUs
        return when (track) {
            Track.VIDEO -> if (finalUs > lastVideoUs) { lastVideoUs = finalUs; true } else false
            Track.AUDIO -> if (finalUs > lastAudioUs) { lastAudioUs = finalUs; true } else false
        }
    }
}
