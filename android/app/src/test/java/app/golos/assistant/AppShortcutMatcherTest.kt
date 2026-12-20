package app.golos.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppShortcutMatcherTest {

    @Test fun mapsSlotMatchesCardPhrase() {
        assertEquals("maps", AppShortcuts.match("открой карты")?.key)
        assertEquals("maps", AppShortcuts.match("запусти навигатор")?.key)
        assertEquals("maps", AppShortcuts.match("маршрут домой")?.key)
    }

    @Test fun musicSlotMatchesMusicPhrase() {
        assertEquals("music", AppShortcuts.match("включи музыку")?.key)
        assertEquals("music", AppShortcuts.match("открой плеер")?.key)
    }

    @Test fun notesWinOverRemindersForNotePhrases() {
        assertEquals("notes", AppShortcuts.match("запиши заметку")?.key)
        assertEquals("notes", AppShortcuts.match("открой заметки")?.key)
    }

    @Test fun reminderPhrasesPointToCalendarSlot() {
        assertEquals("reminders", AppShortcuts.match("напомни про встречу")?.key)
        assertEquals("reminders", AppShortcuts.match("открой календарь")?.key)
    }

    @Test fun weatherSlotMatchesWeatherPhrase() {
        assertEquals("weather", AppShortcuts.match("какая погода")?.key)
    }

    @Test fun deviceCommandsAreNeverHijacked() {
        assertNull(AppShortcuts.match("позвони маме"))
        assertNull(AppShortcuts.match("включи фонарик"))
        assertNull(AppShortcuts.match("поставь будильник на 7:30"))
        assertNull(AppShortcuts.match("сделай громче"))
        assertNull(AppShortcuts.match("найди погоду в москве"))
    }

    @Test fun unrelatedPhraseHasNoSlot() {
        assertNull(AppShortcuts.match("сколько времени"))
        assertNull(AppShortcuts.match(""))
    }

    @Test fun boundariesAndNormalizationAreRespected() {
        assertEquals("music", AppShortcuts.match("Музыка!")?.key)
        assertNull(AppShortcuts.match("музыковедение"))
    }
}
