# Astra 1.0.1 verification

This update targets the two reports from the Realme 7 Pro, a zero or frozen net current and an unavailable GPU clock. It does not require root, an unlocked bootloader, a PC or permission changes for the battery tests.

## Build and test record

- JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and Android platform 35. Dependencies were cached for offline builds.
- Both the debug APK and minified release built successfully. Android lint reported 0 errors and 8 warnings about the chosen target SDK and library versions.
- 32 local JVM tests passed with no failures or skips. Of these, 13 exercise the new sensors. Covered cases include zero and frozen readings, a value smaller than 1 mA, a fallback gauge average, time-based estimates, flat or inconsistent counters, charging transitions, denied and missing files, obtaining a second GPU reading and a lost connection. The remaining 19 include settings, command restrictions, rollback, recovery, battery sessions, Game Mode and ART responses.
- The packaged release has Android v3 signing and passed alignment and ZIP checks. The package and certificate match the supplied 1.0.0 APK. Version code increased from 1 to 2. The package includes arm64-v8a support.
- The release manifest requests only the Shizuku API permission and the app-private AndroidX receiver permission. The exported Shizuku provider is protected by a system permission. No internet or network-state permission is present.
- I installed an earlier 1.0.0 debug build on an Android 12 API 31 x86-64 software emulator. The first launch exceeded the launch command's wait period, then the dashboard rendered. I opened Home, Battery, Profiles, Apps and Tools in monitor mode. The 1.0.1 sensor changes have JVM tests and build checks only. The signed update, the physical Realme device and the live Shizuku service still need on-device testing. No performance or battery-life gain has been established.

| Item | Value |
| --- | --- |
| Application ID | `com.astra.local.a12` |
| Release APK SHA-256 | `c3e248fecc76823290e3d76cfa856edcd06b0de0cb5813108f259ee945dc53a3` |
| Signing certificate SHA-256 | `9e1a9f38bb7129141e8f0db12da3d81d0abf9973ec998da8b599134ea52289ea` |

## Rebuild from the extracted Astra directory

```sh
./gradlew testDebugUnitTest lintDebug
./gradlew assembleDebug
```

## Realme 7 Pro and Realme UI 3.0 checklist

- [ ] Check About device for a Realme 7 Pro running Android 12, API 31. The original report was RMX2170_11_F.25. Keep your bootloader locked.
- [ ] Install this build over the supplied Astra 1.0.0 and verify Tools shows v1.0.1. Check that any existing tests and saved settings are still present.
- [ ] Unplug the charger. In Battery → Sensor diagnostics, keep Astra visible for 60–90 seconds. Look for a current source or a reason that no reliable value is available. Compare a second reading with the charger connected after the counter window resets.
- [ ] If using the optional controls, start Shizuku with Wireless debugging. Confirm stock Realme UI 3.0 in Tools, tap Connect or refresh, and grant Astra access. Verify Shizuku stays connected after returning from another app and after a screen lock. If it stops, check Realme's background restrictions on Shizuku and reconnect.
- [ ] Open Tools → Sensor diagnostics and refresh. Inspect each result. Clock access can remain blocked. A successful setting read does not establish GPU access. Use Copy sensor report if further troubleshooting is needed.
- [ ] If Realme denies a supported settings write, review Developer options → Disable permission monitoring. Enabling it relaxes an OEM restriction. Leave it off for monitoring and GPU testing. If you choose to enable it temporarily for a write, restore the original switch afterwards. It cannot be relied on to grant access to kernel files.
- [ ] Record the existing display settings before an optional profile test. Review the proposed changes, apply once, inspect the log and use Restore original defaults. Check an originally absent key is absent again. Confirm Shizuku remains available after returning to Astra.
- [ ] If testing a game, compare the before/after overlay and mode command results separately. Reopen the game before judging rendering changes. Restore the overlay afterwards. Stop if Realme rejects compilation.
- [ ] Copy recovery commands and restore pending changes before clearing app data, changing signing identity or uninstalling. A force-stopped app needs a manual launch to resume.
