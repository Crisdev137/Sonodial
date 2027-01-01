#!/bin/bash
adb root || true; sleep 2; adb wait-for-device
adb shell "setprop persist.sys.locale es-MX; stop; start"; sleep 5
for i in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done; sleep 15
adb shell input keyevent 82
adb shell mkdir -p /sdcard/Music
for f in musica/*.mp3 musica/*.flac; do [ "$(basename $f)" = 99.mp3 ] && continue; adb push "$f" /sdcard/Music/ >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/$(basename $f)" >/dev/null; done; sleep 6
adb shell mkdir -p /sdcard/Music/Extra; adb push musica/Extra/96.mp3 /sdcard/Music/Extra/ >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/Extra/96.mp3 >/dev/null; sleep 2
adb shell mkdir -p /sdcard/Download; adb push musica/respaldo.json /sdcard/Download/ >/dev/null
python3 pruebas/probar.py Sonodial-nativo.apk
