package dev.kaleve.vernissage.core

import java.io.IOException
import java.io.Reader

/** Far above the largest honest message, two long drawings at once. */
const val MAX_LINE = 4_000_000

/**
 * The lines of a peer's stream. Anyone on the Wi-Fi can connect, and readLine would
 * buffer a line that never ends until the app runs out of memory.
 */
fun Reader.boundedLines(max: Int = MAX_LINE): Sequence<String> = sequence {
    val line = StringBuilder()
    while (true) {
        val c = read()
        if (c < 0) break
        if (c == '\n'.code) { yield(line.toString()); line.setLength(0) }
        else if (line.length < max) line.append(c.toChar())
        else throw IOException("line over $max characters")
    }
}
