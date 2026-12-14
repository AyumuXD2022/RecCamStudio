package com.free.camrecstudio.recording

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

/**
 * Lee del teléfono (MediaStore) las grabaciones guardadas en Movies/CamRecStudio.
 * No necesita permisos extra porque son vídeos creados por esta misma app.
 */
object RecentRecordingsRepo {

    data class Item(val uri: Uri, val name: String, val durationMs: Long)

    fun query(context: Context, limit: Int = 10): List<Item> {
        val items = mutableListOf<Item>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION
        )

        // Filtramos por la carpeta según la versión de Android.
        val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Igualdad exacta: "LIKE 'Movies/CamRecStudio%'" también encontraba
            // carpetas como Movies/CamRecStudio2.
            MediaStore.Video.Media.RELATIVE_PATH + " = ?" to
                arrayOf(RecordingOutput.RELATIVE_PATH)
        } else {
            MediaStore.Video.Media.DATA + " LIKE ?" to arrayOf("%/Movies/CamRecStudio/%")
        }
        val sortOrder = MediaStore.Video.Media.DATE_ADDED + " DESC"

        context.contentResolver.query(collection, projection, selection, args, sortOrder)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            while (c.moveToNext() && items.size < limit) {
                val id = c.getLong(idCol)
                val name = c.getString(nameCol) ?: ""
                val dur = if (durCol >= 0) c.getLong(durCol) else 0L
                items.add(Item(ContentUris.withAppendedId(collection, id), name, dur))
            }
        }
        return items
    }
}