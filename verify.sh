set -exuo pipefail
adb install -r CuePilot.apk
adb install -r checks.apk
adb shell pm grant bd.cue.reader android.permission.RECORD_AUDIO
adb shell appops set bd.cue.reader SYSTEM_ALERT_WINDOW allow
adb shell settings put secure voice_recognition_service bd.cue.checks/bd.cue.reader.SimulatedSpeech
adb shell input keyevent 82
adb logcat -c
adb shell am instrument -r -w bd.cue.checks/bd.cue.reader.Runner | tee report.txt
adb logcat -d | grep -iE 'speech|recognition|bd.cue' | tail -50 || true
adb logcat -b crash -d > crashes.txt
cat crashes.txt
grep -q 'Speech callback completion 5' report.txt
grep -q 'INSTRUMENTATION_CODE: -1' report.txt
for item in Home Editor Back Save "Reader layout" "A play" "A pause" "Next line" "B restart" "Mismatch preview" "Follow transcript" Exit; do grep -Fq "$item OK" report.txt; done
adb shell am start -W -n bd.cue.reader/.Main
sleep 2
adb exec-out screencap -p > home.png
adb shell pidof bd.cue.reader
if grep -Fq 'Process: bd.cue.reader,' crashes.txt;then exit 1;fi
