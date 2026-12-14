package com.free.camrecstudio.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifra y descifra textos con una llave AES-256-GCM que vive dentro de
 * Android Keystore. La llave se crea en el propio teléfono, nunca sale del
 * almacén seguro y no se copia en los respaldos: si alguien copia el archivo
 * cifrado a otro teléfono, no puede descifrarlo.
 *
 * Formato guardado (en Base64): [versión 1 byte][IV 12 bytes][texto cifrado + etiqueta GCM].
 * El "aad" (dato asociado) ata cada texto cifrado a su plataforma: un valor
 * cifrado para YouTube no se puede pegar en el hueco de Twitch.
 */
object KeystoreCipher {

    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "camrecstudio_stream_keys_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val FORMAT_VERSION: Byte = 1
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128

    fun encrypt(plainText: String, aad: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // Keystore genera un IV aleatorio nuevo en cada cifrado.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        require(iv.size == IV_SIZE) { "IV inesperado" }

        val out = ByteArray(1 + IV_SIZE + encrypted.size)
        out[0] = FORMAT_VERSION
        iv.copyInto(out, 1)
        encrypted.copyInto(out, 1 + IV_SIZE)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    /** Lanza una excepción si el dato está dañado o la llave ya no existe. */
    fun decrypt(encoded: String, aad: String): String {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        require(bytes.size > 1 + IV_SIZE && bytes[0] == FORMAT_VERSION) { "Formato no válido" }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(TAG_BITS, bytes, 1, IV_SIZE)
        )
        cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val plain = cipher.doFinal(bytes, 1 + IV_SIZE, bytes.size - 1 - IV_SIZE)
        return String(plain, Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
