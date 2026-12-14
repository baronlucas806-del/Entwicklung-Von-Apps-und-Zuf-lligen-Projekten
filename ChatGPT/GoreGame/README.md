# GoreGame

[APK für Android herunterladen](./GoreGame.apk)

Erkunde Sunset City zu Fuß oder flieg über die Dächer bis zum Strand. Die 3D-Sandbox läuft im Querformat, offline und ohne Konto. Sie enthält stilisierte Gewalt, Blut und abtrennbare Körperteile im Comicstil.

![Spielansicht mit Touch-Steuerung und Minikarte](Sunset-City.png)

## Spielen

Die APK ist lokal signiert und setzt Android 8 oder neuer, OpenGL ES 3 und eine aktuelle Android System WebView mit WebGL voraus. Öffne die heruntergeladene APK auf deinem Android-Gerät. Im Hauptmenü öffnet das Fragezeichen die Steuerung.

| Aktion | Auf dem Touchscreen |
| --- | --- |
| Bewegen und schauen | Links am Stick ziehen, rechts im Bild wischen. Eine sichtbare Figur antippen, um sie anzuvisieren. |
| Ziehen | Halten, in die gewünschte Richtung wischen und loslassen. Links und rechts wählen einen Arm, diagonal nach unten ein Bein und nach oben den Kopf. Kurzes Tippen wählt das nächste verfügbare Körperteil. Beim Ziehen spannen sich elastische Fäden. |
| Flug | Einmal abheben und noch einmal zum Landen tippen. |
| Spurt und Welle | Nach vorne schnellen oder eine Druckwelle auslösen. Abgedunkelte Tasten laden noch auf. |
| Blitz und Gravi | Mit den Doppelpfeilen zwischen Plasmablitz und Graviwerfer wechseln. Zum wiederholten Feuern gedrückt halten. |
| Polizei | Im Hauptmenü oder während der Pause umschalten. Ausschalten beendet eine laufende Verfolgung sofort. |
| Pause | Oben rechts tippen oder die Android-Zurück-Taste verwenden. |

Die Figuren wechseln abhängig von der Situation zwischen Alltag, Überraschung, Angst, Wut und Schmerz. Sie wählen ihre Sprechblasen aus vorgegebenen deutschen Texten. Das Verhalten wird vollständig lokal simuliert.

Gelbe Punkte auf der Minikarte markieren 18 Energiekerne, die dich beim Einsammeln heilen. Blaue Punkte zeigen die Polizei. Bei null Lebenspunkten startest du wieder an der Kreuzung. Die App merkt sich Ton, Polizei und eingesammelte Kerne. Beim Neustart beginnt die übrige Welt von vorn.

## Projekt und Tests

Die Spielwelt liegt in `assets`. `src/Game.java` lädt sie als einzelne HTML-Datei aus der APK in eine Android WebView. Der Build bettet alle Skripte, Schriften und Grafiken in diese Datei ein. Die App fordert keine Internetberechtigung an. Als kompakte Sandbox hat sie eine begrenzte Insel, Außenbereiche und dekorativen Straßenverkehr. Die Autos lassen sich nicht fahren.

Für einen eigenen Build brauchst du ein JDK ab 17, Android SDK Platform 35, Build Tools 35.0.0, Bash, Python 3 und zip. Das Skript verwendet `ANDROID_HOME` oder `ANDROID_SDK_ROOT`. Setze `GOREGAME_PASS` für den lokalen Entwicklungsschlüssel und starte `./build.sh`. Ein vorhandener eigener Schlüssel kann über `GOREGAME_KEYSTORE` angegeben werden. Ohne diese Angabe legt das Skript beim ersten Build einen Schlüssel unter `~/.android/goregame-dev.p12` an. Der private Schlüssel zur mitgelieferten APK liegt außerhalb des Repos. Ein eigener Build mit anderem Schlüssel kann die installierte APK nicht direkt aktualisieren.

```sh
sha256sum -c SHA256SUMS
node tools/sim.test.js
python3 tools/check_game.py
python3 tools/standalone.py /tmp/GoreGame.html
```

Der zweite Test braucht Python, Playwright und Chromium. Er prüft die gepackten Assets gegen den Quellstand und spielt mit simulierten Touch-Eingaben. Mit `CHROMIUM` kann der Browserpfad und mit `SCREENSHOTS` das Ausgabeverzeichnis gesetzt werden. Das letzte Skript erzeugt eine einzelne HTML-Datei für einen Browser mit WebGL. Dort funktionieren zusätzlich WASD, Ziehen mit der Maus zum Umsehen, Leertaste für Flug, Umschalt für Spurt, E für Welle, R zum Ziehen, Q zum Wechseln, F zum Feuern und Escape für Pause.

Three.js steht unter der MIT-Lizenz. Bangers und Barlow Condensed stehen unter der SIL Open Font License. Die Lizenztexte liegen in diesem Ordner.
