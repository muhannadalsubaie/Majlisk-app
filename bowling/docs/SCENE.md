# Complete «مجلسك» (Majlisak) Hall Scene — `models/majlisak_hall.glb` (Version 3)

One scene ready to load in your engine (C++ + Filament + Jolt): three
lanes, a seating/sofa area behind the lane, gold «مجلسك» neon distributed
on the walls, and a turn start in **first-person view** — with no visible
player character and no hand. No UI and no buttons.

> Version 3 change: the previous character animation (`turn_intro` /
> `sit_idle`) is **removed and replaced** by `turn_intro_pov` (a camera
> move). The ball is centred on the lane (`gameplay_ball`) and throwing by
> touch is handled by your game logic.

## Coordinate system and dimensions
- Unit: metre. Y is up. The lane runs in the **-Z** direction toward the pins.
- Foul line at `z = 0`. Approach area `z = 0 .. 4.8`.
- Seating area behind the approach `z = 4.7 .. 9.2`; rear wall at `z = 9.2`.
- Lane centres: `x = -1.62, 0, +1.62` (the middle lane is the play lane).
- Lane width 1.054 m; lane surface from `z = 0` to `z = -19.45`.
- Head pin at `z = -18.288`; pin spacing 0.3048 m; row depth 0.264 m.
- Side walls at `x = ±4.6`; ceiling `y = 5.2`; wall behind the pins `z = -20.2`.
- Ball `gameplay_ball` at `(0, 0.108, 1.45)`, centred on the middle lane.

## What is in the scene
- 3 polished wooden lanes with arrows and dots (transparent decal), metal
  gutters, gold-touched capping, approach area, foul line, pin deck, and a
  pit behind the pins.
- 10 pins per lane (30 total) at real size; nodes `pin_lane{0,1,2}_{1..10}`.
- Masking unit above the pins, dark walls with gold ornament
  (`wall_inlay`), gold strips and warm wall lights, ceiling with beams and
  light strips.
- Two hanging score screens (`monitor_0`, `monitor_1`) showing «مجلسك» and
  the scoreboard.
- Ball return unit (`ball_return`) and a ball rack near the seating.
- Seating area (`seating_area`): emerald main sofa (`main_sofa`), two side
  chairs, two rear sofas, side tables with lamps, dark carpet with gold
  ornament, and cushions.
- **Majlis table** (`coffee_table`) in front of the main sofa, carrying:
  coffee cups with saucers, gold rims, and coffee surfaces; a gold dallah
  coffee pot (`dallah`) with spout and handle; a plate of dates; and tea
  glasses — visible in the foreground of the seated camera.
- Four seated guest characters (`guest_1..4`) in different clothing.
  **There is no player character and no hand in the scene.**

## First-person turn start — `turn_intro_pov`
Camera-only animation (two channels: translation + rotation of the
`camera_intro` node), duration **5.6 seconds**, sampled every 0.1 seconds:

| Time | Camera |
|---|---|
| 0.0–1.0 | Seated on the main sofa at `(0, 1.18, 7.05)`: coffee table and cups at the bottom of the frame, gold «مجلسك» logo/neon ahead above the lane, subtle breathing sway |
| 1.0–1.9 | Stands up (height rises to 1.62 m) and steps forward |
| 1.9–4.2 | Walks around the coffee table to the approach area, with subtle walking sway |
| 4.2–5.6 | Centres behind the ball and lowers into the ready stance at `(0, 1.12, 2.85)`, looking toward `(0, 0.12, -0.2)`: ball centred low in frame, pins ahead |

Your gameplay logic then starts: throwing by touch (swipe/flick for
sighted players — touch speed and direction determine ball speed and
deviation; for blind players, double-tap to arm, then swipe to throw).

### Fixed seated camera (if your engine drives the camera itself)
- Node `camera_seated_pov`, with the same framing as the animation start.
- Position `(0, 1.18, 7.05)`, looking at `(0, 0.10, 2.0)`, vertical FOV
  **58°**, aspect ratio 0.5625 (9:16), near 0.05, far 80.
- Animation end: position `(0, 1.12, 2.85)`, looking at `(0, 0.12, -0.2)`.

### Multiplayer and camera (engine logic, for documentation)
- 2–4 players take turns gradually, player by player.
- The seat-to-lane camera move (`turn_intro_pov`) is for the player whose
  turn it is.
