package com.free.camrecstudio

import com.free.camrecstudio.streaming.Destinations
import com.free.camrecstudio.streaming.Destinations.Toggle
import com.free.camrecstudio.streaming.Platform
import com.free.camrecstudio.streaming.StreamState
import com.free.camrecstudio.streaming.StreamTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DestinationsTest {

    @Test
    fun marcaHastaDosPlataformasEnOrden() {
        var sel = emptyList<Platform>()
        sel = (Destinations.toggle(sel, Platform.YOUTUBE) as Toggle.Changed).selected
        sel = (Destinations.toggle(sel, Platform.TWITCH) as Toggle.Changed).selected
        assertEquals(listOf(Platform.YOUTUBE, Platform.TWITCH), sel)
    }

    @Test
    fun laTerceraPlataformaAvisaDelLimite() {
        val sel = listOf(Platform.YOUTUBE, Platform.TWITCH)
        assertEquals(Toggle.LimitReached, Destinations.toggle(sel, Platform.KICK))
    }

    @Test
    fun desmarcarSiempreSePuede() {
        val sel = listOf(Platform.YOUTUBE, Platform.TWITCH)
        assertEquals(
            Toggle.Changed(listOf(Platform.TWITCH)),
            Destinations.toggle(sel, Platform.YOUTUBE)
        )
    }

    @Test
    fun estadoGeneral() {
        val live = StreamState.LIVE
        val conn = StreamState.CONNECTING
        val fail = StreamState.FAILED
        assertEquals(live, Destinations.overall(listOf(live, fail)))
        assertEquals(conn, Destinations.overall(listOf(conn, fail)))
        assertEquals(live, Destinations.overall(listOf(conn, live)))
        // Solo "caída" cuando se cayeron todos.
        assertEquals(fail, Destinations.overall(listOf(fail, fail)))
        assertEquals(StreamState.IDLE, Destinations.overall(emptyList()))
    }

    @Test
    fun elCodificadorUsaElBitrateDelDestinoMasLento() {
        assertEquals(1_500_000, Destinations.encoderBitrate(listOf(4_000_000, 1_500_000), 4_000_000))
        // Sin destinos en vivo: calidad completa.
        assertEquals(4_000_000, Destinations.encoderBitrate(emptyList(), 4_000_000))
        // Nunca por encima del máximo.
        assertEquals(4_000_000, Destinations.encoderBitrate(listOf(9_000_000), 4_000_000))
    }

    @Test
    fun elDestinoNoMuestraLaClaveAlImprimirse() {
        val t = StreamTarget(Platform.TWITCH, "rtmps://srv/app/live_SECRETO")
        assertFalse(t.toString().contains("SECRETO"))
    }
}
