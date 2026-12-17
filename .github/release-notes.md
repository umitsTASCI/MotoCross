## MotoCross v__VERSION__ (`com.oemcluster.pro`) — Hybrid Rust + Compose TFT Cockpit

**100% Offline (`INTERNET = 0`) · 400 Hz Rust Physics & Replay (`C-ABI v5`) · 48 kHz Procedural Engine Audio · 38 JNI Entry Points (`arm64-v8a`, `armeabi-v7a`, `x86_64`)**

---

### What's New in `v__VERSION__`

- **Interactive Ignition & 48 kHz Procedural Exhaust Audio (`motocross-audio`):** Custom triple-clamp key cylinder (`LOCK → OFF → IGN → START`), 6-lamp self-test, mechanical haptics, and lock-free Rust mono float PCM synthesis across 8 firing layouts streamed through Android `AudioTrack`.
- **400 Hz Simulation Workbench & Replay (`motocross-sim`, `MC_API_VERSION = 5`):** 14 `mc_sim_*` C-ABI and JNI endpoints powering live throttle/brake/lean controls, 6 deterministic macros, `0.5x–4x` seekable `ReplayPlayer`, What-If gearing/tire solver, Road Dyno curve, and guided calibration wizards.
- **5-Mode Glove-Friendly TFT HMI:** `SÜRÜŞ`, `GARAJ`, `MOTOR`, `STÜDYO`, `SİSTEM` with `>= 56 dp` touch targets, tabular numerals (`tnum`), 7 palettes (Daylight LCD, OLED Night, Night Vision, Colorblind-safe), 10 languages including Arabic RTL, physical handlebar keys, cold-engine virtual redline, offline SAF GPX Turn-by-Turn & blind-corner radar, and an Emergency ICE Card.
- **Custom Studio Pro & Multi-Bike Garage:** 403-entry catalog (`307 OEM + 96 custom`), A/B Fidelity Inspector, 19-layer `800%` zoom designer with 200-step undo, and `.mcgauge`/`.mcbackup` SAF portability.
- **Dynamic `wgpu` Surface JNI Bridge:** `libmotocross_jni.so` exports 38 JNI entry points including `nativeWarmUp`, `nativeIsReady`, `nativeSetGaugeSkin`, and `nativePushTelemetry`.

### Previous Highlights (`v6.0.1` / `v5.11.0`)

- Dual-engine Shadow Mode and golden 400 Hz replay parity (`0` differing cells across 24,000 steps / 600 CSV rows).
- Explicit `-Wl,-soname,libmotocross_ffi.so` and `-Wl,-soname,libmotocross_jni.so` ELF `SONAME` verification across all three ABIs.
- Honest `ADR-0001` fidelity accounting (`PARITY.md` & `docs/adr/ADR-0001-fidelity-gate-reinterpretation.md`).
