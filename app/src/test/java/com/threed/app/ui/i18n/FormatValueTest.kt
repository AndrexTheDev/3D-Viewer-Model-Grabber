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
 * **Was dieses Kapitel beinahe übersehen hätte:** Die erste Fassung dieses
 * Tests war rot — an `previewUnsupportedFmt`, wo `${format.uppercase()}` steht.
 * Mein Messskript hatte diesen Fall als Fehlalarm abgetan, weil es nur nach
 * `$format` und `${format}` suchte. Der Wert kommt aber vor, er wird nur
 * weiterverarbeitet. Die Pruefung sucht jetzt `$name` **und** `${name…` — und
 * die Messung, die vorher „0 von 60" meldete, war an dieser Stelle zu
 * optimistisch.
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

    /**
     * Sucht `$name` oder `${name…` — also auch weiterverarbeitete Werte wie
     * `${format.uppercase()}`.
     *
     * Gebaut ueber `Regex.escape` und Zeichencode statt im Literal: Eine
     * geschweifte Klammer im String zaehlt der Bilanz-Lexer als Code-Klammer
     * mit und meldet dann Fehler, die es nicht gibt (dreimal in dieser Datei
     * passiert).
     */
    private fun zeigtWert(text: String, name: String): Boolean {
        val klammer = 0x7B.toChar()          // {
        // Die Alternation MUSS in einer Gruppe stehen. Ohne sie bindet `|`
        // schwaecher als die Fortsetzung: `\$|\$\{total` heisst
        // „ein Dollar" ODER „${total" — die erste Alternative trifft dann
        // jedes Dollar-Zeichen, und `total` gilt immer als gezeigt.
        // Genau daran war der erste CI-Lauf rot.
        // Nur das Dollarzeichen, ohne Backslash davor: Regex.escape macht
        // daraus `\$`. Stand hier ein Backslash, wurde DOPPELT escaped und
        // das Muster fand nichts mehr.
        val dollar = "$"
        val start = "(?:" + listOf(dollar, dollar + klammer).joinToString("|") { Regex.escape(it) } + ")"
        return Regex(start + Regex.escape(name) + "\\b").containsMatchIn(text)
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
            // `$name` oder `${name…`: Damit gilt auch
            // `${format.uppercase()}` als gezeigt — der Wert kommt vor, er
            // wird nur weiterverarbeitet. Genau dieser Fall ist in der CI
            // aufgefallen: die ersten beiden Muster sahen ihn nicht.
            val nichtGezeigt = params.filter { p -> !zeigtWert(lits, p) }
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
        assertTrue("index muss erkannt werden", zeigtWert(lits, "index"))
        assertTrue("total darf NICHT als gezeigt gelten", !zeigtWert(lits, "total"))

        // Und die Form, die in der CI gefehlt hat: weiterverarbeitet.
        // Ohne Interpolationszeichen im Quelltext gebaut — sonst zaehlt der
        // Bilanz-Lexer die geschweifte Klammer im Literal mit.
        val d = "$"
        val probeWeiter = "override fun previewUnsupportedFmt(format: String) = " +
            "\"" + d + "{" + "format.uppercase()}" + "\""
        val weiter = literale(rumpf(probeWeiter, "previewUnsupportedFmt") ?: "")
        assertTrue(
            "Ein weiterverarbeiteter Wert gilt als gezeigt: " + weiter,
            zeigtWert(weiter, "format")
        )
    }
}
