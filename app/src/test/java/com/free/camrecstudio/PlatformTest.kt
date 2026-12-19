package com.free.camrecstudio

import com.free.camrecstudio.streaming.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformTest {

    @Test
    fun uneServidorYClaveConUnaSolaBarra() {
        assertEquals("rtmp://srv/app/KEY", Platform.buildEndpoint("rtmp://srv/app", "KEY"))
        assertEquals("rtmp://srv/app/KEY", Platform.buildEndpoint("rtmp://srv/app/", "KEY"))
        assertEquals("rtmp://srv/app/KEY", Platform.buildEndpoint("  rtmp://srv/app ", " KEY "))
    }

    @Test
    fun detectaServidoresSinCifrar() {
        assertTrue(Platform.isUnencrypted("rtmp://live.twitch.tv/app"))
        assertTrue(Platform.isUnencrypted(" RTMP://x/app"))
        assertFalse(Platform.isUnencrypted("rtmps://a.rtmps.youtube.com:443/live2"))
    }

    @Test
    fun todosLosServidoresPorDefectoVanCifrados() {
        // Ninguna plataforma debe enviar la clave sin cifrar por defecto.
        Platform.entries.filter { it.defaultServer.isNotEmpty() }.forEach {
            assertTrue("${it.name} usa ${it.defaultServer}", it.defaultServer.startsWith("rtmps://"))
        }
    }
}
