package com.free.camrecstudio.streaming

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.free.camrecstudio.security.KeystoreCipher
import com.free.camrecstudio.security.SafeLog
import com.free.camrecstudio.security.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Archivo de DataStore con las claves. Queda en
 * files/datastore/stream_keys.preferences_pb y está excluido de los respaldos
 * (ver res/xml/backup_rules.xml y data_extraction_rules.xml).
 */
private val Context.streamKeysDataStore: DataStore<Preferences> by preferencesDataStore(
    name = StreamKeyStore.DATASTORE_NAME
)

/**
 * Guarda UNA clave de transmisión por plataforma, siempre cifrada con
 * AES-GCM (llave de Android Keystore). En disco nunca hay texto plano.
 *
 * Todas las funciones trabajan en segundo plano (Dispatchers.IO).
 */
class StreamKeyStore(context: Context) {

    private val store = context.applicationContext.streamKeysDataStore

    /** Plataformas que tienen una clave guardada (para mostrar "Borrar clave"). */
    val savedPlatforms: Flow<Set<Platform>> = store.data.map { prefs ->
        Platform.entries.filter { prefs[prefKey(it)] != null }.toSet()
    }

    /** Devuelve la clave descifrada, o null si no hay (o no se puede descifrar). */
    suspend fun load(platform: Platform): String? = withContext(Dispatchers.IO) {
        val encrypted = store.data.first()[prefKey(platform)] ?: return@withContext null
        try {
            KeystoreCipher.decrypt(encrypted, aad(platform)).also { SecretRedactor.register(it) }
        } catch (e: Exception) {
            // La llave de Keystore se perdió (p. ej. datos restaurados en otro
            // teléfono) o el dato está dañado: lo borramos, no sirve de nada.
            SafeLog.w(TAG, "No se pudo descifrar la clave de ${platform.name}; se borra", e)
            clear(platform)
            null
        }
    }

    suspend fun save(platform: Platform, key: String) = withContext(Dispatchers.IO) {
        val clean = key.trim()
        if (clean.isEmpty()) {
            clear(platform)
            return@withContext
        }
        SecretRedactor.register(clean)
        val encrypted = KeystoreCipher.encrypt(clean, aad(platform))
        store.edit { it[prefKey(platform)] = encrypted }
    }

    suspend fun clear(platform: Platform) = withContext(Dispatchers.IO) {
        store.edit { it.remove(prefKey(platform)) }
        Unit
    }

    /**
     * Mueve la clave antigua (texto plano en stream_prefs.xml) al almacén
     * cifrado, en la plataforma que estaba elegida. Seguro de llamar siempre.
     */
    suspend fun migrateLegacy(prefs: StreamPrefs) = withContext(Dispatchers.IO) {
        val legacy = prefs.takeLegacyPlainKey() ?: return@withContext
        if (store.data.first()[prefKey(prefs.platform)] == null) {
            save(prefs.platform, legacy)
        }
    }

    private fun prefKey(platform: Platform) = stringPreferencesKey("key_${platform.name}")

    private fun aad(platform: Platform) = "camrecstudio:stream_key:${platform.name}"

    companion object {
        private const val TAG = "StreamKeyStore"
        const val DATASTORE_NAME = "stream_keys"
    }
}
