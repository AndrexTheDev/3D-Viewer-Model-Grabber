package com.threed.app.extraction

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * `extras` im GLB erkennen.
 *
 * Der Befund: Die Treuepruefung konnte Metadaten nicht vergleichen, weil
 * der Parser `extras` gar nicht las. Ein Export, der `userData` (three.js)
 * beziehungsweise `metadata` (Babylon) verlor, sah damit aus wie ein Modell
 * ohne Metadaten — und beides ist nicht dasselbe.
 */
class ExtrasDetectionTest {

    private fun glb(jsonText: String): ByteArray {
        val jsonBytes = jsonText.toByteArray(Charsets.UTF_8)
        val jsonPadded = ((jsonBytes.size + 3) / 4) * 4
        val total = 12 + 8 + jsonPadded
        val buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0x46546C67)
        buffer.putInt(2)
        buffer.putInt(total)
        buffer.putInt(jsonPadded)
        buffer.putInt(0x4E4F534A)
        buffer.put(jsonBytes)
        repeat(jsonPadded - jsonBytes.size) { buffer.put(0x20) }
        return buffer.array()
    }

    @Test
    fun `extras on a node are found`() {
        val stats = GlbParser.parse(glb("""
            { "asset": {"version":"2.0"},
              "nodes": [ {"name":"Wurzel", "extras": {"autor":"Beispiel"}} ] }
        """.trimIndent()))
        assertTrue("extras am Knoten muss erkannt werden", stats.hasExtras)
    }

    @Test
    fun `extras on the asset are found`() {
        val stats = GlbParser.parse(glb("""
            { "asset": {"version":"2.0", "extras": {"quelle":"Beispiel"}} }
        """.trimIndent()))
        assertTrue(stats.hasExtras)
    }

    @Test
    fun `extras on a mesh are found`() {
        val stats = GlbParser.parse(glb("""
            { "asset": {"version":"2.0"},
              "accessors": [{"componentType":5126,"count":1,"type":"VEC3","min":[0,0,0],"max":[0,0,0]}],
              "meshes": [{"extras":{"teil":"1"},"primitives":[{"attributes":{"POSITION":0},"mode":0}]}] }
        """.trimIndent()))
        assertTrue(stats.hasExtras)
    }

    /**
     * Gegenprobe: Ein leerer Block ist kein Metadatum. `{"extras":{}}`
     * entsteht bei manchen Exportern immer und darf nicht als Nachweis
     * gelten — sonst meldete jede solche Datei "Metadaten erhalten".
     */
    @Test
    fun `an empty extras block is not metadata`() {
        val stats = GlbParser.parse(glb("""
            { "asset": {"version":"2.0"},
              "nodes": [ {"name":"a", "extras": {}} ] }
        """.trimIndent()))
        assertFalse(stats.hasExtras)
    }

    @Test
    fun `no extras at all`() {
        val stats = GlbParser.parse(glb("""
            { "asset": {"version":"2.0"}, "nodes": [ {"name":"a"} ] }
        """.trimIndent()))
        assertFalse(stats.hasExtras)
    }
}
