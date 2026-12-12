package com.free.camrecstudio.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.free.camrecstudio.MainActivity
import com.free.camrecstudio.R
import android.content.pm.PackageManager
import com.free.camrecstudio.capture.AudioSources
import com.free.camrecstudio.capture.CaptureSettings
import com.free.camrecstudio.capture.FaceCamController
import com.free.camrecstudio.capture.FloatingBubbleController
import com.free.camrecstudio.capture.MediaPrefs
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.AudioSource
import com.pedro.encoder.input.sources.video.NoVideoSource
import com.pedro.encoder.input.sources.video.ScreenSource
import com.pedro.library.base.recording.RecordController
import com.pedro.library.generic.GenericStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Servicio en primer plano que graba la pantalla a MP4 usando RootEncoder
 * (MediaCodec + MediaMuxer por dentro). Permite mezclar micrófono y audio interno.
 *
 * Como RootEncoder graba a una ruta de archivo, en Android 10+ grabamos a un
 * archivo temporal privado y al terminar lo copiamos a Movies/CamRecStudio (MediaStore).
 */
class ScreenRecordService : Service() {

    private var genericStream: GenericStream? = null
    private var audioSource: AudioSource? = null
    private var bubble: FloatingBubbleController? = null
    private var facecam: FaceCamController? = null
    private var tempFile: File? = null
    private var finalName: String = ""

    // RootEncoder exige un ConnectChecker aunque solo grabemos (sin transmitir).
    private val noopChecker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() {}
        override fun onConnectionFailed(reason: String) {}
        override fun onNewBitrate(bitrate: Long) {}
        override fun onDisconnect() {}
        override fun onAuthError() {}
        override fun onAuthSuccess() {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val data = getProjectionData(intent)
                val width = intent.getIntExtra(EXTRA_WIDTH, 720)
                val height = intent.getIntExtra(EXTRA_HEIGHT, 1280)
                if (data != null) {
                    startRecording(resultCode, data, width, height)
                } else {
                    stopSelf()
                }
            }
            ACTION_STOP -> stopRecording()
            ACTION_MUTE_TOGGLE -> toggleMute()
            ACTION_PAUSE_TOGGLE -> togglePause()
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

