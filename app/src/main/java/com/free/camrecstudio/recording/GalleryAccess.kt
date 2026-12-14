package com.free.camrecstudio.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Permiso para VER vídeos de Movies/CamRecStudio que no creó esta instalación
 * de la app (p. ej. grabaciones de antes de reinstalarla). Sin él, Android 11+
 * solo deja ver los vídeos creados por la propia app.
 *
 * La app solo consulta la carpeta Movies/CamRecStudio (ver RecentRecordingsRepo),
 * aunque el permiso permitiría ver más.
 */
enum class GalleryAccess {
    /** Puede ver todos los vídeos de la carpeta. */
    FULL,

    /** Android 14+: el usuario eligió solo algunos vídeos ("acceso limitado"). */
    PARTIAL,

    /** Solo ve los vídeos creados por esta instalación. */
    NONE;

    companion object {
        /** Permisos que hay que pedir según la versión de Android. */
        fun permissions(): Array<String> = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        fun current(context: Context): GalleryAccess {
            fun granted(p: String) =
                ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

            val full = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                granted(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                granted(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            return when {
                full -> FULL
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PARTIAL
                else -> NONE
            }
        }
    }
}
