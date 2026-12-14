// Accessibility / feedback audit (desktop, real engine + physics + renderer):
//   bowling_audit <scene.glb> <outdir>
// Checks, one by one: stereo pan follows the ball (left/centre/right),
// vibration on every key moment, screen-reader announcements (aim position,
// gutter side, results), and the screen-reader throw (double tap + swipe).
// Writes stills (aim_left/centre/right, roll_right) so the screen side can be
// compared with the pan sign by eye.
#include "bowling_engine.h"
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

extern "C" int bowling_debug_capture(BowlingSession* s, double dt, unsigned char* rgba);
extern "C" void bowling_debug_step(BowlingSession* s, double dt);

static const int W = 360, H = 780;
static const double DT = 1.0 / 30.0;
static int fails = 0;
static double clk = 1.0;  // touch timestamps (seconds, monotonic)
static void check(bool ok, const char* what) {
    std::printf("%s  %s\n", ok ? "PASS" : "FAIL", what);
    if (!ok) fails++;
}

struct Log {
    std::vector<BowlingEvent> ev;
    std::vector<std::pair<float, float>> roll;  // (rollGain, rollPan) while rolling
    bool has(int type, int pattern = -1) const {
        for (auto& e : ev) if (e.type == type && (pattern < 0 || e.pattern == pattern)) return true;
        return false;
    }
    bool said(const char* needle) const {
        for (auto& e : ev) if (e.type == BOWLING_EV_ANNOUNCE && std::strstr(e.text, needle)) return true;
        return false;
    }
    bool saidExactly(const char* text) const {
        for (auto& e : ev) if (e.type == BOWLING_EV_ANNOUNCE && std::strcmp(e.text, text) == 0) return true;
        return false;
    }
};

static void pump(BowlingSession* s, Log& log, double seconds) {
    for (double t = 0; t < seconds; t += DT) {
        bowling_debug_step(s, DT);
        clk += DT;
        BowlingEvent e;
        while (bowling_poll_event(s, &e)) log.ev.push_back(e);
        BowlingHud h;
        bowling_hud(s, &h);
        if (h.rollGain > 0.01f) log.roll.push_back({h.rollGain, h.rollPan});
    }
}

static void still(BowlingSession* s, const std::string& path) {
    std::vector<unsigned char> px((size_t)W * H * 4), row((size_t)W * 3);
    if (!bowling_debug_capture(s, DT, px.data())) return;
    FILE* f = std::fopen(path.c_str(), "wb");
    std::fprintf(f, "P6 %d %d 255\n", W, H);
    for (int y = H - 1; y >= 0; y--) {
        for (int x = 0; x < W; x++)
            for (int c = 0; c < 3; c++) row[x * 3 + c] = px[((size_t)y * W + x) * 4 + c];
        std::fwrite(row.data(), 1, row.size(), f);
    }
    std::fclose(f);
}

static BowlingSession* practice(const char* scene, int accessible) {
    BowlingConfig c{};
    c.sceneGlb = scene;
    c.themeId = "dark";
    c.playerNames = "أنت";
    c.botSkills = "-1";
    c.language = "ar";
    c.quality = 1;
    c.backend = std::getenv("GL") ? BOWLING_BACKEND_OPENGL : BOWLING_BACKEND_VULKAN;
    c.accessibleThrow = accessible;
    BowlingSession* s = bowling_create(&c);
    if (s) bowling_set_surface(s, nullptr, W, H);
    return s;
}

static bool waitAiming(BowlingSession* s, Log& log) {
    for (int i = 0; i < 600; i++) {
        BowlingHud h;
        bowling_hud(s, &h);
        // Aiming. The camera glides in (no cut after skipping the walk): let it settle
        if (h.state == 2 && h.localTurn) { pump(s, log, 2.5); return true; }
        if (h.state == 0 || h.state == 1) bowling_skip(s);
        pump(s, log, DT);
    }
    return false;
}

