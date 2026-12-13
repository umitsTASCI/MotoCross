# Security policy

## Supported versions

| Version | Support |
| --- | --- |
| v6.0.1 (default branch) | security fixes for the Kotlin/Compose app |
| v7 preview (`v7-rust`, one screen) | best effort only; not a supported release |

v7.0.0 is **not published**. The Rust app is a preview and the project does not
claim production security support for it yet.

## Reporting a vulnerability

Use GitHub's private reporting: open the repository's **Security** tab →
**Report a vulnerability** (private advisory), or go to
`https://github.com/umitsTASCI/MotoCross/security/advisories/new`. Do not put
exploit details in a public issue. If private reporting is unavailable, open an
issue that says only that you have a security report and how to reach you.

There is no fixed response SLA. Reports are acknowledged and triaged by the
maintainer; a fix or mitigation is described in the advisory.

Please include: app version and versionCode, device/Android version, the exact
APK or commit, repro steps, and the impact you believe it has.

## What the v7 APK is, security-wise

These are facts about the current tree, not a promise about future builds:

- **No `INTERNET` permission and no network code.** The manifest declares no
  `uses-permission` at all. The Rust workspace has no HTTP/TCP/UDP dependency
  and no `std::net` use.
- **No JVM application code.** `android:hasCode="false"`; the only code is
  `libmotocross_app.so` in the APK.
- **No backup, no exported extra components.** `allowBackup="false"`; the
  single exported component is the `NativeActivity` launcher.
- **Optional hardware features only.** Accelerometer, gyroscope and GPS are
  `uses-feature required="false"`; no sensor or location permission is
  requested, and no telemetry is collected or transmitted.
- **Preview APKs are debug-signed.** The debug keystore (`~/.android/debug.keystore`,
  password `android`) is public knowledge and is **never** acceptable for a
  release. Release builds must use the project's permanent 4096-bit RSA key
  stored in GitHub Secrets (`MOTOCROSS_KEYSTORE_B64` and friends); a build that
  cannot sign with it is refused rather than published.
- **Nothing is stored yet.** The v7 app does not write app data, so there is no
  import/export parser to attack and no stored personal data. When T06–T21 add
  storage, import and telemetry, this file must be updated with the new
  boundaries.
- **v6 data is untouched.** v7 never opens the v6 `cluster_document`.

## Supply chain

- The only trusted downloads are the assets on the GitHub Releases page. Check
  the published SHA-256 before installing; the release body lists it.
- v6 releases and the future v7 release must be signed by the same permanent
  key so Android accepts them as in-place updates. A different key means an
  uninstall, which clears app data (`docs/ROLLBACK.md`).
- `rust/Cargo.lock` is committed; `cargo deny`/`cargo audit` are not yet wired
  into CI (T21).

## Out of scope

- The documented debug key in preview APKs (it is deliberate and labelled).
- Missing features: 402 screens, the studio, the 5-mode shell and telemetry do
  not exist yet, so their absence is not a vulnerability.
- Pixel fidelity results (`PARITY.md`) are correctness measurements, not
  security issues.
