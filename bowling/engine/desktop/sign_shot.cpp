// Close look at the «مجلسك» neon on the back wall (checks its glow).
//   sign_shot <hall.glb> <out.ppm> [quality] [theme] [px py pz lx ly lz]
#include "bowling_engine.h"
#include <cstdio>
#include <cstdlib>
#include <vector>
extern "C" int bowling_debug_capture(BowlingSession* s, double dt, unsigned char* rgba);
extern "C" void bowling_debug_camera(BowlingSession* s, const float* pos, const float* look);
static const int W = 720, H = 540;
int main(int argc, char** argv) {
    if (argc < 3) return 2;
    BowlingConfig c{};
    c.sceneGlb = argv[1]; c.themeId = argc > 4 ? argv[4] : "dark"; c.playerNames = "أنت"; c.botSkills = "-1";
    c.language = "ar"; c.quality = argc > 3 ? atoi(argv[3]) : 2; c.backend = BOWLING_BACKEND_VULKAN;
    BowlingSession* s = bowling_create(&c);
    bowling_set_surface(s, nullptr, W, H);
    float pos[3] = {0, 2.6f, -9.0f}, look[3] = {0, 3.3f, -22.0f};
    if (argc > 10) for (int i = 0; i < 3; i++) { pos[i] = (float)atof(argv[5 + i]); look[i] = (float)atof(argv[8 + i]); }
    bowling_debug_camera(s, pos, look);
    std::vector<unsigned char> px((size_t)W * H * 4);
    for (int f = 0; f < 20; f++) bowling_debug_capture(s, 1.0 / 60, px.data());
    FILE* o = std::fopen(argv[2], "wb");
    std::fprintf(o, "P6 %d %d 255\n", W, H);
    for (int y = H - 1; y >= 0; y--) for (int x = 0; x < W; x++) std::fwrite(&px[((size_t)y * W + x) * 4], 1, 3, o);
    std::fclose(o);
    bowling_destroy(s);
}