// Straight flick from the ball (normalised screen coords), like a finger.
static void flick(BowlingSession* s, float dx) {
    double t0 = clk;
    clk += 0.2;
    bowling_touch(s, 0, 0.5f, 0.85f, t0);
    for (int i = 1; i <= 6; i++) bowling_touch(s, 1, 0.5f + dx * 0.02f * i, 0.85f - 2.2f * 0.02f * i, t0 + 0.02 * i);
    bowling_touch(s, 2, 0.5f + dx * 0.14f, 0.85f - 2.2f * 0.14f, t0 + 0.14);
}

int main(int argc, char** argv) {
    if (argc < 3) { std::fprintf(stderr, "usage: %s scene.glb outdir\n", argv[0]); return 2; }
    const std::string out = argv[2];

    // ---- 1) aiming: nudge left / right, announcements + stills ----
    {
        BowlingSession* s = practice(argv[1], 0);
        Log log;
        check(s && waitAiming(s, log), "practice game reaches aiming");
        check(log.has(BOWLING_EV_HAPTIC, 1), "vibration: your turn (TurnStart)");
        check(log.ev.size() && log.has(BOWLING_EV_ANNOUNCE), "screen reader: turn/aim announced");
        still(s, out + "/aim_centre.ppm");
        Log a;
        bowling_nudge_aim(s, 0.30f);
        pump(s, a, 0.3);
        still(s, out + "/aim_right.ppm");
        check(a.said("يمين"), "nudge right is announced as right (يمين)");
        {
            bool tick = false;
            for (auto& e : a.ev) if (e.type == BOWLING_EV_SOUND && e.value == 4) { tick = e.pan > 0.2f; std::printf("      nudge right tick pan %+.2f\n", e.pan); }
            check(tick, "nudge right: tick sound in the RIGHT ear");
            check(a.has(BOWLING_EV_HAPTIC), "nudge right: light vibration");
        }
        Log b;
        bowling_nudge_aim(s, -0.60f);
        pump(s, b, 0.3);
        still(s, out + "/aim_left.ppm");
        check(b.said("يسار"), "nudge left is announced as left (يسار)");
        {
            bool tick = false;
            for (auto& e : b.ev) if (e.type == BOWLING_EV_SOUND && e.value == 4) { tick = e.pan < -0.2f; std::printf("      nudge left tick pan %+.2f\n", e.pan); }
            check(tick, "nudge left: tick sound in the LEFT ear");
        }
        Log c;
        bowling_nudge_aim(s, 0.30f);
        pump(s, c, 0.3);
        check(c.saidExactly("0"), "back to centre is announced (0)");
        {
            bool tone = false;
            for (auto& e : c.ev) if (e.type == BOWLING_EV_SOUND && e.value == 9 && std::fabs(e.pan) < 0.01f) tone = true;
            check(tone, "centre: its own tone, in both ears equally");
            check(c.has(BOWLING_EV_HAPTIC), "centre: vibration pulse");
        }
        for (auto& e : a.ev) if (e.type == BOWLING_EV_ANNOUNCE) std::printf("      «%s»\n", e.text);

        // ---- 1b) drag the ball sideways with a finger (no buttons) ----
        auto drag = [&](float fromX, float toX, Log& l) {
            double t0 = clk;
            bowling_touch(s, 0, fromX, 0.85f, t0);
            for (int i = 1; i <= 20; i++) {
                bowling_touch(s, 1, fromX + (toX - fromX) * i / 20.0f, 0.85f, t0 + 0.03 * i);
                pump(s, l, 0.03);
            }
            bowling_touch(s, 2, toX, 0.85f, clk);
            pump(s, l, 0.3);
        };
        Log d;
        drag(0.5f, 0.7f, d);
        {
            int ticks = 0; bool right = true;
            for (auto& e : d.ev) if (e.type == BOWLING_EV_SOUND && e.value == 4) { ticks++; right = right && e.pan > 0.0f; }
            std::printf("      drag right: %d ticks\n", ticks);
            check(ticks >= 3 && right, "drag right: a tick every step, all in the RIGHT ear");
            check(d.has(BOWLING_EV_HAPTIC), "drag right: light vibration each step");
            check(d.said("يمين"), "drag right: where the ball stands is announced (يمين)");
            BowlingHud h; bowling_hud(s, &h);
            check(h.state == 2, "a sideways drag does not throw");
        }
        Log d2;
        drag(0.7f, 0.5f, d2);
        {
            bool tone = false;
            for (auto& e : d2.ev) if (e.type == BOWLING_EV_SOUND && e.value == 9 && std::fabs(e.pan) < 0.01f) tone = true;
            check(tone, "drag back to the middle: the centre tone");
            check(d2.saidExactly("0"), "drag back: announced in the middle (0)");
        }
        bowling_destroy(s);
    }

    // ---- 2) roll pan: aimed left, centre, right ----
    const float aims[3] = {-0.35f, 0.0f, 0.35f};
    const char* names[3] = {"left", "centre", "right"};
    float meanPan[3] = {0, 0, 0};
    for (int k = 0; k < 3; k++) {
        BowlingSession* s = practice(argv[1], 0);
        Log log;
        waitAiming(s, log);
        bowling_nudge_aim(s, aims[k]);
        pump(s, log, 0.2);
        Log r;
        flick(s, 0.0f);
        pump(s, r, 0.9);
        if (k == 2) still(s, out + "/roll_right.ppm");
        pump(s, r, 11.0);
        // the start of the roll (ball still near where it was placed)
        float sum = 0; int n = 0;
        for (size_t i = 0; i < r.roll.size() && i < 12; i++) { sum += r.roll[i].second; }
        n = (int)r.roll.size();
        meanPan[k] = n ? sum / std::min<int>(n, 12) : 0;
        std::printf("      aim %-6s: rolling sound frames %d, start pan %+.2f\n", names[k], n, meanPan[k]);
        check(n > 10, (std::string("rolling sound plays (") + names[k] + ")").c_str());
        check(r.has(BOWLING_EV_HAPTIC, 2), (std::string("vibration: ball release (") + names[k] + ")").c_str());
        // the first pin hit (ball meets the pins) comes from where the ball is
        bool impact = false, impactPanOk = true;
        for (auto& e : r.ev)
            if (e.type == BOWLING_EV_SOUND && (e.value == 1 || e.value == 6)) {
                impact = true;
                std::printf("      first pin hit pan %+.2f\n", e.pan);
                if (k == 0 && e.pan > 0.1f) impactPanOk = false;
                if (k == 2 && e.pan < -0.1f) impactPanOk = false;
                break;
            }
        check(impact, (std::string("pin crash sound (") + names[k] + ")").c_str());
        check(impactPanOk, (std::string("pin crash comes from the ball's side (") + names[k] + ")").c_str());
        bool resultSaid = false;
        for (auto& e : r.ev) if (e.type == BOWLING_EV_ANNOUNCE) { std::printf("      «%s»\n", e.text); resultSaid = true; }
        check(resultSaid, (std::string("result announced (") + names[k] + ")").c_str());
        check(r.has(BOWLING_EV_HAPTIC) , (std::string("vibration on pins/result (") + names[k] + ")").c_str());
        bowling_destroy(s);
    }
    check(meanPan[0] < -0.15f, "ball on the left  -> sound in the LEFT ear");
    check(std::fabs(meanPan[1]) < 0.12f, "ball in the middle -> sound in the middle");
    check(meanPan[2] > 0.15f, "ball on the right -> sound in the RIGHT ear");

    // ---- 3) gutter: drift right, warning vibration + side announced ----
    {
        BowlingSession* s = practice(argv[1], 0);
        Log log;
        waitAiming(s, log);
        bowling_nudge_aim(s, 0.30f);
        pump(s, log, 0.2);
        Log r;
        flick(s, 0.35f);
        pump(s, r, 10.0);
        int gutterBuzz = 0;
        for (auto& e : r.ev) if (e.type == BOWLING_EV_HAPTIC && e.pattern == 3) gutterBuzz++;
        std::printf("      gutter vibrations: %d\n", gutterBuzz);
        check(gutterBuzz >= 1, "vibration: ball near / in the gutter");
        bool sideOk = false, gutterSnd = false;
        for (auto& e : r.ev) {
            if (e.type == BOWLING_EV_ANNOUNCE) std::printf("      «%s»\n", e.text);
            if (e.type == BOWLING_EV_ANNOUNCE && std::strstr(e.text, "يمين")) sideOk = true;
            if (e.type == BOWLING_EV_SOUND && e.value == 3) { gutterSnd = true; std::printf("      gutter sound pan %+.2f\n", e.pan); if (e.pan <= 0) sideOk = false; }
        }
        check(sideOk, "gutter on the right: announced right + sound on the right");
        check(gutterSnd, "gutter sound plays");
        bowling_destroy(s);
    }

    // ---- 4) screen reader: the spot over the ball, then double-tap-and-hold
    //         passes the finger through -> a normal swipe from the ball
    //         (speed = power, direction = deviation), exactly like sighted.
    {
        struct R { int frames; float endPan; };
        auto run = [&](float aim, float speed, float dirX, const char* tag) -> R {
            BowlingSession* s = practice(argv[1], 0);
            Log log;
            waitAiming(s, log);
            if (aim != 0) { bowling_nudge_aim(s, aim); pump(s, log, 0.3); }
            still(s, out + "/spot_" + tag + ".ppm");
            float b[3] = {0, 0, 0};
            int ok = bowling_ball_screen(s, b);
            std::printf("      [%s] ball on screen: %d  x=%.3f y=%.3f r=%.3f\n", tag, ok, b[0], b[1], b[2]);
            check(ok == 1 && b[0] > 0 && b[0] < 1 && b[1] > 0.5f && b[1] < 1 && b[2] > 0.01f, (std::string("ball spot found on screen (") + tag + ")").c_str());
            // finger goes down ON the ball and swipes up
            double t0 = clk; clk += 0.4;
            const float dur = 0.30f / speed;
            bowling_touch(s, 0, b[0], b[1], t0);
            for (int i = 1; i <= 8; i++)
                bowling_touch(s, 1, b[0] + dirX * 0.04f * i, b[1] - 0.04f * i, t0 + dur * i / 8);
            bowling_touch(s, 2, b[0] + dirX * 0.32f, b[1] - 0.32f, t0 + dur);
            Log r;
            pump(s, r, 12.0);
            R res{(int)r.roll.size(), r.roll.empty() ? 0.f : r.roll[r.roll.size() * 3 / 4].second};
            check(r.has(BOWLING_EV_HAPTIC, 2), (std::string("swipe from the ball throws (") + tag + ")").c_str());
            bowling_destroy(s);
            return res;
        };
        float sp[3];
        run(0.30f, 1.0f, 0.0f, "right");
        R slow = run(0.0f, 0.6f, 0.0f, "slow");
        R fast = run(0.0f, 2.0f, 0.0f, "fast");
        R toR = run(0.0f, 1.0f, 0.18f, "angled_right");
        R toL = run(0.0f, 1.0f, -0.18f, "angled_left");
        (void)sp;
        std::printf("      slow swipe: ball rolled %d frames, fast swipe: %d frames\n", slow.frames, fast.frames);
        check(fast.frames < slow.frames, "faster swipe = faster ball (reaches the pins sooner)");
        std::printf("      angled right: late pan %+.2f, angled left: late pan %+.2f\n", toR.endPan, toL.endPan);
        check(toR.endPan > toL.endPan + 0.1f, "swipe direction sets the deviation (right vs left)");
    }

    std::printf(fails ? "\n%d CHECK(S) FAILED\n" : "\nALL FEEDBACK CHECKS PASSED\n", fails);
    return fails ? 1 : 0;
}
