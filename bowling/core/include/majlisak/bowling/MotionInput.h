#pragma once
#include "Config.h"

namespace majlisak::bowling {

// One device-motion sample from the bridge (CoreMotion / SensorManager).
// rollRad: rotation around the device's forward axis. Positive = the player
// tilts the device to their right, which steers the ball toward +X (right
// on the lane as seen from behind). pitchRad is carried for calibration and
// future use; steering uses roll only.
struct TiltSample {
    float rollRad = 0.0f;
    float pitchRad = 0.0f;
    double timestampSeconds = 0.0;
};

// Turns tilt samples into a lateral steering acceleration (m/s^2) applied to
// the ball while it rolls. Pipeline: subtract calibrated neutral pose ->
// deadzone -> sensitivity curve -> low-pass smoothing -> clamp. All of it is
// in the core so iOS and Android feel identical; bridges only forward raw
// samples.
class MotionSteering {
public:
    struct Settings {
        float deadzoneRad = 0.035f;      // ~2 degrees of slack around neutral
        // Automatic MEDIUM sensitivity (1.0); not a user setting.
        float sensitivity = config::kDefaultSteeringSensitivity;
        float maxAccelMps2 = config::kMaxSteeringAccelMps2;  // hard clamp
        float fullTiltRad = 0.45f;       // tilt that reaches max acceleration
        float smoothingPerSecond = 10.0f;// low-pass rate (higher = snappier)
        bool enabled = true;
    };

    void setSettings(const Settings& s) { settings_ = s; }
    const Settings& settings() const { return settings_; }

    // Capture the current pose as "straight ahead". Call when aiming starts
    // (or from a settings button) so players can hold the phone naturally.
    void calibrate(const TiltSample& neutral) { neutralRoll_ = neutral.rollRad; }
    void reset();  // zero the smoothed output (new throw)

    void onSample(const TiltSample& sample, float dtSeconds);

    // Current steering acceleration toward +X. 0 when disabled or in deadzone.
    float steeringAcceleration() const { return output_; }
    float calibratedRoll() const { return lastRoll_; }

private:
    Settings settings_;
    float neutralRoll_ = 0.0f;
    float lastRoll_ = 0.0f;
    float output_ = 0.0f;
};

}  // namespace majlisak::bowling
