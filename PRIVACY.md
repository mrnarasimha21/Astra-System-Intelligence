# Privacy and controls

Astra has no internet or network-state permissions. The core runs on the phone. On-device privacy settings, Usage Access and Shizuku are independent controls.

- **Permission audit** reads declared and granted permissions of apps visible to Android’s package manager. Astra never opens the microphone or camera. A grant can be subject to limits such as while-in-use access.
- **Usage Access** is optional. Only the Activity view requests Android activity events. It retains up to 150 matching transitions in memory and does not add them to command logs or backups. Close the page or revoke access under Android's special app access settings. Gaps in the OS history are possible.
- **Mic & cam** reads owner-profile camera and recording operations only when requested. Results remain in memory during the connection and are cleared at disconnection or process exit. The timeline command log substitutes a record count for the private dump. Per-app checks log their package and operation responses. Clear them in Tools → Command log.
- **Storage cleaner** uses temporary picker grants. Scans, selections and hashes stay in memory. No broad storage access, cloud provider scans, privileged file operations or automatic deletion are used. Deletion requires a separate confirmation and may be permanent. Astra recovery only covers supported settings.
- **Performance** keeps the latest two frame tests and a short current trace in memory. No permanent background monitoring service runs.
- **Storage** includes test endpoints for up to 40 battery sessions, settings preferences, an original-value recovery file and up to 200 shell log entries. Log limits can evict entries sooner. These files are in private app storage. Astra does not add a separate encryption layer. Logs can include process and package names.
- **Exports** occur when you tap a copy button. Check the clipboard contents before sharing. The compatibility summary omits unique device IDs and app names. Raw logs may reveal personal information.
- **Removal** starts with restoring pending changes. Then clear history and logs in Astra or clear app storage. Removing Astra alone does not undo previous system changes.
