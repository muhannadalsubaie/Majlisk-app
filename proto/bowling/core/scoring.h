// Ten-pin bowling rules and scoring (one player's sheet). No rendering, no physics: shared by the app on
// iOS and Android and by the server, so everybody shows the same score.
//
// Rules:
//  - 10 frames. Frames 1-9: up to 2 balls; a strike (all 10 on the first ball) ends the frame.
//  - Strike = 10 + the next 2 balls. Spare (all 10 with 2 balls) = 10 + the next ball. Open = pins knocked.
//  - Frame 10: a strike or a spare earns extra balls (3 balls at most); the rack is reset after
//    every strike and after a spare.
//  - Pins knocked by a ball are counted on the pins still standing before it (0..standing).
#pragma once
#include <array>
#include <cstdint>
#include <string>
#include <vector>

namespace bowling {

constexpr uint16_t ALL_PINS = 0x3FF;   // pin 1 = bit 0 ... pin 10 = bit 9

inline int pinCount(uint16_t m) { int n = 0; for (int i = 0; i < 10; i++) n += (m >> i) & 1; return n; }

struct Sheet {
    std::vector<int> rolls;            // pins knocked by each ball, in order
    std::vector<std::array<int, 2>> frameStart;   // (frame, index of its first ball) for every frame started

    // ---- state of the game for this player
    int frame() const { return (int)frameStart.size() == 0 ? 0 : frameStart.back()[0]; }   // 0-based current frame

    // balls already thrown in the current frame
    int ballsInFrame() const { return frameStart.empty() ? 0 : (int)rolls.size() - frameStart.back()[1]; }

    // pins standing for the next ball (bitmask). The physics tells which pins; this only says whether the
    // rack is fresh (all 10) — the caller keeps the exact standing set between balls of a frame.
    bool freshRack() const {
        if (frameStart.empty()) return true;
        int f = frame(), b = ballsInFrame(), i0 = frameStart.back()[1];
        if (b == 0) return true;
        if (f < 9) return false;
        // frame 10: fresh after a strike, or after a spare on balls 1-2
        if (b == 1) return rolls[i0] == 10;
        if (b == 2) return rolls[i0] == 10 ? rolls[i0 + 1] == 10 : rolls[i0] + rolls[i0 + 1] == 10;
        return false;
    }

    bool frameDone() const {
        if (frameStart.empty()) return true;
        int f = frame(), b = ballsInFrame(), i0 = frameStart.back()[1];
        if (f < 9) return b == 2 || (b == 1 && rolls[i0] == 10);
        if (b < 2) return false;
        if (b == 2) return rolls[i0] + rolls[i0 + 1] < 10 && rolls[i0] != 10;
        return true;
    }

    bool finished() const { return frame() == 9 && frameDone() && !frameStart.empty() && ballsInFrame() > 0; }

    // record one ball. Returns false if the game is already over or the count is impossible.
    bool roll(int pins, int standingBefore) {
        if (finished() || pins < 0 || pins > standingBefore) return false;
        if (frameStart.empty() || frameDone()) frameStart.push_back({(int)frameStart.size(), (int)rolls.size()});
        rolls.push_back(pins);
        return true;
    }

    // ---- scores
    // cumulative score after each frame, -1 while a frame is still waiting for its bonus balls
    std::array<int, 10> cumulative() const {
        std::array<int, 10> out; out.fill(-1);
        int total = 0;
        for (size_t k = 0; k < frameStart.size() && k < 10; k++) {
            int i = frameStart[k][1];
            int n = (int)rolls.size();
            auto at = [&](int j) { return j < n ? rolls[j] : -1; };
            int s;
            if (k < 9) {
                if (at(i) == 10) { if (at(i + 1) < 0 || at(i + 2) < 0) break; s = 10 + at(i + 1) + at(i + 2); }
                else if (at(i + 1) < 0) break;
                else if (at(i) + at(i + 1) == 10) { if (at(i + 2) < 0) break; s = 10 + at(i + 2); }
                else s = at(i) + at(i + 1);
            } else {
                // 10th: just the sum of its balls, once it is complete
                bool done = (k == frameStart.size() - 1) && frameDone();
                if (!done) break;
                s = 0;
                for (int j = i; j < n; j++) s += rolls[j];
            }
            total += s;
            out[k] = total;
        }
        return out;
    }
    int total() const { int t = 0; for (int v : cumulative()) if (v >= 0) t = v; return t; }

    // what the screen shows in each box of a frame: "X", "/", "-", or the digit
    std::vector<std::string> marks(int k) const {
        std::vector<std::string> m;
        if (k >= (int)frameStart.size()) return m;
        int i = frameStart[k][1];
        int end = k + 1 < (int)frameStart.size() ? frameStart[k + 1][1] : (int)rolls.size();
        int prev = -1;     // pins of the previous ball in the same rack (for spares)
        for (int j = i; j < end; j++) {
            int p = rolls[j];
            std::string s;
            if (prev < 0 && p == 10) { s = "X"; prev = -1; }
            else if (prev >= 0 && prev + p == 10) { s = "/"; prev = -1; }
            else { s = p == 0 ? "-" : std::to_string(p); prev = prev < 0 ? p : -1; }
            m.push_back(s);
        }
        return m;
    }
};

}  // namespace bowling
