# Betatest: ThreeD von Hand prüfen

Diese Liste ist für den Test auf einem **echten Gerät**. Die Unit-Tests in der
CI decken die Logik ab (siehe `README.md`); was hier steht, kann nur ein
Mensch mit einem Telefon und einer echten Webseite beurteilen.

**Grundsatz:** Jeder Punkt braucht ein *Ergebnis*, das man aufschreiben kann
(nicht „geht", sondern „Vorschau zeigt Modell, Abspielknopf erscheint, Rad
dreht sich"). Wo die App etwas behauptet, wird nachgesehen, ob es stimmt.

---

## 0. Vorbereitung

| Was | Wie |
|---|---|
| Gerät | Android 8 (API 26) **und** Android 14+, wenn möglich. Der Export benutzt zwei verschiedene Wege. |
| APK | Debug (`app-debug.apk`) **und** Release (`app-release-unsigned.apk`, signiert). Der Release-Build ist der, den Nutzer bekommen — R8 verändert Klassennamen. |
| Netzzugang | WLAN, dazu einmal mobile Daten (Abbruchtest) |
| Testseiten | siehe Abschnitt 1 |

Bekannte Testseiten mit unterschiedlichen Eigenheiten:

| Seite | Warum |
|---|---|
| `https://modelviewer.dev/examples/animation/` | animierte glTF, viele Beispiele |
| `https://modelviewer.dev/examples/scenegraph/` | mehrere Modelle pro Seite |
| Sketchfab (Modellseite) | `.gltf` + `.bin` + Texturen, Anmeldung möglich |
| Eine Seite mit OBJ | Format, das die Vorschau nicht kann (Grund muss erscheinen) |
| Eine Seite, die offline geht | Fehlermeldung statt leerer Fläche |

---

## 1. Erster Start

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 1.1 | App frisch installieren, öffnen | Einführung erscheint, überspringbar | |
| 1.2 | Einführung überspringen | Verantwortungshinweis erscheint **trotzdem** | |
| 1.3 | Hinweis bestätigen | App startet, Browser-Tab aktiv | |
| 1.4 | App beenden, neu öffnen | Kein Hinweis mehr, Einstellungen erhalten | |
| 1.5 | Auf „Hilfe" → Einführung erneut | Einführung startet wieder | |
| 1.6 | Sprache auf Englisch | Alle vier Tabs, Einführung und Dialoge auf Englisch — **auch** die Meldungen im Browser | |

**Bekannte Fehlerbilder:** Bleibt die Einführung nach 1.4 weg, obwohl sie nie
bestätigt wurde → Einwilligung wird nicht gespeichert. Sind einzelne Texte
noch deutsch → fehlende Übersetzung.

---

## 2. Modell finden und speichern

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 2.1 | model-viewer-Beispielseite öffnen | Seite lädt, Badge „*n* Modelle gefunden" erscheint | |
| 2.2 | Badge antippen | Panel listet **nur Modelle**, keine `.bin`, keine `.js`, keine Texturen | |
| 2.3 | Ein Modell speichern | Snackbar nennt das Ergebnis, Eintrag in der Bibliothek | |
| 2.4 | Dasselbe Modell erneut speichern | „Ist bereits in deiner Bibliothek", **kein** zweiter Eintrag | |
| 2.5 | „Alle speichern" | Fortschritt „Speichere *i* von *n*", am Ende Zusammenfassung | |
| 2.6 | Sketchfab-Modell speichern (`.gltf` + `.bin`) | Meldung „Als GLB gespeichert ✓ — *n* Begleitdateien eingebettet" | |
| 2.7 | Diesen Eintrag öffnen | Vorschau zeigt das Modell (nicht schwarz) | |
| 2.8 | Seite mit `.gltf`, deren `.bin` 404 ist | Meldung nennt die fehlende Datei; **kein** Eintrag in der Bibliothek | |
| 2.9 | Netzwerk mitten im Download kappen | Meldung „Verbindung abgebrochen…", kein halber Eintrag | |
| 2.10 | Sehr großes Modell über dem Limit | Meldung nennt das Limit | |

**Wichtig bei 2.2:** Wenn `.bin` oder `.mtl` im Panel stehen, ist der
Netzwerkfilter nicht wirksam. Das war ein echter Fehler (Einträge, die sich
nie öffnen ließen).

---

## 3. Bibliothek

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 3.1 | Bibliothek öffnen | Alle gespeicherten Modelle, neueste zuerst | |
| 3.2 | Nach einem Namen suchen | Nur passende Einträge | |
| 3.3 | „komprimiert" suchen | Findet Draco/meshopt/KTX2-Modelle — **und zwar nur diese** | |
| 3.4 | „unkomprimiert" suchen | Findet die anderen (nicht alle) | |
| 3.5 | Favorit setzen, App neu starten | Favorit bleibt | |
| 3.6 | Sortierung wechseln (4 Modi) | Reihenfolge ändert sich plausibel | |
| 3.7 | Mehrfachauswahl → alle löschen | Zähler stimmt, Liste leer, **Speicher freigegeben** (Einstellungen → Speicher) | |
| 3.8 | Modelldatei von außen löschen (ADB), Bibliothek öffnen | Eintrag verschwindet von selbst | |
| 3.9 | Einstellungen → Bibliothek zurücksetzen | Bibliothek leer, **App bleibt bedienbar** (kein Absturz, neue Modelle lassen sich speichern) | |

**3.9 ist neu geprüft:** Vorher blieb nach dem Zurücksetzen eine geschlossene
Datenbank im Speicher — der Knopf machte die Bibliothek dauerhaft kaputt.

---

## 4. Detailansicht und Vorschau

| # | Modell | Erwartet | Notiz |
|---|---|---|---|
| 4.1 | Animiertes, geriggtes Modell | Kopfzeile „*n* Animationen · Rigging", Abspielknopf, Modell bewegt sich | |
| 4.2 | Abspielknopf drücken | Animation hält an, Knopf heißt „Abspielen" | |
| 4.3 | Geriggtes Modell **ohne** Animation | „Nur Ruhepose — keine Animation" **statt** Abspielknopf; Erklärung nennt die Gelenkzahl | |
| 4.4 | Blendshape-Modell ohne Animation | Erklärung nennt die Anzahl der Morph-Ziele | |
| 4.5 | Statisches Modell | Keine Animationszeile, kein Knopf | |
| 4.6 | OBJ-Modell | „Das Format OBJ kann die Vorschau nicht laden …" (nicht der Sammelsatz) | |
| 4.7 | Metadaten prüfen | Vertices/Dreiecke/Materialien/Texturen plausibel; bei Animation: Dauer und Pfade | |
| 4.8 | Exportieren | Datei im Download-Ordner unter `Download/ThreeD/`, Name mit richtiger Endung | |
| 4.9 | Exportierte Datei in einer anderen App öffnen | Wird geladen, **nicht** „Format nicht unterstützt" | |
| 4.10 | Teilen | Andere App bekommt die Datei mit passendem Typ | |
| 4.11 | Umbenennen auf „Modell 2.0" und exportieren | Dateiname `Modell 2.0.glb` (Endung nicht verschluckt) | |

**4.9 im Release-Build prüfen.** Der FileProvider ist an die applicationId
gebunden; im Debug-Build hat sie ein Suffix.

---

## 5. Szene exportieren (Strategie A)

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 5.1 | Animiertes three.js-Modell, „Extrahieren" | Modell gespeichert **mit** Animation | |
| 5.2 | Dasselbe auf einer Babylon.js-Seite | Ebenso — Animationen kommen mit | |
| 5.3 | Statische Szene | Kein Hinweis auf fehlende Animationen (kein Fehlalarm) | |
| 5.4 | Seite ohne Exporter | Fällt auf WebGL-Puffer zurück, Meldung dazu | |
| 5.5 | Seite ohne 3D-Inhalt | „Keine exportierbare Szene gefunden" | |
| 5.6 | Große Szene (> 100 MB) | Läuft durch, kein Absturz; Fortschritt sichtbar | |
| 5.7 | Export zweimal hintereinander | **Zwei** Einträge, keiner überschreibt den anderen | |

**5.7 prüft einen alten Fehler:** Die Quell-URL war früher für jede Seite
gleich, der zweite Export galt als Dublette und wurde verworfen.

---

## 6. Komprimierte Modelle

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 6.1 | Draco-Modell speichern, Entpacken an | Zwei Einträge: Original und entpackt; Meldung nennt beide | |
| 6.2 | Entpackten Eintrag in Blender öffnen | Modell erscheint (ohne Decoder-Hinweis) | |
| 6.3 | Draco-Modell speichern, Entpacken **aus** | Hinweis „braucht zum Öffnen noch einen Decoder" | |
| 6.4 | KTX2-Modell | Ebenso | |
| 6.5 | Entpacken bei sehr großem Modell | Meldung „zu groß zum Entpacken", Original bleibt nutzbar | |
| 6.6 | Entpacken abbrechen (App verlassen) | Kein Absturz, kein halber Eintrag | |

---

## 7. Anmeldung und Browser

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 7.1 | Seite mit Login öffnen, anmelden | Anmeldung klappt, bleibt nach Tab-Wechsel erhalten | |
| 7.2 | Zu Bibliothek und zurück | Seite ist noch da, kein Neuladen | |
| 7.3 | Google-Login-Seite | Wird in Custom Tabs geöffnet, mit Hinweis | |
| 7.4 | Login-Popup (`target=_blank`) | Öffnet im selben Fenster, kein leeres Fenster | |
| 7.5 | Zurück-Taste | Erst im Verlauf zurück, dann App verlassen | |
| 7.6 | App beenden, neu starten | Cookies erhalten (angemeldet) | |
| 7.7 | Adressleiste: Domain ohne `https://` | Wird ergänzt und geladen | |
| 7.8 | Adressleiste: Suchbegriff | Wird als Suche geladen | |

---

## 8. Fehlerfälle, die freundlich sein müssen

| # | Schritt | Erwartet | Notiz |
|---|---|---|---|
| 8.1 | Flugmodus, Seite laden | „Seite konnte nicht geladen werden …", App bedienbar | |
| 8.2 | 404-Seite | Meldung, kein Eintrag | |
| 8.3 | Speicher voll, Modell speichern | Fehlermeldung, kein Absturz | |
| 8.4 | WebView-Prozess beenden (DevTools) | App erholt sich oder sagt es | |
| 8.5 | Gerät drehen in Detailansicht | Vorschau bleibt, Animation läuft weiter | |
| 8.6 | Sehr lange Modellnamen | In Liste und Export gekürzt, Endung bleibt | |
| 8.7 | App in den Hintergrund, zurück | Zustand erhalten | |

---

## 9. Was am Ende aufgeschrieben wird

Für jeden Punkt: **bestanden / nicht bestanden / nicht prüfbar**, dazu bei
„nicht bestanden" die Beobachtung in einem Satz. Das ist die Liste, aus der
die nächste Runde ihre Aufgaben zieht — „geht nicht" ist keine Beobachtung.

Zusätzlich immer notieren:

- Gerät und Android-Version
- Debug oder Release
- Sprache (Deutsch/Englisch)
- Bei Modellfehlern: die Quell-URL (falls teilbar)

---

## 10. Abgrenzung: was hier nicht geprüft wird

Bewusst nicht Teil dieses Tests:

- **Rechtliches.** Ob ein Modell extrahiert werden darf, entscheidet der
  Nutzer (siehe Verantwortungshinweis). Die App prüft es nicht und kann es
  nicht.
- **DRM.** Echtes DRM wird nicht umgangen. Ein Modell, das trotz Decoder
  nicht lädt, ist ein erwartetes Ergebnis.
- **Fremde Engines ohne Exporter.** Dort greift der WebGL-Fallback; das
  Ergebnis ist eine Rekonstruktion, keine exakte Kopie. Das steht im
  Hinweis zur Strategie E.
