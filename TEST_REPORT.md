# V0.28 validation (2026-12-04, Bangladesh)

Tested code: `dcd7ff0d557dbb318f13dc3a257189f39578b99d`.
CI: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/47189522359

- Core JVM suite and APK build: passed.
- Android 12 validation run 47192771181: **48/49 passed** in 1,203.756 seconds. Favourites persistence/UI, migration, folder imports, playback recovery, captions, voice processing and large-video export passed. The live internet image-search screenshot test timed out after 45 seconds waiting for results; live search availability is not validated by this run. The controlled image-search/download test passed.
- Validation run: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/47192771181 (same APK artifact; only runner workflow differs).
- Corrected voice-preview measurement: -18.0 dB; original requirement below -10 dB passed.
- Initial run 47131605922: 48/49 Android tests passed, including Favourites persistence, UI, migration, folder imports, playback recovery and 1 GiB export. Existing voice-preview noise test failed because its wall-time measurement could include audio outside the intended quiet source interval after a seek. Added an optional diagnostic timestamp window and paused before seeking; the audio processing and original -10 dB threshold are unchanged.
- Two final-run emulator attempts stopped while installing speech fixture tools on ubuntu-latest (Ubuntu 26.04), before app tests. Validation moved to Ubuntu 22.04 using the exact APK artifact from run 47189522359; the normal emulator workflow is pinned to Ubuntu 22.04 for future builds.
- Favourites screenshot inspected: separate tab, gold stars, search, preview, insert/rename/delete controls.
- APK: versionCode 28 / versionName 0.28, package `com.videoeditor.app`, 107,902,822 bytes.
- APK SHA-256: `627ff877becae0f442f4ed6cc62603732590217e1dcb804edd87ced2fc36edb2`.
- Signature verified; unchanged certificate SHA-256 `9ad27be4862060f72ca76fc6b6bc440ba4c61d6bfac2c98ff31fb3e202dc101b`.

Favourites references existing library rows; starring/un-starring never duplicates or removes media. Delete still removes the original library entry after confirmation. Room schema 7 -> 8 adds a default-false flag; the legacy migration test preserves existing projects and imports. Validation uses an Android 12 emulator and controlled fixtures, not the user's physical phone or original project.

# V0.27 validation (2026-12-03, Bangladesh)

Tested code: `c28df824efd078a2d508334956193e03c4d243c9`.
CI: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/47062353343

- Core JVM suite: passed.
- Android 12 emulator: **47/47 tests passed** in 897.163 seconds.
- New Video FX stress regression: 55 sequential effects, only the active clip owns an auxiliary player, timeline advances across 3.7 and 4.8 seconds, pause/reseek works, deleting effects releases players. Passed.
- New stalled-preview regression: deliberately stopped main player retains play intent; overlay pauses, automatic recovery resumes at the same timeline position, no recovery error. Passed.
- Existing folder imports, caption rendering, timeline edits, voice processing, image search, sorting and Trending regressions: passed.
- 1 GiB isolated-video export: 1,121,420,831-byte input / 66,005 ms; exported in 12,487 ms, every encoded video sample identical.
- APK versionCode 27 / versionName 0.27, package `com.videoeditor.app`, 107,886,438 bytes.
- SHA-256: `06b5c23415617f10b08b36fdda9f0c6eb49971e6b12c4151ef2c930782c41865`.
- Signature verified; existing certificate SHA-256 `9ad27be4862060f72ca76fc6b6bc440ba4c61d6bfac2c98ff31fb3e202dc101b`.

The user's screen recording shows an unchanging main timeline while an overlay moves; source review found eager allocation of all auxiliary players and synchronization based on play intent instead of actual main progress. These paths are corrected. The recording does not establish the exact device-level trigger. Tests use controlled media on an emulator, not the user's original project/source files or phone. Concurrent overlapping clips still need concurrent decoders; the stress test covers sequential clips. Recovery retries a non-advancing preview after five seconds, at most twice per Play attempt, then pauses with a message. No database migration or media deletion.

# V0.26 validation (2026-12-02, Bangladesh)

Tested code commit: `87f6c620072f91105e90cf681d8e7b00bbddb7bc`.
CI: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/46834240943

