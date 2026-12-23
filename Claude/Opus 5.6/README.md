# Blickpunkt – Eye-Tracker fürs Handy

Die Frontkamera verfolgt deine Augen, und kleine runde Punkte zeigen live auf dem Bildschirm, wo du hinschaust – auch über anderen Apps und in der Bildschirmaufnahme.

## Installieren (Android 10 oder neuer)
1. `Blickpunkt.apk` aufs Handy laden und öffnen.
2. Samsung blockiert die Installation? *Einstellungen → Sicherheit und Datenschutz → Automatische Sperre* für die Installation ausschalten, danach wieder ein.
3. In der App die drei Schritte abarbeiten: Kamera erlauben, „Über anderen Apps anzeigen“ einschalten, kalibrieren.
   Ist der Schalter ausgegraut: App-Info von Blickpunkt → drei Punkte oben rechts → *Eingeschränkte Einstellungen zulassen*.

## Kalibrieren
- **Gründlich (6 Minuten)** oder **sehr gründlich (10 Minuten)**: ruckartig springender Punkt, aufploppende Bilder, kleine bewegte Szenen und verschiedene Kopf- und Handyhaltungen, am Ende ein Genauigkeitstest an neuen Stellen. Zwischen den Teilen ist Pause, „Zurück“ unterbricht ohne Datenverlust.
- **Schnell (40 Sekunden)** zum Ausprobieren.

## Benutzen
- **Starten** drücken. Unten schwebt eine kleine Leiste: aufnehmen, Punkte aus/ein, löschen, nachjustieren, beenden.
- Videos landen in der Galerie im Ordner `Movies/Blickpunkt` (ohne Ton).
- Anzeige: einzelne Punkte, Fixationen (Kreise wachsen beim Verweilen) oder Wärmekarte.
- Licht von vorn und ein ruhig gehaltenes Handy machen am meisten aus. Hoch- und Querformat brauchen je eine eigene Kalibrierung.

## Technik
MediaPipe Face Landmarker findet Gesicht und Iris, ein eigener Suchlauf im vollen Kamerabild verfeinert die Pupillenmitte, eine Ridge-Regression rechnet nach persönlicher Kalibrierung auf den Bildschirm um. Alles läuft auf dem Handy, die App hat keine Internet-Berechtigung.
Gebaut wird automatisch über `.github/workflows/eye-tracker-apk.yml`. Jeder Bau hat eine neue Test-Signatur: vor einem Update die alte Version deinstallieren.
