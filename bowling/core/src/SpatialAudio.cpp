#include "majlisak/bowling/SpatialAudio.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace {
// Tuned spatial parameters (see docs/SPEC.md "Spatial audio").
constexpr float kReferenceDistanceM = 2.2f;   // gain = 1 at/inside this
constexpr float kHeadRadiusM = 0.0875f;       // for ITD (Woodworth model)
constexpr float kSpeedOfSoundMps = 343.0f;
constexpr float kMaxItdSeconds = 0.0007f;     // ~0.7 ms hard-side ITD
constexpr float kHallReverbBaseWet = 0.12f;   // majlis hall, near source
constexpr float kHallReverbMaxWet = 0.45f;    // pin-deck distance
constexpr float kHallDecaySeconds = 1.8f;     // furnished hall, not a cave
constexpr float kDopplerStrength = 0.35f;     // "lite": 35% of physical
constexpr float kPi = 3.14159265f;
}  // namespace

SpatialCue spatialCueFor(const Vec3& listener, const Vec3& source,
                         const Vec3& sourceVel) {
    const float dx = source.x - listener.x;
    const float dy = source.y - listener.y;
    const float dz = source.z - listener.z;
    const float dist = std::sqrt(dx * dx + dy * dy + dz * dz);
    const float forward = -dz;  // listener faces -Z
    const float azimuth = std::atan2(dx, std::max(forward, 0.001f));

    SpatialCue cue;
    cue.distanceM = dist;
    cue.azimuthDeg = azimuth * 180.0f / kPi;
    cue.elevationDeg = dist > 0.001f
        ? std::asin(std::clamp(dy / dist, -1.0f, 1.0f)) * 180.0f / kPi : 0.0f;
    cue.pan = std::clamp(std::sin(azimuth), -1.0f, 1.0f);

    // Distance attenuation: inverse-distance past the reference distance,
    // still clearly audible at the pin deck (~21 m from the listener).
    cue.gain = std::clamp(kReferenceDistanceM /
                              (kReferenceDistanceM + std::max(dist - 1.0f, 0.0f)),
                          0.0f, 1.0f);

    // HRTF-style ears: equal-power pan + head shadowing (far ear quieter).
    const float panAngle = (cue.pan + 1.0f) * kPi / 4.0f;  // 0..pi/2
    const float shadow = 1.0f - 0.35f * std::fabs(cue.pan);
    cue.leftGain = cue.gain * std::cos(panAngle) *
                   (cue.pan > 0.0f ? shadow : 1.0f);
    cue.rightGain = cue.gain * std::sin(panAngle) *
                    (cue.pan < 0.0f ? shadow : 1.0f);
    // Interaural time difference (Woodworth spherical-head approximation).
    cue.itdSeconds = std::clamp(
        (kHeadRadiusM / kSpeedOfSoundMps) * (azimuth + std::sin(azimuth)),
        -kMaxItdSeconds, kMaxItdSeconds);

    // Air absorption: high frequencies fade with distance.
    float lowpass = 20000.0f * std::exp(-dist / 28.0f);
    // Occlusion: past the pin deck the masking unit / pit muffles the sound.
    if (source.z < config::kHeadPinZ - 0.8f) {
        lowpass *= 0.45f;
        cue.gain *= 0.8f;
        cue.leftGain *= 0.8f;
        cue.rightGain *= 0.8f;
    }
    cue.lowpassHz = std::clamp(lowpass, 900.0f, 20000.0f);

    // Hall reverb: wetter and slightly longer as the source recedes.
    const float wetT = std::clamp(dist / 22.0f, 0.0f, 1.0f);
    cue.reverbWet = kHallReverbBaseWet +
                    (kHallReverbMaxWet - kHallReverbBaseWet) * wetT;
    cue.reverbDecaySeconds = kHallDecaySeconds * (0.85f + 0.3f * wetT);

    // Doppler-lite from radial velocity (positive = receding).
    if (dist > 0.001f) {
        const float radialVel =
            (dx * sourceVel.x + dy * sourceVel.y + dz * sourceVel.z) / dist;
        const float physical = kSpeedOfSoundMps /
                               (kSpeedOfSoundMps + radialVel);
        cue.dopplerRate = std::clamp(
            1.0f + (physical - 1.0f) * kDopplerStrength, 0.92f, 1.08f);
    }
    return cue;
}

SpatialCue ballRollingCue(const Vec3& listener, const Vec3& ball,
                          const Vec3& ballVel) {
    SpatialCue cue = spatialCueFor(listener, ball, ballVel);
    // Accessibility pitch: 880 Hz dead centre -> 440 Hz at the gutter edge.
    float offCentre = std::clamp(
        std::fabs(ball.x) / config::kLaneHalfWidthM, 0.0f, 1.0f);
    cue.pitchHz = 880.0f - offCentre * 440.0f;
    return cue;
}

}  // namespace majlisak::bowling