- Core JVM suite: passed.
- Android 12 emulator: **45/45 tests passed** in 878.989 seconds.
- Folder import: all five library kinds filter compatible files from mixed nested folders; cycles and duplicate document IDs are ignored; inaccessible folders are reported. Passed.
- Importing 55 images and cancelling after a completed copy: passed; completed database records and files remain usable.
- Removing original provider files leaves all imported private copies intact: passed.
- Empty folder: passed.
- Add Folder UI: displayed beneath the main import action in all five libraries; document-tree contract result imports into the selected destination and reports counts. Passed. Video FX screenshot inspected for placement.
- Existing caption, editor, overlay, image search, Trending, sorting and voice-isolation regression tests: passed.
- 1 GiB isolation export: 1,121,420,831-byte input, 66,005 ms duration; export completed in 13,248 ms with every encoded video sample identical.
- Earlier attempts failed in test-only provider startup (DocumentsProvider system permission, then missing Kotlin runtime in the separate test APK process). Replaced it with a Java ContentProvider fixture; the final complete run passed. This provider is absent from the production APK.
- APK: `com.videoeditor.app`, versionCode 26 / versionName 0.26, 107,870,054 bytes; arm64-v8a and x86_64.
- Signature verified; unchanged certificate SHA-256 `9ad27be4862060f72ca76fc6b6bc440ba4c61d6bfac2c98ff31fb3e202dc101b`.
- APK SHA-256 `75f1c76d3bfa67d23b313645603a2db9348b565f52559213958350bf6230096b`.

Limits: tests used an Android 12 emulator and a deterministic ContentResolver provider. The UI test injects the document-tree picker result; it does not automate a physical phone's folder chooser or verify every OEM/cloud provider. Folder import runs while the editor is open, includes subfolders, and skips incompatible/unreadable files. Android controls allowed folder selection. Reimporting the same folder creates new copies. App-private copies survive deleting originals but not uninstalling or clearing app data. No database migration. The large-export fixture is 640x360 valid CBR filler, not the user's original video or 4K/HDR.

# V0.25 validation (2026-11-21, Bangladesh)

Tested code commit: `792d3036bcbdf21f6d539d2861e8ef1da14306d8`.
CI: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/44816811000

- Core JVM suite: passed (118 existing tests).
- Android 12 emulator: 42/42 passed in 767.448 seconds.
- All six sorting orders, case-insensitive names, stable ties, and saved sort preference: passed.
- Trending: separate byte-identical copy, rename, persistence through repository reopen, deletion independent of the original, and video metadata: passed.
- Trending UI: tabs, Add Video callback, Copy to Trending, playback, stop, rename/remove controls and insert callback: passed.
- Image Search: live results, at least three decoded thumbnails, and full-image semantic presence: passed. Native grid and white text contrast inspected. Captured full-image/download screenshots include transitional loading frames; they are not evidence of the final rendered frame.
- Gallery download fixture: original bytes preserved, pending MediaStore row published, UI download success and enabled Save to Overlay Folder action: passed.
- Previous 50-image/video owned-copy, captions, migrations, voice processing and editor regressions: passed.
- Dynamic export: 41 captions, changing yellow word position verified.
- 1 GiB isolated-video export: input 1,121,420,831 bytes / 66,005 ms; export 13,577 ms, every encoded video sample identical.
- Earlier run 44699698690 had 41/42 passes with a thumbnail timeout. Added original-image fallback, explicit retry and diagnostic logging; final run passed. A later external fixture-setup stall motivated bounded download retries in CI.
- APK: `com.videoeditor.app`, versionCode 25 / versionName 0.25; 107,738,978 bytes; arm64-v8a and x86_64.
- Signature verified; certificate SHA-256 `9ad27be4862060f72ca76fc6b6bc440ba4c61d6bfac2c98ff31fb3e202dc101b`, unchanged.
- APK SHA-256 `3d693e1299c138259a9c87a4f90872c28948023ab8d2252ace52f1a9619b8d2e`.

Limits: emulator verification, not the user's physical phone or original video. The 1 GiB fixture uses 640x360 valid CBR filler, not 4K/HDR. Image Search depends on public provider metadata and source availability; results may load progressively or fail, and provider changes can require maintenance. Related images are other results from the same query. Gallery download byte tests use a deterministic image fixture. App-private copies survive original deletion, but not uninstall or clearing app data. Trending is a personal collection, not an online trends feed.

