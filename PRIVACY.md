# Privacy and controls

Astra uses Android’s Internet permission for optional security features. It has no network-state permission. Android grants Internet access to the whole application. The separation of network code from hardware diagnostics is implemented in code, not through separate Android identities. On-device privacy settings, Usage Access and Shizuku are independent controls.

- **Permission audit** reads declared and granted permissions of apps visible to Android’s package manager. Astra never opens the microphone or camera. A grant can be subject to limits such as while-in-use access.
- **Usage Access** is optional. The Activity view reads Android activity events. Game review and Battery trends can also use this access on demand for matching game launches and screen transitions. It retains up to 150 matching transitions in memory and does not add them to command logs or backups. Close the page or revoke access under Android's special app access settings. Gaps in the OS history are possible.
- **Sensors** reads owner-profile camera, location and recording operations only when requested. Results remain in memory during the connection and are cleared at disconnection or process exit. The timeline command log substitutes a record count for the private dump. Per-app checks log their package and operation responses. Clear them in Tools → Command log.
- **Storage cleaner** optionally asks for read access to photos and videos through MediaStore. Android 11–12 use READ_EXTERNAL_STORAGE under scoped storage. Android 13+ uses the images and video permissions, including selected media support from Android 14. Android 8–10 use only document pickers. Decline the request and use the pickers to limit access. Android settings can revoke media access later. The separate **Set up shared scan** option opens Android special access settings. All Files Access grants broad read and write capabilities over shared storage. It is off by default and unnecessary for media or picker scans. Revoke it in Android Settings → Special app access → All files access → Astra. The shared scan queries the Android file index, excludes protected app folders and can include shared chat media. No scan runs on granting permission. File lists, thumbnails and hashes stay in memory. File access never uses Shizuku. A scan never removes files. Media trash requires system confirmation. Picker deletion requires Astra’s review and may be permanent.
- **Gaming sessions** are optional. While recording, a foreground service shows a notification with a Stop action. Android 13+ requests notification permission on first use. Android 14+ declares the special-use foreground service for local device monitoring. Only the ten most recent sessions are kept in private preferences. They include a timestamp, an optional user-chosen package name, battery level and connection, thermal state, battery temperature, RAM, CPU clock ranges and, when selected, numeric GPU changes and time estimates. Clear them in Perf → Sessions. No gameplay, screen, input, audio or location is captured.
- **Floating monitor** is off by default. Display over other apps (SYSTEM_ALERT_WINDOW) allows a small, non-interactive window during a user-started session. It can appear on top of other apps and never receives touches. Hide it from Astra or its notification, or revoke the grant in Android special app access settings. Stopping the session removes the window. The grant remains under Android’s control.
- **GPU history** is optional. On the supported firmware it requests a five-second Perfetto trace about every 15 seconds (as often as six seconds for the first five minutes in faster mode) while the screen is unlocked during a session. It uses the existing authorized Shizuku bridge. Numeric summaries go to the private session history and local command log. Clear these separately in Gaming sessions and Tools.
- **Processes and power** request read-only shell reports on demand. New process and battery reports stay in memory, and the log retains line counts in place of their contents. The older CPU snapshot still logs process names. CPU time counters and numeric GPU trace summaries are logged locally. The fixed Perfetto request runs for five seconds with a memory buffer. Astra discards the binary data without writing a trace file.
- **Performance** keeps the latest two frame tests and a short current trace in memory. The on-demand CPU panel reads per-core frequency files in the foreground for up to one minute. No permanent background monitoring service runs.
- **Storage** includes test endpoints for up to 40 battery sessions, settings preferences, an original-value recovery file and up to 200 shell log entries. Log limits can evict entries sooner. These files are in private app storage. Astra does not add a separate encryption layer. Logs can include process and package names.
- **Exports** occur when you tap a copy button. Check the clipboard contents before sharing. The compatibility summary omits unique device IDs and app names. Raw logs may reveal personal information.
- **Removal** starts with restoring pending changes. Then clear history and logs in Astra or clear app storage. Removing Astra alone does not undo previous system changes.

### Additional local data in Alpha 11

