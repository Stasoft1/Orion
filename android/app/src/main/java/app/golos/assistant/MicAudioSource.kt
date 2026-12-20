package app.golos.assistant

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import java.io.OutputStream

/**
 * Owns the microphone for the background service.
 *
 * Standby phase: reads raw PCM and runs [VadController]. No SpeechRecognizer is
 * involved, so the recognition service never starts a session and never plays its
 * audio cue while idle — that cue was the beeping.
 *
 * On speech onset it opens a pipe, hands the read end to the service (which feeds
 * it to SpeechRecognizer through [android.speech.RecognizerIntent.EXTRA_AUDIO_SOURCE])
 * and streams the pre-speech ring buffer plus live audio into the pipe, so the wake
 * word at the start of the utterance is not lost.
 */
class MicAudioSource(private val context: Context) {

    interface Listener {
        /** Called on the audio thread; the service opens a recognition session. */
        fun onSpeechStart(readEnd: ParcelFileDescriptor)

        /** Called on the audio thread once the utterance finished. */
        fun onSpeechEnd()
    }

    private val vad = VadController()
    private val ring = RingAudioBuffer(AudioFormatSpec.RING_BYTES)
    private val frame = ByteArray(AudioFormatSpec.FRAME_BYTES)
    private val ringCopy = ByteArray(AudioFormatSpec.RING_BYTES)

    private var record: AudioRecord? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    private var writeStream: OutputStream? = null

    @Volatile
    private var writeDescriptor: ParcelFileDescriptor? = null

    @Volatile
    private var streaming = false

    @Volatile
    private var speechStartedAt = 0L

    @Volatile
    var pausedForForeground: Boolean = false
        private set

    @Volatile
    var lastSpeechRms: Int = 0
        private set

    fun start(listener: Listener) {
        if (running) return
        running = true
        val worker = Thread({ loop(listener) }, "orion-mic-vad")
        worker.priority = Thread.MIN_PRIORITY + 1
        thread = worker
        worker.start()
    }

    fun stop() {
        running = false
        endStream()
        try {
            record?.stop()
        } catch (_: Exception) {
        }
        try {
            record?.release()
        } catch (_: Exception) {
        }
        record = null
        thread?.interrupt()
        thread = null
        vad.reset()
        ring.clear()
    }

    private fun openRecord(): AudioRecord? {
        record?.let { return it }
        val minimum = AudioRecord.getMinBufferSize(
            AudioFormatSpec.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minimum, AudioFormatSpec.FRAME_BYTES * 8)
        val created = try {
            @SuppressLint("MissingPermission")
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                AudioFormatSpec.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (_: Exception) {
            return null
        }
        if (created.state != AudioRecord.STATE_INITIALIZED) {
            created.release()
            return null
        }
        created.startRecording()
        record = created
        return created
    }

    private fun releaseRecord() {
        try {
            record?.stop()
        } catch (_: Exception) {
        }
        try {
            record?.release()
        } catch (_: Exception) {
        }
        record = null
    }

    private fun loop(listener: Listener) {
        while (running) {
            if (pausedForForeground) {
                releaseRecord()
                SystemClock.sleep(250)
                continue
            }

            val recorder = openRecord() ?: run {
                SystemClock.sleep(1_000)
                return@run null
            } ?: continue

            val bytes = try {
                recorder.read(frame, 0, frame.size)
            } catch (_: Exception) {
                releaseRecord()
                continue
            }
            if (bytes <= 0) continue

            val rms = AudioFormatSpec.frameRms(frame, bytes)
            lastSpeechRms = rms

            if (!streaming) ring.append(frame.copyOf(bytes))

            when (vad.onFrame(rms)) {
                VadController.Decision.ONSET -> beginUtterance(listener, bytes)
                VadController.Decision.END -> endStream()
                else -> Unit
            }
        }
        releaseRecord()
    }

    private fun beginUtterance(listener: Listener, firstFrameBytes: Int) {
        speechStartedAt = SystemClock.elapsedRealtime()
        val pair = try {
            ParcelFileDescriptor.createPipe()
        } catch (_: Exception) {
            vad.reset()
            return
        }
        writeDescriptor = pair[1]
        streaming = true
        listener.onSpeechStart(pair[0])
        try {
            val stream = ParcelFileDescriptor.AutoCloseOutputStream(pair[1])
            writeStream = stream
            val buffered = ring.drain(ringCopy)
            if (buffered > 0) writeStreamSafe(stream, ringCopy, buffered)
            writeStreamSafe(stream, frame, firstFrameBytes)
        } catch (_: Exception) {
            endStream()
        }
    }

    private fun writeStreamSafe(stream: OutputStream, data: ByteArray, count: Int) {
        if (!streaming) return
        try {
            stream.write(data, 0, count)
        } catch (_: Exception) {
            streaming = false
        }
    }

    /** Closes the write end; the recognizer finalizes the utterance on stream close. */
    private fun endStream() {
        streaming = false
        try {
            writeStream?.flush()
        } catch (_: Exception) {
        }
        try {
            writeStream?.close()
        } catch (_: Exception) {
        }
        writeStream = null
        writeDescriptor = null
    }

    fun endUtterance() {
        endStream()
        val spokenFor = SystemClock.elapsedRealtime() - speechStartedAt
        if (spokenFor < AudioFormatSpec.MIN_SPEECH_MILLIS) vad.reset()
    }
}