# V0.23 validation (2026-11-16, Bangladesh)

Tested code commit: `8901f46b31c42c928bde87e1c8b36be7ab23939f`.
CI: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/43799406161

- Core JVM suite (118 tests): passed.
- Android 12 emulator: 36/36 passed in 869 seconds.
- Imported 50 images and one video; deleted originals and verified each private copy remains byte-identical, uniquely named, readable and correctly typed.
- Image preview, separate insert action, name search, rename, removal, and project-reference-safe cleanup: passed.
- Image downloader: transparent PNG byte preservation and alpha decoding; invalid URLs and invalid image bytes rejected.
- Search UI: keyword entry and provider controls passed. Screenshot confirms live image results rendered inside the app. Automated tests do not assert third-party result contents or complete a live-site long-press download; download validation uses a deterministic embedded-image fixture.
- Final screenshots inspected with the actual dark app theme. Search provider loads may remain in progress, and the keyboard may remain visible when switching providers.
- Existing Bengali/English recognition, dynamic-caption export with 41 captions, database migrations, compound editing, and voice processing: passed.
- 1 GiB isolation export: input 1,121,420,831 bytes / 66,005 ms; export completed in 13,660 ms, every encoded video sample identical.
- APK: `com.videoeditor.app`, versionCode 23 / versionName 0.23, arm64-v8a and x86_64.
- Signature verified; certificate SHA-256 `9ad27be4862060f72ca76fc6b6bc440ba4c61d6bfac2c98ff31fb3e202dc101b`, unchanged from previous versions.
- APK SHA-256 `5cd51ea9fd0119838015e8c91329eea97ecf6c1f1d3a1b9d241136a15de525a2`.

Limits: emulator verification, not the user's physical phone or original video. Large-export fixture uses 640x360 valid CBR filler, not 4K/HDR. Image Search requires internet; websites may show consent/CAPTCHA or refuse downloads. App-private copies survive original-file deletion, but not app uninstall or clearing app data.

# V0.22 validation (2026-11-16, Bangladesh)

Tested code commit: `349d46b0527f737b95fa4c40508f71d3c17b4c26`.
CI: https://github.com/jitaalo18-ai/shouvo-apk/actions/runs/43746147908

- 118 JVM unit tests: passed.
- 31/31 Android 12 emulator tests: passed.
- Dynamic rendering: stable layout, moving yellow word, English and Bengali glyphs, translucent panel.
- Native Whisper word timings, UTF-8 subword merging, saved caption timing and clip serialization: passed.
- Export with 41 captions: completed; yellow-word position changes across sampled output frames.
- Old schema-3 projects upgrade through schema 7 and retain their clips and library references. The first run exposed a stale migration list in the test setup; the updated test includes the same 6-to-7 migration already registered by the app.
- Existing real Bengali and English recognition, caption UI, compound clips, voice processing and isolation: passed.
- 1 GiB isolated-video regression: passed; output retains identical encoded video samples and restores preview.
- APK package `com.videoeditor.app`, versionCode 22 / versionName 0.22, arm64-v8a and x86_64.
- Signature verified; certificate SHA-256 `9ad27be4862060f72ca76fc6b6bc440ba4c61d6bfac2c98ff31fb3e202dc101b`, matching previous releases.
- APK SHA-256 `3f6997b4383cd6bcc0023946ccd2e7c2727c0e674182098c517c944045fe6072`.

Limits: tests ran on an emulator, not the user's S25 Ultra or original video. The 1 GiB fixture tests large encoded size (640x360 with valid CBR filler), not real-phone 4K/HDR. Whisper recognition/timing is approximate. Existing captions require regeneration for word timing; adding/removing words clears old timing, while same-word-count corrections retain timing slots.

# V0.20 validation (2026-11-15)

Executed (GitHub Actions):
- core JVM tests: 111 passed. New: sample-rate converter (44.1 -> 48 kHz error 93-125 dB below
  the signal, 23.5 kHz alias -78 dB when going down, no delay, exact lengths, equal rates
  untouched); Isolate voice covers the whole main timeline incl. compound clips, not music;
  stored and old projects still read.
