#!/bin/bash
# Startet die App im Emulator, schiesst einmal und speichert Bilder und Log.
# Der Emulator rechnet ohne Grafikkarte, deshalb laeuft hier eine kleine Karte.
P=de.piinteractives.bmptbodentest
mkdir -p /tmp/shots
adb install -r build/emu.apk
adb shell settings put secure immersive_mode_confirmations confirmed
run() {   # name
	adb shell am force-stop $P; adb logcat -c
	adb shell am start -n $P/com.godot.game.GodotAppLauncher
	for i in 1 2 3; do sleep 25; adb exec-out screencap -p > /tmp/shots/$1_$i.png; done
	SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); A=${SIZE%x*}; B=${SIZE#*x}
	W=$(( A > B ? A : B )); H=$(( A > B ? B : A ))
	echo "Bildschirm $W x $H" > /tmp/shots/$1_info.txt
	adb shell input tap $((W-250)) $((H-230)); echo "tap $?" >> /tmp/shots/$1_info.txt
	sleep 5; adb exec-out screencap -p > /tmp/shots/$1_feuer1.png
	sleep 10; adb exec-out screencap -p > /tmp/shots/$1_feuer2.png
	adb shell input swipe $((W-250)) $((H-230)) $((W-245)) $((H-230)) 4000; echo "swipe $?" >> /tmp/shots/$1_info.txt
	sleep 5; adb exec-out screencap -p > /tmp/shots/$1_feuer3.png
	sleep 15; adb exec-out screencap -p > /tmp/shots/$1_feuer4.png
	adb shell pidof $P > /tmp/shots/$1_pid.txt || echo "App laeuft nicht" > /tmp/shots/$1_pid.txt
	PID=$(adb shell pidof $P)
	adb logcat -d | grep -E "godot|Godot|androidemu|AndroidRuntime|libc  |DEBUG  | $PID " | grep -vE 'nativeloader|androidemu|libc  ' | tail -300 > /tmp/shots/$1_log.txt
}
run emu
