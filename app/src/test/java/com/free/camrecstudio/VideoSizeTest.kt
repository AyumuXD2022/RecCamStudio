package com.free.camrecstudio

import com.free.camrecstudio.capture.DeviceHealth
import com.free.camrecstudio.capture.HeatLevel
import com.free.camrecstudio.capture.VideoOrientation
import com.free.camrecstudio.recording.RecordingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSizeTest {

    @Test
    fun escalaAlLadoCortoYDejaTamanosPares() {
        assertEquals(720 to 1600, RecordingConfig.scaleToTarget(1080, 2400, 720))
        // Pantalla más pequeña que el objetivo: no se agranda, solo se hace par.
        assertEquals(480 to 852, RecordingConfig.scaleToTarget(481, 853, 720))
    }

    @Test
    fun orientacionSoloIntercambiaLados() {
        assertEquals(1080 to 2400, VideoOrientation.AUTO.apply(1080, 2400))
        assertEquals(2400 to 1080, VideoOrientation.LANDSCAPE.apply(1080, 2400))
        assertEquals(1080 to 2400, VideoOrientation.PORTRAIT.apply(2400, 1080))
    }

    @Test
    fun avisosDeBateria() {
        val low = DeviceHealth(batteryPercent = 10, charging = false, heat = HeatLevel.NORMAL)
        assertTrue(low.lowBattery)
        assertFalse(low.criticalBattery)
        assertTrue(DeviceHealth(3, charging = false, heat = HeatLevel.NORMAL).criticalBattery)
        // Con el cargador puesto no hay aviso.
        assertFalse(DeviceHealth(3, charging = true, heat = HeatLevel.NORMAL).lowBattery)
    }
}
