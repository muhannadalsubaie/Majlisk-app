# «مجلسك» (Majlisak) Bowling Specification — All Decisions

## 1. Identity and scene
- A game inside the «مجلسك» app (the app interface is already finished; there
  is no start menu here).
- A luxurious dark hall; subtle glowing gold «مجلسك» neon distributed on the
  walls (right/left/behind the pins/seating wall); interior score screens
  carrying the name.
- Sofas and a majlis table with coffee cups, a dallah coffee pot, and dates
  behind the lane.
- Turn start in first-person view with no character and no hand: the camera
  is seated in front of the table and logo, rises, walks around the table,
  and ends behind a ball centred on the lane (`turn_intro_pov`, 5.6 seconds).
- Very high realism in the style of Bowling King in shape and design.

## 2. Gameplay logic
- Classic 10 frames only. No statistics/leaderboards/achievements.
- 2–4 players in any mix of real players and bots, even 1 real player
  against bots. Turns rotate gradually, player by player, then the next
  frame.
- Everyone watches every throw live and in full: the camera always follows
  the ball from a distance and above the lane. The seat-to-lane camera move
  is only for the player whose turn it is; during another player's turn the
  camera is fixed, elevated on the lane.
- 0.35x slow-motion replay only for strong throws: strike, spare, or 8 or
  more pins (adjustable, skippable by touch).
- Before throwing: move the ball right/left on the start line. Sighted
  players: flick/swipe whose speed = ball speed and direction = deviation,
  with spin from the curvature of the swipe.
- Strict realistic physics: ball 6.35 kg, pin 1.55 kg, lane 1.054 m wide,
  head pin at 18.288 m, lane oil (low friction in the centre/front, rising
  at the edges and after 12 m), side gutters, no arcade assists at all.
- Real-player disconnect: an automatic 3-minute window, then a bot takes
  their place; reconnecting within the window continues as a real player.

## 3. Online play and identical results (iPhone + Android)
- Voice chat, servers, and coins already exist in the app; the package
  contains only the interfaces and messages, with no network layer.
- Hard requirement: the same throw = the same result on iPhone and Android
  at the same time. Design (`code/include/majlisak/bowling/NetProtocol.h`):
  1. Input quantization: throw parameters are integers (mm / milli-degree /
     per-mille), and tilt is in milli-radians stamped with the simulation
     step number.
  2. Fixed 1/120 s physics step with a time accumulator, independent of
     60/120 fps rendering.
  3. Jolt in `CROSS_PLATFORM_DETERMINISTIC` mode + the same version and
     the same definitions on both platforms + precise floating point
     (`-ffp-contract=off`, no fast-math). CMake option:
     `MAJLISAK_JOLT_DETERMINISTIC`.
  4. The server is the referee: `ThrowCommand` from the client, validation
     (checksum, sequence, correct player, legal parameters), broadcast of
     the quantized `ThrowAccepted`, `BallSnapshot` correction snapshots,
     and the official `ThrowResult`. Clients simulate locally for immediate
     display and apply snapshots to correct any drift.

## 4. Accessibility and realistic spatial audio
- Blind players: double-tap to arm (announcement + haptics + tone, ball
  centred), then swipe to throw using the same equation as sighted
  players. Moving the ball on the start line is announced in centimetres
  right/left of centre.
- Tilting the device right/left after release steers the ball while it
  rolls. Sensitivity is automatic medium (natural-posture calibration,
  ~2° deadzone, smoothing, maximum limit) — there is no manual setting for
  sensitivity or haptics. Volume and effects levels come from the app
  settings (`AudioLevels`).
- Full screen reader in three languages (Arabic/English/French): turn,
  aiming, remaining pins left/centre/right, result, score, replay,
  disconnect/bot takeover, theme/ball change, end of game.
- Realistic 3D spatial audio (`SpatialAudio.h/.cpp`):
  - HRTF: equal-power panning + head shadow (the far ear is quieter) +
    interaural time difference (ITD) up to 0.7 ms using the Woodworth model.
  - Distance: inverse attenuation with a 2.2 m reference distance + air
    absorption (lowpass cutoff falls with distance, so the pin area sounds
    naturally darker).
  - Majlis hall reverb: wet level from 0.12 nearby to 0.45 at the pins,
    decay ~1.8 seconds (a furnished hall, not a cave), so cues remain
    localisable.
  - Light Doppler: 35% of the physical effect, clamped to 0.92–1.08.
  - Occlusion: sounds behind the pin area are muffled (lowpass ×0.45,
    gain ×0.8).
  - Centre cue tone for blind players: 880 Hz at centre falling to 440 Hz
    at the gutter.
  - Implementation: iOS via `AVAudioEnvironmentNode` in HRTF mode + hall
    reverb; Android via `Spatializer` (API 32+) where available, otherwise
    a stereo fallback using the ear gains and filters from the core (works
    from Android 7).
- Procedurally generated sounds in `audio/` (15 WAV files at 44.1 kHz):
  roll, light/normal/heavy pin crash, gutter, strike/spare, ready/centre/
  turn cues, majlis ambience, music, release, pin settling.

## 5. Fixed screen and anchored layout (no scrolling)
- Portrait on all devices: Samsung/Android phones, tablets, iPhone, iPad,
  foldables. The screen is completely fixed: no scrolling and no up/down
  browser-like movement, and every button is anchored exactly in place on
  every screen size.
