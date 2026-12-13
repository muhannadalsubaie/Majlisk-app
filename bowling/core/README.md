# «مجلسك» (Majlisak) Bowling — Code (Complete Package)

> This package is the complete release: bots, 3-minute disconnect handling
> followed by a bot takeover, deterministic online play with the same
> result on iPhone and Android, three languages (Arabic / English /
> French), a fixed anchored screen with no scrolling, realistic spatial
> audio, and an economy with 2 balls and 2 themes free. The full
> specification is in `../docs/SPEC.md` and the starting point is
> `../README.md`. New modules: `Localization`, `Bot`, `Connection`,
> `NetProtocol`, `DisplayProfile`, `FixedLayout`, `Economy`. Code comments
> are in English.

A clean C++17 game core with no external dependencies, ready-made
integration adapters for Filament (rendering) and Jolt (physics), and thin
Swift/Kotlin bridges. Scene used: `majlisak_hall.glb` from the asset
package (lanes, sofas and seating, gold «مجلسك» neon distributed on the
walls, score screens).

Pinned library versions: **Google Filament v1.81.2** and **Jolt Physics
v5.7.0** (Jolt built with `CROSS_PLATFORM_DETERMINISTIC=ON`; see
`../docs/SPEC_V2.md`).

## Architecture

```
include/majlisak/bowling/
  Config.h          All constants and values (dimensions, timing, colours, glow, sensitivity)
  Types.h           Core types, game states, events, pin positions
  Scoring.h         Full scoring: 10 frames, strike/spare, 10th frame
  Game.h            State machine, turn logic, multiplayer, events
  CameraPath.h      First-person camera path for the start of a turn
  CameraDirector.h  Camera logic: local / spectator / ball-follow / replay
  Replay.h          Throw recording and slow-motion replay
  Input.h           Converts swipe/flick into ball speed, deviation, and spin
  AccessibleThrow.h Blind-player throw: double-tap to arm, then swipe to throw
  MotionInput.h     Device-tilt steering of the ball while it rolls
  SpatialAudio.h    Spatial audio: pan/gain/pitch computed in the core
  Accessibility.h   Haptic patterns + screen-reader announcements
  Theme.h           Complete design themes (see themes.json)
  Physics.h         Physics interface + deterministic fallback simulation for tests
  Renderer.h        Renderer interface (the core does not know Filament)
  Bridge.h          C interface for Swift/Kotlin
src/                Full core implementation (real logic, no placeholders)
adapters/filament/  Filament adapter skeleton (behind MAJLISAK_WITH_FILAMENT)
adapters/jolt/      Jolt adapter skeleton (behind MAJLISAK_WITH_JOLT)
bridge/swift/       iOS bridge: touch, CoreMotion, CoreHaptics, VoiceOver, spatial audio
bridge/kotlin/      Android bridge: touch, SensorManager, vibration, TalkBack, spatial audio
tests/              assert-based tests, no external framework
themes.json         Mirror of the core theme registry for the asset package
```

## Multiplayer and turn flow

The game is for **2 to 4 players** (`GameMode::Multiplayer`, the default),
and turns proceed gradually: player 1, then 2, then 3, then 4, then the
next frame. Each player has their own score and their **own ball**
(colour/pattern independent of the theme and of the other players).
An invalid count (1 player or 5 players in multiplayer mode) is rejected
with `std::invalid_argument`, and the C interface returns `NULL`. The
single-player practice mode (`GameMode::Practice`, 1 player) remains from
the first release. The screen reader announces whose turn it is and which
frame, plus the result of every throw, to everyone.

### Camera by turn

- **Your own (local) turn:** first-person view — the camera is seated on
  the sofa facing a table with coffee cups and the «مجلسك» logo ahead of
  it, then rises and walks around the table to the approach area
  (5.6 seconds), ending with the ball centred on the lane. No character
  and no hand are ever shown.
