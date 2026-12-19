# Changes

## 2.0.0-alpha16

Version code 18. The update retains the Alpha 15 permissions and signing identity.

- Split Performance into CPU test, GPU test and Sessions. Added a cancellable five-round CPU benchmark with single-worker and multi-worker throughput.
- Added current storage and Wi-Fi/mobile byte reports for a selected visible app with Usage Access.
- Added Device health with a reference reading, a 192-check timeline, recent pattern warnings, local CSV copying, sensor inventory and Astra process exit history.
- Added opt-in Android scheduled checks, local warning notifications, validated threshold presets and a combined control to pause Astra background work.

## 2.0.0-alpha15

One in-place update from Alpha 11, version code 17. Adds Android Internet permission. All outbound checks are optional.

- Alpha 12 adds a layered dark theme, central Shield tab, online hostname checks, explicit HTTPS previews and .com/.net registry dates.
- Alpha 13 adds local QR image decoding, scam-message hints, payment review, active phishing list downloads and personal domain rules.
- Alpha 14 adds a local download inspector, hash comparison, APK permission and signer views, and an optional external hash report.
- Alpha 15 adds an opt-in DNS-only VPN, session counters and aggregate device network graphs. App diagnostics and Realme controls remain available offline.

## 2.0.0-alpha11

One signed update combines the following changes over Alpha 06.

- Alpha 07 adds optional faster GPU captures, independent CPU and GPU chart views, timed coverage, a capture timeline, session CSV copying, foreground game review and HUD settings.
- Alpha 08 records charge counter and uptime endpoints in new battery tests. Trends include counter consistency, standby suspend and screen event estimates.
- Alpha 09 extends the 24-hour timeline to fine and coarse location operations. Compare visible app updates and permission changes against an optional local baseline.
- Alpha 10 adds old downloads, incomplete download candidates and comparison against saved shared scan totals.
- Alpha 11 checks pasted or shared web addresses offline, flags common warning signs, matches a local domain list and offers a cleaned copy. Optional QR input uses an external scanner.

## 2.0.0-alpha06

- Added optional repeated GPU 0 tracing while a game session is active. Single traces and saved sessions estimate time between observed changes.
- Added a combined CPU and GPU chart, thermal review and side-by-side comparison of any two saved runs.
- Added a touch-through floating monitor with a separate Android permission and a notification action to hide it.
- Retained Alpha 5 recordings, app ID, offline checks, recovery and shell allowlist.

## 2.0.0-alpha05

- Added a five-second Perfetto GPU frequency probe and a bounded decoder for reported changes.
- Added CPU interval sampling, thermal and RAM graphs, process-state filters and charged-window Android battery estimates.
- Added optional gaming sessions with a persistent Stop action and local history. This introduces notification and foreground service permissions.
- Preserved the package ID, recovery data, storage scanner and Realme-only shell controls.

## 2.0.0-alpha04

- Added an optional Android 11+ shared scan for indexed files, including shared chat media. Media access and document pickers remain separate options.
- Added category filters, size thresholds, folder totals, search by path, scan exclusions and in-memory continuation for SHA-256 comparisons.
- Added an on-demand CPU frequency chart with a one-minute limit. GPU clock and utilization availability still depend on firmware.
- Updated compatibility and sensor report version labels.

## 2.0.0-alpha03

- Reworked the dashboard, navigation and color system. Battery details open from the dashboard and top bar.
- Added a dedicated Storage tab with optional MediaStore scanning, image previews, screenshot detection, large file review, automatic duplicate matching and Android trash confirmation.
- Added an eight-second frame chart with Android GPU timings, explicit fallback labels, shader timer queries on supported drivers and two more read-only KGSL checks.
- Preserved the offline manifest checks, camera and microphone history and the Realme-only Shizuku gate.

## 2.0.0-alpha02

- Added a 24-hour microphone and camera timeline with separate access and rejection records, plus an Android privacy shortcut and per-app Shizuku checks.
- Retained partially readable apps in the permission audit and separated requests from grants.
- Added local storage review, capped SHA-256 duplicate checks and confirmed file deletion.
- Added OpenGL driver and shader details, advertised Vulkan version and a short offscreen test with thermal checks.
- Retained hardware permission boundaries and added progress feedback for unavailable current readings.

## 2.0.0-alpha01

- Added a Kotlin core module with device rules, permission filtering, bounded activity records and frame statistics.
- Broadened standalone installation to Android 8+. Kept privileged operations gated to the Realme 7 Pro on Android 12.
- Added Perf with renderer, CPU sampling, display timing and a local comparison of two runs.
- Added a permission audit and optional 24-hour event history under Apps.
- Moved display profiles to Tools and kept the shortcut on supported devices. Added copyable capability summaries.
- Preserved package ID, original-value backups and existing test history. Added charge-counter changes to sensor diagnostics.
- Added GitHub build checks and automatic SDK setup.

## 1.0.1

- Introduced sensor diagnostics and charge-counter fallback readings. See [the original verification record](docs/validation-1.0.1.md).
