package com.threed.app.extraction

import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Sammelt Chunks eines Szene-Exports **auf der Platte** statt im Speicher.
 *
 * Vorher lagen die Chunks in einem `ByteArrayOutputStream`. Das hatte zwei
 * Folgen, die auf echten Geräten zum Absturz führen:
 *
 *  1. Die Prüfung „> 512 MB" konnte nie greifen — Android beendet den
 *     Prozess lange vorher (Heap-Limit liegt je nach Gerät bei 128–512 MB).
 *     Der Kommentar im Code versprach eine Grenze, die es nicht gab.
 *  2. Für die Übergabe an das Repository wurde zusätzlich
 *     `toByteArray()` aufgerufen, also der **doppelte** Speicher belegt.
 *
 * Jetzt schreibt jeder Chunk sofort in eine temporäre Datei; beim
 * Abschluss wird die Datei an das Repository übergeben und bleibt danach
 * als Modelldatei bestehen (kein Kopieren). Die Obergrenze ist eine
 * echte, vorab geprüfte Grenze — überschritten wird abgebrochen, nicht
 * „später aufgeräumt".
 *
 * Threads: `append` läuft auf dem WebView-Thread, `finish`/`abort` können
 * von überall kommen — daher synchronized je Auftrag.
 */
class SceneExportStore(
    private val dir: File,
    /** Gesamtobergrenze über alle laufenden Aufträge (Bytes, 0 = unbegrenzt). */
    @Volatile var totalLimitBytes: Long = 0L,
    /** Obergrenze je Auftrag (Bytes, 0 = unbegrenzt). */
    @Volatile var jobLimitBytes: Long = 0L,
    /** Uhr; in Tests ersetzbar, damit Fristen ohne Warten pruefbar sind. */
    private val clock: () -> Long = System::currentTimeMillis
) {

    /** Ein laufender Export. */
    class Job internal constructor(
        val jobId: String,
        val engine: String,
        val expectedBytes: Long,
        val file: File,
        /** Seite, die den Export gestartet hat; unveraendert bis finish(). */
        val sourcePage: String,
        /**
         * Uhr fuer Start- und Schreibmarke.
         *
         * Sie ist ein Parameter, damit Tests Zeit ohne Warten pruefen
         * koennen. Ohne sie liessen sich nur Zeitstempel faelschen — und
         * genau so ein Test war beim ersten Versuch falsch herum.
         */
        internal val clock: () -> Long = System::currentTimeMillis
    ) {
        val startedAt: Long = clock()

        /**
         * Zeitpunkt des letzten Schreibvorgangs.
         *
         * Der Befund: Aufgeraeumt wurde nach [startedAt]. Ein grosser Export
         * schickt aber ueber viele Minuten Chunks — wurde er dabei als
         * veraltet geloescht, gingen alle weiteren Chunks verloren und der
         * Export endete ohne Datei. Gemessen wird deshalb die Untaetigkeit,
         * nicht das Alter.
         */
        @Volatile
        internal var lastWriteAt: Long = startedAt

        internal val out = FileOutputStream(file)

        /** Geschriebene Bytes; nur unter dem Lock dieses Auftrags lesen. */
        @Volatile
        internal var written: Long = 0L

        @Volatile
        var failed: Boolean = false

        @Volatile
        var failureReason: Failure? = null
    }

    /** Warum ein Export abgebrochen wurde. */
    enum class Failure {
        /** Die Grenze je Export ist erreicht. */
        TOO_LARGE,

        /**
         * Die Gesamtgrenze ueber alle Exporte ist erreicht. Kapitel 117:
         * Vorher hiess auch das TOO_LARGE, und die Meldung nannte die Grenze
         * JE EXPORT (512 MB) — obwohl die Gesamtgrenze (1 GB) der Grund war.
         * Der Nutzer haette 512 MB frei geraeumt und es haette nicht geholfen.
         */
        TOTAL_TOO_LARGE,

        WRITE_ERROR,

        TOO_MANY,

        /** Eine bereits offene ID darf den Auftrag/Stream nicht ersetzen. */
        DUPLICATE_ID
    }

    private val jobs = ConcurrentHashMap<String, Job>()

    val activeCount: Int get() = jobs.size

    /**
     * Wurzelverzeichnis der Zwischendateien.
     *
     * Sichtbar fuer die Tests: Sie muessen eine verwaiste Datei anlegen
     * koennen, ohne den Auftrag zu kennen — genau dieser Zustand ist der
     * Fehler, den [deleteOrphans] behebt.
     */
    internal fun dirForTest(): File = dir

    /**
     * Summe der bereits geschriebenen Bytes aller Aufträge.
     *
     * Der Wert ist ein Schnappschuss: `append` aktualisiert `written` unter
     * dem Lock des jeweiligen Auftrags, hier wird ohne diesen Lock gelesen.
     * Fuer die Grenzpruefung ist das bewusst so — sie soll die Groessen-
     * ordnung kennen, nicht byte-genau sein. Deshalb ist `written`
     * `@Volatile`: Ohne das koennte ein Thread den Stand eines anderen
     * Auftrags dauerhaft als 0 sehen und die Gesamtgrenze doppelt vergeben.
     */
    fun totalWrittenBytes(): Long = jobs.values.sumOf { it.written }

    /**
     * Beginnt einen Auftrag.
     * @return der Auftrag oder null, wenn abgelehnt (siehe [lastRefusal])
     */
    fun begin(
        jobId: String,
        engine: String,
        expectedBytes: Long,
        maxParallel: Int,
        sourcePage: String = ""
    ): Job? {
        if (!dir.exists()) dir.mkdirs()
        // Nie mehr als maxParallel gleichzeitig — jeder Auftrag hält eine
        // Datei offen.
        //
        // Der Befund: Geprueft wurde `jobs.size >= maxParallel`, eingetragen
        // wurde danach. Zwei Aufrufe (die Bruecke darf aus mehreren Frames
        // gleichzeitig kommen) sahen denselben Stand und wurden beide
        // angenommen; bei maxParallel = 1 waren es zwei offene Dateien.
        //
        // Pruefung und Eintrag liegen jetzt unter einem Lock, das nur fuer
        // diese kurze Strecke gehalten wird — nicht fuer das Schreiben.
        synchronized(beginLock) {
            if (jobs.containsKey(jobId)) {
                lastRefusal = Failure.DUPLICATE_ID
                return null
            }
            if (jobs.size >= maxParallel) {
                lastRefusal = Failure.TOO_MANY
                return null
            }
            val file = File(dir, "export_${clock()}_$jobId.part")
            val job = Job(jobId, engine, expectedBytes, file, sourcePage, clock)
            jobs[jobId] = job
            return job
        }
    }

    /** Nur fuer die Strecke Pruefung + Eintrag in [begin]; nie beim Schreiben. */
    private val beginLock = Any()

    /**
     * Kapitel 138: Das Lock fuer die GESAMTgrenze.
     *
     * `synchronized(job)` schuetzt genau einen Auftrag. `totalWrittenBytes()`
     * summiert aber ueber ALLE Auftraege — und zwar ohne Lock. Zwei Exports,
     * die gleichzeitig ein Byte mehr anmelden, sahen damit beide einen Stand,
     * der die Gesamtgrenze einhielt, und schrieben beide. Die Grenze galt
     * damit nur je Auftrag, nicht ueber alle.
     *
     * Sperrreihenfolge (ueberall gleich, deshalb kein Verklemmen):
     * erst `synchronized(job)`, darin `synchronized(totalLock)`.
     * Kein anderer Pfad nimmt `totalLock`.
     */
    private val totalLock = Any()

    /** Grund der letzten Ablehnung (für die Meldung an den Nutzer). */
    @Volatile
    var lastRefusal: Failure? = null

    /**
     * Wie viele Auftraege wurden abgebrochen, weil der Nutzer den Browser
     * verlassen hat? Kapitel 117: Die Zahl ist die Begruendung fuer eine
     * Meldung — ohne sie waere "abgebrochen" nicht von "nie gestartet" zu
     * unterscheiden.
     */
    @Volatile
    var abandonedCount: Int = 0
        private set

    /**
     * Hängt dekodierte Bytes an einen Auftrag.
     * @return false, wenn der Auftrag nicht (mehr) existiert
     */
    fun append(jobId: String, bytes: ByteArray): Boolean {
        val job = jobs[jobId] ?: return false

        // Kapitel 138: EINE Grenzpruefung, an EINER Stelle, mit EINEM Grund.
        //
        // Vorher standen hier zwei Pruefungen derselben Bedingungen. Die erste
        // lief ungesperrt und unterschied den Grund (Kapitel 117), die zweite
        // lief unter dem Lock und setzte IMMER `Failure.TOO_LARGE`. Welcher
        // Grund am Ende stand, hing damit davon ab, welche Pruefung zuerst
        // anschlug — und die ungesperrte kam immer zuerst.
        //
        // Ueber 74240 Kombinationen aus written/size/andere/jobLimit/
        // totalLimit verglichen, lieferten die beiden Pruefungen in 14919
        // Faellen VERSCHIEDENE Gruende: immer dann, wenn die Gesamtgrenze
        // greift und die Grenze je Export nicht. In der Praxis also genau
        // dann, wenn ein zweiter Export den Speicher fuellt — der Nutzer
        // bekam "512 MB" genannt, obwohl die 1 GB die Ursache war.
        //
        // Ausserdem war die erste Pruefung ungesperrt: Sie las `written`
        // ohne Lock und konnte einen Abbruch setzen, den die zweite Pruefung
        // dann nicht mehr sah (`if (job.failed) return true`).
        //
        // Beides faellt weg, wenn es nur eine Pruefung gibt — und die gehoert
        // unter das Lock, weil sie `written` liest. Beide Zahlen kennt nur
        // diese Stelle, also steht die Unterscheidung auch hier.
        synchronized(job) {
            if (job.failed) return true // bereits abgebrochen, nichts mehr tun
            // Kapitel 138: Pruefung UND Buchfuehrung liegen unter EINEM Lock,
            // das ueber alle Auftraege gilt. Vorher wurde die Gesamtgrenze
            // unter dem Lock JE AUFTRAG geprueft — zwei Exports, die
            // gleichzeitig anmeldeten, sahen beide einen zulaessigen Stand und
            // schrieben beide. Gemessen im Modell: Gesamtgrenze 100, zwei
            // Auftraege mit je 60 Bytes schrieben 120.
            synchronized(totalLock) {
                val next = job.written + bytes.size
                val jobLimitHit = jobLimitBytes > 0 && next > jobLimitBytes
                // Gesamtgrenze: der neue Chunk zählt mit. Die alte Prüfung sah
                // nur den Stand VOR dem Schreiben — die Grenze konnte dadurch
                // um die Größe eines Chunks überschritten werden.
                val others = totalWrittenBytes() - job.written
                val totalLimitHit = totalLimitBytes > 0 && (others + next) > totalLimitBytes
                if (jobLimitHit || totalLimitHit) {
                    job.failed = true
                    // Kapitel 117: Der GRUND entscheidet ueber den genannten
                    // Grenzwert in der Meldung. `jobLimitHit` zuerst, weil das
                    // die Grenze ist, die der einzelne Export selbst gesetzt hat.
                    job.failureReason =
                        if (jobLimitHit) Failure.TOO_LARGE else Failure.TOTAL_TOO_LARGE
                    return true
                }
                try {
                    job.out.write(bytes)
                    job.written = next
                    job.lastWriteAt = job.clock()
                } catch (_: Exception) {
                    job.failed = true
                    job.failureReason = Failure.WRITE_ERROR
                }
            }
        }
        return true
    }

    /**
     * Schließt die Datei und gibt sie zurück. Der Auftrag ist danach
     * entfernt; der Aufrufer übernimmt die Datei.
     * @return Datei oder null, wenn der Auftrag fehlte/abgebrochen wurde
     */
    fun finish(jobId: String): Job? {
        // Auch eine unbekannte jobId hinterlaesst eine Datei, wenn die Seite
        // sie angelegt hat: Der Aufrufer (finishSceneExport) hat dann keine
        // Moeglichkeit mehr, sie zu loeschen. Deshalb wird hier aufgeraeumt
        // und null zurueckgegeben — der Aufrufer meldet den Fehler.
        val job = jobs.remove(jobId) ?: run {
            dir.listFiles()
                ?.filter { it.name.endsWith("_$jobId.part") }
                ?.forEach { it.delete() }
            return null
        }
        synchronized(job) {
            try {
                job.out.close()
            } catch (_: Exception) {
                job.failed = true
                job.failureReason = Failure.WRITE_ERROR
            }
        }
        if (job.failed) {
            job.file.delete()
            return null
        }
        return job
    }

    /** Prüft ohne zu beenden, ob ein Auftrag abgebrochen wurde. */
    fun isFailed(jobId: String): Boolean = jobs[jobId]?.failed ?: false

    /**
     * Kapitel 117: Warum ein Auftrag abgebrochen wurde.
     *
     * Vorher gab es nur `isFailed` — der Grund war damit bekannt, aber nicht
     * abrufbar, und die Meldung nannte deshalb immer dieselbe Grenze.
     */
    fun failureReason(jobId: String): Failure? = jobs[jobId]?.failureReason

    /**
     * Loescht liegengebliebene .part-Dateien, die keinem Auftrag mehr
     * zugehoeren.
     *
     * Der Bedarf entstand real: Ein Export, dessen jobId dem Store nicht
     * (mehr) bekannt war, hinterliess eine Datei, die niemand mehr
     * aufraeumte — bei abgebrochenen Seiten sammelte sich so Speicher im
     * Cache. Diese Funktion ist das Sicherheitsnetz; sie wird beim Oeffnen
     * des Browsers und beim Aufraeumen aufgerufen.
     *
     * @return Anzahl geloeschter Dateien
     */
    fun deleteOrphans(): Int {
        if (!dir.exists()) return 0
        val known = jobs.keys
        return dir.listFiles()
            ?.filter { file ->
                file.name.endsWith(".part") && known.none { file.name.endsWith("_$it.part") }
            }
            ?.count { it.delete() }
            ?: 0
    }

    /**
     * Kapitel 117: Bricht alles ab, weil der Nutzer den Browser verlassen hat.
     *
     * @return Anzahl der abgebrochenen Auftraege. Der Aufrufer meldet die
     *         Zahl — ein stiller Abbruch sieht aus wie ein Absturz.
     */
    fun abortAllForLeave(): Int {
        val offen = jobs.keys.toList()
        offen.forEach { abort(it) }
        abandonedCount += offen.size
        return offen.size
    }

    /** Bricht einen Auftrag ab und löscht seine Datei. */
    fun abort(jobId: String) {
        val job = jobs.remove(jobId) ?: return
        synchronized(job) {
            try {
                job.out.close()
            } catch (_: Exception) {
                // Datei wird ohnehin gelöscht
            }
        }
        job.file.delete()
    }

    /**
     * Räumt Aufträge auf, die seit [staleMs] nichts mehr geschrieben haben.
     *
     * Ohne das bleibt eine abgebrochene Seite eine offene Datei plus
     * Speicherverbrauch zurück — niemand ruft mehr `finish`.
     *
     * Der Befund: Gemessen wurde das Alter ab [Job.startedAt]. Ein grosser
     * Export schickt aber ueber viele Minuten Chunks; wurde er waehrenddessen
     * aufgeraeumt, gingen alle weiteren Chunks verloren und am Ende fehlte
     * die Datei. Ein laufender Export ist nicht veraltet, auch wenn er alt
     * ist — veraltet ist, was nichts mehr schreibt.
     */
    fun pruneStale(staleMs: Long): Int {
        val cutoff = clock() - staleMs
        var removed = 0
        jobs.entries.removeIf { entry ->
            val stale = entry.value.lastWriteAt < cutoff
            if (stale) {
                synchronized(entry.value) {
                    try {
                        entry.value.out.close()
                    } catch (_: Exception) {
                        // Datei wird gelöscht
                    }
                }
                entry.value.file.delete()
                removed++
            }
            stale
        }
        return removed
    }

    /** Bricht alles ab (z. B. beim Verlassen der Seite). */
    fun abortAll() {
        jobs.keys.toList().forEach { abort(it) }
    }
}
