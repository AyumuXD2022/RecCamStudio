package com.free.camrecstudio

import com.free.camrecstudio.capture.ElapsedClock
import org.junit.Assert.assertEquals
import org.junit.Test

class ElapsedClockTest {

    @Test
    fun cuentaDesdeElInicio() {
        val clock = ElapsedClock(startedAtMs = 1_000)
        assertEquals(5_000, clock.elapsedMs(nowMs = 6_000))
    }

    @Test
    fun laPausaNoCuenta() {
        // Empieza en 0, pausa a los 10 s, reanuda a los 40 s y miramos a los 50 s.
        val clock = ElapsedClock(startedAtMs = 0)
            .paused(nowMs = 10_000)
        assertEquals(10_000, clock.elapsedMs(nowMs = 30_000)) // en pausa: no avanza
        val resumed = clock.resumed(nowMs = 40_000)
        assertEquals(20_000, resumed.elapsedMs(nowMs = 50_000)) // 10 s + 10 s
    }

    @Test
    fun pausarDosVecesNoCambiaNada() {
        val once = ElapsedClock(startedAtMs = 0).paused(nowMs = 5_000)
        assertEquals(once, once.paused(nowMs = 9_000))
        val running = ElapsedClock(startedAtMs = 0)
        assertEquals(running, running.resumed(nowMs = 9_000))
    }

    @Test
    fun formato() {
        assertEquals("00:00", ElapsedClock.format(0))
        assertEquals("05:07", ElapsedClock.format(307_000))
        assertEquals("59:59", ElapsedClock.format(3_599_000))
        assertEquals("1:05:30", ElapsedClock.format(3_930_000))
    }
}
