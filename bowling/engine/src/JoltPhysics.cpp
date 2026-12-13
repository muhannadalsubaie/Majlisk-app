#include "JoltPhysics.h"
#include "majlisak/bowling/Config.h"

#include <Jolt/Jolt.h>
#include <Jolt/RegisterTypes.h>
#include <Jolt/Core/Factory.h>
#include <Jolt/Core/TempAllocator.h>
#include <Jolt/Core/JobSystemSingleThreaded.h>
#include <Jolt/Physics/PhysicsSystem.h>
#include <Jolt/Physics/Body/BodyCreationSettings.h>
#include <Jolt/Physics/Collision/Shape/BoxShape.h>
#include <Jolt/Physics/Collision/Shape/SphereShape.h>
#include <Jolt/Physics/Collision/Shape/CapsuleShape.h>
#include <Jolt/Physics/Collision/Shape/RotatedTranslatedShape.h>
#include <Jolt/Physics/Collision/ContactListener.h>

#include <algorithm>
#include <cmath>
#include <mutex>

namespace bowling_engine {
namespace mb = majlisak::bowling;
namespace cfg = majlisak::bowling::config;

namespace {
constexpr float kBallR = 0.108f;
constexpr float kPinH = 0.381f;
constexpr float kBallRestZ = 1.2f;       // on the approach, where the player aims
constexpr float kDeckEndZ = -22.95f;
// Body user data tags
constexpr JPH::uint64 kTagBall = 100, kTagLane = 200, kTagDeck = 201, kTagGutter = 202,
                      kTagWall = 203, kTagPin0 = 300;

const float kPinX[10] = {0, -0.1524f, 0.1524f, -0.3048f, 0, 0.3048f, -0.4572f, -0.1524f, 0.1524f, 0.4572f};
const float kPinZ[10] = {-21.6f, -21.864f, -21.864f, -22.128f, -22.128f, -22.128f,
                         -22.392f, -22.392f, -22.392f, -22.392f};

std::once_flag gJoltInit;

struct BroadPhase final : JPH::BroadPhaseLayerInterface {
    JPH::uint GetNumBroadPhaseLayers() const override { return 2; }
    JPH::BroadPhaseLayer GetBroadPhaseLayer(JPH::ObjectLayer l) const override { return JPH::BroadPhaseLayer((JPH::uint8)l); }
#if defined(JPH_EXTERNAL_PROFILE) || defined(JPH_PROFILE_ENABLED)
    const char* GetBroadPhaseLayerName(JPH::BroadPhaseLayer) const override { return "layer"; }
#endif
};
// Layer 0 = static, 1 = moving. Static never collides with static.
struct ObjVsBroad final : JPH::ObjectVsBroadPhaseLayerFilter {
    bool ShouldCollide(JPH::ObjectLayer a, JPH::BroadPhaseLayer b) const override {
        return a == 1 || (JPH::BroadPhaseLayer::Type)b == 1;
    }
};
struct ObjPair final : JPH::ObjectLayerPairFilter {
    bool ShouldCollide(JPH::ObjectLayer a, JPH::ObjectLayer b) const override { return a == 1 || b == 1; }
};
}  // namespace

struct JoltPhysics::World final : JPH::ContactListener {
    BroadPhase broad;
    ObjVsBroad objVsBroad;
    ObjPair objPair;
    JPH::PhysicsSystem system;
    std::unique_ptr<JPH::TempAllocatorImpl> temp;
    std::unique_ptr<JPH::JobSystemSingleThreaded> jobs;
    JPH::BodyID ball;
    JPH::BodyID pins[10];
    JPH::RefConst<JPH::Shape> pinShape, ballShape;
    std::vector<Contact> contacts;
    float time = 0.0f;
    float lastContactT[5] = {-1, -1, -1, -1, -1};

