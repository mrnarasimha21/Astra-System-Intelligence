# Astra System Intelligence

**Astra 2.0 alpha 16** is a local battery monitor and a set of optional Android 12 controls for the Realme 7 Pro. The launcher name is **Astra**. This is an independent application derived from the provided LocalPerf-A12 source. Its application ID is `com.astra.local.a12`.

## Updating from Astra 1.0.x or an earlier signed 2.0 alpha

Tap **Astra-2.0.0-alpha16.apk** on the phone and choose **Update**. This package uses the same signer as the previous signed Alpha 11 and Alpha 15 builds. A development build can use a different key. Astra retains its existing app storage on an in-place update. If Android reports an incompatible signature, keep the current install and use its restore function before considering any other installation. Never remove a version that holds the only backup of a change you still need to reverse.


## Alpha 16 · Performance tabs

1. Open **Perf → CPU test**. Let the phone cool and tap **Run CPU test**. Each pass runs five one-second calculation rounds. On a multicore phone, repeat with the higher worker count. Compare medians in millions of steps per second and the throughput ratio on the same phone. Repeating a run can change results as Android optimizes code and the device warms up. Stop the test or leave the page to cancel. For actual frequency readings use **Sample CPU clocks**.
2. Open **Perf → GPU test**. Use **Measure frame times** for the Astra window and **Run graphics test** for offscreen drawing. A **GPU frequency trace** on the supported Realme can show clock changes even when a direct sensor is unavailable. Gaps are unmeasured time. None of these tests provides the percentage of GPU time used by another app.
3. Use **Perf → Sessions** to record during play. For a useful comparison, choose the same scene, brightness and graphics settings and start at a similar temperature. A launch-only recording cannot stand in for sustained play.

## Device health

Open **Home → Device health** or **Tools → Device health**.

- **Today** shows current conditions and warnings. Use **Save check** to store a reading or **Use as baseline** to keep a reference. Astra looks for unusual temperature and memory after at least eight earlier readings with matching power and Battery Saver states. Other workloads can affect the comparison.
- **Timeline** keeps the latest 192 checks in observation order. **Copy checks as CSV** includes timestamps in Unix milliseconds. Blank fields mean the value was unavailable. **Clear history & stop checks** also clears the baseline and rules after confirmation.
- **Rules** lets you set thresholds for heat, battery, RAM and storage. Choose Off, 30 minutes, 1 hour or 6 hours and tap **Save schedule & rules**. The default is manual. Android can defer checks. Re-enable after reboot. Notifications require separate opt-in. Checks only save local readings and advise you. A pasted preset such as `astra-rules-v1,40,20,10,10` previews four numeric thresholds for review before saving.
- **System** lists sensors and, on Android 11+, Astra’s own recent exit reasons when available. **Stop Astra background tasks** stops scheduled checks, DNS filtering and active gaming capture and disables automatic list refresh. Restoring settings is a separate action in Tools.

## App storage and data

Under **Apps → Installed apps**, select a launcher app and scroll to **Storage & network**. Choose **24 hours**, **7 days** or **30 days**, then tap **Read app usage**. If prompted, grant Usage Access, return and retry. App size and data reflect current storage. Cache is part of data. Upload and download totals are approximate Android UID statistics. A shared UID can include multiple packages, and mobile totals may combine both SIMs. Android can withhold a reading.

## Alpha 12–15 · Astra Shield

The middle tab opens **Shield**. Existing system tools are at the top right or under **Home → Tools & recovery**. The bottom **Files** tab is the storage cleaner. **Shield → Files** examines individual downloads.

### Links, messages and QR images

Share plain text to Astra or paste one full web address, a payment URI or a message under **Shield → Links**. A message can contain several links. Select one to inspect. Try the sample bank message and UPI payment without contacting any website.

