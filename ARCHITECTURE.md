# Astra architecture
App UI -> domain use cases -> capability-aware providers -> Android public APIs / optional Shizuku / user-granted special access.
Modules expose typed measurements with timestamps, units, provenance, confidence and unsupported reasons. A local persistence layer stores bounded history; analysis is separate from collection. Automation uses allowlisted actions, consent, audit logs and rollback. OEM profiles are versioned and probe-driven. Use least privilege and avoid arbitrary shell execution in automatic rules.
The app and core Gradle modules group features by responsibility. The test source sets cover Android-independent logic and app policies.

## Implemented in 2.0 alpha 1

The two build modules separate Android-specific collection from logic that can be tested on the JVM.

- **core** is independent of Android. DeviceProfile evaluates the model, build and API boundaries. FrameRun computes nearest-rank interval statistics. ProcessSample compares process time with elapsed time. ActivityHistory bounds and filters event records.
- **app** owns Compose, Android service calls, usage and permission queries, the temporary GL context and the Shizuku AIDL service. MainViewModel samples hardware only while the activity is started. Sensor read failures do not authorize writes.
- **Recovery** preserves the existing application ID and storage file formats. The command layer checks inputs, logs results, persists original settings and verifies read-backs. Profile failure attempts rollback to the previous batch state.
- **Build checks** check the merged manifest for HTTPS-only policy and unexpected sensitive permissions. CI runs the unit tests, lint and both build variants with read-only repository permissions and no release key.

Future feature modules should retain the standalone path and avoid changing the scope of existing user grants. The roadmap remains separate from shipped capabilities.

## Alpha 6 session telemetry

The activity and foreground service hold independent references to one Shizuku connection and log writer. A periodic trace uses a non-queuing lock and yields to an active foreground command. The shell service accepts only the existing fixed five-second capture configuration. GPU trace decoding stays in the shell process. Only numeric event summaries, at most 48 recent changes per capture per GPU and up to 64 clock-duration buckets per GPU cross the bridge. The session recorder stores GPU 0 and records missing or denied windows separately. Each valid interval is bounded by adjacent timestamps on the same GPU in one trace. The floating display consumes session data and readable CPU frequencies locally. It never launches shell commands itself.

## Alpha 15 security boundary

Shield runs in the same Android application as the existing monitor. The Android-free core handles input validation, DNS wire processing, domain matching and feed indexing. The app owns permission dialogs, package archive inspection, TLS and the virtual interface. No shell IPC is used by Shield.

- LinkCheck and ShieldPolicy apply local rules before the user chooses an online operation. Only public ASCII hostnames are eligible. Exact host suffix checks avoid confusion between unrelated sites. Visible warning text is heuristic. Banking reference strings are limited examples, not an official directory.
- SecurityNetwork uses HTTPS to fixed endpoints with timeouts, response limits and redirects disabled. Website preview first checks for a blocking answer, rejects private/reserved IPv4 results and connects to the validated IP using SNI, endpoint identification and certificate checks. No cookie jar, JavaScript, form submission, page body rendering or automatic redirect.
- ThreatStore checks format, size and count before updating an AtomicFile. The active domain list is not bundled. An optional daily check runs only on entering Shield. Personal rules apply to descendants. Feed entries apply only to an exact hostname.
- ShieldService uses Android VPN consent and a visible special-use foreground service for a resolver preflight followed by user-initiated DNS content filtering. A synthetic IPv4 /32 route covers only the resolver. Android sends other traffic outside this interface. IPv6 is allowed outside the route. The app UID is excluded. The bridge handles unfragmented, one-question UDP DNS and removes additional client metadata. The upstream response must match the ID, name, type and class. Wire, queue and concurrency bounds limit pressure. The Stop action, permission withdrawal and repeated upstream errors close the descriptor. No always-on mode, IP forwarding, TLS interception or broad tunnel.
- ArtifactReview calculates SHA-256 with streaming reads and relies on Android to parse bounded, standalone APKs. It does not load code from the APK. QR images are sampled down before decoding with ZXing. All of this works independently of DNS filtering.

DNS handling follows the [Android VPN guide](https://developer.android.com/develop/connectivity/vpn) and [Cloudflare DNS wire format](https://developers.cloudflare.com/1.1.1.1/encryption/dns-over-https/make-api-requests/). Private DNS, cached results, local names and app-specific protocols can bypass or conflict with this limited filter. Do not use it to enforce mandatory network policy.

## Alpha 16 performance and diagnostics

The Perf selector keeps separate Compose saveable state for CPU test, GPU test and Sessions. CPU work runs on the default coroutine dispatcher. Each one-second round counts completed calculation batches against the monotonic elapsed time, including worker scheduling. Only a five-round run establishes a result for the single vs multi-worker comparison. Pause, cancellation, a heat signal or a delayed sample can interrupt a run. GPU performance uses Android frame metrics, offscreen GL timing and the existing limited Perfetto reader.

AppFootprint reads StorageStatsManager and NetworkStatsManager on the I/O dispatcher. It checks Usage Access before and after the read, narrows data to the selected UID and clears the result when the page stops. No network requests are needed.

HealthJournal stores bounded JSON rows and a separate optional reference in app-private preferences. HealthJob uses an inexact periodic JobScheduler registration with no boot persistence, alarm or Shizuku access. Thresholds are declarative. HealthRules looks at up to 30 earlier checks with the same power and saver flags. The anomaly threshold is the greater of 4.5 median absolute deviations and a minimum difference of 4 °C or 12 percentage points of available RAM. At least eight usable earlier readings are required for the measure in question. Alerts are advisory.
