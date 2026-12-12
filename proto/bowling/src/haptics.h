// Haptics for bowling: one list of vibration events for the whole turn, the same on iOS and Android.
//
// An event is either a short tap (transient) or a buzz that lasts (continuous):
//   intensity 0..1  how strong
//   sharpness 0..1  0 = soft deep thud, 1 = crisp click (iOS uses it directly; Android picks thud/click/tick)
// The platform players (platform/ios/BowlingHaptics.swift, platform/android/BowlingHaptics.kt) play the list
// against the clock of the turn, so the phone feels exactly what the player sees and hears:
//   - getting up from the sofa and every footstep on the way to the lane (soft)
//   - the ball arriving in the hands (a firm thud)
//   - aiming: a light tick when the ball reaches the edge of the lane
//   - the throw: the ball landing on the lane, then a rumble that follows the roll and fades with distance
//     (rougher in the gutter)
//   - the crash into the pins (strength from how hard the ball went in), then pins clattering, then the pinsetter
#pragma once
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <string>
#include <vector>

struct HapticEvent {
    float t;            // seconds from the start of the list
    float intensity;    // 0..1
    float sharpness;    // 0..1
    float dur = 0;      // 0 = transient tap, > 0 = continuous for this long
};

struct HapticTrack {
    std::vector<HapticEvent> ev;
    void tap(float t, float i, float s) { ev.push_back({t, std::clamp(i, 0.0f, 1.0f), std::clamp(s, 0.0f, 1.0f), 0}); }
    void buzz(float t, float d, float i, float s) { ev.push_back({t, std::clamp(i, 0.0f, 1.0f), std::clamp(s, 0.0f, 1.0f), d}); }
    void shift(float dt) { for (auto& e : ev) e.t += dt; }
    void append(const HapticTrack& o, float at) { for (auto e : o.ev) { e.t += at; ev.push_back(e); } }
    void sort() { std::sort(ev.begin(), ev.end(), [](auto& a, auto& b) { return a.t < b.t; }); }
    // text file read by the review tools: "T t intensity sharpness" / "C t dur intensity sharpness"
    void write(const std::string& path) const {
        FILE* f = fopen(path.c_str(), "w");
        if (!f) return;
        fprintf(f, "# T t intensity sharpness | C t duration intensity sharpness\n");
        for (auto& e : ev) {
            if (e.dur > 0) fprintf(f, "C %.3f %.3f %.3f %.3f\n", e.t, e.dur, e.intensity, e.sharpness);
            else fprintf(f, "T %.3f %.3f %.3f\n", e.t, e.intensity, e.sharpness);
        }
        fclose(f);
    }
};

// ---- the throw, from the physics (SimResult is defined in main.cpp; this is a template so the header stays standalone)
template <class Sim>
static HapticTrack throwHaptics(const Sim& r, int simHz, float headPinZ) {
    HapticTrack h;
    // ball landing on the lane at release
    h.tap(0.02f, 0.55f, 0.25f);
    // rolling rumble: short continuous slices that follow the speed and fade as the ball goes away
    const float slice = 0.1f;
    int step = std::max(1, (int)(slice * simHz));
    float impact = r.impactT > 0 ? r.impactT : 1e9f;
    for (size_t i = 0; i + step < r.frames.size(); i += step) {
        float t = i / (float)simHz;
        if (t >= impact) break;
        auto& f = r.frames[i];
        if (!f.ballOnLane && !f.ballInGutter) continue;
        float far = std::clamp(f.ballP.z / headPinZ, 0.0f, 1.0f);
        float sp = std::clamp(f.ballSpeed / 8.0f, 0.0f, 1.2f);
        float in = (0.32f - 0.22f * far) * sp;
        float sh = f.ballInGutter ? 0.55f : 0.12f;   // the gutter feels rough and rattly
        if (f.ballInGutter) in *= 1.3f;
        h.buzz(t, slice, in, sh);
    }
    // the crash: strength from the ball-pin contacts in the first 0.3 s
    float power = 0;
    int knocks = 0;
    float lastKnock = -1;
    for (auto& e : r.sounds) {
        if (e.kind == 0 && e.t - impact < 0.3f && e.t >= impact) power += e.speed;
    }
    if (r.impactT > 0) {
        h.tap(impact, std::clamp(0.45f + power / 20.0f, 0.45f, 1.0f), 0.75f);
        h.buzz(impact + 0.02f, 0.35f, std::clamp(0.25f + power / 40.0f, 0.25f, 0.6f), 0.4f);
    }
    // pins clattering: small taps, at most one every 45 ms, weaker as time passes
    for (auto& e : r.sounds) {
        if (e.kind == 0 || e.kind == 4) continue;
        if (e.t - lastKnock < 0.045f || e.t < impact + 0.05f) continue;
        float fade = std::clamp(1.0f - (e.t - impact) / 2.5f, 0.2f, 1.0f);
        float in = std::clamp(e.speed / 6.0f, 0.1f, 0.5f) * fade;
        if (in < 0.12f) continue;
        h.tap(e.t, in, e.kind == 1 ? 0.85f : 0.5f);
        lastKnock = e.t;
        if (++knocks > 40) break;
    }
    // pinsetter sweeping and setting the rack: a low hum
    if (r.impactT > 0) h.buzz(impact + 3.0f, 1.2f, 0.12f, 0.05f);
    h.sort();
    return h;
}
