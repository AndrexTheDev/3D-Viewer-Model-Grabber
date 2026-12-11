package com.threed.app.extraction

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Externe Dateiverweise in einer glTF-JSON.
 *
 * Der Befund: Viele Seiten liefern `scene.gltf` **neben** `scene.bin` und
 * Texturen. Die App laedt nur die `.gltf` — danach steht ein Eintrag in der
 * Bibliothek, dessen Vorschau scheitert und dessen Export in jedem Programm
 * unbrauchbar ist, weil die Geschwisterdateien fehlen. Ohne Hinweis.
 *
 * Nach glTF 2.0 (Sind Implementierungen verpflichtet, nur eingebettete und
 * **relative** externe Referenzen zu unterstuetzen) sind genau drei Faelle
 * zu unterscheiden:
 *
 *  - **eingebettet**: `data:`-URI oder `bufferView`-Verweis — immer in Ordnung
 *  - **relativ**: `scene.bin`, `textures/base.png` — braucht die
 *    Geschwisterdatei, die wir nicht haben
 *  - **absolut/fern**: `http://…`, `/pfad/…`, `../raus` — erst recht nicht da
 *
 * Haeufigster Fall ist der mittlere, und genau der ist der toedliche: Die
 * Datei sieht vollstaendig aus, ist es aber nicht.
 */
object GltfReferences {

    /** Art eines Verwweises. */
    enum class Kind {
        /** `data:`-URI — die Daten stecken in der JSON. */
        EMBEDDED,

        /** Relativer Pfad auf eine Geschwisterdatei. */
        RELATIVE,

        /** Absolute URL (http, https, protokollrelativ). */
        REMOTE,

        /** Absoluter Dateisystempfad oder Pfad mit `..`. */
        UNSAFE
    }

    data class Reference(
        val uri: String,
        val kind: Kind,
        /** Wo der Verweis steht: "buffers[0]", "images[2]". */
        val location: String
    )

    data class Result(
        val references: List<Reference> = emptyList(),
        /** Nutzbare Verweise (eingebettet). */
        val embeddedCount: Int = 0
    ) {
        /**
         * Externe Verweise, die ohne weitere Datei fehlen.
         *
         * Alle drei Arten zaehlen: RELATIVE (Geschwisterdatei), REMOTE
         * (anderer Host) und UNSAFE (absoluter Pfad). Sie alle muessen
         * geladen werden, damit die Datei nutzbar ist.
         */
        val external: List<Reference>
            get() = references.filter { it.kind != Kind.EMBEDDED }

        /**
         * Kapitel 143: Wie viele Dateien wirklich nachgeladen werden.
         *
         * Der Befund: `ModelRepository` meldete dem Nutzer
         * `references.external.size` — und das zaehlt auch **absolute URLs**.
         * Fuer eine .gltf mit `"uri": "https://cdn2.example/x.bin"` stand
         * damit "1 Begleitdatei wird geladen" auf dem Schirm, waehrend keine
         * einzige nachgeladen wurde: Die URL ist schon absolut, `resolve`
         * gibt sie unveraendert zurueck und `fetch` holt sie.
         *
         * Zaehlbar ist nur, was gegen die Basis aufgeloest werden muss —
         * also RELATIVE und UNSAFE. Genau das sagt [neededFiles] seit jeher;
         * gelesen hat es niemand.
         */
        val loadCount: Int
            get() = external.count { it.kind == Kind.RELATIVE || it.kind == Kind.UNSAFE }

        /** Die Datei ist ohne weitere Dateien vollstaendig nutzbar. */
        val isSelfContained: Boolean get() = external.isEmpty()

        /** Geschwisterdateien, die gebraucht wuerden (nur eindeutige, sortiert). */
        val neededFiles: List<String>
            get() = external
                .filter { it.kind == Kind.RELATIVE || it.kind == Kind.UNSAFE }
                .map { it.uri }
                .distinct()
                .sorted()
    }

    /**
     * Liest `buffers[].uri` und `images[].uri` aus der glTF-JSON.
     *
     * Bewusst nur diese beiden Stellen: Nach glTF 2.0 sind sie die einzigen,
     * die auf externe Dateien zeigen koennen. Alles andere (Accessors,
     * BufferViews) verweist auf Indizes, nicht auf Dateien.
     */
    fun scan(root: JsonObject): Result {
        val refs = mutableListOf<Reference>()
        var embedded = 0

        root.arrayOrNull("buffers")?.forEachIndexed { index, element ->
            val obj = element as? JsonObject ?: return@forEachIndexed
            // Ein Buffer ohne uri ist der BIN-Chunk eines GLB — eingebettet,
            // kein Verweis. Genau so sieht eine mit glTF-Pipeline erzeugte
            // .gltf aus, wenn sie kein .bin daneben braucht.
            if (obj["uri"] == null) {
                embedded++
                return@forEachIndexed
            }
            classify(obj, "buffers[$index]")?.let {
                refs += it
                if (it.kind == Kind.EMBEDDED) embedded++
            }
        }

        root.arrayOrNull("images")?.forEachIndexed { index, element ->
            val obj = element as? JsonObject ?: return@forEachIndexed
            // Ein Bild mit bufferView statt uri ist eingebettet — kein Verweis.
            if (obj["bufferView"] != null && obj["uri"] == null) {
                embedded++
                return@forEachIndexed
            }
            classify(obj, "images[$index]")?.let {
                refs += it
                if (it.kind == Kind.EMBEDDED) embedded++
            }
        }

        return Result(references = refs, embeddedCount = embedded)
    }

    /** Ordnet eine `uri` ein; null wenn kein Verweis vorhanden ist. */
    private fun classify(obj: JsonObject, location: String): Reference? {
        val uri = (obj["uri"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (uri.isEmpty()) return null
        return Reference(uri = uri, kind = kindOf(uri), location = location)
    }

    /** Einordnung einer URI nach ihrer Form — nicht nach ihrem Inhalt. */
    fun kindOf(uri: String): Kind {
        val lower = uri.lowercase()
        return when {
            lower.startsWith("data:") -> Kind.EMBEDDED
            // Protokollrelativ: "//host/pfad" — immer fern.
            lower.startsWith("//") -> Kind.REMOTE
            REMOTE_SCHEMES.any { lower.startsWith(it) } -> Kind.REMOTE
            // Absoluter Pfad im Dateisystem oder Ausbruch aus dem Verzeichnis.
            lower.startsWith("/") || lower.startsWith("\\") -> Kind.UNSAFE
            lower.split('/', '\\').any { it == ".." } -> Kind.UNSAFE
            // Windows-Laufwerk.
            lower.length > 1 && lower[1] == ':' -> Kind.UNSAFE
            else -> Kind.RELATIVE
        }
    }

    private val REMOTE_SCHEMES = listOf(
        "http://", "https://", "ftp://", "file://", "blob:", "content://"
    )

    private fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
}
