# M1 pilot baseline — 12 gauges, reference availability + first measurements

Date: 2026-12-15
Branch: `v7-hybrid`
Context: T05 BMW gate decision (photographic tier SSIM ≥ 0.90 with
homography). Question: is BMW the worst case among the 12 pilots?

## Reference acquisition (per pilot)

Press-page harvest: og:image first, then up to 10 in-article images
screened by OCR text/digit density, then a dark-fraction discriminator
(TFT frames are dark-dominated; the verified BMW frame measures
dark=0.718). Images live in `%TEMP%\opencode\oem\`, never committed.

| Pilot | catalogIndex | Reference acquired | Type | Dark frac |
| --- | ---: | --- | --- | ---: |
| bmw_s1000rr_k67 | 46 | yes (T03, sha verified) | flat graphic 2236x1170 | 0.718 |
| ducati_panigale_v4_evo | 55 | yes `*_frame.jpg` 1620x1080 | cockpit photo | 0.755 |
| triumph_street_triple_765_rs | 79 | yes `*_frame.jpg` 1024x661 | cockpit photo | 0.904 |
| aprilia_rsv4_factory | 74 | hero shots only | ride-by photo w/ caption | 0.184 |
| honda_cbr1000rrr_sp | 24 | hero shots only | on-board wide shot | 0.381 |
| ktm_390_duke_gen3 | 2 | hero shots only | bike photo, dash partial | 0.445 |
| suzuki_hayabusa_gen3 | 65 | hero shots only | caption overlay shot | 0.419 |
| yamaha_tenere_700_raid | 23 | hero shots only | ride shot | 0.216 |
| kawasaki_zx10r_2021 | 34 | no frame candidate | — | — |
| yamaha_yzf_r1 | 11 | no frame candidate | — | — |
| bmw_r1300gs | 50 | none | manuals only, no press photo source | — |
| bmw_r_ninet | 53 | none | manuals only, no press photo source | — |

## Renders

All 12 v6 renders captured on the emulator via `ClusterAuditActivity`
(`--ei index N`, shots pulled per launch; debug manifest now exports the
activity for automation — debug builds only). Captures in `captures/`
(2400x1080, audit telemetry: speed 87, rpm 62% of redline).

## Measurements (full-frame stretch protocol, no quads recorded)

| Pilot | Render | SSIM | ΔE76 mean | p95 | Verdict |
| --- | --- | ---: | ---: | ---: | --- |
| bmw_s1000rr_k67 | v7 iter3 (T05) | 0.7232 | 8.46 | 58.73 | FAIL vs 0.90 |
| bmw_s1000rr_k67 | v6 capture (T03) | 0.5240 | 22.74 | 91.87 | FAIL |
| ducati_panigale_v4_evo | v6 capture | 0.1899 | 73.37 | 93.83 | FAIL (photo, no quad) |
| triumph_street_triple_765_rs | v6 capture | 0.1765 | 80.36 | 93.57 | FAIL (photo, no quad) |
| other 9 pilots | v6 captures exist | — | — | — | NOT MEASURED (no frame-grade ref) |

## Answer to the gate question

BMW is **not** the worst case — it is the only pilot measured under the
flat-graphics protocol. Photo pilots score ~0.18 with full-frame stretch
because the comparison itself is invalid without homography quads, and
no quad exists for any pilot. The 0.90 photographic gate cannot even be
evaluated for 9 of 12 pilots today: the reference desk (quad-rectified
frame images) does not exist yet. That desk, not renderer tweaks, is the
blocker for a meaningful A-tier count.
