# 🎵 SZ-Notenschreiber


**NotesWriter** ist eine JavaFX-Anwendung zur grafischen Darstellung und Verwaltung von Ces-Querflöten-Grifftabellen.  
Das Programm erlaubt das Zeichnen, Speichern, Laden und Drucken von Notenseiten mit Griffbildern.  

---
## Video

https://github.com/user-attachments/assets/9d980379-5ff9-4c12-b3c6-ab471a30ced9

---

## Notenmikrofon

Im Bereich **Noten einfügen → Notenmikrofon** die **Mikrofoneinstellungen**
aufklappen, Mikrofon und Instrument wählen, danach **Mikrofon starten** drücken.
Start, Stopp und Status bleiben auch bei eingeklappten Einstellungen sichtbar.
Voreingestellt ist **Ces-Querflöte (Halbton tiefer)**: Zur gehörten Tonhöhe wird
ein Halbton addiert, um den notierten Ton zu erhalten. Zusätzlich stehen C-Querflöte,
C-Piccolo und die höher klingende Ces-Sopranflöte zur Auswahl. Letztere wird
um elf Halbtöne nach unten auf die notierte Tonhöhe umgesetzt.

Die separate **Grifflage (Oktaven)** passt diesen Ton an die Register der
Grifftabelle an. Für die hier verwendete Ces-Flöte ist sie anhand des gemeldeten
Messungen auf **−1** voreingestellt: ca. 550 Hz ergibt D mit Oktav-X,
ca. 1124 Hz normales D und ca. 2207 Hz das hohe D1. Die Oktav-Markierung
bezeichnet in dieser Grifftabelle die tiefere Lage. Das ist eine Anpassung an diese
Flöte und keine allgemeine Eigenschaft aller Ces-Flöten. Bei einer anderen
Flöte kann die Grifflage vor dem Start zwischen −2 und +2 geändert werden.
Ein Instrumentwechsel setzt sie auf −1 für Ces-Querflöte, sonst auf 0 zurück.
Die Anzeige „Grifflage“ bezeichnet die interne Zuordnung, nicht die klingende Oktave.

Einen einzelnen Ton etwa 0,3 Sekunden halten: Das erkannte Griffbild wird auf
der aktiven Seite eingefügt. Ein gehaltener Ton wird nur einmal übernommen;
für denselben Ton erneut etwa 0,2 Sekunden pausieren. Stabile Tonwechsel können
auch ohne Pause übernommen werden. Oben rechts auf dem Notenblatt schaltet ein Klick auf
**Mikrofon starten** oder den roten Kreis die Aufnahme ein. Während der Aufnahme erscheint
**Mikrofon stoppen** mit einem roten Quadrat. Die Steuerung erscheint nur im Editor.

Es werden keine Referenz-Tondateien benötigt, keine Aufnahmen gespeichert und
keine Audiodaten hochgeladen. Die Tonhöhe wird lokal aus dem Mikrofonsignal
berechnet. Notenlängen, Pausen und alternative Griffe werden weiterhin manuell
bearbeitet. Begleitmusik oder mehrere Instrumente gleichzeitig sind nicht vorgesehen.

Der Kammerton ist auf A = 440 Hz eingestellt und kann vor dem Start zwischen
430 und 450 Hz geändert werden. Bei Störgeräuschen den Empfindlichkeitsregler
nach rechts bewegen; bei leisen, nicht erkannten Tönen nach links. Einstellungen
können bei gestopptem Mikrofon geändert werden. Ist kein Zugriff möglich, in den
Windows-Datenschutzeinstellungen den Mikrofonzugriff für Desktop-Apps erlauben
und das gewählte Eingabegerät prüfen.

Nach Instrument- und Grifflagenkorrektur gilt intern: Die gemessenen
Ces-Referenzen für F_Oktav, Fis/Ges_Oktav, G_Oktav, F, Fis/Ges, F1 und G1 liegen bei
ca. 670, 718, 736, 1350, 1400, 2888 und 2972 Hz. Die Grenze zwischen
Fis/Ges_Oktav und G_Oktav liegt bei 727 Hz. Die übrigen Noten verwenden
weiterhin die MIDI-Zuordnung.
Bei Piccolo wird der gehörte Ton zuvor um eine Oktave nach unten versetzt.
Außerhalb dieses Bereichs wird keine Note eingefügt; insbesondere fehlt im
bisherigen Griffmodell ein tiefes C4. Die Alternative F_1 wird nicht automatisch
gewählt, da sich verschiedene Griffe derselben Tonhöhe akustisch nicht unterscheiden lassen.

