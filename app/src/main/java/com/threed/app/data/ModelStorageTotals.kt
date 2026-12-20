package com.threed.app.data

import com.threed.app.data.db.ExtractedModelEntity
import java.io.File

/** A single filesystem-backed snapshot for the settings storage indicator. */
data class ModelStorageTotals(val modelCount: Int, val bytes: Long)

/**
 * Counts only model files that still exist and sums their current lengths,
 * rather than stale Room rows or the size recorded when they were saved.
 */
internal object ModelStorageTotalsRule {

    fun from(
        models: List<ExtractedModelEntity>,
        fileLength: (String) -> Long? = { path ->
            File(path).takeIf { it.isFile }?.length()
        }
    ): ModelStorageTotals {
        val lengths = models.mapNotNull { model ->
            fileLength(model.filePath)?.takeIf { it >= 0L }
        }
        return ModelStorageTotals(
            modelCount = lengths.size,
            bytes = lengths.sum()
        )
    }
}
