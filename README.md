# Nock Nock (Android video editor) - v0.33 source

Use the resolution control beside Export to pick 720p, 1080p, 2K (1440p) or 4K (2160p). The preset is remembered per project. The exporter checks the output dimensions before saving. Large sizes require a compatible encoder. For 2K and 4K the app prefers H.264 and uses H.265 if only that supports the frame size. Export runs in a foreground service after switching apps. Allow notifications for progress and Cancel. Force-stop, process death and device reboot do not resume the job.


Select an image or video overlay, then Remove BG. Restore BG brings back the original; Undo and Redo work as for other edits. Computed masks stay in private app storage. The first pass processes the whole source for later trims. Video masks are sampled every 80 ms. Fast motion and fine edges may require a green screen for a clean key.

Build dependency: U²-NetP by Qin et al. (https://github.com/xuebinqin/U-2-Net), ONNX model from https://github.com/danielgatis/rembg/releases/tag/v0.0.0. Gradle fetches and checks the model at build time. ONNX Runtime Android performs local inference. No media upload or model download is needed on phone.


Voice: deselect the clip, tap Voice, allow microphone access, then Record. Video plays muted. Stop and Use take to insert at the starting playhead and retain an audio copy in Sound FX.
Crop and Mirror: select a main clip or overlay. Crop changes the visible source rectangle, not the project canvas. Mirror toggles horizontally.
Transition: select a main clip and apply an effect at its following cut (previous cut on the last clip). Preview, adjust duration, or apply to all eligible cuts. Effects animate around a cut without changing audio timing.
Green screen: with a main clip selected, choose the foreground image/video. On an existing overlay choose Green screen directly. Sample a colour from the source, then tune intensity, soft edges and spill. This is chroma key, not person segmentation.


V0.30 continues the V0.28 Favourites line. Text supports Bengali, 18 presets, six textures and independent entrance/exit animations. Zoom opacity follows the same easing as its scale. This branch uses the Favourites database; do not install over the separate split-screen database build.

V0.28 adds stars to Video FX and Trending items, plus a Favourites tab showing both collections. Tap Favourite to star/unstar a clip. The same saved item appears in Favourites without copying its media file; removing its star keeps the original video. Preview, search, sort, insert, rename and delete continue to work. Stars persist after restarting. An additive database upgrade preserves existing projects and libraries.

V0.28 fixes Video FX preview synchronization: only clips at the playhead hold auxiliary players. Overlays pause when the main clock stalls, drift corrections are throttled, and a stalled main preview is retried at its current position (at most twice per Play attempt). Repeated failures pause playback and display a recovery message. Existing projects and imported libraries are preserved.

V0.25 adds a separate Trending tab inside Video FX and saved sorting options: A–Z, Z–A, newest/oldest date added, shortest/longest duration. Tap Copy to Trending on an existing Video FX item, or add videos directly in the Trending tab. Copies have independent storage and preserve existing projects.

Image Search now uses a native three-column image grid and full-image view with visible Download, Share and Save to Overlay Folder actions. Download saves the original bytes to Pictures/NockNock; related images are other results for the same search. Internet and an available search/image source are required.

V0.27 adds a small **Add Folder** button directly below the main import button in Video FX, Trending, Sound FX, BG MUSIC and Overlay Folder. Select a folder in Android's file picker and choose **Use this folder**. Compatible media in that folder and its subfolders are copied into the selected library. Video FX/Trending accept videos; Sound FX/BG MUSIC accept audio; Overlay Folder accepts images and videos. Progress shows completed imports, skipped files and the current filename. Cancellation retains completed imports. A summary reports incompatible/unreadable files and inaccessible folders. Selecting the same folder again creates new copies, like selecting the same files again.

Folder import runs while the editor is open; it is not a background service. Closing the activity or process can interrupt it. Completed copies remain saved. Android controls which folders may be selected. No broad storage permission is requested.

### Use the new tools
- **Overlay Folder → Add Images / Videos:** choose gallery or Files media. Imports are copied into the app; deleting originals leaves these copies intact.
- Tap an image thumbnail to preview, a video thumbnail to play, or **+** to insert at the playhead. Filter All / Images / Videos, search names, rename, or remove items. Saved-project references are protected when a library item is removed.
- **Image Search:** enter a keyword, tap a thumbnail, then select **Download** for the phone gallery or **Save to Overlay Folder** for the app library. Search history stays on the device.
- Image Search needs internet. Search-provider changes or access restrictions may interrupt results, and some source websites refuse downloads. Failed thumbnails offer retry and try the original image as a fallback.
- Copies survive deletion of gallery originals, but uninstalling the app or clearing its app data removes its private files.


Native Android video editor: Kotlin, Jetpack Compose, Media3 (ExoPlayer + Transformer), Room.
V0.22 adds Dynamic captions: Lilita One / bold Bengali fonts, a translucent dark panel, and word-timed yellow highlighting shared by preview and export. V0.21 large-export fixes are retained. See THIRD_PARTY_CAPTIONS.md for font licenses and timing behavior.
Read PROGRESS.md first - it is the current checkpoint. V0.20: Isolate voice (DeepFilterNet3 neural network on the phone, whole main timeline); V0.19: Voice enhance processes each file once like Edits (Processing popup, sparkles, whole-clip noise learning, video keeps playing); V0.18: Voice enhance (Auto / Volume / Enhance / Fade, noise reduction and voice EQ in preview and export); V0.17: smart alignment guides and auto-snapping (video, overlays, texts) in 9:16, 16:9, 1:1 and 4:5; V0.16: Auto Captions. Device tests run in CI (see TEST_REPORT.md).

## Get an APK

**Option A - GitHub (no PC tools needed)**
1. Create a new private repository on github.com.
2. Upload the contents of this folder (keep the `.github` folder).
3. Open the repository's **Actions** tab -> "Build debug APK" -> wait for it to finish.
4. Download the `apks` artifact from the completed Actions run; install `debug/app-debug.apk`. Main-branch builds also publish a Release.
If the run fails, copy the red error lines and send them back for a fix.

**Option B - Android Studio (Windows PC)**
1. Install Android Studio (Ladybug 2024.2 or newer).
2. File -> Open -> select this folder. Let Gradle sync finish.
3. Build -> Build APK(s). The APK appears in `app/build/outputs/apk/debug/`.

**Command line:** `./gradlew :core:test :app:assembleDebug`

## Layout

- `core/` - pure Kotlin: timeline model, Split, AutoCut (voice detection + planning). Has unit tests.
- `app/`  - Android app: `data` (Room, libraries), `media` (import, AutoCut decode, playback, export), `ui`.

Requires Android 10 or newer on the phone.


## Third-party code and models
- whisper.cpp v1.8.7 and ggml (MIT) - app/src/main/cpp/whisper.cpp (LICENSE inside).
- OpenAI Whisper (MIT) - the speech-recognition models.
- mozilla-ai/whisper-large-v3-turbo-bn (Apache-2.0) - the Bangla caption model, converted to ggml.
- DeepFilterNet (libDF, MIT OR Apache-2.0, Hendrik Schröter) - Isolate voice: the Rust library
  in third_party/deepfilternet (licenses inside, changes in NOCKNOCK_CHANGES.md) and the
  DeepFilterNet3 network, app/src/main/assets/df/DeepFilterNet3_onnx.dfn (same license).
  Building it needs Rust + cargo-ndk (third_party/deepfilternet/build-android.sh; CI does it);
  without it the app builds and Isolate voice reports it is not available.
- Google FLEURS (CC-BY-4.0) - Bangla speech used only in the CI tests. Mixed with synthetic traffic and music for the Isolate voice tests.
