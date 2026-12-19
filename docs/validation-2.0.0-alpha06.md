# Astra 2.0.0-alpha06 checks

Application ID `com.astra.local.a12`, version code 8. See [Alpha 5 checks](docs/validation-2.0.0-alpha05.md).

## Build and tests

Use JDK 17, Gradle 8.9, Android SDK 35 and build tools 34.0.0.

```sh
./gradlew test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

There are 43 core cases and 52 app cases, with the app tests running on debug and release. The new tests cover single-window GPU durations, ftrace loss, missing data, wire-format bounds, corrupt samples, no time attribution across capture gaps, Alpha 5 session migration, thermal comparison calculations and stale monitor readings.

A repeat of the Alpha 5 Android 12 shell fixture checks produced 80 process rows, 10 state matches and 22 app UID energy totals. Its trace contained no GPU events. Timing tests use constructed protocol data. The physical Realme test of the earlier single trace only verified event availability.

## Manual checks

1. Install the signed release over signed Alpha 5 and verify that the package retains its original UID and installation time. Check previous game history, saved tests and backups. Check the signed manifest for both prohibited network permissions.
2. With no Shizuku or overlay access, start a session. Check that the recording notification appears, the other sensors work and Stop & save finishes the service.
3. Allow Display over other apps from Gaming sessions. Enable the floating monitor. Switch to another app that permits floating windows and confirm it appears. Return to Astra and confirm the badge clears. Verify both corner choices in separate runs, verify touches underneath on a non-sensitive test screen, then hide it from the notification. Verify the recording continues. End the session, verify the window disappears and revoke the grant.
4. On stock Realme UI 3.0, Android 12, authorize shell-mode Shizuku, confirm firmware in Tools and check that Shizuku survives switching apps. If access fails, check Developer options → Disable permission monitoring and consider the reduced protection before changing anything.
5. Run a single Perfetto trace. In Gaming sessions select BGMI, enable GPU history, start recording and launch the app. Return after several minutes. Check that the CPU and GPU marks share an elapsed time axis, covered GPU time is bounded by the captures, and the last value is labeled as historical.
6. Repeat while interrupting Shizuku and locking the display. Confirm there is no invented clock, utilization, FPS or time attribution to gaps. Check sampled thermal severity and battery temperature separately. Reconnect in Tools.
7. Record a second session under comparable conditions. Open Compare sessions and verify the pair selection, units and missing values. Test a 10-minute unplugged run for the battery drain rate.
8. Keep diagnostics read-only. Inspect the private command log for the bounded numeric summaries, then clear it separately from game history. Storage scans and original recovery should remain available.
