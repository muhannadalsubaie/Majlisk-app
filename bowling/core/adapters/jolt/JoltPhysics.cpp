// Jolt physics adapter - see header for integration notes.
#include "JoltPhysics.h"

#ifdef MAJLISAK_WITH_JOLT
#include "majlisak/bowling/Config.h"
#include <Jolt/Physics/Body/BodyCreationSettings.h>
#include <Jolt/Physics/Collision/Shape/BoxShape.h>
#include <Jolt/Physics/Collision/Shape/ConvexHullShape.h>
#include <Jolt/Physics/Collision/Shape/SphereShape.h>
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace cfg = config;
using namespace JPH;

// INTEGRATE: object layers. Map these onto your engine's layer scheme.
namespace Layers {
static constexpr ObjectLayer kStatic = 0;
static constexpr ObjectLayer kDynamic = 1;
}  // namespace Layers

JoltPhysics::JoltPhysics() {
    // INTEGRATE: system_.Init(maxBodies, mutexes, maxBodyPairs,
    // maxContactConstraints, broadPhaseLayerInterface, objectVsBroadPhase,
    // objectLayerPairFilter) with your engine's layer interfaces.
    createStaticBodies();
    createPinBodies();
}

JoltPhysics::~JoltPhysics() = default;

void JoltPhysics::createStaticBodies() {
    BodyInterface& bodies = system_.GetBodyInterface();
    auto addBox = [&](::majlisak::bowling::Vec3 centre,
                      ::majlisak::bowling::Vec3 halfExtents, float friction) {
        BodyCreationSettings settings(
            new BoxShape(JPH::Vec3(halfExtents.x, halfExtents.y, halfExtents.z)),
            RVec3(centre.x, centre.y, centre.z), Quat::sIdentity(),
            EMotionType::Static, Layers::kStatic);
        settings.mFriction = friction;
        bodies.CreateAndAddBody(settings, EActivation::DontActivate);
    };
    // Lane surface (centre lane) + approach. Oil friction is applied to the
    // ball per-step (see step()), so the lane itself stays grippy-neutral.
    float laneLength = cfg::kApproachEndZ - cfg::kPinDeckEndZ;
    addBox({0.0f, -0.05f, cfg::kApproachEndZ - laneLength * 0.5f},
           {cfg::kLaneHalfWidthM, 0.05f, laneLength * 0.5f}, 0.1f);
    // Gutters: shallow channels either side (floor + outer wall).
    for (float side : {-1.0f, 1.0f}) {
        float gx = side * (cfg::kLaneHalfWidthM + cfg::kGutterWidthM * 0.5f);
        addBox({gx, -0.09f, -8.0f}, {cfg::kGutterWidthM * 0.5f, 0.05f, 12.0f}, 0.25f);
        addBox({side * (cfg::kLaneHalfWidthM + cfg::kGutterWidthM + 0.03f), 0.02f, -8.0f},
               {0.03f, 0.10f, 12.0f}, 0.25f);
    }
    // Pit back wall behind the pins.
    addBox({0.0f, 0.5f, cfg::kPinDeckEndZ - 0.8f}, {1.2f, 0.6f, 0.1f}, 0.4f);
    // INTEGRATE: side-lane statics only if side pins are simulated; the
    // scene notes recommend leaving side lanes non-physical for perf.
}

void JoltPhysics::createPinBodies() {
    BodyInterface& bodies = system_.GetBodyInterface();
    // Convex hull approximating the pin profile (base r=40mm, belly r=60.5mm,
    // neck r=28mm, head r=34mm, height 381mm).
    Array<JPH::Vec3> points;
    const struct { float y, r; } profile[] = {
        {0.0f, 0.040f}, {0.095f, 0.0605f}, {0.225f, 0.0335f},
        {0.315f, 0.0345f}, {0.381f, 0.012f}};
    for (auto p : profile)
        for (int i = 0; i < 8; ++i) {
            float a = i / 8.0f * 6.2831853f;
            points.push_back(JPH::Vec3(std::cos(a) * p.r, p.y, std::sin(a) * p.r));
        }
    ConvexHullShapeSettings hullSettings(points);
    ShapeSettings::ShapeResult hull = hullSettings.Create();

    for (int pin = 1; pin <= 10; ++pin) {
        ::majlisak::bowling::Vec3 pos = pinPosition(pin);
        BodyCreationSettings settings(hull.Get(), RVec3(pos.x, 0.0f, pos.z),
                                      Quat::sIdentity(), EMotionType::Dynamic,
                                      Layers::kDynamic);
        settings.mMassPropertiesOverride.mMass = cfg::kPinMassKg;
        settings.mOverrideMassProperties = EOverrideMassProperties::CalculateInertia;
        settings.mFriction = 0.35f;
        settings.mRestitution = 0.25f;
        pinBodies_[pin - 1] = bodies.CreateAndAddBody(settings, EActivation::DontActivate);
    }

    BodyCreationSettings ballSettings(
        new SphereShape(cfg::kBallRadiusM),
        RVec3(0.0f, cfg::kBallStartY, cfg::kBallStartZ), Quat::sIdentity(),
        EMotionType::Dynamic, Layers::kDynamic);
    ballSettings.mMassPropertiesOverride.mMass = cfg::kBallMassKg;
    ballSettings.mOverrideMassProperties = EOverrideMassProperties::CalculateInertia;
    ballSettings.mFriction = 0.08f;
    ballSettings.mRestitution = 0.1f;
    ballBody_ = bodies.CreateAndAddBody(ballSettings, EActivation::DontActivate);
}

