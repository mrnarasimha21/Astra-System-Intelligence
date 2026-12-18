# Astra 2.0.0-alpha04 checks

Application ID `com.astra.local.a12`, version code 6. See the [Alpha 3 record](docs/validation-2.0.0-alpha03.md).

Use JDK 17, Gradle 8.9 and Android SDK 35. Target 34, minimum 26.

```sh
./gradlew test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

During development, all 39 app tests passed against both variants, plus 35 tests in the core module. New coverage includes category boundaries, chat folders, protected paths, byte totals, pausing a hash, continuing after a byte limit and frequency bounds. The merged manifest checks enforce offline operation. A separate simulated provider exercise covered a denied grant, indexed documents, stale file rejection and single-copy protection.

## Alpha 4 device checklist

1. Update from the signed Alpha 3 APK without uninstalling. Verify the old settings and backup remain available.
2. Leave All Files Access off. Try the picker and media-only scan separately. Decline the special access request once.
3. Enable shared access if desired and scan a disposable set with a PDF, ZIP and two matching screenshots. Review the folder chart, exclusions and file thresholds. Stop a long duplicate check and continue it on the same screen.
4. Check that selecting every copy blocks review. Inspect and cancel Android’s trash prompt. Revoke All Files Access in Settings and confirm that shared scanning is disabled.
5. Run the CPU clock sample with Shizuku disconnected. Confirm that restricted readings show no invented values and that the sample stops in the background.

## Additional release checks

- Verify the release with Android Build Tools and compare the certificate with Alpha 3. Keep the signing key outside the repository. Debug artifacts use a separate key.
- Check the permission prompt, limited or denied access, preview thumbnails, content matching and cancellation on disposable media. Ensure no item starts selected. Android trash and document deletion have different recovery behavior.
- On stock RMX2170 / F.25, compare the eight-second chart and offscreen test with and without Shizuku. Inspect the source label. System clocks, driver intervals and GL timers are all optional.
- See the [device checklist](DEVICE_COMPATIBILITY.md). Unit tests and CI alone cannot verify a particular Adreno driver, device policy or provider.
