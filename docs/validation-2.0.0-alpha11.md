# Astra 2.0.0-alpha11

Combined Alpha 07 through 11, version code 13, package `com.astra.local.a12`. The previous [Alpha 06 results](docs/validation-2.0.0-alpha06.md) are archived separately.

## Repeatable checks

Use JDK 17, Gradle 8.9 and SDK 35. Run the following from the repository root.

```sh
./gradlew --offline test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Offline builds require the dependencies in the Gradle cache. The app itself needs no network. Signing credentials are deliberately outside this repository. Check the release with apksigner and compare the SHA-256 certificate digest to the previous release before updating.

## Realme 7 Pro acceptance checklist

1. Update in place from Alpha 06. Check old session graphs, command history and system backups. Leave root and OEM unlocking disabled. Connect shell-mode Shizuku only for the features that request it.
2. Run the same scene twice, normal then faster GPU captures. Compare covered seconds and battery temperature. Check both graph layers, missing windows, CSV units, HUD position and touch-through behavior. Lock and unlock, then stop from the notification.
3. Compare the activity review against a known app launch. A missing event or missing game label is inconclusive. Verify Shizuku survives the background session.
4. Complete standby and charging tests. Validate the timing against elapsed time. Older sessions can lack uptime and charge counter fields. Check the UI with Usage Access disabled.
5. Save a permission baseline and toggle one test permission in Android Settings. Compare the resulting changes and erase the baseline. Compare the sensor timeline against Android's privacy dashboard. Missing location history may reflect the ROM.
6. Save shared scan totals, add a disposable partial download and scan again. Confirm the new category and count, then forget the totals. Cancel any deletion prompts.
7. In airplane mode share an HTTPS link ending in .apk to Astra. Verify the host, installer warning, tracking removal and a local blocklist match. A QR reader is optional. Test a device without one. Inspect links without opening them.

## Build results

The offline debug and minified release builds passed. The 52 core tests and 54 app tests passed, with app tests run in both configurations. Debug lint reported zero errors and two warnings for the target SDK and Android package visibility. The signed APK passed alignment and v2/v3 signature verification, with the same signing certificate and permission set as Alpha 06. No network permissions were added.

APK SHA-256 `c79c2d0ab6770fa934bb520496d42121315d36140357a58c9cd113af35d5ecef`.

The API 31 software emulator accepted an in-place upgrade from signed Alpha 06 with unchanged app UID and first-install timestamp. The initial activity wait timed out while Android System UI was unresponsive. ActivityTaskManager subsequently reported Astra displayed after about 15 seconds. This is a compatibility smoke test only. Performance readings and OEM permission behavior still require a physical phone.
