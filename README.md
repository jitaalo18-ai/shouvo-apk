# VaultSafe 1.0.1 — Android 11+
A standalone local file vault. It tracks shared-storage files and recursively imports folders, optionally hides them in Android private no-backup storage, and unhides them to the original location. Original files are removed only after verified copies are present. The private snapshot is retained during interrupted operations. SHA-256 verification, collision detection, search, state filters and device-credential unlock are included.

## Install & use
Install the APK, open VaultSafe, grant Android All files access when prompted, then tap Import. Select a file or navigate to a folder and tap Import folder. Hide or unhide from the dashboard.
**Restore hidden files before uninstalling or clearing app data.** Keep a separate offline backup. VaultSafe does not remove cloud copies, external backups or duplicates; Gallery may take time to refresh. No network permission. The private data is isolated by Android and uses device encryption, not separately encrypted by VaultSafe. Android system folders, top-level media directories and other apps' private data are excluded. A screen lock is strongly recommended. This is a debug-signed initial APK, not a Play Store release.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Run `gradle :app:assembleDebug`. CI runs standalone Java engine tests, Android lint, then an API 35 emulator gallery test. Build artifact or release can be downloaded from GitHub Actions. 
