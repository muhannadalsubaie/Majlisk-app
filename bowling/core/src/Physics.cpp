#include "majlisak/bowling/Physics.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace cfg = config;

std::array<PinState, 10> IPhysics::pinStates() const {
    std::array<PinState, 10> out{};
    PinMask mask = standingMask();
    for (int pin = 1; pin <= 10; ++pin) {
        PinState& st = out[pin - 1];
        st.position = pinPosition(pin);
        st.standing = (mask & (1u << (pin - 1))) != 0;
        st.tiltDeg = st.standing ? 0.0f : 85.0f;
        if (!st.standing) st.position.z -= 0.35f;
    }
    return out;
}

void SimplePhysics::resetRack(PinMask standing) {
    standing_ = standing;
    deckTime_ = 0.0f;
    for (int pin = 1; pin <= 10; ++pin) {
        PinState& st = pinStates_[pin - 1];
        st.position = pinPosition(pin);
        st.tiltDeg = 0.0f;
        st.fallDirectionDeg = 0.0f;
        st.standing = (standing & (1u << (pin - 1))) != 0;
        if (!st.standing) { st.tiltDeg = 85.0f; st.position.z -= 0.35f; }
    }
    ballPos_ = {0.0f, cfg::kBallStartY, cfg::kBallStartZ};
    ballVel_ = {};
    spin_ = 0.0f;
    steeringAccel_ = 0.0f;
    launched_ = false;
    inGutter_ = false;
    settled_ = true;
    deckResolved_ = false;
}

void SimplePhysics::launchBall(const ThrowParams& p) {
    float speed = cfg::kMinBallSpeedMps +
                  std::clamp(p.power, 0.0f, 1.0f) *
                      (cfg::kMaxBallSpeedMps - cfg::kMinBallSpeedMps);
    float angle = std::clamp(p.launchAngleDeg, -cfg::kMaxLaunchAngleDeg,
                             cfg::kMaxLaunchAngleDeg) * 3.14159265f / 180.0f;
    ballPos_ = {std::clamp(p.aimOffsetM, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM),
                cfg::kBallStartY, cfg::kBallStartZ};
    ballVel_ = {std::sin(angle) * speed, 0.0f, -std::cos(angle) * speed};
    spin_ = std::clamp(p.spin, -1.0f, 1.0f);
    launched_ = true;
    inGutter_ = false;
    settled_ = false;
    deckResolved_ = false;
}

void SimplePhysics::setBallAimOffset(float aimOffsetM) {
    if (launched_) return;  // aim only moves the parked ball
    ballPos_.x = std::clamp(aimOffsetM, -cfg::kMaxAimOffsetM,
                            cfg::kMaxAimOffsetM);
    ballPos_.y = cfg::kBallStartY;
    ballPos_.z = cfg::kBallStartZ;
}

bool SimplePhysics::applySnapshot(const Vec3& pos, const Vec3& vel,
                                  PinMask standing) {
    // Authoritative correction from the server (see NetProtocol.h).
    ballPos_ = pos;
    ballVel_ = vel;
    standing_ = standing;
    inGutter_ = std::fabs(pos.x) > cfg::kLaneHalfWidthM;
    if (pos.z <= cfg::kHeadPinZ) deckResolved_ = true;
    for (int pin = 1; pin <= 10; ++pin) {
        PinState& st = pinStates_[pin - 1];
        st.standing = (standing & (1u << (pin - 1))) != 0;
        if (!st.standing && st.tiltDeg < 80.0f) st.tiltDeg = 85.0f;
    }
    return true;
}

