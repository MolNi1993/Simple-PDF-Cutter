<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von PDF Cutter">
</p>

<h1 align="center">Simple PDF Cutter</h1>

<p align="center">
  <b>Macht aus eingescannten Buch-Doppelseiten ein sauberes einseitiges PDF – offline und verlustfrei.</b><br>
  Bundsteg-Erkennung · Verlustfrei · Stapelverarbeitung · 11 Sprachen
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="Keine Internetberechtigung" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Wird ein Buch doppelseitig eingescannt, zeigt jede PDF-Seite eine ganze Doppelseite. PDF Cutter findet
auf jeder Doppelseite den Bundsteg und teilt sie in zwei einzelne Seiten. Umschlag und andere Seiten im
Hochformat bleiben unverändert. Die Scans werden nicht neu kodiert, die Qualität bleibt also genau gleich.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 11 oder neuer.

## Bildschirmfotos

<p align="center">
  <img src="docs/screenshots/de/1_main.png" width="260" alt="Hauptbildschirm mit Fortschritt">
  <img src="docs/screenshots/de/2_settings.png" width="260" alt="Einstellungen">
  <img src="docs/screenshots/de/3_language.png" width="260" alt="Sprachwahl beim ersten Start">
</p>

## Funktionen

- **Doppelseiten automatisch erkennen:** Seiten im Querformat gelten als Doppelseiten, Seiten im
  Hochformat bleiben einzeln. Wahlweise werden alle Seiten geteilt.
- **Bundsteg-Erkennung:** Die App sucht die Falzlinie, den Schatten der Falz und die textfreie Gasse in
  der Seitenmitte und lernt, wo der Bundsteg im Dokument meist liegt. Er muss nicht genau in der Mitte
  liegen. Alternativ wird genau in der Mitte geteilt.
- **Verlustfrei:** Jede Hälfte ist eine neue Seite mit demselben Inhalt und einem anderen sichtbaren
  Ausschnitt. Jedes Scanbild steht nur einmal in der Datei, sie wächst also kaum. Seitendrehungen
  (0°/90°/180°/270°) werden berücksichtigt.
- Lesezeichen und Metadaten bleiben erhalten. PDFs mit Rechte-Passwort werden ohne Schutz gespeichert,
  PDFs mit Öffnungs-Passwort mit einer Meldung übersprungen.
- **Vorschau und Korrektur:** Das Augen-Symbol zeigt alle Seiten mit der geplanten Schnittlinie. Ein Tipp
  auf eine Seite schaltet das Teilen ein oder aus oder verschiebt den Schnitt.
- **Weitere Optionen:** Leserichtung rechts → links, Seitenlisten „nie teilen“ und „immer teilen“
  (`1-2, 58`, `40-`, `-3`, `letzte`), dunkle Scannerränder abschneiden, leere Seiten entfernen,
  Überlappung am Bundsteg.

## Dateien auswählen

- Einzeldatei, mehrere Dateien, ganzer Ordner (wahlweise mit Unterordnern) oder eine Markdown-Liste mit Pfaden.
- Jede weitere Auswahl **ergänzt** die Liste, doppelte Einträge erscheinen nur einmal. Die Liste bleibt
  nach einem Neustart erhalten.
- PDFs lassen sich auch aus anderen Apps über „Teilen“ oder „Öffnen mit“ übergeben.

## Ausgabe

- Dauerhaften Ausgabeordner wählen oder jede neue Datei neben ihrer Quelle speichern.
- Dateiname: ursprünglicher Name + Zusatz (Standard `_einseitig`, änderbar). Vorhandene Dateien werden
  nie überschrieben, die neue Datei erhält „(2)“, „(3)“ usw.

## Fortschritt und Hintergrund

- Fortschrittsleiste mit **Prozent, vergangener Zeit und geschätzter Restzeit**. Die Schätzung ist
  geglättet und springt nicht, wenn Dateien unterschiedlich groß sind.
- Die Verarbeitung läuft als Vordergrunddienst weiter, auch bei ausgeschaltetem Bildschirm oder in
  anderen Apps (innerhalb der 6-Stunden-Grenze von Android für solche Dienste). Die Benachrichtigung
  zeigt den Fortschritt und hat eine Stopp-Taste.
- **Unterbrochene Aufträge:** Beendet Android die App mitten in einem Auftrag, bietet der nächste Start
  **Fortsetzen** an. Fertige Dateien werden übersprungen, eine halb geschriebene Ausgabe wird gelöscht.
- **Zurücksetzen** leert Dateiliste, Ergebnisse und Korrekturen. **Beenden** schließt die App vollständig
  und stoppt einen laufenden Auftrag vorher sauber.

## Sprache

Beim ersten Start erscheint eine Sprachauswahl (Englisch ist vorausgewählt). Später lässt sich die
Sprache unter **Einstellungen → Sprache** ändern (die Liste ist eingeklappt). Verfügbar: Englisch,
Deutsch, Chinesisch (Mandarin, vereinfacht), Hindi, Spanisch, Französisch, Arabisch (Hocharabisch),
Bengali, Portugiesisch, Russisch und Urdu. Arabisch und Urdu werden von rechts nach links dargestellt.

## Debug-Protokoll

Jeder App-Start schreibt eine eigene Textdatei (Menü ⋮ → Debug-Protokolle: ansehen, speichern, teilen,
löschen). Protokolliert wird in den ersten 24 Stunden nach der Installation, danach nur in der ersten
Minute nach jedem App-Start. In den **Einstellungen** lässt sich das Protokoll sofort einschalten, die
Minutenzahl nach jedem Start festlegen oder dauerhaft protokollieren. Abstürze werden immer
protokolliert. Das Protokoll bleibt auf dem Gerät, solange Sie es nicht teilen.

## Datenschutz

Die App hat **keine Internetberechtigung**. Alle Bibliotheken stecken in der APK, nichts verlässt das Gerät.

## Bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK 35 mit Build-Tools 35.0.0. `sdk.dir=…` in
`local.properties` eintragen (Android Studio macht das selbst).

```
./gradlew assembleGithubRelease     # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest   # Unit-Tests
```

Zum Signieren `signing/release-signing.properties` mit `storeFile`, `storePassword`, `keyAlias` und
`keyPassword` (PKCS12) anlegen oder die Umgebungsvariablen `PDFCUTTER_KEYSTORE`,
`PDFCUTTER_STORE_PASS`, `PDFCUTTER_KEY_ALIAS` und `PDFCUTTER_KEY_PASS` setzen. Ohne diese Angaben
entsteht eine unsignierte Release-APK.

## Software von Dritten

PDFBox-Android 2.0.27.0 (Apache License 2.0) mit Bouncy Castle 1.72 (Bouncy-Castle-Lizenz), AndroidX,
Jetpack Compose und Kotlin (Apache License 2.0), Material-Design-Symbole (Apache License 2.0) und das
Octicon „markdown“ (MIT). Die Hinweise liegen in der APK unter `assets/licenses/THIRD_PARTY.txt`.

## Lizenz

PDF Cutter steht unter der [Apache-Lizenz 2.0](LICENSE).
