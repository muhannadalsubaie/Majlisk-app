// Majlisk bowling prototype: Filament (rendering) + Jolt (physics), offscreen.
// Renders stills and videos of simulated throws, and dumps sound events for audio.

#include <filament/Engine.h>
#include <filament/Renderer.h>
#include <filament/View.h>
#include <filament/Scene.h>
#include <filament/Camera.h>
#include <filament/SwapChain.h>
#include <filament/Viewport.h>
#include <filament/Material.h>
#include <filament/MaterialInstance.h>
#include <filament/VertexBuffer.h>
#include <filament/IndexBuffer.h>
#include <filament/RenderableManager.h>
#include <filament/TransformManager.h>
#include <filament/LightManager.h>
#include <filament/IndirectLight.h>
#include <filament/Skybox.h>
#include <filament/ColorGrading.h>
#include <filament/ToneMapper.h>
#include <filament/Texture.h>
#include <backend/PixelBufferDescriptor.h>
#include <utils/EntityManager.h>
#include <geometry/SurfaceOrientation.h>
#include <ktxreader/Ktx1Reader.h>
#include <image/Ktx1Bundle.h>
#include <math/mat4.h>
#include <math/quat.h>

#include <Jolt/Jolt.h>
#include <Jolt/RegisterTypes.h>
#include <Jolt/Core/Factory.h>
#include <Jolt/Core/TempAllocator.h>
#include <Jolt/Core/JobSystemSingleThreaded.h>
#include <Jolt/Physics/PhysicsSettings.h>
#include <Jolt/Physics/PhysicsSystem.h>
#include <Jolt/Physics/Collision/Shape/BoxShape.h>
#include <Jolt/Physics/Collision/Shape/SphereShape.h>
#include <Jolt/Physics/Collision/Shape/ConvexHullShape.h>
#include <Jolt/Physics/Collision/Shape/MeshShape.h>
#include <Jolt/Physics/Collision/Shape/OffsetCenterOfMassShape.h>
#include <Jolt/Physics/Body/BodyCreationSettings.h>
#include <Jolt/Physics/Body/BodyActivationListener.h>
#include <Jolt/Physics/Collision/ContactListener.h>

#include "mesh.h"
#include "../core/game.h"

#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <functional>
#include <map>
#include <mutex>
#include <string>
#include <vector>
#include <atomic>
#include <algorithm>

using namespace filament;
using namespace filament::math;
using utils::Entity;
using utils::EntityManager;

static std::string gMatDir = "build/mat";
static std::string gIblPath;
static float gLightScale = 35.0f;

// ------------------------------------------------------------------ geometry constants
static const float LANE_W = 1.0541f;
static const float HALF_W = LANE_W * 0.5f;
static const float GUTTER_W = 0.235f;
static const float PITCH = 1.70f;
static const float HEAD_PIN_Z = 18.288f;
static const float DECK_END = 19.42f;
static const float APPROACH = 4.6f;
static const float BALL_R = 0.1085f;
static const float PIN_H = 0.381f;
static const int NLANES = 7; // lanes -3..3, center lane 0 is played

static const float2 PIN_SPOTS[10] = {
    {0.0f, 18.288f},
    {0.1524f, 18.552f}, {-0.1524f, 18.552f},
    {0.3048f, 18.816f}, {0.0f, 18.816f}, {-0.3048f, 18.816f},
    {0.4572f, 19.080f}, {0.1524f, 19.080f}, {-0.1524f, 19.080f}, {-0.4572f, 19.080f},
};

static std::vector<float2> pinProfile() {
    // inches: (height, diameter) regulation-like profile
    const float in = 0.0254f;
    std::vector<float2> hd = {
        {0.0f, 2.03f}, {0.15f, 2.30f}, {0.75f, 2.83f}, {1.5f, 3.35f}, {2.25f, 3.80f}, {3.0f, 4.20f},
        {3.75f, 4.55f}, {4.5f, 4.766f}, {5.25f, 4.70f}, {6.0f, 4.45f}, {6.75f, 4.00f}, {7.5f, 3.40f},
        {8.25f, 2.70f}, {9.0f, 2.15f}, {9.6f, 1.86f}, {10.0f, 1.797f}, {10.5f, 1.84f}, {11.0f, 1.98f},
        {11.6f, 2.20f}, {12.2f, 2.42f}, {12.75f, 2.52f}, {13.3f, 2.42f}, {13.8f, 2.15f}, {14.25f, 1.75f},
        {14.6f, 1.25f}, {14.85f, 0.70f}, {14.97f, 0.25f}, {15.0f, 0.0f},
    };
    // Catmull-Rom resample for smoothness
    std::vector<float2> out;
    for (size_t i = 0; i + 1 < hd.size(); i++) {
        float2 p0 = hd[i > 0 ? i - 1 : i], p1 = hd[i], p2 = hd[i + 1], p3 = hd[i + 2 < hd.size() ? i + 2 : i + 1];
        int steps = 4;
        for (int s = 0; s < steps; s++) {
            float t = (float)s / steps, t2 = t * t, t3 = t2 * t;
            float2 p = 0.5f * ((2.0f * p1) + (-p0 + p2) * t + (2.0f * p0 - 5.0f * p1 + 4.0f * p2 - p3) * t2 +
                               (-p0 + 3.0f * p1 - 3.0f * p2 + p3) * t3);
            out.push_back({std::max(0.0f, p.y * 0.5f * in), p.x * in});
        }
    }
    out.push_back({0.0f, 15.0f * in});
    return out;
}

// ------------------------------------------------------------------ physics
namespace Layers {
    static constexpr JPH::ObjectLayer NON_MOVING = 0;
    static constexpr JPH::ObjectLayer MOVING = 1;
}
namespace BPLayers {
    static constexpr JPH::BroadPhaseLayer NON_MOVING(0);
    static constexpr JPH::BroadPhaseLayer MOVING(1);
}
class BPLayerInterface final : public JPH::BroadPhaseLayerInterface {
public:
    JPH::uint GetNumBroadPhaseLayers() const override { return 2; }
    JPH::BroadPhaseLayer GetBroadPhaseLayer(JPH::ObjectLayer l) const override {
        return l == Layers::NON_MOVING ? BPLayers::NON_MOVING : BPLayers::MOVING;
    }
#if defined(JPH_EXTERNAL_PROFILE) || defined(JPH_PROFILE_ENABLED)
    const char* GetBroadPhaseLayerName(JPH::BroadPhaseLayer) const override { return "L"; }
#endif
};
class ObjVsBP final : public JPH::ObjectVsBroadPhaseLayerFilter {
public:
    bool ShouldCollide(JPH::ObjectLayer a, JPH::BroadPhaseLayer b) const override {
        return a == Layers::MOVING || b == BPLayers::MOVING;
    }
};
class ObjPair final : public JPH::ObjectLayerPairFilter {
public:
    bool ShouldCollide(JPH::ObjectLayer a, JPH::ObjectLayer b) const override {
        return a == Layers::MOVING || b == Layers::MOVING;
    }
};

enum Tag : uint64_t { T_LANE = 1, T_GUTTER = 2, T_DECK = 3, T_PIT = 4, T_WALL = 5, T_BALL = 10, T_PIN = 20 };

struct SoundEvent {
    float t;
    int kind; // 0 ball-pin, 1 pin-pin, 2 pin-floor, 3 pin-wall, 4 ball-wall/gutter
    float3 p;
    float speed;
};

struct ThrowParams {
    float x = -0.30f;       // release lateral position (m), negative = bowler's right
    float angleDeg = 1.2f;  // aim angle, positive towards +x (left)
    float speed = 8.4f;     // m/s
    float revs = 330.0f;    // rpm
    float axisDeg = 50.0f;  // axis rotation (side spin share)
    float tiltDeg = 12.0f;  // axis tilt
};

#include "motion.h"
#include "swipe.h"
static Steering gSteer;   // tilt steering while the ball rolls (motion controls)

struct SimFrame {
    float3 ballP; quatf ballQ;
    float3 pinP[10]; quatf pinQ[10];
    float ballSpeed;
    bool ballOnLane;
    bool ballInGutter;
};

struct SimResult {
    std::vector<SimFrame> frames; // at SIM_HZ
    std::vector<SoundEvent> sounds;
    int pinsDown = 0;
    std::vector<int> standing;
    float impactT = -1;
    float entryX = 0;
    uint16_t standingMask = 0;     // pins still up after this ball (bitmask, pin 1 = bit 0)
    bool gutter = false;           // the ball ended in a gutter before the pins
};

static const int SIM_HZ = 240;

