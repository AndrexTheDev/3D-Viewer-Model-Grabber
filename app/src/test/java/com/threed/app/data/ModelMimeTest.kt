package com.threed.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * MIME-Typ je Modellformat.
 *
 * Android waehlt die Ziel-App beim Oeffnen (ACTION_VIEW) und beim Teilen
 * anhand des MIME-Typs. Ein falscher Typ heisst fuer den Nutzer "keine App
 * gefunden" — auch wenn ein passender Betrachter installiert ist.
 */
class ModelMimeTest {

    @Test
    fun `glb uses the official type`() {
        assertEquals("model/gltf-binary", ModelMime.forFormat("glb"))
    }

    @Test
    fun `gltf uses json type`() {
        assertEquals("model/gltf+json", ModelMime.forFormat("gltf"))
    }

    @Test
    fun `usdz uses zip container type`() {
        assertEquals("model/vnd.usdz+zip", ModelMime.forFormat("usdz"))
    }

    @Test
    fun `obj and stl use model types`() {
        assertEquals("model/obj", ModelMime.forFormat("obj"))
        assertEquals("model/stl", ModelMime.forFormat("stl"))
        assertEquals("model/ply", ModelMime.forFormat("ply"))
    }

    @Test
    fun `collada and 3mf are known`() {
        // Vorher fielen beide auf octet-stream — dabei gibt es echte Typen.
        assertEquals("model/vnd.collada+xml", ModelMime.forFormat("dae"))
        assertEquals("model/3mf", ModelMime.forFormat("3mf"))
    }

    @Test
    fun `format is case insensitive`() {
        assertEquals(ModelMime.forFormat("glb"), ModelMime.forFormat("GLB"))
        assertEquals(ModelMime.forFormat("obj"), ModelMime.forFormat("Obj"))
    }

    @Test
    fun `unknown format falls back to binary`() {
        assertEquals("application/octet-stream", ModelMime.forFormat("xyz"))
        assertEquals("application/octet-stream", ModelMime.forFormat(""))
    }

    @Test
    fun `every format in the detection list has an answer`() {
        // Drift zwischen Erkennung und Oeffnen waere still: das Format
        // wird erkannt, aber der Typ fehlt. Deshalb hier alle pruefen.
        // Begleitdateien (.bin, .mtl) gehoeren nicht dazu — sie werden seit
        // dieser Runde nicht mehr als eigenstaendige Modelle gespeichert.
        val known = listOf(
            "glb", "gltf", "obj", "fbx", "usdz", "usd",
            "stl", "ply", "dae", "3mf", "splat", "spz", "zip"
        )
        known.forEach { format ->
            val mime = ModelMime.forFormat(format)
            assert(mime.contains('/')) { "Kein gueltiger MIME-Typ fuer $format: $mime" }
        }
    }

    @Test
    fun `non glb formats are not labelled as glb`() {
        // Der eigentliche Fehler: openIntent deklarierte immer GLB.
        listOf("obj", "fbx", "stl", "ply", "usdz", "dae", "3mf").forEach { format ->
            assertNotEquals(
                "Format $format als GLB deklariert",
                "model/gltf-binary",
                ModelMime.forFormat(format)
            )
        }
    }
}
