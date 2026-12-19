# Roadmap
- [x] Initialize private repository and project charter.
- [x] Import and audit 1.0.1 with the existing application ID and signer.
- [x] Add CI, a device profile and an Android-independent core.
- [x] Ship initial diagnostic screens for frame pacing, permissions and usage events.
- [x] Alpha 2 — Sensor access history, offscreen graphics and user-selected file cleanup.
- [x] Alpha 3 — Dedicated storage review, automatic media matching and GPU timing diagnostics.
- [x] Alpha 4 — Indexed shared storage, folder totals, resumable duplicate checks and optional CPU frequency readings.
- [x] Alpha 5 — Performance traces, live CPU, process and battery reports and session monitoring.
- [x] Alpha 6 — Repeated GPU captures, clock distribution, session comparisons, thermal review and optional floating display.
- [x] Alpha 07–11 — Combined update for GPU coverage, battery trends, privacy comparisons, storage growth and offline link review.
- [x] Alpha 12–15 — Shield, optional Internet access, HTTPS checks, QR and UPI preview, APK review, DNS content filtering and network activity.
- [x] Alpha 16 — Dedicated CPU test, GPU test and Sessions tabs, a five-round CPU benchmark, per-app storage and traffic reports, health history, scheduled checks and recovery.

## Delivery by milestone

Each row links a roadmap goal to the working alpha features and the remaining acceptance work. A version number in this table describes a goal. The installation package is **2.0.0-alpha16**. See [the test record](VALIDATION.md).

| Goal | Available in this build | Remaining work before a stable release |
| --- | --- | --- |
| 2.0 · Compatibility | API 26+ monitor, Realme-only control gate, feature report and same-signer update path | Repeat permission, migration and rollback checks on stock Realme hardware and other OEMs |
| 2.1 · Performance | Distinct CPU and GPU tests, thermal trends, battery tests, per-process samples and session comparisons | Measure sampling overhead and test sustained loads, clock-event coverage and unsupported drivers |
| 2.2 · Privacy and security | Sensor history, permission comparison, QR and link checks, APK review, optional DNS filtering and UID data totals | Validate routing, VPN conflicts, dual SIM reporting and background stability on physical devices |
| 2.3 · Storage and apps | Large files, screenshots, exact copies, growth, folder review, app sizes, cache totals and protected actions | Verify partial media grants and recovery across OEM document providers |
| 2.4 · Diagnostics | Bounded health timeline, baseline comparisons, recent outliers, CSV, exit history and command logs | Measure the usefulness of warnings over longer runs |
| 2.5 · Automation and recovery | Scheduled checks, optional notifications, threshold presets, stop controls, confirmed profiles and original-setting recovery | Verify delayed jobs, low-space handling and interrupted restore on hardware |
| 3.0 · Integration | Integrated Android Studio build, tests, CI workflow, installation guide and privacy notes | Repeat the workflow in hosted CI, finish hardware and distribution review and publish a stable release |
| 4.0 · Extensions | Shareable, range-checked rule presets and capability-based diagnostics | Further OEM validation, community extension design and localization |

## Scope limits

The [master specification](MASTER_SPECIFICATION.md) also lists longer-term proposals. A DNS filter covers supported resolver requests. Full per-app packet filtering, device-owner automation, executable community plugins and general hardware-aging diagnosis are outside this build. No update grants root, changes thermal limits or converts clock events to a GPU load percentage. Keep signing keys outside Git.