static float gFrScale = 1.0f;
// Oil pattern: friction of the ball on the lane along its length.
static float laneFriction(float z) {
    float t = std::clamp((z - 3.0f) / 11.0f, 0.0f, 1.0f);
    return 0.015f + (0.13f - 0.015f) * (t * t * (3 - 2 * t)) * gFrScale;
}

class Contacts : public JPH::ContactListener {
public:
    void applyOil(const JPH::Body& b1, const JPH::Body& b2, const JPH::ContactManifold& m, JPH::ContactSettings& s) {
        uint64_t t1 = b1.GetUserData(), t2 = b2.GetUserData();
        if ((t1 == T_LANE && t2 == T_BALL) || (t1 == T_BALL && t2 == T_LANE)) {
            s.mCombinedFriction = laneFriction((float)m.GetWorldSpaceContactPointOn1(0).GetZ());
        } else if ((t1 == T_LANE && t2 >= T_PIN) || (t1 >= T_PIN && t2 == T_LANE)) {
            s.mCombinedFriction = 0.2f;
        }
    }
    void OnContactPersisted(const JPH::Body& b1, const JPH::Body& b2, const JPH::ContactManifold& m,
            JPH::ContactSettings& s) override {
        applyOil(b1, b2, m, s);
    }
    std::mutex mu;
    std::vector<SoundEvent>* out = nullptr;
    float* now = nullptr;
    JPH::BodyInterface* bi = nullptr;
    std::map<std::pair<uint32_t, uint32_t>, float> last;
    void OnContactAdded(const JPH::Body& b1, const JPH::Body& b2, const JPH::ContactManifold& m,
            JPH::ContactSettings& s) override {
        applyOil(b1, b2, m, s);
        JPH::RVec3 cp = m.GetWorldSpaceContactPointOn1(0);
        JPH::Vec3 v1 = b1.GetPointVelocity(cp), v2 = b2.GetPointVelocity(cp);
        float vn = std::abs((v1 - v2).Dot(m.mWorldSpaceNormal));
        if (vn < 0.08f) return;
        uint64_t t1 = b1.GetUserData(), t2 = b2.GetUserData();
        auto cls = [](uint64_t t) { return t >= T_PIN ? T_PIN : t; };
        uint64_t a = cls(t1), b = cls(t2);
        if (a > b) std::swap(a, b);
        int kind;
        if (b == T_PIN && a == T_BALL) kind = 0;
        else if (a == T_PIN && b == T_PIN) kind = 1;
        else if (b == T_PIN && (a == T_DECK || a == T_LANE || a == T_PIT || a == T_GUTTER)) kind = 2;
        else if (b == T_PIN && a == T_WALL) kind = 3;
        else if (b == T_BALL) kind = 4;
        else return;
        std::lock_guard<std::mutex> g(mu);
        auto key = std::make_pair(b1.GetID().GetIndexAndSequenceNumber(), b2.GetID().GetIndexAndSequenceNumber());
        auto it = last.find(key);
        if (it != last.end() && *now - it->second < 0.04f) return;
        last[key] = *now;
        out->push_back({*now, kind, float3(cp.GetX(), cp.GetY(), cp.GetZ()), vn});
    }
};

struct Physics {
    JPH::TempAllocatorImpl* temp = nullptr;
    JPH::JobSystemSingleThreaded* jobs = nullptr;
    BPLayerInterface bpl; ObjVsBP ovb; ObjPair op;
    JPH::PhysicsSystem sys;
    Contacts contacts;
    JPH::BodyID ball;
    JPH::BodyID pins[10];
    float now = 0;
};

static void physicsGlobalInit() {
    static bool done = false;
    if (done) return;
    done = true;
    JPH::RegisterDefaultAllocator();
    JPH::Factory::sInstance = new JPH::Factory();
    JPH::RegisterTypes();
}

static JPH::BodyID addStaticBox(Physics& ph, JPH::Vec3 c, JPH::Vec3 h, float friction, float rest, uint64_t tag) {
    JPH::BodyInterface& bi = ph.sys.GetBodyInterface();
    JPH::BodyCreationSettings s(new JPH::BoxShape(h, 0.0f), JPH::RVec3(c), JPH::Quat::sIdentity(),
            JPH::EMotionType::Static, Layers::NON_MOVING);
    s.mFriction = friction; s.mRestitution = rest; s.mUserData = tag;
    return bi.CreateAndAddBody(s, JPH::EActivation::DontActivate);
}

static JPH::Ref<JPH::Shape> gPinShape;

static void buildPhysics(Physics& ph, const ThrowParams& tp, SimResult& res) {
    physicsGlobalInit();
    if (getenv("FRS")) gFrScale = atof(getenv("FRS"));
    ph.temp = new JPH::TempAllocatorImpl(32 * 1024 * 1024);
    ph.jobs = new JPH::JobSystemSingleThreaded(JPH::cMaxPhysicsJobs);
    ph.sys.Init(1024, 0, 4096, 4096, ph.bpl, ph.ovb, ph.op);
    ph.sys.SetGravity(JPH::Vec3(0, -9.81f, 0));
    ph.sys.SetCombineFriction([](const JPH::Body& a, const JPH::SubShapeID&, const JPH::Body& b, const JPH::SubShapeID&) {
        return a.GetFriction() * b.GetFriction();
    });
    JPH::PhysicsSettings ps = ph.sys.GetPhysicsSettings();
    ps.mNumVelocitySteps = 12;
    ps.mNumPositionSteps = 4;
    ph.sys.SetPhysicsSettings(ps);
    ph.contacts.out = &res.sounds;
    ph.contacts.now = &ph.now;
    ph.sys.SetContactListener(&ph.contacts);

    // lane: approach + oil, dry backend, pin deck
    // one continuous lane body (no internal edges); oil pattern friction is set per contact
    addStaticBox(ph, {0, -0.1f, (-APPROACH + DECK_END) * 0.5f}, {HALF_W + 0.002f, 0.1f, (DECK_END + APPROACH) * 0.5f}, 0.1f, 0.1f, T_LANE);
    // gutters (mesh)
    for (int side = -1; side <= 1; side += 2) {
        MeshData g;
        float x0 = side < 0 ? -HALF_W - GUTTER_W : HALF_W;
        addGutter(g, x0, x0 + GUTTER_W, 0.0f, DECK_END, 0.05f, 12);
        JPH::TriangleList tl;
        for (size_t i = 0; i < g.idx.size(); i += 3) {
            auto P = [&](uint32_t k) { return JPH::Float3(g.pos[k].x, g.pos[k].y, g.pos[k].z); };
            tl.push_back(JPH::Triangle(P(g.idx[i]), P(g.idx[i + 1]), P(g.idx[i + 2])));
        }
        JPH::MeshShapeSettings ms(tl);
        auto r = ms.Create();
        JPH::BodyCreationSettings s(r.Get(), JPH::RVec3::sZero(), JPH::Quat::sIdentity(), JPH::EMotionType::Static, Layers::NON_MOVING);
        s.mFriction = 0.3f; s.mRestitution = 0.1f; s.mUserData = T_GUTTER;
        ph.sys.GetBodyInterface().CreateAndAddBody(s, JPH::EActivation::DontActivate);
        // gutter outer lip / capping
        addStaticBox(ph, {side * (HALF_W + GUTTER_W + 0.05f), 0.0f, DECK_END * 0.5f}, {0.05f, 0.06f, DECK_END * 0.5f}, 0.3f, 0.2f, T_WALL);
        // kickbacks at the deck
        addStaticBox(ph, {side * (HALF_W + GUTTER_W + 0.03f), 0.45f, 19.0f}, {0.03f, 0.55f, 2.0f}, 0.3f, 0.55f, T_WALL);
    }
    // pit floor and back cushion
    addStaticBox(ph, {0, -0.35f, 20.3f}, {1.2f, 0.1f, 0.88f}, 0.5f, 0.05f, T_PIT);
    addStaticBox(ph, {0, 0.3f, 21.1f}, {1.2f, 0.8f, 0.05f}, 0.6f, 0.02f, T_WALL);

    // pins
    if (!gPinShape) {
        auto prof = pinProfile();
        JPH::Array<JPH::Vec3> pts;
        for (size_t i = 0; i < prof.size(); i += 2) {
            for (int s = 0; s < 16; s++) {
                float a = 2.0f * (float)M_PI * s / 16;
                pts.push_back(JPH::Vec3(prof[i].x * std::cos(a), prof[i].y, prof[i].x * std::sin(a)));
            }
        }
        JPH::ConvexHullShapeSettings hs(pts, 0.002f);
        auto r = hs.Create();
        // real pins carry their weight low: shift COM a bit down
        JPH::Vec3 com = r.Get()->GetCenterOfMass();
        JPH::OffsetCenterOfMassShapeSettings os(JPH::Vec3(0, 0.140f - com.GetY(), 0), r.Get());
        gPinShape = os.Create().Get();
    }
    for (int i = 0; i < 10; i++) {
        JPH::BodyCreationSettings s(gPinShape, JPH::RVec3(PIN_SPOTS[i].x, 0.0005f, PIN_SPOTS[i].y), JPH::Quat::sIdentity(),
                JPH::EMotionType::Dynamic, Layers::MOVING);
        s.mOverrideMassProperties = JPH::EOverrideMassProperties::CalculateInertia;
        s.mMassPropertiesOverride.mMass = 1.53f;
        s.mFriction = 0.40f; s.mRestitution = 0.55f;
        s.mLinearDamping = 0.02f; s.mAngularDamping = 0.05f;
        s.mUserData = T_PIN + i;
        s.mMotionQuality = JPH::EMotionQuality::LinearCast;
        ph.pins[i] = ph.sys.GetBodyInterface().CreateAndAddBody(s, JPH::EActivation::DontActivate);
    }
    // ball
    {
        JPH::BodyCreationSettings s(new JPH::SphereShape(BALL_R), JPH::RVec3(tp.x, BALL_R + 0.0005f, 0.25f), JPH::Quat::sIdentity(),
                JPH::EMotionType::Dynamic, Layers::MOVING);
        s.mOverrideMassProperties = JPH::EOverrideMassProperties::CalculateInertia;
        s.mMassPropertiesOverride.mMass = 6.8f;
        s.mFriction = 1.0f; s.mRestitution = 0.08f;
        s.mLinearDamping = 0.0f; s.mAngularDamping = 0.0f;
        s.mUserData = T_BALL;
        s.mMotionQuality = JPH::EMotionQuality::LinearCast;
        s.mAllowSleeping = false;
        ph.ball = ph.sys.GetBodyInterface().CreateAndAddBody(s, JPH::EActivation::Activate);
        float a = tp.angleDeg * (float)M_PI / 180.0f;
        JPH::Vec3 dir(std::sin(a), 0, std::cos(a));
        JPH::Vec3 v = dir * tp.speed;
        float w = tp.revs * 2.0f * (float)M_PI / 60.0f;
        float ax = tp.axisDeg * (float)M_PI / 180.0f, tl = tp.tiltDeg * (float)M_PI / 180.0f;
        // forward roll axis is +x for travel along +z; side rotation turns the axis towards -z
        // (makes the ball hook to +x, the bowler's left, for a right-hander).
        JPH::Vec3 axis(std::cos(ax) * std::cos(tl), std::sin(tl), -std::sin(ax) * std::cos(tl));
        // rotate axis by aim angle around y
        JPH::Vec3 axisR(axis.GetX() * std::cos(a) + axis.GetZ() * std::sin(a), axis.GetY(),
                       -axis.GetX() * std::sin(a) + axis.GetZ() * std::cos(a));
        ph.sys.GetBodyInterface().SetLinearAndAngularVelocity(ph.ball, v, axisR * w);
    }
    ph.sys.OptimizeBroadPhase();
}

