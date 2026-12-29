#!/bin/bash
# Startet die App im Emulator, schiesst einmal und speichert Bilder und Log.
# Der Emulator rechnet ohne Grafikkarte, deshalb laeuft hier eine kleine Karte.
P=de.piinteractives.bmptbodentest
mkdir -p /tmp/shots
adb install -r build/emu.apk
adb shell settings put secure immersive_mode_confirmations confirmed
# kleiner Bildschirm (schneller) und keine Meldungen anderer Apps darueber
adb shell settings put global hide_error_dialogs 1
adb shell wm size 480x1066
adb shell wm density 210
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher   # haengt im Emulator sonst
sleep 15
run() {   # name
	adb shell am force-stop $P; adb logcat -c
	adb shell am start -n $P/com.godot.game.GodotAppLauncher
	for i in 1 2 3; do sleep 25; adb exec-out screencap -p > /tmp/shots/$1_$i.png; done
	SIZE=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); A=${SIZE%x*}; B=${SIZE#*x}
	W=$(( A > B ? A : B )); H=$(( A > B ? B : A ))
	# Meldung einer anderen App wegtippen, falls doch eine da ist
	for i in 1 2 3; do
		adb shell dumpsys window windows | grep -q "Not Responding" || break
		adb shell input tap $((W*54/100)) $((H*55/100)); sleep 6
	done
	echo "Bildschirm $W x $H" > /tmp/shots/$1_info.txt
	adb shell input tap $((W-125)) $((H-115)); echo "tap $?" >> /tmp/shots/$1_info.txt
	sleep 5; adb exec-out screencap -p > /tmp/shots/$1_feuer1.png
	sleep 10; adb exec-out screencap -p > /tmp/shots/$1_feuer2.png
	adb shell input swipe $((W-125)) $((H-115)) $((W-122)) $((H-115)) 4000; echo "swipe $?" >> /tmp/shots/$1_info.txt
	sleep 5; adb exec-out screencap -p > /tmp/shots/$1_feuer3.png
	sleep 15; adb exec-out screencap -p > /tmp/shots/$1_feuer4.png
	adb shell pidof $P > /tmp/shots/$1_pid.txt || echo "App laeuft nicht" > /tmp/shots/$1_pid.txt
	PID=$(adb shell pidof $P)
	adb logcat -d | grep -E "godot|Godot|androidemu|AndroidRuntime|libc  |DEBUG  | $PID " | grep -vE 'nativeloader|androidemu|libc  ' | tail -300 > /tmp/shots/$1_log.txt
}
run emu