- Adaptation is only via: camera FOV by aspect ratio, anchors in dp, safe
  areas (notch/punch-hole/home indicator), and clamped DPI scaling.
  Elements never change their anchor, order, or relative positions; what
  grows/shrinks is the 3D scene space between the fixed bars.
- Bridge guidance: lock portrait (iOS:
  `supportedInterfaceOrientations = .portrait` and no UIScrollView around
  the game; Android: `screenOrientation="portrait"` and
  `overScrollMode=NEVER` and no ScrollView). Implemented in
  `FixedLayout.h/.cpp` and automatically tested.

Anchor table (dp; offset inward from the anchored edge):

| Element | Anchor | X offset | Y offset | Size (dp) |
|---|---|---:|---:|---|
| pause_button | top-start | 16 | 12 | 48×48 |
| score_bar | top-centre | 0 | 12 | 220×56 |
| voice_button | top-end | 16 | 12 | 48×48 |
| turn_banner | top-centre | 0 | 76 | 260×40 |
| theme_button | bottom-start | 16 | 20 | 64×64 |
| ball_button | bottom-end | 16 | 20 | 64×64 |
| throw_hint | bottom-centre | 0 | 24 | 240×44 |
| replay_skip | bottom-centre | 0 | 84 | 160×48 |
| aim_indicator | bottom-centre | 0 | 140 | 200×36 |

Camera FOV adaptation by aspect ratio (same scene, fixed buttons):

| Device | Aspect (width/height) | Vertical FOV | Horizontal FOV |
|---|---:|---:|---:|
| Phone 19.5:9 | 0.462 | 57.9° | 28.7° |
| Phone 16:9 | 0.562 | 54.1° | 32.0° |
| Tablet/iPad 4:3 portrait | 0.750 | 48.9° | 37.6° |
| Foldable, open | 0.833 | 47.1° | 39.9° |

## 6. Devices, performance, and textures
- Minimum versions match the current app: Android 7.0+ (`minSdk 24`) and
  iOS 16+; bowling runs inside the same app and must not raise the minimum
  or cut off current players.
- Filament rendering: Metal on iPhone/iPad; Vulkan on Android where
  supported, otherwise OpenGL ES 3.0 (Filament selects). Jolt physics.
  C++ core, with Swift/Kotlin as a bridge only, built from scratch.
- Automatic performance by device power: 120 fps if the display and device
  support it, otherwise a fixed 60. Quality tiers Low/Medium/High/Ultra:
  512 textures for weak devices and 1024 for others,
  reflections/soft shadows/bloom disabled progressively, and dynamic
  render scale 0.65–1.0.
- Texture depth is documented and automatically verified
  (`docs/texture_verification.json`): every theme and ball has a complete
  1024 PBR set (baseColor/normal/roughness/metallic + emissive for neon
  and screens); tangent-space normal maps in the OpenGL convention (green
  up) with a mean near (0.5, 0.5, 1.0); data maps near-grayscale;
  baseColor/emissive in sRGB space and the rest linear. 512 variants
  mirror the same paths in `assets/textures_512/`.
- Display compatibility is automatically tested at 19.5:9, 16:9, 4:3, and
  foldable aspect ratios: elements inside the safe area, corners fixed,
  buttons touchable.

## 7. Themes, balls, and economy
- 4 complete hall themes (lane/walls/sofas/neon/carpet/trim/screens/
  lighting change together): Royal Gold (free), Red Sea (free), Violet
  Nights (coins), Desert Sands (coins).
- 16 balls completely independent of theme: Black Gold Marble and Royal
  Galaxy free, the rest for coins (placeholder prices 300–600; themes 800;
  tuned from the server). Changing the theme does not change the ball and
  vice versa, and each player has their own ball.
- The unlock interface `IUnlockStore` connects to the app wallet; without
  it, only free content is available.

## 8. Integration checklist for your engine
1. Link the C++ core (`code/`) into your engine; enable
   `MAJLISAK_WITH_FILAMENT` and `MAJLISAK_WITH_JOLT` and link your
   libraries at the `INTEGRATE:` points.
2. Build Jolt with `CROSS_PLATFORM_DETERMINISTIC`, the same version and
   definitions on iOS and Android, and precise floating point throughout
   the build.
3. Load `assets/models/majlisak_hall.glb` with gltfio, play
   `turn_intro_pov`, and wire up theme/ball material swapping (1024 or 512
   according to `DisplayProfile.textureSize`).
4. Connect the Swift/Kotlin bridge: touch/sensors/haptics/screen
   reader/audio, portrait lock and scroll prevention, and reporting of
   display size, safe areas, and refresh rate.
5. Connect the sync events to your server: server validation, broadcast of
   the quantized throw, snapshots, and result, plus the 3-minute
   disconnect window followed by bot takeover.
6. Connect `IUnlockStore` to the coin wallet, `AudioLevels` to the audio
   settings, and the app language (ar/en/fr) to
   `majlisak_set_language_code`.
7. Compress textures to KTX2/ASTC before release, and test on the weakest
   supported device (Android 7) and on a 120 Hz device.

## 9. Explicit limitations
- Filament/Jolt were not compiled here because the libraries were not
  available; small API adjustments may be needed for your versions.
- No server code, wallet, or voice chat (these already exist in your app).
- Sounds are procedurally generated, not studio recordings; the scene was
  not rendered inside Filament here (structural verification, textures, and
  previews only).
