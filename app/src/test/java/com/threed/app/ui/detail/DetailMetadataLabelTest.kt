package com.threed.app.ui.detail

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Detailansicht darf keinen Text zweimal mit verschiedener Bedeutung zeigen.
 *
 * Der Befund (Kapitel 150): `MetadataSection` benutzte `t.metadata` an zwei
 * Stellen — als Ueberschrift des Abschnitts und als Label der Zeile fuer den
 * `extras`-Block:
 *
 *     Metadaten                  <- Ueberschrift
 *     Format        GLB
 *     ...
 *     Metadaten     Ja           <- Zeile
 *
 * Zwei gleiche Woerter uebereinander, zwei verschiedene Dinge gemeint.
 *
 * `ModelDetailScreen` braucht Compose und ein Geraet; geprueft wird die
 * Verdrahtung im Quelltext, denn dort sass der Fehler.
 */
class DetailMetadataLabelTest {

    private fun quelle(pfad: String): String {
        val varianten = listOf(File("src/main/java/$pfad"), File("app/src/main/java/$pfad"))
        val datei = varianten.firstOrNull { it.isFile }
        assertTrue(
            "Quelle nicht gefunden, versucht: ${varianten.map { it.absolutePath }}",
            datei != null
        )
        return datei!!.readText()
    }

    /** Nur Code-Zeilen: Kommentare zitieren den alten Ausdruck absichtlich. */
    private fun code(text: String): String =
        text.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")

    @Test
    fun `die extras-Zeile benutzt nicht dasselbe Label wie die Ueberschrift`() {
        val text = code(quelle("com/threed/app/ui/detail/ModelDetailScreen.kt"))

        val ueberschrift = text.indexOf("Text(t.metadata")
        assertTrue("Abschnittsueberschrift t.metadata nicht gefunden", ueberschrift >= 0)

        val zeile = text.indexOf("if (model.hasExtras)")
        assertTrue("extras-Zeile nicht gefunden", zeile >= 0)
        val zeilenBlock = text.substring(zeile, minOf(text.length, zeile + 200))

        assertFalse(
            "Die extras-Zeile darf nicht t.metadata benutzen, steht aber: " +
                zeilenBlock.lines().first(),
            zeilenBlock.contains("t.metadata")
        )
        assertTrue(
            "Die extras-Zeile braucht ein eigenes Label, steht aber: " +
                zeilenBlock.lines().first(),
            zeilenBlock.contains("t.extrasBlock")
        )
    }

    @Test
    fun `der neue Text existiert in beiden Sprachen`() {
        val de = quelle("com/threed/app/ui/i18n/StringsDe.kt")
        val en = quelle("com/threed/app/ui/i18n/StringsEn.kt")
        val schnittstelle = quelle("com/threed/app/ui/i18n/Strings.kt")

        assertTrue("extrasBlock fehlt in der Schnittstelle", schnittstelle.contains("val extrasBlock: String"))
        assertTrue("extrasBlock fehlt in DE", de.contains("override val extrasBlock"))
        assertTrue("extrasBlock fehlt in EN", en.contains("override val extrasBlock"))
    }

    @Test
    fun `kein Abschnitt benutzt einen Ueberschriftstext als Zeilenlabel`() {
        // Allgemeiner Waechter: Ein Text, der als Titel dient, darf nicht
        // gleichzeitig als Label einer Metadaten-Zeile auftauchen. Sonst
        // entsteht genau das Muster aus dem Befund wieder.
        val text = code(quelle("com/threed/app/ui/detail/ModelDetailScreen.kt"))

        val titel = Regex("""Text\(\s*t\.(\w+)\s*,\s*style = MaterialTheme\.typography\.title""")
            .findAll(text)
            .map { it.groupValues[1] }
            .toSet()

        val doppelt = titel.filter { name ->
            text.contains("MetadataRow(t.$name,")
        }
        assertTrue(
            "Diese Texte dienen als Ueberschrift UND als Zeilenlabel: $doppelt",
            doppelt.isEmpty()
        )
    }
}
