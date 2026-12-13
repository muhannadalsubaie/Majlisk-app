#include "majlisak/bowling/CameraPath.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace {
float smoothstep(float t) {
    t = std::clamp(t, 0.0f, 1.0f);
    return t * t * (3.0f - 2.0f * t);
}
Vec3 lerp(const Vec3& a, const Vec3& b, float t) {
    return {a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t};
}
}  // namespace

CameraPath::CameraPath()
    : keyframes_{
          // Seated on the main sofa (left cushion), facing the coffee table
          // with cups; the Majlisak neon is ahead beyond the lanes.
          {0.0f, {-1.02f, 1.18f, 7.05f}, {-0.55f, 0.85f, 4.6f}},
          // Still seated, gaze lifts from the table toward the lanes/logo.
          {1.2f, {-1.02f, 1.22f, 7.05f}, {0.0f, 1.15f, -6.0f}},
          // Rising from the sofa.
          {2.1f, {-1.0f, 1.62f, 6.55f}, {0.0f, 0.9f, -8.0f}},
          // Moving around the coffee table toward the approach.
          {3.4f, {-0.45f, 1.60f, 5.1f}, {0.0f, 0.6f, -10.0f}},
          // Onto the approach, centring behind the lane.
          {4.6f, {0.0f, 1.50f, 3.6f}, {0.0f, 0.3f, -12.0f}},
          // Settled: ball centred on the lane in frame, no hand visible.
          {5.6f, {0.0f, 1.38f, 3.05f}, {0.0f, 0.18f, -9.0f}},
      } {}

CameraPath::CameraPath(std::vector<CameraKeyframe> keyframes)
    : keyframes_(std::move(keyframes)) {}

CameraPose CameraPath::sample(float t) const {
    if (keyframes_.empty()) return {};
    t = std::clamp(t, keyframes_.front().timeSeconds, duration());
    for (std::size_t i = 1; i < keyframes_.size(); ++i) {
        if (t <= keyframes_[i].timeSeconds) {
            const auto& a = keyframes_[i - 1];
            const auto& b = keyframes_[i];
            float span = std::max(b.timeSeconds - a.timeSeconds, 1e-4f);
            float eased = smoothstep((t - a.timeSeconds) / span);
            return {lerp(a.position, b.position, eased),
                    lerp(a.lookAt, b.lookAt, eased)};
        }
    }
    const auto& last = keyframes_.back();
    return {last.position, last.lookAt};
}

}  // namespace majlisak::bowling
