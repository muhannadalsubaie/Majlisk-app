// Steering check with the real engine: the same throw with the phone tilted
// right, held level, and tilted left must end at clearly different places
// (right > level > left), and a flick whose path bows sideways must curve the
// ball compared with a straight flick.
//   steer_test <hall.glb>
#include "bowling_engine.h"
#include <cmath>
#include <cstdio>

extern "C" void bowling_debug_step(BowlingSession* s, double dt);
extern "C" void bowling_debug_ball(BowlingSession* s, float out[3]);

// Throws once and returns the ball's x when it reaches the head pin (or its
// lowest z). roll: phone tilt in radians while rolling. bow: sideways bow of
// the flick path (screen fraction, + = bows right).
static float run(const char* glb, float roll, float bow, float* maxTilt) {
    BowlingConfig c{};
    c.sceneGlb = glb; c.themeId = "dark"; c.playerNames = "أ"; c.localPlayer = 0;
    c.language = "ar"; c.quality = 0; c.backend = BOWLING_BACKEND_VULKAN;
    BowlingSession* s = bowling_create(&c);
    if (!s) return NAN;
    double t = 0;
    const double dt = 1.0 / 60.0;
    BowlingHud h{};
    for (int i = 0; i < 600; i++) {
        bowling_hud(s, &h);
        if (h.state == 2) break;
        bowling_skip(s);
        bowling_debug_step(s, dt); t += dt;
    }
    bowling_calibrate(s, 0, 0.6f);
    // upward flick from the bottom middle, 7 points, bowed sideways in the middle
    for (int k = 0; k <= 6; k++) {
        float y = 0.85f - 0.05f * k;
        float x = 0.5f + bow * std::sin(3.14159f * k / 6.0f);
        bowling_touch(s, k == 0 ? 0 : 1, x, y, t + 0.015 * k);
    }
    bowling_touch(s, 2, 0.5f, 0.55f, t + 0.1);
    float x = 0, best[3] = {0, 0, 1e9f};
    *maxTilt = 0;
    for (int i = 0; i < 60 * 12; i++) {
        bowling_tilt(s, roll, 0.6f, (float)dt);
        bowling_debug_step(s, dt); t += dt;
        bowling_hud(s, &h);
        *maxTilt = std::fmax(*maxTilt, std::fabs(h.tilt));
        float b[3];
        bowling_debug_ball(s, b);
        if (h.state == 3 && b[2] < best[2] && b[2] > -18.3f) { best[0] = b[0]; best[2] = b[2]; }
        if (h.state > 3) break;
    }
    x = best[0];
    bowling_destroy(s);
    return x;
}

int main(int argc, char** argv) {
    if (argc < 2) return 2;
    float tr, tl, tz;
    const float right = run(argv[1], 0.30f, 0, &tr);
    const float level = run(argv[1], 0.0f, 0, &tz);
    const float left = run(argv[1], -0.30f, 0, &tl);
    std::printf("tilt right %+.3f m (indicator %.2f), level %+.3f m (indicator %.2f), left %+.3f m (indicator %.2f)\n",
                right, tr, level, tz, left, tl);
    float a, b;
    const float straight = run(argv[1], 0, 0, &a);
    const float bowR = run(argv[1], 0, 0.06f, &b);
    const float bowL = run(argv[1], 0, -0.06f, &b);
    std::printf("flick straight %+.3f m, bowed right %+.3f m, bowed left %+.3f m\n", straight, bowR, bowL);
    bool ok = right > level + 0.08f && left < level - 0.08f && tr > 0.5f && tl > 0.5f && tz < 0.05f &&
              std::fabs(bowR - straight) > 0.05f && std::fabs(bowL - straight) > 0.05f && (bowR - straight) * (bowL - straight) < 0;
    std::printf(ok ? "STEERING OK\n" : "STEERING FAILED\n");
    return ok ? 0 : 1;
}
