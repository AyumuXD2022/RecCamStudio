package com.free.camrecstudio

import com.free.camrecstudio.security.SecretRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SecretRedactorTest {

    @Test
    fun ocultaLaRutaDeUnaUrlDeStreaming() {
        assertEquals(
            "error en rtmps://a.rtmps.youtube.com:443/[oculto] al conectar",
            SecretRedactor.redact("error en rtmps://a.rtmps.youtube.com:443/live2/abcd-1234 al conectar")
        )
    }

    @Test
    fun ocultaUnaClaveRegistrada() {
        SecretRedactor.register("clave-de-prueba-9876")
        val out = SecretRedactor.redact("publish clave-de-prueba-9876 rechazado")
        assertFalse(out.contains("clave-de-prueba-9876"))
        SecretRedactor.unregister("clave-de-prueba-9876")
    }

    @Test
    fun textoVacioONulo() {
        assertEquals("", SecretRedactor.redact(null))
        assertEquals("", SecretRedactor.redact(""))
    }

    @Test
    fun mascaraDejaVerSoloLosUltimosCuatro() {
        assertEquals("••••••abcd", SecretRedactor.mask("123456abcd"))
        assertEquals("•••", SecretRedactor.mask("abc"))
    }
}
