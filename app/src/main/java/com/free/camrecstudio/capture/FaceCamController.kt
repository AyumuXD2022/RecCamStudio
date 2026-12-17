package com.free.camrecstudio.capture

import android.content.Context
import android.graphics.SurfaceTexture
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
 *
 * En pausa la cámara se cierra (se apaga su luz y deja de gastar batería) y al
 * reanudar se vuelve a abrir sobre la misma SurfaceTexture.
 */
class FaceCamController(private val context: Context) {

    private var camera: Camera2ApiManager? = null
    private var filter: SurfaceFilterRender? = null
    // Donde dibuja la cámara; se guarda para volver a abrirla tras una pausa.
    private var surfaceTexture: SurfaceTexture? = null
    private var paused = false

    fun attach(glInterface: GlStreamInterface) {
        val surfaceFilter = SurfaceFilterRender { texture ->
            // Se llama en el hilo principal cuando la Surface está lista.
            texture.setDefaultBufferSize(CAM_WIDTH, CAM_HEIGHT)
            surfaceTexture = texture
            if (!paused) openCamera(texture)
        }

        // Tamaño y posición de la ventana de la cámara.
        surfaceFilter.setScale(30f, 30f)
        surfaceFilter.setPosition(TranslateTo.TOP_RIGHT)

        glInterface.addFilter(surfaceFilter)
        filter = surfaceFilter
    }

    /** Pausa: cierra la cámara. El recuadro conserva el último cuadro. */
    fun pause() {
        paused = true
        closeCamera()
    }

    /** Reanuda: vuelve a abrir la cámara sobre la misma superficie. */
    fun resume() {
        paused = false
        val texture = surfaceTexture ?: return // aún no está lista: la abrirá attach
        if (camera == null) openCamera(texture)
    }

    /** Cierra la cámara (antes de liberar el stream). */
    fun release() {
        closeCamera()
        filter = null
        surfaceTexture = null
    }

    private fun openCamera(texture: SurfaceTexture) {
        try {
            val cam = Camera2ApiManager(context)
            cam.prepareCamera(texture, CAM_WIDTH, CAM_HEIGHT, CAM_FPS, CameraHelper.Facing.FRONT)
            cam.openCameraFront()
            camera = cam
        } catch (e: Exception) {
            SafeLog.e(TAG, "No se pudo abrir la cámara frontal", e)
        }
    }

    private fun closeCamera() {
        try {
            camera?.closeCamera()
        } catch (e: Exception) {
            SafeLog.w(TAG, "Error al cerrar la cámara", e)
        }
        camera = null
    }

    companion object {
        private const val TAG = "FaceCamController"
        private const val CAM_WIDTH = 480
        private const val CAM_HEIGHT = 640
        private const val CAM_FPS = 30
    }
}