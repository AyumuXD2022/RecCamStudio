package com.free.camrecstudio.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.free.camrecstudio.capture.ElapsedClock
import kotlinx.coroutines.delay

/**
 * Texto "mm:ss" calculado a partir del reloj del servicio.
 * La pantalla solo se refresca; no cuenta por su cuenta, así que no se reinicia
 * al salir y volver a la app.
 */
@Composable
fun rememberElapsedText(clock: ElapsedClock?): String {
    var now by remember { mutableLongStateOf(ElapsedClock.now()) }
    LaunchedEffect(clock) {
        now = ElapsedClock.now()
        // Sin reloj (no se graba) o en pausa, el tiempo no cambia: no hace falta
        // refrescar. Cuando el servicio empieza o reanuda, "clock" cambia y este
        // bloque vuelve a arrancar.
        if (clock == null || clock.pausedAtMs != null) return@LaunchedEffect
        while (true) {
            now = ElapsedClock.now()
            delay(250)
        }
    }
    return ElapsedClock.format(clock?.elapsedMs(now) ?: 0L)
}