---

## GoodNotes-Exporte und Scans importieren

Unter **Weitere Aktionen → Scan importieren** ein PNG-, JPG- oder TIFF-Bild
oder ein PDF auswählen. Pro `.sz`-Datei passt eine Doppelseite oder ein Paar
Einzelseiten in den Editor. Bei einem PDF mit mehreren Seiten lässt sich die
gewünschte Seite oder ein Bereich wie `3-4` auswählen.

Die Vorlage muss aufrecht stehen, eng an den Papierkanten zugeschnitten sein
und das 41er-Griffraster mit sieben Griffzeilen pro Seite zeigen. Der Import
erkennt ausgefüllte Griffe, Striche, Wiederholungszeichen und einige Zusätze
wie kurze oder lange Noten und Bögen. Offene Griffe zwischen ausgefüllten
Griffen werden aus dem Zusammenhang abgeleitet. Ist ein Lochmuster nicht
eindeutig einem Ton zuzuordnen, bleibt es als Griffbild erhalten.

In der Vorschau lassen sich erkannte Texte anhand des Originals korrigieren.
Nach der Übernahme sind Griffe, Texte und Wiederholungszeichen im Editor
bearbeitbar. Die Übernahme ersetzt die beiden aktuellen Seiten und lässt sich
mit **Strg+Z** rückgängig machen. Anschließend wie gewohnt als `.sz` speichern.

Die Erkennung läuft lokal. Unter Windows verwendet sie die installierte
Windows-Texterkennung. Unter macOS setzt die Texterkennung **Tesseract** mit
passenden Sprachdaten voraus, etwa `deu` für Deutsch. Für PDF-Dateien wird dort
außerdem **Poppler** (`pdftoppm`) benötigt.

---

## Speichern und Blöcke bearbeiten

Notenschriften werden mit der Endung **.sz** gespeichert. Der **linke Marschname**
dient zusammen mit dem Buchstaben im linken Kreis (falls vorhanden) als
vorgeschlagener Dateiname und als Name des Druckauftrags beim PDF-Druck,
zum Beispiel **Schützenmarsch - A.sz**.
Ohne Marschnamen wird „Notenschrift“ verwendet. Das Dateiformat bewahrt
linke/rechte Seite, genaue Rasterpositionen, Bögen, Freitext und Kopfzeilen.
Ältere Dateien lassen sich weiterhin über **Laden → Alle Dateien** öffnen,
auch wenn sie keine Dateiendung haben. **Noten hinzufügen** hängt die Noten an;
bei Platzmangel wird der gesamte Vorgang mit einer Meldung abgebrochen.

**Weitere Aktionen → Neues Fenster öffnen** startet eine unabhängige Instanz mit
einem leeren Dokument. In beiden Fenstern lassen sich Notenschriften separat öffnen und speichern.

**Weitere Aktionen → 1. Flöte → 3. Flöte (Oktave tiefer)** zeigt die umgewandelten Griffe
neben der vorhandenen rechten Notenseite. Ton und Variante lassen sich in der Vorschau ändern.
Die Einfügestelle im Notenbild anklicken oder aus der Liste wählen und dann **Noten einfügen** drücken.

Mit gedrückter Maustaste einen Auswahlrahmen um einen Block ziehen. Anschließend
**Rechtsklick → Block kopieren** oder **Strg+C** verwenden. **Strg+V** fügt den
Block am Ende der aktiven Seite ein, auch in einer anderen Instanz. Notenvarianten, Wiederholungen, ausgewählte
Pausen und Leerblöcke werden mitkopiert; Bögen werden übernommen, wenn alle
zugehörigen Noten ausgewählt sind. Ein Einfügen lässt sich als ein Schritt rückgängig machen.
In Textfeldern gelten weiterhin die normalen Kopier- und Einfügetasten.

