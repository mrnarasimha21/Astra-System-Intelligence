# Security policy

Report a vulnerability privately to the repository owner. Share the affected version, device family, Android release, expected behavior and the smallest safe reproduction. Do not publish personal logs, credentials, account identifiers or app lists in public issues.

The monitor uses Android APIs under the app UID. Usage Access is opt-in and independently revocable. The Realme profile checks the build and owner before offering system actions. The Shizuku UserService independently validates the build, shell UID, exact command and arguments. Root sessions are refused. A firmware match is not an authenticity check.

Treat changes to the command allowlist, exported components, receipts, restore logic, privileges, signing and workflows as sensitive. Never commit release keys, passwords, diagnostic exports or personal data. Use a dedicated signing key kept outside Git. Verify the release certificate against the existing installation before distributing an update.

## Shield

Use only artificial test data in reports. Omit real payment addresses, domain histories, file contents, hashes of personal files, cookies, links containing tokens, and all account information. Treat requests to change trusted endpoints, disable certificate verification, forward arbitrary URLs or expand the VPN route as security-sensitive. No scriptable shell interface or network endpoint can request a privileged action. See PRIVACY.md for data destinations and controls.
