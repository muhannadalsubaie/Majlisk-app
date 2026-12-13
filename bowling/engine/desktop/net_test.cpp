// Online sync check with the real engine (Jolt physics): two "devices"
// (seat 0 and seat 1) play a full game against each other through an
// in-memory relay. Each thrower tilts its phone differently; both devices
// must end every throw with the same pins and the same scores. A third
// device watches (online spectator, no seat) and must end with the same
// scores without ever sending anything. Seat 2 is a bot: the room picks one
// phone to throw for it (device 0, then device 1 halfway through) and the
// others replay that throw.
//   net_test <hall.glb>
#include "bowling_engine.h"
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <deque>
#include <string>

extern "C" void bowling_debug_step(BowlingSession* s, double dt);

int main(int argc, char** argv) {
    if (argc < 2) return 2;
    BowlingSession* dev[3];
    for (int i = 0; i < 3; i++) {
        BowlingConfig c{};
        c.sceneGlb = argv[1];
        c.themeId = "dark";
        c.playerNames = "أ,ب,ج";
        c.botSkills = "-1,-1,1";
        c.localPlayer = i < 2 ? i : -1;  // device 2 = watcher
        c.language = "ar";
        c.quality = 0;
        c.backend = BOWLING_BACKEND_VULKAN;
        c.online = 1;
        dev[i] = bowling_create(&c);
        if (!dev[i]) { std::fprintf(stderr, "create failed\n"); return 1; }
    }
    std::deque<std::string> relay;  // server: in-order broadcast
    relay.emplace_back("{\"t\":\"driver\",\"p\":0,\"d\":0}");
    bool handedOver = false;
    double t = 0;
    int throws = 0, mismatches = 0;
    int lastTotal[2][3] = {{-1, -1, -1}, {-1, -1, -1}};
    for (int frame = 0; frame < 60 * 60 * 12; frame++) {
        const double dt = 1.0 / 60.0;
        t += dt;
        for (int i = 0; i < 3; i++) {
            BowlingHud h{};
            bowling_hud(dev[i], &h);
            // Thrower: flick when aiming, then tilt (seat 0 right then left, seat 1 left).
            if (h.localTurn && h.state == 2 && std::fmod(t, 0.5) < dt) {
                bowling_skip(dev[i]);
                float x0 = 0.5f + (i ? -0.05f : 0.04f);
                bowling_touch(dev[i], 0, x0, 0.85f, t);
                for (int k = 1; k <= 6; k++) bowling_touch(dev[i], 1, x0, 0.85f - 0.05f * k, t + 0.015 * k);
                bowling_touch(dev[i], 2, x0, 0.55f, t + 0.1);
            }
            if (h.localTurn && h.state == 3) {
                float roll = i ? -0.25f : (std::fmod(t, 2.0) < 1.0 ? 0.3f : -0.15f);
                bowling_tilt(dev[i], roll, 0.0f, (float)dt);
            }
            if (h.state == 1 || h.state == 0 || h.state == 6) bowling_skip(dev[i]);
            // device frame rates differ on purpose: seat 1 renders at 45 fps, the watcher at 30
            bowling_debug_step(dev[i], i == 1 ? (frame % 4 == 3 ? 0.0 : dt * 4 / 3) : i == 2 ? (frame % 2 ? 0.0 : dt * 2) : dt);
            while (const char* m = bowling_net_take(dev[i])) {
                if (i == 2) { std::printf("WATCHER SENT %s\n", m); mismatches++; continue; }
                relay.emplace_back(m);
                if (std::strstr(m, "\"result\"")) throws++;
                if (std::strstr(m, "\"p\":2") && i != (handedOver ? 1 : 0)) { std::printf("WRONG BOT DRIVER %d\n", i); mismatches++; }
            }
        }
        if (!handedOver && throws >= 24 && relay.empty()) {
            // the first driver left: the room hands the bot to seat 1
            handedOver = true;
            relay.emplace_back("{\"t\":\"driver\",\"p\":1,\"d\":1}");
        }
        while (!relay.empty()) {  // deliver to both (each ignores its own echo)
            if (getenv("NETLOG") && relay.front().find("\"p\":2") != std::string::npos && relay.front().find("steer") == std::string::npos) std::printf("  %s\n", relay.front().c_str());
            for (int i = 0; i < 3; i++) bowling_net_apply(dev[i], relay.front().c_str());
            relay.pop_front();
        }
        BowlingHud a{}, b{};
        bowling_hud(dev[0], &a);
        bowling_hud(dev[1], &b);
        for (int p = 0; p < 3; p++) {
            if (a.state == 2 && b.state == 2 && a.currentPlayer == b.currentPlayer &&
                (a.totals[p] != lastTotal[0][p] || b.totals[p] != lastTotal[1][p])) {
                lastTotal[0][p] = a.totals[p];
                lastTotal[1][p] = b.totals[p];
                if (a.totals[p] != b.totals[p] || a.standing != b.standing) {
                    mismatches++;
                    std::printf("MISMATCH seat %d: %d vs %d (standing %x vs %x) A=%s B=%s\n", p, a.totals[p], b.totals[p], a.standing, b.standing, a.marks[p], b.marks[p]);
                }
            }
        }
        BowlingHud w{};
        bowling_hud(dev[2], &w);
        if (w.localTurn) { std::printf("WATCHER HAS A TURN\n"); mismatches++; }
        if (a.state == 7 && b.state == 7 && w.state == 7) {
            std::printf("game over after %d throws: A sees %d-%d-%d, B sees %d-%d-%d (bot %d), marks A0=%s B0=%s\n", throws, a.totals[0],
                        a.totals[1], a.totals[2], b.totals[0], b.totals[1], b.totals[2], a.totals[2], a.marks[0], b.marks[0]);
            std::printf("watcher sees %d-%d-%d\n", w.totals[0], w.totals[1], w.totals[2]);
            bool same = true;
            for (int p = 0; p < 3; p++)
                same = same && a.totals[p] == b.totals[p] && w.totals[p] == a.totals[p] &&
                       std::strcmp(a.marks[p], b.marks[p]) == 0 && std::strcmp(w.marks[p], a.marks[p]) == 0;
            same = same && handedOver;
            std::printf(same && !mismatches ? "SYNC OK\n" : "SYNC FAILED\n");
            for (int i = 0; i < 3; i++) bowling_destroy(dev[i]);
            return same && !mismatches ? 0 : 1;
        }
    }
    BowlingHud a{}, b{};
    bowling_hud(dev[0], &a);
    bowling_hud(dev[1], &b);
    std::printf("TIMEOUT throws=%d stateA=%d stateB=%d cur=%d/%d frame=%d/%d\n", throws, a.state, b.state, a.currentPlayer,
                b.currentPlayer, a.frame, b.frame);
    return 1;
}
