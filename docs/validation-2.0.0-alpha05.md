# Astra 2.0.0-alpha05 checks

Application ID `com.astra.local.a12`, version code 7. See the [Alpha 4 record](docs/validation-2.0.0-alpha04.md).

Use JDK 17, Gradle 8.9 and Android SDK 35. Target 34, minimum 26.

```sh
./gradlew test :app:lintDebug :app:assembleDebug :app:assembleRelease
```

The core suite contains 41 tests. The 43 Android module tests run against both debug and release variants. The new cases cover frequency trace parsing, invalid input, exact command allowlisting, CPU intervals and missing cores, PID and name matching, battery estimate filtering, recording checkpoints and rate suppression.

## Android 12 shell samples

A local development run used Android 12 emulator output with the project parsers. The CPU snapshot contained two cores. An 80-row process report yielded ten Android state matches and the current battery report had 22 positive app UID totals. The five-second Perfetto request produced a parseable trace with no GPU frequency events. These are parser checks on emulator data. They cannot verify shell access or GPU driver events on a Realme phone.

## Physical device checklist

1. Install the signed update over the signed Alpha 4 build. Verify Tools shows Alpha 5 and previously saved battery tests remain available.
2. Keep Shizuku off. Start a session in Perf with notifications enabled. Select an app label, launch the app, return after several samples and stop from the notification. Confirm a local chart and no automatic restart. Repeat with notifications off and verify the recorder stays off.
3. On stock Realme UI 3.0, RMX2170 or RMX2170L1, API 31, confirm firmware in Tools. Check Shizuku is in ADB mode and remains running when switching apps. If shell access is denied, review Disable permission monitoring in Developer options and its security tradeoff. Skip privileged diagnostics if you prefer to keep monitoring enabled.
4. Open Perf → GPU frequency trace. Run the trace twice, once at idle and once while scrolling. Inspect the exit code and messages in Tools. Missing events are a valid result. Never infer utilization from frequency.
5. Run Live CPU for at least two intervals. Confirm the sample stops when switching tabs. Test denial by disconnecting Shizuku. Check battery temperature and thermal status separately.
6. In Apps → Processes & battery, inspect both tabs. Check unclassified and background states separately. Battery estimates cover Android’s charged window. Check optional Android battery settings navigation.
7. Confirm Storage and the original recovery functions still open. Avoid changes to any system setting during diagnostics.
