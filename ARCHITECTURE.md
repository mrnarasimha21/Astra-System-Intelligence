# Astra architecture
App UI -> domain use cases -> capability-aware providers -> Android public APIs / optional Shizuku / user-granted special access.
Modules expose typed measurements with timestamps, units, provenance, confidence and unsupported reasons. A local persistence layer stores bounded history; analysis is separate from collection. Automation uses allowlisted actions, consent, audit logs and rollback. OEM profiles are versioned and probe-driven. Use least privilege and avoid arbitrary shell execution in automatic rules.
Planned source modules: app, core, device-profiles, performance, battery, privacy, network, storage, security, intelligence, automation, recovery, tests. Actual Gradle structure will be determined after source migration.

## Implemented in 2.0 alpha 1

The two build modules separate Android-specific collection from logic that can be tested on the JVM.

- **core** is independent of Android. DeviceProfile evaluates the model, build and API boundaries. FrameRun computes nearest-rank interval statistics. ProcessSample compares process time with elapsed time. ActivityHistory bounds and filters event records.
- **app** owns Compose, Android service calls, usage and permission queries, the temporary GL context and the Shizuku AIDL service. MainViewModel samples hardware only while the activity is started. Sensor read failures do not authorize writes.
- **Recovery** preserves the existing application ID and storage file formats. The command layer checks inputs, logs results, persists original settings and verifies read-backs. Profile failure attempts rollback to the previous batch state.
- **Build checks** reject network permissions in merged manifests. CI runs the unit tests, lint and both build variants with read-only repository permissions and no release key.

Future feature modules should retain the standalone path and avoid changing the scope of existing user grants. The roadmap remains separate from shipped capabilities.
