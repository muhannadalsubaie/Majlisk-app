#include "majlisak/bowling/Replay.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace cfg = config;

ReplaySample ReplayRecording::sampleAt(float t) const {
    if (samples.empty()) return {};
    t = std::clamp(t, 0.0f, duration());
    for (std::size_t i = 1; i < samples.size(); ++i) {
        if (t <= samples[i].timeSeconds) {
            const ReplaySample& a = samples[i - 1];
            const ReplaySample& b = samples[i];
            float span = std::max(b.timeSeconds - a.timeSeconds, 1e-5f);
            float f = (t - a.timeSeconds) / span;
            ReplaySample out = (f < 0.5f) ? a : b;  // flags: nearest sample
            out.timeSeconds = t;
            // Smooth slow motion: interpolate pin positions and rotations
            // (nlerp, shortest arc) between the 30 Hz samples.
            for (std::size_t k = 0; k < out.pins.size(); ++k) {
                const PinState& pa = a.pins[k];
                const PinState& pb = b.pins[k];
                PinState& po = out.pins[k];
                po.position = {pa.position.x + (pb.position.x - pa.position.x) * f,
                               pa.position.y + (pb.position.y - pa.position.y) * f,
                               pa.position.z + (pb.position.z - pa.position.z) * f};
                po.tiltDeg = pa.tiltDeg + (pb.tiltDeg - pa.tiltDeg) * f;
                float dot = 0.0f;
                for (int c = 0; c < 4; ++c) dot += pa.rotation[c] * pb.rotation[c];
                float sgn = dot < 0.0f ? -1.0f : 1.0f, len = 0.0f;
                for (int c = 0; c < 4; ++c) {
                    po.rotation[c] = pa.rotation[c] + (sgn * pb.rotation[c] - pa.rotation[c]) * f;
                    len += po.rotation[c] * po.rotation[c];
                }
                len = len > 1e-12f ? 1.0f / std::sqrt(len) : 1.0f;
                for (int c = 0; c < 4; ++c) po.rotation[c] *= len;
            }
            out.ballPosition = {
                a.ballPosition.x + (b.ballPosition.x - a.ballPosition.x) * f,
                a.ballPosition.y + (b.ballPosition.y - a.ballPosition.y) * f,
                a.ballPosition.z + (b.ballPosition.z - a.ballPosition.z) * f};
            out.ballVelocity = {
                a.ballVelocity.x + (b.ballVelocity.x - a.ballVelocity.x) * f,
                a.ballVelocity.y + (b.ballVelocity.y - a.ballVelocity.y) * f,
                a.ballVelocity.z + (b.ballVelocity.z - a.ballVelocity.z) * f};
            return out;
        }
    }
    return samples.back();
}

void ReplayRecorder::begin(int player, int frame, const ThrowParams& params) {
    recordingData_ = ReplayRecording{};
    recordingData_.player = player;
    recordingData_.frame = frame;
    recordingData_.throwParams = params;
    recording_ = true;
    lastSampleTime_ = -1.0f;
}

bool ReplayRecorder::record(float t, const Vec3& ballPos, const Vec3& ballVel,
                            const std::array<PinState, 10>& pins,
                            PinMask standing, bool ballInGutter) {
    if (!recording_) return false;
    if (lastSampleTime_ >= 0.0f &&
        t - lastSampleTime_ < cfg::kReplaySampleSeconds - 1e-4f)
        return false;
    ReplaySample s;
    s.timeSeconds = t;
    s.ballPosition = ballPos;
    s.ballVelocity = ballVel;
    s.pins = pins;
    s.standing = standing;
    s.ballInGutter = ballInGutter;
    recordingData_.samples.push_back(s);
    lastSampleTime_ = t;
    return true;
}

ReplayRecording ReplayRecorder::finish() {
    recording_ = false;
    return recordingData_;
}

void ReplayPlayer::setSpeed(float speed) {
    speed_ = std::clamp(speed, 0.05f, 1.0f);
}

void ReplayPlayer::play(const ReplayRecording& recording) {
    recording_ = recording;
    time_ = 0.0f;
    skipped_ = false;
    playing_ = !recording_.empty();
}

bool ReplayPlayer::update(float dtSeconds) {
    if (!playing_ || dtSeconds <= 0.0f) return playing_;
    time_ += dtSeconds * speed_;          // slow motion: recording time
    if (time_ >= recording_.duration()) {
        time_ = recording_.duration();
        playing_ = false;
    }
    return playing_;
}

float ReplayPlayer::progress() const {
    float d = recording_.duration();
    return d > 0.0f ? std::clamp(time_ / d, 0.0f, 1.0f) : 1.0f;
}

ReplaySample ReplayPlayer::currentSample() const {
    return recording_.sampleAt(time_);
}

}  // namespace majlisak::bowling
