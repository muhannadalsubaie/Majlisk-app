#include "majlisak/bowling/NetProtocol.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace cfg = config;
namespace {

std::int32_t roundToInt(float value) {
    return static_cast<std::int32_t>(std::lround(value));
}

void fnvMix(std::uint32_t& hash, std::uint32_t value) {
    for (int i = 0; i < 4; ++i) {
        hash ^= (value >> (i * 8)) & 0xFFu;
        hash *= 16777619u;
    }
}
std::uint32_t fnvStart() { return 2166136261u; }

}  // namespace

QuantizedThrow quantizeThrow(const ThrowParams& params) {
    QuantizedThrow q;
    q.aimOffsetMm = std::clamp(roundToInt(params.aimOffsetM * 1000.0f),
                               -420, 420);
    q.launchAngleMdeg = std::clamp(roundToInt(params.launchAngleDeg * 1000.0f),
                                   -4000, 4000);
    q.powerPermille = std::clamp(roundToInt(params.power * 1000.0f), 0, 1000);
    q.spinPermille = std::clamp(roundToInt(params.spin * 1000.0f), -1000, 1000);
    return q;
}

ThrowParams dequantizeThrow(const QuantizedThrow& q) {
    ThrowParams p;
    p.aimOffsetM = q.aimOffsetMm / 1000.0f;
    p.launchAngleDeg = q.launchAngleMdeg / 1000.0f;
    p.power = q.powerPermille / 1000.0f;
    p.spin = q.spinPermille / 1000.0f;
    return p;
}

bool isLegalThrow(const QuantizedThrow& q) {
    return q.aimOffsetMm >= -420 && q.aimOffsetMm <= 420 &&
           q.launchAngleMdeg >= -4000 && q.launchAngleMdeg <= 4000 &&
           q.powerPermille >= 0 && q.powerPermille <= 1000 &&
           q.spinPermille >= -1000 && q.spinPermille <= 1000;
}

QuantizedTilt quantizeTilt(std::uint32_t tick, float rollRad, float pitchRad) {
    QuantizedTilt t;
    t.tick = tick;
    t.rollMrad = std::clamp(roundToInt(rollRad * 1000.0f), -1571, 1571);
    t.pitchMrad = std::clamp(roundToInt(pitchRad * 1000.0f), -1571, 1571);
    return t;
}

float dequantizeMilliRad(std::int32_t mrad) { return mrad / 1000.0f; }

std::uint32_t checksum(const ThrowCommandMsg& msg) {
    std::uint32_t h = fnvStart();
    fnvMix(h, msg.sequence);
    fnvMix(h, static_cast<std::uint32_t>(msg.player));
    fnvMix(h, static_cast<std::uint32_t>(msg.frame));
    fnvMix(h, static_cast<std::uint32_t>(msg.throwParams.aimOffsetMm));
    fnvMix(h, static_cast<std::uint32_t>(msg.throwParams.launchAngleMdeg));
    fnvMix(h, static_cast<std::uint32_t>(msg.throwParams.powerPermille));
    fnvMix(h, static_cast<std::uint32_t>(msg.throwParams.spinPermille));
    return h;
}

std::uint32_t checksum(const BallSnapshotMsg& msg) {
    std::uint32_t h = fnvStart();
    fnvMix(h, msg.sequence);
    fnvMix(h, msg.tick);
    fnvMix(h, static_cast<std::uint32_t>(msg.player));
    for (int i = 0; i < 3; ++i) {
        fnvMix(h, static_cast<std::uint32_t>(msg.posMm[i]));
        fnvMix(h, static_cast<std::uint32_t>(msg.velMmPerSec[i]));
    }
    fnvMix(h, msg.standing);
    return h;
}

std::uint32_t checksum(const ThrowResultMsg& msg) {
    std::uint32_t h = fnvStart();
    fnvMix(h, msg.sequence);
    fnvMix(h, static_cast<std::uint32_t>(msg.player));
    fnvMix(h, static_cast<std::uint32_t>(msg.frame));
    fnvMix(h, static_cast<std::uint32_t>(msg.pinsHit));
    fnvMix(h, msg.standingAfter);
    fnvMix(h, (msg.strike ? 1u : 0u) | (msg.spare ? 2u : 0u) |
                  (msg.gutter ? 4u : 0u));
    return h;
}

bool verifyChecksum(const ThrowCommandMsg& msg) {
    return msg.checksum == checksum(msg);
}
bool verifyChecksum(const BallSnapshotMsg& msg) {
    return msg.checksum == checksum(msg);
}
bool verifyChecksum(const ThrowResultMsg& msg) {
    return msg.checksum == checksum(msg);
}

BallSnapshotMsg makeSnapshot(std::uint32_t sequence, std::uint32_t tick,
                             int player, const Vec3& pos, const Vec3& vel,
                             PinMask standing) {
    BallSnapshotMsg msg;
    msg.sequence = sequence;
    msg.tick = tick;
    msg.player = player;
    msg.posMm[0] = roundToInt(pos.x * 1000.0f);
    msg.posMm[1] = roundToInt(pos.y * 1000.0f);
    msg.posMm[2] = roundToInt(pos.z * 1000.0f);
    msg.velMmPerSec[0] = roundToInt(vel.x * 1000.0f);
    msg.velMmPerSec[1] = roundToInt(vel.y * 1000.0f);
    msg.velMmPerSec[2] = roundToInt(vel.z * 1000.0f);
    msg.standing = standing;
    msg.checksum = checksum(msg);
    return msg;
}

ThrowValidation validateThrowCommand(const ThrowCommandMsg& msg,
                                     int expectedPlayer,
                                     std::uint32_t lastSequence) {
    if (!verifyChecksum(msg)) return ThrowValidation::RejectBadChecksum;
    if (msg.sequence <= lastSequence) return ThrowValidation::RejectStaleSequence;
    if (msg.player != expectedPlayer) return ThrowValidation::RejectWrongPlayer;
    if (!isLegalThrow(msg.throwParams)) return ThrowValidation::RejectIllegalParams;
    return ThrowValidation::Accept;
}

FixedStepAccumulator::FixedStepAccumulator(float stepSeconds)
    : step_(stepSeconds > 0.0f ? stepSeconds : cfg::kPhysicsStepSeconds) {}

int FixedStepAccumulator::advance(float frameDtSeconds, int maxSteps) {
    if (frameDtSeconds <= 0.0f || maxSteps <= 0) return 0;
    remainder_ += frameDtSeconds;
    int steps = static_cast<int>(remainder_ / step_);
    if (steps > maxSteps) {
        steps = maxSteps;
        remainder_ = 0.0f;  // drop backlog instead of spiralling after a hitch
    } else {
        remainder_ -= steps * step_;
        if (remainder_ < 0.0f) remainder_ = 0.0f;
    }
    ticks_ += static_cast<std::uint64_t>(steps);
    return steps;
}

}  // namespace majlisak::bowling
