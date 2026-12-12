package com.free.camrecstudio.streaming

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.free.camrecstudio.MainActivity
import com.free.camrecstudio.R
import android.content.pm.PackageManager
import com.free.camrecstudio.capture.AudioSources
import com.free.camrecstudio.capture.CaptureSettings
import com.free.camrecstudio.capture.FaceCamController
import com.free.camrecstudio.capture.FloatingBubbleController
import com.free.camrecstudio.capture.MediaPrefs
import com.free.camrecstudio.recording.RecordingConfig
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.AudioSource
import com.pedro.encoder.input.sources.video.NoVideoSource
import com.pedro.encoder.input.sources.video.ScreenSource
import com.pedro.library.generic.GenericStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Servicio en primer plano que transmite la pantalla + micrófono por RTMP/RTMPS
 * usando RootEncoder. Igual que al grabar, primero pasamos a primer plano y luego
 * creamos el MediaProjection (obligatorio en Android 14+).
 */
class StreamService : Service(), ConnectChecker {

    private var genericStream: GenericStream? = null
    private var audioSource: AudioSource? = null
    private var bubble: FloatingBubbleController? = null
    private var facecam: FaceCamController? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val data = getProjectionData(intent)
                val endpoint = intent.getStringExtra(EXTRA_ENDPOINT).orEmpty()
                val width = intent.getIntExtra(EXTRA_WIDTH, 720)
                val height = intent.getIntExtra(EXTRA_HEIGHT, 1280)
                if (data != null && endpoint.isNotBlank()) {
                    startStreaming(resultCode, data, endpoint, width, height)
                } else {
                    stopSelf()
                }
            }
            ACTION_STOP -> stopStreaming()
            ACTION_MUTE_TOGGLE -> toggleMute()
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun getProjectionData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_DATA)
        }
    }

    private fun startStreaming(
        resultCode: Int,
        data: Intent,
        endpoint: String,
        width: Int,
        height: Int
    ) {
        val settings = CaptureSettings(this)
        val useFacecam = settings.facecamEnabled && hasCameraPermission()
        startForegroundWithNotification(useFacecam)
        _state.value = StreamState.CONNECTING
        _errorMessage.value = null

        try {
            val (vWidth, vHeight) = RecordingConfig.scaleToTarget(width, height, settings.resolution)

            // Fuente de vídeo = pantalla; fuente de audio según las opciones del usuario.
            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, data)
                ?: run {
                    fail(getString(R.string.capture_denied))
                    return
                }
            val audio = AudioSources.build(MediaPrefs(this), projection)
            audioSource = audio.source

            val stream = GenericStream(applicationContext, this, NoVideoSource(), audio.source)
            genericStream = stream
            stream.changeVideoSource(ScreenSource(applicationContext, projection))

            val videoReady = stream.prepareVideo(
                vWidth,
                vHeight,
                settings.videoBitrateBps,
                fps = settings.fps,
                rotation = 0
            )
            val audioReady = if (audio.audioEnabled) {
                stream.prepareAudio(
                    RecordingConfig.AUDIO_SAMPLE_RATE,
                    true,
                    RecordingConfig.AUDIO_BITRATE,
                    echoCanceler = true,
                    noiseSuppressor = true
                )
            } else true

            if (videoReady && audioReady) {
                // Cámara frontal encima (si está activada y hay permiso).
                if (useFacecam) {
                    facecam = FaceCamController(this).also { it.attach(stream.getGlInterface()) }
                }
                stream.startStream(endpoint)
                _isMuted.value = false
                showBubbleIfEnabled(settings)
            } else {
                fail(getString(R.string.record_error))
            }
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo iniciar la transmisión", e)
            fail(e.message ?: getString(R.string.record_error))
        }
    }

    private fun stopStreaming() {
        bubble?.hide()
        bubble = null
        facecam?.release() // cerrar la cámara antes de liberar el stream
        facecam = null
        try {
            genericStream?.let {
                if (it.isStreaming) it.stopStream()
                it.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error al detener la transmisión", e)
        }
        genericStream = null
        audioSource = null
        _bitrateKbps.value = 0
        _droppedFrames.value = 0
        _state.value = StreamState.STOPPED

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun toggleMute() {
        val muted = !_isMuted.value
        AudioSources.setMuted(audioSource, muted)
        _isMuted.value = muted
        bubble?.update(muted, false)
    }

    private fun showBubbleIfEnabled(settings: CaptureSettings) {
        if (!settings.bubbleEnabled) return
        if (!android.provider.Settings.canDrawOverlays(this)) return
        val controller = FloatingBubbleController(
            context = this,
            onMuteToggle = { toggleMute() },
            onPauseToggle = { }, // transmitir no se pausa
            onStop = { stopStreaming() }
        )
        controller.show(showPause = false)
        bubble = controller
    }

    private fun fail(message: String) {
        _errorMessage.value = message
        _state.value = StreamState.FAILED
        stopStreaming()
    }

    // ---- Eventos de RootEncoder (ConnectChecker) ----

    override fun onConnectionStarted(url: String) {
        _state.value = StreamState.CONNECTING
    }

    override fun onConnectionSuccess() {
        _state.value = StreamState.LIVE
    }

    override fun onConnectionFailed(reason: String) {
        fail(reason)
    }

    override fun onNewBitrate(bitrate: Long) {
        _bitrateKbps.value = (bitrate / 1000).toInt()
        // Aprovechamos este aviso (cada ~1 s) para leer los cuadros perdidos reales.
        try {
            genericStream?.getStreamClient()?.let { client ->
                _droppedFrames.value =
                    (client.getDroppedVideoFrames() + client.getDroppedAudioFrames()).toInt()
            }
        } catch (_: Exception) {
        }
    }

    override fun onDisconnect() {
        if (_state.value == StreamState.LIVE || _state.value == StreamState.CONNECTING) {
            _state.value = StreamState.STOPPED
        }
    }

    override fun onAuthError() {
        fail(getString(R.string.auth_error))
    }

    override fun onAuthSuccess() {
        // Nada que hacer: la conexión continúa.
    }

    // ---- Notificación / primer plano ----

    private fun hasCameraPermission(): Boolean =
        checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startForegroundWithNotification(withCamera: Boolean) {
        val channelId = "live_streaming"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.notif_stream_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java)
        val contentIntent = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_streaming))
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (withCamera) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            startForeground(NOTIFICATION_ID, notification, type)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (genericStream != null) stopStreaming()
    }

    companion object {
        private const val TAG = "StreamService"
        private const val NOTIFICATION_ID = 2

        const val ACTION_START = "com.free.camrecstudio.STREAM_START"
        const val ACTION_STOP = "com.free.camrecstudio.STREAM_STOP"
        const val ACTION_MUTE_TOGGLE = "com.free.camrecstudio.STREAM_MUTE_TOGGLE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val EXTRA_ENDPOINT = "endpoint"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"

        // Estado observable por la interfaz.
        private val _state = MutableStateFlow(StreamState.IDLE)
        val state: StateFlow<StreamState> = _state

        private val _bitrateKbps = MutableStateFlow(0)
        val bitrateKbps: StateFlow<Int> = _bitrateKbps

        private val _droppedFrames = MutableStateFlow(0)
        val droppedFrames: StateFlow<Int> = _droppedFrames

        private val _isMuted = MutableStateFlow(false)
        val isMuted: StateFlow<Boolean> = _isMuted

        private val _errorMessage = MutableStateFlow<String?>(null)
        val errorMessage: StateFlow<String?> = _errorMessage
    }
}

enum class StreamState { IDLE, CONNECTING, LIVE, FAILED, STOPPED }