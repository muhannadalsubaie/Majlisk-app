#pragma once
#include "Types.h"
#include <array>

namespace majlisak::bowling {

// Physics boundary. The Jolt adapter (adapters/jolt) implements this for the
// real game; SimplePhysics below is a deterministic geometric simulation so
// the core logic and tests run anywhere with no external dependencies.
class IPhysics {
public:
    virtual ~IPhysics() = default;

    // Place the given pins standing, remove the rest, park the ball.
    virtual void resetRack(PinMask standing) = 0;
    virtual void launchBall(const ThrowParams& params) = 0;
    // Move the ball left/right on the start line while aiming (visual +
    // release offset). Default no-op for adapters that read aim at launch.
    virtual void setBallAimOffset(float /*aimOffsetM*/) {}
    // Server snapshot correction: snap ball + pins to the authoritative
    // state. Returns false when the backend cannot apply it mid-roll.
    virtual bool applySnapshot(const Vec3& /*pos*/, const Vec3& /*vel*/,
                               PinMask /*standing*/) { return false; }
    // Device-motion steering: lateral acceleration (m/s^2, + = right)
    // applied to the rolling ball. Called every physics step while Rolling.
    virtual void applySteeringAcceleration(float accelXMps2) = 0;
    virtual void step(float dtSeconds) = 0;

    virtual Vec3 ballPosition() const = 0;
    virtual Vec3 ballVelocity() const = 0;
    virtual PinMask standingMask() const = 0;
    // Pin transforms for rendering + replay recording. Default: standing
    // pins upright at their spots, fallen pins flat behind the deck.
    // Jolt adapter overrides with real body transforms.
    virtual std::array<PinState, 10> pinStates() const;
    virtual bool ballInGutter() const = 0;
    // True when the ball has passed the deck (or stopped) and pins settled.
    virtual bool isSettled() const = 0;
};

// Deterministic fallback: integrates the ball down the lane with an oil
// pattern (slick centre, hook bites after the oil ends), gutter capture, then
// a geometric pin-chain model at the deck. Same input -> same result, which
// is what the tests rely on. It is a gameplay-feel model, not rigid-body
// physics; Jolt replaces it in production.
class SimplePhysics final : public IPhysics {
public:
    void resetRack(PinMask standing) override;
    void launchBall(const ThrowParams& params) override;
    void setBallAimOffset(float aimOffsetM) override;
    bool applySnapshot(const Vec3& pos, const Vec3& vel,
                       PinMask standing) override;
    void applySteeringAcceleration(float accelXMps2) override {
        steeringAccel_ = accelXMps2;
    }
    void step(float dtSeconds) override;
    std::array<PinState, 10> pinStates() const override { return pinStates_; }
    Vec3 ballPosition() const override { return ballPos_; }
    Vec3 ballVelocity() const override { return ballVel_; }
    PinMask standingMask() const override { return standing_; }
    bool ballInGutter() const override { return inGutter_; }
    bool isSettled() const override { return settled_; }

private:
    void resolvePinDeck(float entryX, float entryVx, float speed);

    PinMask standing_ = kFullRackMask;
    std::array<PinState, 10> pinStates_{};
    float deckTime_ = 0.0f;  // seconds since deck resolution (pin fall anim)
    Vec3 ballPos_{0.0f, 0.108f, 1.8f};
    Vec3 ballVel_{};
    float spin_ = 0.0f;
    float steeringAccel_ = 0.0f;
    bool launched_ = false;
    bool inGutter_ = false;
    bool settled_ = true;
    bool deckResolved_ = false;
};

}  // namespace majlisak::bowling
