MotoCross v7 - T08 RACE PRO 1 reference desk
============================================================
Date: 2026-12-13
Target: bmw_s1000rr_k67 / race_pro_1
Gate: SSIM >= 0.90, CIE76 dE mean <= 12 (Tier A)
Verdict: NOT_FOUND - no clean/flat OEM source that can genuinely pass the gate

1. Question
-----------
The T06 render was measured against an angled OEM cockpit photo and closed at
FAIL 0.451164 / 21.8904 / 59.7509 (SSIM / dE mean / dE p95). The T08 desk was
asked one question:

  Is there a public OEM RACE PRO 1 image that is clean and flat enough to be a
  gate-capable reference (SSIM >= 0.90 and dE mean <= 12)?

"Clean/flat" here means a screen-plane image with no camera perspective,
no moire, no reflections, no occlusion, and no annotation: a digital screen
render or a true straight-on screen capture. A photo of a screen is not flat
even when the camera is nearly frontal, because the photo adds its own blur,
chromatic fringing, moire and non-uniform illumination.

2. Result
---------
No such source exists in the public OEM material checked. The only two images
that actually show RACE PRO 1 are cockpit photos:

  a) HMI Gallery 2023, 1600x900, angled photo (the current T06 reference).
  b) BMW 2024 model page, 1920x1080, near-frontal marketing photo.

The only clean digital OEM TFT asset found is the RACE bar screen (T03), not
RACE PRO 1. The 2018 BMW PressClub instrument-panel set does not contain
RACE PRO 1: it contains the RACE bar, the RACE bar with lap/lean, the analog
RACE PRO 2 / Sport 2 screen with LAP/BEST, and the start animation. The
Rider's Manual illustration is a 404x274 annotated schematic, not a screen
capture.

3. RACE PRO 1 candidates
------------------------
A. HMI Gallery 2023 - angled OEM cockpit photo (current T06 reference)
   URL     https://www.hmi.gallery/wp-content/uploads/2023/08/bmw-s1000rr-race-pro-one.jpg
   SHA-256 dab504efcaaf3ff706ecde5af191f3334cdc0a9317e24b0e0ae1a4d6597a2871
   Bytes   155,332
   Pixels  1600x900
   Screen  RACE PRO 1; round analog tach, DTC scale, lean arc, brake ladder,
           gear N, trip 5.5 km, clock 10:30
   Result  REJECTED for the gate. Angled cockpit photo. The T06 quad was
           rectified with the printed BRAKE box and measured:
           FAIL 0.451164 / 21.8904 / 59.7509. The photo-limited ceiling is
           0.6013 / 17.638 even after histogram matching and Gaussian sigma 3.
           Evidence: docs/evidence/t06/inputs.txt.

B. BMW 2024 model page - near-frontal OEM marketing photo
   URL     https://www.bmwmotorcycles.com/content/dam/bmwmotorradnsc/common/images/models/sport/s1000rr/2024/mediacopy/nsc-s1000rr-P0N3H-mediacopy-02.jpg.asset.1729069227897.jpg
   Source  1920x1080 JPEG, 356,572 B (served .asset rendition)
   Local   bmw_mediacopy_02.png, 1920x1080, 4,045,356 B (canvas PNG of the
           source JPEG; not committed)
   SHA-256 fb39da6d424dca9c2a01d74f439aa9b7508f8a306669055fabd1caf2fb90598a
   Screen  RACE PRO 1; 0 km/h, TOTAL 62 km, 11:50, brake 12/8/4, gear N,
           round analog tach, DTC scale, brake ladder
   Result  REJECTED for the gate. It is the best available near-frontal OEM
           photo, but it is still a photo: the lit screen is only about 700 px
           wide in the 1920x1080 frame (the gate comparison grid is 1101x578),
           the handlebar clamp crosses the bottom centre of the screen and
           covers part of the lower dial, and the UI text shows chromatic
           fringing and camera blur. A 0.90 SSIM reference cannot be built
           from it without inventing pixels. Kept as a visual cross-check
           source, not as a T06 reference.

