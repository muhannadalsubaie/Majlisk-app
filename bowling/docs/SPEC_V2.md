# «مجلسك» Bowling — Spec v2 (2026-12-13)

## Versions pinned (latest stable, verified on official GitHub 2026-12-13)
- Google Filament **v1.81.2** (latest release)
- Jolt Physics **v5.7.0** (latest release), `CROSS_PLATFORM_DETERMINISTIC=ON`
- C++17 core, Swift (iOS 16+) + Kotlin (Android 7.0+/minSdk 24) bridges

## Lane / travel (Bowling King feel)
- Lane length foul line → head pin: **21.6 m** (`kLaneLengthM`), extended
  from regulation 18.288 m. No exact Bowling King dimensions are published;
  21.6 m + 7.6 m/s release gives **~3.15 s roll** (measured release→first
  pin contact in Jolt), long lane / far pins / chase camera like theirs,
  with real time to tilt-steer mid-roll.
- Full ball travel shown every throw, no cuts.
- Tilt steering: active while ball z ∈ [-2, -19] m, accel 0.45 m/s² at full
  tilt, medium automatic sensitivity, deadzone+smoothing. Demo: ball
  deviates left then right mid-roll with an on-screen tilt indicator.

## CameraDirector
- **My turn:** seated at majlis table, coffee cups foreground, «مجلسك» neon
  far ahead → camera rises, 3D angle shot of the lanes → close behind the
  centred ball (0.78 m high, ~1.95 m back) for precise aiming → after
  release follows behind ball keeping it centred (3.4 m back).
- **Spectator:** NO table/sofa intro; camera directly on the lanes watching
  the throw, still following the ball.
- Slow-motion replay (0.35×) only for strong throws (strike/spare/8+).

## Themes (whole hall changes; ball independent)
1. Dark lane (royal gold, dark glossy lane, gold neon reflections)
2. Violet Nights (purple neon/sofas, darker lane)
3. Desert Sands (bright warm) — plus Red Sea in assets
Ball colour/pattern is a separate independent choice; 2 balls + 2 themes
free, rest by coins. Players only in top score strip; mic/chat fixed.

## Graphics (max quality, tiers automatic)
- Hero textures 2048 (lane/ball/pins), 4096 on flagship where visible;
  standard 2048, weak devices 1024/512.
- Procedural prefiltered IBL cubemap in code (no cmgen dependency) +
  clearcoat lane/ball → neon/light streak reflections on polished lane.
- ACES + saturation/vibrance grading, bloom, GTAO, PCF shadows, MSAA 4×+FXAA;
  SSR + DOF on high tier. 120 fps where supported else 60, dynamic
  resolution/quality tiers. Portrait all devices, fixed anchored UI.

## Audio (48 kHz)
- Physics-event-driven (Jolt contacts): modal wooden pin clatter
  (pin-pin/deck/wall-cushion), settling/sliding pins, speed-dependent
  rolling rumble, gutter resonance, hall reverb, HRTF-style ILD/ITD spatial.
- No cartoon whoosh/whistle (removed; narrowband crash energy 0.39–0.51 →
  0.16–0.20). Peak −1 dBFS, no clipping.
- Layered real CC0 recordings (Freesound strike/pin-crash/rolling) —
  see `renderer/external/SOURCES.md` for source+licence of every file.
  Note: Freesound lossless WAVs need a free login; HQ previews included.

## Benchmark vs Bowling King (original majlis identity, no copied assets)
| Aspect | Bowling King | «مجلسك» v2 |
|---|---|---|
| Lane gloss/reflections | polished, streaks | clearcoat + IBL streaks ✓ |
| Ball foreground/gloss | large glossy swirl | close aim cam, glossy ball ✓ |
| Themed environment | pirate/neon halls | dark/violet/desert majlis halls ✓ |
| Camera | chase behind ball | close follow, centred ✓ |
| Roll duration | long, steerable | 3.15 s, tilt window ✓ |
| Pin audio weight | layered crash | modal + real CC0 crash ✓ |
| Identity | generic | sadu/dallah/gold neon/Arabic ✓ |
