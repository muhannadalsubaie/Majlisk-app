// Linux test harness: plays a scripted game headless and writes frames.
//   bowling_desktop <scene.glb> <outdir> [theme] [quality] [seconds] [everyNth]
// The human seat throws a scripted flick as soon as it may aim; the second
// seat is a bot. Frames are PPM (bottom-up flipped to top-down).
#include "bowling_engine.h"
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>

extern "C" int bowling_debug_capture(BowlingSession* s, double dt, unsigned char* rgba);
extern "C" void bowling_debug_step(BowlingSession* s, double dt);
extern "C" void bowling_debug_camera(BowlingSession* s, const float* pos, const float* look);

int main(int argc, char** argv) {
    if (argc < 3) { std::fprintf(stderr, "usage: %s scene.glb outdir [theme] [quality] [seconds] [every]\n", argv[0]); return 2; }
    const int W = std::getenv("W") ? std::atoi(std::getenv("W")) : 540;
    const int H = std::getenv("H") ? std::atoi(std::getenv("H")) : 1170;
    BowlingConfig c{};
    c.sceneGlb = argv[1];
    c.themeId = argc > 3 ? argv[3] : "dark";
    c.quality = argc > 4 ? std::atoi(argv[4]) : 1;
    double seconds = argc > 5 ? std::atof(argv[5]) : 30.0;
    int every = argc > 6 ? std::atoi(argv[6]) : 15;
    c.playerNames = std::getenv("PLAYERS") ? std::getenv("PLAYERS") : "أنت,بوت";
    c.botSkills = std::getenv("BOTS") ? std::getenv("BOTS") : "-1,2";
    c.language = "ar";
    c.ballSkins = std::getenv("BALLS");
    c.ballsDir = std::getenv("BALLS_DIR");
    c.backend = std::getenv("GL") ? BOWLING_BACKEND_OPENGL : BOWLING_BACKEND_VULKAN;
    BowlingSession* s = bowling_create(&c);
    if (!s) { std::fprintf(stderr, "create failed\n"); return 1; }
    bowling_set_surface(s, nullptr, W, H);
    if (const char* cam = std::getenv("CAM")) {  // "px,py,pz,lx,ly,lz": fixed camera stills
        float v[6] = {0};
        std::sscanf(cam, "%f,%f,%f,%f,%f,%f", &v[0], &v[1], &v[2], &v[3], &v[4], &v[5]);
        bowling_debug_camera(s, v, v + 3);
    }
    std::vector<unsigned char> px((size_t)W * H * 4), row((size_t)W * 3);
    const double dt = 1.0 / 30.0;
    double t = 0;
    int frame = 0, thrown = 0;
    const char* flickEnv = std::getenv("FLICK");  // "vx,vy,startX-aim"
    float fvx = 0.05f, fvy = -2.2f;
    if (flickEnv) std::sscanf(flickEnv, "%f,%f", &fvx, &fvy);
    double aimingSince = -1;
    while (t < seconds) {
        BowlingHud h;
        bowling_hud(s, &h);
        if (h.state == 2 && h.localTurn) {  // Aiming, our turn: wait 0.8 s, then flick
            if (aimingSince < 0) aimingSince = t;
            if (t - aimingSince > 0.8) {
                double t0 = t;
                bowling_touch(s, 0, 0.5f, 0.85f, t0);
                for (int i = 1; i <= 6; i++)
                    bowling_touch(s, 1, 0.5f + fvx * 0.02f * i, 0.85f + fvy * 0.02f * i, t0 + 0.02 * i);
                bowling_touch(s, 2, 0.5f + fvx * 0.14f, 0.85f + fvy * 0.14f, t0 + 0.14);
                thrown++;
                aimingSince = -1;
            }
        } else {
            aimingSince = -1;
        }
        bool cap = frame % every == 0;
        if (cap) {
            if (!bowling_debug_capture(s, dt, px.data())) { std::fprintf(stderr, "capture failed\n"); return 1; }
            char path[512];
            std::snprintf(path, sizeof path, "%s/f_%05d.ppm", argv[2], frame);
            FILE* f = std::fopen(path, "wb");
            std::fprintf(f, "P6 %d %d 255\n", W, H);
            for (int y = H - 1; y >= 0; y--) {
                for (int x = 0; x < W; x++) {
                    row[x * 3] = px[((size_t)y * W + x) * 4];
                    row[x * 3 + 1] = px[((size_t)y * W + x) * 4 + 1];
                    row[x * 3 + 2] = px[((size_t)y * W + x) * 4 + 2];
                }
                std::fwrite(row.data(), 1, row.size(), f);
            }
            std::fclose(f);
        } else {
            bowling_debug_step(s, dt);
        }
        BowlingEvent e;
        while (bowling_poll_event(s, &e)) {
            if (e.type == BOWLING_EV_SOUND) continue;
            std::printf("t=%6.2f ev=%d p=%d v=%d pat=%d %s\n", t, e.type, e.player, e.value, e.pattern, e.text);
        }
        t += dt;
        frame++;
    }
    BowlingHud h;
    bowling_hud(s, &h);
    for (int p = 0; p < h.playerCount; p++) std::printf("player %d total %d marks %s\n", p, h.totals[p], h.marks[p]);
    bowling_destroy(s);
    return 0;
}
