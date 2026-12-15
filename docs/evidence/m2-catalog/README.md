# M2 catalog baseline — step 1: OEM capture completeness

Date: 2026-12-15
Branch: `v7-hybrid`
Gate frame: ADR-0001 (ÖLÇÜLDÜ coverage = zero unrecorded gauges)

## Method

One `ClusterAuditActivity` launch (no `index` extra) iterates all
307 OEM specs + 4 audit customs and captures each to
`<modelNumber>.jpg` (2400x1080, audit telemetry). `done.txt` terminated
the loop after ~100 s. 319 JPGs pulled (39 MB); the images themselves
are **not committed** — per-file SHA-256 lives in `coverage.csv`, and
the renders are deterministic and reproducible from the audit activity.
Local copy: `%TEMP%\opencode\m2-captures-full\shots\`.

## Results (`coverage.csv`, 403 rows)

| Kind | Count | Baseline render captured |
| --- | ---: | ---: |
| OEM | 307 | **307 / 307** (modelNumbers 1–307, zero missing) |
| Studio (custom presets) | 96 | 0 — audit activity does not render studio presets; capture path pending (garage UI automation or audit extension) |
| Pilot subset | 12 | all 12 captured; measured: BMW flat (0.7232), Ducati/Triumph photo-diagnostic (no quad) |

Extra shots 308–315 and 1000–1003 are the activity's 4 audit-extras
rendered under multiple model numbers — not catalog entries.

## ÖLÇÜLDÜ status after step 1

- Recorded with baseline render: 307 OEM.
- Recorded without baseline render: 96 studio (explicit pending path).
- Unrecorded: **0** in the ADR-0001 sense (every row has a status);
  renders pending for studio only.

## Step 2 (2026-12-15): studio capture path

`ClusterAuditActivity --ei studio 1` decodes the 96 custom specs from
the debug-asset catalog (`data/catalog/v7-catalog.json` via the debug
source set) to `CustomGaugeConfig`, renders each through the same
capture loop, and writes `studio-map.txt` (modelNumber → entry, plus
decode failures). Images live in `%TEMP%\opencode\m2-studio-shots3\`
(61 JPGs, hashes in `coverage.csv`).

| Kind | Count | Captured | Failed (recorded) |
| --- | ---: | ---: | ---: |
| Studio presets | 96 | **61** | **35** |

All 35 failures are branch-only `CustomGaugeForm` values exported from
v6-studio-expand (`DUAL_TRACK`, `TICK_FAN`, `DUAL_ARC`,
`SEGMENT_LADDER`, `TWIN_POD`, `QUARTER_ARC`, `FULL_RING`,
`SECTOR_PIE`, …) that this tree's enum does not contain. They are
recorded per-row in `coverage.csv` (`DECODE_FAILED:…`), not silently
dropped. Widget enums unknown to this tree (e.g. `GPS_SPEED_AGE`) are
filtered before decode.

ÖLÇÜLDÜ status after step 2: **403 / 403 recorded** — 368 with baseline
renders (307 OEM + 61 studio), 35 studio decode-failed with reasons.

## Next M2 steps

1. Reference-desk acquisition per pilot class (quads for photos) —
   separate workstream per ADR-0001.
2. Port the 8 branch-only forms (or re-export the 35 presets onto
   existing forms) to close the studio decode gap.
3. v7 renderer porting per gauge family (replaces v6 baseline renders
   family by family, each with its own fidelity row).