- Before the app: the C API that the app calls was checked on a PC against DeepFilterNet's own
  tool, sample for sample (difference 60 dB below the signal; delay 1440 samples taken out).
- Android 12 emulator, 27/27 instrumented tests passed, zero player errors (IsolateVoiceTest new):
  - Real Bangla speech (Google FLEURS) with 1 s pauses + traffic (rumble, passing car, horns,
    8 dB below the voice) + laptop-like music (12 dB below), as 48 kHz and 44.1 kHz videos:
    SI-SDR 6.3 -> 12.4 dB; pauses -40.3 -> -86.5 dBFS (noise gone); the voice -1.0 dB;
    lined up with the input to the sample; WAV as long as the video; 14 s of sound in
    3.5-4.0 s on the emulator CPU. Processed once (memory, then disk: never twice).
  - Preview: the main player plays the isolated voice (48 kHz mono) with the video's picture;
    switching off gives the clip's own sound again (this found a real bug: Media3 reused the
    old source when only the item's tag changed - fixed with a cache key of its own).
  - Export: pauses -40.3 -> -87.0 dBFS; the voice in step with the picture exactly like the
    original sound (this found a 21 ms offset - the AAC encoder's start-up samples - fixed).
  - Button: tap "Isolate voice" -> on for both clips, popup + dots on screen, button lit;
    Minimize; the video keeps playing while both files are processed (41.9 s on the emulator
    at test speed); afterwards no dots, the player plays the voices; tap again -> off; undo.
  - All earlier tests pass (Voice enhance, processing, sink contract, captions, compound...).

Not executed / needs a real phone: listening; how fast the network runs on the S25 Ultra
(arm64 build is optimised and checked to load, but only the x86_64 emulator ran it). Not
removed by design: other people speaking (also a voice to the network).

---
# V0.19 validation (2026-11-15)

Executed (GitHub Actions):
- core JVM tests: 104 passed. New: the learned noise of steady hiss is right to 0.1 dB (also
  with a voice 80 % of the time, stereo, other sample rates); noise reduction with the learned
  noise from the very first second: -27 dB at 100 %, -20 dB at 70 %, voice -0.3 dB; without a
  profile nothing is changed; profile file format; silence gives no profile.
- Android 12 emulator, 24/24 instrumented tests passed, zero player errors in the whole run:
  - VoiceProcessingUiTest (720x1280, 48 kHz phone-like video with hiss, the same file twice):
    noise reduction switched on WHILE PLAYING (20 small slider steps like a finger) -> the
    Processing popup and the dots appear, the video keeps playing; volume and voice changed while
    it processes; Minimize -> popup gone, dots and progress line stay; 33 position checks while
    processing: the video always moved on (smallest step 360 ms per ~450 ms); when done the dots
    and "Processing…" are gone from the screen, 70 % shown; the preview takes the learned noise
    (-18 dB in a pause); the second clip of the same file and a restart (memory cleared, read
    from disk) need no processing again (file decoded exactly once).
  - VoiceSinkContractTest: 3,000 sound pieces, effects switched on/off 7,782 times at random
    moments (also half way through a piece): no error, 15,223,204 of 15,223,204 bytes passed on.
    The 0.18 code fails this (it is the "video pauses" crash, also seen in a 0.19 test run's log
    before the fix: IllegalArgumentException at DefaultAudioSink.handleBuffer).
  - Export of the noisy clip: hiss -41.2 -> -68.5 dB (100 %), -61.0 dB (70 %); the first second
    -42.4 -> -70.2 dB (no learning time); voice -24.8 -> -25.1 dB; overlay sound -41.5 -> -68.6 dB.
  - Preview: Reduce noise 100 % -26.9 dB in a pause; CPU for the sound 1.1 %.
  - All earlier tests (V0.18 panel, captions, compound, alignment...) pass.

Not executed / needs a real phone: listening by ear; how long the one-time processing takes for
a long real phone video (minutes) on the S25 Ultra - not measured (in the tests it was slowed down
on purpose so the popup could be checked).

---
# V0.18 validation (2026-11-14)

Executed (GitHub Actions):
- core JVM tests: 102 passed (20 new): with nothing set the sound comes back sample-exact
  (also in uneven blocks, also after a reset); volume, fade in / out ramps; volume 200 % and
  Enhance never pass full scale; noise reduction on a voice + hiss test signal: hiss -20.9 dB at
  100 %, -17.8 dB at 70 %, voice changed by only -0.17 dB; Enhance: +11 dB at 3 kHz vs +4 dB at
  150 Hz, 30 Hz rumble cut; settings per clip follow the positions to the sample; live mode
  delay; noisy / clean / steady-tone detection; auto volume; the preview's clip finder (also
  after an image, for two clips cut from the same part of a file, and a queue it was not told
  about); Voice enhance timeline edits (only clips with sound, ranges, apply to all, remove-noise
  toggle, auto adjust, split keeps the fades at the outer ends); database text form.