// pinsUp: bitmask of the pins standing before this ball (pin 1 = bit 0); knocked pins of the frame are gone
static SimResult simulate(const ThrowParams& tp, float duration, bool withPins = true, uint16_t pinsUp = 0x3FF) {
    SimResult res;
    Physics ph;
    buildPhysics(ph, tp, res);
    JPH::BodyInterface& bi = ph.sys.GetBodyInterface();
    bool up[10];
    for (int i = 0; i < 10; i++) {
        up[i] = withPins && ((pinsUp >> i) & 1);
        if (!up[i]) bi.RemoveBody(ph.pins[i]);
    }
    int steps = (int)(duration * SIM_HZ);
    float dt = 1.0f / SIM_HZ;
    bool entered = false;
    for (int s = 0; s <= steps; s++) {
        SimFrame f;
        JPH::RVec3 bp; JPH::Quat bq;
        bi.GetPositionAndRotation(ph.ball, bp, bq);
        f.ballP = {bp.GetX(), bp.GetY(), bp.GetZ()};
        f.ballQ = quatf(bq.GetW(), bq.GetX(), bq.GetY(), bq.GetZ());
        JPH::Vec3 bv = bi.GetLinearVelocity(ph.ball);
        f.ballSpeed = bv.Length();
        f.ballOnLane = std::abs(bp.GetX()) < HALF_W && bp.GetY() < BALL_R + 0.01f && bp.GetZ() < DECK_END;
        f.ballInGutter = std::abs(bp.GetX()) >= HALF_W && bp.GetY() < BALL_R + 0.01f && bp.GetZ() < DECK_END;
        for (int i = 0; i < 10; i++) {
            JPH::RVec3 p; JPH::Quat q;
            bi.GetPositionAndRotation(ph.pins[i], p, q);
            f.pinP[i] = {p.GetX(), p.GetY(), p.GetZ()};
            f.pinQ[i] = quatf(q.GetW(), q.GetX(), q.GetY(), q.GetZ());
        }
        if (!entered && bp.GetZ() >= HEAD_PIN_Z - 0.12f - BALL_R) { entered = true; res.entryX = bp.GetX(); }
        if (f.ballInGutter && bp.GetZ() < HEAD_PIN_Z - 0.5f) res.gutter = true;
        res.frames.push_back(f);
        if (s == steps) break;
        ph.now = s * dt;
        // tilt steering: gradual sideways drift on top of the physics, stops before the pins
        if (gSteer.gx && f.ballOnLane && bp.GetZ() < HEAD_PIN_Z - Steering::STOP_BEFORE) {
            float d = gSteer.step(ph.now, dt);
            if (d != 0) bi.SetLinearVelocity(ph.ball, bv + JPH::Vec3(d, 0, 0));
        }
        // light wake-up of pins once the ball gets close
        if (withPins && bp.GetZ() > 17.0f) for (int i = 0; i < 10; i++) if (up[i]) bi.ActivateBody(ph.pins[i]);
        ph.sys.Update(dt, 1, ph.temp, ph.jobs);
    }
    for (auto& e : res.sounds) if (e.kind == 0) { res.impactT = e.t; break; }
    if (withPins) {
        const SimFrame& last = res.frames.back();
        for (int i = 0; i < 10; i++) {
            if (!up[i]) continue;
            // standing: upright and still near its spot
            float3 upv = last.pinQ[i] * float3(0, 1, 0);
            bool standing = upv.y > 0.95f && last.pinP[i].y > -0.01f && last.pinP[i].z < DECK_END;
            if (standing) { res.standing.push_back(i + 1); res.standingMask |= 1 << i; } else res.pinsDown++;
        }
    }
    // cleanup
    for (int i = 0; i < 10; i++) if (up[i]) { bi.RemoveBody(ph.pins[i]); }
    return res;
}

// ------------------------------------------------------------------ rendering
struct GpuMesh { VertexBuffer* vb; IndexBuffer* ib; Box box; };

static GpuMesh upload(Engine* e, const MeshData& m) {
    size_t n = m.pos.size();
    auto* quats = new short4[n];
    {
        auto* so = geometry::SurfaceOrientation::Builder()
                .vertexCount(n).normals(m.nrm.data()).build();
        so->getQuats(quats, n);
        delete so;
    }
    auto* pos = new float3[n]; memcpy(pos, m.pos.data(), n * sizeof(float3));
    auto* uv = new float2[n]; memcpy(uv, m.uv.data(), n * sizeof(float2));
    auto* idx = new uint32_t[m.idx.size()]; memcpy(idx, m.idx.data(), m.idx.size() * 4);
    VertexBuffer* vb = VertexBuffer::Builder()
            .vertexCount(n).bufferCount(3)
            .attribute(VertexAttribute::POSITION, 0, VertexBuffer::AttributeType::FLOAT3)
            .attribute(VertexAttribute::TANGENTS, 1, VertexBuffer::AttributeType::SHORT4)
            .normalized(VertexAttribute::TANGENTS)
            .attribute(VertexAttribute::UV0, 2, VertexBuffer::AttributeType::FLOAT2)
            .build(*e);
    auto del = [](void* buf, size_t, void*) { delete[] (char*)buf; };
    vb->setBufferAt(*e, 0, VertexBuffer::BufferDescriptor(pos, n * sizeof(float3), del));
    vb->setBufferAt(*e, 1, VertexBuffer::BufferDescriptor(quats, n * sizeof(short4), del));
    vb->setBufferAt(*e, 2, VertexBuffer::BufferDescriptor(uv, n * sizeof(float2), del));
    IndexBuffer* ib = IndexBuffer::Builder().indexCount(m.idx.size()).bufferType(IndexBuffer::IndexType::UINT).build(*e);
    ib->setBuffer(*e, IndexBuffer::BufferDescriptor(idx, m.idx.size() * 4, del));
    float3 mn(1e9f), mx(-1e9f);
    for (auto& p : m.pos) { mn = min(mn, p); mx = max(mx, p); }
    Box b; b.set(mn, mx);
    return {vb, ib, b};
}