- **QR image** reads one selected image locally, up to 12 MiB. Crop the code and keep a border around it. **QR camera** requires a separate compatible scanner. No camera permission is necessary in Astra.
- The local report highlights the destination, account or credential tricks, hidden characters, selected brand lookalikes, installer downloads, common scam wording, shortened links and suspicious payment fields. These are fallible indicators. Verify the destination through an independent trusted channel.
- A UPI payment preview displays the requested amount, label and payment address. No payment can be made from Astra. The payee name is a claim from the link.
- Try https://example.org/demo.apk?utm_source=test&keep=1 and check the installer warning and the cleaned copy. Personal data can remain in the path or other parameters.
- **Check domain online** asks Cloudflare's malware-filtering resolver for an IPv4 answer. A blocking address is a reason to avoid the link. An ordinary answer, an error or no answer cannot certify a website.
- **Review HTTPS & redirect** contacts the named site after explicit confirmation. Use only on public, non-sensitive links. It makes one HEAD request. It checks the certificate with platform trust and displays TLS, the HTTP response, HSTS presence and any readable redirect. Choose **Inspect next link locally** to review the destination without visiting it. Credentials, direct IPs, custom ports, query strings, fragments, non-ASCII hostnames and complex paths are excluded from direct visits. A server can reject HEAD or behave differently for a real browser.
- **Look up registration** uses the Verisign registry for .com and .net. Domain age does not imply ownership or safety.

### Download inspector

Select a file in **Shield → Files**. Compare the SHA-256 with a digest obtained independently from the publisher. APK inspection uses an app-private temporary file up to 384 MiB and preserves a 100 MiB free-space margin. It reports package information, selected requested permissions and the signing certificate identity Android supplies. If an installed package is visible, Astra compares current signers. Key rotation or a different distributor can change the signer. A match cannot rule out malicious behavior. Split archives support hashing only. The external report sends a digest to VirusTotal through your browser if you agree. No file is sent by Astra.

### Domain lists and DNS filter

1. **Shield → Lists** can download the active domains feed from Phishing.Database, erase it or add personal rules. Automatic refresh is off initially. If enabled, opening Shield triggers a refresh when at least 24 hours have passed since the last attempt. Stay on the Shield screen until it finishes.
2. Personal rules cover the exact hostname and subdomains. Import a UTF-8 text file up to 512 KiB with one domain per line, at most 10,000 entries. Type or tap a rule to remove it. Downloaded entries are exact-only. They can become stale and can flag legitimate websites.
3. **Shield → DNS → Set up DNS filter** asks for a visible notification and Android VPN approval. Starting replaces another VPN. Do not enable it if you depend on a corporate VPN, an always-on VPN or lockdown mode. The local interface only routes DNS to one synthetic resolver. It provides neither IP masking nor a general traffic firewall.
4. Astra checks DNS connectivity with example.com before activating. Personal and downloaded matches are answered locally. Other supported queries go to Cloudflare over HTTPS. Counters have no domain log. Check the counts while browsing normally. Browser-specific DNS, Private DNS, direct IPs and caches can bypass the filter. Local network names, DNS over TCP or oversized answers can fail. Disable the filter if apps lose connectivity. It stops after repeated upstream errors.
5. Tap **Stop DNS filter** or use **Stop** on the notification. Android Settings → VPN also lets you disconnect. Restart manually after a reboot. Network activity uses Android's aggregate counters every two seconds while this page is active and creates no test traffic.

Read [Privacy](PRIVACY.md) before using online features. All of these features are independent of Shizuku.

## Alpha 07 through 11

- **Perf → Sessions**. Enable GPU history, then Faster GPU captures. On successful reads the first five minutes target one trace every six seconds. Missing events, locks or failures return to normal pacing. Compare timed coverage against the same scene in normal mode. A quiet clock may leave few intervals even with frequent captures. Stop if the phone becomes hot. Choose the HUD position, size and opacity before recording. Expand a saved session to select CPU or GPU, review recent capture timestamps, copy a CSV without package names or check matching game launches using optional Usage Access.
- **Battery → Battery trends**. Complete a ten-minute or longer charging test with at least a 20-point rise. The median uses up to five qualifying counter estimates. Three or more within 10% of their median earn the consistency label. A repeatable scale can still be inaccurate. A standby test compares elapsed time with uptime when the boot count is available. The latest valid test can also show approximate screen time from paired screen state events.
- **Apps → Privacy & activity**. Use Sensors to compare location, microphone and camera records. In Permissions, save a baseline, change a test app permission in Android Settings and reopen Permissions. Compare grants and updates before replacing or erasing the baseline. Names missing from a later scan may simply be hidden.
- **Files → Scan shared storage**. Save totals below the scan results. Repeat after adding files to see indexed growth. Review Download or Downloads files modified at least 90 days ago and files with partial download extensions. Results can overlap. Check each file before confirming removal.
## Alpha 6

