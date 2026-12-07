package com.threed.app.ui.library

import com.threed.app.data.db.ExtractedModelEntity
import com.threed.app.ui.i18n.StringsDe
import com.threed.app.ui.i18n.StringsEn
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ansage einer Modellkarte für Screenreader.
 *
 * Der Punkt, an dem Barrierefreiheit meist scheitert: Zustände, die nur
 * über Farbe gezeigt werden (hier: ausgewählt) oder die als eigenes
 * Element daneben stehen (Favoriten-Stern). Beides muss in der Ansage
 * auftauchen, sonst ist die Auswahl mit TalkBack nicht bedienbar.
 */
class ModelAnnouncementTest {

    private fun model(
        name: String = "Sportwagen",
        format: String = "glb",
        compression: String = "none",
        source: String = "network",
        favorite: Boolean = false
    ) = ExtractedModelEntity(
        id = 1,
        name = name,
        sourceUrl = "https://a.com/m.glb",
        sourcePage = "https://a.com",
        format = format,
        extractionSource = source,
        sizeBytes = 1024,
        filePath = "/data/x/1.glb",
        compression = compression,
        isFavorite = favorite
    )

    private fun describe(
        model: ExtractedModelEntity,
        selectionMode: Boolean = false,
        selected: Boolean = false,
        german: Boolean = false
    ) = ModelAnnouncement.describe(
        model = model,
        t = if (german) StringsDe else StringsEn,
        sizeText = "12.5 MB",
        selectionMode = selectionMode,
        selected = selected
    )

    @Test
    fun `name comes first`() {
        val text = describe(model())
        assertTrue("Name muss vorne stehen: $text", text.startsWith("Sportwagen"))
    }

    @Test
    fun `format and size are included`() {
        val text = describe(model())
        assertTrue(text.contains("GLB"))
        assertTrue(text.contains("12.5 MB"))
    }

    @Test
    fun `compression is announced`() {
        val text = describe(model(compression = "draco"))
        assertTrue("Kompressionszustand fehlt: $text", text.contains("compressed"))
    }

    @Test
    fun `unpacked state is announced`() {
        val text = describe(model(source = "decoded"))
        assertTrue("Entpackt-Zustand fehlt: $text", text.contains("unpacked"))
    }

    @Test
    fun `favorite is announced`() {
        assertTrue(describe(model(favorite = true)).contains("favorite"))
        assertFalse(describe(model(favorite = false)).contains("favorite"))
    }

    @Test
    fun `selection state is announced only in selection mode`() {
        val selectedText = describe(model(), selectionMode = true, selected = true)
        assertTrue("Auswahl fehlt: $selectedText", selectedText.contains("selected"))

        val unselectedText = describe(model(), selectionMode = true, selected = false)
        assertTrue("Nicht-Auswahl fehlt: $unselectedText", unselectedText.contains("not selected"))
    }

    @Test
    fun `selection is silent outside selection mode`() {
        val text = describe(model(), selectionMode = false)
        assertFalse("Ohne Auswahlmodus darf kein Zustand genannt werden: $text",
            text.contains("selected"))
    }

    @Test
    fun `spoken selection text is not the headline label`() {
        // Die Kopfzeile schreibt "Ausgewählt"/"Selected" gross. Mitten in
        // einer Ansage klingt das wie ein Satzanfang, deshalb eigener Text.
        val text = describe(model(), selectionMode = true, selected = true)
        assertFalse("Kopfzeilen-Text in der Ansage: $text", text.contains("Selected"))
        assertTrue(text.contains("selected"))
    }

    @Test
    fun `german announcement uses german words`() {
        val text = describe(model(compression = "draco", favorite = true), german = true)
        assertTrue("Deutsche Ansage erwartet: $text", text.contains("komprimiert"))
        assertTrue(text.contains("Favorit"))
        assertFalse(text.contains("compressed"))
    }

    @Test
    fun `fields are separated clearly`() {
        val text = describe(model())
        // Komma-getrennt: Screenreader machen daraus natürliche Pausen.
        assertTrue("Trennung fehlt: $text", text.contains(", "))
    }

    @Test
    fun `no empty segments`() {
        val text = describe(model())
        assertFalse("Leeres Segment in: $text", text.contains(", ,"))
        assertFalse("Führendes Komma in: $text", text.startsWith(","))
        assertFalse("Abschließendes Komma in: $text", text.endsWith(","))
    }
}
