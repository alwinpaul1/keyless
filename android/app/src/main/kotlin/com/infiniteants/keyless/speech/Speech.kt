package com.infiniteants.keyless.speech

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.infiniteants.keyless.data.Settings

/**
 * Turns microphone audio into text. All of it happens on one thread of its own, in the order it was asked for, so
 * audio can come in while the model is still loading. Answers come back on the main thread.
 */
object Speech {
    private const val TAG = "Keyless"
    private const val RATE = 16_000
    private const val BEAM = 4

    /**
     * Audio heard before the language is picked. Of 200 English and Hindi recordings, 4 s told all apart and 3 s all
     * but 5. An unsure pick waits for more, up to the second length.
     */
    private const val DETECT_AFTER = 4 * RATE
    private const val DETECT_BY = 8 * RATE
    private const val SURE = .8f
    private const val PAUSE_SECONDS = 3f
    private const val NO_NEW_WORDS_SECONDS = 1.5f
    private const val BACKLOG = RATE / 4

    /** The model takes ~120 MB; it goes once nobody has dictated for this long. */
    private const val IDLE_MS = 5 * 60_000L

    class Result(val text: String, val lang: String, val seconds: Float)

    private val main = Handler(Looper.getMainLooper())
    private lateinit var work: Handler
    private var threads = 1

    // Only touched on the work thread.
    private var engine = 0L
    private var engineId: String? = null
    private var detector = 0L
    private var take: Take? = null

    fun init(c: Context) {
        val t = HandlerThread("keyless-speech", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
        work = Handler(t.looper)
        work.post { threads = Native.pinThread().coerceIn(1, 4) }
    }

    /** One recording, from the first tap to its text. Call from the main thread. */
    class Take(val words: List<String>, val onPreview: (String) -> Unit, val onPause: () -> Unit) {
        internal val candidates = Packs.usable()
        internal val live = Settings.livePreview
        internal var lang: String? = candidates.singleOrNull()
        internal var handle = 0L
        internal var held = FloatArray(0) // audio waiting for its language
        internal var heldNext = DETECT_AFTER
        internal var samples = 0L
        @Volatile internal var recorded = 0L
        internal var latestWords = ""
        internal var wordsAt = 0L
        internal var error: Throwable? = null
        internal var busyMs = 0L
        internal var shown = ""
        @Volatile internal var over = false
    }

    private val unload = Runnable {
        if (take == null) drop()
    }

    private fun drop() {
        if (engine != 0L) Native.free(engine)
        if (detector != 0L) Native.freeDetector(detector)
        engine = 0
        engineId = null
        detector = 0
    }

    /** Loads the likely model ahead of the first word. */
    fun warm() {
        work.post {
            try {
                if (take == null) engineFor(Packs.usable().first())
            } catch (e: Throwable) {
                Log.e(TAG, "cannot load the model", e)
            }
            rest()
        }
    }

    private fun rest() {
        work.removeCallbacks(unload)
        work.postDelayed(unload, IDLE_MS)
    }

    /** Lets go of a pack that is about to be deleted. */
    fun forget(pack: String) {
        work.post { if (take == null && engineId == pack) drop() }
    }

    private fun engineFor(lang: String): Long {
        val p = Packs.of(lang)
        if (engine != 0L && engineId == p.id) return engine
        val t = SystemClock.elapsedRealtime()
        if (engine != 0L) Native.free(engine)
        engine = 0
        engine = Native.load(Packs.model(p).path, Packs.asset("silero_vad.onnx").path, Packs.asset("tinypar.tpar").path, threads)
        engineId = p.id
        Log.i(TAG, "loaded ${p.id} in ${SystemClock.elapsedRealtime() - t} ms, $threads threads")
        return engine
    }

    fun begin(t: Take) {
        work.removeCallbacks(unload)
        work.post {
            take = t
            attempt(t) {
                val l = t.lang
                if (l != null) open(t, l)
                else if (detector == 0L) detector = Native.loadDetector(Packs.asset("tinylid.bin").path, Packs.asset("silero_vad.onnx").path, threads)
            }
        }
    }

    private fun open(t: Take, lang: String) {
        t.lang = lang
        t.handle = Native.start(engineFor(lang), lang, t.words.toTypedArray(), BEAM, t.live)
    }

    private inline fun attempt(t: Take, f: () -> Unit) {
        if (t.error != null) return
        try {
            f()
        } catch (e: Throwable) {
            Log.e(TAG, "dictation failed", e)
            t.error = e
        }
    }

    /** More audio. `pcm` belongs to the take from now on. */
    fun feed(t: Take, pcm: FloatArray) {
        if (t.over) return
        t.recorded += pcm.size
        work.post {
            if (take !== t) return@post
            t.samples += pcm.size
            attempt(t) {
                if (t.handle == 0L) {
                    t.held += pcm
                    if (t.held.size >= t.heldNext) decide(t, false)
                } else {
                    hear(t, pcm)
                }
            }
        }
    }

    private fun hear(t: Take, pcm: FloatArray) {
        val at = SystemClock.elapsedRealtime()
        val s = Native.push(t.handle, pcm, pcm.size)
        t.busyMs += SystemClock.elapsedRealtime() - at
        if (s != t.shown) {
            t.shown = s
            main.post { if (!t.over) t.onPreview(s) }
        }
        if (s != t.latestWords) {
            t.latestWords = s
            t.wordsAt = t.samples
        }
        if (paused(t)) main.post { if (!t.over) t.onPause() }
    }

    private fun paused(t: Take): Boolean {
        val upToDate = t.recorded - t.samples < BACKLOG
        val noNewWords = t.samples - t.wordsAt >= NO_NEW_WORDS_SECONDS * RATE
        return upToDate && noNewWords && Native.quiet(t.handle) >= PAUSE_SECONDS
    }

    /** Picks the language of the audio held so far and catches up on it. */
    private fun decide(t: Take, last: Boolean) {
        val p = FloatArray(1)
        val lang = Native.detect(detector, t.held, t.held.size, t.candidates.toTypedArray(), p)
        if (!last && (lang == null || (p[0] < SURE && t.held.size < DETECT_BY))) {
            t.heldNext = t.held.size + RATE
            return
        }
        if (lang == null) return // nobody spoke
        Log.i(TAG, "detected $lang (${p[0]})")
        open(t, lang)
        val pcm = t.held
        t.held = FloatArray(0)
        hear(t, pcm)
    }

    /** Ends the take. `done` gets its text (empty: nothing was said), or null when the engine failed. */
    fun end(t: Take, done: (Result?) -> Unit) {
        t.over = true
        work.post {
            val at = SystemClock.elapsedRealtime()
            var text = ""
            attempt(t) {
                if (t.handle == 0L && t.held.isNotEmpty()) decide(t, true)
                if (t.handle != 0L) {
                    val h = t.handle
                    t.handle = 0 // freed by finish, also when it throws
                    text = Native.finish(h)
                }
            }
            close(t)
            val s = t.samples.toFloat() / RATE
            Log.i(TAG, "%.1f s of audio: %d ms while listening, %d ms at the end".format(s, t.busyMs, SystemClock.elapsedRealtime() - at))
            val r = if (t.error == null) Result(text, t.lang ?: t.candidates.first(), s) else null
            main.post { done(r) }
        }
    }

    fun cancel(t: Take) {
        t.over = true
        work.post { close(t) }
    }

    private fun close(t: Take) {
        if (t.handle != 0L) Native.cancel(t.handle)
        t.handle = 0
        t.held = FloatArray(0)
        if (take === t) take = null
        rest()
    }
}
