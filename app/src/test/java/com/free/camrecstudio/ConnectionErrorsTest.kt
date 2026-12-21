package com.free.camrecstudio

import com.free.camrecstudio.streaming.ConnectionErrors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionErrorsTest {

    @Test
    fun servidorCuelgaAlRecibirLaClave_esClaveRechazada() {
        // Lo que mandó RootEncoder cuando YouTube rechazó la clave en la prueba real.
        assertTrue(
            ConnectionErrors.looksLikeKeyRejected(
                "Error configure stream, End of stream", everConnected = false
            )
        )
    }

    @Test
    fun siYaEstuvimosEnVivo_noEsClaveRechazada() {
        // La clave funcionaba: el corte es de la red y hay que reintentar.
        assertFalse(
            ConnectionErrors.looksLikeKeyRejected(
                "Error configure stream, End of stream", everConnected = true
            )
        )
    }

    @Test
    fun problemasDeRed_noSonClaveRechazada() {
        assertFalse(
            ConnectionErrors.looksLikeKeyRejected(
                "Error configure stream, timeout", everConnected = false
            )
        )
        assertFalse(
            ConnectionErrors.looksLikeKeyRejected(
                "Error configure stream, Unable to resolve host", everConnected = false
            )
        )
        assertFalse(
            ConnectionErrors.looksLikeKeyRejected(
                "Error send packet, End of stream", everConnected = false
            )
        )
    }
}
