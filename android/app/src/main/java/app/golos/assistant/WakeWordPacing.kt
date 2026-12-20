package app.golos.assistant

import java.util.Locale

/**
 * Pure pacing/anti-echo logic for the background wake-word loop.
 *
 * The Android recognizer plays its own audio cue every time it starts listening.
 * Restarting it every few hundred milliseconds therefore sounds like endless
 * beeping. Three separate causes existed and are handled here:
 *
 *  1. Fast standby restart loop             -> minimum restart interval + jitter
 *  2. TTS output feeding back into the mic  -> echo guard, mic stopped while TTS talks
 *  3. Persistent recognizer errors          -> circuit breaker pauses the whole loop
 */
class WakeWordPacing(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val restartTimes = ArrayDeque<Long>()

    @Volatile
    private var circuitOpenUntil = 0L

    @Volatile
    private var lastSpoken = ""

    /** Milliseconds until the loop may restart; also records this restart attempt. */
    fun registerRestart(baseMillis: Long): Long {
        val now = clock()
        prune(now)

        if (now < circuitOpenUntil) return circuitOpenUntil - now

        restartTimes.addLast(now)
        if (restartTimes.size >= MAX_RESTARTS_PER_WINDOW) {
            circuitOpenUntil = now + CIRCUIT_BREAKER_PAUSE
            restartTimes.clear()
            return CIRCUIT_BREAKER_PAUSE
        }

        val jitter = if (baseMillis > 0) now % JITTER_MILLIS else 0L
        return (baseMillis + jitter).coerceAtLeast(MIN_RESTART_MILLIS)
    }

    fun circuitOpen(): Boolean = clock() < circuitOpenUntil

    fun circuitRemaining(): Long = (circuitOpenUntil - clock()).coerceAtLeast(0L)

    fun recordSpoken(text: String) {
        lastSpoken = text.trim()
    }

    fun clearSpoken() {
        lastSpoken = ""
    }

    /**
     * True when the recognized text is the assistant's own TTS output reflected
     * through the speaker back into the microphone. Such text must never be
     * treated as a wake word nor executed as a command.
     */
    fun isEcho(text: String): Boolean {
        if (lastSpoken.isBlank()) return false
        val heard = normalize(text)
        if (heard.length < MIN_ECHO_LENGTH) return false
        val spoken = normalize(lastSpoken)
        if (heard == spoken || heard.contains(spoken) || spoken.contains(heard)) return true

        val heardWords = heard.split(' ').filter { it.length > 1 }
        val spokenWords = spoken.split(' ').filter { it.length > 1 }
        if (heardWords.isEmpty() || spokenWords.isEmpty()) return false
        val overlap = heardWords.intersect(spokenWords.toSet()).size
        val ratio = overlap.toDouble() / maxOf(heardWords.size, spokenWords.size).toDouble()
        return ratio >= ECHO_WORD_RATIO
    }

    /** Wake words must not re-trigger while our own confirmation is still fresh. */
    fun inEchoGuardWindow(): Boolean = lastSpoken.isNotBlank()

    fun resetForNewUtterance() {
        lastSpoken = ""
    }

    private fun prune(now: Long) {
        while (restartTimes.isNotEmpty() && now - restartTimes.first() > RESTART_WINDOW) {
            restartTimes.removeFirst()
        }
    }

    companion object {
        const val MIN_RESTART_MILLIS = 1_200L
        const val JITTER_MILLIS = 700L
        const val RESTART_WINDOW = 12_000L
        const val MAX_RESTARTS_PER_WINDOW = 8
        const val CIRCUIT_BREAKER_PAUSE = 20_000L
        const val MIN_ECHO_LENGTH = 3
        const val ECHO_WORD_RATIO = 0.7

        internal fun normalize(value: String): String =
            value.lowercase(Locale.forLanguageTag("ru"))
                .replace('ё', 'е')
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
