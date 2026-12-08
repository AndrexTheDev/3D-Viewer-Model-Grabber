package com.threed.app.extraction

/**
 * Entscheidet, ob eine im Netzwerkverkehr gesehene URL als *Modellkandidat*
 * gemeldet wird.
 *
 * Warum das eine eigene, getestete Stelle braucht: Die reine
 * Pfad-Heuristik („enthält `model`, `mesh`, `3d`, `asset` …") ist im
 * Netzwerkverkehr zu grob. Bei „Alle speichern" landeten damit
 * `…/model-viewer.js`, jede Textur unter `/assets/` und jeder
 * Analytics-Ping in der Bibliothek — der Nutzer bekam JavaScript-Dateien
 * als „Modelle" angezeigt.
 *
 * Regeln:
 *  1. Bekannter Code-, Bild- oder Ton-Typ (`.js`, `.css`, `.png`, …):
 *     niemals melden, egal wie der Pfad aussieht.
 *  2. Bekannte Modell-Endung am Dateinamen: immer melden.
 *  3. Ohne Endung: nur melden, wenn der Pfad einen Modell-Hinweis enthält
 *     (`/api/asset/7f3a`). Diese Fälle sind Kandidaten — ob wirklich ein
 *     Modell ankommt, entscheiden die Bytes beim Speichern
 *     ([ModelVerdict]); ein Kandidat ohne Modellinhalt wird verworfen statt
 *     in der Bibliothek zu landen.
 */
object NetworkModelFilter {

    /** Endungen, die niemals ein Modell sind, auch wenn der Pfad passt. */
    val NON_MODEL_EXTENSIONS = setOf(
        "js", "mjs", "cjs", "css", "map", "html", "htm", "php", "asp", "aspx",
        "jsp", "json", "xml", "txt", "csv", "pdf", "md",
        "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "avif", "bmp",
        "woff", "woff2", "ttf", "otf", "eot",
        "mp4", "webm", "mkv", "mp3", "wav", "ogg", "m4a",
        "wasm", "swf", "exe", "apk", "dmg"
    )

    /** Dateiname des letzten Pfad-Abschnitts, ohne Query/Fragment. */
    fun fileName(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        return clean.substringAfterLast('/').substringAfterLast('\\')
    }

    /** Endung des Dateinamens in Kleinbuchstaben (ohne Punkt), sonst "". */
    fun extension(url: String): String {
        val name = fileName(url)
        if (!name.contains('.')) return ""
        val ext = name.substringAfterLast('.').lowercase()
        // Ein Punkt am Ende ("/bild.") ist keine Endung.
        return if (ext.isBlank() || name.endsWith(".")) "" else ext
    }

    /** True für `http`/`https`-Adressen. */
    fun isWebUrl(url: String): Boolean {
        val scheme = url.substringBefore("://", "").lowercase()
        return scheme == "http" || scheme == "https"
    }

    /**
     * True, wenn die URL im Netzwerkverkehr als Modellkandidat gemeldet
     * werden darf.
     */
    fun shouldReport(url: String): Boolean {
        if (!isWebUrl(url)) return false

        val ext = extension(url)
        if (ext.isNotEmpty() && NON_MODEL_EXTENSIONS.contains(ext)) return false

        // Begleitdateien sind keine Modelle: .bin gehoert zu .gltf, .mtl zu
        // .obj. Sie einzeln zu melden hiesse, dem Nutzer einen Eintrag
        // anzubieten, der sich nie oeffnen laesst.
        if (ModelDetector.isSiblingFile(url)) return false

        // Bekannte Modell-Endung: eindeutig
        if (ModelDetector.hasModelExtension(url)) return true

        // Ohne Endung: Kandidat nur bei Modell-Hinweis im Pfad
        return ext.isEmpty() && ModelDetector.looksLikeModelPath(url)
    }
}

/**
 * Ergebnis der Inhaltsprüfung vor dem Speichern.
 *
 * Der eigentliche Schutz gegen Datenmüll: Ob eine Datei ein Modell ist,
 * entscheiden die Bytes, nicht die URL. Ohne diese Prüfung konnte eine
 * Fehlerseite („404 Not Found" als HTML) oder ein Skript dauerhaft in der
 * Bibliothek landen — mit Format „glb", weil die Endung das behauptete.
 */
