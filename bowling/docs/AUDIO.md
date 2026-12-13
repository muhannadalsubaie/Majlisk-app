# Audio — Majlisak Bowling

## Design

- No air/ventilation ambience bed. Calm background music replaces it.
- Music is a separate bus with its own volume control
  (`SpatialAudio.h`: `musicVolume`, app settings; bridge
  `setAudioLevels(master, effects, music)`). In mixes it sits well under
  gameplay sounds and is sidechain-ducked while the ball rolls and pins
  crash, so blind players always hear ball position clearly.
- Gameplay sounds are physics-driven (Jolt contact events: timing,
  intensity, lateral position) with spatialisation (ILD/ITD/head shadow,
  distance, hall reverb). Real recordings are layered at impact moments.
- Masters are 48 kHz WAV; video encodes use AAC 320 kbps. No source file
  was re-encoded at lower quality: originals are included byte-for-byte
  where the licence allows redistribution (below).

## Music (`audio/music/`)

| File | Track | Licence | Format |
|---|---|---|---|
| `majlis_calm_music_loop.wav` | Seamless 64 s loop cut (4 s crossfade) from "First Light Particles" — calm piano/ambient, used in the theme videos | CC0 1.0 | WAV 48 kHz stereo |
| `first_light_particles_yoiyami_cc0.wav` | "First Light Particles" by Yoiyami, full original (131.7 s) — https://opengameart.org/content/first-light-particles-%E2%80%93-cc0-atmospheric-pianoambient-track | CC0 1.0 | WAV 48 kHz 16-bit stereo, original file |
| `mirage_syncopika_ccby.wav` | "Mirage" by syncopika — Arabic/desert guitar & sax, alternative majlis bed (96 s) — https://opengameart.org/content/mirage | CC-BY 3.0 (credit syncopika) | WAV 44.1 kHz 16-bit stereo, original file |
| `oud_and_piano_vibewave.mp3` | Oud & piano, D Hijaz, 72 BPM (180.7 s) — https://www.vibewave.net/music/oud-and-piano-music | Site states royalty-free / commercial use OK, no signup; keep the source URL with the asset and re-check terms before release | MP3 48 kHz stereo, original file as published |

## Original bowling recordings (`audio/originals/`)

| File | Recording | Licence | Format |
|---|---|---|---|
| `perfect_strike_neoheurist_ccbysa.wav` | Real strike: Brunswick ball on wooden lane knocking 10 pins, Blue Ball Lanes, Pennsylvania, recorded 2014 by Neoheurist — https://commons.wikimedia.org/wiki/File:Perfect_Strike.wav | CC BY-SA 3.0 — attribution required and derivatives share-alike; included as a reference/original, review before shipping in a closed-source build | WAV 48 kHz 16-bit stereo, original file |
| `qubodup-bowling_roll.ogg`, `qubodup-bowling_roll-nofadeout.ogg` | Ball rolling loop by qubodup — https://opengameart.org/content/bowling-ball-rolling | CC0 1.0 | OGG Vorbis 96 kHz stereo, original files |

## Real CC0 recordings layered in the videos (`renderer/external/audio/`)

Freesound CC0 recordings (strike, pin crash, ball rolling, single pin,
alley ambience). Freesound serves lossless originals (WAV up to 96 kHz)
only to logged-in free accounts; the download endpoint redirects to the
login page without one (verified 2026-12-13). The package therefore
contains Freesound's official HQ preview MP3s of the same CC0 recordings
at full published preview quality, with source pages and original-file
details in `renderer/external/SOURCES.md`. To obtain the lossless
originals, create a free Freesound account and download from the listed
source pages — licence is identical (CC0). No other CC0 source with
lossless real bowling recordings was found (OpenGameArt, Wikimedia
Commons, Mixkit, Pixabay and Internet Archive were checked; details in
SOURCES.md).

## Synthesized game sounds (`audio/*.wav`)

Procedurally generated for Majlisak (roll loop, pin crashes, gutter,
cues, stingers), free to use in the app. `majlis_ambience_loop.wav` is
the legacy air bed and is no longer used; music replaces it.
Regenerate/mix with `renderer/tools/make_audio.py` (ambience off by
default; `MAJLISAK_AMBIENCE=on` restores it) and
`renderer/tools/mix_final_audio.py` (real recordings + ducked music,
48 kHz 24-bit WAV master, peak -1 dBFS).
