# 🚲 Cozy Bike World

Ein gemütliches Open-World-Fahrradspiel für Android: Du radelst durch eine endlose, ruhige Landschaft mit Hügeln, Wäldern, Blumenwiesen und Dörfern. Dazu läuft sanfte, generative Musik mit Vogelgezwitscher.

## Was dich erwartet

- **Unendliche Welt**: Die Landschaft wird beim Fahren immer weiter erzeugt. Ein Schotterweg schlängelt sich endlos durchs Land, und regelmäßig kommst du an Dörfern vorbei.
- **Lebendige Dörfer**: Häuser, Dorfplatz mit Brunnen, Bänken und Marktstand. Die Leute gehen spazieren, sitzen auf Bänken, hacken Holz oder stehen am Marktstand. Unterwegs triffst du auch Spaziergänger am Wegrand.
- **Quests**: „Fahre X km“. Jede geschaffte Quest macht die nächste um 25 % länger (0,5 km → 0,63 km → 0,78 km …) und bringt Münzen.
- **Fahrradladen**: Pro km gibt es 30 Münzen, dazu die Quest-Belohnungen. Damit kaufst du neue Räder: Hollandrad, Trekkingrad, Mountainbike, Rennrad, E-Bike und das Goldene Retro-Rad. Sie unterscheiden sich in Tempo, Beschleunigung und Geländetauglichkeit.
- **Optik**: Echtzeit-Schatten, weiches Sonnenlicht, Himmel mit Sonnenschein und Wolken, Dunst in der Ferne.
- Dein Fortschritt wird automatisch gespeichert.

## Steuerung

| Knopf | Funktion |
|---|---|
| ◀ ▶ | Lenken |
| **Treten** (halten) | In die Pedale treten |
| **Bremse** | Bremsen |
| **Auto** | Tempomat an/aus. Dann musst du nur noch lenken. |
| 🚲 Fahrradladen | Räder kaufen und wechseln |
| ♪ Musik | Musik an/aus |

Tipp: Auf dem Weg bist du am schnellsten. Auf der Wiese bremst dich das Gras, außer mit dem Mountainbike.

## Installation auf dem Handy

1. Öffne auf deinem Android-Handy diese Seite auf GitHub und tippe auf **`CozyBikeWorld.apk`**, dann auf **Download** (bzw. „View raw“).
2. Öffne die heruntergeladene Datei. Android fragt eventuell, ob du Apps aus dieser Quelle installieren darfst: **Einstellungen → Diese Quelle zulassen** antippen und zurückgehen.
3. Auf **Installieren** tippen. Falls Google Play Protect warnt („unbekannter Entwickler“), auf **Trotzdem installieren** tippen. Das ist bei selbst gebauten Apps normal.
4. **Cozy Bike World** starten, Handy quer halten und losfahren. Die Musik startet beim ersten Antippen.

Benötigt Android 5.0 oder neuer.

## Technik

- Das Spiel selbst ist eine 3D-WebGL-Szene mit [three.js](https://threejs.org) (`CozyBikeWorld/app/assets/index.html`), die in einer kleinen Android-App (WebView) läuft.
- Musik und Vogelstimmen werden live mit der Web-Audio-API erzeugt, deshalb gibt es keine Audiodateien.
- Gebaut wird ohne Gradle: `CozyBikeWorld/build.sh` nutzt die offiziellen Android-SDK-Werkzeuge (javac, d8, zipalign, apksigner). Das binäre `AndroidManifest.xml` erzeugt `tools/make_manifest.py`.
- Bei jeder Änderung im Ordner `CozyBikeWorld/` baut GitHub Actions das APK automatisch neu (`.github/workflows/cozy-bike-apk.yml`) und legt es hier ab.

Viel Spaß beim Radeln! 🌄