- **Another player's turn:** no seat camera move. The camera is fixed on
  the lane from above (elevated behind the approach area, `SpectatorLane`)
  and everyone watches the full throw live.
- **Every throw:** the camera always follows the ball from a distance and
  above the lane (`BallFollow`, with smoothing and look-ahead toward the
  pins, 58° vertical FOV) — for the thrower and the spectators alike.
- Selection logic is in `CameraDirector::selectMode(state, isLocalTurn)`
  and is tested.

### Slow-motion replay (strong throws only)

Every throw is recorded (`ReplayRecorder`: ball position/velocity and the
state of all ten pins every 1/30 second during the roll and settling),
but replay **only plays for strong throws**: a strike, a spare, or
**8 or more pins** knocked down (threshold adjustable:
`setReplayMinPins` / `majlisak_set_replay_min_pins`). Weaker throws skip
the replay and continue directly to the next turn. Replay speed is
**0.35x** by default (adjustable) with a ball-follow camera; it is skipped
by any touch or swipe, with a screen-reader announcement at its start and
at its end/skip.

### Multiplayer synchronisation model

There is no network layer in the core; the model is events only, through
the bridge (`majlisak_poll_sync_event`, on a channel independent of the
haptic/announcement events):

- `TurnStarted`: a player's turn has started (player + frame).
- `ThrowSync`: authoritative throw parameters (aim/angle/power/spin +
  sequence number). The throwing client broadcasts them; the other clients
  apply them with `majlisak_apply_remote_throw` so everyone watches the
  same throw live.
- `BallStateSync`: ball position/velocity snapshots every 0.1 seconds with
  an increasing sequence number, to correct drift between clients.
- `ReplayStarted`/`ReplayEnded`: slow-motion replay start/end (value =
  speed ×100, and 1 when skipped).

Assumption: deterministic simulation from the throw parameters on every
client (the fallback simulation is deterministic; with Jolt, one client or
the server should preferably be the reference and correct the others with
`BallStateSync` snapshots). Tilt steering only applies to the local
player's throw.

## Throwing

- **Sighted players — flick/swipe:** flick speed determines ball speed,
  flick direction determines deviation, and the curvature of the finger
  path determines spin (hook). See `throwFromFlick`.
- **Blind players — double-tap, then swipe:** the first tap audibly
  prompts for the second; the second tap **arms** the throw (announcement
  that the player is ready and the ball is centred, plus haptics and an
  880 Hz tone), then an upward swipe throws using the same flick equation:
  swipe speed = ball speed, swipe direction = deviation. A short swipe
  does not throw and re-prompts audibly, and the armed state expires after
  20 seconds with no rushing. There is no press-and-hold charging.

## Accessibility (core, not an add-on)

- **Tilt steering:** after release, tilting the device right/left steers
  the ball while it rolls. Neutral-position calibration, ~2° deadzone,
  low-pass smoothing, and a maximum lateral acceleration of 2.4 m/s².
  **Default sensitivity is medium (1.0)**; settings may expose low 0.6 /
  medium 1.0 / high 1.6.
- **Spatial audio for headphones:** the core computes pan/gain for every
  sound; the ball is heard left, right, or centred according to its
  position on the lane, and its volume falls with distance. The audio
  guidance mode adds a tone: 880 Hz at centre falling to 440 Hz at the
  gutter, so a blind player can tell the ball's deviation from pitch
  alone. Pin-crash sounds are spatialised at the pin positions. Platform
  playback: AVAudioEngine on iOS and AudioTrack/Spatializer on Android.
- **Haptics:** patterns computed in the core: turn start, ball release,
  near-gutter warning, pin crash with strength proportional to pin count,
  and strike celebration. Implemented with CoreHaptics on iOS and
  VibrationEffect on Android.
- **Full screen reader:** every event has an announcement (Arabic, English,
  and French): turn start with player name and frame, aiming guidance,
  throw result with a description of the remaining pins (left/centre/right
  — important for planning the spare), score after each frame,
  strike/spare, end of game, and theme changes. Published via
  UIAccessibility and `announceForAccessibility`.

