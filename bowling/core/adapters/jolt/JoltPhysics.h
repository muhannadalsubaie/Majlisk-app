#pragma once
// Jolt physics adapter - INTEGRATION SKELETON.
// Strict realism: real ball/pin mass, lane oil friction zones, gutters,
// no arcade assist. Determinism: build Jolt with
// CROSS_PLATFORM_DETERMINISTIC, same Jolt version/defines on iOS+Android,
// precise FP (-ffp-contract=off), fixed 1/120 s steps from the core.
// Compiled only with -DMAJLISAK_WITH_JOLT=ON and Jolt headers/libs from your
// engine build. It was NOT compiled against Jolt in the environment where
// this skeleton was written; expect small API adjustments for your Jolt
// version. Integration points are marked INTEGRATE:.
#include "majlisak/bowling/Physics.h"

#ifdef MAJLISAK_WITH_JOLT
#include <Jolt/Jolt.h>
#include <Jolt/Physics/PhysicsSystem.h>
#include <Jolt/Physics/Body/BodyID.h>
#include <array>

namespace majlisak::bowling {

class JoltPhysics final : public IPhysics {
public:
    // INTEGRATE: Jolt global init (RegisterDefaultAllocator, Factory,
    // RegisterTypes) usually lives in your engine; call it before this.
    JoltPhysics();
    ~JoltPhysics() override;

    void resetRack(PinMask standing) override;
    void launchBall(const ThrowParams& params) override;
    void setBallAimOffset(float aimOffsetM) override;
    bool applySnapshot(const Vec3& pos, const Vec3& vel,
                       PinMask standing) override;
    void applySteeringAcceleration(float accelXMps2) override;
    void step(float dtSeconds) override;
    Vec3 ballPosition() const override;
    Vec3 ballVelocity() const override;
    PinMask standingMask() const override;
    std::array<PinState, 10> pinStates() const override;
    bool ballInGutter() const override;
    bool isSettled() const override;

private:
    void createStaticBodies();
    void createPinBodies();

    JPH::PhysicsSystem system_;
    // INTEGRATE: temp allocator + job system from your engine, plus
    // broadphase/object layer filters matching your collision layers.
    JPH::BodyID ballBody_;
    std::array<JPH::BodyID, 10> pinBodies_{};
    PinMask rackMask_ = kFullRackMask;
    float steeringAccel_ = 0.0f;
    bool launched_ = false;
};

}  // namespace majlisak::bowling
#endif  // MAJLISAK_WITH_JOLT
