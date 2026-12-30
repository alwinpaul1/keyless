package com.infiniteants.keyless

import com.infiniteants.keyless.speech.Speech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePickTest : DictationTest() {
    @Test fun wordsShowBeforeTheLanguageIsCertain() {
        take("en", "ru").say("en", .5)
        assertEquals(listOf("en"), shown)
    }

    @Test fun aTakeStartsInTheLanguageLastSpoken() {
        lastDictationWasIn("ru")
        take("en", "ru").say("ru", .5)
        assertEquals(listOf("ru"), shown)
    }

    @Test fun nothingWrongIsShownWhenNoTickedLanguageWasSpokenBefore() {
        lastDictationWasIn("uk")
        val t = take("en", "ru")
        t.say("ru", .5)
        assertEquals(emptyList<String>(), shown)
        t.say("ru", .5)
        assertEquals(listOf("ru"), shown)
    }

    @Test fun aSilentTakeDoesNotCountAsTheLanguageLastSpoken() {
        val silent = take("ru", "uk")
        silent.pause(3)
        assertEquals("", silent.end())
        take("ru", "uk").say("uk", .5)
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun aWrongGuessIsReplacedWithinOneSecond() {
        val t = take("en", "ru")
        t.say("ru", 1)
        assertEquals("ru", shown.last())
        t.say("ru", 4)
        assertEquals(words("ru", 5), t.end())
    }

    @Test fun aRightGuessIsTranscribedOnce() {
        val t = take("en", "ru")
        t.say("en", 6)
        assertEquals(words("en", 6), t.end())
        assertEquals(listOf("en"), FakeEngine.started)
    }

    @Test fun aTakeOfTwoSecondsGetsItsLanguage() {
        val t = take("en", "ru")
        t.say("ru", 2)
        assertEquals("ru ru", t.end())
    }

    @Test fun oneWrongAnswerSwitchesNothing() {
        FakeEngine.misheardAs += listOf("en", "ru", "en", "ru", "en")
        take("en", "ru").say("en", 3)
        assertEquals(listOf("en"), FakeEngine.started)
    }

    @Test fun aWrongSwitchIsPutRight() {
        FakeEngine.misheardAs += listOf("uk", "uk", "uk", "uk")
        val t = take("en", "ru", "uk")
        t.say("ru", 5)
        assertTrue("uk" in FakeEngine.started)
        assertEquals(words("ru", 5), t.end())
    }

    @Test fun aCertainAnswerAfterFourSecondsIsEnough() {
        FakeEngine.misheardAs += List(6) { "en" }
        val t = take("en", "ru")
        t.say("ru", 6)
        assertEquals(words("ru", 6), t.end())
    }

    @Test fun anUncertainWrongAnswerAfterFourSecondsSwitchesNothing() {
        FakeEngine.certainty = .5f
        FakeEngine.misheardAs += List(6) { "en" } + "ru"
        take("en", "ru").say("en", 12)
        assertEquals(listOf("en"), FakeEngine.started)
    }

    @Test fun aNarrowLeadNeedsMoreThanTwoSecondsOfSpeech() {
        FakeEngine.lead = .6f
        val short = take("en", "ru")
        short.say("ru", 2)
        assertEquals("? ?", short.end())
        val long = take("en", "ru")
        long.say("ru", 4)
        assertEquals(words("ru", 4), long.end())
    }

    @Test fun askingStopsAfterFourSecondsWhenCertain() {
        take("en", "ru").say("en", 12)
        assertEquals(4f, FakeEngine.askedAfter.last(), .1f)
    }

    @Test fun askingStopsAfterEightSecondsWhenUncertain() {
        FakeEngine.certainty = .5f
        take("en", "ru").say("en", 12)
        assertEquals(8f, FakeEngine.askedAfter.last(), .1f)
    }

    @Test fun aLongSilenceBeforeTheFirstWordIsLeftOut() {
        val t = take("en", "ru")
        t.pause(60)
        assertEquals(emptyList<Float>(), FakeEngine.askedAfter)
        t.say("en", 1)
        assertTrue(FakeEngine.askedAfter.max() <= 3.1f)
        assertEquals("en", t.end())
    }

    @Test fun oneTickedLanguageNeedsNoDetector() {
        FakeEngine.detectorFails = true
        val t = take("en")
        t.say("en", 3)
        t.pause(.5)
        t.say("en", 5)
        assertEquals(words("en", 8), t.end())
        assertEquals(emptyList<Float>(), FakeEngine.askedAfter)
    }

    @Test fun aCancelledTakeIsLetGo() {
        val t = take("en", "ru")
        t.say("en", 1)
        Speech.cancel(t)
        settle()
        assertEquals(0, FakeEngine.running)
    }
}
