# Astra 2.0.0-alpha02 verification

Application ID `com.astra.local.a12`, version code 4. See the [previous checks](docs/validation-2.0.0-alpha01.md).

## Local verification

JDK 17, Gradle 8.9, SDK 35, target 34, minimum 26.

```sh
./gradlew --offline --max-workers=2 test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

- Debug and minified release builds passed. All 57 distinct tests passed. The 36 app tests ran against both variants, and the core module ran 21 tests.
- Lint reported zero errors and two warnings. The target remains 34. Android filters package visibility and the audit identifies its scope as visible apps only.
- The signed package passed v2/v3 signature and archive verification. Its signing certificate matches Alpha 1. It requests no network, microphone, camera or broad storage permissions.
- The tests cover Android 12 timestamp formats, user and date boundaries, permission conflicts, restricted GPU reads, charge-counter fallback, allowed commands, file scope, metadata changes, duplicate groups and comparison budgets.

Signed release SHA-256

```text
387752f57b79e44e0b951db3671ecb1f601258bb3a8931bfc5f3e50f522ebcfe
```

## Device test limits

An Android 12 software emulator exposed the AppOps dump arguments and record layout. The emulator's Android services restarted during testing. Hardware sensor access, Realme's event retention, Shizuku results and document-provider deletion behavior require physical testing. Use disposable files for the [device checklist](DEVICE_COMPATIBILITY.md).
