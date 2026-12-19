# Device compatibility

| Profile | Standalone | Optional system controls |
| --- | --- | --- |
| Realme 7 Pro, Android 12 API 31, stock owner profile | Dashboard, Perf, Battery, Apps and Tools | Explicit Realme UI 3.0 confirmation and an authorized shell-mode Shizuku connection |
| Realme 7 Pro on another Android release | Available starting with Android 8 | Locked |
| Other Android 8+ phones | Capability-based diagnostics | Locked |

These are intended support boundaries. The minimum SDK is 26. Android 8–9 do not expose the thermal status API used here. Headroom requires Android 11 and supporting hardware. Activity history varies by Android version and OEM. Foreground service transitions require Android 10 or later. Launcher visibility does not include every installed package.

## Realme 7 Pro

The validated project lineage targets RMX2170 and RMX2170L1. The chipset target is Snapdragon 720G with Adreno 618 and a 60 Hz panel. Renderer and refresh labels come from the device. F.25 is a diagnostic match, not a cryptographic integrity check.

F.25 reports include unreadable GPU clock files and inconsistent battery current. Denied sensors remain explicitly unavailable. No conversion factor, forced sign reversal or dual-cell multiplier is assumed. Frame intervals in Astra do not establish GPU load or game FPS.

An Alpha 5 test on a Realme 7 Pro recorded five GPU 0 events between 267 and 430 MHz via Perfetto despite direct clock reads being denied. This is one observation. It does not set a maximum, guarantee another recording or confirm the newer session monitor on every build.

## Test checklist

1. Open Astra without Shizuku. Verify Battery and Perf, then inspect Tools → Device capabilities.
2. Record a voice note and take a photo, then refresh Apps → Privacy & activity → Sensors with Shizuku. Check the system dashboard for comparison. Test Activity before and after granting Usage Access. Revoke it and confirm the activity page stops presenting its history. Compare microphone grants with Android app info.
3. Compare frame timing runs with the same refresh mode and temperature. Switch away during the test and check that it stops.
4. Where authorized, check local recovery, command rejection and Shizuku survival across screen lock. Disconnect the service and confirm monitoring still works.
5. In Files, scan test screenshots and large videos. Check partial access, cancellation and trash confirmation. Then test a disposable folder with two identical copies and an unrelated file. Check duplicates, cancel one deletion, then delete one test copy and verify both other files remain.
6. Compare Perf → GPU test → Measure frame times with and without Shizuku. Check for explicit GPU or full-frame labeling. Confirm no clock or utilization is invented on a restricted driver.
7. Record API level, model, feature and expected/observed behavior. Never attach an unreviewed command log.
