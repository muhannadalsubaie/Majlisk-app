// Motion-sensor bowling controls.
// The phone is held upright, screen facing the player:
//   device x = right, y = up (top of the phone), z = out of the screen towards the player.
// Same axes on iOS (CMDeviceMotion: gravity, userAcceleration in g, rotationRate)
// and Android (TYPE_GRAVITY, TYPE_LINEAR_ACCELERATION / 9.81, TYPE_GYROSCOPE).
//
// 1) Aim: tilt the phone left/right (gravity.x) -> the ball slides across the foul line with it.
// 2) Throw: flick the phone quickly from bottom to top (userAcceleration.y).
//      peak of the flick              -> ball speed (a harder flick = a faster ball)
//      sideways turn during the flick -> a small aim angle error
//      wrist twist during the flick   -> revs and hook (optional; no twist = a straight ball)
//    Release = the flick passes its peak and drops to 30% of it.
// 3) Steer while it rolls: keep tilting. The ball drifts towards the tilt side gradually
//    (it is heavy: the drift builds up over about half a second and has a top speed).
//    A fast ball reaches the pins sooner, so there is less time to move it: reaching the
//    far right or far left before the pins is up to you and your timing.
//    Steering stops shortly before the pins.
#pragma once
#include <algorithm>
#include <cmath>
#include <functional>
#include <vector>

struct MotionSample { float t; float gx, gy, gz; float ay; float wx, wy, wz; };

// steering, used by simulate(): lateral drift following the tilt
struct Steering {
    static constexpr float TILT_FULL = 0.5f;   // gravity.x for full steering (~30 degrees)
    static constexpr float VMAX = 0.45f;       // top sideways drift speed (m/s)
    static constexpr float RESPONSE = 2.0f;    // 1/s: how fast the drift builds up (heavy ball)
    static constexpr float STOP_BEFORE = 1.2f; // m before the head pin: no more steering
    std::function<float(float)> gx;            // gravity.x at a time since release
    float v = 0;                                // current steering drift
    // returns the change to apply to the ball's sideways velocity this step
    float step(float t, float dt) {
        if (!gx) return 0;
        float target = -std::clamp(gx(t) / TILT_FULL, -1.0f, 1.0f) * VMAX;   // right side down -> bowler's right (-x)
        float nv = v + (target - v) * std::min(1.0f, dt * RESPONSE);
        float d = nv - v; v = nv; return d;
    }
};

struct MotionThrow {
    enum State { Aiming, Flick, Released } state = Aiming;
    float aimX = 0.0f;          // current release position (m, sim coords: negative = bowler's right)
    float peak = 0.0f, twistPeak = 0.0f, yaw = 0.0f, tRelease = -1.0f;
    float lastT = 0.0f;
    static constexpr float MAX_X = 0.42f;    // half lane minus the ball radius
    static constexpr float TILT_FULL = 0.5f;
    static constexpr float FLICK_START = 1.2f;  // g

    void feed(const MotionSample& m) {
        float dt = std::max(0.0f, m.t - lastT); lastT = m.t;
        switch (state) {
        case Aiming: {
            float target = -std::clamp(m.gx / TILT_FULL, -1.0f, 1.0f) * MAX_X;
            aimX += (target - aimX) * std::min(1.0f, dt * 8.0f);   // the ball has weight: follows smoothly
            if (m.ay > FLICK_START) { state = Flick; peak = m.ay; }
            break;
        }
        case Flick:
            peak = std::max(peak, m.ay);
            yaw += m.wy * dt;
            if (std::fabs(m.wz) > std::fabs(twistPeak)) twistPeak = m.wz;
            if (m.ay < 0.3f * peak) { state = Released; tRelease = m.t; }
            break;
        case Released: break;
        }
    }
    bool released() const { return state == Released; }

    ThrowParams params() const {
        ThrowParams tp;
        tp.x = aimX;
        tp.speed = std::clamp(3.8f + 1.5f * peak, 5.0f, 10.5f);            // 3 g -> 8.3 m/s
        tp.angleDeg = std::clamp(yaw * 57.2958f * 0.15f, -3.0f, 3.0f);
        float tw = std::fabs(twistPeak);
        tp.revs = std::clamp(60.0f + 45.0f * tw, 60.0f, 480.0f);
        tp.axisDeg = std::clamp(5.0f + 7.0f * tw, 5.0f, 60.0f) * (twistPeak <= 0 ? 1.0f : -1.0f);
        return tp;
    }
};

// Scripted motion for demos/tests: tilt right, then left, settle, flick, then steer while it rolls.
// flickG = flick strength (g); steer(t since release) = gravity.x while the ball rolls.
static std::vector<MotionSample> demoMotion(float settleGx, float flickG, std::function<float(float)> steer) {
    std::vector<MotionSample> v;
    auto gxAt = [&](float t) {
        if (t < 0.6f) return 0.0f;
        if (t < 1.4f) return 0.45f * std::sin((t - 0.6f) / 0.8f * 1.5708f);
        if (t < 2.4f) return 0.45f - 0.85f * ((t - 1.4f) / 1.0f);
        if (t < 3.4f) return -0.4f + (settleGx + 0.4f) * std::min(1.0f, (t - 2.4f) / 0.8f);
        return settleGx;
    };
    const float f0 = 3.7f, fd = 0.22f;   // flick from 3.7 s, lasting 0.22 s
    for (float t = 0; t < f0 + fd + 4.0f; t += 1.0f / 100.0f) {
        MotionSample m{t, gxAt(t), -0.85f, -0.3f, 0, 0, 0, 0};
        if (t >= f0 && t < f0 + fd) m.ay = flickG * std::sin((t - f0) / fd * 3.14159f);
        if (t >= f0 + fd) m.gx = steer(t - (f0 + fd * 0.6f));
        v.push_back(m);
    }
    return v;
}
