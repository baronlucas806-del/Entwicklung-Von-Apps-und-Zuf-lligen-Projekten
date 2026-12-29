# BMPT Boden-Test

Schritt 1 vom BMPT-72-Spiel: ein Boden aus lauter kleinen Kugeln, der sich wie kinetischer Sand verhält. Er klebt, fliegt in Klumpen weg und zerfließt langsam.

## Handy (Android, `BMPT-Boden-Test.apk`)
- Links ziehen: fliegen
- Rechts ziehen: umsehen
- Roter Knopf: Feuer auf den Punkt in der Mitte (halten = Dauerfeuer)
- Oben: Waffe wählen, **Messung** (wie viele Kugeln schafft das Handy bei 60 FPS), **Neu** (Boden zurücksetzen)

## PC
- Linke Maustaste: Explosion, rechte Maustaste halten: umsehen
- W A S D fliegen, Q / E runter / hoch, Umschalt schneller
- 1 / 2 / 3 Waffe, M Messung, R zurücksetzen, F11 Vollbild, Esc beenden

## Technik
Godot 4.8. Die Physik läuft in Compute-Shadern (`sim/`), das Zeichnen in `render/`, die Einstellungen für PC und Handy stehen oben in `main.gd`.
Ruhiger Boden ist eine Höhenkarte. Wo etwas explodiert oder rutscht, werden daraus echte Kugeln. Bleiben sie liegen, werden sie wieder Boden.

Die APK baut `.github/workflows/bmpt-boden-test-apk.yml` automatisch.