object ModelVerdict {

    /** Warum ein Inhalt nicht als Modell gespeichert wird. */
    enum class Reason {
        /** Inhalt ist ein Modell (oder ein plausibles davon). */
        NONE,

        /** Die Bytes sind leer. */
        EMPTY,

        /** Antwort war HTML — eine Fehler- oder Login-Seite statt eines Modells. */
        HTML,

        /** Ausdrücklich kein Modell (Skript, Stylesheet, Bild, Font, Video). */
        NOT_A_MODEL_TYPE,

        /** Nicht erkennbares Format; die App kann es nicht sinnvoll ablegen. */
        UNKNOWN_FORMAT,

        /** Die Datei ist größer als das eingestellte Limit. */
        TOO_LARGE
    }

    data class Result(
        val accepted: Boolean,
        val format: String,
        val reason: Reason
    ) {
        val isAccepted: Boolean get() = accepted
    }

    /**
     * Prüft Bytes und Metadaten einer Antwort.
     *
     * @param head die ersten Bytes der Antwort (mindestens 16, gern 512)
     * @param url Quell-URL
     * @param mimeType Content-Type der Antwort, falls bekannt
     */
    fun check(head: ByteArray, url: String, mimeType: String?): Result {
        if (head.isEmpty()) return Result(false, "", Reason.EMPTY)

        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()

        // HTML/Text zuerst: eine Fehlerseite hat oft eine harmlose Endung.
        if (mime.startsWith("text/html") || looksLikeHtml(head)) {
            return Result(false, "", Reason.HTML)
        }

        val sniffed = ModelDetector.sniffFormat(head)
        val fromUrl = if (ModelDetector.hasModelExtension(url)) {
            ModelDetector.formatFromUrl(url)
        } else {
            null
        }

        // Die Bytes zuerst, die MIME-Angabe danach.
        //
        // Der Befund: Hier stand die Ablehnung nach MIME **vor** der
        // Signaturpruefung. Ein echter GLB, den ein Server mit falschem
        // Content-Type ausliefert, wurde damit verworfen — und das ist kein
        // Ausnahmefall: `image/png`, `text/plain` und
        // `application/octet-stream` sind bei CDNs und Hobby-Servern
        // ueblich, weil die Endung unbekannt ist. Der Content-Type ist eine
        // Behauptung des Servers; der GLB-Header ist die Datei selbst.
        sniffed?.let { return Result(true, it, Reason.NONE) }

        // Ausdrücklich kein Modell: Skripte, Stylesheets, Bilder, Fonts …
        // Erst greifen, wenn die Bytes nichts Erkennbares sagen.
        if (mime.startsWith("text/css") || mime.startsWith("application/javascript") ||
            mime.startsWith("text/javascript") || mime.startsWith("image/") ||
            mime.startsWith("font/") || mime.startsWith("audio/") ||
            mime.startsWith("video/")
        ) {
            return Result(false, "", Reason.NOT_A_MODEL_TYPE)
        }

        fromUrl?.let { return Result(true, it, Reason.NONE) }

        // MIME kann ein Modell benennen, auch wenn die Bytes unbekannt sind
        if (mime.startsWith("model/")) {
            return Result(true, ModelDetector.detectFormat(head, url, mimeType), Reason.NONE)
        }

        return Result(false, "", Reason.UNKNOWN_FORMAT)
    }

    /** Grobe Erkennung eines HTML-Dokuments an den ersten Bytes. */
    fun looksLikeHtml(head: ByteArray): Boolean {
        // Führende Leerzeichen/BOM überspringen, dann auf "<" prüfen
        var i = 0
        if (head.size >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() &&
            head[2] == 0xBF.toByte()
        ) {
            i = 3
        }
        while (i < head.size && head[i].toInt().toChar().isWhitespace()) i++
        if (i >= head.size) return false
        val first = head[i].toInt().toChar()
        if (first != '<') return false
        val window = head.copyOfRange(i, minOf(head.size, i + 64))
            .toString(Charsets.ISO_8859_1)
            .lowercase()
        return window.startsWith("<!doctype") ||
            window.startsWith("<html") ||
            window.startsWith("<head") ||
            window.startsWith("<body") ||
            window.startsWith("<?xml")
    }
}
