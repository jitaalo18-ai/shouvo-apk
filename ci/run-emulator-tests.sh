#!/bin/bash
# Runs the on-device tests on the emulator started by the workflow and collects screenshots.
set -u
PKG=com.videoeditor.app
OUT=emulator-results
mkdir -p "$OUT"
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
APK=app/build/outputs/apk/debug/app-debug.apk
if [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-sync069* ]]; then
  adb install -g "$APK" | grep -q Success || exit 1
  echo "Clean install 069 passed"
  adb uninstall "$PKG" | grep -q Success || exit 1
  adb install -g previous/debug/app-debug.apk | grep -q Success || exit 1
  adb shell run-as "$PKG" sh -c '"mkdir -p files && echo keep > files/update-test"' || exit 1
  adb install -r -g "$APK" | grep -q Success || exit 1
  adb shell run-as "$PKG" cat files/update-test | grep -q keep || exit 1
  echo "Upgrade 068 to 069 retained app data"
else
  adb install -r -g "$APK"
fi
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell run-as $PKG rm -rf files/shots
# Auto Captions test material (models, speech); the tests copy it into the app
if [ -d ci-data ]; then
  adb shell mkdir -p /data/local/tmp/nn
  for f in ci-data/*; do adb push "$f" /data/local/tmp/nn/ > /dev/null && echo "pushed $f"; done
fi
adb logcat -c
# Explicit smoke branches run the studio feature suite; normal branches run all tests.
filter=()
if [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-sync069* || "${GITHUB_REF_NAME:-}" == smoke/studio-050-review06[34]* ]]; then
  filter=(-e class "$PKG.Sync69Test,$PKG.Trim65Test,$PKG.Review63Test,$PKG.Fx62Test,$PKG.KeyframeJoystick60Test,$PKG.MediaSearch58Test,$PKG.ProjectFormat59Test,$PKG.ToolSearch57Test,$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-fx062* ]]; then
  filter=(-e class "$PKG.Fx62Test,$PKG.KeyframeJoystick60Test,$PKG.MediaSearch58Test,$PKG.ProjectFormat59Test,$PKG.ToolSearch57Test,$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-keyframe06[01]* ]]; then
  filter=(-e class "$PKG.KeyframeJoystick60Test,$PKG.MediaSearch58Test,$PKG.ProjectFormat59Test,$PKG.ToolSearch57Test,$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-search059* ]]; then
  filter=(-e class "$PKG.MediaSearch58Test,$PKG.ProjectFormat59Test,$PKG.ToolSearch57Test,$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-search058* ]]; then
  filter=(-e class "$PKG.MediaSearch58Test,$PKG.ToolSearch57Test,$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-search057* ]]; then
  filter=(-e class "$PKG.ToolSearch57Test,$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-recent056* ]]; then
  filter=(-e class "$PKG.Recent56Test,$PKG.VideoImport56Test,$PKG.FolderImportTest,$PKG.Editor54Test,$PKG.FolderImportUiTest,$PKG.TimelineAudioTest,$PKG.TimelineVideoTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-editor054* ]]; then
  filter=(-e class "$PKG.Editor54Test,$PKG.FolderImportTest,$PKG.FolderImportUiTest,$PKG.RemoveBgTest,$PKG.VideoFxPlaybackTest,$PKG.LayerSelectionTest,$PKG.TimelineVideoTest,$PKG.TimelineAudioTest,$PKG.Layout50Test")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-layers053 ]]; then
  filter=(-e class "$PKG.LayerSelectionTest,$PKG.TimelineVideoTest,$PKG.TimelineAudioTest,$PKG.Layout50Test,$PKG.VideoFxPlaybackTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-video052 ]]; then
  filter=(-e class "$PKG.TimelineVideoTest,$PKG.TimelineAudioTest,$PKG.Layout50Test,$PKG.VideoFxPlaybackTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050-audio051 ]]; then
  filter=(-e class "$PKG.TimelineAudioTest,$PKG.Layout50Test,$PKG.SceneDuckTest,$PKG.VideoFxPlaybackTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-050* ]]; then
  filter=(-e class "$PKG.Layout50Test,$PKG.SceneDuckTest,$PKG.CompoundUiTest#multiTrackCompoundByLongPress,$PKG.StudioUiTest,$PKG.VideoFxPlaybackTest,$PKG.BackgroundExportTest#exportContinuesAfterStop")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-034* ]]; then
  filter=(-e class "$PKG.SceneDuckTest,$PKG.VideoFxPlaybackTest,$PKG.BackgroundExportTest#exportContinuesAfterStop")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-033* ]]; then
  filter=(-e class "$PKG.BackgroundExportTest,$PKG.LargeExportTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-032* ]]; then
  filter=(-e class "$PKG.RemoveBgTest,$PKG.VideoFxPlaybackTest,$PKG.StudioToolsTest")
elif [[ "${GITHUB_REF_NAME:-}" == smoke/studio-* ]]; then
  filter=(-e class "$PKG.StudioToolsTest,$PKG.StudioUiTest,$PKG.TextDesignTest")
fi
adb shell am instrument -w -r "${filter[@]}" $PKG.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/instrumentation.txt" 2>&1
STATUS=$?
timeout 120 adb logcat -d -v time > "$OUT/logcat.txt" 2>&1
timeout 180 adb exec-out run-as $PKG tar -cf - files/shots > "$OUT/shots.tar" 2>/dev/null && tar -xf "$OUT/shots.tar" -C "$OUT" && rm "$OUT/shots.tar"
grep -E "^(OK|FAILURES|Tests run)|INSTRUMENTATION_(RESULT|CODE|STATUS: stream)|^[0-9]+\)" "$OUT/instrumentation.txt" | head -60
cat "$OUT/files/shots/report.txt" 2>/dev/null
if [ $STATUS -ne 0 ] || ! grep -q "^OK (" "$OUT/instrumentation.txt"; then
  echo "On-device tests FAILED"
  exit 1
fi
echo "On-device tests passed"