    World() {
        std::call_once(gJoltInit, [] {
            JPH::RegisterDefaultAllocator();
            JPH::Factory::sInstance = new JPH::Factory();
            JPH::RegisterTypes();
        });
        temp = std::make_unique<JPH::TempAllocatorImpl>(8 * 1024 * 1024);
        jobs = std::make_unique<JPH::JobSystemSingleThreaded>(JPH::cMaxPhysicsJobs);
        system.Init(256, 0, 1024, 1024, broad, objVsBroad, objPair);
        system.SetGravity(JPH::Vec3(0, -9.81f, 0));
        system.SetContactListener(this);
        // Oil pattern: slick heads, drier back end so the hook bites late.
        system.SetCombineFriction([](const JPH::Body& b1, const JPH::SubShapeID&, const JPH::Body& b2,
                                     const JPH::SubShapeID&) -> float {
            const JPH::Body* ballB = nullptr;
            const JPH::Body* other = nullptr;
            if (b1.GetUserData() == kTagBall) { ballB = &b1; other = &b2; }
            else if (b2.GetUserData() == kTagBall) { ballB = &b2; other = &b1; }
            if (ballB && other->GetUserData() == kTagLane) {
                float z = (float)ballB->GetPosition().GetZ();
                if (z > -13.0f) return 0.030f;
                if (z > -17.7f) return 0.030f + (-13.0f - z) / 4.7f * 0.10f;
                return 0.20f;
            }
            return std::sqrt(b1.GetFriction() * b2.GetFriction());
        });
        pinShape = JPH::RotatedTranslatedShapeSettings(JPH::Vec3(0, kPinH * 0.5f, 0), JPH::Quat::sIdentity(),
                       new JPH::CapsuleShapeSettings(kPinH * 0.5f - 0.060f, 0.060f)).Create().Get();
        ballShape = JPH::SphereShapeSettings(kBallR).Create().Get();
        buildLane();
    }

    void addStatic(JPH::Vec3 c, JPH::Vec3 half, JPH::uint64 tag, float friction, float restitution) {
        JPH::BodyCreationSettings s(new JPH::BoxShape(half), JPH::RVec3(c), JPH::Quat::sIdentity(),
                                    JPH::EMotionType::Static, 0);
        s.mFriction = friction;
        s.mRestitution = restitution;
        s.mUserData = tag;
        system.GetBodyInterface().CreateAndAddBody(s, JPH::EActivation::DontActivate);
    }

    void buildLane() {
        addStatic({0, -0.05f, -10.2f}, {0.527f, 0.05f, 12.7f}, kTagLane, 1.0f, 0.05f);        // lane + approach
        addStatic({0, -0.05f, -22.55f}, {0.85f, 0.05f, 0.55f}, kTagDeck, 0.5f, 0.1f);         // pin deck
        addStatic({-0.635f, -0.095f, -10.2f}, {0.108f, 0.05f, 12.7f}, kTagGutter, 0.3f, 0.1f); // gutters
        addStatic({0.635f, -0.095f, -10.2f}, {0.108f, 0.05f, 12.7f}, kTagGutter, 0.3f, 0.1f);
        addStatic({-0.78f, 0.0f, -10.2f}, {0.04f, 0.09f, 12.7f}, kTagWall, 0.3f, 0.2f);       // capping
        addStatic({0.78f, 0.0f, -10.2f}, {0.04f, 0.09f, 12.7f}, kTagWall, 0.3f, 0.2f);
        addStatic({-0.82f, 0.25f, -22.1f}, {0.05f, 0.35f, 0.9f}, kTagWall + 1, 0.3f, 0.35f);  // kickbacks
        addStatic({0.82f, 0.25f, -22.1f}, {0.05f, 0.35f, 0.9f}, kTagWall + 1, 0.3f, 0.35f);
        addStatic({0, 0.4f, -23.35f}, {1.0f, 0.7f, 0.08f}, kTagWall + 2, 0.4f, 0.25f);        // back cushion
        addStatic({0, -0.35f, -23.1f}, {1.0f, 0.05f, 0.6f}, kTagDeck, 0.5f, 0.1f);            // pit floor
    }

