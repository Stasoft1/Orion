package app.golos.assistant

/** Pure Kotlin policy: a final speech result may be consumed once, after a cancellable delay. */
data class VoiceExecutionSettings(
    val executeAfterPause: Boolean = false,
    val pauseMillis: Long = DEFAULT_PAUSE_MILLIS,
) {
    fun validated(): VoiceExecutionSettings = copy(
        pauseMillis = if (pauseMillis in PAUSE_OPTIONS) pauseMillis else DEFAULT_PAUSE_MILLIS,
    )

    companion object {
        const val DEFAULT_PAUSE_MILLIS = 1500L
        val PAUSE_OPTIONS = listOf(1000L, 1500L, 2000L, 3000L)
    }
}

data class PendingVoiceExecution(
    val sessionId: Long,
    val text: String,
    val dueAtMillis: Long,
)

class VoiceExecutionGate {
    private var activeSession: Long? = null
    private var finalReceived = false
    private var pending: PendingVoiceExecution? = null

    fun beginSession(sessionId: Long) {
        activeSession = sessionId
        finalReceived = false
        pending = null
    }

    /** Only call with SpeechRecognizer.onResults; partial hypotheses must never be executed. */
    fun onFinalResult(
        sessionId: Long,
        text: String,
        settings: VoiceExecutionSettings,
        nowMillis: Long,
    ): PendingVoiceExecution? {
        if (sessionId != activeSession || finalReceived) return null
        finalReceived = true
        val cleanText = text.trim()
        val validated = settings.validated()
        if (!validated.executeAfterPause || cleanText.isEmpty()) return null

        return PendingVoiceExecution(
            sessionId = sessionId,
            text = cleanText,
            dueAtMillis = nowMillis + validated.pauseMillis,
        ).also { pending = it }
    }

    fun consume(sessionId: Long, nowMillis: Long): String? {
        val candidate = pending ?: return null
        if (candidate.sessionId != sessionId || sessionId != activeSession) return null
        if (nowMillis < candidate.dueAtMillis) return null
        pending = null
        activeSession = null
        return candidate.text
    }

    /** Invalidates timers AND late final-result callbacks for the cancelled session. */
    fun cancel() {
        pending = null
        activeSession = null
        finalReceived = true
    }
}
