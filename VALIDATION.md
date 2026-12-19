# Astra 2.0.0-alpha16

Version code 18 · com.astra.local.a12 · API 26 minimum · target 34 · compile 35

The signed package is `Astra-2.0.0-alpha16.apk`. Compare a downloaded file with SHA-256 `3dc69954ddfd25a9adf7bb92e0e44a59f9c59b3b50e3b40cbd686054f6592105`. Keep your current installation and recovery data if Android reports a certificate mismatch.

## Build checks

```sh
./gradlew --offline test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

- Built both variants using a populated dependency cache. The release uses R8. Checked the final APK manifest, permissions, archive integrity, alignment, v2 and v3 signatures, and matching release certificate. Internet remains the only added permission since Alpha 11.
- 73 core tests and 57 app tests passed. The 57 app tests ran for both debug and release. The 130 distinct tests include CPU arithmetic, validated presets, unavailable data, warning thresholds, outlier comparisons and CSV format.
- Android lint found zero errors and two warnings. The app targets API 34 and package visibility can limit the permission inventory. Both are intentional constraints.
- See [Alpha 15 checks](docs/validation-2.0.0-alpha15.md) for the earlier update path and host-side checks of public DNS answers, registration data and feed indexing.

## Android 12 emulator

The Android 12 API 31 emulator accepted the signed update over Alpha 15 and kept the UID and first-install time. The software emulator reported a launcher and System UI stall during cold startup. The initial activity wait timed out. Android then reported Astra displayed and the app responded to input. The emulator uses software graphics and cannot establish Realme speed, battery cost or Adreno behavior.

During Alpha 16 verification, the CPU tab completed five one-worker rounds, the GPU tab returned 124 offscreen draws with GPU-only timing marked unavailable, and the Sessions screen opened separately. A saved health baseline appeared in Timeline, the default schedule was off and the Shield page opened with DNS filtering off. The final signed package was reinstalled successfully and the saved reference was still present. The final UI pass preserved the selected test tab when returning from details and stopped saving incomplete progress as results.

## Realme 7 Pro verification

1. On stock Realme UI 3.0, open the signed APK and choose Update. Confirm prior settings and sessions remain and check the dashboard while offline.
2. Run each CPU worker option, switch tabs during one run and repeat on a cool phone. Try both GPU tests, then verify that Back from GPU frequency trace returns to GPU test. Check missing readings and timed coverage separately.
3. Shizuku is optional. For supported shell actions use the owner profile and shell mode. If the ROM blocks an authorized action, review **Developer options → Disable permission monitoring**. Enabling this switch weakens a system safeguard. Limit its use to when necessary and revert it after testing. Verify Shizuku survives backgrounding and screen lock. Stop it and verify Astra falls back to monitoring. Check recovery before removing the app or clearing data.
4. Save a baseline and compare it after an app switch. Test a scheduled check, cancel it, verify notifications stop and confirm the schedule remains off after restarting the phone. Check Usage Access denial and revocation, app size, Wi-Fi and dual-SIM totals.
5. Use duplicate test files to verify preview and cancellation. Check sensor history against Android’s privacy dashboard. Test offline link review, a harmless public HTTPS host, a QR image and one known APK. Test optional DNS filtering only when free to replace the existing VPN. Check both connectivity and Stop.
6. Compare normal use with and without a session running. Record battery impact and any temperature warning. Follow [the compatibility checklist](DEVICE_COMPATIBILITY.md) for the rest of the device matrix.

Physical-device behavior, full network routing, extended monitoring and independent hosted CI remain separate acceptance checks. Do not infer stable-release readiness from unit tests or emulator results.
