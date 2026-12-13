# ADR 0005 — v7.0.0 release gate

- **Status:** Accepted — **blocked**, v7.0.0 is not published
- **Recorded:** 2026-12-13
- **Related:** `docs/ROLLBACK.md`, `docs/MIGRATION-v7.md`, `SECURITY.md`, `.github/workflows/android-apk.yml`, `.github/workflows/rust-android.yml`

## Context

The v7 Rust app exists and runs one measured screen. That is not a release. The
v6 line published on every push to `main` and on `v*` tags through
`.github/workflows/android-apk.yml`, which builds the **Gradle/Kotlin** app and
reads its version from `app/build.gradle.kts` (`6.0.1`). A `v7.0.0` tag today
would fail that version guard; a merge of `v7-rust` into `main` would rebuild
and re-upload the v6 APK. Neither is acceptable.

## Decision

v7.0.0 is published only when **all** of the following hold:

1. **Signing.** A release keystore with the same identity as the v6 releases
   (permanent 4096-bit RSA key) is present as CI secrets; `apksigner verify
   --print-certs` matches the v6 certificate fingerprint. Debug-signed APKs are
   never release assets.
2. **ABIs.** `arm64-v8a`, `armeabi-v7a` and `x86_64` are packaged and each
   `.so` is stripped; the APK is signed, `zipalign`-ed and verified.
3. **Features.** T06–T21 are done to their own acceptance criteria: 403/403
   screens render, the 5-mode shell, the studio, telemetry, storage/migration
   and `.mcbackup` exist, and the hardening numbers are measured on a device.
4. **Honest counts.** A/B/C are published from the measurement book, with the
   ledger rows in `PARITY.md` as they stand (FAIL is allowed; rounding is not).
5. **Security gate.** `aapt2 dump badging` shows no `INTERNET` permission and
   only the launcher exported; `cargo deny check` and `cargo clippy --workspace
   -- -D warnings` pass; no secret, keystore or token is in the tree.
6. **Rollback rehearsal.** Installing v6.0.1 and returning to v7 is rehearsed
   and written down (`docs/ROLLBACK.md`), including the `.mcbackup` restore once
   T18 lands.
7. **Pipeline.** A Rust release workflow replaces `android-apk.yml` for v7 (or
   the legacy workflow is disabled for v7 tags and for `main`), so a v7 tag can
   only build the Rust app.
8. **Docs.** Release notes, `CHANGELOG.md`, `SECURITY.md`, `MIGRATION-v7.md`,
   `ROLLBACK.md` and these ADRs describe what ships, including what does not.
9. **Version.** `versionCode 70000`, `versionName 7.0.0`, tag `v7.0.0`, asset
   `MotoCross-v7.0.0.apk`, SHA-256 published next to it.

## Current blockers (2026-12-13)

- No release keystore on this machine or in the repo; only
  `~/.android/debug.keystore` exists.
- `A = 0 / 403`, `B = 1 / 403`; T06–T21 are not implemented.
- No device run: the only Android execution is an x86_64 emulator with
  SwiftShader; the 120 Hz / p99 numbers are T20.
- `android-apk.yml` still publishes the v6 Gradle app.

## Consequences

- v7.0.0 stays an unreleased preview; no tag and no GitHub Release is created
  by this decision.
- A debug APK may be shared for testing, labelled as debug-signed and
  non-upgradable, never as a release asset.
- The moment a release is considered again, this list is the checklist — not a
  vibe — and each item needs evidence, not a summary.

## Alternatives considered

- **Publish the preview as v7.0.0 now.** Rejected: it would misrepresent one
  screen as the 403-screen release and ship a debug signature.
- **Publish under a `v7.0.0-preview` tag.** Rejected for now: the pipeline still
  builds v6 and the package would still be debug-signed; a preview tag does not
  remove the signature and provenance problems.
