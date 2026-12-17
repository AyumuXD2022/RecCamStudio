package com.free.camrecstudio.recording

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.free.camrecstudio.security.SafeLog
import com.pedro.library.base.StreamBase
import com.pedro.library.base.recording.RecordController
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Archivo MP4 de una grabación en Movies/CamRecStudio.
 *
 *  - Android 10+: al EMPEZAR creamos el vídeo en MediaStore como "pendiente"
 *    (oculto en la galería) y RootEncoder escribe directo en él. Al terminar
 *    solo se marca como listo: no hay que copiar nada, así que detener una
 *    grabación larga es instantáneo y no ocupa el doble de espacio.
 *    Si la app se cierra a mitad, Android borra solo el vídeo pendiente.
 *  - Android 9 o menor: grabamos directo en Movies/CamRecStudio.
 */
class RecordingOutput(private val context: Context) {

    val displayName: String = "CamRec_" +
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"

    // Android 10+: vídeo pendiente en MediaStore y su descriptor abierto.
    private var pendingUri: Uri? = null
    private var descriptor: ParcelFileDescriptor? = null

    // Android 9 o menor: archivo en la carpeta pública.
    private val legacyFile: File by lazy {
        @Suppress("DEPRECATION")
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        File(movies, "$FOLDER/$displayName")
    }

    /**
     * Crea el archivo y empieza a grabar en [stream].
     * Lanza una excepción si no se pudo crear el archivo.
     */
    fun startRecording(stream: StreamBase) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fd = openPendingVideo()
            stream.setRecordController(FileDescriptorRecordController(fd))
            // La ruta no se usa: el controlador escribe en el descriptor de MediaStore.
            stream.startRecord(displayName) { }
        } else {
            legacyFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            // Grabador seguro al pausar (ver PauseSafeRecordController).
            stream.setRecordController(PauseSafeRecordController())
            stream.startRecord(legacyFile.absolutePath) { }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun openPendingVideo(): FileDescriptor {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore no creó el vídeo")
        pendingUri = uri
        val pfd = resolver.openFileDescriptor(uri, "rw")
            ?: throw IOException("No se pudo abrir el vídeo")
        descriptor = pfd
        return pfd.fileDescriptor
    }

    /**
     * Hace visible el vídeo en la galería. Llamar DESPUÉS de stopRecord()
     * (RootEncoder ya cerró el MP4 cuando stopRecord() vuelve).
     * Devuelve true si se guardó algo.
     */
    fun publish(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (!legacyFile.exists() || legacyFile.length() == 0L) return false
            // Ya está en Movies/CamRecStudio: solo avisamos a la galería.
            MediaScannerConnection.scanFile(
                context, arrayOf(legacyFile.absolutePath), arrayOf("video/mp4"), null
            )
            return true
        }

        val uri = pendingUri ?: return false
        pendingUri = null
        val resolver = context.contentResolver
        return try {
            val size = descriptor?.statSize ?: 0L
            descriptor?.close()
            descriptor = null
            if (size <= 0L) {
                // No llegó a grabarse nada: quitamos el vídeo vacío.
                resolver.delete(uri, null, null)
                false
            } else {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                    null,
                    null
                )
                true
            }
        } catch (e: Exception) {
            SafeLog.e(TAG, "No se pudo guardar la grabación en la galería", e)
            false
        }
    }

    /**
     * El grabador seguro al pausar ([PauseSafeRecordController]), pero
     * escribiendo en un descriptor de archivo en lugar de una ruta. RootEncoder
     * solo arranca la grabación con una ruta, así que aquí la cambiamos por el
     * descriptor.
     */
    private class FileDescriptorRecordController(
        private val fd: FileDescriptor,
        private val inner: RecordController = PauseSafeRecordController()
    ) : RecordController by inner {
        override fun startRecord(
            path: String,
            listener: RecordController.Listener?,
            tracks: RecordController.RecordTracks
        ) = inner.startRecord(fd, listener, tracks)
    }

    companion object {
        private const val TAG = "RecordingOutput"
        const val FOLDER = "CamRecStudio"
        const val RELATIVE_PATH = "Movies/$FOLDER/"
    }
}
