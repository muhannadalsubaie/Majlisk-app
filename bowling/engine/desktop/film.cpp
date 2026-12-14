// Camera film strip: plays the start of a turn and a throw without skipping,
// and saves a frame every few tenths of a second (checks the glide, no cuts,
// and the ball sliding in from the side).
//   film <hall.glb> <outdir>
#include "bowling_engine.h"
#include <cstdio>
#include <string>
#include <vector>
extern "C" int bowling_debug_capture(BowlingSession* s, double dt, unsigned char* rgba);
static const int W = 180, H = 390;
int main(int argc, char** argv) {
    if (argc < 3) return 2;
    BowlingConfig c{};
    c.sceneGlb = argv[1]; c.themeId = "dark"; c.playerNames = "أنت"; c.botSkills = "-1";
    c.language = "ar"; c.quality = 1; c.backend = BOWLING_BACKEND_VULKAN;
    BowlingSession* s = bowling_create(&c);
    bowling_set_surface(s, nullptr, W, H);
    std::vector<unsigned char> px((size_t)W * H * 4);
    const double dt = 1.0 / 60;
    int shot = 0, aimFrames = 0; bool thrown = false;
    for (int f = 0; f < 60 * 22; f++) {
        BowlingHud h{}; bowling_hud(s, &h);
        if (h.state == 2) aimFrames++;
        if (h.state == 2 && aimFrames == 150 && !thrown) {  // throw after the ball settled
            thrown = true; double t = f * dt;
            bowling_touch(s, 0, 0.5f, 0.85f, t);
            for (int k = 1; k <= 6; k++) bowling_touch(s, 1, 0.5f, 0.85f - 0.05f * k, t + 0.015 * k);
            bowling_touch(s, 2, 0.5f, 0.55f, t + 0.1);
        }
        bool keep = f % 12 == 0 || (h.state == 2 && aimFrames < 100 && aimFrames % 6 == 0);
        if (!bowling_debug_capture(s, dt, px.data())) continue;
        if (!keep) continue;
        char nm[64]; std::snprintf(nm, sizeof nm, "/f%03d_s%d.ppm", shot++, h.state);
        FILE* o = std::fopen((std::string(argv[2]) + nm).c_str(), "wb");
        std::fprintf(o, "P6 %d %d 255\n", W, H);
        for (int y = H - 1; y >= 0; y--) for (int x = 0; x < W; x++) std::fwrite(&px[((size_t)y * W + x) * 4], 1, 3, o);
        std::fclose(o);
    }
    bowling_destroy(s);
}
