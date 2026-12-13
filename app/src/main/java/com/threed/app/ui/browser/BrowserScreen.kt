package com.threed.app.ui.browser

import com.threed.app.ui.SnackbarTiming

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import com.threed.app.ui.i18n.languageSwitcher
import androidx.compose.ui.viewinterop.AndroidView
import com.threed.app.di.AppContainer
import com.threed.app.extraction.DetectedModel
import com.threed.app.extraction.ExtractorWebViewClient
import com.threed.app.extraction.JsBridge
import com.threed.app.extraction.LoginBrowser
import com.threed.app.extraction.LoginDomains
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Screen 1: Browser.
 * - URL-Leiste oben, WebView darunter (füllt den Screen).
 * - FAB "Extrahieren" löst den Szene-Re-Export aus (Strategie A).
 * - Erkannt-Panel (Bottom Sheet) listet alle Funde mit Quelle/Format
 *   und "Speichern"-Button (Strategien B/C/D).
 */
/**
 * Registriert die JS-Brücke. Alle exponierten Methoden in [JsBridge] tragen
 * @JavascriptInterface; Lint kann die Annotation bei Kotlin-Klassen in dieser
 * Konstellation nicht auflösen ("methods ... (T)"), daher die Unterdrückung.
 */
@SuppressLint("JavascriptInterface")
private fun attachJsBridge(view: WebView, jsBridge: JsBridge) {
    view.addJavascriptInterface(jsBridge, "ThreeDBridge")
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val t = com.threed.app.ui.i18n.strings

    // Sitzung aus dem Container: WebView, Brücke und Client überdauern den
    // Tab-Wechsel. Vorher entstand bei jedem Besuch dieses Bildschirms eine
    // neue WebView — die geöffnete Seite, eine laufende Anmeldung und alle
    // erkannten Modelle waren danach weg.
    val session = container.browserSession

    // Startseite aus den Einstellungen; ohne eigene Angabe ein Beispiel-
    // Viewer, damit die App beim ersten Start etwas Sinnvolles zeigt.
    val settingsValues = container.settings.current
    val startUrl = settingsValues.startUrl.ifBlank { DEFAULT_START_URL }
    val searchTemplate = settingsValues.searchTemplate
    // Adresse aus der Sitzung übernehmen, falls die WebView schon eine Seite
    // geladen hat (Rückkehr aus einem anderen Tab).
    var urlText by remember { mutableStateOf(session.webView?.url ?: startUrl) }
    var showSheet by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    // Laufender Status fuer lange Vorgaenge. Die Snackbar verschwindet nach
    // rund vier Sekunden — beim Entpacken dauert der Vorgang bis zu drei
    // Minuten. Ohne diese Anzeige sieht der Nutzer in der Zeit nichts und
    // kann nicht unterscheiden, ob die App arbeitet oder haengt.
    var busy by remember { mutableStateOf<BusyStatus.State?>(null) }
    var busyElapsed by remember { mutableLongStateOf(0L) }
    var isExtracting by remember { mutableStateOf(false) }
    var savedBefore by remember { mutableStateOf(0L) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    // Kapitel 115: Nach einem Renderer-Absturz ist die WebView unbrauchbar,
    // aber die Composition haelt sie ueber `remember` weiter fest. Ein
    // erneutes Laden braucht deshalb einen neuen Schluessel: die Epoche der
    // Sitzung. Sie zaehlt hoch, wenn die Sitzung ihre WebView vergisst.
    var webViewEpoch by remember(session) { mutableStateOf(0) }

    // Die WebView wird einmal gebaut und danach wiederverwendet.
    val webView = remember(session, webViewEpoch) {
        session.obtain(
            context = context,
            repository = container.repository,
            settings = container.settings,
            // Nach einem Prozess-Ende dort weitermachen, wo der Nutzer war.
            // Mitten in einer Anmeldung ist die Startseite ein Bruch.
            startUrl = session.resumeUrl(startUrl)
        )
    }
    val bridge = session.bridge!!
    val webViewClient = session.client!!

    val detected by bridge.detected.collectAsState()
    // Kapitel 151: `bridge.savedCount` wird hier nicht mehr beobachtet —
    // der Zaehler kam nie an, wenn „Alle speichern" gespeichert hat.
    // Die Ereignisse liefert `repository.saved` (Zaehler und ID zusammen).
    val errors by bridge.errors.collectAsState()
    val messages by bridge.messages.collectAsState()
    // Kapitel 154: Der Merksatz wird ABGELEITET, nicht gepflegt.
    //
    // Vorher kam `savedUrls` direkt aus der Bruecke: gesetzt beim Speichern,
    // geleert beim Seitenwechsel. Abgeleitet nie. Damit driftete er in zwei
    // Richtungen von der Bibliothek weg — nach dem Loeschen zeigte er ein
    // Haekchen fuer ein Modell, das nicht mehr existiert, und nach einem
    // Seitenwechsel fehlten alle Haekchen, obwohl nichts geloescht wurde.
    //
    // Die Bibliothek ist die Wahrheit; sie meldet sich ueber `observeModels`.
    // Kein Zuschlag aus der Bruecke: `markSaved` wird beim Loeschen nie
    // zurueckgenommen, eine Vereinigung braechte den Fehler zurueck. Und er
    // waere unnoetig — das Schreiben passiert VOR `markSaved`, und der
    // Room-Flow emittiert die neue Zeile selbst.
    // Dasselbe Muster wie in `LibraryScreen`: Flow merken, dann beobachten.
    val libraryFlow = remember(container.repository) { container.repository.observeModels() }
    val libraryModels by libraryFlow.collectAsState(initial = emptyList())
    val savedUrls = SavedUrlRule.fromLibrary(libraryModels)
    val messageCount by bridge.messageCount.collectAsState()
    val errorCount by bridge.errorCount.collectAsState()

    // Adresse beim ersten Aufbau der Sitzung übernehmen (die WebView hat
    // die Seite bereits geladen).
    LaunchedEffect(webView) {
        if (urlText.isBlank()) urlText = webView.url ?: startUrl
    }
    // Zurück-Taste: erst im Browser-Verlauf zurück, sonst normal beenden.
    // Ohne das schließt die Systemgeste die App, obwohl der Nutzer nur eine
    // Seite zurück wollte — bei mehrseitigen Login-Vorgängen sehr störend.
    androidx.activity.compose.BackHandler(enabled = canGoBack) {
        if (webView.canGoBack()) webView.goBack()
    }

    // Beim Verlassen dieses Bildschirms (Tab-Wechsel) wird die WebView nur
    // aus der Ansicht genommen — nicht zerstört. Zerstört wird sie erst
    // beim Ende der Activity (MainActivity ruft session.destroy()).
    DisposableEffect(webView) {
        onDispose { session.release() }
    }

    // Adressleiste mit der tatsächlich geladenen Seite synchron halten:
    // Navigation über Links, Weiterleitungen oder Login-Redirects soll
    // sichtbar werden (sonst zeigt das Feld dauerhaft die alte Adresse).
    DisposableEffect(webView, webViewClient) {
        webViewClient.onPageChanged = { loadedUrl, back, forward ->
            urlText = loadedUrl
            canGoBack = back
            canGoForward = forward
            // Fuer den Wiederaufbau nach einem Prozess-Ende merken.
            session.rememberPage(loadedUrl)
        }
        onDispose { webViewClient.onPageChanged = null }
    }

    // Kapitel 115: Stirbt der Renderer-Prozess, ist die WebView unbrauchbar.
    // Die Sitzung vergisst sie hier, damit ein erneutes Laden eine frische
    // baut, statt bei jedem Tippen eine RuntimeException auszuloesen.
    //
    // Die Epoche muss hochzaehlen, sonst liefert `remember(session)` beim
    // naechsten Recomposition dieselbe tote Instanz.
    DisposableEffect(webView, webViewClient) {
        webViewClient.onRendererGone = {
            session.onRendererGone()
            webViewEpoch += 1
        }
        onDispose { webViewClient.onRendererGone = null }
    }

    // Die Brücke erst nach der Konstruktion registrieren (explizite Typen).
    // Nur einmal pro WebView: Ein zweiter addJavascriptInterface-Aufruf auf
    // derselben Ansicht würde die Brücke doppelt registrieren (und jede
    // Meldung doppelt auslösen). Die Sitzung merkt sich, ob es geschah.
    LaunchedEffect(webView) {
        session.attachBridgeOnce { attachJsBridge(webView, bridge) }
    }

    // Kapitel 120: Der offene Datei-Rückruf der Seite.
    //
    // Er muss ausserhalb des WebChromeClient-Objekts liegen: Der Rueckruf
    // kommt nicht von dort, sondern vom Activity-Ergebnis, und beides muss
    // dieselbe Referenz sehen.
    var pendingFileCallback by remember {
        mutableStateOf<android.webkit.ValueCallback<Array<android.net.Uri>>?>(null)
    }

    // Der Dialog laeuft ueber die Activity, nicht ueber einen eigenen.
    // Den Intent bringt Android mit (`FileChooserParams.createIntent()`) —
    // inklusive der Rechte-Weitergabe an die WebView, die ein selbstgebauter
    // Intent nicht automatisch hat.
    //
    // Der Launcher wird ueber ein `var` gehalten, NICHT lokal als `val`:
    // Der WebChromeClient liegt in `remember { }` und wird nur einmal
    // gebaut — er saehe eine lokale Variable aus der ersten Komposition und
    // wuerde danach den alten Launcher benutzen. Ueber den Zustand bleibt die
    // Referenz fuer beide Seiten dieselbe.
    var filePicker by remember {
        mutableStateOf<androidx.activity.result.ActivityResultLauncher<android.content.Intent>?>(null)
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@rememberLauncherForActivityResult
        // Kapitel 152: Die Auswahl selbst aufloesen, nicht ueber
        // `FileChooserParams.parseResult`.
        //
        // `parseResult` liest nur `intent.getData()` (Chromium:
        // `AwContentsClient.parseFileChooserResult`). Eine Mehrfachauswahl
        // legt das System aber in `ClipData` ab und laesst `getData()` null —
        // `parseResult` liefert dann null, und null heisst fuer die Seite
        // „abgebrochen". Der Nutzer waehlt .gltf und Texturen, bestaetigt,
        // und auf der Seite passiert nichts.
        val data = result.data
        val auswahl = UploadResult.chosen(
            hasData = result.resultCode == android.app.Activity.RESULT_OK &&
                data?.data != null,
            dataCount = if (data?.data != null) 1 else 0,
            clipCount = data?.clipData?.itemCount ?: 0
        )
        val uris: Array<android.net.Uri>? = when (auswahl) {
            is UploadResult.Selection.None -> null
            is UploadResult.Selection.Many -> {
                val clip = data?.clipData
                // `getUri()` ist als nullable deklariert; ein Eintrag ohne URI
                // wuerde die Seite mit einem null-Element im Array beliefern.
                val ausClip = if (clip != null) {
                    (0 until clip.itemCount)
                        .mapNotNull { i -> clip.getItemAt(i).uri }
                        .takeIf { it.isNotEmpty() }
                } else null
                // Die vollstaendige Auswahl steht in ClipData; sonst data.
                ausClip?.toTypedArray() ?: data?.data?.let { arrayOf(it) }
            }
        }
        // null ist hier die richtige Antwort: Der Nutzer hat abgebrochen,
        // oder der Dialog lieferte nichts Verwertbares. Ohne diesen Aufruf
        // wartet die Seite fuer immer und jeder weitere Upload haengt.
        callback.onReceiveValue(uris)
    }
    // Einmal pro Komposition zuweisen — der Zustand haelt die Referenz.
    androidx.compose.runtime.SideEffect { filePicker = picker }

    // Login-Popups (target=_blank): im WebView öffnen, statt zu verwerfen.
    // Ohne diese Fensterverwaltung bleiben "Mit Google anmelden"-Popups leer.
    webView.webChromeClient = remember {
        object : android.webkit.WebChromeClient() {
            override fun onCreateWindow(
                view: android.webkit.WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message
            ): Boolean {
                // Ein temporäres Fenster fängt das Popup-Ziel ab und lädt es
                // im Hauptfenster — das erhält Sitzung und Cookies.
                val popup = android.webkit.WebView(view.context)
                popup.webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: android.webkit.WebView,
                        request: android.webkit.WebResourceRequest
                    ): Boolean {
                        val target = request.url.toString()
                        if (LoginDomains.requiresRealBrowser(target)) {
                            LoginBrowser.open(view.context, target)
                        } else {
                            view.loadUrl(target)
                        }
                        popup.destroy()
                        return true
                    }
                }
                val transport = resultMsg.obj as android.webkit.WebView.WebViewTransport
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            /**
             * Kapitel 120: Datei-Uploads der Seite.
             *
             * Ohne diesen Callback verwirft die WebView jede Dateianfrage
             * („The default behavior is that WebView will cancel all file
             * requests"). Der Nutzer tippt auf „Modell hochladen" einer
             * 3D-Seite, und es passiert nichts — kein Dialog, keine Meldung.
             *
             * Der Dialog wird hier **nicht** selbst gebaut: Android liefert
             * ihn mit `FileChooserParams.createIntent()`, und
             * `parseResult()` liest das Ergebnis. Beides kennt die
             * Eigenheiten der Datei-URIs, die ein selbstgebautes
             * `ACTION_GET_CONTENT` nicht kennt.
             */
            override fun onShowFileChooser(
                webView: android.webkit.WebView,
                filePathCallback: android.webkit.ValueCallback<Array<android.net.Uri>>,
                fileChooserParams: android.webkit.WebChromeClient.FileChooserParams
            ): Boolean {
                // Ein noch offener Rückruf muss abgesagt werden: Die Seite
                // wartet sonst auf ein Ergebnis, das nie kommt, und ein
                // zweiter Upload haengt.
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = filePathCallback

                val entscheidung = UploadPicker.plan(
                    UploadPicker.Request(
                        allowMultiple = fileChooserParams.mode ==
                            android.webkit.WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE,
                        allowDirectory = false
                    )
                )
                if (entscheidung == UploadPicker.Plan.RejectDirectory) {
                    pendingFileCallback = null
                    filePathCallback.onReceiveValue(null)
                    return true
                }
                return try {
                    filePicker?.launch(fileChooserParams.createIntent())
                        ?: throw IllegalStateException("kein Datei-Dialog verfuegbar")
                    true
                } catch (e: Exception) {
                    // Kein Datei-Dialog auf dem Geraet (selten, aber moeglich
                    // bei abgespeckten Systemen). Absagen statt haengen.
                    pendingFileCallback = null
                    filePathCallback.onReceiveValue(null)
                    false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t.tabBrowser) },
                actions = {
                    // Sprachumschalter: englische und deutsche Fassung liegen
                    // beide im Speicher, der Wechsel wirkt sofort — die
                    // WebView samt Anmeldung bleibt dabei bestehen.
                    val languageState = languageSwitcher
                    // `it` ist hier die deutsche Fassung; der Knopf zeigt
                    // immer die Sprache, auf die gewechselt wird.
                    TextButton(onClick = {
                        languageState.set(
                            if (languageState.language == com.threed.app.ui.i18n.Language.GERMAN) {
                                com.threed.app.ui.i18n.Language.ENGLISH
                            } else {
                                com.threed.app.ui.i18n.Language.GERMAN
                            }
                        )
                    }) {
                        Text(
                            if (languageState.language == com.threed.app.ui.i18n.Language.GERMAN) {
                                "EN"
                            } else {
                                "DE"
                            }
                        )
                    }
                    IconButton(onClick = { webView.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = t.reload)
                    }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = t.moreActions)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(t.openInBrowser) },
                            leadingIcon = {
                                Icon(Icons.Filled.OpenInBrowser, contentDescription = null)
                            },
                            onClick = {
                                showMenu = false
                                val target = webView.url ?: urlText
                                if (LoginBrowser.open(context, target)) {
                                    scope.launch {
                                        snackbar.showSnackbar(
                                            t.openedInBrowser
                                        )
                                    }
                                } else {
                                    scope.launch {
                                        snackbar.showSnackbar(t.noBrowserFound)
                                    }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(t.clearCookiesSignOut) },
                            leadingIcon = {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                            },
                            onClick = {
                                showMenu = false
                                webView.clearCache(true)
                                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                                android.webkit.CookieManager.getInstance().flush()
                                webView.reload()
                                scope.launch {
                                    snackbar.showSnackbar(t.signedOut)
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(t.goHome) },
                            leadingIcon = {
                                Icon(Icons.Filled.Home, contentDescription = null)
                            },
                            onClick = {
                                showMenu = false
                                webView.loadUrl(startUrl)
                            }
                        )
                    }
                }
            )
        },
        snackbarHost = {
            // Laufender Vorgang zuerst: eine Snackbar verschwindet nach
            // Sekunden, das Entpacken dauert Minuten.
            Column {
                busy?.let { state ->
                    BusyBanner(
                        label = state.label,
                        elapsedMs = busyElapsed,
                        isSlow = busyElapsed >= state.slowAfterMs,
                        slowHint = t.busyStillRunning
                    )
                }
                SnackbarHost(snackbar)
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                // Kapitel 119: Der Knopf war waehrend eines laufenden Exports
                // klickbar. Ein zweiter Klick startete eine zweite Stufenkette
                // parallel zur ersten — der Recorder hatte seine Aufzeichnung
                // nach dem ersten Export bereits geraeumt, die zweite Kette
                // fand `no-buffers` und meldete „Keine exportierbare Szene
                // gefunden", waehrend das Modell gerade gespeichert wurde.
                //
                // Die eigentliche Sperre sitzt in ExtractorWebViewClient
                // (ExportGate); hier wird sie nur sichtbar gemacht. Ein
                // `enabled` allein wuerde programmatische Aufrufe nicht
                // abfangen.
                onClick = {
                    // Der Klick selbst wird abgefangen: `enabled` gibt es
                    // bei diesem Knopf nicht, und die Sperre in der Bruecke
                    // ist die eigentliche Sicherung. Hier wird nur der
                    // Fortschritt nicht doppelt gestartet.
                    if (isExtracting) return@ExtendedFloatingActionButton
                    isExtracting = true
                    webViewClient.exportCurrentScene(webView) {
                        isExtracting = false
                    }
                },
                icon = {
                    if (isExtracting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null)
                    }
                },
                text = { Text(if (isExtracting) t.extracting else t.extract) }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Adressleiste: zeigt die AKTUELLE Seite, erlaubt Navigation.
            // Vorher war das Feld nur ein Eingabefeld für die Start-URL und
            // zeigte nie an, wo man sich befindet.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (webView.canGoBack()) webView.goBack() },
                    enabled = canGoBack
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t.back)
                }
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text(t.addressLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { navigateTo(webView, urlText, searchTemplate) }
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                // Vorwärts: war bisher mit „Adresse laden" belegt — der
                // eigentliche Verlauf war nicht erreichbar.
                IconButton(
                    onClick = { if (webView.canGoForward()) webView.goForward() },
                    enabled = canGoForward
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = t.forward)
                }
                // Eigener Knopf für „diese Adresse laden" — vorher war das
                // der Vorwärts-Pfeil, der dadurch den Verlauf nicht nutzte.
                TextButton(onClick = { navigateTo(webView, urlText, searchTemplate) }) {
                    Text(t.go)
                }
            }

            // WebView
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )

                // Badge: Anzahl erkannter Modelle
                if (detected.isNotEmpty()) {
                    AssistChip(
                        onClick = { showSheet = true },
                        label = { Text(t.modelsDetectedFmt(detected.size)) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    // Erkannt-Panel
    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(t.detectedModelsTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        t.detectedOnPageFmt(detected.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (detected.isNotEmpty()) {
                    TextButton(
                        enabled = !isSaving,
                        onClick = {
                            isSaving = true
                            scope.launch {
                                var ok = 0
                                var skipped = 0
                                val failedBy = SaveFailure.Tally()
                                var failed = 0
                                val all = detected.toList()
                                all.forEachIndexed { index, model ->
                                    try {
                                        // Fortschritt sichtbar machen — große
                                        // Modelle brauchen einige Sekunden.
                                        withContext(Dispatchers.Main) {
                                            snackbar.showSnackbar(
                                                t.savingFmt(index + 1, all.size)
                                            )
                                        }
                                        val outcome = container.repository.downloadIfNew(
                                            url = model.url,
                                            sourcePage = bridge.currentPageUrl,
                                            extractionSource = model.source
                                        )
                                        if (outcome.wasNew) ok++ else skipped++
                                        // Kapitel 153: Das Haekchen gehoert auf
                                        // den Erfolgspfad. Vorher stand dieser
                                        // Aufruf HINTER dem catch — auch ein
                                        // fehlgeschlagener Download wurde als
                                        // gespeichert markiert. Folge: Der Knopf
                                        // wurde zum Haekchen, und der einzige Weg
                                        // zu diesem Modell war versperrt.
                                        withContext(Dispatchers.Main) {
                                            bridge.markSaved(model.url)
                                        }
                                    } catch (e: Exception) {
                                        // Ursache behalten statt wegwerfen:
                                        // "1 fehlgeschlagen" ohne Grund liess
                                        // den Nutzer raten, was zu tun ist.
                                        failed++
                                        failedBy.add(SaveFailure.classify(e).cause)
                                    }
                                }
                                withContext(Dispatchers.Main) {
                                    val parts = mutableListOf<String>()
                                    if (ok > 0) parts += t.savedCountFmt(ok)
                                    if (skipped > 0) parts += t.alreadyPresentCountFmt(skipped)
                                    if (failed > 0) {
                                        // Statt "5 fehlgeschlagen" jetzt die
                                        // haeufigste Ursache dazu — fuenf
                                        // verschiedene Gruende als Liste
                                        // waeren eine Wand aus Text.
                                        parts += t.saveFailedSummaryFmt(
                                            failed,
                                            reasonText(t, failedBy.dominant)
                                        )
                                    }
                                    if (parts.isEmpty()) parts += t.nothingToSave
                                    snackbar.showSnackbar(parts.joinToString(", "))
                                    isSaving = false
                                }
                            }
                        }
                    ) {
                        Text(t.saveAll)
                    }
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(detected) { model ->
                    DetectedModelRow(
                        model = model,
                        isSaving = isSaving,
                        alreadySaved = savedUrls.contains(model.normalizedKey),
                        onSave = {
                            isSaving = true
                            // Der Status deckt den ganzen Vorgang ab: Download,
                            // Pruefung und das Entpacken, das bis zu drei
                            // Minuten dauern kann.
                            // Art und Schwelle gehoeren zusammen: Das
                            // Entpacken darf 180 s dauern, "dauert laenger
                            // als ueblich" nach 20 s waere bei einem
                            // normalen Ablauf falsch.
                            busy = BusyStatus.State(
                                kind = BusyStatus.Kind.UNPACKING,
                                label = t.saveDetectedModel,
                                slowAfterMs = BusyStatus.slowAfterMs(
                                    BusyStatus.Kind.UNPACKING
                                )
                            )
                            scope.launch {
                                try {
                                    saveDetectedModel(
                                        model = model,
                                        container = container,
                                        webView = webView,
                                        webViewClient = webViewClient,
                                        bridge = bridge,
                                        t = t,
                                        onMessage = { msg -> withContext(Dispatchers.Main) { snackbar.showSnackbar(msg) } }
                                    )
                                } catch (e: Exception) {
                                    // Kapitel 109: Hier stand
                                    // `"Fehler: ${e.message}"`. Der Text kam
                                    // aus ModelRepository und war ein fertiger
                                    // deutscher Satz ("Modell ist groesser als
                                    // das Limit von 200 MB") — in der
                                    // englischen Oberflaeche genauso deutsch.
                                    // Ausserdem fehlte der Grund beim
                                    // Doppelklick-Sammelspeichern nicht, hier
                                    // aber schon: dieselbe Ursache, zwei
                                    // verschiedene Texte.
                                    //
                                    // Jetzt derselbe Weg wie dort: Ursache
                                    // einordnen, Text aus der Sprachdatei.
                                    val failure = SaveFailure.classify(e)
                                    snackbar.showSnackbar(
                                        t.saveFailedWithReasonFmt(
                                            reasonText(t, failure.cause),
                                            failure.detail
                                        )
                                    )
                                } finally {
                                    isSaving = false
                                    busy = null
                                }
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    // Sekundentakt, solange ein Vorgang laeuft. `busy` ist der Schluessel:
    // endet der Vorgang, endet auch der Timer.
    LaunchedEffect(busy?.kind, busy?.label) {
        busyElapsed = 0L
        while (busy != null) {
            kotlinx.coroutines.delay(1000)
            busyElapsed += 1000
        }
    }

    // Rueckmeldung: hat der Szene-Export etwas gespeichert?
    // Kapitel 151: EIN Ereignis statt zweier Zustaende.
    //
    // Vorher: `LaunchedEffect(savedCount)` beobachtete den Zaehler der
    // Bruecke, und `captureThumbnail` las `repository.lastSavedModelId`
    // selbst. Zwei Quellen, die zusammengehoeren mussten, aber nicht
    // gekoppelt waren:
    //
    //  - „Alle speichern" (`downloadIfNew`) erhoehte `savedCount` nie —
    //    diese Modelle bekamen kein Vorschaubild, ohne dass es irgendwo stand.
    //  - Wer den Zaehler erhoehte, konnte eine ID aus einem anderen
    //    Speichervorgang lesen.
    //
    // Jetzt liefert `repository.saved` beides zusammen: Zaehler und ID.
    val savedEvent by container.repository.saved.collectAsState()
    LaunchedEffect(savedEvent.count) {
        if (savedEvent.count > savedBefore) {
            savedBefore = savedEvent.count
            snackbar.showSnackbar(t.sceneSaved)
            captureThumbnail(webView, container, scope, savedEvent.modelId)
        } else if (savedEvent.count < savedBefore) {
            savedBefore = savedEvent.count
        }
    }

    // Hinweis-Snackbar (z. B. "keine Szene gefunden")
    // Schluessel ist der Zaehler, nicht der Text: Bei zwei gleichen Fehlern
    // hintereinander (etwa "Entpacken fehlgeschlagen" bei zwei Modellen)
    // blieb der Text gleich, der Effekt lief nicht — der zweite Fehler war
    // unsichtbar. Der Zaehler aendert sich bei jeder Meldung.
    // Uebersetzt in die aktuelle Sprache: Die Extraktionsschicht meldet nur,
    // was passiert ist (BridgeMessages.Kind), nicht wie man es sagt. Vorher
    // standen dort deutsche Literale, die auch bei englischer Oberflaeche
    // deutsch blieben.
    LaunchedEffect(messageCount) {
        // Alle Meldungen der Runde, nicht nur die letzte (Kapitel 106).
        //
        // Der Befund: Hier stand `messages.lastOrNull()`. Seit Kapitel 101
        // schickt der no-geometry-Weg bis zu fuenf Meldungen; die wichtigste
        // steht zuerst und wurde vom Nutzer nie gesehen.
        //
        // `messages` bleibt als Abhaengigkeit: Ohne den Zugriff liefe der
        // Effekt beim ersten Aufbau mit einer leeren Liste.
        if (messages.isNotEmpty()) {
            val text = bridge.localizedAll(t)
            // Dauer nach Laenge, nicht fest (Kapitel 107). Eine Meldung, die
            // laenger steht als sie zu lesen ist, verschwindet ungelesen; eine,
            // die zu kurz steht, zwingt zum zweiten Export.
            snackbar.showSnackbar(
                message = text,
                withDismissAction = true,
                duration = SnackbarTiming.durationFor(text.length)
            )
        }
    }

    // Fehler-Snackbar
    LaunchedEffect(errorCount) {
        errors.lastOrNull()?.let { snackbar.showSnackbar(bridge.localized(it, t)) }
    }
}

/**
 * Nimmt einen stillen Screenshot des aktuell dargestellten Viewers auf und
 * legt ihn als Vorschaubild zum zuletzt gespeicherten Modell ab.
 * Schlägt das fehl (z. B. keine Zeichenfläche), bleibt das Modell ohne Bild.
 */
@SuppressLint("WrongThread")
private fun captureThumbnail(
    webView: WebView,
    container: AppContainer,
    scope: kotlinx.coroutines.CoroutineScope,
    /**
     * Das Modell, zu dem der Screenshot gehoert.
     *
     * Kapitel 151: Vorher las diese Funktion `repository.lastSavedModelId`
     * selbst. Der Wert konnte inzwischen zu einem *anderen* Modell gehoeren —
     * die ID kam aus einem globalen Feld, das Ereignis aus einem Zaehler in
     * der Bruecke. Jetzt kommt beides aus derselben Quelle.
     */
    modelId: Long? = container.repository.lastSavedModelId
) {
    if (modelId == null) return
    try {
        // Skalierter Screenshot (Breite max. 512 px) für kleine Dateien
        val contentWidth = webView.width.takeIf { it > 0 } ?: 1080
        val targetWidth = minOf(contentWidth, 512)
        val ratio = targetWidth.toFloat() / contentWidth
        val targetHeight = (webView.height * ratio).toInt().coerceAtLeast(1)
        val bitmap = android.graphics.Bitmap.createBitmap(
            targetWidth,
            targetHeight,
            android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(bitmap)
        canvas.scale(ratio, ratio)
        webView.draw(canvas)

        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, out)
        bitmap.recycle()

        scope.launch(Dispatchers.IO) {
            try {
                container.repository.setThumbnail(modelId, out.toByteArray())
            } catch (_: Exception) {
                // Vorschaubild ist optional
            }
        }
    } catch (_: Exception) {
        // Kein Screenshot möglich (z. B. Oberfläche gerade nicht sichtbar)
    }
}

@Composable
private fun DetectedModelRow(
    model: DetectedModel,
    isSaving: Boolean,
    alreadySaved: Boolean,
    onSave: () -> Unit
) {
    val t = com.threed.app.ui.i18n.strings
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(model.url.substringAfterLast('/').take(40))
            Text(
                t.formatAndSourceFmt(model.format, model.source),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when {
            alreadySaved -> Icon(
                Icons.Filled.Check,
                contentDescription = t.alreadySaved,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(12.dp)
            )
            isSaving -> CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )
            else -> IconButton(onClick = onSave) {
                Icon(Icons.Filled.Download, contentDescription = t.save)
            }
        }
    }
}

/**
 * Lädt ein erkanntes Modell, prüft auf Kompression und entpackt es bei
 * Bedarf im WebView (Three.js + Draco/meshopt/KTX2).
 *
 * Ablauf:
 *   1. Download über die WebView-Cookies (Strategie B/C).
 *   2. GLB-Metadaten lesen (GlbParser) → Kompression erkannt?
 *   3. Wenn komprimiert und Entpacken aktiviert: Originaldatei in die
 *      Bibliothek übernehmen (bleibt erhalten), dann im WebView
 *      entpacken und als zusätzliche, unkomprimierte Datei speichern.
 *   4. Rückmeldung an den Nutzer.
 *
 * Scheitert das Entpacken, bleibt das Original nutzbar — es wird nur
 * ein Hinweis angezeigt. Verantwortung für die Nutzung liegt beim Nutzer.
 */
private suspend fun saveDetectedModel(
    model: DetectedModel,
    container: AppContainer,
    webView: WebView,
    webViewClient: ExtractorWebViewClient,
    bridge: com.threed.app.extraction.JsBridge,
    t: com.threed.app.ui.i18n.Strings,
    onMessage: suspend (String) -> Unit
) {
    if (container.repository.existsForUrl(model.url)) {
        onMessage(t.alreadyInLibrary)
        // Kapitel 153: Das Modell liegt in der Bibliothek — das Haekchen
        // gehoert gesetzt, auch wenn in diesem Lauf nichts geschrieben wurde.
        bridge.markSaved(model.url)
        return
    }

    // downloadIfNew statt downloadFromUrl: Eine .gltf mit Geschwisterdateien
    // wird dabei zu einem GLB gepackt. Meldet die App den Zwischenstand,
    // damit "nichts passiert" bei mehreren Dateien nicht wie ein Haenger
    // aussieht.
    val outcome = try {
        container.repository.downloadIfNew(
            url = model.url,
            sourcePage = "",
            extractionSource = model.source,
            onSiblingsFound = { count -> onMessage(t.gltfSiblingsSavingFmt(count)) }
        )
    } catch (e: com.threed.app.data.ModelRepository.DownloadException) {
        when (e.reason) {
            // Ehrlich statt "Fehler: …": Diese glTF braucht Dateien, die es
            // hier nicht gibt. Gespeichert waere sie in jedem Programm kaputt.
            com.threed.app.data.ModelRepository.DownloadException.Reason.MISSING_SIBLINGS ->
                onMessage(t.gltfMissingFmt(e.detail.joinToString(", ")))
            com.threed.app.data.ModelRepository.DownloadException.Reason.REPACK_FAILED ->
                onMessage(t.savedOriginalFailedFmt(e.message ?: ""))
            else -> throw e
        }
        return
    }
    if (!outcome.wasNew) {
        onMessage(t.alreadyInLibrary)
        bridge.markSaved(model.url)
        return
    }
    if (outcome.packedSiblings > 0) {
        // Die Datei ist jetzt eigenstaendig — kein Decoder-Hinweis noetig.
        onMessage(t.gltfPackedFmt(outcome.packedSiblings))
        // Der Weg, der vorher als einziger ein Haekchen setzte, war die
        // Sammel-Schleife. Hier fehlte es — samt allen anderen.
        bridge.markSaved(model.url)
        return
    }
    val saved = outcome.model

    // Analyse: ist das gespeicherte Modell komprimiert?
    val analysis = try {
        // parse(File) liest nur Header und JSON-Chunk. Vorher wurde hier
        // die ganze Datei gelesen — bei einer 96-MB-GLB der Weg in einen
        // OutOfMemoryError, und zwar nach dem erfolgreichen Download.
        val stats = com.threed.app.extraction.GlbParser.parse(java.io.File(saved.filePath))
        com.threed.app.extraction.CompressedModelReader.analyze(
            stats.extensionsUsed ?: emptyList(),
            stats.extensionsRequired ?: emptyList()
        )
    } catch (_: Exception) {
        null
    }

    if (analysis == null || !analysis.needsDecoding) {
        onMessage(t.modelSaved)
        bridge.markSaved(model.url)
        return
    }

    if (!container.settings.current.decodeCompressed) {
        // Kapitel 144: "braucht einen Decoder" stimmt nur, wenn die
        // Erweiterung in `extensionsRequired` steht. Sonst oeffnet die
        // Datei ueberall, und der Hinweis waere unwahr.
        onMessage(
            if (analysis.decoderRequired) {
                t.compressedNeedsDecoderFmt(analysis.summary)
            } else {
                t.compressedOptionalFmt(analysis.summary)
            }
        )
        return
    }

    onMessage(t.unpackingFmt(analysis.summary))

    // Entpacken im WebView: Datei als Base64 übergeben, das Ergebnis kommt
    // gechunkt über die Brücke zurück und wird dort gespeichert. Erst wenn
    // das Speichern fertig ist, meldet die Brücke das Ergebnis — so enthält
    // die Rückmeldung den echten Ausgang statt „gestartet".
    try {
        val file = java.io.File(saved.filePath)
        // Größe prüfen, bevor die Datei komplett in den Speicher gelesen
        // wird: base64 belegt das 1,33-Fache, plus der String selbst. Ein
        // 300-MB-GLB sprengt sonst den Heap des WebView-Prozesses.
        if (file.length() > MAX_INLINE_DECODE_BYTES) {
            onMessage(t.tooLargeToUnpackFmt(file.length() / (1024 * 1024)))
            return
        }
        val bytes = file.readBytes()
        val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        val jobId = "decode-${System.currentTimeMillis()}"

        // Nur für die Dauer dieses Auftrags dürfen die Dekoder-Dateien der
        // App in die Seite — eine fremde Seite bekommt sie nie zu sehen.
        bridge.openAppAssetGrant()
        try {
            // Auf das Ergebnis warten (mit Zeitlimit), parallel zum Start im WebView
            val result = withTimeoutOrNull(DECODE_TIMEOUT_MS) {
                kotlinx.coroutines.coroutineScope {
                    // Der Wartende wird VOR dem Start eingetragen: Sonst
                    // kann die Antwort des JS vorbeikommen, bevor jemand
                    // zuhoert — bei kleinen Dateien der Normalfall.
                    bridge.awaitDecodeResult(jobId) {
                        launch(kotlinx.coroutines.Dispatchers.Main) {
                            webViewClient.decodeCompressedGlbAsync(
                                view = webView,
                                base64Glb = base64,
                                jobId = jobId,
                                name = saved.name
                            )
                        }
                    }
                }
            }

            when (result) {
                true -> onMessage(t.unpackedOk)
                false -> onMessage(t.unpackFailed)
                null -> onMessage(t.unpackTimeout)
            }
        } finally {
            bridge.closeAppAssetGrant()
        }
    } catch (e: Exception) {
        onMessage(t.savedOriginalFailedFmt(e.message ?: ""))
    }
}

/**
 * Obergrenze für das Entpacken über die JS-Brücke. Darüber wird nicht
 * entpackt: Die Datei müsste als Base64-String (1,33-fach) durch die
 * Brücke gehen, was den Prozess beenden würde. Das Original bleibt nutzbar.
 */
private const val MAX_INLINE_DECODE_BYTES = 96L * 1024 * 1024

/**
 * Zeitlimit für das Entpacken. Das Auflösen von Draco-Geometrie und
 * KTX2-Texturen großer Modelle dauert auf einem Gerät leicht eine Minute —
 * 8 Sekunden waren zu knapp und hätten gute Ergebnisse verworfen.
 */
private const val DECODE_TIMEOUT_MS = 180_000L

/**
 * Lädt eine Adresse aus der Adressleiste.
 *
 * Die Entscheidung „Adresse oder Suche" steckt in [AddressInput] — dort
 * getestet, hier nur angewendet.
 */
private fun navigateTo(webView: WebView, input: String, searchTemplate: String) {
    val target = AddressInput.resolve(input, searchTemplate) ?: return
    webView.loadUrl(target)
}

/**
 * Eingebaute Startseite: ein Beispiel-Viewer mit einem glTF-Modell.
 * Zeigt beim ersten Start sofort, wozu die App gedacht ist, und dient als
 * Testseite für die eigene Verbindung.
 */
const val DEFAULT_START_URL = "https://threejs.org/examples/webgl_loader_gltf.html"

/**
 * Klartext zur haeufigsten Fehlerursache.
 *
 * Getrennt von [SaveFailure], weil dort keine Sprachressourcen hingehoeren:
 * Die Zuordnung Ursache -> Meldung ist Logik, der Text ist Inhalt.
 */
private fun reasonText(
    t: com.threed.app.ui.i18n.Strings,
    cause: SaveFailure.Cause?
): String = when (cause) {
    SaveFailure.Cause.TOO_LARGE -> t.saveFailedTooLarge
    SaveFailure.Cause.HTTP_STATUS -> t.saveFailedHttp
    SaveFailure.Cause.NOT_A_MODEL -> t.saveFailedNotAModel
    SaveFailure.Cause.NETWORK -> t.saveFailedNetwork
    SaveFailure.Cause.MISSING_SIBLINGS -> t.saveFailedMissingSiblings
    SaveFailure.Cause.REPACK_FAILED -> t.saveFailedRepack
    SaveFailure.Cause.UNKNOWN, null -> t.saveFailedUnknown
}
