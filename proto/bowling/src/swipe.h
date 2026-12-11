// Touch controls for players without a screen reader: drag to place, swipe up to throw.
// Touch points in screen units: x 0..1 (left -> right), y 0..1 (top -> bottom), t in seconds.
//
// 1) Place: touch the ball and drag it sideways -> it slides across the foul line under your finger.
// 2) Throw: swipe up from the ball and lift your finger.
//      swipe speed            -> ball speed (a faster swipe = a faster ball)
//      swipe direction        -> aim angle (a swipe leaning right sends the ball to the right)
//      curve of the swipe     -> spin and hook: a path bending left hooks left, bending right hooks right;
//                                a straight swipe = a straight ball
//    Only the last part of the swipe counts (the last ~0.35 of the screen height, like a release).
#pragma once
#include <algorithm>
#include <cmath>
#include <vector>

struct TouchPoint { float t, x, y; };

struct SwipeThrow {
    static constexpr float MAX_X = 0.42f;        // half lane minus the ball radius (m)
    static constexpr float PLACE_SPAN = 0.7f;    // screen width used for placing (0.15..0.85)
    static constexpr float MIN_SWIPE = 0.12f;    // screen heights up before it counts as a throw
    float aimX = 0;
    bool thrown = false;
    ThrowParams tp;

    // ball position on the lane for a finger at screen x
    static float laneX(float sx) {
        float u = std::clamp((sx - 0.5f) / (PLACE_SPAN * 0.5f), -1.0f, 1.0f);
        return -u * MAX_X;    // screen right = bowler's right = -x in sim coords
    }
    void drag(float sx) { aimX = laneX(sx); }

    // one finger-down -> finger-up gesture; returns true if it was a throw
    bool gesture(const std::vector<TouchPoint>& g) {
        if (g.size() < 3) return false;
        float up = g.front().y - g.back().y;
        if (up < MIN_SWIPE) {                        // mostly sideways: placing the ball
            drag(g.back().x);
            return false;
        }
        // the release part: points within the last 0.35 screen heights
        float yEnd = g.back().y;
        size_t i0 = 0;
        for (size_t i = 0; i < g.size(); i++) if (g[i].y <= yEnd + 0.35f) { i0 = i; break; }
        const TouchPoint& a = g[i0]; const TouchPoint& b = g.back();
        float dy = a.y - b.y, dx = b.x - a.x, dt = std::max(0.02f, b.t - a.t);
        float vel = dy / dt;                                         // screen heights per second
        // curve: signed largest distance of the path from the straight chord, relative to its length
        float L = std::max(1e-3f, std::hypot(dx, dy)), curve = 0;
        for (size_t i = i0; i < g.size(); i++) {
            float cx = g[i].x - a.x, cy = a.y - g[i].y;
            float d = (dx * cy - dy * cx) / L;                       // > 0: path bulges to the left of the chord
            if (std::fabs(d) > std::fabs(curve)) curve = d;
        }
        float c = std::clamp(curve / L, -0.3f, 0.3f);
        tp = ThrowParams{};
        tp.x = aimX;
        tp.speed = std::clamp(3.6f + 1.5f * vel, 5.0f, 10.5f);          // 3 screens/s -> 8.1 m/s
        tp.angleDeg = std::clamp(-std::atan2(dx, dy) * 57.2958f * 0.08f, -3.0f, 3.0f);
        float k = std::fabs(c) / 0.3f;                                   // 0 = straight, 1 = strong curve
        tp.revs = 60.0f + 400.0f * k;
        // bulging left first means the ball finishes to the right (and vice versa): hook follows the end of the curve
        tp.axisDeg = (5.0f + 50.0f * k) * (c > 0 ? -1.0f : 1.0f);
        thrown = true;
        return true;
    }
};

// Scripted swipe for tests: place at screen x, then swipe up for `dur` seconds,
// leaning `lean` (screen widths, + = right) with a sideways bulge `bulge` (+ = bulges right).
static std::vector<TouchPoint> demoSwipe(float sx, float dur, float lean, float bulge) {
    std::vector<TouchPoint> g;
    for (int i = 0; i <= 30; i++) {
        float u = i / 30.0f;
        float y = 0.85f - 0.6f * u;
        float x = sx + lean * u + bulge * std::sin(u * 3.14159f);
        g.push_back({dur * u, x, y});
    }
    return g;
}
