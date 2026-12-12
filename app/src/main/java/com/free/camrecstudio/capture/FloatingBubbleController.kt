package com.free.camrecstudio.capture

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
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

    fun show(showPause: Boolean) {
        if (rootView != null) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = pillBackground()
            val pad = (8 * dp).toInt()
            setPadding(pad, pad, pad, pad)
        }

        muteButton = iconButton(android.R.drawable.ic_btn_speak_now) { onMuteToggle() }
        pauseButton = iconButton(android.R.drawable.ic_media_pause) { onPauseToggle() }
        val stopButton = iconButton(android.R.drawable.ic_menu_close_clear_cancel) { onStop() }

        container.addView(muteButton)
        if (showPause) container.addView(pauseButton)
        container.addView(stopButton)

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

        enableDragging(container, params)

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

    /** Permite arrastrar la burbuja distinguiendo un toque de un arrastre. */
    private fun enableDragging(view: View, params: WindowManager.LayoutParams) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (abs(dx) > 10 || abs(dy) > 10) dragging = true
                    params.x = initialX + dx.toInt()
                    params.y = initialY + dy.toInt()
                    windowManager.updateViewLayout(view, params)
                    dragging
                }
                else -> false
            }
        }
    }
}