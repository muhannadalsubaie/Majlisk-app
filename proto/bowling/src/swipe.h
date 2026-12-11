// Touch controls for players without a screen reader: drag to place, swipe up to throw.
// Touch points in screen units: x 0..1 (left -> right), y 0..1 (top -> bottom), t in seconds.
//
// Same gesture with VoiceOver and TalkBack: double-tap, hold the second tap, then drag (both screen readers
// pass the finger movement to the app; it is how sliders are dragged).
// 1) Place: drag sideways -> the ball slides across the foul line by as much as the finger moved.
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
    static constexpr float PLACE_SPAN = 0.7f;    // screen width for moving the ball from one edge to the other
    static constexpr float MIN_SWIPE = 0.12f;    // screen heights up before it counts as a throw
    float aimX = 0;                              // ball position (m, negative = bowler's right)
    float startX = 0;                            // ball position when the finger went down
    ThrowParams tp;

    // RELATIVE placing: the ball moves by how far the finger moved, wherever the finger started.
    // Screen readers start the pass-through drag at the element's activation point (VoiceOver) or under
    // the finger (TalkBack), so absolute positions would differ; relative movement feels the same everywhere.
    static float laneDelta(float dxScreen) { return -dxScreen / (PLACE_SPAN * 0.5f) * MAX_X; }   // right = -x
    void begin() { startX = aimX; }
    void move(float x0, float x) { aimX = std::clamp(startX + laneDelta(x - x0), -MAX_X, MAX_X); }

    // one finger-down -> finger-up gesture; returns true if it was a throw
    bool gesture(const std::vector<TouchPoint>& g) {
        if (g.size() < 2) return false;
        begin();
        // placing part: until the finger has gone up by MIN_SWIPE
        size_t k = 0;
        for (; k < g.size() && g.front().y - g[k].y < MIN_SWIPE; k++) move(g.front().x, g[k].x);
        if (k == g.size() || g.size() < 3) return false;        // never went up: it was only placing
        float yEnd = g.back().y;
        size_t i0 = 0;
        for (size_t i = 0; i < g.size(); i++) if (g[i].y <= yEnd + 0.35f) { i0 = i; break; }
        const TouchPoint& a = g[i0]; const TouchPoint& b = g.back();
        float dy = a.y - b.y, dx = b.x - a.x, dt = std::max(0.02f, b.t - a.t);
        float vel = dy / dt;
        float L = std::max(1e-3f, std::hypot(dx, dy)), curve = 0;
        for (size_t i = i0; i < g.size(); i++) {
            float cx = g[i].x - a.x, cy = a.y - g[i].y;
            float d = (dx * cy - dy * cx) / L;
            if (std::fabs(d) > std::fabs(curve)) curve = d;
        }
        float c = std::clamp(curve / L, -0.3f, 0.3f);
        tp = ThrowParams{};
        tp.x = aimX;
        tp.speed = std::clamp(3.6f + 1.5f * vel, 5.0f, 10.5f);
        tp.angleDeg = std::clamp(-std::atan2(dx, dy) * 57.2958f * 0.08f, -3.0f, 3.0f);
        float kk = std::fabs(c) / 0.3f;
        tp.revs = 60.0f + 400.0f * kk;
        tp.axisDeg = (5.0f + 50.0f * kk) * (c > 0 ? -1.0f : 1.0f);
        return true;
    }
};

// Scripted gesture for tests: from the middle, slide sideways to screen x `sx`, then swipe up for `dur`
// seconds, leaning `lean` (screen widths, + = right) with a sideways bulge `bulge` (+ = bulges right).
static std::vector<TouchPoint> demoSwipe(float sx, float dur, float lean, float bulge) {
    std::vector<TouchPoint> g;
    for (int i = 0; i <= 10; i++) g.push_back({0.05f * i, 0.5f + (sx - 0.5f) * i / 10.0f, 0.85f});
    float t0 = 0.6f;
    for (int i = 1; i <= 30; i++) {
        float u = i / 30.0f;
        g.push_back({t0 + dur * u, sx + lean * u + bulge * std::sin(u * 3.14159f), 0.85f - 0.6f * u});
    }
    return g;
}