Auf einen Leerblock zeigen oder ihn markieren und mit **+ / − auf der Tastatur (auch Numpad)** seine Größe
ändern. Unter **Wiederholungen** zeigen Vorschaubilder die verfügbaren Zeichen, darunter
den zweiten Wiederholungsteil als **T**. Anfang, T und Ende rahmen Marschteile ein;
der gestrichelte Strich hat gleichmäßige, klar getrennte Segmente.

Der PDF-/Papierdruck verwendet eine rechteckige A4-Seite ohne runde Ecken.

---

## 🚀 Funktionen

- Griffbilder für verschiedene Töne und Oktavvarianten anzeigen.
- Zwei getrennte Notenseiten bearbeiten.
- Noten speichern, laden, drucken und als PDF ausgeben.
- Noten, Pausen, Wiederholungszeichen und Leerblöcke per Drag-and-Drop verschieben.
- Mehrere Elemente mit einem Auswahlrahmen markieren und gemeinsam verschieben.
- Bögen über eine Notenauswahl einfügen, verschieben und löschen.
- Freitext einfügen, Schriftgröße ändern und Elemente löschen.
- Bearbeitungsschritte rückgängig machen und wiederherstellen.
- Optional gespielte Töne über das Notenmikrofon erkennen.

---

## 🛠️ Voraussetzungen

- JDK **22**
- JavaFX 22.0.1 (über Maven)
- Maven oder IntelliJ IDEA

---

## ▶️ Starten
### **1. Repository klonen**
```bash
git clone https://github.com/Schlieri97/NotesWriter.git
cd NotesWriter
```

### **2. Starten mit Maven**
```bash
mvn clean javafx:run
```

Oder in **IntelliJ IDEA**:
1. Öffne das Projektverzeichnis.
2. Stelle sicher, dass „JavaFX“ korrekt eingebunden ist.
3. Starte die `Main`-Klasse.
   
### **3. Desktop-Builds über GitHub Actions**

Der Workflow `.github/workflows/build.yml` baut die Windows-App. Für macOS
startest du `.github/workflows/build-macos.yml` unter **Actions → Mac-App bauen
→ Run workflow**. Beide Workflows stellen die fertigen Pakete als GitHub-
Artifacts zum Download bereit.

Beim Veröffentlichen eines Releases mit einem Tag wie **v1.0.1** startet
**Release-Pakete bereitstellen** automatisch. Der Workflow baut den Stand dieses
Tags für Windows, macOS Apple Silicon (`arm64`) und macOS Intel (`x86_64`).
Erst wenn alle drei Builds erfolgreich sind, werden die Windows-ZIP und die
beiden Mac-DMGs direkt unter **Assets** am Release angehängt. Der Tag muss zu
`AppInfo.VERSION` passen. Während der Builds sind die Downloads noch nicht sichtbar.

Nach dem Push dieser Workflows lässt sich ein vorhandenes Release auch über
**Actions → Release-Pakete bereitstellen → Run workflow** ergänzen: den Branch
mit dem neuen Workflow wählen und den Release-Tag, z. B. `v1.0.1`, eingeben.
Der Code am Tag muss die benötigten Buildskripte enthalten. Erneute Läufe ersetzen
die gleichnamigen Downloads dieses Releases; andere Versionen bleiben erhalten.

---

## 📂 Projektstruktur

```
NotesWriter/
 ├── .github/workflows/       # Windows- und macOS-Builds
 ├── docs/                    # macOS-Hinweise und Screenshot
 ├── scripts/                 # macOS-Buildskript
 ├── src/main/java/           # JavaFX-Anwendung
 ├── src/main/resources/      # FXML-Oberfläche, Griffbilder und Logo
 ├── src/main/test/            # bestehende zusätzliche Testquelle
 ├── src/test/java/            # Maven-/JUnit-Tests
 ├── pom.xml
 ├── mvnw, mvnw.cmd
 └── README.md
```

---

## 💾 Dateiformat

Beim Speichern entsteht eine frei benennbare Textdatei. Jede Zeile besteht aus
einem Seitenbezeichner und einem semikolongetrennten Inhalt. Noten werden als
`TON|VARIANTE` gespeichert; mögliche Varianten sind `NORMAL`, `OKTAV`, `LANG`,
`KURZ`, `FESTE`, `OKTAV_LANG` und `OKTAV_KURZ`.

