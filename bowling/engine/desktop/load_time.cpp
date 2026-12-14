// Load timing: opening the hall directly, and with the seats-page preload.
//   load_time <hall.glb> [quality]
#include "bowling_engine.h"
#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <thread>
static double now() { return std::chrono::duration<double>(std::chrono::steady_clock::now().time_since_epoch()).count(); }
static void untilReady(BowlingSession* s, double t1) {
    bowling_set_surface(s, nullptr, 1170, 2532);
    int n = 0; double worst = 0;
    while (!bowling_ready(s) && n < 2000) {
        double a = now(); bowling_frame(s, 1.0 / 60); n++; worst = std::max(worst, now() - a);
        std::this_thread::sleep_for(std::chrono::milliseconds(16));
    }
    std::printf("  ready after %d frames, %.2fs (worst frame %.0fms)\n", n, now() - t1, worst * 1000);
}
int main(int argc, char** argv) {
    if (argc < 2) return 2;
    BowlingConfig c{};
    c.sceneGlb = argv[1]; c.themeId = "dark"; c.playerNames = "أ,ب"; c.botSkills = "-1,1"; c.localPlayer = 0;
    c.language = "ar"; c.quality = argc > 2 ? atoi(argv[2]) : 2; c.backend = BOWLING_BACKEND_VULKAN;
    std::printf("direct:\n");
    double t0 = now();
    BowlingSession* s = bowling_create(&c);
    std::printf("  create %.2fs\n", now() - t0);
    untilReady(s, t0);
    bowling_destroy(s);

    std::printf("preloaded on the seats page:\n");
    t0 = now();
    BowlingHall* h = bowling_hall_preload(c.sceneGlb, c.themeId, c.quality, c.backend, nullptr, nullptr);
    std::printf("  preload start %.0fms\n", (now() - t0) * 1000);
    int n = 0; double worst = 0;
    while (true) {
        double a = now(); int r = bowling_hall_step(h); n++; worst = std::max(worst, now() - a); if (now() - a > 0.03) std::printf("  step %d: %.0fms\n", n, (now() - a) * 1000);
        if (r) break;
        std::this_thread::sleep_for(std::chrono::milliseconds(16));
    }
    std::printf("  hall ready in %.2fs over %d frames (worst step %.0fms)\n", now() - t0, n, worst * 1000);
    double t1 = now();
    s = bowling_create_with_hall(&c, h);
    std::printf("  start match %.0fms\n", (now() - t1) * 1000);
    untilReady(s, t1);
    bowling_destroy(s);
}
