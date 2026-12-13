#!/bin/bash
set -eu
mkdir -p emulator-results
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.videoeditor.app.Layout50Test#zoomedVideoAndTimeline com.videoeditor.app.test/androidx.test.runner.AndroidJUnitRunner
adb shell am start -W -n com.videoeditor.app/.MainActivity
python3 ci/voice.py
