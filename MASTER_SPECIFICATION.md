# Master specification
## Scope
Kotlin Android app, proposed min SDK 26, Compose UI, offline-first. Realme 7 Pro / Snapdragon 720G / Adreno 618 / Android 12 first; adaptive support for other OEMs and SoCs. No APK size cap. No root, unlock or reset. Optional Shizuku, special permissions and user-approved device policy features; no promise of persistent shell access after reboot.
## Module backlog

Alpha 16 includes separate CPU and GPU tests, statistical warnings, opt-in scheduled checks, app byte totals, DNS filtering and download review. See ROADMAP.md for the implementation and verification status. Full per-app firewalling, automated device policy and causal diagnosis remain future work.
1. Overview, capability scanner, device identification, OEM profiles.
2. CPU, GPU, RAM, swap, storage, thermal, sensors, radio, hardware aging.
3. Battery health, current validation, charge counter, charging, standby, deep sleep and wake-lock diagnostics.
4. Process explorer, app usage, services, launch timing, frame timing, benchmarks, performance regression.
5. Privacy dashboard, microphone/camera/location access where exposed, permissions audit, app update watchdog.
6. Local VPN firewall, DNS, traffic accounting, connection analysis; disclose VPN conflicts.
7. Shared storage cleaner, duplicate hashes, residual files, storage growth, preview and recoverable deletion.
8. APK inspector, signatures, file integrity, security checks, quarantine, debloat/freezer with protected packages.
9. Black box timeline, logs, crash diagnostics, notifications with opt-in, configuration snapshots.
10. Local statistical baseline/digital twin, anomaly detection, evidence-based root-cause analysis, natural language diagnostic interface.
11. Automation rules, scheduler, adaptive profiles, watchdog, rollback, emergency safe mode.
12. Diagnostic exports, compatibility reports, extensions, localization, settings, recovery, terminal.
## Safety and evidence
Each feature declares capability, permission, data source, confidence, sampling cost and supported OS/OEM. Distinguish measured, estimated and unavailable values. Never fabricate readings or bypass thermal/security restrictions. Destructive actions require preview and consent; protect essential apps. No hidden recording or network interception beyond authorized scope. Minimize retention and redact exports. No mandatory cloud or ads.
## Known Realme limitations
Previous testing reported GPU sysfs and battery current sysfs denied to shell; battery current API inconsistent. Use validated alternative estimates and explicitly report unavailable data. Revalidate on hardware.
## Acceptance
Unit tests, emulator tests, physical device reports, regression and overhead measurements, rollback tests, reproducible builds, dependency/license review. Feature count is a backlog, not a completion claim.
