package com.free.camrecstudio.capture

import android.os.SystemClock

/**
 * Reloj de una sesión (grabación o transmisión) que vive en el servicio, no en la pantalla.
 *
 * Guarda cuándo empezó y cuánto tiempo estuvo en pausa. Así cualquier pantalla puede
 * calcular el tiempo real aunque se cierre y se vuelva a abrir la app.
 *
 * Usa [SystemClock.elapsedRealtime]: no cambia si el usuario cambia la hora del teléfono.
 */
data class ElapsedClock(
    val startedAtMs: Long,
    /** Momento en que se pausó, o null si está corriendo. */
    val pausedAtMs: Long? = null,
    /** Suma de las pausas ya terminadas. */
    val pausedTotalMs: Long = 0L
) {
    /** Tiempo transcurrido sin contar las pausas. */
    fun elapsedMs(nowMs: Long = now()): Long =
        ((pausedAtMs ?: nowMs) - startedAtMs - pausedTotalMs).coerceAtLeast(0L)

    fun paused(nowMs: Long = now()): ElapsedClock =
        if (pausedAtMs != null) this else copy(pausedAtMs = nowMs)

    fun resumed(nowMs: Long = now()): ElapsedClock {
        val since = pausedAtMs ?: return this
        return copy(pausedAtMs = null, pausedTotalMs = pausedTotalMs + (nowMs - since))
    }

    companion object {
        fun now(): Long = SystemClock.elapsedRealtime()

        fun startedNow(): ElapsedClock = ElapsedClock(startedAtMs = now())

        /** "05:07" o, pasada una hora, "1:05:07". */
        fun format(ms: Long): String {
            val total = ms / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }
    }
}
