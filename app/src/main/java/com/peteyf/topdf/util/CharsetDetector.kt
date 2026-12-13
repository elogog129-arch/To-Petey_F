package com.peteyf.topdf.util

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object CharsetDetector {

    private const val SAMPLE_SIZE = 8192

    fun detect(stream: InputStream): Charset {
        stream.mark(SAMPLE_SIZE + 8)
        try {
            val sample = ByteArray(SAMPLE_SIZE)
            var len = 0
            while (len < sample.size) {
                val read = stream.read(sample, len, sample.size - len)
                if (read < 0) break
                len += read
            }
            val view = if (len > 0) sample.copyOf(len) else ByteArray(0)

            if (startsWith(view, 0xEF, 0xBB, 0xBF)) return Charsets.UTF_8
            if (startsWith(view, 0xFF, 0xFE)) return Charsets.UTF_16LE
            if (startsWith(view, 0xFE, 0xFF)) return Charsets.UTF_16BE

            return try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(view))
                Charsets.UTF_8
            } catch (e: CharacterCodingException) {
                Charsets.ISO_8859_1
            }
        } finally {
            stream.reset()
        }
    }

    private fun startsWith(bytes: ByteArray, vararg prefix: Int): Boolean {
        if (bytes.size < prefix.size) return false
        for (i in prefix.indices) {
            if (bytes[i] != prefix[i].toByte()) return false
        }
        return true
    }
}