    void removeBody(JPH::BodyID& id) {
        if (id.IsInvalid()) return;
        auto& bi = system.GetBodyInterface();
        bi.RemoveBody(id);
        bi.DestroyBody(id);
        id = JPH::BodyID();
    }

    void OnContactAdded(const JPH::Body& b1, const JPH::Body& b2, const JPH::ContactManifold& m,
                        JPH::ContactSettings&) override {
        JPH::uint64 u1 = b1.GetUserData(), u2 = b2.GetUserData();
        JPH::Vec3 rv = b1.GetLinearVelocity() - b2.GetLinearVelocity();
        float vn = std::fabs(rv.Dot(m.mWorldSpaceNormal));
        if (vn < 0.30f) return;
        bool pin1 = u1 >= kTagPin0, pin2 = u2 >= kTagPin0;
        int kind = -1;
        if ((u1 == kTagBall && pin2) || (u2 == kTagBall && pin1)) kind = Contact::BallPin;
        else if (pin1 && pin2) kind = Contact::PinPin;
        else if (pin1 || pin2) {
            JPH::uint64 o = pin1 ? u2 : u1;
            kind = (o == kTagLane || o == kTagDeck || o == kTagGutter) ? Contact::PinDeck : Contact::Wall;
        } else if (u1 == kTagBall || u2 == kTagBall) {
            JPH::uint64 o = u1 == kTagBall ? u2 : u1;
            if (o == kTagGutter) kind = Contact::Gutter;
            else if (o >= kTagWall && o < kTagPin0) kind = Contact::Wall;
        }
        if (kind < 0) return;
        float inten = std::min(1.0f, vn / 7.0f);
        // one event per kind per 30 ms: a burst of manifolds is one sound
        if (time - lastContactT[kind] < 0.03f && !contacts.empty()) {
            for (auto it = contacts.rbegin(); it != contacts.rend(); ++it)
                if (it->kind == kind) { it->intensity = std::max(it->intensity, inten); break; }
            return;
        }
        lastContactT[kind] = time;
        JPH::RVec3 p = m.GetWorldSpaceContactPointOn1(0);
        contacts.push_back({(Contact::Kind)kind, inten, (float)p.GetX(), (float)p.GetZ()});
    }
};

JoltPhysics::JoltPhysics() : w_(std::make_unique<World>()) { resetRack(mb::kFullRackMask); }
JoltPhysics::~JoltPhysics() = default;

void JoltPhysics::resetRack(mb::PinMask standing) {
    auto& bi = w_->system.GetBodyInterface();
    w_->removeBody(w_->ball);
    for (auto& p : w_->pins) w_->removeBody(p);
    rack_ = standing;
    for (int i = 0; i < 10; i++) {
        if (!(standing & (1u << i))) continue;
        JPH::BodyCreationSettings s(w_->pinShape, JPH::RVec3(kPinX[i], 0.001f, kPinZ[i]), JPH::Quat::sIdentity(),
                                    JPH::EMotionType::Dynamic, 1);
        s.mFriction = 0.28f;
        s.mRestitution = 0.32f;
        s.mOverrideMassProperties = JPH::EOverrideMassProperties::CalculateInertia;
        s.mMassPropertiesOverride.mMass = cfg::kPinMassKg;
        s.mAllowSleeping = true;
        s.mUserData = kTagPin0 + i;
        s.mLinearDamping = 0.01f;
        s.mAngularDamping = 0.05f;
        w_->pins[i] = bi.CreateAndAddBody(s, JPH::EActivation::DontActivate);
    }
    launched_ = false;
    settled_ = true;
    inGutter_ = false;
    time_ = 0.0f;
    passedDeckAt_ = -1.0f;
    steer_ = 0.0f;
    w_->time = 0.0f;
    w_->contacts.clear();
    for (float& t : w_->lastContactT) t = -1.0f;
}

void JoltPhysics::setBallAimOffset(float aimOffsetM) {
    if (!launched_) aim_ = std::clamp(aimOffsetM, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM);
}

void JoltPhysics::launchBall(const mb::ThrowParams& p) {
    auto& bi = w_->system.GetBodyInterface();
    w_->removeBody(w_->ball);
    aim_ = std::clamp(p.aimOffsetM, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM);
    JPH::BodyCreationSettings bs(w_->ballShape, JPH::RVec3(aim_, kBallR + 0.001f, kBallRestZ),
                                 JPH::Quat::sIdentity(), JPH::EMotionType::Dynamic, 1);
    bs.mFriction = 0.25f;
    bs.mRestitution = 0.12f;
    bs.mOverrideMassProperties = JPH::EOverrideMassProperties::CalculateInertia;
    bs.mMassPropertiesOverride.mMass = cfg::kBallMassKg;
    bs.mAllowSleeping = false;
    bs.mUserData = kTagBall;
    bs.mMotionQuality = JPH::EMotionQuality::LinearCast;
    bs.mLinearDamping = 0.0f;
    bs.mAngularDamping = 0.0f;
    w_->ball = bi.CreateAndAddBody(bs, JPH::EActivation::Activate);
    float power = std::clamp(p.power, 0.0f, 1.0f);
    float speed = cfg::kMinBallSpeedMps + power * (cfg::kMaxBallSpeedMps - cfg::kMinBallSpeedMps);
    float ang = std::clamp(p.launchAngleDeg, -cfg::kMaxLaunchAngleDeg, cfg::kMaxLaunchAngleDeg) * 3.14159265f / 180.0f;
    bi.SetLinearVelocity(w_->ball, JPH::Vec3(std::sin(ang) * speed, 0, -std::cos(ang) * speed));
    // Spin: mostly forward roll (-X axis); side rotation share hooks the ball
    // toward -X on the dry back end for positive spin (core convention).
    float spin = std::clamp(p.spin, -1.0f, 1.0f);
    float rev = 22.0f + 12.0f * std::fabs(spin);
    float rot = spin * 55.0f * 3.14159265f / 180.0f;
    float tilt = 18.0f * 3.14159265f / 180.0f;
    JPH::Vec3 axis(-std::cos(rot), std::sin(rot) * std::cos(tilt), std::sin(rot) * std::sin(tilt));
    bi.SetAngularVelocity(w_->ball, axis.Normalized() * rev);
    for (auto& id : w_->pins)
        if (!id.IsInvalid()) bi.ActivateBody(id);
    launched_ = true;
    settled_ = false;
    inGutter_ = false;
    time_ = 0.0f;
    passedDeckAt_ = -1.0f;
}

void JoltPhysics::applySteeringAcceleration(float accelXMps2) { steer_ = accelXMps2; }

void JoltPhysics::step(float dt) {
    auto& bi = w_->system.GetBodyInterface();
    if (launched_ && !w_->ball.IsInvalid()) {
        JPH::RVec3 pos = bi.GetPosition(w_->ball);
        float z = (float)pos.GetZ(), y = (float)pos.GetY();
        if (steer_ != 0.0f && z < cfg::kTiltWindowStartZ && z > cfg::kTiltWindowEndZ && y < 0.16f && !inGutter_)
            bi.AddForce(w_->ball, JPH::Vec3(steer_ * cfg::kBallMassKg, 0, 0));
    }
    w_->system.Update(dt, 1, w_->temp.get(), w_->jobs.get());
    time_ += dt;
    w_->time = time_;
    if (!launched_ || w_->ball.IsInvalid()) return;

    JPH::RVec3 pos = bi.GetPosition(w_->ball);
    float x = (float)pos.GetX(), y = (float)pos.GetY(), z = (float)pos.GetZ();
    if (!inGutter_ && z < -0.3f && z > -21.3f && std::fabs(x) > 0.56f && y < kBallR) inGutter_ = true;
    float speed = bi.GetLinearVelocity(w_->ball).Length();
    if (passedDeckAt_ < 0.0f && (z < kDeckEndZ || (time_ > 1.0f && speed < 0.05f) || y < -0.2f))
        passedDeckAt_ = time_;
    if (passedDeckAt_ >= 0.0f) {
        float since = time_ - passedDeckAt_;
        bool pinsQuiet = true;
        for (auto& id : w_->pins) {
            if (id.IsInvalid() || !bi.IsActive(id)) continue;
            if (bi.GetLinearVelocity(id).Length() > 0.06f || bi.GetAngularVelocity(id).Length() > 0.6f) {
                pinsQuiet = false;
                break;
            }
        }
        if ((since > 1.6f && pinsQuiet) || since > 3.2f) settled_ = true;
    }
}

mb::Vec3 JoltPhysics::ballPosition() const {
    if (!launched_ || w_->ball.IsInvalid()) return {aim_, kBallR, kBallRestZ};
    JPH::RVec3 p = w_->system.GetBodyInterface().GetPosition(w_->ball);
    return {(float)p.GetX(), (float)p.GetY(), (float)p.GetZ()};
}

mb::Vec3 JoltPhysics::ballVelocity() const {
    if (!launched_ || w_->ball.IsInvalid()) return {};
    JPH::Vec3 v = w_->system.GetBodyInterface().GetLinearVelocity(w_->ball);
    return {v.GetX(), v.GetY(), v.GetZ()};
}

void JoltPhysics::ballRotation(float out[4]) const {
    if (!launched_ || w_->ball.IsInvalid()) { out[0] = out[1] = out[2] = 0; out[3] = 1; return; }
    JPH::Quat q = w_->system.GetBodyInterface().GetRotation(w_->ball);
    out[0] = q.GetX(); out[1] = q.GetY(); out[2] = q.GetZ(); out[3] = q.GetW();
}

mb::PinMask JoltPhysics::standingMask() const {
    auto& bi = w_->system.GetBodyInterface();
    mb::PinMask m = 0;
    for (int i = 0; i < 10; i++) {
        if (w_->pins[i].IsInvalid()) continue;
        JPH::Vec3 up = bi.GetRotation(w_->pins[i]) * JPH::Vec3(0, 1, 0);
        JPH::RVec3 p = bi.GetPosition(w_->pins[i]);
        float dx = (float)p.GetX() - kPinX[i], dz = (float)p.GetZ() - kPinZ[i];
        // Upright and still on its spot (a pin that slid off the spot is down
        // for scoring too: the pinsetter can't re-spot it).
        if (up.GetY() > 0.75f && dx * dx + dz * dz < 0.04f && (float)p.GetY() > -0.05f) m |= (mb::PinMask)(1u << i);
    }
    return m;
}

std::array<mb::PinState, 10> JoltPhysics::pinStates() const {
    auto& bi = w_->system.GetBodyInterface();
    std::array<mb::PinState, 10> out{};
    mb::PinMask stand = standingMask();
    for (int i = 0; i < 10; i++) {
        mb::PinState& s = out[i];
        if (w_->pins[i].IsInvalid()) {
            // Swept by the pinsetter: parked out of sight under the deck.
            s.position = {kPinX[i], -3.0f, kPinZ[i]};
            s.standing = false;
            s.tiltDeg = 90.0f;
            continue;
        }
        JPH::RVec3 p = bi.GetPosition(w_->pins[i]);
        JPH::Quat q = bi.GetRotation(w_->pins[i]);
        s.position = {(float)p.GetX(), (float)p.GetY(), (float)p.GetZ()};
        s.rotation[0] = q.GetX(); s.rotation[1] = q.GetY(); s.rotation[2] = q.GetZ(); s.rotation[3] = q.GetW();
        JPH::Vec3 up = q * JPH::Vec3(0, 1, 0);
        s.tiltDeg = std::acos(std::clamp(up.GetY(), -1.0f, 1.0f)) * 57.29578f;
        s.fallDirectionDeg = std::atan2(up.GetX(), -up.GetZ()) * 57.29578f;
        s.standing = (stand >> i) & 1u;
    }
    return out;
}

std::vector<Contact> JoltPhysics::drainContacts() {
    std::vector<Contact> out;
    out.swap(w_->contacts);
    return out;
}

}  // namespace bowling_engine
