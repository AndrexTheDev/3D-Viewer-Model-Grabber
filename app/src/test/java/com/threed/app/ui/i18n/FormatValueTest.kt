package com.threed.app.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kapitel 156: Jeder Wert muss im Satz ankommen.
 *
 * Der Anlass war ein Verdacht: Zeigt jede Format-Funktion die Werte, die sie
 * bekommt? 60 Funktionen, zwei Sprachen, 120 Sätze — von Hand nicht zu
 * übersehen, und `StringsParityTest` prüft es nicht. Er prüft, dass die Felder
 * gefüllt sind, dass DE und EN sich unterscheiden und dass eine Stichprobe von
 * Funktionen Text liefert. Ob `savingFmt(index, total)` auch **beide** Zahlen
 * zeigt, blieb offen.
 *
 * Die Messung ergab: alle 60 Funktionen in beiden Sprachen zeigen jeden Wert.
 * Der Verdacht war falsch — die Lücke war der fehlende Wächter. Ein Text, der
 * einen Wert verschluckt, wäre bisher erst auf dem Gerät aufgefallen: Der Satz
 * sähe vollständig aus und wäre es nicht („Speichere von 4").
 *
 * Deshalb prüft dieser Test nicht eine Stichprobe, sondern jede Funktion:
 * über den Quelltext, weil die Parameter zur Laufzeit nicht mehr sichtbar sind.
 */
class FormatValueTest {

    private val basis = listOf(
        java.io.File("src/main/java/com/threed/app/ui/i18n"),
        java.io.File("app/src/main/java/com/threed/app/ui/i18n")
    ).first { it.isDirectory }

    private val interfaceText by lazy { java.io.File(basis, "Strings.kt").readText() }
    private val deText by lazy { java.io.File(basis, "StringsDe.kt").readText() }
    private val enText by lazy { java.io.File(basis, "StringsEn.kt").readText() }

    /** Name und Parameterliste jeder Format-Funktion aus dem Interface. */
    private fun funktionen(): List<Pair<String, List<String>>> =
        Regex("fun (\\w+Fmt)\\(([^)]*)\\): String")
            .findAll(interfaceText)
            .map { m ->
                m.groupValues[1] to m.groupValues[2]
                    .split(',')
                    .mapNotNull { it.split(':').firstOrNull()?.trim()?.takeIf { p -> p.isNotEmpty() } }
            }
            .toList()

    /** Der Rumpf einer Funktion — bis zur nächsten Member-Deklaration. */
    private fun rumpf(text: String, name: String): String? {
        val start = text.indexOf("override fun $name(")
        if (start < 0) return null
        // Ende der Parameterliste über Klammerbilanz
        var i = text.indexOf('(', start)
        var tiefe = 0
        while (i < text.length) {
            when (text[i]) {
                '(' -> tiefe++
                ')' -> {
                    tiefe--
                    if (tiefe == 0) break
                }
            }
            i++
        }
        val rest = text.substring(i)
        val naechste = Regex("\n    override (fun|val) ").find(rest)
        return if (naechste != null) rest.substring(0, naechste.range.first) else rest
    }

    /** Nur die String-Literale; Kommentare zählen nicht. */
    private fun literale(rumpf: String): String =
        Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
            .findAll(rumpf.lines().joinToString("\n") { it.substringBefore("//") })
            .joinToString(" ") { it.groupValues[1] }

    @Test
    fun `es gibt 60 Format-Funktionen`() {
        // Der Wächter hängt an der Zahl: Verschwindet eine Funktion, prüft
        // der Test unten weniger, ohne dass es auffällt.
        assertEquals("Format-Funktionen im Interface", 60, funktionen().size)
    }

    @Test
    fun `jede Format-Funktion zeigt jeden ihrer Werte - deutsch`() =
        pruefe(deText, "StringsDe")

    @Test
    fun `jede Format-Funktion zeigt jeden ihrer Werte - englisch`() =
        pruefe(enText, "StringsEn")

    private fun pruefe(text: String, label: String) {
        val fehlend = funktionen().mapNotNull { (name, params) ->
            val body = rumpf(text, name) ?: return@mapNotNull "$name fehlt in $label"
            val lits = literale(body)
            val nichtGezeigt = params.filter { p ->
                !lits.contains("\$$p") && !lits.contains("\${$p}")
            }
            if (nichtGezeigt.isEmpty()) null
            else "$name ($label) zeigt ${nichtGezeigt.joinToString()} nicht"
        }
        assertEquals("Werte kommen nicht im Satz an: $fehlend", emptyList<String>(), fehlend)
    }

    @Test
    fun `deutsch und englisch nennen dieselben Zahlen`() {
        // Eine zweite Form der Uebereinstimmung: Wenn ein Satz in einer
        // Sprache eine feste Zahl nennt („3 Versuche"), muss die andere
        // dieselbe nennen. Abweichende Zahlen hiessen: eine Fassung ist
        // veraltet.
        val abweichend = funktionen().mapNotNull { (name, _) ->
            val de = literale(rumpf(deText, name) ?: return@mapNotNull null)
            val en = literale(rumpf(enText, name) ?: return@mapNotNull null)
            val zd = Regex("\\d+").findAll(de).map { it.value }.sorted().toList()
            val ze = Regex("\\d+").findAll(en).map { it.value }.sorted().toList()
            if (zd == ze) null else "$name: DE $zd / EN $ze"
        }
        assertEquals("Zahlen weichen ab: $abweichend", emptyList<String>(), abweichend)
    }

    @Test
    fun `die Pruefung erkennt einen verschluckten Wert`() {
        // Gegenprobe am Modell: Ein Rumpf, der einen Parameter nicht nennt,
        // muss auffallen. Ohne diese Probe wäre nicht belegt, dass die
        // Pruefung oben überhaupt greifen kann.
        val probe = """
            override fun savingFmt(index: Int, total: Int) =
                "Speichere ${'$'}index …"
        """.trimIndent()
        val lits = literale(rumpf(probe, "savingFmt") ?: "")
        // Die beiden Formen, die die Pruefung oben sucht — ueber eine
        // Variable, weil verschachtelte Interpolation hier genau das
        // erzeugen wuerde, was geprueft werden soll.
        val dollar = "$"
        assertTrue("index muss erkannt werden", lits.contains(dollar + "index"))
        assertTrue(
            "total darf NICHT als gezeigt gelten",
            !lits.contains(dollar + "total") && !lits.contains(dollar + "{total}")
        )
    }
}
