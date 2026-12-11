# Bowling prototype (native 3D)

Offline prototype of the 3D bowling game: the same C++ core planned for the app
(Filament for rendering, Jolt for physics), rendered on Linux without a GPU to
produce stills and videos for review. Nothing here is wired into the app yet.

- `src/main.cpp`: scene, lane oil pattern, pins/ball physics, cameras, offscreen rendering.
- `src/mesh.h`: procedural meshes (lane, gutters, pin lathe, ball).
- `materials/*.mat`: Filament materials (procedural wood lane, pins, swirl ball, neon panels).
- `tools/audio.py`: spatial soundtrack (rolling, pin hits) from the physics events.

Build (Linux): download Filament v1.80.0 (linux) and build Jolt v5.7.0 with clang and
libc++ (`-DCROSS_PLATFORM_DETERMINISTIC=ON`), then `make mats build/bowl FIL=... JOLT=... JOLTLIB=...`.
Lighting: `ibl/ibl2_ibl.ktx` made with `cmgen` from Poly Haven's "Cinema Hall" HDRI (CC0).

Run:
- `./build/bowl still <dir>`: hero stills.
- `TX=-0.45 TA=-0.5 TS=8.6 TR=300 TAX=50 FRS=1.3 ./build/bowl video <name>`: throw video + `<name>.events.txt`.
- `python3 tools/audio.py <name>`: `<name>.wav`, then mux with ffmpeg.
