# Astra 2.0.0-alpha03 checks

Application ID `com.astra.local.a12`, version code 5. See the [Alpha 2 record](docs/validation-2.0.0-alpha02.md).

Use JDK 17, Gradle 8.9 and Android SDK 35. Target 34, minimum 26.

```sh
./gradlew test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

During development, all 39 app tests passed against both variants, plus 29 tests in the core module. New cases cover valid and missing frame counters, busy interval bounds, active clock row parsing, clock permissions, screenshot names, byte thresholds and duplicate accounting. The merged manifest checks enforce offline operation.

## Additional release checks

- Verify the release with Android Build Tools and compare the certificate with Alpha 2. Keep the signing key outside the repository. Debug artifacts use a separate key.
- Check the permission prompt, limited or denied access, preview thumbnails, content matching and cancellation on disposable media. Ensure no item starts selected. Android trash and document deletion have different recovery behavior.
- On stock RMX2170 / F.25, compare the eight-second chart and offscreen test with and without Shizuku. Inspect the source label. System clocks, driver intervals and GL timers are all optional.
- See the [device checklist](DEVICE_COMPATIBILITY.md). Unit tests and CI alone cannot verify a particular Adreno driver, device policy or provider.
