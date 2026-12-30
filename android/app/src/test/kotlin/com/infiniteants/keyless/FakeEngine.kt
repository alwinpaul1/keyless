package com.infiniteants.keyless

import com.infiniteants.keyless.speech.Native
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(value = Native::class, isInAndroidSdk = false)
class FakeEngine {
    private class Dictation(val lang: String) {
        @Volatile var audio = FloatArray(0)

        fun words(): String {
            val out = mutableListOf<String>()
            var last = 0f
            var run = 0
            for (sample in audio) {
                run = if (sample == last) run + 1 else 1
                last = sample
                if (sample != 0f && run % RATE == 1) out += if (languageOf(sample) == lang) lang else "?"
            }
            return out.joinToString(" ")
        }
    }

    companion object {
        const val RATE = 16_000
        private val LANGUAGES = listOf("en", "ru", "uk")

        fun voice(lang: String) = (LANGUAGES.indexOf(lang) + 1) / 100f
        fun softVoice(lang: String) = -voice(lang)
        private fun languageOf(sample: Float) = LANGUAGES[(abs(sample) * 100).roundToInt() - 1]

        private var started = 0L
        private val open = ConcurrentHashMap<Long, Dictation>()
        val running get() = open.size

        fun reset() {
            open.clear()
        }

        @JvmStatic @Implementation fun __staticInitializer__() = Unit
        @JvmStatic @Implementation fun pinThread() = 1
        @JvmStatic @Implementation fun load(asr: String, vad: String, para: String?, threads: Int) = 1L
        @JvmStatic @Implementation fun free(engine: Long) = Unit
        @JvmStatic @Implementation fun loadDetector(model: String, vad: String, threads: Int) = 2L
        @JvmStatic @Implementation fun freeDetector(detector: Long) = Unit

        @JvmStatic @Implementation fun start(engine: Long, lang: String, words: Array<String>, beam: Int, live: Boolean): Long {
            open[++started] = Dictation(lang)
            return started
        }

        @JvmStatic @Implementation fun push(dictation: Long, pcm: FloatArray, n: Int): String {
            val d = open.getValue(dictation)
            d.audio += pcm
            return d.words()
        }

        @JvmStatic @Implementation fun quiet(dictation: Long): Float {
            val audio = open.getValue(dictation).audio
            val lastWord = audio.indexOfLast { it > 0 }
            return (audio.size - 1 - lastWord) / RATE.toFloat()
        }

        @JvmStatic @Implementation fun finish(dictation: Long) = open.remove(dictation)!!.words()
        @JvmStatic @Implementation fun cancel(dictation: Long) { open.remove(dictation)!! }
    }
}