### Record and compare a game

1. Open **Perf → Sessions**. Tap **Any game** to choose a label such as BGMI Air. You can also leave the label blank.
2. For optional **GPU history** on the supported Realme, confirm the firmware in Tools and connect Shizuku in shell mode. Turn on GPU history before starting. You can use the rest of the recorder without Shizuku.
3. For the optional **Floating monitor**, tap **Enable floating monitor** and allow Astra under Display over other apps. Return to the recorder and check the switch. Choose a corner. The badge disappears when you return to Astra so its controls stay readable. You can leave this off and still collect the same history.
4. Tap **Start session**, allow notifications if asked, then **Open selected app** or switch to your game. Keep the ongoing notification enabled. Tap **Hide monitor** to remove the display while continuing to record. Tap **Stop & save** in the notification or recorder to finish. Allow a few seconds for an in-progress trace to return.
5. Open the saved row to inspect the charts. After saving two sessions, open **Compare sessions** and use rows A and B to choose recordings. To compare BGMI runs, keep brightness, network, game settings, starting temperature and duration similar. Use the same monitoring options. The estimates include Astra’s own overhead.

### Reading the results

- **CPU & GPU clocks** plots the highest readable CPU core frequency alongside GPU 0’s range and final reported event from each five-second capture. Each mark uses the sample completion time. The clock values are snapshots from across the phone. Blank spans have no measurements. Zoom changes only the timeline.
- **GPU time by clock** assigns the elapsed time between consecutive events in one capture to the earlier frequency. Percentages use the sum of these intervals. Time before the first event, after the last event and between captures is unknown. A single change gives a clock and no timed interval. A flagged ftrace loss or invalid clock suppresses timing for that capture. The result is an estimate that can miss unreported changes.
- **Thermal review** shows peak battery temperature, Android’s highest reported thermal severity and the number of samples with a raised level. After at least one minute and enough readings, it compares simple sample averages from the first and last thirds. Differences in workload, power state and sampling coverage affect clocks. The readings cannot identify GPU-specific throttling or measure chip temperature.
- **Floating monitor** shows battery, battery temperature, the highest sampled CPU clock and, when enabled, the last reported GPU change. CPU clocks refresh about every three seconds while the screen is unlocked. Battery and GPU follow the recorder. The badge leaves GPU blank after an empty capture or stale sample. This display may appear over any app during a session. Some screens block overlays. Check a game’s rules before using a floating window.

### Sampling and retention

Astra takes a baseline, then samples roughly every 15 seconds. With GPU history enabled, the first sample after the baseline follows the first trace. No new trace starts while locked, disconnected or busy with another command. The status explains skipped samples. Missing GPU events leave the other sensors usable. The label does not verify which app was in front. There is no game injection, screen recording, GPU utilization percentage or game FPS counter.

The service stops after about two hours of awake operation or on request. It holds no wake lock. Android can delay samples or terminate the service. Interrupted sessions may be missing the last minute. Drain in percentage points per hour requires at least ten minutes of unplugged readings, no gap over 30 seconds and a nonincreasing endpoint level. The last ten sessions stay on this device. Older sessions remain readable without GPU data. Clearing gaming history leaves battery tests, command logs and recovery files intact.

### Live diagnostics

