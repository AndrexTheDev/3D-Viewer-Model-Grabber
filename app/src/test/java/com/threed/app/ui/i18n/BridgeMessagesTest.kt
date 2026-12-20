package com.threed.app.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Meldungen aus der Extraktionsschicht.
 *
 * Der Befund: `JsBridge`, `ExtractorWebViewClient` und
 * `CompressedModelReader` gaben deutsche Saetze nach oben, die unveraendert
 * in der Oberflaeche landeten. Wer die App auf Englisch gestellt hatte, bekam
 * an diesen Stellen weiter Deutsch — und das waren genau die Meldungen, die
 * bei einem Fehlschlag erscheinen, also die, auf die es ankommt.
 */
class BridgeMessagesTest {

    @Test
    fun `every case has text in both languages`() {
        BridgeMessages.Kind.entries.forEach { kind ->
            val de = BridgeMessages.text(kind, "3", StringsDe)
            val en = BridgeMessages.text(kind, "3", StringsEn)
            assertTrue("$kind ist auf Deutsch leer", de.isNotBlank())
            assertTrue("$kind ist auf Englisch leer", en.isNotBlank())
        }
    }

    @Test
    fun `dropped lines are not described as triangles`() {
        // Kapitel 128: Das Feld invalidIndexLines entstand in Kapitel 127 und
        // wurde von keiner Produktionsstelle gelesen. Beim Nachziehen kam die
        // Meldung dazu — und sie darf nicht denselben Satz wie die Dreiecke
        // benutzen: Ein Drahtgitter hat keine Flaechen.
        val deTri = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_TRIANGLES, "4", StringsDe)
        val deLin = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_LINES, "4", StringsDe)
        assertNotEquals("Linien und Dreiecke sagen dasselbe", deTri, deLin)
        assertTrue("Die Zahl fehlt: $deLin", deLin.contains("4"))
        assertTrue("Der Text nennt keine Linien: $deLin", deLin.contains("Linien"))
        assertFalse("Der Linientext spricht von Dreiecken: $deLin", deLin.contains("Dreieck"))

        val enLin = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_LINES, "4", StringsEn)
        assertTrue("Die Zahl fehlt: $enLin", enLin.contains("4"))
        assertTrue("Der Text nennt keine Linien: $enLin", enLin.contains("lines"))
        assertFalse("Der Linientext spricht von Dreiecken: $enLin", enLin.contains("triangle"))
    }

    @Test
    fun `the two languages actually differ`() {
        // Ein deutscher Text, der in beiden Fassungen steht, waere die alte
        // Lage — nur mit einem Zwischenschritt.
        val same = BridgeMessages.Kind.entries.filter { kind ->
            BridgeMessages.text(kind, "3", StringsDe) ==
                BridgeMessages.text(kind, "3", StringsEn)
        }
        assertEquals("Diese Faelle sind in beiden Sprachen gleich: $same", emptyList<BridgeMessages.Kind>(), same)
    }

    @Test
    fun `details reach the text`() {
        // Die Zahl muss in der Meldung stehen, sonst ist sie unbrauchbar.
        assertTrue(
            BridgeMessages.text(BridgeMessages.Kind.EXPORT_TOO_LARGE, "512", StringsDe)
                .contains("512")
        )
        val modelDe = BridgeMessages.text(BridgeMessages.Kind.MODEL_TOO_LARGE, "10 MB", StringsDe)
        val modelEn = BridgeMessages.text(BridgeMessages.Kind.MODEL_TOO_LARGE, "10 MB", StringsEn)
        assertTrue("Deutsche Modell-Groessenmeldung muss den Grenzwert zeigen", modelDe.contains("10 MB"))
        assertTrue("Die Meldung muss als Groessenlimit erkennbar sein", modelDe.contains("Größenlimit"))
        assertTrue("English model size message must include the limit", modelEn.contains("10 MB"))
        assertTrue("English message must identify the configured size limit", modelEn.contains("size limit"))
        // Kapitel 109: Hier stand zusaetzlich eine Pruefung fuer
        // `Kind.TOO_LARGE`. Sie war der einzige Ort, an dem diese Meldungsart
        // noch vorkam — der Test hielt sie am Leben, obwohl sie niemand
        // sendet. Dass ein Text richtig formatiert wird, hilft nicht, wenn
        // ihn nie jemand anfordert.
    }

    @Test
    fun `a page load failure without detail still reads as a sentence`() {
        assertEquals(StringsDe.bridgeLoadFailed, BridgeMessages.text(
            BridgeMessages.Kind.PAGE_LOAD_FAILED, "", StringsDe
        ))
        val withDetail = BridgeMessages.text(
            BridgeMessages.Kind.PAGE_LOAD_FAILED, "ERR_NAME_NOT_RESOLVED", StringsEn
        )
        assertTrue(withDetail.contains("ERR_NAME_NOT_RESOLVED"))
        assertFalse("Detail ohne Kontext: $withDetail", withDetail.endsWith(":"))
    }

    @Test
    fun `encoding and decoding belong together`() {
        // Driftet eine der beiden Seiten, faellt es hier auf — und nicht erst
        // als deutscher Text in einer englischen Oberflaeche.
        BridgeMessages.Kind.entries.forEach { kind ->
            val encoded = BridgeMessages.encode(kind, "7")
            val decoded = BridgeMessages.localize(encoded, StringsEn)
            assertEquals(
                "Round trip fuer $kind: $encoded -> $decoded",
                BridgeMessages.text(kind, "7", StringsEn),
                decoded
            )
        }
    }

    @Test
    fun `die Attributmeldung nennt alle Arten, die gezaehlt werden`() {
        // Kapitel 95: Der Recorder verwirft auch Tangenten und die zweite
        // UV-Ebene. Der Text nannte nur drei Arten ("Texturkoordinaten,
        // Normalen, Farben") und behauptete damit, es gaebe nicht mehr.
        val de1 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "1", StringsDe)
        val de2 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "2", StringsDe)
        val en2 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "2", StringsEn)

        listOf(de1, de2).forEach { text ->
            assertTrue("Tangente fehlt: $text", text.contains("Tangenten"))
            assertTrue("zweite UV-Ebene fehlt: $text", text.contains("UV-Ebene"))
        }
        assertTrue("en: tangents fehlt: $en2", en2.contains("tangents"))
        assertTrue("en: second UV set fehlt: $en2", en2.contains("second UV set"))
    }

    @Test
    fun `die Attributmeldung spricht von Arten, nicht von Vorkommnissen`() {
        // Der zweite Teil desselben Fehlers: Der Zaehler im Payload war die
        // Vorkommniszahl, der Text sagte "Arten". Seit Kapitel 95 bekommt
        // der Text die Artenzahl; die Einzahl-Fassung darf darum nicht mehr
        // "ein Teil des Modells" sagen (das klang nach einem Bauteil).
        val de1 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "1", StringsDe)
        val de2 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "2", StringsDe)
        assertTrue("Einzahl nennt keine Art: $de1", de1.contains("Eine Zusatzangabe"))
        assertTrue("Mehrzahl nennt keine Arten: $de2", de2.contains("2 Arten"))
    }

    @Test
    fun `die Knochenmeldung zaehlt Angaben, nicht Bauteile`() {
        // Kapitel 96: Der Zaehler `skinningDropped` zaehlt Attribute. Ein
        // einziges Bauteil mit getrennter Knochenzuordnung und getrennten
        // Gewichten ergab 2 — der Text behauptete "2 Bauteile", und der
        // Nutzer suchte ein zweites Mesh, das es nicht gab.
        val de2 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_SKINNING_DROPPED, "2", StringsDe)
        val en2 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_SKINNING_DROPPED, "2", StringsEn)

        assertTrue("deutsche Fassung spricht von Bauteilen: $de2", !de2.contains("Bauteile"))
        assertTrue("deutsche Fassung nennt die Angaben nicht: $de2",
            de2.contains("Knochen-Angaben"))
        assertTrue("englische Fassung spricht von parts: $en2", !en2.contains("parts"))
        assertTrue("englische Fassung nennt die Angaben nicht: $en2",
            en2.contains("bone attributes"))
    }

    @Test
    fun `Punktwolke und leere Szene sind zwei verschiedene Diagnosen`() {
        // Kapitel 97: Der Recorder meldet fuer ein reines Punktwolken-Modell
        // `no-geometry`. Die Stufenkette wertete das wie "keine Szene" und
        // sagte am Ende "Keine exportierbare Szene gefunden" — obwohl die
        // Szene da war, nur ohne Flaechen. Wer danach die Seite neu laedt,
        // sucht an der falschen Stelle.
        val deScene = BridgeMessages.text(BridgeMessages.Kind.NO_SCENE_FOUND, "", StringsDe)
        val deSurfaces = BridgeMessages.text(BridgeMessages.Kind.NO_SURFACES_FOUND, "", StringsDe)
        val enSurfaces = BridgeMessages.text(BridgeMessages.Kind.NO_SURFACES_FOUND, "", StringsEn)

        assertTrue("beide Faelle sagen dasselbe", deScene != deSurfaces)
        assertTrue("deutsche Fassung nennt keine Punkte: $deSurfaces",
            deSurfaces.contains("Punkte"))
        assertTrue("deutsche Fassung behauptet eine fehlende Szene: $deSurfaces",
            !deSurfaces.contains("Szene gefunden"))
        assertTrue("englische Fassung nennt keine Punkte: $enSurfaces",
            enSurfaces.contains("points"))
        assertTrue("englische Fassung behauptet eine fehlende Szene: $enSurfaces",
            !enSurfaces.contains("No exportable scene"))
    }

    @Test
    fun `die Punktmeldung zaehlt Vertices, nicht Linien`() {
        // Der zweite Teil: Der Text sagte "Linien oder Punkte", gezaehlt
        // werden VERTICES (sechs Punkte, sechs Werte — nicht drei Paare).
        val de = BridgeMessages.text(BridgeMessages.Kind.WEBGL_SKIPPED_PRIMITIVES, "6", StringsDe)
        val en = BridgeMessages.text(BridgeMessages.Kind.WEBGL_SKIPPED_PRIMITIVES, "6", StringsEn)
        assertTrue("deutsche Fassung nennt Linien: $de", !de.contains("Linien fehlen"))
        assertTrue("deutsche Fassung nennt Punkte nicht: $de", de.contains("Punkte"))
        assertTrue("englische Fassung nennt lines: $en", !en.contains("lines or points"))
        assertTrue("englische Fassung nennt points nicht: $en", en.contains("points"))
    }

    @Test
    fun `eine fehlende Stufe wird nicht als fehlende Szene gemeldet`() {
        // Kapitel 104: `unavailable` (die Funktion gibt es nicht) und
        // `error: ...` (das Skript hat geworfen) fielen in den else-Zweig der
        // Stufenkette. Die lief weiter und meldete am Ende "Keine
        // exportierbare Szene gefunden" — fuer einen Fehler in unserem
        // eigenen Code.
        val de = BridgeMessages.text(BridgeMessages.Kind.STAGE_UNAVAILABLE, "", StringsDe)
        val en = BridgeMessages.text(BridgeMessages.Kind.STAGE_UNAVAILABLE, "", StringsEn)
        assertTrue("deutsche Fassung sagt nicht, was zu tun ist: $de",
            de.contains("Lade die Seite neu"))
        assertTrue("englische Fassung sagt nicht, was zu tun ist: $en",
            en.contains("Reload the page"))
        assertTrue("deutsche Fassung behauptet eine fehlende Szene: $de",
            !de.contains("Szene gefunden"))
        // Und der Fehlerfall nennt den Grund, den das Skript geliefert hat.
        val fail = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_FAILED, "boom", StringsDe)
        assertTrue("Grund fehlt: $fail", fail.contains("boom"))
    }

    @Test
    fun `die Meldung ohne Puffer gibt einen anderen Rat als ohne Szene`() {
        // Kapitel 103: Beide Zustaende endeten vorher in derselben Meldung
        // ("Keine exportierbare Szene gefunden"). Der Rat ist aber ein
        // anderer: Bei einer Szene, die noch nicht gezeichnet hat, hilft
        // neu laden und drehen — bei einer Seite ohne Szene nicht.
        val de = BridgeMessages.text(BridgeMessages.Kind.NO_BUFFERS, "", StringsDe)
        val en = BridgeMessages.text(BridgeMessages.Kind.NO_BUFFERS, "", StringsEn)
        val szeneDe = StringsDe.bridgeNoSceneFound

        assertTrue("deutsche Fassung sagt nicht, was zu tun ist: $de",
            de.contains("Lade die Seite neu"))
        assertTrue("englische Fassung sagt nicht, was zu tun ist: $en",
            en.contains("Reload the page"))
        // Und sie ist nicht die alte Meldung.
        assertTrue("NO_BUFFERS sagt dasselbe wie NO_SCENE_FOUND: $de",
            de != szeneDe)
        assertTrue("deutsche Fassung behauptet, es gaebe keine Szene: $de",
            !de.contains("Keine exportierbare Szene"))
    }

    @Test
    fun `die Wiederholungsmeldung sagt, dass nichts fehlt`() {
        // Kapitel 98: Alle anderen WebGL-Meldungen berichten einen Verlust.
        // Diese nicht — doppelte Geometrie ist zu VIEL, nicht zu wenig. Ohne
        // den Satz "Es fehlt nichts" sucht der Nutzer ein fehlendes Teil,
        // das es nie gab.
        val de1 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_REPEATED_DRAWS, "1", StringsDe)
        val de3 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_REPEATED_DRAWS, "3", StringsDe)
        val en3 = BridgeMessages.text(BridgeMessages.Kind.WEBGL_REPEATED_DRAWS, "3", StringsEn)

        assertTrue("deutsche Fassung nennt keinen Schattenpass: $de1",
            de1.contains("Schatten"))
        assertTrue("deutsche Fassung sagt nicht, dass nichts fehlt: $de1",
            de1.contains("fehlt nichts"))
        assertTrue("deutsche Fassung sagt nicht, dass nichts fehlt: $de3",
            de3.contains("fehlt nichts"))
        assertTrue("englische Fassung sagt nicht, dass nichts fehlt: $en3",
            en3.contains("Nothing is missing"))
        // Und sie darf nicht wie eine Verlustmeldung klingen.
        assertTrue("deutsche Fassung klingt nach Verlust: $de3",
            !de3.contains("fehlen"))
    }

    @Test
    fun `unknown text passes through untouched`() {
        // Texte von der Seite selbst sind nicht von der App — sie werden
        // nicht uebersetzt und auch nicht verschluckt.
        assertEquals("Page says: hello", BridgeMessages.localize("Page says: hello", StringsDe))
        // Ein bekannter Praefix mit unbekanntem Fall ebenso.
        assertEquals("bridge:UNBEKANNT:x", BridgeMessages.localize("bridge:UNBEKANNT:x", StringsDe))
    }

    @Test
    fun `page load failure encodes its detail`() {
        val encoded = BridgeMessages.encodePageLoadFailed("ERR_INTERNET_DISCONNECTED")
        val text = BridgeMessages.localize(encoded, StringsEn)
        assertTrue("Detail fehlt: $text", text.contains("ERR_INTERNET_DISCONNECTED"))
        assertTrue("Kein Satz: $text", text.contains(StringsEn.bridgeLoadFailed))
    }

    /**
     * Jede Verlustart muss uebersetzt sein.
     *
     * Der Befund: `lostText` faellt bei unbekannter Kennung auf `what`
     * zurueck — also auf "LIGHTS_ONLY". Wer das in der Oberflaeche liest,
     * sieht eine Kennung statt eines Satzes. Der Compiler kann das nicht
     * verhindern (String-Vergleich), also muss es ein Test tun.
     */
    @Test
    fun `every loss kind is translated`() {
        com.threed.app.extraction.ExportFidelity.Outcome.Lost.What.entries.forEach { what ->
            listOf(StringsDe, StringsEn).forEach { strings ->
                val text = BridgeMessages.lostText(what.name, strings)
                assertTrue(
                    "${what.name} ist nicht uebersetzt (${strings::class.simpleName})",
                    text != what.name && text.isNotBlank()
                )
            }
        }
    }
    @Test
    fun `fehlende Meshes nennen ihre Anzahl`() {
        // Der Befund: Der Zaehler war im Skript vorhanden, wurde aber nie
        // uebertragen. Ein Export mit 256 statt 300 Meshes sah wie ein
        // vollstaendiger aus. Die Meldung muss die Zahl nennen — "es fehlt
        // etwas" ohne Zahl ist keine Auskunft.
        val de = BridgeMessages.text(BridgeMessages.Kind.WEBGL_SKIPPED_MESHES, "44", StringsDe)
        val en = BridgeMessages.text(BridgeMessages.Kind.WEBGL_SKIPPED_MESHES, "44", StringsEn)
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("44"))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("44"))
        assertFalse("deutsche Fassung auf Englisch?", en.contains("Bauteile"))
    }
    @Test
    fun `uebersprungene Linien und Punkte nennen ihre Anzahl`() {
        // Der Befund: `appendTriangles` zaehlte Linien und Punkte in
        // `skippedPrimitives`, aber das Feld erreichte weder Payload noch
        // Oberflaeche. Ein Liniennetz exportierte als leere Datei.
        //
        // Ohne Zahl waere die Meldung wertlos: Der Nutzer sieht eine leere
        // Vorschau und soll wissen, wie viel er verliert.
        //
        // Gegenprobe: Setzt man im Parser die Zahl fest auf 0, meldet die
        // Bruecke nichts mehr — der Test hier bliebe gruen, weil er nur die
        // Texte prueft. Deshalb prueft der Folgetest die Kette.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_SKIPPED_PRIMITIVES, "7", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_SKIPPED_PRIMITIVES, "7", StringsEn)
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("7"))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("7"))
        // Kapitel 97: Der Zaehler zaehlt VERTICES in POINTS-Aufrufen. Linien
        // werden seit Kapitel 73 uebernommen und fuellen den Zaehler nicht
        // mehr. Der Text nennt darum Punkte — vorher stand hier "Linien",
        // und das war richtig, solange der Zaehler beides meinte.
        assertTrue("deutsche Fassung nennt keine Punkte: $de",
            de.contains("Punkte"))
        assertTrue("englische Fassung nennt keine points: $en",
            en.contains("points"))
        // Die Gegenrichtung: Der Text darf Linien NICHT als fehlend
        // hinstellen — sie sind in der Datei.
        assertTrue("deutsche Fassung behauptet fehlende Linien: $de",
            !de.contains("Linien fehlen"))
        assertTrue("englische Fassung behauptet fehlende lines: $en",
            !en.contains("lines are missing"))
    }
    @Test
    fun `die Groessengrenze nennt die verworfene Menge`() {
        // Der Befund: `oversize` wurde nur gemeldet, wenn gar kein Puffer
        // durchkam. Bei teilweiser Ueberschreitung schwieg der Export.
        // Gemessen: erster Puffer gezeichnet, zweiter mit 25 MB verworfen,
        // Status 'payload-sent', keine Meldung — ein Modell mit fehlenden
        // Teilen sah vollstaendig aus.
        // Seit Kapitel 100 wird der Wert in BYTES uebergeben, nicht in MB:
        // Die Bruecke rundete vorher auf ganze MB und machte aus 54 KB
        // "1 MB". 25 MB sind 26214400 Byte.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_PAYLOAD_TRUNCATED, "26214400", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_PAYLOAD_TRUNCATED, "26214400", StringsEn)
        assertTrue("MB-Zahl fehlt auf Deutsch: $de", de.contains("25 MB"))
        assertTrue("MB-Zahl fehlt auf Englisch: $en", en.contains("25 MB"))
        assertTrue("deutsche Fassung sagt nicht, dass etwas fehlt: $de",
            de.contains("unvoll"))
        assertTrue("englische Fassung sagt nicht, dass etwas fehlt: $en",
            en.contains("incomplete"))
    }

    @Test
    fun `54 Kilobyte werden nicht zu einem Megabyte`() {
        // Der Befund (Kapitel 100): `(droppedBytes / 1 MB).coerceAtLeast(1)`
        // machte aus 54442 Byte "Rund 1 MB". Ein Zwanzigfaches des echten
        // Werts, und die Meldung nannte die 24-MB-Grenze, die hier gar nicht
        // gegriffen hatte. Gemessen: 200 Puffer mit je 400 Byte, 138 davon
        // verworfen.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_PAYLOAD_TRUNCATED, "54442", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_PAYLOAD_TRUNCATED, "54442", StringsEn)
        assertTrue("deutsche Fassung nennt keine KB: $de", de.contains("53 KB"))
        assertTrue("englische Fassung nennt keine KB: $en", en.contains("53 KB"))
        assertFalse("deutsche Fassung rundet auf MB: $de", de.contains("1 MB"))
        assertFalse("englische Fassung rundet auf MB: $en", en.contains("1 MB"))
    }

    @Test
    fun `die Anzahlgrenze meldet ihre eigene Menge`() {
        // Kapitel 100: Die Bytes der Anzahlgrenze gehoeren zur Anzahl-Meldung,
        // nicht zur Byte-Grenze. Wert: "Puffer|Bytes".
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_BUFFERS, "138|54442", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_BUFFERS, "138|54442", StringsEn)
        assertTrue("Anzahl fehlt auf Deutsch: $de", de.contains("138"))
        assertTrue("Anzahl fehlt auf Englisch: $en", en.contains("138"))
        assertTrue("Menge fehlt auf Deutsch: $de", de.contains("53 KB"))
        assertTrue("Menge fehlt auf Englisch: $en", en.contains("53 KB"))
        // Und sie nennt weiterhin die richtige Grenze.
        assertTrue("deutsche Fassung nennt die Anzahlgrenze nicht: $de",
            de.contains("64"))
        assertTrue("englische Fassung nennt die Anzahlgrenze nicht: $en",
            en.contains("64"))
        // Ohne Bytes (alter Aufruf mit einer Zahl) darf sie nicht abstuerzen
        // und keine erfundene Menge nennen.
        val alt = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_BUFFERS, "6", StringsDe)
        assertTrue("alte Form bricht: $alt", alt.contains("6 Puffer"))
        assertTrue("alte Form nennt eine Menge, die sie nicht kennt: $alt",
            alt.contains("0 Byte"))
    }
    @Test
    fun `instanzierte Kopien nennen ihre Anzahl`() {
        // Der Befund: `instanceCount` stand im Payload, wurde aber nie
        // gelesen. Ein instanzierter Zeichenaufruf mit 2 Instanzen ergab
        // ein Modell mit einer Kopie — ohne Meldung.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_INSTANCES_FLATTENED, "12", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_INSTANCES_FLATTENED, "12", StringsEn)
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("12"))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("12"))
        assertTrue("deutsche Fassung nennt die Kopien nicht: $de",
            de.contains("Kopien"))
        assertTrue("englische Fassung nennt die copies nicht: $en",
            en.contains("copies"))
    }

    @Test
    fun `die Instanzmeldung nennt Zusatzkopien, nicht Instanzen`() {
        // Der Befund (Kapitel 99): Der Text sagte "N Kopien desselben
        // Bauteils. Gespeichert ist es einmal" — die Zahl war aber die Summe
        // der INSTANZEN ueber alle Aufrufe. Gemessen: zwei Aufrufe mit je
        // drei Instanzen ergaben "6 Kopien", obwohl nur 5 fehlen und es zwei
        // Bauteile sind. "desselben Bauteils" war also ebenfalls falsch.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_INSTANCES_FLATTENED, "5", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_INSTANCES_FLATTENED, "5", StringsEn)
        // Die Zahl steht da ...
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("5 "))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("5 "))
        // ... und zwar als Zusatz, nicht als Gesamtzahl.
        assertTrue("deutsche Fassung nennt sie nicht Zusatz: $de",
            de.contains("Kopien"))
        assertTrue("deutsche Fassung behauptet ein einziges Bauteil: $de",
            !de.contains("desselben Bauteils"))
        assertTrue("englische Fassung behauptet ein einziges Bauteil: $en",
            !en.contains("the same part"))
        // Der Einzahl-Fall darf nicht "1 Kopien" sagen.
        val eins = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_INSTANCES_FLATTENED, "1", StringsDe)
        assertTrue("Einzahl klingt falsch: $eins", !eins.contains("1 Kopien"))
    }
    @Test
    fun `verworfene Blit-Quads nennen ihre Anzahl`() {
        // Der Befund: Der Filter lief im Skript, der Zaehler erreichte aber
        // weder Payload noch Oberflaeche. Nach der Maximalfidelity-Vorgabe
        // darf ein Filter nicht still arbeiten.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_FILTERED_QUADS, "3", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_FILTERED_QUADS, "3", StringsEn)
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("3"))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("3"))
        assertTrue("deutsche Fassung nennt keine Flaechen: $de",
            de.contains("Flaechen"))
    }
    @Test
    fun `die gesperrte Textur wird erklaert`() {
        // Der Befund: `textureBlocked` wurde gesetzt, wenn das Canvas durch
        // eine fremde Quelle gesperrt war — gemeldet wurde es nie. Der
        // Nutzer bekam ein Modell ohne Textur und keinen Grund.
        val de = BridgeMessages.text(BridgeMessages.Kind.WEBGL_TEXTURE_BLOCKED, "", StringsDe)
        val en = BridgeMessages.text(BridgeMessages.Kind.WEBGL_TEXTURE_BLOCKED, "", StringsEn)
        assertTrue("deutsche Fassung nennt den Browser nicht: $de",
            de.contains("Browser"))
        assertTrue("englische Fassung nennt den browser nicht: $en",
            en.contains("browser"))
        assertFalse("deutsche Fassung auf Englisch?", en.contains("gesperrt"))
    }
    @Test
    fun `komprimierte Texturen nennen ihre Anzahl und den Grund`() {
        // Der Befund: `compressedTexImage2D` war nicht angehaengt. Die
        // Dokumentation behauptete eine Meldung ueber `textureBlocked`, die
        // es nicht gab. Ohne Grund waere die Meldung wertlos: Der Nutzer
        // sieht ein Modell ohne Textur und soll wissen, warum.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_COMPRESSED_TEXTURES, "6", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_COMPRESSED_TEXTURES, "6", StringsEn)
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("6"))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("6"))
        assertTrue("deutsche Fassung nennt das Format nicht: $de",
            de.contains("ASTC"))
        assertTrue("englische Fassung nennt das Format nicht: $en",
            en.contains("ASTC"))
    }

    @Test
    fun `fehlende Puffer nennen ihre Anzahl und nicht fremde Megabytes`() {
        // Der Befund: Ein Puffer jenseits der Anzahlgrenze (64) fiel still
        // weg. Nach dem Fix zaehlte das Skript die Bytes - und die Meldung
        // sagte bei 216 Byte "Rund 1 MB Geometrie passten nicht (Grenze
        // 24 MB)". Eine Aussage ueber die Bytegrenze, die hier gar nicht
        // gegriffen hatte. Jetzt nennt sie die Zahl der Puffer und die
        // richtige Grenze.
        val de = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_BUFFERS, "6", StringsDe)
        val en = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_BUFFERS, "6", StringsEn)
        assertTrue("Zahl fehlt auf Deutsch: $de", de.contains("6"))
        assertTrue("Zahl fehlt auf Englisch: $en", en.contains("6"))
        assertTrue("deutsche Fassung nennt die Anzahlgrenze nicht: $de",
            de.contains("64"))
        assertTrue("englische Fassung nennt die Anzahlgrenze nicht: $en",
            en.contains("64"))
        assertFalse("deutsche Fassung spricht von MB: $de", de.contains("MB"))
        assertFalse("englische Fassung spricht von MB: $en", en.contains("MB"))
    }

    @Test
    fun `fehlende Zusatzangaben nennen den Grund`() {
        // Der Befund: Die Regel "nur uebernehmen, wenn jede Einheit das
        // Attribut hat" ist richtig, arbeitete aber still. Ein Modell mit
        // Textur kam ohne Texturkoordinaten an, alle Verlustfelder standen
        // auf 0. Die Meldung muss sagen, WAS fehlt und WARUM es nicht
        // halb gefuellt wurde.
        val de1 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "1", StringsDe)
        val en1 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "1", StringsEn)
        val de2 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "3", StringsDe)
        val en2 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, "3", StringsEn)
        assertTrue("deutsche Fassung nennt den Grund nicht: $de1",
            de1.contains("Bauteile"))
        assertTrue("englische Fassung nennt den Grund nicht: $en1",
            en1.contains("every part"))
        assertTrue("Einzahl-Fassung nennt keine Anzahl im Plural: $de2",
            de2.contains("3"))
        assertNotEquals("Einzahl und Mehrzahl sind gleich: $de1 / $de2", de1, de2)
        assertNotEquals("Einzahl und Mehrzahl sind gleich: $en1 / $en2", en1, en2)
    }

    @Test
    fun `verworfene Knochen haben eine eigene Meldung`() {
        // Der Befund (Kapitel 86): Ein verworfenes JOINTS_0/WEIGHTS_0 zaehlte
        // als `droppedAttributes`, und die Meldung dazu sagt "lag nicht fuer
        // alle Bauteile vor: Texturkoordinaten, Normalen oder Farben". Ein
        // Knochenindex ist keins davon — der Satz beschrieb etwas, das nicht
        // stimmte. Jetzt gibt es eine eigene Ursache mit eigenem Wortlaut.
        val de1 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_SKINNING_DROPPED, "1", StringsDe)
        val en1 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_SKINNING_DROPPED, "1", StringsEn)
        // Die Meldung muss die Ursache nennen: Knochen/Gewichte, nicht Farben.
        assertTrue("deutsche Fassung nennt die Knochen nicht: $de1",
            de1.contains("Knochen"))
        assertTrue("deutsche Fassung nennt die Gewichte nicht: $de1",
            de1.contains("Gewichte"))
        assertTrue("englische Fassung nennt die Knochen nicht: $en1",
            en1.contains("joint"))
        assertTrue("englische Fassung nennt die Gewichte nicht: $en1",
            en1.contains("weights"))
        // Und sie darf nicht behaupten, es fehlten Texturkoordinaten oder
        // Farben — genau das war der Fehler.
        assertFalse("deutsche Fassung spricht von Texturkoordinaten: $de1",
            de1.contains("Texturkoordinaten"))
        assertFalse("englische Fassung spricht von Farben: $en1",
            en1.contains("colours"))
        // Sie muss sagen, was gespeichert ist: die starre Pose.
        assertTrue("deutsche Fassung nennt das Ergebnis nicht: $de1",
            de1.contains("starre Pose"))
        assertTrue("englische Fassung nennt das Ergebnis nicht: $en1",
            en1.contains("rigid pose"))
    }

    @Test
    fun `die Meldung ueber unbrauchbare Werte zaehlt Werte, nicht Eckpunkte`() {
        // Der Befund (Kapitel 92): Die Einzahl-Fassung sprach von einem
        // "Eckpunkt", der Zaehler zaehlt aber WERTE. Ein Eckpunkt hat drei,
        // und ein einzelner falscher Wert verschiebt ihn nur in einer
        // Achse. Der Satz behauptete damit etwas Staerkeres als der Fehler.
        val de1 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_NON_FINITE, "1", StringsDe)
        val en1 = BridgeMessages.text(
            BridgeMessages.Kind.WEBGL_NON_FINITE, "1", StringsEn)
        assertTrue("deutsche Fassung spricht von einem Eckpunkt: $de1",
            !de1.contains("Eckpunkt"))
        // Seit Kapitel 94 zaehlen alle Attribute mit — der Text nennt
        // darum "Wert", nicht "Positionswert". Beides ist richtig: Er darf
        // nicht von einem ECKPUNKT sprechen (zu stark) und nicht von
        // POSITIONEN allein (zu eng).
        assertTrue("deutsche Fassung nennt keinen Wert: $de1",
            de1.contains("Wert"))
        assertFalse("deutsche Fassung ist wieder zu eng: $de1",
            de1.contains("Positionswert"))
        assertTrue("englische Fassung spricht von einer Ecke: $en1",
            !en1.contains("corner"))
        assertTrue("englische Fassung nennt keinen Wert: $en1",
            en1.contains("value"))
        assertFalse("englische Fassung ist wieder zu eng: $en1",
            en1.contains("position value"))
        // Und sie muss sagen, was getan wurde: auf 0 gesetzt.
        assertTrue("deutsche Fassung nennt das Ergebnis nicht: $de1",
            de1.contains("0 gesetzt"))
        assertTrue("englische Fassung nennt das Ergebnis nicht: $en1",
            en1.contains("set to 0"))
    }

    @Test
    fun `die Skinning-Meldung ist von der Attributmeldung verschieden`() {
        // Sonst waere die Trennung nur im Code, nicht in der Anzeige.
        for (count in listOf("1", "3")) {
            val skin = BridgeMessages.text(
                BridgeMessages.Kind.WEBGL_SKINNING_DROPPED, count, StringsDe)
            val attr = BridgeMessages.text(
                BridgeMessages.Kind.WEBGL_DROPPED_ATTRIBUTES, count, StringsDe)
            assertNotEquals("gleicher Text bei $count: $skin", skin, attr)
        }
    }

    @Test
    fun `jede Meldungsart hat einen Absender`() {
        // Kapitel 109: Fuenf Meldungsarten waren deklariert, uebersetzt und
        // in `when`-Zweigen behandelt — aber niemand hat sie je gesendet:
        // DECODED_OK, DECODE_FAILED, NEEDS_DECODER, EMPTY_ANIMATION_CHANNELS
        // und TOO_LARGE.
        //
        // Gefunden hat sie keine Kompilierfehlermeldung. Der Name kam ausser
        // im Enum nur im eigenen `when`-Zweig und in der Sprachdatei vor —
        // das kompiliert, sieht vollstaendig aus und laeuft nie.
        //
        // Der Test macht dieselbe Suche, aber strenger: Er ignoriert das
        // ganze i18n-Verzeichnis. Dort steht der Name immer (Enum, Zweig,
        // Uebersetzung) — wer es mitzaehlt, findet nie einen Fehlenden.
        // Zwei Pfade, wie ueberall in dieser Testklasse: In der CI ist das
        // Arbeitsverzeichnis app/, lokal das Repo-Wurzelverzeichnis. Ein
        // Ableiten ueber parentFile() geht schief — es landet bei
        // .../com/threed, nicht beim Quellbaum (in der CI genau so passiert).
        val basis = listOf(java.io.File("src/main"), java.io.File("app/src/main"))
            .firstOrNull { it.isDirectory } ?: error("Quellbaum nicht gefunden")
        val dateien = basis.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "js") }
            .filter { !it.path.contains("/ui/i18n/") }
            .toList()
        assertTrue("keine Quelldateien gefunden", dateien.size > 20)
        val inhalte = dateien.map { it.readText() }

        val ohneAbsender = BridgeMessages.Kind.entries.filter { kind ->
            val muster = Regex("\\b" + Regex.escape(kind.name) + "\\b")
            inhalte.none { muster.containsMatchIn(it) }
        }
        assertTrue(
            "Meldungsarten ohne Absender: ${ohneAbsender.map { it.name }}",
            ohneAbsender.isEmpty()
        )
    }

    @Test
    fun `a single failed save names its reason in the chosen language`() {
        // Kapitel 109: Beim einzelnen Modell stand hier `"Fehler: " + e.message`.
        // Der Text kam aus ModelRepository und war ein fertiger deutscher
        // Satz — in der englischen Oberflaeche genauso deutsch.
        //
        // Und die Groesse fehlte: Der Satz lautete "Modell ist groesser als
        // das Limit von 200 MB", waehrend das Limit in den Einstellungen
        // steht und sich seit dem Start geaendert haben kann.
        val de = StringsDe.saveFailedWithReasonFmt(StringsDe.saveFailedTooLarge, "200 MB")
        val en = StringsEn.saveFailedWithReasonFmt(StringsEn.saveFailedTooLarge, "200 MB")

        assertTrue("Grund fehlt: $de", de.contains(StringsDe.saveFailedTooLarge))
        assertTrue("Groesse fehlt: $de", de.contains("200 MB"))
        assertTrue("englischer Text ist deutsch: $en", en.contains(StringsEn.saveFailedTooLarge))
        assertTrue("Groesse fehlt: $en", en.contains("200 MB"))
        assertNotEquals("beide Sprachen gleich", de, en)
    }

    @Test
    fun `a failed save without detail reads as a sentence`() {
        // HTTP 500 ohne Zusatz, oder eine Ursache ohne Details: keine leere
        // Klammer am Ende.
        val text = StringsDe.saveFailedWithReasonFmt(StringsDe.saveFailedUnknown, "")
        assertFalse("leere Klammer: $text", text.contains("()"))
        assertFalse("Leerzeichen vor Satzende", text.endsWith(" "))
        assertTrue(text.contains(StringsDe.saveFailedUnknown))
    }

    @Test
    fun `ein Nullvektor als Normale wird als solcher benannt`() {
        // Kapitel 112: Das ist der einzige Normalenfehler, der nicht
        // reparierbar ist. Die Meldung muss das sagen, statt ihn als
        // "Attribut fehlt" zu verbuchen.
        val de = StringsDe.bridgeWebglZeroNormalsFmt(973)
        assertTrue("Anzahl fehlt: $de", de.contains("973"))
        assertTrue("Richtung nicht erwaehnt: $de", de.contains("Richtung"))
        val en = StringsEn.bridgeWebglZeroNormalsFmt(973)
        assertTrue("Anzahl fehlt: $en", en.contains("973"))
        assertNotEquals("beide Sprachen gleich", de, en)
    }

    @Test
    fun `ein einzelner Nullvektor liest sich im Singular`() {
        // "1 Flaechennormalen waren" waere falsch — die Zahl entscheidet
        // ueber die Form, wie bei allen anderen Zaehlermeldungen.
        assertTrue(StringsDe.bridgeWebglZeroNormalsFmt(1).contains("Eine"))
        assertTrue(StringsEn.bridgeWebglZeroNormalsFmt(1).contains("One"))
    }

    // ------------------------------------------------------------------
    // Kapitel 114/115: neue Meldungen
    // ------------------------------------------------------------------

    @Test
    fun `begrenzte Farben nennen die Zahl der Komponenten`() {
        // Kapitel 114: Die Zahl ist die der Komponenten, nicht der Vertices.
        // Sie muss im Text stehen, sonst ist der Hinweis nicht nachpruefbar.
        val de = StringsDe.bridgeWebglClampedColorsFmt(4000)
        assertTrue("Anzahl fehlt: $de", de.contains("4000"))
        assertTrue("Bereich nicht genannt: $de", de.contains("0 bis 1"))
        val en = StringsEn.bridgeWebglClampedColorsFmt(4000)
        assertTrue("Anzahl fehlt: $en", en.contains("4000"))
        assertNotEquals("beide Sprachen gleich", de, en)
    }

    @Test
    fun `ein begrenzter Farbwert liest sich im Singular`() {
        assertTrue(StringsDe.bridgeWebglClampedColorsFmt(1).contains("Ein Farbwert"))
        assertTrue(StringsEn.bridgeWebglClampedColorsFmt(1).contains("One color value"))
    }

    @Test
    fun `die Begrenzung sagt, dass Farben kraeftiger sein koennen`() {
        // Begrenzen ist nicht verlustfrei: Ein Wert von 2.5 war doppelt so
        // hell wie 1.0 und ist es danach nicht mehr. Das muss dastehen,
        // statt "Farben korrigiert" zu behaupten.
        val de = StringsDe.bridgeWebglClampedColorsFmt(4000)
        assertTrue("Verlust nicht erwaehnt: $de", de.contains("kräftiger"))
        val en = StringsEn.bridgeWebglClampedColorsFmt(4000)
        assertTrue("Verlust nicht erwaehnt: $en", en.contains("stronger"))
    }

    @Test
    fun `ein abgestuerzter Renderer wird als solcher gemeldet`() {
        // Kapitel 115: Ohne diese Meldung bliebe eine graue Flaeche stehen,
        // die bei jedem Tippen abstuerzt.
        val de = StringsDe.rendererGoneCrash()
        assertTrue("kein Hinweis auf erneut laden: $de", de.contains("erneut"))
        assertTrue("nicht als Seitenproblem benannt: $de", de.contains("Seite"))
        val en = StringsEn.rendererGoneCrash()
        assertNotEquals("beide Sprachen gleich", de, en)
    }

    @Test
    fun `Speichermangel und Absturz sind unterscheidbar`() {
        // Der Nutzer kann nur beim Speichermangel etwas tun. Beide Faelle
        // gleich zu melden hiesse, den einzigen Rat zu verschweigen.
        val speicher = StringsDe.rendererGoneMemory()
        val absturz = StringsDe.rendererGoneCrash()
        assertNotEquals("beide Faelle gleich formuliert", speicher, absturz)
        assertTrue("Rat fehlt: $speicher", speicher.contains("Apps"))
    }
}