C. BMW Rider's Manual (US, 05/2022), page 152 illustration
   Source  PDF s1000rr_us_0522.pdf, page 152, extracted p152_0.jpg
   SHA-256 8fa8a87bf96767934b03efb69124eb491fce3d1d5ec5899326a903b381b8cbcc
   Bytes   77,665
   Pixels  404x274
   Screen  Sport 1 (RACE PRO 1) layout with numbered callouts
   Result  REJECTED. Annotated schematic, 404x274, not a screen capture; it
           cannot be a pixel reference for the TFT.

4. Same-family screens, not RACE PRO 1
---------------------------------------
BMW PressClub 2018 instrument-panel set, IDs P90327372-P90327375. The
official pages redirect to newsroom.bmwgroup.com and the detail pages are
gone; the files below are the 1020x680 re-encodes served by the ibike.com.hk
mirror. The official HighRes files are 3.3-4.55 MB, but their screen identity
is already clear from the mirror copies.

  P90327372  RACE bar screen (bar tach)
             http://www.ibike.com.hk/01_bike_report/19/bmw/s1000rr/slides/P90327372-highRes.jpg
             SHA-256 1818e6fb36108573bd676040b5febc55d9a26a2aecb9d89659cad36c88879606
             66,696 B, 1020x680
  P90327373  RACE bar with DTC, lap and lean
             http://www.ibike.com.hk/01_bike_report/19/bmw/s1000rr/slides/P90327373-highRes.jpg
             SHA-256 1891249feebf4903510bc2fc0b5d33b6fb3e2abb7a998eb3f1069b9b06bf37ec
             72,271 B, 1020x680
  P90327374  analog tach + DTC + LAP/BEST = RACE PRO 2 / Sport 2
             http://www.ibike.com.hk/01_bike_report/19/bmw/s1000rr/slides/P90327374-highRes.jpg
             SHA-256 7745fb3d99f654b14ff9ad7fa8e0a9c6aa883d236381d3b1e73caf5600462980
             74,109 B, 1020x680
  P90327375  start-up animation (RR logo)
             http://www.ibike.com.hk/01_bike_report/19/bmw/s1000rr/slides/P90327375-highRes.jpg
             SHA-256 e63abb985ccd360ff4414ab4b5383c7dbf2a452ef0af2d3b2dd5e27b3438809d
             68,558 B, 1020x680

Result: none of these four is RACE PRO 1. P90327374 is the closest analog
screen, but it is RACE PRO 2 / Sport 2 (analog tach + LAP/BEST, no brake
ladder, no lean MAX), and it is a photo.

2019 paultan gallery, image 6:
  URL     https://paultan.org/image/2018/11/BMW-S1000RR-2019-6-1200x800.jpg
  SHA-256 474861a92864be561e52c7375c88330b9fa479546879c3cc1219bc1031a80d6a
  Bytes   86,634
  Pixels  1200x800
  Screen  Sport 2 / RACE PRO 2: analog tach + DTC + LAP/BEST
  Result  REJECTED. Different screen and a photo.

BMW PressClub 2023 S1000RR kit (09/2022):
  P90479696  RACE PRO 3 bar-tach cockpit photo, 203 km/h
             https://content.presspage.com/uploads/3228/f2b4b439-4368-430f-8988-c470d60398c2/P90479696_highRes_the-new-bmw-s-1000-r.jpg?10000
             SHA-256 e547dc1229b1d5d1a81f17c50e7201e10b847446a0ebf4648f33ed0bfd0d19ca
             6,026,288 B, 5120x2880
  P90479739  start-up animation
             https://content.presspage.com/uploads/3228/612122a3-ebb3-4b81-99ad-a6f47a2c0407/P90479739_highRes_the-new-bmw-s-1000-r.jpg?10000
             SHA-256 82e6f276ddb63432d3a1b88ae9fe1e5794dfe03b918cd310f08ed78ad1dc86de
             16,197,117 B, 7951x5304
  Result: the only screen-on photo in the 2023 kit is RACE PRO 3 (bar tach),
  not RACE PRO 1. The other screen image is the start animation.