static Material* loadMat(Engine* e, const char* name) {
    std::string path = gMatDir + "/" + name + ".filamat";
    std::ifstream f(path, std::ios::binary);
    if (!f) { fprintf(stderr, "missing %s\n", path.c_str()); exit(1); }
    std::vector<char> d((std::istreambuf_iterator<char>(f)), std::istreambuf_iterator<char>());
    return Material::Builder().package(d.data(), d.size()).build(*e);
}

struct Scene3D {
    Engine* engine = nullptr;
    SwapChain* swap = nullptr;
    Renderer* renderer = nullptr;
    View* view = nullptr;
    Scene* scene = nullptr;
    Camera* cam = nullptr;
    Entity camEnt;
    Material *mLane, *mPin, *mBall, *mStd, *mNeon;
    Entity ball;
    Entity pins[10];
    int W = 1280, H = 720;
    std::vector<uint8_t> pixels;
};

static MaterialInstance* stdMat(Scene3D& s, float3 color, float rough, float metal = 0, float cc = 0, float3 em = float3(0)) {
    MaterialInstance* mi = s.mStd->createInstance();
    mi->setParameter("baseColor", color);
    mi->setParameter("roughness", rough);
    mi->setParameter("metallic", metal);
    mi->setParameter("clearCoat", cc);
    mi->setParameter("emissive", em);
    return mi;
}

static Entity addRenderable(Scene3D& s, const GpuMesh& g, MaterialInstance* mi, bool shadows = true, mat4f xf = mat4f()) {
    Entity e = EntityManager::get().create();
    RenderableManager::Builder(1)
            .boundingBox(g.box)
            .geometry(0, RenderableManager::PrimitiveType::TRIANGLES, g.vb, g.ib)
            .material(0, mi)
            .castShadows(shadows)
            .receiveShadows(true)
            .culling(true)
            .build(*s.engine, e);
    s.scene->addEntity(e);
    auto& tm = s.engine->getTransformManager();
    tm.setTransform(tm.getInstance(e), xf);
    return e;
}

static void addSpot(Scene3D& s, float3 pos, float3 target, float lumens, float inner, float outer, bool shadows,
        float3 color = {1.0f, 0.95f, 0.88f}, float falloff = 12.0f) {
    Entity e = EntityManager::get().create();
    LightManager::ShadowOptions so;
    so.mapSize = 1024;
    so.shadowBulbRadius = 0.05f;
    so.normalBias = 0.5f;
    so.screenSpaceContactShadows = true;
    so.stepCount = 16;
    so.maxShadowDistance = 0.15f;
    LightManager::Builder(LightManager::Type::FOCUSED_SPOT)
            .position(pos)
            .direction(normalize(target - pos))
            .color(color)
            .intensity(lumens * gLightScale)
            .spotLightCone(inner, outer)
            .falloff(falloff)
            .castShadows(shadows)
            .shadowOptions(so)
            .build(*s.engine, e);
    s.scene->addEntity(e);
}

static void addPoint(Scene3D& s, float3 pos, float lumens, float3 color, float falloff) {
    Entity e = EntityManager::get().create();
    LightManager::Builder(LightManager::Type::POINT)
            .position(pos).color(color).intensity(lumens * gLightScale).falloff(falloff)
            .build(*s.engine, e);
    s.scene->addEntity(e);
}

#include "venue.h"

static void buildScene(Scene3D& s) {
    Engine* e = s.engine;
    s.mLane = loadMat(e, "lane");
    s.mPin = loadMat(e, "pin");
    s.mBall = loadMat(e, "ball");
    s.mStd = loadMat(e, "std");
    s.mNeon = loadMat(e, "neon");
    gMatTex = loadMat(e, "tex");
    gMatGlow = loadMat(e, "glow");
    gMatScreen = loadMat(e, "screen");
    gMatSadu = loadMat(e, "sadu");

    // ----- IBL
    {
        std::ifstream f(gIblPath, std::ios::binary);
        std::vector<uint8_t> d((std::istreambuf_iterator<char>(f)), std::istreambuf_iterator<char>());
        auto* bundle = new image::Ktx1Bundle(d.data(), (uint32_t)d.size());
        float3 sh[9];
        bundle->getSphericalHarmonics(sh);
        // the HDR is an outdoor sky: neutralise its colour so indoor surfaces (ceiling!) don't pick up blue
        for (auto& c : sh) { float l = dot(c, float3(0.2126f, 0.7152f, 0.0722f)); c = float3(l) * float3(1.0f, 0.93f, 0.84f); }
        Texture* tex = ktxreader::Ktx1Reader::createTexture(e, bundle, false);
        IndirectLight* ibl = IndirectLight::Builder()
                .reflections(tex)
                .irradiance(3, sh)
                .intensity(getenv("IBLI") ? atof(getenv("IBLI")) : gTheme->ibl)
                .build(*e);
        s.scene->setIndirectLight(ibl);
    }

    // ----- meshes
    MeshData laneM;
    addQuad(laneM, {-HALF_W, 0, -APPROACH}, {-HALF_W, 0, DECK_END}, {HALF_W, 0, DECK_END}, {HALF_W, 0, -APPROACH}, {0, 1, 0},
            {-HALF_W, -APPROACH}, {-HALF_W, DECK_END}, {HALF_W, DECK_END}, {HALF_W, -APPROACH});
    GpuMesh laneG = upload(e, laneM);

    MeshData gutL, gutR;
    addGutter(gutL, -HALF_W - GUTTER_W, -HALF_W, 0.0f, DECK_END, 0.05f, 16);
    addGutter(gutR, HALF_W, HALF_W + GUTTER_W, 0.0f, DECK_END, 0.05f, 16);
    GpuMesh gutLG = upload(e, gutL), gutRG = upload(e, gutR);

    MeshData pinM; addLathe(pinM, pinProfile(), 48);
    GpuMesh pinG = upload(e, pinM);
    MeshData ballM; addSphere(ballM, BALL_R, 64, 96);
    GpuMesh ballG = upload(e, ballM);

    MaterialInstance* laneMI = s.mLane->createInstance();
    laneMI->setParameter("laneTint", gTheme->laneTint);
    laneMI->setParameter("laneDark", gTheme->laneDark);
    MaterialInstance* gutterMI = stdMat(s, {0.035f, 0.036f, 0.04f}, 0.28f, 0.0f, 0.6f);
    MaterialInstance* capMI = stdMat(s, {0.02f, 0.02f, 0.025f}, 0.2f, 0.0f, 1.0f);
    MaterialInstance* kickMI = stdMat(s, {0.008f, 0.012f, 0.035f}, 0.55f, 0.0f, 0.25f);
    MaterialInstance* darkMI = stdMat(s, {0.01f, 0.01f, 0.012f}, 0.9f);
    MaterialInstance* carpetMI = stdMat(s, {0.03f, 0.02f, 0.06f}, 0.95f);
    MaterialInstance* wallMI = stdMat(s, {0.02f, 0.018f, 0.03f}, 0.8f);
    MaterialInstance* stripMI = stdMat(s, {1, 1, 1}, 0.5f, 0, 0, float3(2500.0f, 2400.0f, 2200.0f));
    MaterialInstance* pinMI = s.mPin->createInstance();

    float lanesX[NLANES];
    for (int i = 0; i < NLANES; i++) lanesX[i] = (i - NLANES / 2) * PITCH;

    for (int i = 0; i < NLANES; i++) {
        float cx = lanesX[i];
        mat4f T = mat4f::translation(float3(cx, 0, 0));
        addRenderable(s, laneG, laneMI, false, T);
        addRenderable(s, gutLG, gutterMI, false, T);
        addRenderable(s, gutRG, gutterMI, false, T);
        // capping to the right of this lane (between lanes)
        if (i < NLANES - 1) {
            float x0 = cx + HALF_W + GUTTER_W, x1 = lanesX[i + 1] - HALF_W - GUTTER_W;
            MeshData cap; addBox(cap, {(x0 + x1) * 0.5f, 0.03f, (0.0f + 17.3f) * 0.5f}, {(x1 - x0) * 0.5f, 0.03f, 17.3f * 0.5f});
            addRenderable(s, upload(e, cap), capMI, true);
            // approach filler between lanes
            MeshData ap; addBox(ap, {(x0 + x1) * 0.5f + 0.0f, -0.01f, -APPROACH * 0.5f}, {(x1 - x0) * 0.5f + GUTTER_W + 0.001f, 0.01f, APPROACH * 0.5f});
            addRenderable(s, upload(e, ap), stdMat(s, gTheme->laneDark > 0.5f ? float3(0.035f, 0.033f, 0.032f) : float3(0.55f, 0.36f, 0.2f), 0.3f, 0, 0.6f), false);
            // kickback panels between decks
            MeshData kb; addBox(kb, {(x0 + x1) * 0.5f, 0.48f, 19.1f}, {(x1 - x0) * 0.5f + 0.03f, 0.48f, 1.8f});
            addRenderable(s, upload(e, kb), kickMI, true);
        }
        // pit: dark hole behind deck + curtain
        MeshData pit; addBox(pit, {cx, -0.4f, 20.3f}, {HALF_W + GUTTER_W + 0.1f, 0.05f, 0.9f});
        addRenderable(s, upload(e, pit), darkMI, false);
        MeshData cur; addBox(cur, {cx, 0.5f, 21.15f}, {HALF_W + GUTTER_W + 0.1f, 0.9f, 0.05f});
        addRenderable(s, upload(e, cur), darkMI, false);
        // pins for neighbour lanes are static
        if (i != NLANES / 2) {
            for (int k = 0; k < 10; k++) {
                addRenderable(s, pinG, pinMI, true, mat4f::translation(float3(cx + PIN_SPOTS[k].x, 0, PIN_SPOTS[k].y)));
            }
        }
        // pin deck light for this lane
        addSpot(s, {cx, 0.92f, 17.5f}, {cx, 0.0f, 18.75f}, 9000.0f, 0.5f, 0.95f, i == NLANES / 2 || std::abs(i - NLANES / 2) == 1, {1.0f, 0.97f, 0.92f}, 4.0f);
    }
    buildVenue(s, lanesX, NLANES, ballG);

    // played lane: dynamic pins and ball
    for (int k = 0; k < 10; k++) {
        s.pins[k] = addRenderable(s, pinG, pinMI, true, mat4f::translation(float3(PIN_SPOTS[k].x, 0, PIN_SPOTS[k].y)));
    }
    MaterialInstance* ballMI = s.mBall->createInstance();
    ballMI->setParameter("colorA", float3(0.18f, 0.01f, 0.30f));
    ballMI->setParameter("colorB", float3(0.85f, 0.10f, 0.55f));
    ballMI->setParameter("colorC", float3(0.95f, 0.75f, 0.95f));
    s.ball = addRenderable(s, ballG, ballMI, true, mat4f::translation(float3(0, BALL_R, -1)));

    // lights along the lane (ceiling spots)
    for (float z : {-2.0f, 3.0f, 8.0f, 13.0f}) {
        addSpot(s, {0.0f, 3.3f, z}, {0.0f, 0.0f, z + 1.2f}, 14000.0f, 0.35f, 0.75f, true, {1.0f, 0.93f, 0.82f}, 7.0f);
        for (int i = 0; i < NLANES; i++) if (i != NLANES / 2) {
            addSpot(s, {lanesX[i], 3.3f, z}, {lanesX[i], 0.0f, z + 1.2f}, 14000.0f, 0.35f, 0.75f, false, {1.0f, 0.93f, 0.82f}, 7.0f);
        }
    }
}