- While another player throws, the camera stays on the lane, following the
  ball from a distance / from above, so everyone watches the full throw
  live, with slow-motion replay — all of this is driven by your engine;
  the scene provides only the camera and ball nodes.

## «مجلسك» neon
Material `neon`: transparent image + emissive colour `#FFC766` with glow
strength **3.5** (`KHR_materials_emissive_strength`); the glow is also
painted into the image itself. Sign positions:
- Large sign on the wall behind the pins (5.2×5.2 m at `z=-20.05`) — the
  logo ahead of the seated camera.
- Left wall at `z = -4.5, -11, -17, +3.5`.
- Right wall at `z = -7.5, -14, +3.5`.
- Rear wall of the seating area at `z = 9.1`.
Enable bloom in Filament so the glow appears as intended.

## Themes and balls (independent of each other)
- **A theme changes the whole hall**: lane design, walls/backgrounds, sofa
  colour, neon colour, carpet, trim, score-screen colour, and lighting
  values — it does not include a ball and does not force one.
- **The ball is an independent choice**: catalog `textures/balls/` (16
  skins, named in `themes.json`) — keep the theme fixed and change only
  the ball, or change the theme and keep the same ball. Any ball works
  with any theme.
- The four themes are in `textures/themes/<theme>/` (27 files per theme),
  their data is in `themes.json`, and a preview is in
  `themes_preview.jpg`:
  1. `royal_gold` **Royal Gold** — dark and gold, emerald sofas (applied in the GLB).
  2. `violet_nights` **Violet Nights** — violet neon, violet sofas, darker lane.
  3. `red_sea` **Red Sea** — turquoise/blue, turquoise sofas, lighter lane.
  4. `desert_sands` **Desert Sands** — sandy/bronze, beige sofas, warm light lane.
- Switching theme = replacing the textures of the following GLB material
  slots with the theme textures + applying its lighting values from
  `themes.json`:
  `lane_wood`→lane_wood, `approach_wood`→lane_wood (0.72 tint),
  `dark_wall`/`wall_inlay`/`ceiling_dark`→dark_wall, `leather_dark`→sofa,
  `carpet_dark`→carpet, `gold_trim`→trim, `neon`→neon_majlisak
  (with emissive and glow strength), `score_screen`→score_screen.
- The four ball-skin patterns: veined marble, swirling galaxy, stripes,
  and a geometric crown ornament — in multiple colours in the catalog.

## Camera and lighting
- Nodes `camera_intro` (animated) and `camera_seated_pov` (fixed):
  FOV 58°, 9:16.
- `KHR_lights_punctual` lights inside the file: warm directional light at
  45000 lux (`light_key`), plus point lights for the rear neon, seating,
  and mid-lane.
- Suggested Filament starting values: IBL intensity ~12000, exposure
  around 1/125 s, f/16, ISO 100 as a starting point, then calibrate to
  taste, with bloom enabled at medium strength. Lane reflections need an
  IBL environment; without one the gloss will be weaker.
- When switching theme, apply its lighting colours/intensities from
  `themes.json`.

## Textures and file
- All textures are embedded in the GLB: baseColor (sRGB), normal (OpenGL),
  metallicRoughness packed per the glTF specification (G=roughness,
  B=metallic), and emissive.
- Opaque textures are embedded as JPEG quality 90 to reduce size;
  transparent textures and data maps are PNG. The original 1024×1024 PNG
  files are in `textures/` (themes and balls in their own folders).
- Size ~10.2 MB, ~115k triangles, 125 nodes. For mobile, KTX2/ASTC texture
  compression with the Filament tools is recommended before shipping, to
  reduce GPU memory.

## Jolt physics suggestions
- Lane, approach, gutters, walls, sofas, and table: static bodies.
- Ball `gameplay_ball`: sphere of radius 0.108 m. Pins: convex hull or a
  compound of spheres.
- Seated guests: no physics. Side-lane pins: static or no bodies.

## Known limitations
- The scene was not actually rendered inside Filament while it was built;
  verification was structural (GLB parsing and checking nodes, animation,
  and bounds) plus the top-down plan `scene_preview.jpg`. Try it in the
  engine and report what needs adjusting in lighting or dimensions.
- Ball finger holes are not modelled. Guest faces have no detailed
  features.
- Score screens are static images; draw live results over them yourself if
  needed.
- Non-default themes are texture packs for swapping, not separate GLB
  files.
