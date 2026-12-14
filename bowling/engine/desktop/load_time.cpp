// Load timing: how long the hall takes to open, and the first frames after it.
//   load_time <hall.glb> [quality]
#include "bowling_engine.h"
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <thread>
extern "C" void bowling_debug_step(BowlingSession* s, double dt);
extern "C" int bowling_debug_pending(BowlingSession* s);
static double now() { return std::chrono::duration<double>(std::chrono::steady_clock::now().time_since_epoch()).count(); }
int main(int argc, char** argv) {
    if (argc < 2) return 2;
    BowlingConfig c{};
    c.sceneGlb = argv[1]; c.themeId = "dark"; c.playerNames = "أ,ب"; c.botSkills = "-1,1"; c.localPlayer = 0;
    c.language = "ar"; c.quality = argc > 2 ? atoi(argv[2]) : 2; c.backend = BOWLING_BACKEND_VULKAN;
    double t0 = now();
    BowlingSession* s = bowling_create(&c);
    double t1 = now();
    std::printf("create %.2fs, shader jobs %d\n", t1 - t0, bowling_debug_pending(s));
    bowling_set_surface(s, nullptr, 1170, 2532);
    int n = 0;
    while (!bowling_ready(s) && n < 2000) { double a = now(); bowling_frame(s, 1.0 / 60); n++; std::this_thread::sleep_for(std::chrono::milliseconds(16)); if (now() - a > 0.03) std::printf("warm frame %d %.0fms\n", n, (now() - a) * 1000); }
    std::printf("pending %d; ready after %d frames, %.2fs\n", bowling_debug_pending(s), n, now() - t1);
    for (int i = 0; i < 8; i++) { double a = now(); bowling_frame(s, 1.0 / 60); std::printf("frame %d %.0fms\n", i, (now() - a) * 1000); }
    bowling_destroy(s);
}