HMI Gallery 2023 screen set:
  race-mode.jpg              RACE bar                     1600x900
    SHA-256 477c83b6e241278d992dd27a28d9d31f06333991bfc7755e3cc55a87da0217bb
  rev-counter.jpg            rev counter / bar            1600x900
    SHA-256 f53acc293953ecf679ce952ad50cdc60e3850964ba1ea5e9f17853c355c462cb
  lap-timer.jpg              bar + lap timer              1600x900
    SHA-256 c22e59f654caac8c63d84b5e93e59478b277dd97c509cce8755e1ec4315c9611
  race-pro-three.jpg         RACE PRO 3 bar               1600x900
    SHA-256 55859253aadb5b9141347729bbefb42a5321e6843db3f235293f0671342532fe
  start-screen.jpg           start animation              1600x900
    SHA-256 3a35240c2db2ed2c3d8a8ef95f64feea786c07cd175e27a9877cc4d74f036687
  race-mode-configurator.jpg menu/settings                1600x900
    SHA-256 1376ec2744ca1778a61992352c0fb6d649ec90b3ab3ff7bb38251d164a31c2a3
  race-pro-configurator.jpg  RACE PRO 1/2/3 settings menu 1600x900
    SHA-256 612ff46a95593751a35d7dd561a601f1654a7d11f8c668a5ef0089288e3fb192
  Result: photos of other screens or menu pages; not one flat RACE PRO 1
  screen render.

5. Clean digital asset, wrong screen
------------------------------------
HMI Gallery 2026 digital TFT asset:
  URL     https://www.hmi.gallery/wp-content/uploads/2026/07/bmw-s1000rr-tft-race-interface.png
  SHA-256 72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96
  Bytes   1,405,272
  Pixels  2236x1170
  Screen  RACE bar (T03), not RACE PRO 1
  Result  REJECTED for this task. This proves BMW-style clean digital screen
          renders exist, but the only public one found is the RACE bar.

6. Why the two RACE PRO 1 photos cannot pass
--------------------------------------------
The T06 ceiling study (docs/evidence/t06/inputs.txt) is the controlling
evidence. On the angled RACE PRO 1 photo, with the same SSIM window, C1 and
C2:

  Probe                              SSIM    dE76 mean / p95
  raw render                         0.4512  21.890 / 59.751
  per-channel histogram matching     0.5667  18.940 / 52.221
  + Gaussian sigma 2                 0.6012  17.686 / 40.549
  + Gaussian sigma 3                 0.6013  17.638 / 39.275
  reference shifted (1,1) px         0.8970  -
  reference blurred sigma 2          0.9023  -

Even the reference's own 1 px misalignment drops it to 0.8970, and a sigma 2
blur barely clears 0.90. The photo's noise, haze, bloom and moire are the
ceiling; a clean render cannot match them without adding non-OEM texture.
The 2024 near-frontal photo does not remove that ceiling: it is still a photo,
with lower screen resolution (about 700 px wide), a handlebar-clamp occlusion
and chromatic fringing. The 2018 PressClub and 2019 paultan photos are lower
resolution still, and they show other screens.

7. Search paths checked
-----------------------
- HMI Gallery WordPress media API:
  https://www.hmi.gallery/wp-json/wp/v2/media?search=s1000rr&per_page=100
  12 S1000RR assets; only one digital screen asset (the RACE bar).
- HMI Gallery 2023 screen set and 2026 update:
  https://www.hmi.gallery/hmi/bmw-s1000rr-interface
