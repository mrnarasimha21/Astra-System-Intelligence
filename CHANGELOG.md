# Changes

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
