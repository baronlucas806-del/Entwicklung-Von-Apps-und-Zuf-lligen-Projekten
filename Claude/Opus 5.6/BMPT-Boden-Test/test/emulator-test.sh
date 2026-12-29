#!/bin/bash
# Startet die App im Emulator, schiesst einmal und speichert Bilder und Log.
P=de.piinteractives.bmptbodentest
mkdir -p /tmp/shots
adb logcat -c
adb install -r build/emu.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1
sleep 60
adb exec-out screencap -p > /tmp/shots/emu1.png
SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); A=${SIZE%x*}; B=${SIZE#*x}
W=$(( A > B ? A : B )); H=$(( A > B ? B : A ))
# Feuerknopf unten rechts kurz halten (Pixel 7: Skalierung 2)
adb shell input swipe $((W-250)) $((H-250)) $((W-248)) $((H-250)) 500
sleep 5
adb exec-out screencap -p > /tmp/shots/emu2.png
adb shell pidof $P > /tmp/shots/pid.txt || echo "App laeuft nicht" > /tmp/shots/pid.txt
adb logcat -d | grep -iE "godot|vulkan|AndroidRuntime|DEBUG  |piinteractives" | tail -150 > /tmp/shots/logcat.txt