static void setupView(Scene3D& s) {
    View* v = s.view;
    v->setViewport({0, 0, (uint32_t)s.W, (uint32_t)s.H});
    v->setScene(s.scene);
    v->setCamera(s.cam);
    v->setPostProcessingEnabled(true);
    v->setAntiAliasing(View::AntiAliasing::FXAA);
    TemporalAntiAliasingOptions taa; taa.enabled = true; taa.feedback = 0.1f;
    v->setTemporalAntiAliasingOptions(taa);
    AmbientOcclusionOptions ao; ao.enabled = true; ao.radius = 0.25f; ao.intensity = 1.0f; ao.quality = QualityLevel::HIGH;
    ao.resolution = 1.0f;
    v->setAmbientOcclusionOptions(ao);
    BloomOptions bl; bl.enabled = true; bl.strength = 0.08f; bl.levels = 7; bl.quality = QualityLevel::HIGH;
    v->setBloomOptions(bl);
    ScreenSpaceReflectionsOptions ssr; ssr.enabled = !getenv("NOSSR"); ssr.maxDistance = 8.0f; ssr.thickness = 0.25f; ssr.stride = 1.0f;
    v->setScreenSpaceReflectionsOptions(ssr);
    VignetteOptions vg; vg.enabled = true; vg.midPoint = 0.6f; vg.roundness = 0.6f; vg.feather = 0.6f;
    v->setVignetteOptions(vg);
    v->setShadowType(View::ShadowType::PCSS);
    v->setShadowingEnabled(true);
    AgxToneMapper tm(AgxToneMapper::AgxLook::PUNCHY);
    ColorGrading* cg = ColorGrading::Builder().toneMapper(&tm).build(*s.engine);
    v->setColorGrading(cg);
    // camera exposure (indoor)
    s.cam->setExposure(getenv("AP") ? atof(getenv("AP")) : 4.0f, 1.0f / 60.0f, 100.0f);
}

static void initRender(Scene3D& s, int W, int H) {
    s.W = W; s.H = H;
    s.engine = Engine::Builder().backend(Engine::Backend::VULKAN).build();
    s.swap = s.engine->createSwapChain(W, H, SwapChain::CONFIG_READABLE);
    s.renderer = s.engine->createRenderer();
    Renderer::ClearOptions co; co.clearColor = {0, 0, 0, 1}; co.clear = true;
    s.renderer->setClearOptions(co);
    s.scene = s.engine->createScene();
    s.view = s.engine->createView();
    s.camEnt = EntityManager::get().create();
    s.cam = s.engine->createCamera(s.camEnt);
    s.pixels.resize((size_t)W * H * 4);
    buildScene(s);
    setupView(s);
}

static void setCamera(Scene3D& s, float3 eye, float3 target, float fovDeg, float focusDist = 0) {
    s.cam->setProjection(fovDeg, (double)s.W / s.H, 0.05, 80.0, Camera::Fov::VERTICAL);
    s.cam->lookAt(eye, target, {0, 1, 0});
    if (focusDist > 0) s.cam->setFocusDistance(focusDist);
}

static void applyFrame(Scene3D& s, const SimFrame& f) {
    auto& tm = s.engine->getTransformManager();
    tm.setTransform(tm.getInstance(s.ball), mat4f::translation(f.ballP) * mat4f(f.ballQ));
    for (int i = 0; i < 10; i++) {
        tm.setTransform(tm.getInstance(s.pins[i]), mat4f::translation(f.pinP[i]) * mat4f(f.pinQ[i]));
    }
}

static std::atomic<bool> gReadDone;

static const uint8_t* renderFrame(Scene3D& s, bool read = true) {
    gReadDone = false;
    // keep trying until the renderer accepts a frame
    for (int tries = 0; tries < 50; tries++) {
        if (s.renderer->beginFrame(s.swap)) {
            s.renderer->render(s.view);
            if (read) {
                backend::PixelBufferDescriptor pbd(s.pixels.data(), s.pixels.size(),
                        backend::PixelDataFormat::RGBA, backend::PixelDataType::UBYTE,
                        [](void*, size_t, void*) { gReadDone = true; });
                s.renderer->readPixels(0, 0, s.W, s.H, std::move(pbd));
            }
            s.renderer->endFrame();
            s.engine->flushAndWait();
            if (read) {
                while (!gReadDone) s.engine->flushAndWait();
            }
            return s.pixels.data();
        }
        s.engine->flushAndWait();
    }
    fprintf(stderr, "frame skipped\n");
    return s.pixels.data();
}

static void writePPMFlipped(const char* path, const uint8_t* px, int W, int H) {
    FILE* f = fopen(path, "wb");
    fprintf(f, "P6\n%d %d\n255\n", W, H);
    std::vector<uint8_t> row(W * 3);
    for (int y = 0; y < H; y++) {
        for (int x = 0; x < W; x++) {
            const uint8_t* p = px + ((size_t)y * W + x) * 4;
            row[x * 3] = p[0]; row[x * 3 + 1] = p[1]; row[x * 3 + 2] = p[2];
        }
        fwrite(row.data(), 1, row.size(), f);
    }
    fclose(f);
}

// ------------------------------------------------------------------ shots
static float3 lerp3(float3 a, float3 b, float t) { return a + (b - a) * t; }
static float smooth(float t) { t = std::clamp(t, 0.0f, 1.0f); return t * t * (3 - 2 * t); }
#include "turn.h"