- **Perf → CPU test → Live CPU & thermal history** keeps up to five minutes of foreground thermal and RAM readings. Battery temperature and Android severity have separate graphs. To collect CPU utilization, authorize Shizuku in Tools and tap **Sample CPU for 1 minute**. The app compares CPU counter deltas about every three seconds, excluding idle and I/O wait. When the counters are restricted it tries Android top for the aggregate only. Sampling stops when you leave the screen. This is separate from the frequency panel.
- **Perf → GPU test → GPU frequency trace** runs a five-second Perfetto capture through authorized Shizuku. Only the power/gpu_frequency event is requested. A trace without events provides no clock measurement. Clock events are shown in order with their trace range and the last observed change. A trace cannot establish current MHz, GPU busy percentage or game FPS. See Tools → Command log if the command fails. A manual reproduction would require the fixed input configuration in GpuTrace.kt.
- **Apps → Processes & battery → Processes** samples Android top twice and discards the initial window. The list contains at most 100 processes, sorted by CPU. One busy core counts as 100%. Android’s process state is read afterwards and matched by PID and name. Background includes cached tasks. Resident memory can count shared pages more than once. A missing row or an unclassified state is inconclusive.
- **Battery estimates** displays up to 50 positive app UID estimates in mAh from the current charged window. Shared UIDs, visibility and manufacturer policy can limit attribution. These are Android’s estimates over the reporting window. The separate gaming recorder measures whole-device conditions. This view never resets system statistics.

## Earlier features

**Files → Set up shared scan** opens All Files Access settings on Android 11+. This optional permission grants broad shared-storage read and write access. You can skip it and use the media or picker options. If enabled, return and tap **Scan shared storage**. This reads up to 50,000 indexed entries with a MIME type, largest first. Android can omit files. It includes indexed shared chat media, documents, PDFs, APKs and archives. Private app directories are excluded. You can revoke access from Android’s special app access settings.

Choose 10, 50, 100 or 500 MiB to adjust the large file list without rescanning. Tap one of the four largest folders to review its files. The chart counts direct contents by relative folder across scanned volumes. Scan details show exclusion counts by reason. If Android declines a trash request for a document, use Pick files and review carefully before any permanent deletion.

**Perf → CPU test → Sample CPU clocks** reads available scaling frequencies every two seconds for at most 30 samples. Some devices block these files or report shared policy frequencies. The chart uses the highest observed frequency as its scale. It stops when the screen leaves the foreground, when switching tabs or when running a graphics test.

**Apps → Privacy & activity → Sensors** opens the sensor timeline. On the supported phone, connect Shizuku in Tools and tap **Read sensor history**. The report shows owner-profile records from the last 24 hours, sorted newest first. Approximate times have an ≈ mark. Blocked attempts have their own label. Refresh after opening the camera or making a voice note. This screen never starts a recording.

Android may round or merge events, omit system uses, or restrict access. A missing record cannot establish that no access occurred. If the report is empty or incomplete, tap **Android privacy dashboard** and find Privacy dashboard or Permission manager in your ROM. Under **Permissions**, use the per-app Shizuku check for Android's raw operation details. Mode settings and watcher registrations do not establish actual use.

**Home** puts charge, temperature, voltage, free memory and storage together. Tap the battery panel or the top battery icon to open the battery dashboard. The Storage tab is also available through Tools.

**Files → Scan photos & videos** reads accessible local media on Android 11 or newer. Allow photo and video access only if you want that scan. Android 14 users can limit access to selected items. The scan uses indexed media on shared volumes, with a cap of 15,000 entries per type. A folder scan or file selection replaces the previous result. On older devices use the document pickers.

- Large files start at 50 MiB by default. Screenshots are image candidates identified by path or filename. Categories can overlap, so do not add the totals.
- Astra checks same-size candidates automatically and verifies complete SHA-256 hashes, reading up to 2 GiB per batch. Tap Continue duplicate check after stopping a comparison or reaching the batch limit. Files over 2 GiB are skipped for hashing. Leaving Storage, recreating the screen or starting a new scan clears the in-memory comparison. Empty files are excluded. The copy total counts the size of extra copies. At least one item per known group must stay unselected.
- Use **Scan folder** for local folders including document archives. **Pick files** lets you choose individual downloads when Android disables the whole Downloads folder. Folder scans stop at 10,000 entries and individual picks at 500. Installers and temporary files are identified by extension.
- Stay in Storage during the scan. Inspect every selected path in Review. Selections carry across filters. No files are preselected. Up to 50 files may be requested at once. The app rechecks metadata and skips or stops on changes.
- Media removals go through Android’s trash confirmation. Trashed files may continue occupying space. Documents chosen through a picker can be permanently deleted. Astra cannot restore them. Keep an independent backup. Scan again after removal to refresh groups. Private app caches and protected Android folders are outside this feature.

