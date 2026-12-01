# RoyalConsole Android port (preview)

This is an additive port overlay for RoyalLandMc/RoyalConsole, based on the public main branch at version 0.2.3. Extract the archive in the root of the original repository. It reuses the original renderer and xterm.js, rather than bundling Electron. No extra server or web gateway is needed.

## Build via GitHub Actions

Commit the new `android/` directory, `.github/workflows/android.yml` and this file. Push to main or run Actions > Android APK > Run workflow. Once the job succeeds, download `RoyalConsole-Android` under Artifacts and extract `RoyalConsole-Android-debug.apk`. This is a debug-signed APK, not a Play Store release.

Local alternative: install Node 22, JDK 17, Gradle 8.9, Android SDK 35/build-tools 35.0.0. In repository root run:

```
npm ci --ignore-scripts
node android/prepare.mjs
gradle -p android :app:assembleDebug
```

Output: `android/app/build/outputs/apk/debug/app-debug.apk`.

## Preview scope

- Android 8.0+ (API 26), responsive panels and terminal key bar.
- Direct SSH using JSch, password or key-file authentication; first-use host-key confirmation and stored fingerprint. Host configuration/passwords encrypted with Android Keystore. Private key stays in the user-selected document; the app retains a read URI permission.
- Existing tmux console UI, grouping, broadcast, stats and lifecycle commands; SFTP browse, text edit with YAML validation, rename, delete, document picker upload/download.
- No SSH agent integration, no background monitoring/foreground service, no desktop drag/drop, no iOS target. Crash alerts are in-app only. Android process termination ends connections. Changing the host key requires re-adding the host after verifying the new fingerprint.
- Native dependencies and on-device behavior have not been built/tested in the authoring environment. Test with a non-production SSH host first, especially key authentication, resizing, file transfers and start/stop/restart. Review the security and lifecycle behavior before release. This overlay is not an APK.
