package com.infiniteants.keyless.speech

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** For tests on an emulator: files/test.raw (16 kHz mono s16le), if there, is heard instead of the microphone. */
internal object TestMic {
    fun clip(c: Context): ShortArray? {
        val f = File(c.filesDir, "test.raw")
        if (!f.exists()) return null
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return ShortArray(b.remaining()).also { b.get(it) }
    }
}