    private fun startRecording(resultCode: Int, data: Intent, width: Int, height: Int) {
        val settings = CaptureSettings(this)
        val useFacecam = settings.facecamEnabled && hasCameraPermission()
        startForegroundWithNotification(useFacecam)

        try {
            val (vWidth, vHeight) = RecordingConfig.scaleToTarget(width, height, settings.resolution)

            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, data)
                ?: run { failAndStop(); return }

            // Fuente de audio según las opciones (mic / interno / mezcla / ninguno).
            val audio = AudioSources.build(MediaPrefs(this), projection)
            audioSource = audio.source

            val stream = GenericStream(applicationContext, noopChecker, NoVideoSource(), audio.source)
            genericStream = stream
            stream.changeVideoSource(ScreenSource(applicationContext, projection))

            val videoReady = stream.prepareVideo(
                vWidth, vHeight, settings.videoBitrateBps,
                fps = settings.fps, rotation = 0
            )
            val audioReady = if (audio.audioEnabled) {
                stream.prepareAudio(
                    RecordingConfig.AUDIO_SAMPLE_RATE, true, RecordingConfig.AUDIO_BITRATE,
                    echoCanceler = true, noiseSuppressor = true
                )
            } else true

            if (!videoReady || !audioReady) {
                failAndStop()
                return
            }

            // Cámara frontal encima (si está activada y hay permiso).
            if (useFacecam) {
                facecam = FaceCamController(this).also { it.attach(stream.getGlInterface()) }
            }

            // Preparar el destino del archivo.
            finalName = "CamRec_" +
                SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
            val path = prepareOutputPath(finalName)

            stream.startRecord(path) { status ->
                if (status == RecordController.Status.RECORDING) {
                    _isRecording.value = true
                }
            }
            _isRecording.value = true
            _isMuted.value = false
            _isPaused.value = false
            showBubbleIfEnabled(settings)
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo iniciar la grabación", e)
            failAndStop()
        }
    }

    /**
     * Devuelve la ruta donde RootEncoder escribirá el MP4.
     * Android 10+: archivo temporal privado (luego se copia a la galería).
     * Android 9 o menor: directo a Movies/CamRecStudio.
     */
    private fun prepareOutputPath(name: String): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, name)
            tempFile = file
            file.absolutePath
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "CamRecStudio"
            )
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, name)
            tempFile = file // en versiones viejas el "temp" ya es el destino final
            file.absolutePath
        }
    }

    private fun stopRecording() {
        bubble?.hide()
        bubble = null
        facecam?.release() // cerrar la cámara antes de liberar el stream
        facecam = null
        try {
            genericStream?.let {
                if (it.isRecording) it.stopRecord()
                it.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error al detener la grabación", e)
        }
        genericStream = null
        audioSource = null

        // Guardamos el archivo ANTES de avisar que terminó, para que la lista
        // de "grabaciones recientes" lo encuentre al instante.
        finalizeOutput()

        _isRecording.value = false
        _isPaused.value = false

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun toggleMute() {
        val muted = !_isMuted.value
        AudioSources.setMuted(audioSource, muted)
        _isMuted.value = muted
        bubble?.update(muted, _isPaused.value)
    }

    private fun togglePause() {
        val stream = genericStream ?: return
        try {
            if (_isPaused.value) stream.resumeRecord() else stream.pauseRecord()
            _isPaused.value = !_isPaused.value
            bubble?.update(_isMuted.value, _isPaused.value)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo pausar/reanudar", e)
        }
    }

    private fun showBubbleIfEnabled(settings: CaptureSettings) {
        if (!settings.bubbleEnabled) return
        if (!android.provider.Settings.canDrawOverlays(this)) return
        val controller = FloatingBubbleController(
            context = this,
            onMuteToggle = { toggleMute() },
            onPauseToggle = { togglePause() },
            onStop = { stopRecording() }
        )
        controller.show(showPause = true)
        bubble = controller
    }

    /** Hace visible el vídeo en la galería (Movies/CamRecStudio). */
    private fun finalizeOutput() {
        val file = tempFile ?: return
        tempFile = null

        if (!file.exists() || file.length() == 0L) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Copiar el temporal a MediaStore y borrar el temporal.
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, finalName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CamRecStudio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri: Uri? = contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
            )
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
                val done = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, done, null, null)
            }
            file.delete()
        } else {
            // Ya está en Movies/CamRecStudio: solo avisamos a la galería.
            android.media.MediaScannerConnection.scanFile(
                applicationContext, arrayOf(file.absolutePath), arrayOf("video/mp4"), null
            )
        }

        Toast.makeText(this, R.string.saved_toast, Toast.LENGTH_LONG).show()
    }

    private fun failAndStop() {
        Toast.makeText(this, R.string.record_error, Toast.LENGTH_LONG).show()
        stopRecording()
    }

    private fun hasCameraPermission(): Boolean =
        checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startForegroundWithNotification(withCamera: Boolean) {
        val channelId = "screen_recording"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.notif_channel_name),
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
            .setContentText(getString(R.string.notif_recording))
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
        if (genericStream != null) stopRecording()
    }

    companion object {
        private const val TAG = "ScreenRecordService"
        private const val NOTIFICATION_ID = 1

        const val ACTION_START = "com.free.camrecstudio.START"
        const val ACTION_STOP = "com.free.camrecstudio.STOP"
        const val ACTION_MUTE_TOGGLE = "com.free.camrecstudio.MUTE_TOGGLE"
        const val ACTION_PAUSE_TOGGLE = "com.free.camrecstudio.PAUSE_TOGGLE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_DPI = "dpi"

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording

        private val _isMuted = MutableStateFlow(false)
        val isMuted: StateFlow<Boolean> = _isMuted

        private val _isPaused = MutableStateFlow(false)
        val isPaused: StateFlow<Boolean> = _isPaused
    }
}