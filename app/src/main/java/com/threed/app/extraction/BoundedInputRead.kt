package com.threed.app.extraction

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Reads at most [maxBytes] into memory, returning null if the stream exceeds it. */
internal object BoundedInputRead {

    fun read(
        input: InputStream,
        maxBytes: Long,
        bufferSize: Int = 64 * 1024
    ): ByteArray? {
        require(maxBytes >= 0) { "maxBytes must not be negative" }
        require(maxBytes <= Int.MAX_VALUE.toLong()) { "ByteArray limit exceeded" }
        require(bufferSize > 0) { "bufferSize must be positive" }

        val buffer = ByteArray(bufferSize)
        val output = ByteArrayOutputStream(minOf(maxBytes, bufferSize.toLong()).toInt())
        var total = 0L
        while (true) {
            val remaining = maxBytes - total
            // Read one byte beyond the boundary at most, so an oversized
            // response can be rejected without consuming or retaining it all.
            val requested = minOf(buffer.size.toLong(), remaining + 1).toInt()
            val count = input.read(buffer, 0, requested)
            if (count < 0) return output.toByteArray()
            if (count.toLong() > remaining) return null
            if (count == 0) {
                val single = input.read()
                if (single < 0) return output.toByteArray()
                if (total == maxBytes) return null
                output.write(single)
                total++
            } else {
                output.write(buffer, 0, count)
                total += count
            }
        }
    }
}
