#pragma once
#include "Types.h"

namespace majlisak::bowling {

// ---------------------------------------------------------------------------
// Realistic 3D spatial audio, computed in the core so it is identical (and
// testable) on both platforms. Bridges render it with the platform spatial
// engine when available (AVAudioEngine AVAudioEnvironmentNode with HRTF on
// iOS; android.media.Spatializer on Android API 32+) and fall back to the
// stereo parameters computed here (equal-power pan + filters) elsewhere.
//
// Listener convention: the player stands behind the foul line facing -Z
// (down the lane), so +X is to their right. A ball on the left of the lane
// is heard left, centre is centred, right is heard right. With headphones
// a blind player can track the ball's line by ear.
//
// Model (parameters in SpatialAudio.cpp, documented in docs/SPEC.md):
//  * HRTF-style azimuth: equal-power panning plus interaural level/time
//    differences (head shadowing lowpass on the far ear, ITD delay).
//  * Distance attenuation: inverse-distance with a reference distance,
//    plus air-absorption lowpass that darkens far sounds (pin deck).
//  * Hall reverb: wet/dry mix and decay grow with distance inside the
//    majlis hall; early reflections stay subtle so cues remain localisable.
//  * Doppler-lite: playback rate shifts with radial velocity (ball
//    receding down the lane drops in pitch slightly), clamped for comfort.
//  * Occlusion: sources behind the pin deck / masked by lane furniture
//    get an extra lowpass + gain dip.
//  * Centre cue (accessibility mode): tone pitch encodes alignment,
//    880 Hz dead centre falling to 440 Hz at the gutter edge.
// ---------------------------------------------------------------------------

struct SpatialCue {
    float pan = 0.0f;          // -1 hard left .. 0 centre .. +1 hard right
    float gain = 0.0f;         // 0..1, distance-attenuated
    float pitchHz = 0.0f;      // accessibility cue tone; 0 = sample pitch
    float distanceM = 0.0f;
    // Realistic-spatial extensions (bridges may ignore what they cannot do):
    float leftGain = 0.0f;     // equal-power + head-shadow ear gains
    float rightGain = 0.0f;
    float itdSeconds = 0.0f;   // interaural time difference, + = right later
    float lowpassHz = 20000.0f;// air absorption + occlusion + head shadow
    float reverbWet = 0.0f;    // 0 dry .. 1 fully wet hall reverb send
    float reverbDecaySeconds = 1.6f;
    float dopplerRate = 1.0f;  // playback-rate multiplier (Doppler-lite)
    float azimuthDeg = 0.0f;   // -90 left .. 0 ahead .. +90 right
    float elevationDeg = 0.0f;
};

// Full cue for any source. sourceVel enables Doppler-lite (pass {} if static).
SpatialCue spatialCueFor(const Vec3& listenerPos, const Vec3& sourcePos,
                         const Vec3& sourceVel = {});

// Rolling-ball cue: pan follows lane position, gain falls with distance,
// reverb/lowpass grow down the lane, and pitch encodes centre alignment
// for the accessibility cue mode.
SpatialCue ballRollingCue(const Vec3& listenerPos, const Vec3& ballPos,
                          const Vec3& ballVel = {});

enum class AudioCueMode : int {
    Realistic = 0,        // natural ball/pin sounds, spatialised
    Accessibility = 1     // + centre-alignment tone while the ball rolls
};

// App-level audio levels (volume lives in the app's own settings; the core
// only receives the values). Tilt sensitivity/haptics stay automatic.
struct AudioLevels {
    float masterVolume = 1.0f;    // 0..1 from app settings
    float effectsVolume = 1.0f;   // 0..1 from app settings
    float musicVolume = 0.6f;     // 0..1 from app settings
};

}  // namespace majlisak::bowling