void SimplePhysics::step(float dt) {
    if (dt <= 0.0f) return;
    // Animate fallen pins toppling/sliding so replay samples show motion.
    if (deckResolved_) {
        deckTime_ += dt;
        float f = std::clamp(deckTime_ / 0.45f, 0.0f, 1.0f);
        float eased = f * f * (3.0f - 2.0f * f);
        for (int pin = 1; pin <= 10; ++pin) {
            PinState& st = pinStates_[pin - 1];
            if (st.standing) continue;
            Vec3 home = pinPosition(pin);
            st.tiltDeg = 85.0f * eased;
            float rad = st.fallDirectionDeg * 3.14159265f / 180.0f;
            st.position.x = home.x + std::sin(rad) * 0.38f * eased;
            st.position.z = home.z - std::cos(rad) * 0.38f * eased;
            st.position.y = 0.0f;
        }
    }
    if (!launched_ || settled_) return;

    if (!inGutter_) {
        // Strict realism, no arcade assist: real oil pattern. Friction (and therefore hook) is low in the oiled
        // centre/front and rises at the edges and past the end of the oil.
        float edge = std::clamp(std::fabs(ballPos_.x) / cfg::kLaneHalfWidthM, 0.0f, 1.0f);
        float friction = cfg::kOilFrictionCentre +
                         edge * (cfg::kOilFrictionEdge - cfg::kOilFrictionCentre);
        if (ballPos_.z < cfg::kOilEndZ) friction = cfg::kDryFriction;
        // Spin hooks against its sign late: +spin (right-hand release)
        // curves the ball toward -X once it finds dry lane.
        float hookAccel = -spin_ * friction * 9.0f;
        ballVel_.x += (hookAccel + steeringAccel_) * dt;
        // Rolling resistance.
        ballVel_.z += friction * 0.35f * dt;  // vz is negative; slows ball
    }

    ballPos_.x += ballVel_.x * dt;
    ballPos_.z += ballVel_.z * dt;

    if (!inGutter_ && std::fabs(ballPos_.x) > cfg::kLaneHalfWidthM) {
        inGutter_ = true;
        float side = ballPos_.x > 0.0f ? 1.0f : -1.0f;
        ballPos_.x = side * (cfg::kLaneHalfWidthM + cfg::kGutterWidthM * 0.5f);
        ballPos_.y = cfg::kBallRadiusM * 0.55f;  // drops into the channel
        ballVel_.x = 0.0f;
    }

    if (!deckResolved_ && ballPos_.z <= cfg::kHeadPinZ) {
        deckResolved_ = true;
        if (!inGutter_)
            resolvePinDeck(ballPos_.x, ballVel_.x, std::fabs(ballVel_.z));
    }
    if (ballPos_.z <= cfg::kPinDeckEndZ - 0.6f || std::fabs(ballVel_.z) < 0.4f)
        settled_ = true;
}

void SimplePhysics::resolvePinDeck(float entryX, float entryVx, float speed) {
    // Ball path across the deck, then pin-to-pin chain reaction with
    // decaying energy by generation. Deterministic: same entry, same result.
    float slope = speed > 0.1f ? entryVx / -speed : 0.0f;  // dx per metre of -z... sign handled below
    auto ballXAt = [&](float z) { return entryX - slope * (cfg::kHeadPinZ - z); };

    PinMask fallen = 0;
    float ballReach = 0.155f + std::clamp((speed - 6.0f) * 0.008f, 0.0f, 0.04f);
    for (int pin = 1; pin <= 10; ++pin) {
        if (!(standing_ & (1u << (pin - 1)))) continue;
        Vec3 pp = pinPosition(pin);
        if (std::fabs(pp.x - ballXAt(pp.z)) <= ballReach)
            fallen |= static_cast<PinMask>(1u << (pin - 1));
    }
    for (int generation = 0; generation < 4; ++generation) {
        float reach = 0.345f - generation * 0.028f;
        if (speed < 6.5f) reach -= 0.03f;
        PinMask newly = 0;
        for (int pin = 1; pin <= 10; ++pin) {
            PinMask bit = static_cast<PinMask>(1u << (pin - 1));
            if (!(standing_ & bit) || (fallen & bit)) continue;
            Vec3 pp = pinPosition(pin);
            for (int other = 1; other <= 10; ++other) {
                if (!(fallen & (1u << (other - 1)))) continue;
                Vec3 op = pinPosition(other);
                float dx = pp.x - op.x, dz = pp.z - op.z;
                if (std::sqrt(dx * dx + dz * dz) <= reach) { newly |= bit; break; }
            }
        }
        if (!newly) break;
        fallen |= newly;
    }
    standing_ = static_cast<PinMask>(standing_ & ~fallen);
    deckTime_ = 0.0f;
    for (int pin = 1; pin <= 10; ++pin) {
        PinState& st = pinStates_[pin - 1];
        st.standing = (standing_ & (1u << (pin - 1))) != 0;
        if (fallen & (1u << (pin - 1))) {
            // Fall away from the ball's entry line, fanning out by column.
            float dx = pinPosition(pin).x - entryX;
            st.fallDirectionDeg = std::clamp(dx * 160.0f, -70.0f, 70.0f);
            st.tiltDeg = 0.0f;  // step() animates the topple
        }
    }
}

}  // namespace majlisak::bowling
