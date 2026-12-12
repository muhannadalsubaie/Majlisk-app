// A bowling game for several players at one lane (like the table games in the app): whose turn it is,
// which pins stand, what happens after each ball. No rendering, no physics.
//
// Turn order: each player bowls a whole frame (1-3 balls), then the next player, frame by frame
// (player 1 frame 1, player 2 frame 1, ..., player 1 frame 2, ...).
//
// Phases of a turn (the app drives the camera and the controls from these):
//   Intro    -> the player gets up from the sofa and walks to the lane (TurnIntro), ball into the hands
//   Aim      -> controls are live (tilt/touch), until the throw
//   Rolling  -> the ball is on its way (steering still possible), pins fall
//   Settle   -> wait for the pins to stop, show the result ("strike", "spare", "7 pins")
//   Sweep    -> the pinsetter clears the fallen pins (or resets the rack), then Aim again or next player
//   GameOver
#pragma once
#include "scoring.h"

namespace bowling {

enum class Phase { Intro, Aim, Rolling, Settle, Sweep, GameOver };

// what a ball did, for the announcement (screen reader + sound + haptics)
enum class Outcome { None, Gutter, Open, Spare, Strike, Split, Foul };

struct Player {
    std::string name;
    Sheet sheet;
};

struct Game {
    std::vector<Player> players;
    int cur = 0;                     // whose turn
    Phase phase = Phase::Intro;
    uint16_t standing = ALL_PINS;    // pins up for the next ball
    Outcome last = Outcome::None;
    int lastPins = 0;

    explicit Game(std::vector<std::string> names) { for (auto& n : names) players.push_back({n, {}}); }

    Player& player() { return players[cur]; }
    bool over() const { for (auto& p : players) if (!p.sheet.finished()) return false; return true; }

    // the intro finished (or was skipped): controls are live
    void ready() { if (phase == Phase::Intro || phase == Phase::Sweep) phase = Phase::Aim; }
    // the ball was released
    void thrown() { if (phase == Phase::Aim) phase = Phase::Rolling; }

    // the pins stopped: `standingAfter` comes from the physics. Returns the outcome to announce.
    Outcome settled(uint16_t standingAfter, bool gutter = false) {
        standingAfter &= standing;                     // a pin that was down stays down
        int before = pinCount(standing), knocked = before - pinCount(standingAfter);
        bool fresh = standing == ALL_PINS;
        Sheet& s = player().sheet;
        s.roll(knocked, before);
        lastPins = knocked;
        if (fresh && knocked == 10) last = Outcome::Strike;
        else if (!fresh && pinCount(standingAfter) == 0) last = Outcome::Spare;
        else if (knocked == 0 && gutter) last = Outcome::Gutter;
        else if (fresh && isSplit(standingAfter)) last = Outcome::Split;
        else last = Outcome::Open;
        // next rack
        turnEnds = s.finished() || s.frameDone();
        standing = turnEnds || s.freshRack() ? ALL_PINS : standingAfter;
        phase = Phase::Sweep;
        if (over()) phase = Phase::GameOver;
        return last;
    }

    // the pinsetter finished: the same player throws again (Aim), or the next player's turn starts (Intro)
    bool turnEnds = false;
    void sweepDone() {
        if (phase != Phase::Sweep) return;
        if (!turnEnds) { phase = Phase::Aim; return; }
        int n = (int)players.size();
        for (int k = 1; k <= n; k++) {
            int c = (cur + k) % n;
            if (!players[c].sheet.finished()) { cur = c; break; }
        }
        turnEnds = false;
        phase = Phase::Intro;
    }

    // split: head pin down, two or more groups of standing pins with a gap between them
    static bool isSplit(uint16_t m) {
        if (m & 1) return false;
        if (pinCount(m) < 2) return false;
        // pin columns from the bowler's left to right (x position of the spots)
        static const int col[10] = {3, 2, 4, 1, 3, 5, 0, 2, 4, 6};
        bool used[7] = {};
        for (int i = 0; i < 10; i++) if ((m >> i) & 1) used[col[i]] = true;
        int groups = 0; bool in = false;
        for (int c = 0; c < 7; c++) { if (used[c] && !in) groups++; in = used[c]; }
        return groups >= 2;
    }
};

}  // namespace bowling