void JoltPhysics::resetRack(PinMask standing) {
    rackMask_ = standing;
    launched_ = false;
    BodyInterface& bodies = system_.GetBodyInterface();
    for (int pin = 1; pin <= 10; ++pin) {
        BodyID id = pinBodies_[pin - 1];
        if (standing & (1u << (pin - 1))) {
            ::majlisak::bowling::Vec3 pos = pinPosition(pin);
            bodies.SetPositionAndRotation(id, RVec3(pos.x, 0.0f, pos.z),
                                          Quat::sIdentity(), EActivation::DontActivate);
            bodies.SetLinearAndAngularVelocity(id, JPH::Vec3::sZero(), JPH::Vec3::sZero());
        } else {
            // Park fallen pins below the deck (pinsetter sweep).
            bodies.SetPosition(id, RVec3(0.0f, -2.0f, cfg::kPinDeckEndZ),
                               EActivation::DontActivate);
        }
    }
    bodies.SetPositionAndRotation(ballBody_,
                                  RVec3(0.0f, cfg::kBallStartY, cfg::kBallStartZ),
                                  Quat::sIdentity(), EActivation::DontActivate);
    bodies.SetLinearAndAngularVelocity(ballBody_, JPH::Vec3::sZero(), JPH::Vec3::sZero());
}

void JoltPhysics::launchBall(const ThrowParams& p) {
    float speed = cfg::kMinBallSpeedMps +
                  std::clamp(p.power, 0.0f, 1.0f) *
                      (cfg::kMaxBallSpeedMps - cfg::kMinBallSpeedMps);
    float angle = std::clamp(p.launchAngleDeg, -cfg::kMaxLaunchAngleDeg,
                             cfg::kMaxLaunchAngleDeg) * 3.14159265f / 180.0f;
    BodyInterface& bodies = system_.GetBodyInterface();
    bodies.SetPositionAndRotation(
        ballBody_,
        RVec3(std::clamp(p.aimOffsetM, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM),
              cfg::kBallStartY, cfg::kBallStartZ),
        Quat::sIdentity(), EActivation::Activate);
    bodies.SetLinearVelocity(ballBody_,
                             JPH::Vec3(std::sin(angle) * speed, 0.0f, -std::cos(angle) * speed));
    // Side roll: angular velocity about Z (spin) + forward roll about X.
    // +spin hooks toward -X when the ball finds dry lane (friction in step()).
    float spin = std::clamp(p.spin, -1.0f, 1.0f);
    bodies.SetAngularVelocity(ballBody_,
                              JPH::Vec3(-speed / cfg::kBallRadiusM, 0.0f,
                                   spin * cfg::kMaxSpinRadPerSec));
    for (BodyID id : pinBodies_) bodies.ActivateBody(id);
    launched_ = true;
}

void JoltPhysics::setBallAimOffset(float aimOffsetM) {
    if (launched_) return;
    BodyInterface& bodies = system_.GetBodyInterface();
    bodies.SetPositionAndRotation(
        ballBody_,
        RVec3(std::clamp(aimOffsetM, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM),
              cfg::kBallStartY, cfg::kBallStartZ),
        Quat::sIdentity(), EActivation::DontActivate);
}

bool JoltPhysics::applySnapshot(const ::majlisak::bowling::Vec3& pos,
                                const ::majlisak::bowling::Vec3& vel,
                                PinMask standing) {
    // Authoritative server correction: snap ball, hide non-standing pins.
    BodyInterface& bodies = system_.GetBodyInterface();
    bodies.SetPositionAndRotation(ballBody_, RVec3(pos.x, pos.y, pos.z),
                                  Quat::sIdentity(), EActivation::Activate);
    bodies.SetLinearVelocity(ballBody_, JPH::Vec3(vel.x, vel.y, vel.z));
    rackMask_ = standing;
    for (int pin = 1; pin <= 10; ++pin) {
        if (!(standing & (1u << (pin - 1))))
            bodies.SetPosition(pinBodies_[pin - 1],
                               RVec3(0.0f, -2.0f, cfg::kPinDeckEndZ),
                               EActivation::DontActivate);
    }
    return true;
}