**Perf → GPU test → Measure frame times** runs an eight-second animation in Astra. The graph uses Android frame metrics from Astra’s own window. On Android 12 or newer GPU duration is preferred if enough valid samples exist. Otherwise the chart explicitly shows total frame time. The count of frames over budget uses per-frame deadlines. Missing callbacks are observer losses. Frame pacing is a separate measure of gaps between animation callbacks.

**Perf → GPU test → Run graphics test** times repeated 256 × 256 OpenGL draws, including CPU and driver waits. The app additionally attempts a GPU timer query with an ES 3 context on drivers advertising GL_EXT_disjoint_timer_query. Invalid or disjoint samples are discarded. The 95th percentile is the time at or below which 95% of samples fall. Compare runs at similar temperature and display settings. Neither test measures another app’s FPS or device utilization.

**Perf → GPU test → Driver details** checks the driver’s reported identity and supported features. With authorized Shizuku access the sensor snapshot can read a marked active frequency in the devfreq transition table if direct clocks fail. The KGSL busy percentage uses a valid busy/total driver interval only. Firmware can restrict both independently. No private driver settings are changed. The CPU panel reports Astra’s process in units of one logical core. The device CPU snapshot requires Shizuku.

**Apps → Privacy & activity** reviews sensor grants for visible apps. Tap a row for Android app settings. The optional Activity view reads recent activity transitions and supported foreground service events from Android. Grant Usage Access from the system page only if desired. It is never needed for the permission audit or battery tests.

**Tools → Device capabilities** describes your profile and offers a compatibility report. Keeping Developer options off is fine for standalone features.

## Current and GPU diagnostics

Open **Battery → Sensor diagnostics** with the charger unplugged. Leave the screen open and the power source unchanged for 60–90 seconds. This test includes screen power consumption. For overnight drain use the separate standby test.

- **Net current** uses Android's instantaneous battery reading. Positive values normally indicate net charging. Readings below one milliamp retain their microamp units. Raw values remain visible in diagnostics, including zero and possible sign conflicts.
- **Gauge avg.** uses Android's average if the instantaneous reading is unavailable, zero, inconsistent, out of range or unchanged for 32 seconds. The gauge sets its own averaging period. Identical readings can also reflect a steady load.
- **Est. avg.** is the signed change in the reported charge counter in microamp-hours divided by elapsed hours. The app converts the result to milliamps for display when appropriate. The sample window spans 60 to 180 seconds, requires recent movement and resets if the power source or status changes, or the samples are more than 12 seconds apart. This is an estimate. Coarse counters and dual-cell reporting can affect it.
- **Sampling** or **No data** means Android has not yet supplied a reliable number. A flat zero does not establish zero drain. Use a timed test for percentage change if the gauge supplies no usable current or counter.
- **Tools → Sensor diagnostics → Refresh sensor snapshot** uses a connected Shizuku shell. Astra checks the KGSL driver clock and two current-frequency paths, then reads the battery and BMS current files. These are discrete read-only snapshots. Driver signs can vary. The shell values remain separate from live Android readings. All paths and results can be copied with **Copy sensor report**, without the general command history.
- **Access denied** means a GPU read was refused and no alternate path supplied a usable value. A driver reporting zero is shown separately. Astra cannot elevate shell privileges, change GPU clocks or remove charging limits. The monitor and available display profiles keep working independently of GPU access.

## Start on the phone

