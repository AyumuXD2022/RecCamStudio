package com.free.camrecstudio.capture

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.pedro.encoder.input.sources.MediaProjectionHandler
import com.pedro.encoder.input.sources.OrientationConfig
import com.pedro.encoder.input.sources.OrientationForced
import com.pedro.encoder.input.sources.video.VideoSource

/**
 * Captura de la pantalla que se puede PAUSAR sin cortar la grabación.
 *
 * Es una copia de ScreenSource de RootEncoder con dos funciones más:
 *  - [pause]: desconecta la pantalla virtual (setSurface(null)). Android deja de
 *    componer cuadros para nosotros, así que no se dibuja ni se codifica nada:
 *    ahorra batería y calor durante la pausa.
 *  - [resume]: la vuelve a conectar.
 *
 * ¿Por qué no detener y volver a arrancar ScreenSource? Porque su stop()
 * DESTRUYE la pantalla virtual y start() crea otra, y en Android 14+ cada
 * permiso de captura solo deja crearla UNA vez (la segunda lanza un error).
 */
class PausableScreenSource(
    context: Context,
    private val mediaProjection: MediaProjection,
    /** Avisa si Android corta la captura por su cuenta. */
    private val projectionCallback: MediaProjection.Callback
) : VideoSource() {

    private val dpi = context.resources.displayMetrics.densityDpi
    private var virtualDisplay: VirtualDisplay? = null
    private var surface: Surface? = null
    private var handlerThread: HandlerThread? = null

    /** true mientras la captura está en pausa. */
    var isPaused = false
        private set

    init {
        // Igual que ScreenSource: otras partes de RootEncoder pueden leerla de aquí.
        MediaProjectionHandler.mediaProjection = mediaProjection
    }

    override fun create(width: Int, height: Int, fps: Int, rotation: Int): Boolean {
        require(width % 2 == 0 && height % 2 == 0) {
            "width and height values must be divisible by 2"
        }
        return true
    }

    override fun start(surfaceTexture: SurfaceTexture) {
        this.surfaceTexture = surfaceTexture
        if (isRunning()) return

        val rotated = rotation == 90 || rotation == 270
        val displayWidth = if (rotated) height else width
        val displayHeight = if (rotated) width else height
        if (rotated) surfaceTexture.setDefaultBufferSize(height, width)

        val thread = HandlerThread(TAG).also { it.start() }
        val handler = Handler(thread.looper)
        // Android 14+: el aviso de "captura detenida" debe registrarse ANTES de crear
        // la pantalla virtual.
        mediaProjection.registerCallback(projectionCallback, handler)

        val newSurface = Surface(surfaceTexture)
        try {
            virtualDisplay = mediaProjection.createVirtualDisplay(
                TAG, displayWidth, displayHeight, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                if (isPaused) null else newSurface,
                null, handler
            ) ?: throw IllegalArgumentException("Failed to create internal virtual display")
        } catch (e: Exception) {
            newSurface.release()
            thread.quitSafely()
            mediaProjection.unregisterCallback(projectionCallback)
            throw e
        }
        surface = newSurface
        handlerThread = thread
    }

    /** Deja de recibir cuadros de la pantalla (la pantalla virtual sigue viva). */
    fun pause() {
        if (isPaused) return
        isPaused = true
        virtualDisplay?.setSurface(null)
    }

    /** Vuelve a recibir cuadros de la pantalla. */
    fun resume() {
        if (!isPaused) return
        isPaused = false
        virtualDisplay?.setSurface(surface)
    }

    override fun stop() {
        virtualDisplay?.release()
        virtualDisplay = null
        surface?.release()
        surface = null
        handlerThread?.quitSafely()
        handlerThread = null
        mediaProjection.unregisterCallback(projectionCallback)
        isPaused = false
    }

    override fun release() {}

    override fun isRunning(): Boolean = virtualDisplay != null

    override fun getOrientationConfig(): OrientationConfig {
        val rotated = rotation == 90 || rotation == 270
        val isPortrait = rotated != (height > width)
        return OrientationConfig(0, isPortrait, OrientationForced.NONE)
    }

    private companion object {
        const val TAG = "PausableScreenSource"
    }
}
