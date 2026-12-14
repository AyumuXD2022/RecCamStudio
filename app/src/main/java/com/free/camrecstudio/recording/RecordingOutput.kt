package com.free.camrecstudio.recording

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.free.camrecstudio.security.SafeLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Archivo MP4 de una grabación.
 *
 * RootEncoder graba a una ruta de archivo, así que:
 *  - Android 10+: grabamos a un archivo temporal privado y al terminar lo
 *    copiamos a Movies/CamRecStudio con MediaStore.
 *  - Android 9 o menor: grabamos directo en Movies/CamRecStudio.
 */
class RecordingOutput(private val context: Context) {

    val displayName: String = "CamRec_" +
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"

    private val file: File = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        File(dir, displayName)
    } else {
        @Suppress("DEPRECATION")
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        File(movies, "CamRecStudio/$displayName")
    }

    /** Ruta donde RootEncoder escribirá el vídeo (crea la carpeta si falta). */
    val path: String
        get() {
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            return file.absolutePath
        }

    /**
     * Hace visible el vídeo en la galería (Movies/CamRecStudio).
     * Devuelve true si se guardó algo.
     */
    fun publish(): Boolean {
        if (!file.exists() || file.length() == 0L) return false

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Ya está en Movies/CamRecStudio: solo avisamos a la galería.
            MediaScannerConnection.scanFile(
                context, arrayOf(file.absolutePath), arrayOf("video/mp4"), null
            )
            return true
        }

        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CamRecStudio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                null,
                null
            )
            file.delete()
            true
        } catch (e: Exception) {
            SafeLog.e(TAG, "No se pudo copiar la grabación a la galería", e)
            false
        }
    }

    companion object {
        private const val TAG = "RecordingOutput"
    }
}