- BMW 2024/2027 S1000RR model page:
  https://www.bmwmotorcycles.com/en/models/sport/s1000rr.html
  mediacopy-01/02 (2024) and 03/04 (2027), plus the multigallery. Only
  mediacopy-02 shows the TFT (RACE PRO 1 photo); 01, 03 and 04 are body or
  action shots. A 1920x1620 contact sheet of 01/03/04 was checked:
  SHA-256 3cd495345f5fec6e88d95ca392ea909a0f09a3e0950e7c46b1705e3ff489f582.
- BMW PressClub 2018 S1000RR kit, IDs P90327372-P90327375, via the
  ibike.com.hk mirror (the official press.bmwgroup.com pages now redirect to
  newsroom.bmwgroup.com and the detail pages are gone).
- BMW PressClub 2023 S1000RR kit (09/2022), P90479694-P90479745, via the
  newsroom / content.presspage.com asset URLs.
- 2019 paultan S1000RR gallery, images 4/5/6 (bar, bar+lean, Sport 2).
- BMW Rider's Manual PDF s1000rr_us_0522.pdf, page 152.
- Yandex/Bing image search were captcha-limited or returned unrelated BMW
  cars; they produced no new candidate.

8. Impact
---------
- T06 remains status 2 (closed). No v7 PASS row is added.
- A = 0/403, B = 1/403 (one cluster, two screens), C = 0.
- The best near-frontal OEM RACE PRO 1 photo is recorded for provenance and a
  future visual cross-check, but it is not a gate-capable reference.
- No code, fixture or render change is made by this desk result.

9. Reproduction notes
---------------------
Reference images are not committed. The URLs, SHA-256, byte lengths and
pixel sizes above are the provenance. The 2024 BMW image was retrieved through
the in-app browser's same-origin fetch (the BMW CDN rejects direct curl from
this host) and saved through a canvas element; the source JPEG URL and the
local PNG SHA are both recorded. The 2018 PressClub mirror files are 1020x680
re-encodes, not the original HighRes files; that is enough to identify the
screens, and it is another reason they cannot be gate references.

10. 2026-12-14 follow-up - individual asset sweep
-------------------------------------------------
The desk was re-run as a one-by-one asset sweep. The verdict is unchanged:
NOT_FOUND.

10.1 BMW UK official assets
A. BMW UK 2023 cockpit photo (mediacopy-02)
   URL     https://www.bmw-motorrad.co.uk/content/dam/bmwmotorradnsc/common/images/models/sport/s1000rr/2022/mediacopy/s1000rr-P0N3H-mediacopy-02.jpg.asset.1663668101524.jpg
   SHA-256 B14B5775EF9D3EE29CCCB287C9F8E7B88AE984853B76AE4B7538E5E50CF2ED6A
   Bytes   427,366
   Pixels  1920x1080
   Screen  RACE PRO 1; 0 km/h, N, TOTAL 62 km, 11:50, DTC 0, brake ladder
   Result  REJECTED. This is the same candidate family as the 2024
           mediacopy-02 in section 3B: a photo-class cockpit frame with a
           lit screen only about 620-700 px wide, steering-stem occlusion at
           the bottom centre and reflections. The UK asset is a new URL/SHA,
           not a new reference class.

B. BMW UK 2018 "TFT display" gallery image
   URL     https://www.bmw-motorrad.co.uk/content/dam/bmwmotorradnsc/common/images/models/sport/s1000rr/2018/multigallery/3_desktop_1920x1080_s1000rr.jpg.asset.1539344030107.jpg
   SHA-256 5FEF30C02753EB303A0087C21583930DA80944FA6EBD37197710FA50159C686E
   Bytes   198,715
   Pixels  1920x1080
   Screen  RACE bar (bar tach), not RACE PRO 1
   Result  REJECTED. Angled cockpit photo of the wrong screen. The 2021 UK
           model page also links this 2018 asset as its 6.5-inch TFT image.

