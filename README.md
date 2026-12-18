# Astra System Intelligence

**2.0.0-alpha01** · Android 8+ · Kotlin · Material 3 · offline

Investigate a battery drain, inspect app permissions, or compare how smoothly Astra draws on your phone. Astra works without root or Developer options. Optional system changes remain limited to the original Realme 7 Pro Android 12 profile.

| Question | Where to look |
| --- | --- |
| Is my battery reading plausible? | Battery → Sensor diagnostics shows raw values, the charge change and the chosen current source. |
| Does an app have microphone permission? | Apps → Privacy & activity → Mic lists visible launcher apps with a grant. Actual access history depends on Android privacy settings. |
| What opened recently? | Apps → Privacy & activity → Last 24 hours shows reported activity and foreground service events with optional Usage Access. |
| Can I check performance when GPU clocks are restricted? | Perf shows the renderer, memory pressure, Astra CPU use and an eight-second frame timing test. |
| What can my device do? | Tools → Device capabilities checks platform support and the current access state. |
| How do I undo changes? | Tools → Restore original defaults. Keep the app installed until recovery is complete. |

See [the user guide](USER_GUIDE.md), [compatibility](DEVICE_COMPATIBILITY.md) and [privacy](PRIVACY.md) before granting access. The app has no network permissions, cloud service or advertising. No app is stopped automatically.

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
