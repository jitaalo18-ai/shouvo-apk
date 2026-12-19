set -exuo pipefail
adb install -r CuePilot.apk
adb install -r checks.apk
adb shell pm grant bd.cue.follow android.permission.RECORD_AUDIO
adb shell pm grant bd.cue.followtests android.permission.RECORD_AUDIO
adb shell appops set bd.cue.follow SYSTEM_ALERT_WINDOW allow
adb shell settings put secure voice_recognition_service bd.cue.followtests/bd.cue.follow.SimulatedSpeech
adb shell input keyevent 82
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 600000
adb shell wm dismiss-keyguard
sleep 25
adb logcat -c
adb shell am instrument -r -w bd.cue.followtests/bd.cue.follow.Runner | tee report.txt
adb logcat -b events -d | grep -E 'wm_.*(resum|pause|stop|focus)|am_crash' | tail -40 || true
adb logcat -d | grep -iE 'speech|recognition|bd.cue' | tail -50 || true
adb logcat -b crash -d > crashes.txt
cat crashes.txt
grep -q 'Speech callback completion 13' report.txt
grep -q 'INSTRUMENTATION_CODE: -1' report.txt
for item in "Continuous mode through 60 seconds" "Repeated split phrase recovers 8" "Card opens voice" "Visible recognition feedback" "One tap voice from paused timer" "Exit releases microphone" Home Editor Back Save "Reader layout" "A play" "A pause" "Next line" "B restart" "Skip incorrect word" "Follow transcript" Exit; do grep -Fq "$item OK" report.txt; done
adb shell am start -W -n bd.cue.follow/.Main
sleep 2
adb exec-out screencap -p > home.png
adb shell pidof bd.cue.follow
if grep -Fq 'Process: bd.cue.follow,' crashes.txt;then exit 1;fi