static SimFrame sampleSim(const SimResult& r, float t) {
    float fi = t * SIM_HZ;
    int i = std::clamp((int)fi, 0, (int)r.frames.size() - 1);
    int j = std::min(i + 1, (int)r.frames.size() - 1);
    float a = std::clamp(fi - i, 0.0f, 1.0f);
    SimFrame f = r.frames[i];
    const SimFrame& g = r.frames[j];
    f.ballP = lerp3(f.ballP, g.ballP, a);
    f.ballQ = slerp(f.ballQ, g.ballQ, a);
    for (int k = 0; k < 10; k++) { f.pinP[k] = lerp3(f.pinP[k], g.pinP[k], a); f.pinQ[k] = slerp(f.pinQ[k], g.pinQ[k], a); }
    return f;
}

struct VideoWriter {
    FILE* p = nullptr;
    int W, H;
    VideoWriter(const std::string& path, int W, int H, int fps) : W(W), H(H) {
        char cmd[1024];
        snprintf(cmd, sizeof cmd,
                "ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgba -s %dx%d -r %d -i - "
                "-c:v libx264 -preset slow -crf 17 -pix_fmt yuv420p '%s'", W, H, fps, path.c_str());
        p = popen(cmd, "w");
    }
    void write(const uint8_t* px) { fwrite(px, 1, (size_t)W * H * 4, p); }
    ~VideoWriter() { if (p) pclose(p); }
};

// A clip: time mapping from video time to sim time and a camera function.
struct Clip {
    float dur;           // seconds of video
    float simStart;      // sim time at start
    float rate;          // sim seconds per video second
    std::function<void(Scene3D&, const SimFrame&, float simT, float u)> camera;
};

static void renderClips(Scene3D& s, const SimResult& r, const std::vector<Clip>& clips, const std::string& out, int fps) {
    VideoWriter vw(out, s.W, s.H, fps);
    int total = 0;
    for (auto& c : clips) total += (int)std::round(c.dur * fps);
    int done = 0;
    for (auto& c : clips) {
        int n = (int)std::round(c.dur * fps);
        for (int k = 0; k < n; k++) {
            float u = (float)k / std::max(1, n - 1);
            float simT = c.simStart + c.rate * (k / (float)fps);
            SimFrame f = sampleSim(r, simT);
            applyFrame(s, f);
            c.camera(s, f, simT, u);
            if (k == 0) for (int w = 0; w < 6; w++) renderFrame(s, false); // settle TAA after a cut
            vw.write(renderFrame(s));
            done++;
            if (done % 20 == 0) fprintf(stderr, "  frame %d/%d\n", done, total);
        }
    }
}

static void dumpSounds(const SimResult& r, const std::string& path) {
    FILE* f = fopen(path.c_str(), "w");
    fprintf(f, "# roll t x y z speed onLane inGutter\n");
    for (size_t i = 0; i < r.frames.size(); i += 4) {
        const SimFrame& fr = r.frames[i];
        fprintf(f, "R %.4f %.4f %.4f %.4f %.4f %d %d\n", i / (float)SIM_HZ, fr.ballP.x, fr.ballP.y, fr.ballP.z, fr.ballSpeed,
                fr.ballOnLane ? 1 : 0, fr.ballInGutter ? 1 : 0);
    }
    for (auto& e : r.sounds) fprintf(f, "E %.4f %d %.4f %.4f %.4f %.4f\n", e.t, e.kind, e.p.x, e.p.y, e.p.z, e.speed);
    fclose(f);
}

// Follow-cam clip for a throw, then hold on pins, then slow-motion replay from the side.
static std::vector<Clip> throwClips(const SimResult& r, bool replay) {
    std::vector<Clip> clips;
    float impact = r.impactT > 0 ? r.impactT : 2.3f;
    if (getenv("SPINCAM")) {
        // a) from behind the bowler: ball leaves the hand
        float t1 = std::min(0.9f, impact * 0.35f);
        clips.push_back({t1, 0.0f, 1.0f, [](Scene3D& s, const SimFrame& f, float t, float u) {
            float3 b = f.ballP;
            setCamera(s, float3(b.x * 0.5f, 0.9f, b.z - 2.4f), float3(b.x * 0.7f, 0.2f, b.z + 4.0f), 40.0f);
        }});
        // b) close tracking shot beside the ball, slowed down, so its spin and hook are clear
        float t2 = impact - 0.25f - t1;
        clips.push_back({t2 / 0.45f, t1, 0.45f, [](Scene3D& s, const SimFrame& f, float t, float u) {
            float3 b = f.ballP;
            float3 eye(b.x + 0.75f, 0.28f, b.z - 0.55f);
            setCamera(s, eye, float3(b.x - 0.05f, 0.1f, b.z + 0.25f), 34.0f);
        }});
        // c) low behind the ball into the pins
        clips.push_back({0.25f / 0.45f + 2.4f, impact - 0.25f, 0.45f, [](Scene3D& s, const SimFrame& f, float t, float u) {
            setCamera(s, float3(0.15f, 0.32f, 15.4f), float3(-0.05f, 0.18f, 18.7f), 30.0f);
        }});
        clips.push_back({1.6f, impact + 2.0f, 1.0f, [](Scene3D& s, const SimFrame& f, float t, float u) {
            setCamera(s, float3(0.0f, 0.65f, 15.2f), float3(0.0f, 0.2f, 18.8f), 26.0f);
        }});
        return clips;
    }
    // 1) follow from behind
    float followDur = impact + 0.1f;
    clips.push_back({followDur, 0.0f, 1.0f, [impact](Scene3D& s, const SimFrame& f, float t, float u) {
        float3 b = f.ballP;
        float camZ = std::min(b.z - 2.6f, 14.6f);
        float k = smooth((b.z - 6.0f) / 9.0f);
        float camY = 0.75f - 0.25f * k;
        float camX = b.x * 0.6f;
        float3 eye(camX, camY, camZ);
        float3 look = lerp3(float3(b.x * 0.8f, 0.15f, b.z + 5.0f), float3(0.0f, 0.2f, 18.7f), k);
        setCamera(s, eye, look, 38.0f - 10.0f * k);
    }});
    // 2) hold while pins scatter (real time)
    clips.push_back({2.4f, impact + 0.1f, 1.0f, [](Scene3D& s, const SimFrame& f, float t, float u) {
        float3 eye(0.0f, 0.55f - 0.05f * u, 14.6f + 0.6f * u);
        setCamera(s, eye, float3(0.0f, 0.2f, 18.8f), 28.0f - 2.0f * u);
    }});
    if (replay) {
        // 3) slow-motion replay from low side angle near the deck
        clips.push_back({4.2f, impact - 0.35f, 0.3f, [](Scene3D& s, const SimFrame& f, float t, float u) {
            float3 eye(0.62f - 0.3f * u, 0.16f + 0.06f * u, 16.75f + 0.25f * u);
            setCamera(s, eye, float3(-0.05f, 0.14f, 18.75f), 42.0f);
        }});
        // 4) final pin deck view
        clips.push_back({1.6f, impact + 2.6f, 1.0f, [](Scene3D& s, const SimFrame& f, float t, float u) {
            setCamera(s, float3(0.0f, 0.65f, 15.2f), float3(0.0f, 0.2f, 18.8f), 26.0f);
        }});
    }
    return clips;
}