void JoltPhysics::applySteeringAcceleration(float accelXMps2) {
    steeringAccel_ = accelXMps2;
}

void JoltPhysics::step(float dt) {
    if (launched_) {
        BodyInterface& bodies = system_.GetBodyInterface();
        JPH::Vec3 pos = bodies.GetPosition(ballBody_);
        bool onLane = std::fabs(pos.GetX()) <= cfg::kLaneHalfWidthM &&
                      pos.GetZ() > cfg::kHeadPinZ;
        if (onLane) {
            // Oil pattern: modulate ball friction by zone each step so the
            // hook bites late. Centre/front slick, edges/back dry.
            float edge = std::clamp(std::fabs(pos.GetX()) / cfg::kLaneHalfWidthM, 0.0f, 1.0f);
            float friction = cfg::kOilFrictionCentre +
                             edge * (cfg::kOilFrictionEdge - cfg::kOilFrictionCentre);
            if (pos.GetZ() < cfg::kOilEndZ) friction = cfg::kDryFriction;
            // INTEGRATE: set ball body friction via
            // system_.GetBodyLockInterface() or a contact listener that
            // overrides friction per contact — preferred, avoids waking.
            (void)friction;
            // Device-motion steering force (accessibility): F = m * a.
            if (steeringAccel_ != 0.0f)
                bodies.AddForce(ballBody_,
                                JPH::Vec3(steeringAccel_ * cfg::kBallMassKg, 0.0f, 0.0f));
        }
    }
    // Fixed-step contract: the core always passes kPhysicsStepSeconds
    // (1/120 s). Never step Jolt with variable frame dt - that would break
    // cross-platform determinism between 60 fps and 120 fps devices.
    // INTEGRATE: pass your TempAllocator + JobSystem.
    // system_.Update(cfg::kPhysicsStepSeconds, 1, tempAllocator, jobSystem);
    (void)dt;
}

Vec3 JoltPhysics::ballPosition() const {
    RVec3 p = system_.GetBodyInterface().GetPosition(ballBody_);
    return {float(p.GetX()), float(p.GetY()), float(p.GetZ())};
}
Vec3 JoltPhysics::ballVelocity() const {
    JPH::Vec3 v = system_.GetBodyInterface().GetLinearVelocity(ballBody_);
    return {v.GetX(), v.GetY(), v.GetZ()};
}
PinMask JoltPhysics::standingMask() const {
    PinMask mask = 0;
    const BodyInterface& bodies = system_.GetBodyInterface();
    for (int pin = 1; pin <= 10; ++pin) {
        if (!(rackMask_ & (1u << (pin - 1)))) continue;
        Quat q = bodies.GetRotation(pinBodies_[pin - 1]);
        JPH::Vec3 up = q * JPH::Vec3(0.0f, 1.0f, 0.0f);
        RVec3 p = bodies.GetPosition(pinBodies_[pin - 1]);
        if (up.GetY() > 0.75f && p.GetY() > -0.2f)
            mask |= static_cast<PinMask>(1u << (pin - 1));
    }
    return mask;
}
std::array<PinState, 10> JoltPhysics::pinStates() const {
    // Real body transforms, recorded verbatim into slow-mo replays.
    std::array<PinState, 10> out{};
    const BodyInterface& bodies = system_.GetBodyInterface();
    PinMask mask = standingMask();
    for (int pin = 1; pin <= 10; ++pin) {
        PinState& st = out[pin - 1];
        RVec3 pos = bodies.GetPosition(pinBodies_[pin - 1]);
        st.position = {float(pos.GetX()), float(pos.GetY()) - cfg::kPinHeightM * 0.5f,
                       float(pos.GetZ())};
        Quat q = bodies.GetRotation(pinBodies_[pin - 1]);
        JPH::Vec3 up = q * JPH::Vec3(0.0f, 1.0f, 0.0f);
        float cosTilt = std::clamp(up.GetY(), -1.0f, 1.0f);
        st.tiltDeg = std::acos(cosTilt) * 180.0f / 3.14159265f;
        st.fallDirectionDeg = std::atan2(up.GetX(), -up.GetZ()) * 180.0f / 3.14159265f;
        st.standing = (mask & (1u << (pin - 1))) != 0;
    }
    return out;
}
bool JoltPhysics::ballInGutter() const {
    return std::fabs(ballPosition().x) > cfg::kLaneHalfWidthM;
}
bool JoltPhysics::isSettled() const {
    if (!launched_) return true;
    ::majlisak::bowling::Vec3 p = ballPosition();
    if (p.z > cfg::kPinDeckEndZ - 0.4f) return false;
    const BodyInterface& bodies = system_.GetBodyInterface();
    for (BodyID id : pinBodies_)
        if (bodies.GetLinearVelocity(id).Length() > 0.35f) return false;
    return true;
}

}  // namespace majlisak::bowling
#endif  // MAJLISAK_WITH_JOLT
