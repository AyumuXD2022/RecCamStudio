package com.free.camrecstudio.capture

import com.pedro.encoder.input.audio.GetMicrophoneData
import com.pedro.encoder.input.sources.audio.AudioSource

/**
 * Envuelve la fuente de audio real (micrófono, audio interno, mezcla o
 * silencio) para poder PAUSARLA sin cortar la grabación.
 *
 *  - [pause]: detiene la fuente real. No llega sonido al codificador (no
 *    codifica nada) y, si es el micrófono, Android lo apaga durante la pausa.
 *  - [resume]: la vuelve a arrancar, enviando el sonido al mismo destino.
 *
 * RootEncoder entrega el destino del sonido solo al arrancar (start); aquí lo
 * guardamos para poder reanudar. Todo se llama en el hilo principal.
 */
class PausableAudioSource(private val inner: AudioSource) : AudioSource() {

    private var destination: GetMicrophoneData? = null
    private var started = false

    /** true mientras el audio está en pausa. */
    var isPaused = false
        private set

    override fun create(
        sampleRate: Int,
        isStereo: Boolean,
        echoCanceler: Boolean,
        noiseSuppressor: Boolean
    ): Boolean = inner.init(sampleRate, isStereo, echoCanceler, noiseSuppressor)

    override fun start(getMicrophoneData: GetMicrophoneData) {
        destination = getMicrophoneData
        started = true
        if (!isPaused) inner.start(getMicrophoneData)
    }

    override fun stop() {
        started = false
        isPaused = false
        if (inner.isRunning()) inner.stop()
    }

    override fun isRunning(): Boolean = started

    override fun release() = inner.release()

    fun pause() {
        if (!started || isPaused) return
        isPaused = true
        inner.stop()
    }

    fun resume() {
        if (!started || !isPaused) return
        isPaused = false
        destination?.let { inner.start(it) }
    }
}