// ------------------------------------------------------------------ main
int main(int argc, char** argv) {
    std::string mode = argc > 1 ? argv[1] : "still";
    std::string out = argc > 2 ? argv[2] : "out";
    if (const char* th = getenv("THEME")) {
        for (auto& t : THEMES) if (std::string(t.name) == th) gTheme = &t;
    }
    gLightScale = gTheme->lightScale;
    if (getenv("LSC")) gLightScale = atof(getenv("LSC"));
    const char* md = getenv("MAT_DIR"); if (md) gMatDir = md;
    const char* ib = getenv("IBL"); gIblPath = ib ? ib : "ibl/ibl2_ibl.ktx";
    int W = getenv("W") ? atoi(getenv("W")) : 1280;
    int H = getenv("H") ? atoi(getenv("H")) : 720;

    ThrowParams tp;
    if (getenv("TX")) tp.x = atof(getenv("TX"));
    if (getenv("TA")) tp.angleDeg = atof(getenv("TA"));
    if (getenv("TS")) tp.speed = atof(getenv("TS"));
    if (getenv("TR")) tp.revs = atof(getenv("TR"));
    if (getenv("TAX")) tp.axisDeg = atof(getenv("TAX"));

    if (mode == "search") {
        // search for throws: prints entry position and pins down
        float bestX = 0;
        for (float x = -0.45f; x <= 0.05f; x += 0.025f) {
            for (float a = -1.0f; a <= 3.0f; a += 0.25f) {
                ThrowParams q = tp; q.x = x; q.angleDeg = a;
                SimResult r = simulate(q, 4.5f, true);
                printf("x=%.3f a=%.2f entry=%.3f down=%d standing=", x, a, r.entryX, r.pinsDown);
                for (int k : r.standing) printf("%d,", k);
                printf("\n");
                fflush(stdout);
                (void)bestX;
            }
        }
        return 0;
    }
    if (mode == "game") {
        // a whole game for 2-4 players with the real physics (no rendering): checks rules + physics together.
        // Throws vary with a fixed seed, like players of different skill.
        setenv("FRS", "1.3", 0);
        int np = getenv("PLAYERS") ? atoi(getenv("PLAYERS")) : 2;
        std::vector<std::string> names = {"فهد", "ريم", "سعود", "نورة"};
        names.resize(std::clamp(np, 1, 4));
        bowling::Game g(names);
        uint32_t seed = getenv("SEED") ? atoi(getenv("SEED")) : 7;
        auto rnd = [&]() { seed = seed * 1664525u + 1013904223u; return (seed >> 8) / 16777216.0f; };
        static const char* OUT[] = {"", "gutter", "open", "spare", "strike", "split", "foul"};
        while (g.phase != bowling::Phase::GameOver) {
            g.ready();
            ThrowParams q;
            float skill = 1.0f - 0.25f * g.cur;
            // around the reference strike throw of the review videos (TX=-0.45 TA=-0.5 TS=8.6, oil FRS=1.3)
            q.x = -0.45f + (rnd() - 0.5f) * 0.10f / skill;
            q.angleDeg = -0.5f + (rnd() - 0.5f) * 0.5f / skill;
            q.speed = 8.2f + rnd() * 0.8f;
            q.revs = 280 + rnd() * 40;
            q.axisDeg = 45 + rnd() * 10;
            // second ball: aim at what is left (centre of the standing pins)
            if (g.standing != bowling::ALL_PINS) {
                float cx = 0; int n = 0;
                for (int i = 0; i < 10; i++) if ((g.standing >> i) & 1) { cx += PIN_SPOTS[i].x; n++; }
                if (n) { cx /= n; q.revs = 120; q.axisDeg = 10; q.x = cx * 0.6f; q.angleDeg = cx * 1.2f + (rnd() - 0.5f) * 0.5f / skill; }
            }
            g.thrown();
            SimResult r = simulate(q, 6.0f, true, g.standing);
            const bowling::Sheet& sh = g.player().sheet;
            int f = (int)sh.frameStart.size() - ((sh.frameStart.empty() || sh.frameDone()) ? 0 : 1);
            bowling::Outcome o = g.settled(r.standingMask, r.gutter);
            printf("%-6s frame %2d  %2d pins  %s\n", g.players[g.cur].name.c_str(), std::min(f, 9) + 1, g.lastPins, OUT[(int)o]);
            g.sweepDone();
        }
        for (auto& p : g.players) {
            printf("%-6s", p.name.c_str());
            auto c = p.sheet.cumulative();
            for (int k = 0; k < 10; k++) {
                std::string m; for (auto& x : p.sheet.marks(k)) m += x;
                printf(" |%-3s %3d", m.c_str(), c[k]);
            }
            printf(" | total %d\n", p.sheet.total());
        }
        return 0;
    }
    if (mode == "sim") {
        SimResult r = simulate(tp, 5.0f, true);
        float nz = 0;
        for (size_t i = 0; i < r.frames.size(); i++) {
            auto& f = r.frames[i];
            if (f.ballP.z >= nz && nz < 19) { printf("t=%.2f z=%.1f x=%.3f v=%.2f\n", i / (float)SIM_HZ, f.ballP.z, f.ballP.x, f.ballSpeed); nz += 2; }
        }
        printf("entry=%.3f impact=%.3f down=%d standing=", r.entryX, r.impactT, r.pinsDown);
        for (int k : r.standing) printf("%d,", k);
        printf("\n");
        return 0;
    }

    Scene3D s;
    initRender(s, W, H);

    if (mode == "still") {
        // set of hero stills
        struct Shot { const char* name; float3 eye, target; float fov; float ballZ; float ballX; };
        std::vector<Shot> shots = {
            {"01_bowler_view", {-0.25f, 1.55f, -3.2f}, {0.0f, 0.25f, 18.0f}, 34.0f, -1.5f, -0.3f},
            {"02_pins_close", {0.35f, 0.22f, 16.9f}, {0.0f, 0.17f, 18.7f}, 30.0f, -100.0f, 0.0f},
            {"03_ball_lane", {-0.55f, 0.18f, 5.2f}, {-0.2f, 0.09f, 6.6f}, 32.0f, 6.6f, -0.2f},
            {"04_overview", {2.6f, 2.6f, -6.5f}, {0.0f, 0.4f, 10.0f}, 42.0f, 3.0f, -0.25f},
            {"05_deck_low", {-0.05f, 0.09f, 12.5f}, {0.0f, 0.2f, 18.8f}, 22.0f, -100.0f, 0.0f},
            {"06_ball_rack", {0.35f, 1.05f, -4.0f}, {0.85f, 0.75f, -5.3f}, 36.0f, -100.0f, 0.0f},
            {"10_hero", {-6.6f, 2.3f, -10.4f}, {0.6f, 0.9f, 4.0f}, 50.0f, 4.0f, -0.25f},
            {"11_sofa", {-2.2f, 1.25f, -5.6f}, {-0.6f, 0.5f, -8.6f}, 46.0f, -100.0f, 0.0f},
            {"12_screens", {-0.6f, 1.25f, -7.2f}, {-0.3f, 2.45f, -3.3f}, 42.0f, -100.0f, 0.0f},
            {"13_neon_wall", {2.0f, 1.6f, -6.0f}, {-7.4f, 2.2f, -2.0f}, 48.0f, -100.0f, 0.0f},
            {"14_lanes_masking", {0.4f, 1.4f, -2.5f}, {0.0f, 1.6f, 17.2f}, 42.0f, 6.0f, -0.2f},
            {"15_back_wall", {1.5f, 1.5f, -4.0f}, {-0.5f, 1.6f, -11.0f}, 58.0f, -100.0f, 0.0f},
        };
        const char* only = getenv("ONLY");
        for (auto& sh : shots) {
            if (only && !strstr(sh.name, only)) continue;
            SimFrame f;
            f.ballP = sh.ballZ < -50 ? float3(0, -5, 0) : float3(sh.ballX, BALL_R, sh.ballZ);
            f.ballQ = quatf::fromAxisAngle(normalize(float3(1, 0.3f, -0.6f)), 2.0f);
            for (int k = 0; k < 10; k++) { f.pinP[k] = {PIN_SPOTS[k].x, 0, PIN_SPOTS[k].y}; f.pinQ[k] = quatf(1, 0, 0, 0); }
            applyFrame(s, f);
            setCamera(s, sh.eye, sh.target, sh.fov);
            for (int w = 0; w < 16; w++) renderFrame(s, false);
            const uint8_t* px = renderFrame(s);
            std::string path = out + "/" + sh.name + ".ppm";
            writePPMFlipped(path.c_str(), px, s.W, s.H);
            fprintf(stderr, "wrote %s\n", path.c_str());
        }
    } else if (mode == "tour") {
        // venue fly-through: Catmull-Rom path through key views, pins standing, no ball
        struct Key { float3 eye, target; float fov; };
        std::vector<Key> keys = {
            {{-1.2f, 1.7f, -10.2f}, {1.5f, 1.4f, -6.0f}, 52.0f},
            {{-3.0f, 1.4f, -6.2f}, {-1.0f, 0.6f, -8.6f}, 48.0f},
            {{-2.4f, 1.3f, -5.4f}, {-0.4f, 2.2f, -3.3f}, 46.0f},
            {{0.6f, 1.5f, -4.8f}, {-6.0f, 2.1f, -2.0f}, 50.0f},
            {{1.0f, 1.6f, -3.6f}, {0.0f, 1.2f, 12.0f}, 44.0f},
            {{0.0f, 1.2f, 4.0f}, {0.0f, 0.6f, 17.5f}, 40.0f},
            {{0.0f, 0.7f, 12.5f}, {0.0f, 0.3f, 18.6f}, 32.0f},
        };
        float dur = getenv("TOURDUR") ? atof(getenv("TOURDUR")) : 14.0f;
        int fps = getenv("FPS") ? atoi(getenv("FPS")) : 30;
        int n = (int)std::round(dur * fps);
        auto cr = [](float3 p0, float3 p1, float3 p2, float3 p3, float t) {
            float t2 = t * t, t3 = t2 * t;
            return 0.5f * ((2.0f * p1) + (p2 - p0) * t + (2.0f * p0 - 5.0f * p1 + 4.0f * p2 - p3) * t2 + (3.0f * p1 - p0 - 3.0f * p2 + p3) * t3);
        };
        SimFrame f;
        f.ballP = float3(0, -5, 0); f.ballQ = quatf(1, 0, 0, 0);
        for (int k = 0; k < 10; k++) { f.pinP[k] = {PIN_SPOTS[k].x, 0, PIN_SPOTS[k].y}; f.pinQ[k] = quatf(1, 0, 0, 0); }
        applyFrame(s, f);
        VideoWriter vw(out + ".mp4", s.W, s.H, fps);
        int segs = (int)keys.size() - 1;
        for (int i = 0; i < n; i++) {
            float u = smooth((float)i / (n - 1)) * segs;   // ease in/out over the whole path
            int a = std::min((int)u, segs - 1);
            float t = u - a;
            auto K = [&](int j) { return keys[std::clamp(j, 0, segs)]; };
            float3 eye = cr(K(a - 1).eye, K(a).eye, K(a + 1).eye, K(a + 2).eye, t);
            float3 tg = cr(K(a - 1).target, K(a).target, K(a + 1).target, K(a + 2).target, t);
            float fov = K(a).fov + (K(a + 1).fov - K(a).fov) * t;
            setCamera(s, eye, tg, fov);
            if (i == 0) for (int w = 0; w < 8; w++) renderFrame(s, false);
            vw.write(renderFrame(s));
            if (i % 30 == 0) fprintf(stderr, "  tour %d/%d\n", i, n);
        }
    } else if (mode == "intro") {
        // start of a turn: up from the sofa, walk to the lane, ball into the hands.
        // Stills at key moments (<out>/intro_XX.ppm) + <out>/intro.haptics.txt; VIDEO=1 also writes <out>/intro.mp4
        TurnIntro ti;
        SimFrame f;
        for (int k = 0; k < 10; k++) { f.pinP[k] = {PIN_SPOTS[k].x, 0, PIN_SPOTS[k].y}; f.pinQ[k] = quatf(1, 0, 0, 0); }
        auto pose = [&](float t) {
            TurnPose p = ti.at(t);
            f.ballP = p.ball;
            f.ballQ = quatf::fromAxisAngle(float3(0, 1, 0), p.ballSpin) * quatf::fromAxisAngle(normalize(float3(1, 0.3f, -0.6f)), 2.0f);
            applyFrame(s, f);
            setCamera(s, p.eye, p.target, p.fov);
        };
        ti.haptics().write(out + "/intro.haptics.txt");
        if (getenv("VIDEO")) {
            int fps = getenv("FPS") ? atoi(getenv("FPS")) : 30;
            VideoWriter vw(out + "/intro.mp4", s.W, s.H, fps);
            int n = (int)std::round(ti.duration() * fps);
            for (int i = 0; i < n; i++) {
                pose(i / (float)fps);
                if (i == 0) for (int w = 0; w < 8; w++) renderFrame(s, false);
                vw.write(renderFrame(s));
                if (i % 30 == 0) fprintf(stderr, "  intro %d/%d\n", i, n);
            }
        } else {
            const float times[] = {0.3f, 1.15f, 1.75f, 2.6f, 3.6f, 4.7f, 5.7f, 6.25f, 6.8f};
            int i = 0;
            for (float t : times) {
                pose(t);
                for (int w = 0; w < 16; w++) renderFrame(s, false);
                char path[512]; snprintf(path, sizeof path, "%s/intro_%02d.ppm", out.c_str(), i++);
                writePPMFlipped(path, renderFrame(s), s.W, s.H);
                fprintf(stderr, "wrote %s (t=%.2f)\n", path, t);
            }
        }
    } else if (mode == "video") {
        // MOTION=1: the throw comes from (scripted) phone motion sensors; the aim phase is shown first
        std::vector<std::pair<float, float>> aim;   // (video time, ball x) while aiming
        float aimDur = 0;
        if (getenv("SWIPE")) {
            // SWIPE="screenX dur lean bulge"
            float sx = 0.5f, du = 0.2f, le = 0, bu = 0;
            sscanf(getenv("SWIPE"), "%f %f %f %f", &sx, &du, &le, &bu);
            SwipeThrow st;
            st.gesture(demoSwipe(sx, du, le, bu));
            tp = st.tp;
            // touch throw + tilt steering while it rolls (same Steering as the motion controls)
            float amp = getenv("MSTEER") ? atof(getenv("MSTEER")) : 0.0f, swt = getenv("MSWITCH") ? atof(getenv("MSWITCH")) : 9.0f;
            if (amp != 0) gSteer.gx = [amp, swt](float t) { return t < swt ? amp : -amp; };
            fprintf(stderr, "swipe: x=%.3f speed=%.2f angle=%.2f revs=%.0f axis=%.1f\n", tp.x, tp.speed, tp.angleDeg, tp.revs, tp.axisDeg);
        }
        HapticTrack aimHaptics;
        if (getenv("MOTION")) {
            MotionThrow mt;
            mt.haptics = &aimHaptics;
            if (getenv("SENS")) gTuning.level = atoi(getenv("SENS"));
            // (in the app: calibrate from the first moment the ball is in the hands)
            float amp = getenv("MSTEER") ? atof(getenv("MSTEER")) : 0.0f, sw = getenv("MSWITCH") ? atof(getenv("MSWITCH")) : 0.7f;
            auto steer = [amp, sw](float t) { return t < 0 ? 0.0f : (t < sw ? amp : -amp); };
            auto rec = demoMotion(getenv("MGX") ? atof(getenv("MGX")) : 0.47f, getenv("MFLICK") ? atof(getenv("MFLICK")) : 3.0f, steer);
            gSteer.gx = steer;
            FILE* gf = fopen((out + ".sensors.txt").c_str(), "w");
            for (auto& m : rec) {
                fprintf(gf, "%.3f %.4f %.4f %.4f %.4f\n", m.t, m.gx, m.ay, m.wy, m.wz);
                if (mt.state == MotionThrow::Aiming) aim.push_back({m.t, mt.aimX});
                mt.feed(m);
                if (mt.released()) break;
            }
            fclose(gf);
            aimDur = mt.tRelease;
            tp = mt.params();
            fprintf(stderr, "motion: x=%.3f speed=%.2f angle=%.2f revs=%.0f axis=%.1f release=%.2fs\n", tp.x, tp.speed, tp.angleDeg, tp.revs, tp.axisDeg, aimDur);
        }
        SimResult r = simulate(tp, 9.0f, true);
        fprintf(stderr, "sim: entry=%.3f impact=%.3f down=%d\n", r.entryX, r.impactT, r.pinsDown);
        dumpSounds(r, out + ".events.txt");
        {
            // vibration for the whole clip: aiming (if any) then the throw, on the same clock as the video
            HapticTrack h = aimHaptics;
            h.append(throwHaptics(r, SIM_HZ, HEAD_PIN_Z), aimDur > 0 ? aimDur : 0.0f);
            h.sort();
            h.write(out + ".haptics.txt");
        }
        int fps = getenv("FPS") ? atoi(getenv("FPS")) : 30;
        auto clips = throwClips(r, true);
        if (!aim.empty()) {
            FILE* ef = fopen((out + ".events.txt").c_str(), "a");
            fprintf(ef, "M %.4f\n", aimDur);
            for (auto& a : aim) fprintf(ef, "A %.4f %.4f\n", a.first, a.second);
            fclose(ef);
            float holdX = tp.x;
            Clip c{aimDur, 0.0f, 0.0f, [aim, aimDur, holdX](Scene3D& s, const SimFrame& f, float t, float u) {
                float vt = u * aimDur, x = holdX;
                for (auto& a : aim) { if (a.first > vt) break; x = a.second; }
                float sw = std::clamp((vt - (aimDur - 0.9f)) / 0.9f, 0.0f, 1.0f);   // swing: ball drops back then comes forward
                SimFrame g = f;
                g.ballP = float3(x, BALL_R + 0.55f * (1.0f - sw) + 0.25f * std::sin(sw * 3.14159f), 0.25f - 0.35f * std::sin(sw * 3.14159f));
                g.ballQ = quatf(1, 0, 0, 0);
                applyFrame(s, g);
                setCamera(s, float3(x * 0.35f, 1.35f, -2.2f), float3(x * 0.3f, 0.35f, 6.0f), 44.0f);
            }};
            clips.insert(clips.begin(), c);
        }
        if (getenv("MAXDUR")) { float md2 = atof(getenv("MAXDUR")); for (auto& c : clips) c.dur = std::min(c.dur, md2); }
        renderClips(s, r, clips, out + ".mp4", fps);
    }
    s.engine->flushAndWait();
    return 0;
}