```
Kreis1;<Base64-Text>
Kreis1Groesse;18
Seite1;D|NORMAL
Seite1;F|OKTAV
Seite1;PAUSENSTRICH
Seite1;WIEDERHOLUNG|ANFANG
Seite1;LEERBLOCK|SIZE|20
Seite1;PAUSE_FREI|120.0|80.0
Seite1;TEXT|<Base64-Text>|160.0|90.0|18
Seite1;BOGEN|2,1;3,1;4,1
```

Gespeichert werden außerdem die vier Seitentexte (`Kreis1`, `Marsch1`,
`Kreis2`, `Marsch2`) und ihre Schriftgrößen. Ein Standard-Leerblock wird als
`LEERBLOCK` geschrieben; die Größenangabe ist optional. Alte Dateien mit
`LEERBLOCK|<Zahl>` bleiben lesbar. Beim Laden kann eine Datei überschrieben
oder zu den vorhandenen Inhalten hinzugefügt werden.
Bei einem Bogen mit angepasster Höhe folgt auf die Notenpositionen der Höhenversatz,
zum Beispiel `Seite1;BOGEN|40,1;0,18|6`.

---

## 🧠 Hinweise zur Bedienung

- Klick auf Note → fügt Notenbild in die aktuelle Seite ein
- Note per Drag-and-Drop auf eine Seite ziehen → an der Zeigerposition einfügen, auch zwischen vorhandenen Noten
- **Wiederholungszeichen verschieben** → alle fünf Varianten direkt am Zeichen oder Querstrich greifen und an die gewünschte Position in der Notenfolge ziehen. Sie rasten am Notenraster ein, auch auf der anderen Seite. Vorheriges Markieren ist nicht nötig; mehrere markierte Zeichen können gemeinsam verschoben werden.
- „Tastenkürzel & Tonvarianten“ → Details bei Bedarf aufklappen
- **„Linke Seite“ / „Rechte Seite“** → wählt die gewünschte Notenseite aus
- **„Pausenstrich“** → fügt einen waagerechten Pausenstrich ein
- **Bogen** → Noten mit **Strg+Klick** markieren, auch über mehrere Zeilen derselben Seite. Per Rechtsklick **Bogen über Auswahl** wählen. Einen Bogen anklicken und mit **+** oder **−** die Wölbung und den Abstand zu den Noten ändern.
- **Pausenstrich frei platzieren** → Pausenstrich rechtsklicken, die freie Platzierung wählen und anschließend beliebig auf der Seite positionieren
- **↶ Rückgängig / ↷ Wiederherstellen** → Bearbeitungsschritte zurücknehmen oder erneut ausführen; auch mit **Strg+Z** und **Strg+Umschalt+Z**
- **„Leerer Notenblock“ / Enter** → fügt standardmäßig einen freien Block mit 41 Notenplätzen ein; der freie Block ist im Editor beschriftet, die Beschriftung erscheint nicht im Druck/PDF
- **Leerblock anpassen** → direkt am Block mit **− / +** jeweils einen Notenplatz entfernen oder hinzufügen; per Rechtsklick stehen Schnellgrößen (1, 10, 20, 30, 41) und eine freie Eingabe bereit. Wenn die Größe nicht mehr in die aktuelle Zeile passt, beginnt der Block geschlossen in der nächsten Zeile. Ziehen an der linken oder rechten Kante bleibt für die Feinsteuerung möglich; in der Mitte ziehen verschiebt den Block und rastet am Notenraster ein
- **Leeren Notenblock löschen** → Beschriftung anklicken und Backspace / Entf drücken; mehrere Leerblöcke lassen sich mit einem Auswahlrahmen markieren und gemeinsam löschen
- **Freitext** → nach dem Einfügen per Rechtsklick die Schriftgröße wählen oder eine eigene Größe zwischen 8 und 72 pt eingeben
- **Backspace / Entf** → löscht markierte Elemente. Bei einem direkt angeklickten Wiederholungszeichen am Griff bleibt die Note erhalten. Ohne Auswahl wird die letzte Eingabe der aktiven Seite gelöscht.
- **„Drucken / PDF exportieren“** → wahlweise mit Cis/Des auffüllen oder Leerstellen beibehalten; für PDF einen PDF-Drucker auswählen

