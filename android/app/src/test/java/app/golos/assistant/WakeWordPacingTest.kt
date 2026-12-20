package app.golos.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordPacingTest {

    private fun pacing(start: Long = 0) = WakeWordPacing(clock = { start })

    @Test fun restartDelayIsNeverBelowMinimum() {
        val p = pacing(5_000)
        assertTrue(p.registerRestart(50L) >= WakeWordPacing.MIN_RESTART_MILLIS)
    }

    @Test fun jitterVariesConsecutiveDelays() {
        var now = 1_000L
        val p = WakeWordPacing(clock = { now })
        val first = p.registerRestart(1_200L)
        now += 100
        val second = p.registerRestart(1_200L)
        assertTrue(first != second)
    }

    @Test fun delaysStayWithinJitterWindow() {
        var now = 1_000L
        val p = WakeWordPacing(clock = { now })
        repeat(20) {
            // Space restarts past the window so the circuit breaker stays closed;
            // this test asserts jitter bounds, not the breaker.
            now += WakeWordPacing.RESTART_WINDOW + 1
            val delay = p.registerRestart(WakeWordPacing.MIN_RESTART_MILLIS)
            assertTrue(delay >= WakeWordPacing.MIN_RESTART_MILLIS)
            assertTrue(delay < WakeWordPacing.MIN_RESTART_MILLIS + WakeWordPacing.JITTER_MILLIS)
        }
    }

    @Test fun circuitBreakerOpensAfterTooManyRestarts() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        repeat(WakeWordPacing.MAX_RESTARTS_PER_WINDOW) {
            now += 300
            p.registerRestart(300)
        }
        now += 300
        val delay = p.registerRestart(300)
        assertTrue(p.circuitOpen())
        assertTrue(delay >= WakeWordPacing.CIRCUIT_BREAKER_PAUSE - 500)
    }

    @Test fun circuitBreakerClosesAfterPause() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        repeat(WakeWordPacing.MAX_RESTARTS_PER_WINDOW + 1) {
            now += 300
            p.registerRestart(300)
        }
        assertTrue(p.circuitOpen())
        now += WakeWordPacing.CIRCUIT_BREAKER_PAUSE + 1
        assertFalse(p.circuitOpen())
        assertTrue(p.registerRestart(300) >= WakeWordPacing.MIN_RESTART_MILLIS)
    }

    @Test fun breakerDelayIsReportedWhileOpen() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        repeat(WakeWordPacing.MAX_RESTARTS_PER_WINDOW + 1) {
            now += 100
            p.registerRestart(100)
        }
        val remaining = p.circuitRemaining()
        assertTrue(remaining > 0)
        assertEquals(remaining, p.registerRestart(100))
    }

    @Test fun healthyPaceNeverTripsBreaker() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        repeat(150) {
            now += 2_000
            p.registerRestart(1_500)
            assertFalse(p.circuitOpen())
        }
    }

    @Test fun slowDutyCycleNeverOpensBreaker() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        // The service idles for 3.6 s per cycle; run this for ten minutes.
        repeat(180) {
            now += 3_600
            val delay = p.registerRestart(3_600)
            assertFalse(p.circuitOpen())
            assertTrue(delay >= WakeWordPacing.MIN_RESTART_MILLIS)
        }
    }

    @Test fun rapidRestartBurstOpensBreakerThenRecovers() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        repeat(WakeWordPacing.MAX_RESTARTS_PER_WINDOW + 1) {
            now += 300
            p.registerRestart(300)
        }
        assertTrue(p.circuitOpen())
        now += WakeWordPacing.CIRCUIT_BREAKER_PAUSE + 1
        assertFalse(p.circuitOpen())
    }

    @Test fun breakerRecoversAndStaysQuietAfterwards() {
        var now = 0L
        val p = WakeWordPacing(clock = { now })
        repeat(WakeWordPacing.MAX_RESTARTS_PER_WINDOW + 1) {
            now += 300
            p.registerRestart(300)
        }
        now += WakeWordPacing.CIRCUIT_BREAKER_PAUSE + 1
        p.registerRestart(3_600)
        repeat(120) {
            now += 2_000
            p.registerRestart(3_600)
            assertFalse(p.circuitOpen())
        }
    }

    @Test fun identicalOwnSpeechIsEcho() {
        val p = pacing()
        p.recordSpoken("Слушаю")
        assertTrue(p.isEcho("слушаю"))
    }

    @Test fun longerEchoFragmentIsDetected() {
        val p = pacing()
        p.recordSpoken("Не услышал команду")
        assertTrue(p.isEcho("не услышал команду"))
        assertTrue(p.isEcho("я слышал не услышал команду"))
    }

    @Test fun realUserCommandIsNotEcho() {
        val p = pacing()
        p.recordSpoken("Слушаю")
        assertFalse(p.isEcho("позвони маме"))
        assertFalse(p.isEcho("открой карты"))
    }

    @Test fun highWordOverlapCountsAsEcho() {
        val p = pacing()
        p.recordSpoken("Сейчас плюс восемнадцать градусов облачность")
        assertTrue(p.isEcho("сейчас плюс восемнадцать градусов облачность вечером"))
    }

    @Test fun tooShortTextIsNeverEcho() {
        val p = pacing()
        p.recordSpoken("Слушаю")
        assertFalse(p.isEcho("эй"))
    }

    @Test fun emptySpokenHistoryDisablesGuard() {
        val p = pacing()
        assertFalse(p.isEcho("слушаю"))
    }

    @Test fun clearingHistoryReenablesDetection() {
        val p = pacing()
        p.recordSpoken("Слушаю")
        assertTrue(p.isEcho("слушаю"))
        p.clearSpoken()
        assertFalse(p.isEcho("слушаю"))
    }

    @Test fun echoGuardWindowTracksSpokenState() {
        val p = pacing()
        assertFalse(p.inEchoGuardWindow())
        p.recordSpoken("Готово")
        assertTrue(p.inEchoGuardWindow())
        p.resetForNewUtterance()
        assertFalse(p.inEchoGuardWindow())
    }
}
