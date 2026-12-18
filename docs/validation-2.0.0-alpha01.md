# Astra 2.0.0-alpha01 verification

Package `com.astra.local.a12`, version code 3. The [previous record](docs/validation-1.0.1.md) covers 1.0.1.

## Local build

JDK 17, Gradle 8.9, compile SDK 35, target SDK 34, minimum SDK 26.

```sh
./gradlew --offline --max-workers=2 test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

- Debug and minified release builds succeeded with cached dependencies.
- All 42 distinct unit tests passed. The 33 app tests ran against both debug and release variants and 9 tests ran in the JVM core module. No skipped tests.
- Debug lint reported zero errors and one target SDK warning.
- The signed release passed APK v2 and v3 verification. Its signing certificate matches the previous release. Signing material is external to the repository.
- The packaged manifest requests optional Usage Access, the Shizuku manager permission and an internal receiver permission. It requests no network, microphone or camera permissions.

Signed APK SHA-256

```text
9cfafa30a146b3fb4e1a9a6412cbb496b231177dfe971632b4fdfc08b15268e7
```

## Device coverage

On an Android 12 x86_64 software emulator the signed release installed over 1.0.1, retaining the app UID and first-install timestamp. The dashboard opened in monitor mode. The emulator showed system UI responsiveness issues, so its timing data is unsuitable for performance comparisons.

Physical Realme 7 Pro checks, live Shizuku changes and recovery, vendor battery readings, GPU access and other physical devices remain unverified. Use the [compatibility guide](DEVICE_COMPATIBILITY.md) to interpret unavailable readings.