### Tastatur

Tastenkürzel gelten außerhalb von Textfeldern und hängen neue Noten an die aktive Seite an.
Ein gehaltener Ton wird nicht wiederholt eingefügt. Die Tasten stehen auch in den Tooltips der Notenbuttons.

| Taste | Ton |
| --- | --- |
| C, D, E, F, G, A, H | C1, D, E, F, G, A, H |
| S, R, T, Z, B | Cis/Des, Dis/Es, Fis/Ges, Gis/As, Ais/B |
| V oder W | Alternativer F-Griff (F_1) |
| 1, 2, 3, 4, 5 | C1, Cis/Des1, D1, Dis/Es1, E1 |
| 6, 7, 8, 9, 0 | F1, Fis/Ges1, G1, Gis/As1, A1 |

| Kombination mit Tontaste | Variante |
| --- | --- |
| Strg | Lang |
| Alt | Kurz |
| Umschalt | Oktav |
| Strg + Umschalt | Oktav lang |
| Alt + Umschalt | Oktav kurz |
| Strg + Alt | Feste |

Beispiel: **D** schreibt D, **Strg+D** ein langes D und **Alt+Umschalt+D** ein kurzes Oktav-D.
Ein langes C1 schreibst du mit **Strg+1**, ein langes F_1 mit **Strg+W**.
Nicht verfügbare Oktav-Varianten werden mit einem Hinweis abgewiesen.

---

## 🖼️ Screenshot

![Übersicht des SZ-Notenschreibers](docs/noteswriter-overview.jpg)

---

## 👨‍💻 Autor

**Schlieri97**  
📧 [GitHub-Profil](https://github.com/Schlieri97)

---

## English version

# 🎵 SZ-Notenschreiber

SZ-Notenschreiber is a JavaFX application for creating, editing, saving and printing fingering-chart pages for the Ces transverse flute. Notes, rests, repeat signs, slurs, empty blocks and text can be placed directly on the page.

## Features

- Fingering charts for notes and octave variants
- Two editable music pages
- Drag and drop for notes, rests, repeat signs and empty blocks
- Rectangle selection for moving multiple elements
- Save, load, undo, redo, print and PDF export
- Optional microphone input for recognizing played notes

## Requirements

- JDK 22
- Maven or the Maven Wrapper
- JavaFX 22.0.1

## Run

```bash
git clone https://github.com/Schlieri97/NotesWriter.git
cd NotesWriter
mvn clean javafx:run
```

You can also open the project in IntelliJ IDEA and run `com.code.noteswriter.Main`.

## Build desktop packages

Run **Actions → Build desktop apps** for Windows or **Actions → Mac-App bauen** for macOS. The packages include their own Java runtime, so Java is not required on the target computer. macOS provides separate DMG artifacts for Apple Silicon and Intel Macs.

## Usage

Click or drag notes onto the page, drag elements to move them, or draw a selection rectangle for multiple elements. Repeat signs snap to the note grid. Backspace/Delete removes the selection, Escape clears selections, and Ctrl+Z / Ctrl+Shift+Z undo and redo.

## File format

Saved documents are user-named plain-text files. Each line contains a page key
and a semicolon-separated value. Notes use `NOTE|VARIANT`-style tokens such as
`D|NORMAL` or `F|OKTAV`; page headings,
repeat signs, rests, empty blocks, free text and slurs are stored as well. For
example:

```text
Kreis1;<Base64 text>
Kreis1Groesse;18
Seite1;D|NORMAL
Seite1;F|OKTAV
Seite1;PAUSENSTRICH
Seite1;WIEDERHOLUNG|ANFANG
Seite1;LEERBLOCK|SIZE|20
Seite1;PAUSE_FREI|120.0|80.0
Seite1;TEXT|<Base64 text>|160.0|90.0|18
Seite1;BOGEN|2,1;3,1;4,1
```

## Author

**Schlieri97** — [GitHub profile](https://github.com/Schlieri97)
