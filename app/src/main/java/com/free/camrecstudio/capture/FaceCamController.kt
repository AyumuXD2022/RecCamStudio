package com.free.camrecstudio.capture

import android.content.Context
import com.free.camrecstudio.security.SafeLog
import com.pedro.encoder.input.gl.render.filters.`object`.SurfaceFilterRender
import com.pedro.encoder.input.video.Camera2ApiManager
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.encoder.utils.gl.TranslateTo
import com.pedro.library.view.GlStreamInterface

/**
 * Superpone la cámara frontal (facecam) sobre el vídeo de la pantalla.
 *
 * Funciona así:
 *  1. Añadimos un [SurfaceFilterRender] al pipeline de vídeo de RootEncoder.
 *  2. Cuando ese filtro nos entrega su SurfaceTexture, abrimos la cámara
 *     frontal con [Camera2ApiManager] y la dibujamos ahí.
 *  3. El filtro se escala al 30 % y se coloca en la esquina superior derecha.
 */
class FaceCamController(private val context: Context) {

    private var camera: Camera2ApiManager? = null
    private var filter: SurfaceFilterRender? = null

    fun attach(glInterface: GlStreamInterface) {
        val surfaceFilter = SurfaceFilterRender { surfaceTexture ->
            // Se llama en el hilo principal cuando la Surface está lista.
            try {
                surfaceTexture.setDefaultBufferSize(CAM_WIDTH, CAM_HEIGHT)
                val cam = Camera2ApiManager(context)
                cam.prepareCamera(
                    surfaceTexture, CAM_WIDTH, CAM_HEIGHT, CAM_FPS, CameraHelper.Facing.FRONT
                )
                cam.openCameraFront()
                camera = cam
            } catch (e: Exception) {
                SafeLog.e(TAG, "No se pudo abrir la cámara frontal", e)
            }
        }

        // Tamaño y posición de la ventana de la cámara.
        surfaceFilter.setScale(30f, 30f)
        surfaceFilter.setPosition(TranslateTo.TOP_RIGHT)

        glInterface.addFilter(surfaceFilter)
        filter = surfaceFilter
    }

    /** Cierra la cámara (antes de liberar el stream). */
    fun release() {
        try {
            camera?.closeCamera()
        } catch (e: Exception) {
            SafeLog.w(TAG, "Error al cerrar la cámara", e)
        }
        camera = null
        filter = null
    }

    companion object {
        private const val TAG = "FaceCamController"
        private const val CAM_WIDTH = 480
        private const val CAM_HEIGHT = 640
        private const val CAM_FPS = 30
    }
}