// Motion-sensor throw (realistic mode).
// The phone is held upright in the throwing hand, screen facing the player:
//   device x = right, y = up (top of the phone), z = out of the screen towards the player.
// Same axes on iOS (CMDeviceMotion: gravity + rotationRate) and Android (TYPE_GRAVITY + TYPE_GYROSCOPE).
//
// 1) Aim: tilt the phone left/right (gravity.x) -> the ball slides across the foul line with it.
//    The ball can't be steered after it leaves the hand.
// 2) Swing: swing the arm back and then forward like a real delivery (rotation about device x).
//    Release = forward swing passes its peak and slows to 40% of it.
//      peak forward rate        -> ball speed
//      sideways turn (yaw, y)   -> aim angle (a small error if you swing across your body)
//      wrist twist (z) at release -> revs and side rotation (hook); the twist direction picks the hook side
#pragma once
#include <algorithm>
#include <cmath>
#include <vector>

struct MotionSample { float t; float gx, gy, gz; float wx, wy, wz; };

struct MotionThrow {
    enum State { Aiming, Backswing, Forward, Released } state = Aiming;
    float aimX = 0.0f;          // current release position (m, sim coords: negative = bowler's right)
    float peak = 0.0f, twistPeak = 0.0f, yaw = 0.0f, tRelease = -1.0f;
    float lastT = 0.0f;
    static constexpr float MAX_X = 0.42f;    // half lane minus the ball radius
    static constexpr float TILT_FULL = 0.5f; // gravity.x for a full move (~30 degrees)

    void feed(const MotionSample& m) {
        float dt = std::max(0.0f, m.t - lastT); lastT = m.t;
        switch (state) {
        case Aiming: {
            // tilting the right side down (gravity.x > 0) moves the ball to the bowler's right (-x)
            float target = -std::clamp(m.gx / TILT_FULL, -1.0f, 1.0f) * MAX_X;
            aimX += (target - aimX) * std::min(1.0f, dt * 8.0f);   // the ball has weight: follows smoothly
            if (m.wx < -1.5f) state = Backswing;                     // arm goes back: aim is locked
            break;
        }
        case Backswing:
            if (m.wx > 1.5f) state = Forward;
            break;
        case Forward:
            peak = std::max(peak, m.wx);
            yaw += m.wy * dt;
            if (std::fabs(m.wz) > std::fabs(twistPeak)) twistPeak = m.wz;
            if (peak > 2.5f && m.wx < 0.4f * peak) { state = Released; tRelease = m.t; }
            break;
        case Released: break;
        }
    }
    bool released() const { return state == Released; }

    ThrowParams params() const {
        ThrowParams tp;
        tp.x = aimX;
        tp.speed = std::clamp(4.5f + 0.55f * peak, 5.0f, 10.5f);            // 7 rad/s -> ~8.3 m/s
        tp.angleDeg = std::clamp(yaw * 57.2958f * 0.15f, -3.0f, 3.0f);     // whole-arm turn, scaled down
        float tw = std::fabs(twistPeak);
        tp.revs = std::clamp(80.0f + 45.0f * tw, 80.0f, 480.0f);
        tp.axisDeg = std::clamp(15.0f + 6.0f * tw, 10.0f, 60.0f) * (twistPeak <= 0 ? 1.0f : -1.0f);
        return tp;
    }
};

// A scripted motion recording for demos/tests: tilt right, then left, settle, then swing with a wrist twist.
static std::vector<MotionSample> demoMotion(float settleGx = 0.47f, float yawRate = -0.25f) {
    std::vector<MotionSample> v;
    auto gxAt = [&](float t) {
        if (t < 0.6f) return 0.0f;
        if (t < 1.4f) return 0.45f * std::sin((t - 0.6f) / 0.8f * 1.5708f);
        if (t < 2.4f) return 0.45f - 0.85f * ((t - 1.4f) / 1.0f);          // to -0.4 (left)
        if (t < 3.4f) return -0.4f + (settleGx + 0.4f) * std::min(1.0f, (t - 2.4f) / 0.8f);
        return settleGx;
    };
    for (float t = 0; t < 4.6f; t += 1.0f / 100.0f) {
        MotionSample m{t, gxAt(t), -0.85f, -0.3f, 0, 0, 0};
        if (t >= 3.6f && t < 4.05f) m.wx = -5.0f * std::sin((t - 3.6f) / 0.45f * 3.14159f);           // backswing
        if (t >= 4.05f && t < 4.5f) {
            float u = (t - 4.05f) / 0.45f;
            m.wx = 7.2f * std::sin(u * 3.14159f);                                                       // forward swing
            m.wy = yawRate * std::sin(u * 3.14159f);
            m.wz = -5.5f * std::max(0.0f, std::sin((u - 0.3f) / 0.7f * 3.14159f));                       // wrist twist near release
        }
        v.push_back(m);
    }
    return v;
}
