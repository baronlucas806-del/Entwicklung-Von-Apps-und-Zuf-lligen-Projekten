# Landwind

Ein kleines 3D-Fahrradspiel fürs Android-Handy. Starte am Ortseingang von Lindenau, folge den Feldwegen zwischen den Bergen oder fahr quer über die Wiesen. In den Dörfern drehen sich die Mühlenflügel, Menschen gehen spazieren, arbeiten im Garten oder machen eine Pause auf der Bank.

**[Landwind.apk direkt herunterladen](https://github.com/baronlucas806-del/Entwicklung-Von-Apps-und-Zuf-lligen-Projekten/raw/refs/heads/main/ChatGPT/Astra%206.3%20XHIGH/Landwind.apk)** · [SHA-256 prüfen](SHA256SUMS)

![Blick über den Lenker auf Lindenau](Lindenau.png)

## Auf dem Handy installieren

1. Lade die APK über den Link oben auf dein Android-Gerät. Falls GitHub die Dateiansicht öffnet, tippe auf **Download raw file**.
2. Öffne **Downloads** und tippe auf **Landwind.apk**. Wenn Android nachfragt, erlaube dem verwendeten Browser oder Dateimanager, unbekannte Apps zu installieren. Du kannst diese Freigabe danach wieder ausschalten.
3. Tippe auf **Installieren**, öffne **Landwind** und halte dein Handy quer. Viel Freude bei deiner ersten Tour!

Vorausgesetzt sind Android 8 oder neuer, OpenGL ES 3.0 und eine aktuelle Version von Android System WebView mit WebGL. Es gibt keine Werbung und keine Netzwerkberechtigung. Musik, Grafik und Spielstand bleiben auf dem Gerät. Bei einer Deinstallation wird der Spielstand gelöscht.

## So fährst du

| Bedienung | Funktion |
| --- | --- |
| Gelbe Taste halten | Treten. Beim Loslassen rollst du aus. |
| Pfeile links | Lenken, auch im Stand. Die optionale Lenkhilfe folgt sanften Kurven. |
| Pfeil nach unten | Bremsen. Halte die Taste nach dem Anhalten weiter gedrückt, um zurückzusetzen. |
| Tempo | Automatisch weitertreten. Noch einmal tippen oder bremsen, um auszuschalten. |
| Glocke | Fahrradklingel |
| Fahrrad und Münzen | Radladen mit vier Fahrrädern. Gekaufte Räder kannst du kostenlos wechseln. |
| Pause | Tour ansehen, Musik, Lenkhilfe und Schatten umschalten oder mit **Zum Weg** auf die nächste Straße zurückkehren. |

Für die erste Etappe fährst du 400 m und bekommst 35 Münzen. Jede folgende Etappe ist um 25 % länger. Auf 400 m folgen 500 m, 625 m und 781,25 m. Die Anzeige rundet, die Berechnung übernimmt die übrigen Meter. Bei jeder Etappe steigt die Belohnung um 5 Münzen. Du kannst jederzeit abbiegen und umkehren.

## Technik

Landwind nutzt eine Android-Activity und ein lokales WebGL-Spiel mit Three.js 0.160.1 ([MIT-Lizenz](THREE-LICENSE.txt)). Die stilisierte Landschaft wird beim Fahren aus den Weltkoordinaten neu erzeugt. Nur die Umgebung des Fahrrads bleibt im Speicher. Die gleichen Koordinaten ergeben bei der Rückkehr wieder dieselbe Gegend. Das Spiel hat keine festgelegte Kartengrenze. Bei sehr großen Entfernungen begrenzt die Gleitkommagenauigkeit die Darstellung.

Die Grafik nutzt eine gerichtete Lichtquelle, dynamische Schatten im Nahbereich und prozedurale Materialien. Bei langsameren Geräten kannst du die Schatten im Pausenmenü ausschalten. Die Originalmusik **Abendgold** und die Texturen sind fertig enthalten. Die Generatoren in `tools/` brauchen nur für eine Neugenerierung Python 3, NumPy, SciPy, Pillow und FFmpeg.

## Selbst bauen

Auf Linux werden ein JDK ab 17, Android SDK Platform 35, Build Tools 35.0.0, Python 3, Bash, zip und sha256sum benötigt. Setze `ANDROID_HOME` auf dein lokales SDK und führe diese Befehle im Projektordner aus.

```bash
read -rsp 'Kennwort für den lokalen Signaturschlüssel ' LANDWIND_PASS
export LANDWIND_PASS
./build.sh
sha256sum -c SHA256SUMS
```

Der Build erzeugt beim ersten Aufruf einen lokalen Signaturschlüssel unter `~/.android/landwind-dev.p12`. Mit `LANDWIND_KEYSTORE` kannst du einen anderen Pfad wählen. Bewahre Schlüssel und Passwort privat auf. Ein mit einem anderen Schlüssel signierter Eigenbau kann die bereitgestellte APK nicht direkt aktualisieren.

Für abweichende SDK-Verzeichnisse gibt es `BUILD_TOOLS` und `ANDROID_JAR`. Mit `ECJ` kannst du eine lokale Eclipse-Compiler-JAR anstelle von javac angeben. Bereits enthaltene Assets machen einen Download beim Build überflüssig.

## Tests

- `node tools/ride.test.js` testet Fahrphysik, Wegführung, Etappen, Käufe und Spielstand.
- `python3 tools/check_game.py` testet die Dateien aus der APK mit Playwright und Chromium unter `/usr/bin/chromium`. Dieser Test ersetzt keinen Gerätetest.
- `build.sh` prüft die APK-Signatur mit apksigner und schreibt die Prüfsumme nach `SHA256SUMS`.