1. If you previously changed the same settings in LocalPerf-A12, use that app's restore screen first if you want the older baseline. Keep LocalPerf installed until you have recovered any settings you need. The apps cannot share private backups.
2. Open the signed APK on your phone and follow the Android installer. The source ZIP is for rebuilding. No compiler, PC, root or bootloader change is needed to run the supplied APK.
3. Open **Astra**. Home and Battery work without Shizuku. No system setting is changed at launch.
4. For system controls, start the existing Shizuku service in shell mode. In **Tools**, confirm stock Realme UI 3.0 only if it matches the About screen. Tap **Connect or refresh** and grant permission in Shizuku. If a previous denial blocks the prompt, review the authorization in Shizuku. Reconnect if Shizuku stops or the phone restarts.
5. The automatic check reads five settings and requests a read-only sensor snapshot. A blocked GPU reading is normal on some F.25 builds. It does not prevent the other controls from working. A rejected setting or permission error is recorded under **Tools → Command log**. Monitor-only use needs no change to Realme permission safeguards.
6. Start with **Tools → System profiles → Battery** if you want a shorter timeout and no system animation. The review screen lists the actual changes. Turn on Android Battery Saver separately through the settings shortcut if desired.
7. Use **Tools → Restore original defaults** before clearing data or uninstalling. Copy the recovery commands to a safe place first if you need a fallback.

### Compatibility

The privileged controls require Android 12 API 31, a Realme manufacturer string, an RMX2170 or RMX2170L1 model, a user build with release keys, the owner account, explicit firmware confirmation and Shizuku running as UID 2000. The tool shows whether the reported build matches F.25 or Q.202212131525. Confirmation resets on firmware fingerprint changes. This device check does not authenticate firmware cryptographically. A nonmatching Android phone may run the read-only screens. Android 8 or newer is required to install. Coverage on older systems is still experimental.

## Compare battery results

**Standby.** Unplug and start a test. Lock the phone and finish in the morning. Repeat under similar conditions, for example once on your usual connection and once in airplane mode if you already intend to use it. Astra never changes your connectivity. Averages are shown when at least one qualifying standby run of an hour or more is available for each group.

**In use.** Repeat the same task at similar brightness and signal strength. A rate of −1.00 pp/h means loss of one battery percentage point each hour. Battery percentage is rounded by Android. Longer tests reduce the effect of rounding.

**Charging.** Connect the charger before starting and finish while connected. Compare similar charge ranges. The current label identifies the Android reading or the estimate selected. It cannot measure the power at the charger, prove SuperDart wattage or give a reliable battery health percentage. Contradictory current readings are flagged.

The first and last battery readings are saved locally. Foreground readings refresh roughly every four seconds. Dashboard polling stops when the screen is hidden. A separately started gaming session can continue with a notification. Neither feature uses a wake lock. A pair of readings cannot reveal a brief charge, a mode change that was undone or screen use in between. The test label is user-selected. Short tests under ten minutes and inconsistent endpoints do not receive a rate. Android's thermal status and battery temperature are separate measurements. Headroom is sampled at intervals of at least twelve seconds when available.

## What changes

| Profile | Three animation scales | Window blur | Screen timeout |
| --- | --- | --- | --- |
| Battery | 0.0 | Off | At most 30 seconds, preserving an existing shorter positive timeout |
| Balanced | 0.5 | First saved value | First saved value |
| Responsive | 0.0 | Off | First saved value |
| Custom | 0.0, 0.5 or 1.0 | Original, off or allowed | Original, 15, 30, 60 or 120 seconds |

Suggestions use battery level, Battery Saver and thermal readings. Applying a profile always requires confirmation. A profile alters display behavior. It cannot raise GPU clocks, replace a battery, change charging limits, verify a frame-rate improvement or guarantee longer runtimes. "Last applied" is historical. Android and other apps can subsequently change values.

**Performance test.** Fixed performance is optional, separate from the profiles and hardware dependent. It may increase heat and battery use. If you request it for a short benchmark, turn it off manually afterward. It can remain set when you close Astra. The app blocks new on requests if the device reports thermal pressure, battery temperature above 40 °C, no temperature reading, Battery Saver or less than 20% charge. System thermal protections remain active.

**Apps.** A CPU snapshot reads Android's cached CPU report when requested. It may contain process names and may represent an earlier interval. Trimming uses Android's cached-process policy. The OS decides which processes are eligible. Direct force-stop is a separate, confirmed, single-app action with exclusions for system apps, launchers, keyboards, active administrators and selected sensitive apps. The list cannot identify every essential app. Stopping one can interrupt jobs or notifications until the next launch. Open it manually to resume. No bulk stop runs in a profile.

