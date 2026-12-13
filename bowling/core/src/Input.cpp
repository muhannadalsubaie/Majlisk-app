#include "majlisak/bowling/Input.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace {
float clampf(float v, float lo, float hi) { return std::clamp(v, lo, hi); }
}

ThrowParams throwFromSwipe(const Swipe& s) {
    ThrowParams p;
    // Where the finger started across the screen = where on the approach
    // the ball is released.
    p.aimOffsetM = clampf((s.startX * 2.0f - 1.0f) * config::kMaxAimOffsetM,
                          -config::kMaxAimOffsetM, config::kMaxAimOffsetM);
    float dx = s.endX - s.startX;
    float dy = s.startY - s.endY;  // positive for an upward swipe
    // Horizontal drift relative to swipe length = launch angle.
    float drift = dy > 0.05f ? dx / dy : 0.0f;
    p.launchAngleDeg = clampf(drift * 6.0f, -config::kMaxLaunchAngleDeg,
                              config::kMaxLaunchAngleDeg);
    // Swipe speed (screen heights per second) = power. A slow 0.5/s swipe is
    // a gentle roll; 2.5/s is full power.
    float length = std::sqrt(dx * dx + dy * dy);
    float speed = s.durationSeconds > 0.01f ? length / s.durationSeconds : 0.0f;
    p.power = clampf((speed - 0.5f) / 2.0f, 0.05f, 1.0f);
    // Finger path curve = spin. Curving right at release hooks left late for
    // a right-hander, hence the sign flip into our spin convention.
    p.spin = clampf(-s.curve, -1.0f, 1.0f);
    return p;
}

ThrowParams throwFromFlick(const Flick& f) {
    ThrowParams p;
    p.aimOffsetM = clampf((f.startX * 2.0f - 1.0f) * config::kMaxAimOffsetM,
                          -config::kMaxAimOffsetM, config::kMaxAimOffsetM);
    float upSpeed = std::max(-f.velocityY, 0.0f);  // flick up = throw
    // Flick speed -> ball speed: 0.6 heights/s gentle, 3.2/s full power.
    p.power = clampf((upSpeed - 0.6f) / 2.6f, 0.05f, 1.0f);
    // Flick direction -> deviation: angle of the velocity vector from
    // straight up, mapped into the legal launch-angle range.
    float deviation = upSpeed > 0.05f ? std::atan2(f.velocityX, upSpeed) : 0.0f;
    p.launchAngleDeg = clampf(deviation * 57.29578f * 0.35f,
                              -config::kMaxLaunchAngleDeg,
                              config::kMaxLaunchAngleDeg);
    // Lateral share of the flick + path curve -> spin.
    float lateralShare = upSpeed > 0.05f
                             ? clampf(f.velocityX / upSpeed, -1.0f, 1.0f)
                             : 0.0f;
    p.spin = clampf(-(lateralShare * 0.7f + f.curve * 0.6f), -1.0f, 1.0f);
    return p;
}

}  // namespace majlisak::bowling
