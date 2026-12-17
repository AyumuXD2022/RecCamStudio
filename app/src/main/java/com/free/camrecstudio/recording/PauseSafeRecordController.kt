package com.free.camrecstudio.recording

import android.media.MediaCodec
import com.pedro.common.TimeUtils
import com.pedro.library.base.recording.RecordController
import com.pedro.library.util.AndroidMuxerRecordController
import java.io.FileDescriptor
import java.nio.ByteBuffer

/**
 * El grabador MP4 de RootEncoder (MediaMuxer), pero seguro al pausar:
 * descarta los trozos que, tras una pausa, quedarían "en el pasado" y harían
 * que Android tirara toda la pista de audio (ver [PauseTimeline]).
 *
 * Todo lo demás se lo pasa tal cual al grabador original ([inner]).
 */
class PauseSafeRecordController(
    private val inner: RecordController = AndroidMuxerRecordController()
) : RecordController by inner {

    private val timeline = PauseTimeline()

    override fun startRecord(
        path: String,
        listener: RecordController.Listener?,
        tracks: RecordController.RecordTracks
    ) {
        timeline.reset()
        inner.startRecord(path, listener, tracks)
    }

    override fun startRecord(
        fd: FileDescriptor,
        listener: RecordController.Listener?,
        tracks: RecordController.RecordTracks
    ) {
        timeline.reset()
        inner.startRecord(fd, listener, tracks)
    }

    override fun pauseRecord() {
        // RootEncoder solo pausa si está grabando: llevamos la misma cuenta.
        timeline.onPause(
            TimeUtils.getCurrentTimeMicro(),
            isRecording = inner.getStatus() == RecordController.Status.RECORDING
        )
        inner.pauseRecord()
    }

    override fun resumeRecord() {
        if (inner.getStatus() == RecordController.Status.PAUSED) {
            timeline.onResume(TimeUtils.getCurrentTimeMicro())
        }
        inner.resumeRecord()
    }

    override fun recordVideo(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (timeline.accept(PauseTimeline.Track.VIDEO, info.presentationTimeUs)) {
            inner.recordVideo(buffer, info)
        }
    }

    override fun recordAudio(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (timeline.accept(PauseTimeline.Track.AUDIO, info.presentationTimeUs)) {
            inner.recordAudio(buffer, info)
        }
    }
}
