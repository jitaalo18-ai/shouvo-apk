# Nock Nock Android editor — ongoing project requirements

The owner requires professional bug fixing and automated regression testing for every app update, without needing to repeat this request. Preserve the existing application ID, signing key, and project/library data. Version every update incrementally.

Before delivery: run core JVM tests, build the actual APK and test APK, and run Android emulator instrumentation cases for new behavior plus relevant existing editing/library features. Use isolated fixtures; investigate failures and rerun corrected cases instead of treating a failed suite as passed. Verify screenshots and APK integrity. Report the real test outcome, any untested physical-device behavior, and remaining limitations. Never claim all tests passed unless the recorded run confirms it.

V0.59: Search results of media kind VIDEO must split the main timeline at the playhead and insert between the original pieces. Search audio stays on SFX/music tracks, still images stay on overlays. Delete is pinned at the front of the selected-clip tool bar. Project title opens the same aspect ratio setting used by preview and export.

V0.60: Keep V0.59 behavior; each visual clip keyframe exposes a selectable joystick marker. Moving the joystick updates just that exact keyframe, preserving other motion points, timeline ranges, rotation, and scale. The owner confirmed Move/Pan only; do not add a separate joystick rotation mode. Test on both still images and videos, including undo/reopen and direction changes.
