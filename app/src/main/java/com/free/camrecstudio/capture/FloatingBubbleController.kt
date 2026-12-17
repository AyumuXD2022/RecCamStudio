package com.free.camrecstudio.capture

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import kotlin.math.abs

/**
 * Burbuja flotante que se dibuja por encima de otras apps mientras se graba
 * o transmite. Tiene botones para silenciar el micrófono, pausar (solo al
 * grabar) y detener. Se puede arrastrar por la pantalla.
 */
class FloatingBubbleController(
    private val context: Context,
    private val onMuteToggle: () -> Unit,
    private val onPauseToggle: () -> Unit,
    private val onStop: () -> Unit
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var rootView: LinearLayout? = null
    private var muteButton: ImageButton? = null
    private var pauseButton: ImageButton? = null

    private val dp = context.resources.displayMetrics.density

    /**
     * @param showPause solo al grabar sin transmitir.
     * @param showMute solo si se graba el micrófono.
     */
    fun show(showPause: Boolean, showMute: Boolean) {
        if (rootView != null) return

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * dp).toInt()
            y = (120 * dp).toInt()
        }

        val container = DraggableLayout(context, params).apply {
            orientation = LinearLayout.HORIZONTAL
            background = pillBackground()
            val pad = (8 * dp).toInt()
            setPadding(pad, pad, pad, pad)
        }

        if (showMute) {
            muteButton = iconButton(android.R.drawable.ic_btn_speak_now) { onMuteToggle() }
                .also { container.addView(it) }
        }
        if (showPause) {
            pauseButton = iconButton(android.R.drawable.ic_media_pause) { onPauseToggle() }
                .also { container.addView(it) }
        }
        val stopButton = iconButton(android.R.drawable.ic_menu_close_clear_cancel) { onStop() }
        container.addView(stopButton)

        rootView = container
        windowManager.addView(container, params)
    }

    /** Actualiza el icono de silenciar/pausar según el estado. */
    fun update(muted: Boolean, paused: Boolean) {
        muteButton?.setImageResource(
            if (muted) android.R.drawable.ic_lock_silent_mode
            else android.R.drawable.ic_btn_speak_now
        )
        pauseButton?.setImageResource(
            if (paused) android.R.drawable.ic_media_play
            else android.R.drawable.ic_media_pause
        )
    }

    fun hide() {
        rootView?.let { windowManager.removeView(it) }
        rootView = null
        muteButton = null
        pauseButton = null
    }

    private fun iconButton(iconRes: Int, onClick: () -> Unit): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            background = null
            setColorFilter(Color.WHITE)
            val size = (44 * dp).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginStart = (4 * dp).toInt()
                marginEnd = (4 * dp).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun pillBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28 * dp
            setColor(Color.parseColor("#CC181A21")) // tarjeta semitransparente
            setStroke((1 * dp).toInt(), Color.parseColor("#2A2D36"))
        }
    }

    /**
     * Contenedor de la burbuja que se puede arrastrar.
     *
     * Antes el arrastre se escuchaba con un OnTouchListener en el contenedor,
     * pero nunca llegaba: si el dedo caía en un botón, el botón se quedaba con
     * el toque; y si caía en el borde, el contenedor no aceptaba el toque y
     * Android ya no le mandaba el movimiento.
     *
     * Ahora:
     *  - onInterceptTouchEvent "roba" el toque a los botones en cuanto el dedo
     *    se mueve más que un toque normal (así los botones siguen funcionando).
     *  - onTouchEvent acepta el toque y mueve la ventana.
     */
    private inner class DraggableLayout(
        context: Context,
        private val params: WindowManager.LayoutParams
    ) : LinearLayout(context) {

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var initialX = 0
        private var initialY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var dragging = false

        private fun startTouch(event: MotionEvent) {
            initialX = params.x
            initialY = params.y
            touchX = event.rawX
            touchY = event.rawY
            dragging = false
        }

        private fun movedEnough(event: MotionEvent): Boolean =
            abs(event.rawX - touchX) > touchSlop || abs(event.rawY - touchY) > touchSlop

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> startTouch(event)
                MotionEvent.ACTION_MOVE -> if (!dragging && movedEnough(event)) dragging = true
            }
            return dragging
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                // El dedo cayó en el borde (no en un botón).
                MotionEvent.ACTION_DOWN -> startTouch(event)
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && movedEnough(event)) dragging = true
                    if (dragging && rootView != null) {
                        params.x = initialX + (event.rawX - touchX).toInt()
                        params.y = initialY + (event.rawY - touchY).toInt()
                        windowManager.updateViewLayout(this, params)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
            }
            return true
        }
    }
}
