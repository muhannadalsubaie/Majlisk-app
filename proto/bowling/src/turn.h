// Start of a turn: the player gets up from the sofa and walks to the lane, seen through their own eyes.
// Then the ball comes up into their hands in front of them, in the middle of the screen, and they can play.
//
//  0.0 - 0.7  sitting on the sofa (the seat in line with the lane), looking at the lanes
//  0.7 - 1.7  getting up: lean forward, push up, head rises to standing height
//  1.7 - 5.3  walking past the coffee table and the ball return to the approach (head bob + footsteps)
//  5.3 - 6.1  settling into the stance: a little lower, looking down the lane (the aiming view)
//  5.9 - 6.6  the ball rises into the hands, centred, with a soft overshoot; then the controls are live
//
// The camera ends exactly on the aiming view used by the motion/touch controls, so there is no cut.
// Nothing here blocks the game: skipping it (a tap, or a setting) jumps to the end pose.
#pragma once
#include <cmath>
#include "haptics.h"

struct TurnPose {
    float3 eye, target;
    float fov;
    float3 ball;        // ball position (y < -1 = not shown yet)
    float ballSpin;     // radians around the vertical, for the ball settling in the hands
};

struct TurnIntro {
    // played lane is x = 0; its sofa group is centred at x = -0.85 (venue.h), the right-hand seat is in line
    float3 seat = {-0.083f, 1.18f, -8.47f};
    float3 stand = {0.0f, 1.35f, -2.2f};            // aiming view eye (same as the aim clip)
    float3 standLook = {0.0f, 0.35f, 6.0f};
    float3 ballHeld = {0.0f, BALL_R + 0.55f, 0.25f}; // where the aiming clip holds the ball
    float tSit = 0.7f, tUp = 1.7f, tWalk = 5.3f, tSet = 6.1f, tBall0 = 5.9f, tBall1 = 6.6f;
    float duration() const { return tBall1 + 0.2f; }
    static constexpr float STEP_HZ = 1.9f;            // footsteps per second while walking

    static float sm(float t) { t = std::clamp(t, 0.0f, 1.0f); return t * t * (3 - 2 * t); }
    static float easeOutBack(float t) { t = std::clamp(t, 0.0f, 1.0f); float c = 1.6f; float u = t - 1; return 1 + (c + 1) * u * u * u + c * u * u; }

    // walking path on the floor (x, z), u 0..1: forward off the rug, between the table and the armchair,
    // past the ball return, onto the approach
    static float2 path(float u) {
        static const float2 P[] = {{-0.083f, -8.25f}, {0.02f, -7.3f}, {0.05f, -6.0f}, {0.02f, -4.6f}, {0.0f, -3.0f}, {0.0f, -2.35f}};
        const int n = 6;
        float x = std::clamp(u, 0.0f, 1.0f) * (n - 1);
        int a = std::min((int)x, n - 2);
        float t = x - a;
        auto K = [&](int j) { return P[std::clamp(j, 0, n - 1)]; };
        float2 p0 = K(a - 1), p1 = K(a), p2 = K(a + 1), p3 = K(a + 2);
        float t2 = t * t, t3 = t2 * t;
        return 0.5f * ((2.0f * p1) + (p2 - p0) * t + (2.0f * p0 - 5.0f * p1 + 4.0f * p2 - p3) * t2 + (3.0f * p1 - p0 - 3.0f * p2 + p3) * t3);
    }

    TurnPose at(float t) const {
        TurnPose p;
        p.ball = float3(0, -5, 0);
        p.ballSpin = 0;
        float3 lookLanes = {0.0f, 0.7f, 12.0f};
        if (t < tSit) {
            // seated: barely moving (breathing)
            float br = 0.006f * std::sin(t * 2.4f);
            p.eye = seat + float3(0, br, 0);
            p.target = lookLanes;
            p.fov = 50.0f;
            return p;
        }
        if (t < tUp) {
            float u = (t - tSit) / (tUp - tSit);
            // lean forward first (head goes forward and a little down), then push up
            float lean = std::sin(sm(u) * 3.14159f);
            float up = sm((u - 0.25f) / 0.75f);
            p.eye = seat + float3(0.0f, -0.06f * lean + (1.64f - seat.y) * up, 0.22f * sm(u));
            p.target = lookLanes + float3(0, -1.6f * lean, 0);   // eyes drop to the floor while getting up
            p.fov = 50.0f;
            return p;
        }
        if (t < tWalk) {
            float u = (t - tUp) / (tWalk - tUp);
            // ease in/out along the path: start walking, cruise, slow down at the approach
            float s = sm(u) * 0.7f + u * 0.3f;
            float2 xz = path(s);
            // head bob: down at each footfall, a small side-to-side sway at half the step rate
            float amp = std::min(1.0f, std::min(u, 1 - u) * 6.0f);
            float ph = (t - tUp) * STEP_HZ * 3.14159f;
            float bob = -0.024f * std::fabs(std::sin(ph)) * amp;
            float sway = 0.012f * std::sin(ph * 0.5f) * amp;
            float3 start = {path(0).x, 1.64f, path(0).y};
            float3 eye = {xz.x + sway, 1.64f + bob, xz.y};
            if (u < 0.05f) eye = lerp3(start, eye, u / 0.05f);
            p.eye = eye;
            // look ahead along the path, settling onto the lane
            float2 ahead = path(std::min(1.0f, s + 0.12f));
            float3 alongPath = {ahead.x, 0.9f, ahead.y + 4.0f};
            p.target = lerp3(alongPath, float3(0.0f, 0.5f, 10.0f), sm(u));
            p.fov = 50.0f - 2.0f * u;
            return p;
        }
        // settle into the stance: lower a little, look down the lane (the aiming view)
        float u = sm((t - tWalk) / (tSet - tWalk));
        float2 end = path(1.0f);
        p.eye = lerp3(float3(end.x, 1.64f, end.y), stand, u);
        p.target = lerp3(float3(0.0f, 0.5f, 10.0f), standLook, u);
        p.fov = 48.0f + (44.0f - 48.0f) * u;
        if (t >= tBall0) {
            // the ball comes up into the hands from below the frame, a soft overshoot, a little turn
            float b = (t - tBall0) / (tBall1 - tBall0);
            float k = easeOutBack(b);
            p.ball = ballHeld + float3(0.0f, -0.9f * (1 - k), -0.15f * (1 - k));
            p.ballSpin = 1.2f * (1 - sm(b));
        }
        return p;
    }

    // vibration for the intro (getting up, footsteps, the ball in the hands)
    HapticTrack haptics() const {
        HapticTrack h;
        h.buzz(tSit + 0.25f, 0.35f, 0.18f, 0.1f);   // pushing up off the sofa
        for (float t = tUp + 0.5f / STEP_HZ; t < tWalk - 0.15f; t += 1.0f / STEP_HZ) {
            float u = (t - tUp) / (tWalk - tUp);
            float amp = std::min(1.0f, std::min(u, 1 - u) * 6.0f);
            if (amp > 0.3f) h.tap(t, 0.14f + 0.08f * amp, 0.2f);
        }
        h.tap(tBall0 + 0.32f, 0.6f, 0.3f);           // the ball lands in the hands
        h.buzz(tBall0 + 0.34f, 0.12f, 0.25f, 0.2f);
        return h;
    }
};
