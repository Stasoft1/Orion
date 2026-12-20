package app.golos.assistant

import org.junit.Assert.*
import org.junit.Test

class VoiceExecutionGateTest {
    private val enabled = VoiceExecutionSettings(executeAfterPause = true, pauseMillis = 1500L)

    @Test fun disabledByDefault() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        assertFalse(VoiceExecutionSettings().executeAfterPause)
        assertNull(gate.onFinalResult(1, "позвони маме", VoiceExecutionSettings(), 0))
        assertNull(gate.consume(1, 99_999))
    }

    @Test fun waitsForFinalResultNotMerelySessionStartOrSilence() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        assertNull(gate.consume(1, 99_999))
    }

    @Test fun runsOnceOnlyAfterDelay() {
        val gate = VoiceExecutionGate()
        gate.beginSession(10)
        val pending = gate.onFinalResult(10, "  позвони маме  ", enabled, 1000)!!
        assertEquals(2500L, pending.dueAtMillis)
        assertNull(gate.consume(10, 2499))
        assertEquals("позвони маме", gate.consume(10, 2500))
        assertNull(gate.consume(10, 3000))
    }

    @Test fun duplicateFinalCallbackCannotScheduleSecondCall() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        gate.onFinalResult(1, "позвони маме", enabled, 0)
        assertNull(gate.onFinalResult(1, "позвони маме", enabled, 50))
        assertEquals("позвони маме", gate.consume(1, 1500))
        assertNull(gate.onFinalResult(1, "позвони маме", enabled, 2000))
        assertNull(gate.consume(1, 9999))
    }

    @Test fun cancelBlocksPendingAction() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        gate.onFinalResult(1, "позвони маме", enabled, 0)
        gate.cancel()
        assertNull(gate.consume(1, 5000))
    }

    @Test fun cancelAlsoBlocksLateFinalCallback() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        gate.cancel() // edit, cancel, recognition error, manual send, or leaving the screen
        assertNull(gate.onFinalResult(1, "позвони маме", enabled, 0))
        assertNull(gate.consume(1, 5000))
    }

    @Test fun newMicrophoneSessionReplacesOldCountdown() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        gate.onFinalResult(1, "позвони маме", enabled, 0)
        gate.beginSession(2)
        assertNull(gate.consume(1, 5000))
        assertNull(gate.onFinalResult(1, "позвони маме", enabled, 0))
        gate.onFinalResult(2, "открой контакты", enabled, 100)
        assertEquals("открой контакты", gate.consume(2, 1600))
    }

    @Test fun blankResultDoesNotExecute() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        assertNull(gate.onFinalResult(1, " \n ", enabled, 0))
        assertNull(gate.consume(1, 5000))
    }

    @Test fun repeatedPhraseMayBeExplicitlySpokenInANewSession() {
        val gate = VoiceExecutionGate()
        gate.beginSession(1)
        gate.onFinalResult(1, "который час", enabled, 0)
        assertEquals("который час", gate.consume(1, 1500))
        gate.beginSession(2)
        gate.onFinalResult(2, "который час", enabled, 3000)
        assertEquals("который час", gate.consume(2, 4500))
    }

    @Test fun delayOptionsAreRespected() {
        VoiceExecutionSettings.PAUSE_OPTIONS.forEach { delay ->
            val gate = VoiceExecutionGate()
            gate.beginSession(delay)
            val result = gate.onFinalResult(delay, "открой контакты", enabled.copy(pauseMillis = delay), 10)!!
            assertEquals(10 + delay, result.dueAtMillis)
        }
    }

    @Test fun invalidSavedDelayFallsBackToSafeDefault() {
        assertEquals(1500L, enabled.copy(pauseMillis = -1).validated().pauseMillis)
        assertEquals(1500L, enabled.copy(pauseMillis = Long.MAX_VALUE).validated().pauseMillis)
    }

    @Test fun wrongSessionCannotConsumeCommand() {
        val gate = VoiceExecutionGate()
        gate.beginSession(2)
        gate.onFinalResult(2, "позвони маме", enabled, 0)
        assertNull(gate.consume(1, 3000))
        assertEquals("позвони маме", gate.consume(2, 3000))
    }
}
