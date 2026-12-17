# Mittens · Schachassistent 2.1

**[Windows-Setup herunterladen](https://github.com/baronlucas806-del/Entwicklung-Von-Apps-und-Zuf-lligen-Projekten/raw/refs/heads/main/ChatGPT/Schachassistent/SchachAssistent-Kompakt-2.1.0.exe)** · [Kurzanleitung](LIESMICH.txt) · [Rust-Quellcode](Quellcode-2.1.0.zip) · [Prüfsummen](SHA256SUMS.txt)

Öffne eine neue Partie im eigenen Offline-Schachspiel. **Klicke Mittens an** und wähle **Assistent starten**. Das Menü klappt zu. Mittens lernt die Figuren aus der Grundstellung, erkennt auch strukturierte blaue Bretter und zeigt die Vorschläge mit durchklickbaren Pfeilen an. Du ziehst selbst.

- **Klicken** öffnet die Einstellungen. Mit **Ziehen** verschiebst du Mittens. Das Minus oder **Esc** schließt nur das Menü. **×** beendet das Programm.
- **Sprüche** schaltet kurze lokale Kommentare zu erkannten Gegnerzügen ein oder aus. Mittens reagiert etwa auf Schach, Schlagzüge, Rochade oder eine eingetroffene Vorhersage. Keine Chatnachrichten verlassen den PC.
- **Mittens-Stil** ist standardmäßig aktiv. Stockfish spielt mit voller Stärke ohne Elo-Begrenzung. Die Bedenkzeit lässt sich bis 12 Sekunden einstellen. Mehr Zeit erlaubt meist eine tiefere Suche.
- **Brillante Opfer** tragen ein **!!**. Mittens prüft, ob die gezogene Figur legal geschlagen werden kann und der Gegner dabei nach möglichen Rückschlägen auf dem Zielfeld mindestens zwei Bauernwerte gewinnt. So fallen gewöhnliche Tauschaktionen weg. Unter bis zu vier Hauptvarianten bevorzugt sie ein solches Angebot nur bei vergleichbarer Bewertung. Dazu müssen die Varianten bei gleicher Suchtiefe exakt bewertet sein. Ab Tiefe 10 darf der Vorschlag höchstens 0,08 Bauern zurückliegen, keinen Nachteil anzeigen, die geschätzte Siegchance nicht senken und die Verlustchance nicht erhöhen. Ein gefundenes Matt wird nie für einen längeren Weg aufgegeben.
- Die Opfererkennung und die Persönlichkeit sind eigene Regeln. Sie bilden keine offizielle Plattformwertung ab. Eine Engine kann Opfer übersehen oder eine Stellung falsch einschätzen. Es gibt keine Sieg- oder Ratinggarantie.

## Fenster und Pfeile

Unter **Einstellungen → Design** wechselst du sofort zwischen den vier Kacheln. Die Auswahl wird gespeichert. Beide Vorschläge tragen dieselbe Akzentfarbe.

| Galaxy | Magma | Stock | Brilliant |
| --- | --- | --- | --- |
| ![Violettes Fenster](Vorschau/Galaxy.png) | ![Oranges Fenster](Vorschau/Magma.png) | ![Grünes Fenster](Vorschau/Stock.png) | ![Eisblaues Fenster](Vorschau/Brilliant.png) |
| ![Pfeile mit Planet](Vorschau/Pfeile-Galaxy.png) | ![Pfeile mit Flamme](Vorschau/Pfeile-Magma.png) | ![Pfeile mit Punkt](Vorschau/Pfeile-Stock.png) | ![Pfeile mit Raute](Vorschau/Pfeile-Brilliant.png) |

Die Fenster zeigen eine Teststellung mit einem Damenopfer. Die Pfeilbilder zeigen jeweils denselben Beispielzug und dieselbe Alternative.

**1** oder **!!** ist die durchgezogene Empfehlung. **2** ist die gestrichelte Alternative. Die Prozentzahl schätzt den Punktanteil aus Sieg plus halbem Remis. Ein sicherer Remisausgang ergibt 50 %. Bei nur einem legalen Zug gibt es nur eine Empfehlung.

## Installation

Das Kompaktsetup für Windows 10/11 x64 installiert pro Benutzer in `%LOCALAPPDATA%\Programs\SchachAssistent 2`. Administratorrechte sind nicht erforderlich. Es prüft eine vorhandene Stockfish-17.1-Engine über SHA-256 und kopiert eine passende Version. Andernfalls lädt es das [offizielle Archiv für Windows x64](https://github.com/official-stockfish/Stockfish/releases/tag/sf_17.1) einmalig herunter (ca. 65 MB). Für die Offline-Installation kann `stockfish-windows-x86-64.zip` aus diesem Release neben dem Kompaktsetup liegen. Die Analyse läuft lokal.

**[SchachAssistent.exe ohne Setup](https://github.com/baronlucas806-del/Entwicklung-Von-Apps-und-Zuf-lligen-Projekten/raw/refs/heads/main/ChatGPT/Schachassistent/SchachAssistent.exe)** eignet sich für Rechner mit vorhandener Engine. Das Programm sucht neben der EXE nach `engine\stockfish.exe` und in den Standardordnern der beiden App-Versionen. Du kannst einen eigenen UCI-Pfad unter **Engine …** angeben.

Bei Erkennungsproblemen helfen die Bildschirmwahl und **Brett markieren**. Ziehe ein Quadrat um alle Felder, passe die Ecken an und bestätige mit Doppelklick. **W** wechselt die Ausrichtung, **Esc** bricht ab. Ein Klick auf die Zuganzeige korrigiert das Zugrecht. Einstellungen, Vorlagen, Protokoll und ausdrücklich angeforderte Diagnosebilder bleiben in `%APPDATA%\SchachAssistent`.

## Selbst bauen

Für den Windows-Build werden Rust stable mit dem MSVC-Ziel x64, Visual Studio C++ Build Tools, ein Windows SDK, PowerShell 7 und Inno Setup 6 mit Archivunterstützung benötigt. Nach dem Entpacken des Quellarchivs im Projektordner ausführen.

```powershell
.\packaging\build.ps1
```

Das Skript prüft die Engine und die Formatierung, führt Clippy und die Tests aus und baut die App sowie zwei Installer unter `dist`. `-Offline` verwendet bereits geladene Abhängigkeiten und die lokale Engine. Die Kernlogik ist plattformunabhängig. `cargo test -p core` prüft unter anderem die Erkennung und eine Partie mit 30 Halbzügen. `cargo run -p fake_game --release` öffnet das animierte Testbrett. Mit `-- --marmor --opfer` zeigt das Testfenster nach der Grundstellung ein Damenopfer mit Matt in zwei. Das öffentliche Archiv enthält zwei separat erzeugte Testbretter. Das mitgelieferte Porträt ist in der fertigen App eingebettet. Für eigene Builds wird ohne `crates/app/assets/mittens.png` das Springer-Symbol eingesetzt. Die Bildkontur in `mittens.rs` passt zum quadratischen Original.

## Annahmen und Grenzen

- Das Brett ist quadratisch, zweidimensional und vollständig auf einem Monitor sichtbar. Die automatische Suche beginnt bei 35 % der kürzeren Monitorseite. Kleinere Bretter lassen sich manuell markieren.
- Die eigene Farbe steht unten. Bei einer laufenden Partie sind das Zugrecht, frühere Rochaden und en passant aus einem einzelnen Bild nicht immer rekonstruierbar. Der zuverlässigste Start ist die Grundstellung.
- Während der Gegner überlegt, kann Stockfish CPU-Leistung für die erwartete Antwort nutzen. **Assistent stoppen** beendet die Analyse.
- Das Programm ist für eigene Offline-Partien und Training gedacht. Die Windows-Dateien sind nicht digital signiert.

## Lizenzen und Quellen

App und [shakmaty](https://github.com/niklasf/shakmaty) stehen unter der GPL v3 oder neuer. Das Quellarchiv enthält die Bauanleitung, die Rust-Dateien, die Schriften und den Lizenztext. Die unveränderte Engine kommt aus [Stockfish 17.1](https://github.com/official-stockfish/Stockfish/tree/sf_17.1) unter der GPL v3. Die [Release-Archive](https://github.com/official-stockfish/Stockfish/releases/tag/sf_17.1) enthalten den zugehörigen Quellcode. Die Netze sind [nn-1c0000000000.nnue](https://github.com/official-stockfish/networks/blob/master/nn-1c0000000000.nnue) und [nn-37f18f62d772.nnue](https://github.com/official-stockfish/networks/blob/master/nn-37f18f62d772.nnue). [Lato](https://github.com/google/fonts/tree/main/ofl/lato) wird unter der SIL Open Font License mitgeliefert. Weitere Hinweise liegen in `Bibliotheken.txt`.