## Complete themes

A theme changes the **whole hall** together: lane design and textures,
sofa colour, walls and backgrounds, neon colour and glow strength, carpet,
trim, score-screen colour, and lighting values. **Ball colour and pattern
are a completely independent choice** from a separate ball catalog: change
the theme and your ball stays as it is, or change the ball and the theme
stays as it is. The two choices are saved separately (`SelectionState`)
and each change is announced to the screen reader separately.
Four themes:

| ID | Name | Neon | Glow |
|---|---|---|---|
| `royal_gold` | Royal Gold (default) | #FFC766 | 3.5 |
| `violet_nights` | Violet Nights | #C773FF | 3.8 |
| `red_sea` | Red Sea | #FF7360 | 3.2 |
| `desert_sands` | Desert Sands | #FFB861 | 3.0 |

The ball catalog is independent (black-gold, blue, coral red, sandy gold,
etc.), and theme or ball changes are each announced to the screen reader
separately. Texture path convention: `themes/<id>/lane_wood_*.png` etc.
(see Theme.h), and `themes.json` mirrors the theme registry and the
independent ball catalog for the asset package (ball textures live under
`balls/`, outside the themes).

## Build and test

```bash
cmake -S . -B build
cmake --build build -j4
./build/majlisak_tests        # or: ctest --test-dir build
```

The core and tests build with no external libraries. The tests cover:
scoring (open/spare/strike/perfect 300 game/10th frame), pin positions,
the swipe/flick equation, state flow, player-count validation (rejecting
1 and 5), turn order for 2/3/4 players across frames, camera-mode
selection (local/spectator/follow/replay), replay recording, slow-motion
timing and skipping, the strong-throw threshold (weak throw: no replay;
strike/spare/8+: replay), sync events, independent balls per player, tilt
steering (deadzone/limit/sign/default medium sensitivity) and its actual
effect on the ball, spatial audio (pan left/centre/right and distance
attenuation), screen-reader announcements, camera path
(start/end/monotonic progress), double-tap + swipe, and themes.

## Integrating Filament and Jolt into your engine

```bash
cmake -S . -B build -DMAJLISAK_WITH_FILAMENT=ON -DMAJLISAK_WITH_JOLT=ON
```

- `adapters/filament/FilamentRenderer`: loads `majlisak_hall.glb` via
  gltfio, hides player nodes, applies the camera pose from `CameraPath`,
  58° vertical-FOV camera and ball-follow camera, bloom for the neon, and
  applies themes by swapping textures. Integration points are marked
  `INTEGRATE:` (texture provider, IBL, swapchain).
- `adapters/jolt/JoltPhysics`: static lane and gutters, dynamic ball with
  oil-pattern friction (slick in the centre, hook bites on the dry back
  end), convex-hull pins, tilt-steering force, and pin re-racking.
  Integration points are marked `INTEGRATE:` (collision layers,
  TempAllocator/JobSystem, contact friction).
- Bridges: pass touch and motion samples in, drain events out every frame
  (`majlisak_poll_event`) for haptics, announcements, and sounds, and pull
  the ball spatial-audio cue (`majlisak_ball_audio_cue`) every frame while
  the ball rolls.

## Explicit limitations

- The Filament and Jolt adapters were **not compiled against those
  libraries here** (they were not available in the build environment);
  they are an integration skeleton with clear `INTEGRATE:` points and may
  need small adjustments for your versions and your own engine interface,
  which was not available for review.
- The fallback physics simulation (`SimplePhysics`) is a deterministic
  game-feel model for tests and development without Jolt, not rigid-body
  physics; Jolt replaces it in production.
- The four theme texture sets in the asset package follow the path
  convention here; the default Royal Gold theme is the package's current
  texture set.
- No on-device iPhone/Android run here; verification was by building the
  core and tests on Linux.
