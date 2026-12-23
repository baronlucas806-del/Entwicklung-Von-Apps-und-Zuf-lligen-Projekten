#!/bin/bash
# Laeuft in GitHub Actions: installiert die Testversion, spielt den ganzen Ablauf durch, sammelt Bilder und Logs.
P=de.piinteractives.eyetracker; mkdir -p /tmp/shots
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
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
