# Migrating from v6 to v7

**Status:** v7 is a preview with one screen. It does not migrate, import or read
any v6 data. This document records what is preserved, what is not, and what to
do before switching.

## Short version

| Question | Answer |
| --- | --- |
| Does v7 read v6 settings or clusters? | No. v7 has no persistence yet. |
| Does v7 modify v6 data? | No. It never opens the v6 `cluster_document`. |
| Is v6 data preserved by installing v7? | Only if the install does not need an uninstall — and a debug-signed preview always does. |
| What must I do? | Keep v6 installed if the data matters, or rely on Android backup (v6 sets `allowBackup="true"`); v7 cannot read that data yet. |

## What v6 stores

- The `cluster_document` **schema 5** (`PREFERENCES_SCHEMA_VERSION = 5`) plus
  its per-schema backups `cluster_document_backup_v<schema>` and
  `cluster_document_unreadable`, all in SharedPreferences.
- Garage, odometer/trip, maintenance, rides, settings and the 96 designs live
  inside that document.
- `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` decide
  what Android may back up; the manifest sets `allowBackup="true"`.
- Telemetry exports (GPX/CSV, chroma-key video) are user files in shared
  storage; installing or removing either app does not touch them.

**There is no file-based export of the cluster document in v6.0.1.** The
`.mcbackup` archive (zip: manifest + JSON + designs, versioned, SHA-256) is a
T18 deliverable and does not exist yet.

## What v7 stores

Nothing in v7.0.0. No preferences, no database, no cache files, no imports.
`allowBackup="false"` and the manifest declares no storage permission.
“Migration” here therefore means: nothing is copied, and v7 cannot lose data it
never writes.

## Switching to the preview

1. A debug-signed preview cannot install over v6.0.1: the signing certificate
   differs, so Android requires an uninstall, and an uninstall clears app data.
2. If the data matters, leave v6 installed — try v7 on another device or user
   profile.
3. Otherwise: uninstall v6 → install the v7 APK → v7 starts with no data.
4. To return: `docs/ROLLBACK.md`.

Android may restore v6's SharedPreferences from device backup after a reinstall
because v6 declares `allowBackup="true"`. That is Android's backup system, not a
v7 migration; v7 will not read the restored document, and the preview never
writes to it.

## When v7 gains storage (T18)

Any ticket that adds storage must land, before it can claim data compatibility:

- a versioned migration from v6 schema **5** to v7 schema **6**, with the seven
  fixtures (fresh, v5 full, v5 corrupt, v5 newer, v5 unknown field, v5
  truncated, v6 current);
- atomic writes (temp file + fsync + rename) and a preserved raw backup on
  `Unreadable`;
- `BlockedNewerSchema` behaviour for a stored schema newer than the app, with no
  write and the raw document untouched;
- a real `.mcbackup` export/import with verification and user confirmation.

Until that ships, v7 must not claim “v6 data preserved” anywhere, and the
`cluster_document` stays v6's alone.
