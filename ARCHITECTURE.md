# Architecture proposal
App UI -> domain use cases -> capability-aware providers -> Android public APIs / optional Shizuku / user-granted special access.
Modules expose typed measurements with timestamps, units, provenance, confidence and unsupported reasons. A local persistence layer stores bounded history; analysis is separate from collection. Automation uses allowlisted actions, consent, audit logs and rollback. OEM profiles are versioned and probe-driven. Use least privilege and avoid arbitrary shell execution in automatic rules.
Planned source modules: app, core, device-profiles, performance, battery, privacy, network, storage, security, intelligence, automation, recovery, tests. Actual Gradle structure will be determined after source migration.
