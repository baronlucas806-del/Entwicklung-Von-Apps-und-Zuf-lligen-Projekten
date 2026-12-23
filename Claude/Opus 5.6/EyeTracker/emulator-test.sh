#!/bin/bash
# Laeuft in GitHub Actions: installiert die Testversion, spielt den ganzen Ablauf durch, sammelt Bilder und Logs.
P=de.piinteractives.eyetracker; mkdir -p /tmp/shots
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
sleep 45 # der Launcher braucht nach dem Start eine Weile
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb install -r -g --abi arm64-v8a app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell appops set $P PROJECT_MEDIA allow
adb logcat -c
adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/shots/test.txt
adb logcat -d -v brief | grep -E "BPTEST|Blickpunkt|AndroidRuntime|FATAL|SecurityException" | tail -150 > /tmp/shots/log.txt
adb pull /sdcard/Android/data/$P/files/. /tmp/shots/ || true
adb pull /sdcard/Movies/Blickpunkt/. /tmp/shots/ || true
ls -l /tmp/shots
grep -q "^OK (" /tmp/shots/test.txt
