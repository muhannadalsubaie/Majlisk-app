#pragma once
#include "Types.h"
#include <array>
#include <vector>

namespace majlisak::bowling {

// One recorded instant of a throw: ball transform + every pin's state, so a
// replay renders the exact same moment on every client.
struct ReplaySample {
    float timeSeconds = 0.0f;              // since ball release
    Vec3 ballPosition;
    Vec3 ballVelocity;
    std::array<PinState, 10> pins{};
    PinMask standing = kFullRackMask;
    bool ballInGutter = false;
};

struct ReplayRecording {
    int player = -1;
    int frame = 1;
    ThrowParams throwParams;
    std::vector<ReplaySample> samples;     // ascending time, fixed interval
    float duration() const {
        return samples.empty() ? 0.0f : samples.back().timeSeconds;
    }
    bool empty() const { return samples.size() < 2; }
    // Interpolated ball position; pin states from the nearest sample
    // (pins change discretely when hit, so no interpolation there).
    ReplaySample sampleAt(float timeSeconds) const;
};

// Records a throw while it happens (Rolling + PinSettle). The game feeds it
// physics state every frame; it keeps one sample per kReplaySampleSeconds.
class ReplayRecorder {
public:
    void begin(int player, int frame, const ThrowParams& params);
    // Returns true when a sample was stored.
    bool record(float timeSinceRelease, const Vec3& ballPos,
                const Vec3& ballVel, const std::array<PinState, 10>& pins,
                PinMask standing, bool ballInGutter);
    ReplayRecording finish();              // ends recording, returns it
    bool recording() const { return recording_; }
    const ReplayRecording& current() const { return recordingData_; }

private:
    ReplayRecording recordingData_;
    bool recording_ = false;
    float lastSampleTime_ = -1.0f;
};

// Plays a recording back in slow motion (default 0.35x, configurable).
// Skippable at any moment by input (tap/swipe -> Game::skipReplay()).
class ReplayPlayer {
public:
    explicit ReplayPlayer(float speed = 0.35f) : speed_(speed) {}

    void setSpeed(float speed);            // clamped to (0.05, 1.0]
    float speed() const { return speed_; }
    void play(const ReplayRecording& recording);
    void skip() { playing_ = false; skipped_ = true; }
    // Advance by real dt; returns true while still playing.
    bool update(float dtSeconds);
    bool playing() const { return playing_; }
    bool skipped() const { return skipped_; }
    bool finished() const { return !playing_; }
    float timeSeconds() const { return time_; }        // recording time
    float progress() const;                            // 0..1
    ReplaySample currentSample() const;
    const ReplayRecording& recording() const { return recording_; }

private:
    ReplayRecording recording_;
    float speed_ = 0.35f;
    float time_ = 0.0f;
    bool playing_ = false;
    bool skipped_ = false;
};

}  // namespace majlisak::bowling
