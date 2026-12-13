// Rigid-body physics for the bowling game: Jolt Physics v5.7.0 built with
// CROSS_PLATFORM_DETERMINISTIC, fixed 120 Hz steps from the core.
// The lane/pin/ball model and its tuning come from Karim's offline renderer
// (renderer/src/physics.h), which produced the approved preview videos.
#pragma once
#include "majlisak/bowling/Physics.h"
#include <memory>
#include <vector>

namespace bowling_engine {

// A physical contact worth a sound or a haptic tick.
struct Contact {
    enum Kind { BallPin = 0, PinPin = 1, PinDeck = 2, Gutter = 3, Wall = 4 };
    Kind kind;
    float intensity;  // 0..1 from normal impact speed
    float x, z;       // world position on the lane
};

class JoltPhysics final : public majlisak::bowling::IPhysics {
public:
    JoltPhysics();
    ~JoltPhysics() override;

    void resetRack(majlisak::bowling::PinMask standing) override;
    void launchBall(const majlisak::bowling::ThrowParams& params) override;
    void setBallAimOffset(float aimOffsetM) override;
    void applySteeringAcceleration(float accelXMps2) override;
    void step(float dtSeconds) override;
    majlisak::bowling::Vec3 ballPosition() const override;
    majlisak::bowling::Vec3 ballVelocity() const override;
    majlisak::bowling::PinMask standingMask() const override;
    std::array<majlisak::bowling::PinState, 10> pinStates() const override;
    bool ballInGutter() const override { return inGutter_; }
    bool isSettled() const override { return settled_; }

    // Ball orientation (x, y, z, w) for rendering the roll.
    void ballRotation(float out[4]) const;
    // Contacts since the last call (sounds + haptics).
    std::vector<Contact> drainContacts();
    bool launched() const { return launched_; }
    float rollTime() const { return time_; }

private:
    struct World;
    std::unique_ptr<World> w_;
    majlisak::bowling::PinMask rack_ = 0x3FF;
    float aim_ = 0.0f;
    float time_ = 0.0f;
    float passedDeckAt_ = -1.0f;
    float steer_ = 0.0f;
    bool launched_ = false;
    bool settled_ = true;
    bool inGutter_ = false;
};

}  // namespace bowling_engine
