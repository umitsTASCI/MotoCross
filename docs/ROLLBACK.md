# Rolling back MotoCross

## Which build are you on?

| Build | Signing | Can install over |
| --- | --- | --- |
| v6.0.1 (current release) | permanent 4096-bit RSA release key | other builds signed by the same key |
| v7 preview (`v7-rust`) | debug key (`~/.android/debug.keystore`) | nothing signed by a different key |
| future v7 release | **must** reuse the permanent release key | v6.0.1+ (same key, versionCode `70000` > `60001`) |

`com.oemcluster.pro` is the same application id in both lines, so install
compatibility is decided entirely by the signing certificate.

## Rollback from a v7 preview to v6.0.1

A v7 preview is debug-signed. Android refuses to replace v6 with it and refuses
to replace it with v6. The only path is uninstall → install, and **uninstall
clears app data**.

```powershell
adb uninstall com.oemcluster.pro
# download MotoCross-v6.0.1.apk from
# https://github.com/umitsTASCI/MotoCross/releases
adb install MotoCross-v6.0.1.apk
```

Before uninstalling, decide whether the v6 data can be lost: there is no
file-based export of the cluster document yet (`.mcbackup` is T18). Android
backup may restore the SharedPreferences after reinstall because v6 sets
`allowBackup="true"`, but that is best effort, not a guarantee. The v7 preview
stores nothing, so there is no v7 data to lose.

## Rollback from a future v7 release to v6.0.1

Same key and a higher versionCode mean v7 installs over v6. Rolling back is
still uninstall → install, because Android does not downgrade by default and a
downgrade is not a supported recovery path. Uninstall clears data.

If a v7 release were ever signed with a different key, in-place upgrade from v6
would be impossible. That is a release blocker, not a workaround — see
`docs/adr/0005-release-gate.md`.

## Verifying a build before installing

```powershell
Get-FileHash MotoCross-v7.0.0.apk -Algorithm SHA256   # compare with the release page
apksigner verify --print-certs MotoCross-v7.0.0.apk   # compare the signer with the previous release
```

If the signer certificate differs from the installed app's, Android rejects the
install. Do not uninstall until you have accepted the data loss.

## Do not

- **Do not tag `v7.0.0` to “try” the release.** The legacy
  `.github/workflows/android-apk.yml` still builds the v6 Gradle app on `v*`
  tags and on pushes to `main`, and its version guard reads
  `app/build.gradle.kts` (`6.0.1`). A `v7.0.0` tag fails that guard, and a merge
  to `main` would rebuild and re-upload the v6 APK to the existing release. The
  Rust release pipeline has to replace it first.
- Do not publish a debug-signed APK as a release asset.
- Do not create a second keystore “just for this build”; the permanent key is
  what makes in-place updates possible.
- Do not merge `v7-rust` into `main` before `android-apk.yml` is replaced: that
  push republishes v6.
