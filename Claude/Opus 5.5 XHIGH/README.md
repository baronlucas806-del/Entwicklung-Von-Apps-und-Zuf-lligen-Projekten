# ☀️ Sonnenpfad – gemütliches Open-World-Fahrradspiel (Opus 5.5 XHIGH)

Eine entspannte, endlose Fahrradreise durch Hügel, Wälder, Seen und kleine Dörfer.

## 📲 Installation auf Android

1. Lade **`Sonnenpfad.apk`** aus diesem Ordner herunter (auf GitHub die Datei anklicken → „Download raw file“).
2. Öffne die Datei auf deinem Handy. Falls Android fragt: Erlaube einmalig die **Installation aus unbekannten Quellen** für deinen Browser bzw. Dateimanager.
3. Tippe auf **Installieren** → **Öffnen**. Fertig! 🚲

> Das Spiel läuft im Querformat. Kopfhörer empfohlen – die Musik wird live im Spiel erzeugt.

## 🎮 Steuerung

| Aktion | Handy | PC (Browser) |
|---|---|---|
| Lenken | Linker Daumen: ziehen (links/rechts) | A/D oder ←/→ |
| Treten | Rechts **Treten** halten (oder irgendwo rechts tippen) | W oder ↑ |
| Bremsen | **Bremse** | S, ↓ oder Leertaste |
| Tempomat (rollt allein weiter) | **Tempomat** antippen | T |

## ✨ Features

- **Unendliche Welt**: Terrain, Wege, Wälder, Wiesen, Blumen, Seen und Berge entstehen beim Fahren immer weiter (prozedural, in Chunks).
- **Dörfer** mit Häusern, Brunnen, Bänken, Holzstapeln, Gemüsegärten und Heuballen, jedes mit eigenem Namen. Neue Dörfer zu entdecken bringt +30 🪙.
- **NPCs im Alltag** (ohne Dialoge): Sie spazieren durchs Dorf und über Wege, hacken Holz, arbeiten im Garten, sitzen auf Bänken und schauen sich um. Fährst du vorbei, **winken** sie dir.
- **Quest-Reihe**: „Fahre X km“. Start bei 1 km, und jede neue Quest ist **× 1,25** länger (1 → 1,25 → 1,56 → 1,95 km …).
- **Fahrradladen** mit 6 Rädern: Hollandrad, Trekkingrad, Mountainbike, Rennrad, E-Bike und Goldenes Retro-Rad. Sie unterscheiden sich bei Tempo, Geländetauglichkeit und Bergkraft.
- **Münzen**: 1 🪙 pro 100 m, Quest-Belohnungen und Dorf-Entdeckungen.
- **Optik**: echte Schatten (Soft Shadows), Himmels-Beleuchtung (IBL), filmisches Tonemapping, Nebel und Dunst, Gras, das sich im Wind wiegt, und spiegelnde Seen.
- **Audio**: sanfte, generative Musik (Pads, Bass, Kalimba-Melodie mit Hall), Vogelzwitschern, Fahrtwind und Reifenrollen. Die Musik lässt sich mit 🎵 ein- und ausschalten.
- Der Spielstand wird automatisch gespeichert.

## 🛠️ Technik

- `Sonnenpfad/assets/` – das Spiel selbst (`game.js`, `index.html`, Three.js r158)
- `Sonnenpfad/java/` – schlanke Android-Hülle (Vollbild-WebView, keine Bibliotheken)
- `Sonnenpfad/build.sh` – baut die APK nur mit den Android-Build-Tools (ohne Gradle)
- Die APK wird automatisch per GitHub Actions gebaut (`.github/workflows/sonnenpfad-apk.yml`) und hier abgelegt.

Zum Ausprobieren am PC einfach `Sonnenpfad/assets/index.html` im Browser öffnen.
