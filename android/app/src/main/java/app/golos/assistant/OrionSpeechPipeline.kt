package app.golos.assistant

/**
 * Voice-activity detection and audio buffering, pure Kotlin and unit-testable.
 *
 * The background standby phase runs this VAD on raw microphone frames and does
 * NOT use SpeechRecognizer at all. The Android recognizer plays a short audio cue
 * every time a session starts, which was heard as endless beeping. With the VAD
 * in standby the cue is gone; a recognition session is only opened once the user
 * actually starts speaking, when the cue is masked by their own voice.
 */
class VadController(
    private val frameMillis: Int = FRAME_MILLIS,
    initialNoiseFloor: Int = DEFAULT_NOISE_FLOOR,
) {
    enum class Decision { ONSET, CONTINUE, SILENCE, END }

    var noiseFloor: Double = initialNoiseFloor.toDouble()
        private set

    var speechActive: Boolean = false
        private set

    private var aboveRun = 0
    private var belowRun = 0

    fun threshold(): Int =
        maxOf(MIN_THRESHOLD, (noiseFloor * THRESHOLD_FACTOR).toInt())

    fun onFrame(rms: Int): Decision {
        val threshold = threshold()
        return if (rms >= threshold) {
            aboveRun += 1
            belowRun = 0
            when {
                !speechActive && aboveRun >= onsetFrames() -> {
                    speechActive = true
                    Decision.ONSET
                }
                else -> Decision.CONTINUE
            }
        } else {
            // Adapt the noise floor only while it is quiet, so speech never drags it up.
            noiseFloor = noiseFloor * NOISE_DECAY + rms * (1 - NOISE_DECAY)
            belowRun += 1
            aboveRun = 0
            when {
                speechActive && belowRun >= endFrames() -> {
                    speechActive = false
                    Decision.END
                }
                else -> Decision.SILENCE
            }
        }
    }

    fun reset() {
        aboveRun = 0
        belowRun = 0
        speechActive = false
    }

    private fun onsetFrames(): Int = maxOf(1, ONSET_MILLIS / frameMillis)
    private fun endFrames(): Int = maxOf(1, END_SILENCE_MILLIS / frameMillis)

    companion object {
        const val FRAME_MILLIS = 20
        const val DEFAULT_NOISE_FLOOR = 300
        const val MIN_THRESHOLD = 900
        const val THRESHOLD_FACTOR = 3.0
        const val NOISE_DECAY = 0.98
        const val ONSET_MILLIS = 90
        const val END_SILENCE_MILLIS = 1_400
    }
}

/** Fixed-capacity ring buffer holding the most recent PCM bytes. */
class RingAudioBuffer(private val capacityBytes: Int) {
    private val data = ByteArray(capacityBytes)
    private var head = 0
    private var size = 0

    @Synchronized
    fun append(chunk: ByteArray) {
        if (chunk.size >= capacityBytes) {
            chunk.copyInto(data, 0, chunk.size - capacityBytes, chunk.size)
            head = 0
            size = capacityBytes
            return
        }
        val first = minOf(chunk.size, capacityBytes - head)
        chunk.copyInto(data, head, 0, first)
        if (first < chunk.size) chunk.copyInto(data, 0, first, chunk.size)
        head = (head + chunk.size) % capacityBytes
        size = minOf(capacityBytes, size + chunk.size)
    }

    /** Copies buffered bytes into [target] in chronological order (oldest first). */
    @Synchronized
    fun drain(target: ByteArray): Int {
        val count = minOf(size, target.size)
        if (count == 0) return 0
        val start = (head - size).mod(capacityBytes)
        val first = minOf(count, capacityBytes - start)
        data.copyInto(target, 0, start, start + first)
        if (first < count) data.copyInto(target, first, 0, count - first)
        return count
    }

    @Synchronized
    fun sizeBytes(): Int = size

    @Synchronized
    fun clear() {
        head = 0
        size = 0
    }
}

object AudioFormatSpec {
    const val SAMPLE_RATE = 16_000
    const val CHANNELS = 1
    const val FRAME_SAMPLES = SAMPLE_RATE / 1000 * VadController.FRAME_MILLIS
    const val FRAME_BYTES = FRAME_SAMPLES * 2
    const val RING_MILLIS = 3_000
    const val RING_BYTES = SAMPLE_RATE * 2 * RING_MILLIS / 1000
    const val MAX_SPEECH_MILLIS = 15_000
    const val MIN_SPEECH_MILLIS = 350

    /** RMS of a 16-bit PCM frame as a plain Int, for the VAD. */
    fun frameRms(pcm: ByteArray, bytes: Int): Int {
        if (bytes <= 1) return 0
        var sum = 0L
        var count = 0
        var index = 0
        while (index + 1 < bytes) {
            val low = pcm[index].toInt() and 0xFF
            val high = pcm[index + 1].toInt()
            val sample = (high shl 8) or low
            sum += sample.toLong() * sample
            count += 1
            index += 2
        }
        if (count == 0) return 0
        return kotlin.math.sqrt(sum / count.toDouble()).toInt()
    }
}
