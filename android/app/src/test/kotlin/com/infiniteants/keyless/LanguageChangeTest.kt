package com.infiniteants.keyless

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageChangeTest : DictationTest() {
    @Test fun aSentenceAfterAPauseMayBeInAnotherLanguage() {
        val t = take("en", "ru")
        t.say("en", 3)
        t.pause(.5)
        t.say("ru", 2)
        assertEquals("en en en ru ru", shown.last())
        assertEquals("en en en ru ru", t.end())
    }

    @Test fun theLanguageCanChangeMoreThanOnce() {
        val t = take("en", "ru", "uk")
        t.say("en", 3)
        t.pause(.5)
        t.say("ru", 3)
        t.pause(.5)
        t.say("uk", 2)
        t.pause(.5)
        t.say("en", 2)
        assertEquals("en en en ru ru ru uk uk en en", t.end())
    }

    @Test fun aChangeWithoutAPauseIsNotFollowed() {
        val t = take("en", "ru")
        t.say("en", 5)
        t.say("ru", 2)
        assertEquals("en en en en en ? ?", t.end())
    }

    @Test fun aPauseInOneLanguageChangesNothing() {
        val t = take("en", "ru")
        t.say("en", 3)
        t.pause(.5)
        t.say("en", 3)
        t.pause(.5)
        t.say("en", 2)
        assertEquals(words("en", 8), t.end())
        assertEquals(listOf("en"), FakeEngine.started)
    }

    @Test fun oneWrongAnswerInALaterSentenceSwitchesNothing() {
        val t = take("en", "ru")
        t.say("en", 3)
        t.pause(.5)
        FakeEngine.misheardAs += listOf("ru", "en", "ru", "en")
        t.say("en", 5)
        assertEquals(words("en", 8), t.end())
        assertEquals(listOf("en"), FakeEngine.started)
    }

    @Test fun aLongSilenceAfterOneWordDoesNotHideTheNextSentence() {
        val t = take("en", "ru")
        t.say("en", .3)
        t.pause(22)
        t.say("ru", 3)
        assertEquals("en ru ru ru", t.end())
    }

    @Test fun aClearLastWordGetsItsOwnLanguage() = assertEquals("en en en ru", lastWordInRussian(lead = .91f))

    @Test fun anUnclearLastWordStaysInTheLanguageBefore() = assertEquals("en en en ?", lastWordInRussian(lead = .85f))

    private fun lastWordInRussian(lead: Float): String? {
        val t = take("en", "ru")
        t.say("en", 3)
        t.pause(.5)
        FakeEngine.lead = lead
        t.say("ru", .5)
        return t.end()
    }
}