- Android 12 emulator, 22/22 instrumented tests passed (4 new in VoiceEnhanceTest; DB upgrade
  test now 3 -> 6):
  - Export of a noisy 8 s clip (hiss -41 dB): Reduce noise 100 % -> pauses at -61.7 dB (-20.5 dB),
    70 % -> -58.9 dB, voice -24.8 -> -27.2 dB. Volume 50 % -> -6.2 dB; during a 3 s fade in -14 dB.
  - Sound on another track (video overlay, main muted): its noise reduction works in the export
    (-41.5 -> -62.1 dB).
  - Preview player: after seeks to 2.0 / 9.0 / 6.0 s the processed sound was mapped to 2.020 /
    9.002 / 6.013 s; playing across a cut, the clip at 50 % measured -6.0 dB and the clip at
    100 % 0.0 dB; muting a clip while the project is open -> -149 dB (heard right away).
  - Panel through real touch: Voice enhance button -> panel; Auto finds exactly 1 noisy clip
    (the steady tone clip is not called noise) -> "Remove noise on 1 clip" -> 70 % on that clip
    -> "Noise removed on 1 clip"; Auto adjust audio sets both volumes, undo takes it back;
    sliders (Reduce noise, Enhance voice, Volume, Fade in, Fade out) change the clip, "Apply
    enhancement to all clips" copies to the other clip; one drag = one undo step; ✓ closes and
    everything is in the database; the panel closes when the clip is deselected. Screenshots
    70-74 checked.

Not executed / needs a real phone: listening. The emulator has no speaker, so the sound was
judged by measurements only. How natural the noise reduction sounds on real recordings (wind,
street, music under the voice) should be checked by ear on the S25 Ultra.

---
# V0.17 validation (2026-11-14)

Executed (GitHub Actions):
- core JVM tests: 82 passed, incl. 8 new alignment tests: close to the centre -> exactly centred
  with both guides; only the close axis snaps; outside the tolerance it moves freely; edges snap
  to the frame edges; the same pixel tolerance in 9:16, 16:9, 1:1 and 4:5; bounding box of turned
  elements; video framing with the given tolerance.
- Android 12 emulator, 18/18 instrumented tests passed, incl. AlignmentUiTest through real touch
  input, in 9:16 (643x1143 preview), 16:9 (1080x607), 1:1 (1080x1080) and 4:5 (914x1143):
  overlay dragged to 6 / 5 px from the centre -> exactly 0.5 / 0.5, both guides drawn while the
  finger is down, gone after it lifts; dragged 70 / 90 px away -> follows the finger, no guide;
  only left-right close -> only the vertical guide; a text and the main video snap the same way.
  Screenshots checked (yellow dotted guides, yellow selection frame).

Not executed / needs a real phone: the feel of the haptic tick and the snap distance on the S25
Ultra (8 dp; easy to change in ALIGN_TOLERANCE).

---
# V0.16 validation (2026-11-14)

Executed (GitHub Actions on the merged code):
- core JVM tests: 74 passed, incl. captions from speech (no overlaps, min / max time, noise
  dropped), replacing auto captions keeps typed text, text clips trim / split, captions inside
  compounds follow the framing, timing moved onto detected speech, sound cut into parts at pauses.
