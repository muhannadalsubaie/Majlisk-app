#include "majlisak/bowling/MotionInput.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {

void MotionSteering::reset() {
    output_ = 0.0f;
    lastRoll_ = 0.0f;
}

void MotionSteering::onSample(const TiltSample& sample, float dtSeconds) {
    float roll = sample.rollRad - neutralRoll_;
    lastRoll_ = roll;
    float target = 0.0f;
    if (settings_.enabled) {
        float magnitude = std::fabs(roll);
        if (magnitude > settings_.deadzoneRad) {
            float usable = (magnitude - settings_.deadzoneRad) /
                           std::max(settings_.fullTiltRad - settings_.deadzoneRad, 0.01f);
            // Gentle curve near centre for fine control, firmer at full tilt.
            float shaped = std::pow(std::clamp(usable, 0.0f, 1.0f), 1.35f);
            float sensitivity = std::clamp(settings_.sensitivity, 0.25f, 2.5f);
            target = std::copysign(shaped * settings_.maxAccelMps2 * sensitivity, roll);
            target = std::clamp(target, -settings_.maxAccelMps2, settings_.maxAccelMps2);
        }
    }
    // Low-pass filter so hand tremor does not jitter the ball.
    float dt = std::clamp(dtSeconds, 0.0f, 0.1f);
    float alpha = 1.0f - std::exp(-settings_.smoothingPerSecond * dt);
    output_ += (target - output_) * alpha;
    if (std::fabs(output_) < 0.001f) output_ = 0.0f;
}

}  // namespace majlisak::bowling
