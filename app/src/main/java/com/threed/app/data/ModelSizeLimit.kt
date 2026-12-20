package com.threed.app.data

/** Shared size-limit arithmetic for every model-ingestion path. */
object ModelSizeLimit {
    const val BYTES_PER_MEGABYTE = 1024L * 1024L

    /** Zero or negative means unlimited, matching the settings contract. */
    fun maxBytes(maxModelSizeMb: Int): Long =
        if (maxModelSizeMb <= 0) 0L else maxModelSizeMb.toLong() * BYTES_PER_MEGABYTE

    fun exceeds(actualBytes: Long, maxModelSizeMb: Int): Boolean {
        val maximum = maxBytes(maxModelSizeMb)
        return maximum > 0 && actualBytes > maximum
    }
}
