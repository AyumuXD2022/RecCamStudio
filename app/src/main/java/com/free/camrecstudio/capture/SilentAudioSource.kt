package com.free.camrecstudio.capture

import com.pedro.common.TimeUtils
import com.pedro.encoder.Frame
import com.pedro.encoder.input.audio.GetMicrophoneData
import com.pedro.encoder.input.sources.audio.AudioSource

/**
 * Fuente de audio que solo produce SILENCIO (ceros), para grabar o transmitir
 * "sin audio".
 *
 * ¿Por qué no usar NoAudioSource de RootEncoder? RootEncoder siempre arranca el
 * codificador de audio, así que hay que prepararlo. Con NoAudioSource el
 * codificador queda preparado pero nunca recibe sonido, y la pista de audio
 * queda vacía. Con silencio real:
 *  - el MP4 y la transmisión llevan una pista de audio válida (muda), y
 *  - las plataformas (YouTube, Twitch, Facebook...) reciben el audio que esperan.
 *
 * No usa el micrófono: no necesita el permiso RECORD_AUDIO.
 *
 * Envía trozos de silencio al ritmo real del audio (como lo haría un
 * micrófono), con la hora en microsegundos, igual que MicrophoneManager.
 */
class SilentAudioSource : AudioSource() {

    @Volatile
    private var running = false
    private var thread: Thread? = null

    override fun create(
        sampleRate: Int,
        isStereo: Boolean,
        echoCanceler: Boolean,
        noiseSuppressor: Boolean
    ): Boolean = sampleRate > 0

    override fun start(getMicrophoneData: GetMicrophoneData) {
        if (running) return
        running = true

        val channels = if (isStereo) 2 else 1
        val bytesPerSecond = sampleRate.toLong() * channels * BYTES_PER_SAMPLE
        // Cuánto dura cada trozo de silencio (unos 11 ms a 44,1 kHz estéreo).
        val chunkNs = CHUNK_BYTES * 1_000_000_000L / bytesPerSecond
        // Siempre ceros y nunca se modifica: se puede reutilizar en cada trozo.
        val silence = ByteArray(CHUNK_BYTES)

        thread = Thread({
            var next = System.nanoTime()
            while (running) {
                getMicrophoneData.inputPCMData(
                    Frame(silence, 0, silence.size, TimeUtils.getCurrentTimeMicro())
                )
                // Ritmo fijo: sumamos la duración del trozo para no ir adelantándose
                // ni atrasándose con el tiempo.
                next += chunkNs
                val waitNs = next - System.nanoTime()
                if (waitNs > 0) {
                    try {
                        Thread.sleep(waitNs / 1_000_000, (waitNs % 1_000_000).toInt())
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }, "SilentAudioSource").also { it.start() }
    }

    override fun stop() {
        running = false
        thread?.let {
            it.interrupt()
            try {
                it.join(JOIN_TIMEOUT_MS)
            } catch (_: InterruptedException) {
            }
        }
        thread = null
    }

    override fun isRunning(): Boolean = running

    override fun release() = stop()

    private companion object {
        const val BYTES_PER_SAMPLE = 2 // PCM de 16 bits
        const val CHUNK_BYTES = 2048 // múltiplo de 4 (estéreo de 16 bits)
        const val JOIN_TIMEOUT_MS = 500L
    }
}
