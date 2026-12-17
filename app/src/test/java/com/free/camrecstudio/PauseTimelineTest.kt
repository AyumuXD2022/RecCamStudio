package com.free.camrecstudio

import com.free.camrecstudio.recording.PauseTimeline
import com.free.camrecstudio.recording.PauseTimeline.Track.AUDIO
import com.free.camrecstudio.recording.PauseTimeline.Track.VIDEO
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseTimelineTest {

    private val s = 1_000_000L // un segundo en microsegundos

    @Test
    fun sinPausaTodoPasaEnOrden() {
        val t = PauseTimeline()
        assertTrue(t.accept(AUDIO, 0))
        assertTrue(t.accept(AUDIO, 1 * s))
        assertTrue(t.accept(VIDEO, 0)) // cada pista lleva su propia cuenta
        assertTrue(t.accept(VIDEO, 2 * s))
    }

    @Test
    fun trozosAtascadosTrasLaPausaSeDescartan() {
        // El caso real: se graba hasta los 10 s, se pausa 5 s y al reanudar el
        // codificador entrega un trozo atascado con hora 10,02 s (de antes de pausar).
        val t = PauseTimeline()
        assertTrue(t.accept(AUDIO, 10 * s))
        t.onPause(nowUs = 10 * s + 50_000, isRecording = true)
        t.onResume(nowUs = 15 * s + 50_000) // 5 s pausado
        assertFalse(t.accept(AUDIO, 10 * s + 20_000)) // quedaría en 5,02 s: al pasado
        assertTrue(t.accept(AUDIO, 15 * s + 60_000)) // sonido nuevo: 10,01 s, sigue
    }

    @Test
    fun variasPausasSeSuman() {
        val t = PauseTimeline()
        assertTrue(t.accept(VIDEO, 5 * s))
        t.onPause(5 * s, isRecording = true)
        t.onResume(45 * s) // 40 s pausado
        assertTrue(t.accept(VIDEO, 46 * s)) // queda en 6 s
        t.onPause(50 * s, isRecording = true)
        t.onResume(60 * s) // 10 s más
        assertFalse(t.accept(VIDEO, 50 * s)) // atascado: quedaría en 0 s
        assertTrue(t.accept(VIDEO, 61 * s)) // queda en 11 s
    }

    @Test
    fun pausaIgnoradaSiNoSeGrababa() {
        // RootEncoder ignora la pausa si aún no estaba grabando: aquí también.
        val t = PauseTimeline()
        t.onPause(1 * s, isRecording = false)
        t.onResume(9 * s)
        assertTrue(t.accept(AUDIO, 2 * s)) // no se restó nada
        assertFalse(t.accept(AUDIO, 2 * s)) // la misma hora no se repite
    }

    @Test
    fun resetEmpiezaDeCero() {
        val t = PauseTimeline()
        assertTrue(t.accept(AUDIO, 30 * s))
        t.reset()
        assertTrue(t.accept(AUDIO, 0))
    }
}