- Saving a permission baseline keeps package names, known sensitive grant categories and available update timestamps. Erase in Permissions. Storage growth saves a date, byte total and count only. Forget totals in shared scan results.
- Battery tests also store available uptime and charge counter endpoints. Clearing test history removes completed endpoints. Session CSV copying uses the Android clipboard.
- The link inspector accepts plain text, never automatically visits shared links and does not write a URL history. Android, the sharing app, the keyboard or clipboard may retain input. The imported domain list is kept in app preferences until replaced or erased. The optional external scanner follows its own privacy policy. Astra passes no link to the scanner.

## Online features in Alpha 15

No sign-in, telemetry or advertising. All online requests reveal your public IP to the destination or its network provider. There is no automatic URL submission, cloud backup, contact import, SMS access or background clipboard reading. A third-party keyboard, file provider, browser or scanner can have its own network access.

| Action | Destination and data |
| --- | --- |
| Paste or share a message, preview UPI, decode a QR image | Local processing. Input may already be visible to the sharing or input app. |
| Check domain online | Cloudflare security DNS over HTTPS receives the hostname as a DNS question. No URL path or query. |
| Review HTTPS and redirect | Same DNS check, then one direct TLS connection and HEAD request to the validated public IPv4 address with the host and simple path. The site can log this visit. Never use a personal or single-use link. |
| Domain registration | Verisign receives the last two labels for supported .com and .net queries over HTTPS. |
| Download list | phish.co.za receives a request for the public active-domain list. No inspected URL is included. After opt-in, opening Shield may refresh the list once per day. |
| Review a download | Astra streams the selected local file to compute SHA-256. A standalone APK may be copied to the private cache and deleted in a finally block. An interrupted process can leave a cache file. Clear cache in Android if needed. |
| External file report | After confirmation, the browser opens VirusTotal with the SHA-256. A digest may identify a specific file. No APK, file bytes or filenames are uploaded by Astra. |
| DNS filter | The local VPN sends an example.com startup check and unblocked supported DNS questions to Cloudflare. Domains can reveal browsing activity. Astra excludes its own traffic to avoid loops. It stores only counters in memory. It creates no DNS history or packet capture files. |
| Network activity | Reads Android device-wide byte counters on the foreground DNS page. No remote speed test. |

The downloaded list stores an update timestamp and sorted 64-bit SHA-256 prefixes of domain names in an app-private index. Prefix collisions and erroneous reports are possible. Personal rules are stored as readable names. Remove both lists separately in Shield → Lists. Stop the filter before switching to another VPN. Local diagnostics work if all online features are left unused. To keep the previous manifest without Internet permission, remain on Alpha 11.

### Sources and notices

- [Cloudflare malware filtering](https://developers.cloudflare.com/1.1.1.1/setup/) and [resolver privacy](https://developers.cloudflare.com/1.1.1.1/privacy/public-dns-resolver/)
- [Phishing.Database](https://github.com/Phishing-Database/Phishing.Database) and [MIT notice](app/src/main/assets/licenses/Phishing.Database-LICENSE.txt)
- [Verisign RDAP](https://www.verisign.com/news-insights/registration-data-access-protocol/help/) and [VirusTotal](https://www.virustotal.com/)
- [ZXing Core](https://github.com/zxing/zxing) 3.5.4, [Apache 2.0](app/src/main/assets/licenses/Apache-2.0.txt) and [NOTICE](app/src/main/assets/licenses/ZXing-NOTICE.txt)

The signing key is outside the project. No private hardware reports, lists, test feeds or APKs are shipped in source control.

## Alpha 16 local checks

The optional health journal stores timestamps, battery percentage, power state, temperature, thermal status, available RAM and storage percentages, and Battery Saver state. It keeps up to 192 records, one optional reference and the selected thresholds and schedule. No recordings are scheduled on first use. Warnings can appear on the lock screen according to the phone’s notification settings. Clear the journal in Device health → Timeline. Copying a CSV puts these readings on the Android clipboard. Only numeric limits are present in a rule preset. Sensor names and recent Astra exit reasons are read locally.

App storage and network totals require Usage Access and are read on demand from Android. UID reports may combine apps or SIMs. The report is cleared when the page stops. The benchmark runs in Astra itself. Health readings, benchmark results and usage reports are never submitted to Shield services.
