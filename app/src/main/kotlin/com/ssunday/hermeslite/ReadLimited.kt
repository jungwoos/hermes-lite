package com.ssunday.hermeslite

import java.io.InputStream

/** Reads up to [limit] bytes (API 26-safe stand-in for readNBytes, which needs API 33). */
fun InputStream.readUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var left = limit
    while (left > 0) {
        val n = read(buf, 0, minOf(buf.size, left))
        if (n < 0) break
        out.write(buf, 0, n)
        left -= n
    }
    return out.toByteArray()
}