- Android 12 emulator (x86_64), 17/17 instrumented tests passed, incl.:
  - English speech (espeak-ng, starts after 1.5 s of silence), Small model: every word right
    ("hello, everyone. today i will show you how to make a video. first open the editor, then add
    your clips, and press export."), first caption at 1.36 s; 13 s of audio in 5-8 s.
  - Real Bangla speech (Google FLEURS), Bangla model: 7 s sentence CER 9.1% ("দ্বীপপুঞ্জ এবং
    লেগগুলোতে আবস্থিকভাবে..." vs "...লেকগুলোতে আবশ্যকভাবে..."), 35-48 s on the emulator CPU.
  - 43 s of continuous Bangla (several sentences): CER 9.4%, 102% of the text (nothing cut off),
    206 s on the emulator CPU.
  - Export: the caption is burned in where and when it should be (difference 106 inside the
    caption box, 0.1 elsewhere, 0.0 before its time).
  - UI: Captions -> English -> Create -> 4 captions on the text track and in the preview; Edit
    words; Style Box for all captions; Undo; Video FX from the library lands on the overlay
    layer at the playhead with the main track unchanged.
  - Database 3 -> 5 upgrade keeps old projects; captions (Bangla text) are saved and read back,
    also inside compounds.
- Model accuracy with the whisper.cpp command line on 10 FLEURS Bangla clips is in the
  models-v1 release notes (ACCURACY.md).
Bugs found by the tests and fixed: captions started before the words (now aligned to the voice);
long Bangla speech was cut off after ~220 tokens per 30 s (now parts at pauses + full window);
broken Bangla letters at piece borders (UTF-8 carried over); ffmpeg / float WAV issues in CI.

Not executed / needs a real phone: speed on the S25 Ultra (emulator: about 5x the audio length for
Bangla; a phone CPU should be several times faster), the 574 MB download over mobile data,
Bangla with music in the background, very long videos (memory).

---
# V0.15 validation (2026-11-14)

Executed (GitHub Actions on the merged code):
- core JVM tests: 67 passed, incl. 9 new multi-track tests: main + overlay + sound + music in one
  compound plays exactly as before (sampled every 250 ms per track, incl. overlay framing); the
  music part past the compound stays on its track; overlay-only and sound-only compounds; adding
  clips to an existing compound gives one flat compound; uncompound restores tracks and overlay
  order; splitting a compound does not play its music twice; moving a compound takes its overlays
  along; compound framing moves / zooms overlays inside; trimming an overlay compound.
- Android 12 emulator, 12/12 instrumented tests passed, incl. the new
  CompoundUiTest.multiTrackCompoundByLongPress: long-press video clip, long-press overlay chip,
  tap sound, music and second video (and tap again to untick), Compound -> one compound with
  {MAIN 2, OVERLAY 1, SFX 1, MUSIC 1}, same playback, plays; Undo / Redo; hold the compound + tap
  the other overlay -> added (6 clips, not nested); Uncompound -> all back on their tracks;
  long-press + tap + Delete removes two clips at once, Undo brings them back.
  Screenshots reviewed by eye.
Test fixes on the way (not app bugs): sampling helper on a shared time grid; on the slow emulator
playback reached the end before the test pressed Pause, so tests now stop it via the controller.

Not executed / needs a real phone: long-press feel and haptics on the S25 Ultra, very long music
inside compounds, export of a large multi-track compound.

---
# V0.14 validation (2026-11-14)

Executed (GitHub Actions, run on the merged code):
- core JVM tests: 58 passed, incl. 11 new compound tests: plays exactly like the clips it was
  made from, clips between the ticked ones are included, trim + split cut through the inner clips,
  uncompound gives the clips back with new ids, nested compounds, compound framing moves / zooms /
  turns everything inside (incl. off-centre child around the compound centre), duplicate main,
  paste at the playhead, library ids inside compounds.
- Android 12 emulator, 11/11 instrumented tests passed (8 from V0.13 + 3 new):
  - CompoundDataTest: a V0.13 (schema 3) database is upgraded to 4 and the old project is intact;
    a nested compound with framing and a library clip inside is saved and read back exactly; the
    library item counts as used; deleting the project removes its clips.
  - CompoundDataTest: export of compound clips with zoom + rotation, split and trimmed: right
    length (13.0 s), sound present, portrait output.
  - CompoundUiTest (through the real UI): Compound -> All -> Compound (4 clips -> 1, same length,
    same pieces play); playback crosses from one inner clip to the next; tick 2nd + 4th -> 3 clips
    packed; Split the compound; Uncompound restores the 4 clips; Copy, Paste at the end; Duplicate;
    close + reopen restores compounds with their clips; ⋮ -> Delete project -> confirm -> gone.
  Screenshots reviewed by eye (pick mode ticks, compound badge, split, paste, delete dialog).
Found and fixed while testing: annotation compile error; cut-off "Uncompound" label.

Not executed / needs a real phone: compound of long real projects (e.g. 9-minute AutoCut project)
for scrolling smoothness, export of a long compound, Samsung S25 Ultra feel.

---
# V0.13 validation (2026-11-13)

Executed (GitHub Actions, final run before merge):
- core JVM tests: all passed (47), incl. soft word ending outside the voice band is not cut
  (verified to fail without the fix), strength ordering, snap tests incl. ripple edge.
- Android 12 emulator (API 31, x86_64), 8/8 instrumented tests passed:
  - probe, thumbnails (12 frames ~1.4–2.3 s cold, 8–18 ms from disk cache), thumbnail work kept
    when a tile scrolls away, waveform.
  - AutoCut on a 24 s test clip with 5 speech parts: analysis ~1.1–1.4 s, NORMAL keeps exactly
    the speech ranges (±250 ms); export after AutoCut has the right length (14.16 s, audio present).
  - player: incremental playlist update, one update per drag, scrub of 40 moves lands on the last.
  - UI end-to-end: create project, open, select, scrub (18.4 s), AutoCut review -> Tight -> Apply
    (7 clips), undo/redo, pinch zoom (clip 101 -> 303 px), status message not over the timeline
    and gone on its own, trim end handle (edge follows finger, guide cleared, playhead on new
    edge), play, Add audio opens BG MUSIC, reopen project (edits saved), short clip has two
    separate handles. Screenshots reviewed by eye.
Bugs found by these tests and fixed: snackbar blocked timeline touches; status message never
hid; sticky snap on main-track trim; trim end not always reported; ExoPlayer wrong-thread after
project load; cut-off duration label on narrow clips.

Not executed / needs a real phone: feel of haptics and scrolling at 120 Hz, Samsung S25 Ultra
specifically, long or 4K/HEVC files, real speech AutoCut in the app (the VAD itself was checked
offline on the owner's two uploaded videos), Google Drive import, export of long projects.

---
# V0.12 validation

Run core unit tests and debug APK compilation using GitHub Actions for this version.
Phone testing still required: spread/pinch on ruler, filmstrip, waveform and selected
trim handles; single-finger scroll/trim; lift one finger then both; pinch during playback;
zoom at start/end; long projects and scale bounds. Check time at central playhead stays
fixed and zoom does not change clip timings or add Undo entries.

Historical reports below describe earlier versions, not V0.12 results.

---
# V0.11 validation — 2026-11-13

Performed: reviewed changed source, verified version metadata, XML parse and ZIP integrity;
confirmed the unchanged core module against V0.10. These are not Kotlin compilation tests.

Blocked: Gradle bootstrap attempts to fetch gradle-8.9-bin.zip and fails with
"Network is unreachable". No V0.11 APK or executed unit-test result is available.
No Android device/emulator UI verification has been performed.

Device checklist after building:
1. Open an existing project; verify preview, saved framing and original clips.
2. Scrub/start/pause a 17-minute project and verify fixed playhead/ruler alignment.
3. Add multiple overlay, SFX and music tracks; scroll vertically and check add button.
4. Select, trim, move, split and undo clips; verify handles and playback.
5. Open BG MUSIC with no selection, main selection, overlay and audio selection.
6. Import WAV/MP3, search mixed-case names, clear query and check no-match state.
7. Preview/stop, rename, insert at playhead, remove, restart and reopen music library.
8. Export a short project containing music; check duration, image and audio.
9. Inspect small screens and large font settings; horizontally scroll both toolbars.

---
# Historical report supplied with V0.10 (not re-executed)

# Test report - v0.10 "Nock Nock V0.10" (2026-11-13)

## Executed

**Core module unit tests - 41/41 passed** (desktop JVM 21, kotlinc 2.0.21, JUnit 4.13.2; not on Android)

| Area | Tests |
|---|---|
| Split | two independent clips; 200 random repeated splits keep total duration and exact timeline-to-source mapping; edge splits rejected; split of an already split clip |
| Timeline | insert inside / at start / at end; overlays and sounds never change the main track; move, start/end adjustment, source limit; image overlay extension; overlapping clips get separate rows; exclusive selection |
| AutoCut | speech found over background noise (not digital silence); silence removed while a 300 ms pause and word margins are kept; pieces joined in order with unchanged source mapping (A/V sync by construction); trimmed clip with decoder offset; pure silence, noise-only and no-audio leave the clip unchanged; continuous speech kept whole; empty/invalid keep list rejected; louder noise; 48 kHz stereo downsampling |
| Voice removal (0.2) | centred voice removed while side-panned music stays (residual more than 12 dB below the music); voice alone reduced by more than 15 dB; pure stereo music changes less than 1.5 dB; centred bass kept; mono source reported instead of saved; output has the same length as the input |

Audio in these tests is synthetic (harmonic "voice" plus noise). Real speech recordings have not been tested.

**Static checks**
- Kotlin parser over all 13 Android source files: no syntax errors. Type checking was not possible.
- Media3 calls checked against the 1.5.1 source (sequence builder/addGap, Composition builder, overlay classes, Transformer listener, Presentation).
- Resource and manifest XML are well-formed.

**Build (GitHub Actions, run 43269596434)**
- `./gradlew :core:test` - passed.
- `./gradlew :app:assembleDebug` - passed; debug APK produced.

**Owner's phone (version 0.9, from a screenshot)**
- 9:16 frame visible, selected main clip shows its border in preview and timeline, W x H button and
  format drop-down present, 17-minute project loads. So the app started after both database updates.
  The 0.10 timeline (ruler, waveforms, overlay thumbnails, "+" button) is untested on a device.

**Owner's phone (version 0.8, from a screenshot and report)**
- Sound FX library with 7+ saved sounds and search opens. Reported: sounds and Video FX placed on the
  timeline could not be moved or trimmed - addressed in 0.9 (handles, move buttons, sturdier drag).
  The 0.9 gestures themselves are untested on a device.

**Owner's phone (version 0.5, from a screenshot)**
- Video FX library with search field and 7+ saved clips opens; thumbnails were black because the
  clips start with a black frame - addressed in 0.6. The 0.6 thumbnail and in-box preview are untested
  on a device.

**Owner's phone (version 0.4, from a screenshot)**
- New editor layout, format drop-down set to 9:16, timeline thumbnails and a 17-minute project load.
  The owner found the 9:16 preview unclear (small video in an all-black area) - addressed in 0.5.

**Owner's phone (version 1.0.0, from screenshots)**
- Project created, saved, listed and reopened later; Video FX library holds 8+ imported clips.

The 0.3 layout, undo/redo and delete, and the 0.4 format drop-down and import chooser, have not been
fully run on a device yet. The 0.5 pinch-zoom, new preview surface and overlay tools are untested on a device.

0.7: rotation maths is unit-tested; the two-finger gestures, the rotated export and the database
migration are untested on a device.

0.8: snapping maths (centre, edges, angles, fit/fill, quarter turns) and stretch are unit-tested; the
guide lines, the vibration, the W x H sliders and the second database migration are untested on a device.

## Not executed

Every device check in Step 10 (the APK has not been installed or launched yet):

| # | Step-10 check | Status |
|---|---|---|
| 1 | New Project creation | not run |
| 2 | Multiple video/image imports | not run |
| 3 | Project save and reopen | not run |
| 4 | Timeline playback and scrubbing | not run |
| 5 | Repeated Split operations | logic passed on JVM; not run on device |
| 6 | AutoCut removing non-speaking segments | logic passed on JVM with synthetic audio; not run on device |
| 7 | A/V sync after AutoCut | mapping passed on JVM; playback not run |
| 8 | Video FX import, rename, remove | not run |
| 9 | Sound FX import, rename, remove | not run |
| 10 | Background Music import, rename, remove | not run |
| 11 | Deleting Gallery originals after library import | not run |
| 12 | App restart with saved library files | not run |
| 13 | Overlay movement, resizing, timeline positioning | timeline maths passed on JVM; gestures not run |
| 14 | Multiple overlays and sound effects | not run |
| 15 | Final rendering with all edits | not run |
