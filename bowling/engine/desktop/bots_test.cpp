// Bots online check: one phone (seat 0) plays with three bots (seats 1-3)
// and throws for them (the room's bot driver); a second phone watches.
// Nobody taps "skip" except on their own turn, like a real player.
// The match must reach the end and both phones must agree.
//   bots_test <hall.glb>
#include "bowling_engine.h"
#include <cmath>
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <deque>
#include <string>

extern "C" void bowling_debug_step(BowlingSession* s, double dt);

int main(int argc, char** argv) {
    if (argc < 2) return 2;
    BowlingSession* dev[2];
    for (int i = 0; i < 2; i++) {
        BowlingConfig c{};
        c.sceneGlb = argv[1];
        c.themeId = "dark";
        c.playerNames = "أ,ب,ج,د";
        c.botSkills = getenv("ALLBOTS") ? "1,1,1,1" : getenv("BOTS") ? getenv("BOTS") : "-1,1,1,1";
        c.localPlayer = i == 0 && !getenv("ALLBOTS") ? (getenv("ME") ? atoi(getenv("ME")) : 0) : -1;
        c.language = "ar";
        c.quality = 0;
        c.backend = BOWLING_BACKEND_VULKAN;
        c.online = 1;
        dev[i] = bowling_create(&c);
        if (!dev[i]) { std::fprintf(stderr, "create failed\n"); return 1; }
    }
    std::deque<std::string> relay;
    if (getenv("ALLBOTS")) {
        // only bots: the watching phone 0 throws for them (its app marks the message "me")
        bowling_net_apply(dev[0], "{\"me\":1,\"t\":\"driver\",\"p\":0,\"d\":-1,\"u\":\"w0\"}");
        bowling_net_apply(dev[1], "{\"t\":\"driver\",\"p\":0,\"d\":-1,\"u\":\"w0\"}");
    } else relay.emplace_back(std::string("{\"t\":\"driver\",\"p\":0,\"d\":") + (getenv("ME") ? getenv("ME") : "0") + "}");
    double t = 0;
    int lastState = -1, lastCur = -1;
    double since = 0;
    for (int frame = 0; frame < 60 * 60 * 20; frame++) {
        const double dt = 1.0 / 60.0;
        t += dt;
        for (int i = 0; i < 2; i++) {
            BowlingHud h{};
            bowling_hud(dev[i], &h);
            if (h.localTurn && h.state == 2 && std::fmod(t, 0.5) < dt) {
                bowling_touch(dev[i], 0, 0.5f, 0.85f, t);
                for (int k = 1; k <= 6; k++) bowling_touch(dev[i], 1, 0.5f, 0.85f - 0.05f * k, t + 0.015 * k);
                bowling_touch(dev[i], 2, 0.5f, 0.55f, t + 0.1);
            }
            if (h.localTurn && (h.state == 0 || h.state == 1)) bowling_skip(dev[i]);
            bowling_debug_step(dev[i], dt);
            while (const char* m = bowling_net_take(dev[i])) {
                if (i == 1) { std::printf("WATCHER SENT %s\n", m); return 1; }
                relay.emplace_back(m);
            }
        }
        while (!relay.empty()) {
            for (int i = 0; i < 2; i++) bowling_net_apply(dev[i], relay.front().c_str());
            relay.pop_front();
        }
        BowlingHud a{}, w{};
        bowling_hud(dev[0], &a);
        bowling_hud(dev[1], &w);
        if (a.state != lastState || a.currentPlayer != lastCur) { lastState = a.state; lastCur = a.currentPlayer; since = t; }
        if (t - since > 60) {
            std::printf("STUCK 60s: state=%d cur=%d frame=%d ball=%d bot=%d | watcher state=%d cur=%d\n", a.state, a.currentPlayer, a.frame, a.ball, a.isBot, w.state, w.currentPlayer);
            return 1;
        }
        if (a.state == 7 && w.state == 7) {
            bool same = true;
            for (int p = 0; p < 4; p++) same = same && a.totals[p] == w.totals[p];
            std::printf("game over %d-%d-%d-%d, watcher %d-%d-%d-%d\n%s\n", a.totals[0], a.totals[1], a.totals[2], a.totals[3],
                        w.totals[0], w.totals[1], w.totals[2], w.totals[3], same ? "BOTS OK" : "BOTS MISMATCH");
            return same ? 0 : 1;
        }
    }
    std::printf("TIMEOUT\n");
    return 1;
}
