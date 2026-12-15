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

## Next M2 steps

1. Studio capture path (96 presets) — extend audit activity or drive
   the garage UI; then re-run coverage.
2. Reference-desk acquisition per pilot class (quads for photos) —
   separate workstream per ADR-0001.
3. v7 renderer porting per gauge family (replaces v6 baseline renders
   family by family, each with its own fidelity row).
