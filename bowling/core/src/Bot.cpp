#include "majlisak/bowling/Bot.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace cfg = config;

float BotPlayer::nextUnit() {
    // xorshift32: tiny, fast, and bit-identical on every platform.
    std::uint32_t x = rngState_;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    rngState_ = x ? x : 0x9E3779B9u;
    return static_cast<float>(rngState_ >> 8) / 16777216.0f;  // [0,1)
}

float BotPlayer::nextSigned() { return nextUnit() * 2.0f - 1.0f; }

float BotPlayer::errorScale() const {
    switch (skill_) {
        case BotSkill::Beginner: return 1.0f;
        case BotSkill::Casual:   return 0.62f;
        case BotSkill::Skilled:  return 0.34f;
        case BotSkill::Pro:      return 0.16f;
    }
    return 0.62f;
}

float BotPlayer::thinkSeconds() const {
    switch (skill_) {
        case BotSkill::Beginner: return 2.2f;
        case BotSkill::Casual:   return 1.8f;
        case BotSkill::Skilled:  return 1.5f;
        case BotSkill::Pro:      return 1.3f;
    }
    return 1.8f;
}

ThrowParams BotPlayer::planThrow(PinMask standing, int frame, int rollInFrame) {
    ++throwsPlanned_;
    // Mix match context into the stream so identical seats diverge per throw
    // while staying reproducible from the same seed.
    rngState_ ^= static_cast<std::uint32_t>(frame * 131 + rollInFrame * 17 +
                                            throwsPlanned_ * 7919);
    if (!rngState_) rngState_ = 0x9E3779B9u;

    const float err = errorScale();
    const int pins = countPins(standing);
    ThrowParams params;

    if (pins >= 10) {
        // Strike line: start right of centre, angle slightly left, hook back
        // into the 1-3 pocket late (spin hooks toward -X).
        params.aimOffsetM = 0.20f + nextSigned() * 0.10f * err;
        params.launchAngleDeg = -1.1f + nextSigned() * 1.5f * err;
        params.power = 0.78f + nextSigned() * 0.10f * err;
        params.spin = 0.55f + nextSigned() * 0.35f * err;
    } else if (pins > 0) {
        // Spare: target the centroid of the standing pins with a straighter,
        // slightly slower ball. Single corner pins get a cross-lane angle.
        float centroidX = 0.0f;
        for (int pin = 1; pin <= 10; ++pin)
            if (standing & (1u << (pin - 1))) centroidX += pinPosition(pin).x;
        centroidX /= static_cast<float>(pins);
        const float laneRunM = -cfg::kHeadPinZ + cfg::kBallStartZ;
        params.aimOffsetM = std::clamp(-centroidX * 0.55f,
                                       -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM);
        float angleRad = std::atan2(centroidX - params.aimOffsetM, laneRunM);
        params.launchAngleDeg = angleRad * 57.2957795f +
                                nextSigned() * 1.1f * err;
        params.power = 0.68f + nextSigned() * 0.08f * err;
        params.spin = nextSigned() * 0.18f * err;  // nearly straight
    } else {
        params.power = 0.65f;
    }

    params.aimOffsetM = std::clamp(params.aimOffsetM, -cfg::kMaxAimOffsetM,
                                   cfg::kMaxAimOffsetM);
    params.launchAngleDeg = std::clamp(params.launchAngleDeg,
                                       -cfg::kMaxLaunchAngleDeg,
                                       cfg::kMaxLaunchAngleDeg);
    params.power = std::clamp(params.power, 0.05f, 1.0f);
    params.spin = std::clamp(params.spin, -1.0f, 1.0f);
    return params;
}

}  // namespace majlisak::bowling
