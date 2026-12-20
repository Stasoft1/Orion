package app.golos.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordDetectorTest {

    @Test fun wakePhraseWithSeparateCommand() {
        val hit = WakeWordDetector.detect("эй, Орион")!!
        assertNull(hit.command)
        assertEquals("эй орион", hit.variant)
    }

    @Test fun commandInTheSameUtteranceIsExtracted() {
        val hit = WakeWordDetector.detect("Эй, Орион, позвони маме")!!
        assertEquals("позвони маме", hit.command)
    }

    @Test fun commandWithoutSeparatorStillExtracted() {
        assertEquals("открой контакты", WakeWordDetector.detect("эй орион открой контакты")!!.command)
    }

    @Test fun okVariantIsAccepted() {
        assertEquals("включи фонарик", WakeWordDetector.detect("Окей Орион включи фонарик")!!.command)
    }

    @Test fun punctuationAndYoAreNormalized() {
        assertEquals("который час", WakeWordDetector.detect("Ёй, ОРИОН!!! который час")!!.command)
    }

    @Test fun bareNameTriggersCaptureMode() {
        val hit = WakeWordDetector.detect("Орион")!!
        assertNull(hit.command)
    }

    @Test fun unrelatedSpeechIsIgnored() {
        assertNull(WakeWordDetector.detect("какая сегодня погода в Москве"))
        assertNull(WakeWordDetector.detect(""))
        assertNull(WakeWordDetector.detect("   "))
    }

    @Test fun nameInsideAnotherWordDoesNotTrigger() {
        assertNull(WakeWordDetector.detect("орионовый парк"))
    }

    @Test fun fillerWordsAreStrippedFromCommand() {
        assertEquals("позвони маме", WakeWordDetector.detect("эй орион, пожалуйста, позвони маме")!!.command)
    }

    @Test fun latinSpellingIsAccepted() {
        assertEquals("what time is it", WakeWordDetector.detect("hey orion what time is it")!!.command)
    }

    @Test fun emptyCommandAfterStrippingFallsBackToCapture() {
        assertNull(WakeWordDetector.detect("эй орион, пожалуйста")!!.command)
    }

    @Test fun repeatedMentionsUseTheFirstOccurrence() {
        assertEquals("стоп", WakeWordDetector.detect("орион, орион, стоп")!!.command)
    }
}
