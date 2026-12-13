# Astra Ride – Android
Ein gemütlicher prozeduraler Fahrrad-Prototyp mit endloser Straße, Dörfern, animierten Einwohnern, eigener synthetisierter Ambient-Musik, Distanzquests (+25 %), Münzen und vier Fahrrädern. Fortschritt wird lokal gespeichert. Die Grafik ist eine stilisierte Pseudo-3D-Landschaft, keine fotorealistische 3D-Simulation. Die Bewegung folgt dem Weg; freies Verlassen der Straße ist nicht vorgesehen.

## Installation
Unter [Releases](../../../../releases) die APK herunterladen, auf Android öffnen und gegebenenfalls die Installation aus dieser Quelle erlauben. Alternativ unter Actions den Build "Astra Ride APK" öffnen und das APK-Artefakt herunterladen/entpacken. Android 6 oder neuer. Die APK ist debug-signiert; keine Netzwerkberechtigung.

## Steuerung
Querformat: Fahren halten, Bremse drücken, mit Pfeilen lenken. Im Fahrradladen können verdiente Münzen ausgegeben werden. Erste Quest: 1 km. Keine Dialoge.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Im Projektordner `gradle :app:assembleDebug` ausführen. Ausgabe: app/build/outputs/apk/debug/app-debug.apk. GitHub Actions automatisiert den Build. Noch nicht auf einem echten Gerät getestet.