**Game Mode.** Pick an eligible launcher app in Apps. The combined action saves the original overlay, writes and verifies the selected performance factor and 0.75 battery factor, then requests Performance mode. Restart the game. A stored overlay and a successful command do not establish actual resolution or frame rate. An unsupported game or ROM can ignore either feature. A failed mode request can leave a saved overlay. Use Restore. ART options affect managed code only. An immediate compile rejection pauses more attempts for that package until you repeat the checks. A timed-out client does not necessarily stop Android's underlying compiler.

**Optional apps.** Only Realme Store and Realme Community are candidates for disabling. The tool checks the package's enabled state, saves it, and uses per-user commands. There is no uninstall operation. Apps already disabled outside Astra are left alone. System packages that the ROM hides or protects might be unavailable.

## Recovery and privacy

Astra keeps `backup_snapshot.json` in private app storage. The first read of a modified setting or game overlay is kept across repeated changes. A shell result of `null` is interpreted as absence and restored by deleting the key. The shell cannot distinguish literal "null" from absence. Profile changes preflight all five values, persist first values before any write and verify read-backs. If an update fails, Astra attempts to roll the batch back to the immediately previous values. A missed rollback or failed restore retains recovery entries.

Fixed mode recovery requests off. Game Mode recovery requests Standard. Optional ART recovery requests speed-profile. There is no portable snapshot of those original states. Display and overlay recovery re-read stored values. Manual recovery copies include all pending items, including ART. Commands for Termux expect your authorized Shizuku rish shell. Review commands before running them. Outside edits bypass Astra's log and leave its backup intact. Do not clear data or uninstall until changes are restored.

The online build uses Internet permission and a foreground service for the optional DNS filter. There are no analytics, ads, account or location permissions. All Files Access is optional. The APK declares notification and foreground service permissions for gaming sessions, optional media read permissions, optional Usage Access, the Shizuku permission and an app-private AndroidX signature permission. Device diagnostics remain local. The command log is bounded to the newest 200 entries or about 175,000 characters, with raw private reports omitted for the new process and battery views. Battery history retains 40 completed tests. Copying information sends it to your phone's clipboard, where you decide how to share it. No private signing key is supplied.

## Rebuild

Use JDK 17, Android SDK Platform 35 and Android SDK Build Tools 34.0.0 or the matching version chosen by AGP 8.7.3. The project includes the Gradle 8.9 wrapper and its distribution checksum. Set ANDROID_HOME or configure local.properties as usual. Dependencies must be available to the build machine on the first sync. Local features also work offline.

```sh
./gradlew :core:test :app:testDebugUnitTest lintDebug assembleDebug
./gradlew assembleRelease
```

The debug APK goes to `app/build/outputs/apk/debug/app-debug.apk`. The release task produces a minified unsigned APK. Use Android Studio's signed APK workflow and a key you control for your own release. Android requires the same signing identity for an in-place update. A personal rebuild cannot replace the supplied signed APK in place without its key. Restore and export before switching signing identities.

See VALIDATION.md for the scope of the checks. The code is licensed under Apache 2.0, with dependencies under their respective licenses.

## References

- [Shizuku API and UserService](https://github.com/RikkaApps/Shizuku-API)
- [Android battery measurements](https://developer.android.com/reference/android/os/BatteryManager)
- [Linux battery sensor units](https://docs.kernel.org/power/power_supply_class.html)
- [Qualcomm KGSL clock interface](https://android.googlesource.com/kernel/msm/+/65da178d9f37a94371ac951603881eee7c85773b/drivers/gpu/msm/kgsl_pwrctrl.c)
- [Power and thermal readings](https://developer.android.com/reference/android/os/PowerManager)
- [Game Mode interventions](https://developer.android.com/games/optimize/adpf/gamemode/gamemode-interventions)
- [Fixed performance mode](https://developer.android.com/games/optimize/adpf/fixed-performance-mode)

