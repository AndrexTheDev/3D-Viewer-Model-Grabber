package com.threed.app.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSizeLimitTest {

    @Test
    fun `zero and negative settings mean unlimited`() {
        assertEquals(0L, ModelSizeLimit.maxBytes(0))
        assertEquals(0L, ModelSizeLimit.maxBytes(-1))
        assertFalse(ModelSizeLimit.exceeds(Long.MAX_VALUE, 0))
        assertFalse(ModelSizeLimit.exceeds(Long.MAX_VALUE, -1))
    }

    @Test
    fun `exact configured size is allowed`() {
        val limit = 10L * ModelSizeLimit.BYTES_PER_MEGABYTE
        assertEquals(limit, ModelSizeLimit.maxBytes(10))
        assertFalse(ModelSizeLimit.exceeds(limit, 10))
    }

    @Test
    fun `one byte over configured size is rejected`() {
        val limit = 10L * ModelSizeLimit.BYTES_PER_MEGABYTE
        assertTrue(ModelSizeLimit.exceeds(limit + 1, 10))
        assertFalse(ModelSizeLimit.exceeds(limit - 1, 10))
    }

    @Test
    fun `all repository ingestion paths enforce the same setting`() {
        val source = listOf(
            File("src/main/java/com/threed/app/data/ModelRepository.kt"),
            File("app/src/main/java/com/threed/app/data/ModelRepository.kt")
        ).first { it.isFile }.readText()

        assertTrue("Byte-array saves must check before writing", source.contains("enforceModelSize(bytes.size.toLong())"))
        assertTrue("Incoming JS bytes must check before staging", source.contains("stageIncoming(bytes"))
        assertTrue("File adoption must check before moving", source.contains("enforceModelSize(file.length())"))
        assertTrue("Staged/final files must check before parsing or repacking", source.contains("enforceFileSize(file)"))
        assertTrue("The network path must share the same MB conversion", source.contains("ModelSizeLimit.maxBytes(limits.maxModelSizeMb)"))

        val hook = listOf(
            File("src/main/assets/js/hooks.js"),
            File("app/src/main/assets/js/hooks.js")
        ).first { it.isFile }.readText()
        val bridgeSource = listOf(
            File("src/main/java/com/threed/app/extraction/JsBridge.kt"),
            File("app/src/main/java/com/threed/app/extraction/JsBridge.kt")
        ).first { it.isFile }.readText()
        val onModelDataStart = bridgeSource.indexOf("fun onModelData(")
        val onModelDataEnd = bridgeSource.indexOf("\n    /**", onModelDataStart)
        assertTrue("The direct JS path must reach the guarded staging API", onModelDataStart >= 0)
        assertTrue("onModelData must stage through the repository", onModelDataEnd > onModelDataStart)
        assertTrue(
            "The bridge path must stage bytes through the guarded repository entry point",
            bridgeSource.substring(onModelDataStart, onModelDataEnd).contains("repository.stageIncoming(bytes")
        )
        val bridgeCapCheck = hook.indexOf("if (size > MAX_BRIDGE_BYTES)")
        val directSend = hook.indexOf("bridge.onModelData(url, base64")
        assertTrue("The hook caps bridge payloads", bridgeCapCheck >= 0)
        assertTrue("Sub-cap payloads take the direct JS bridge route", directSend > bridgeCapCheck)
        assertTrue("Oversized JS saves need a localized size error", bridgeSource.contains("Kind.MODEL_TOO_LARGE"))
    }
}