10.2 Rider's Manual editions
The 2021 (S_0E21_RM_0421_01.pdf) and 2024 (S_0P21_RM_0724_01.pdf) manuals
were checked against the 2022 US edition in section 3C. All three embed the
same 404x274 annotated Sport 1 screenshot (separate JPEG encodings); no
higher-resolution or unannotated edition was found. The 2024 PDF page 148 (printed page 142) is titled
"SPORT 1 DISPLAY" and carries the same staged values: 203 km/h, gear 5,
DTC -3, 10 RPM x1000, lean 48/MAX 51, brake 4/12 m/s2, range 245 km, clock
20:35. Both PDFs are served from
https://manuals.bmw-motorrad.com/manuals/BA-Extern/IN/BA-INTERNET-COM/PDF/.

  2021 PDF   8,267,240 B  SHA-256 D97B96245C776894959D87E206D7FEB5F64BA11DD875057D8EE8444517D63081
  2021 image   107,639 B  SHA-256 8CDDB936486EDAA9D2A7742418F783AAD1952F0ABD5BC95ED25650DBD078D20F
  2024 PDF   5,718,591 B  SHA-256 EDD2733D78754D5CCD9AE6B223C0C382E919AB0DCC1A1A793E7FFA8B024E3C43
  2024 image   104,804 B  SHA-256 3051A166673A39B4953A2C8143B9C4024659DEF2FE4CD56ADA73B7D8BDA77D5D

Callout measurement (no fidelity run): the blue annotation mask covers
5,344 px = 4.83% of the 2021 image and 4,961 px = 4.48% of the 2024 image.
Callouts 1-9 cross the speed digits (203), the DTC scale, the range/gear
block, the brake ladder, the lean/MAX readout and the RPM label. Masking
them would remove the exact UI regions the gate measures, so a new quad or
a matching fixture would still measure the annotations, not the TFT. No T06
rerun was made; the image cannot be a gate-capable reference.

10.3 Full 2019 press gallery
The full ibike.com.hk 2019 S1000RR gallery was checked: 49 available files
(P90327336-P90327393 with gaps, plus P90327820-P90327826); 12 listed IDs
return 404. The early 18 files are action, studio, engine and frame shots
with no TFT. The later 31 files contain the TFT screen set, still only:
  P90327372  RACE bar
  P90327373  RACE + DTC/lap/lean
  P90327374  RACE PRO 2 / Sport 2 (analog + LAP/BEST)
  P90327375  start animation
No RACE PRO 1 image exists in the gallery. The extra IDs are detail, parts
and action photos.

10.4 Access-blocked and non-image sources
- BMW Motorrad Canada 2020 brochure:
  https://www.bmw-motorrad.ca/content/dam/bmwmotorradnsc/marketCA/bmw-motorrad_ca/ca_en/modelbrochures/2020_brochures/2020_S1000RR_CAE.pdf
  Direct curl (also -k, --http1.1, --tlsv1.2): no bytes.
  allorigins: no response; codetabs: "error code: 521"; corsproxy: no
  response; thingproxy: no response.
  In-app browser: net::ERR_ABORTED.
  Google Docs viewer: no preview.
  No image was obtained; this is not evidence for or against the gate.
- BMW support article "What are the differences between the different screens
  on the TFT display?" (S 1000 RR 2023, Core Ride screens):
  https://support.bmw-motorrad.com/s/article/S-1000-RR-2023-TFT-Display-Core-Ride-Screens-EgOQq
  The rendered article has no screen images and no attachments; it is
  text-only.

10.5 Verdict
Unchanged. The only public RACE PRO 1 images are two cockpit-photo families
(HMI 2023 and BMW 2024/UK 2023) and the 404x274 annotated manual screenshot.
There is still no clean/flat OEM RACE PRO 1 source that can pass SSIM >= 0.90
and dE mean <= 12. T06 remains status 2; no v7 PASS row; A 0/403, B 1/403,
C 0.
