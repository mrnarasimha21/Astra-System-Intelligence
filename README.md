# Astra System Intelligence

**2.0.0-alpha16** · Android 8+ · Kotlin · Material 3 · local diagnostics and optional online security

Inspect a link, QR image or APK, or enable DNS filtering. Review local storage, investigate battery drain, check recent sensor activity and compare graphics timings. Astra works without root or Developer options. Optional system changes remain limited to the original Realme 7 Pro Android 12 profile.

| Question | Where to look |
| --- | --- |
| How can I compare processor performance? | Perf → CPU test → Run CPU test. Repeat with multiple workers when available. |
| How can I test graphics? | Perf → GPU test. Measure frame times or run the offscreen shader test. |
| Is the phone running warmer than usual? | Home → Device health. Save a baseline, compare readings and optionally schedule checks. |
| How much data has one app used? | Apps → select an app → Storage & network. Grant Usage Access if needed. |
| Is a shared link suspicious? | Shield → Links. Check a pasted message, QR image or shared link locally, then choose whether to contact a service. |
| Did a downloaded file change? | Shield → Files. Compare its SHA-256, inspect a standalone APK and optionally open a hash report. |
| Can I filter DNS requests? | Shield → DNS. Review the VPN consent and limitations. Domain lists are managed in Shield → Lists. |
| How do I find Tools? | Tap the top-right status button or Home → Tools & recovery. |
| What changed during play? | Perf → Sessions records battery, heat, RAM, CPU clocks and optional GPU history. Compare two saved runs or turn on a small floating monitor. |
| Can the kernel report GPU clock changes? | Perf → GPU test → GPU frequency trace shows changes and estimated time between events. Repeated five-second captures are opt-in on supported Realme builds. |
| Which processes used CPU or battery? | Apps → Processes & battery separates short CPU samples and resident memory from Android’s longer-term UID energy estimates. |
| How hot is the device getting? | Perf → CPU test → Live CPU & thermal history shows battery temperature, Android thermal status and free RAM. |
| Is my battery reading plausible? | Tap the Home battery panel → Sensor diagnostics shows raw values, the charge change and the chosen current source. |
| When was the microphone, location or camera used? | Apps → Privacy & activity → Sensors → Read sensor history. Requires supported Shizuku access. The Android privacy shortcut also works independently. |
| Where can I remove large files or duplicate copies? | Files → Scan photos & videos or Set up shared scan. For selected documents use Scan folder or Pick files. Review every selection. |
| Does an app have microphone permission? | Apps → Privacy & activity → Permissions → Mic lists visible apps with a grant. Actual access history depends on Android privacy settings. |
| What opened recently? | Apps → Privacy & activity → Activity shows reported activity and foreground service events with optional Usage Access. |
| Can I check performance when GPU clocks are restricted? | Perf → GPU test → Measure frame times shows Astra’s frame timings, including GPU duration when Android supplies it. Run the independent shader test for draw latency. |
| What can my device do? | Tools → Device capabilities checks platform support and the current access state. |
| How do I undo changes? | Tools → Restore original defaults. Keep the app installed until recovery is complete. |

See [the user guide](USER_GUIDE.md), [compatibility](DEVICE_COMPATIBILITY.md) and [privacy](PRIVACY.md) before granting access. Alpha 16 retains Internet permission introduced in Alpha 15. The online actions are opt-in. Diagnostics and backup snapshots stay private. No ads or analytics. No app is stopped automatically.

## Build

Use JDK 17, Android SDK Platform 35, Build Tools 34.0.0 and the checked-in Gradle wrapper. Set ANDROID_HOME or configure local.properties. First dependency resolution needs a connection. After dependencies are cached, add `--offline` for an offline build.

```sh
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
./gradlew assembleDebug
```

The debug APK is under `app/build/outputs/apk/debug/`. GitHub Actions uses a temporary debug key. A CI debug APK cannot update a signed release. The release task builds an unsigned APK. Keep the release key outside the project. Existing users should update only with the same release certificate and a higher version code.

## Project

- [Architecture](ARCHITECTURE.md) and [contribution guide](CONTRIBUTING.md)
- [Master specification](MASTER_SPECIFICATION.md) and [roadmap](ROADMAP.md) distinguish proposed work from delivered functionality.
- [Test record](VALIDATION.md), [changes](CHANGELOG.md) and [security policy](SECURITY.md)
- [Apache 2.0 license](LICENSE). Review third-party licenses before public redistribution.
