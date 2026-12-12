// Tests for the bowling rules: clang++ -std=c++20 core/test_core.cpp -o build/test_core && build/test_core
#include "game.h"
#include <cstdio>
#include <cstdlib>
using namespace bowling;

static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL %s:%d %s\n", __FILE__, __LINE__, #c); fails++; } } while (0)

static Sheet play(std::vector<int> balls) {
    Sheet s; int standing = 10;
    for (int b : balls) {
        CHECK(s.roll(b, standing));
        standing = s.frameDone() || s.freshRack() ? 10 : standing - b;
    }
    return s;
}

int main() {
    // perfect game
    { Sheet s = play(std::vector<int>(12, 10)); CHECK(s.finished()); CHECK(s.total() == 300);
      CHECK(s.marks(0) == std::vector<std::string>{"X"}); CHECK((s.marks(9) == std::vector<std::string>{"X", "X", "X"})); }
    // all gutters
    { Sheet s = play(std::vector<int>(20, 0)); CHECK(s.finished()); CHECK(s.total() == 0); CHECK((s.marks(3) == std::vector<std::string>{"-", "-"})); }
    // all 9-spares + 9 = 190
    { std::vector<int> b; for (int i = 0; i < 10; i++) { b.push_back(9); b.push_back(1); } b.push_back(9);
      Sheet s = play(b); CHECK(s.finished()); CHECK(s.total() == 190); CHECK((s.marks(9) == std::vector<std::string>{"9", "/", "9"})); }
    // classic example game: 133
    { Sheet s = play({1, 4, 4, 5, 6, 4, 5, 5, 10, 0, 1, 7, 3, 6, 4, 10, 2, 8, 6});
      CHECK(s.finished()); CHECK(s.total() == 133);
      auto c = s.cumulative(); CHECK(c[0] == 5); CHECK(c[1] == 14); CHECK(c[2] == 29); CHECK(c[3] == 49); CHECK(c[4] == 60);
      CHECK(c[5] == 61); CHECK(c[6] == 77); CHECK(c[7] == 97); CHECK(c[8] == 117); CHECK(c[9] == 133); }
    // pending bonus shows -1
    { Sheet s = play({10, 3}); auto c = s.cumulative(); CHECK(c[0] == -1); CHECK(!s.finished()); }
    // impossible counts rejected
    { Sheet s; CHECK(!s.roll(11, 10)); CHECK(s.roll(7, 10)); CHECK(!s.roll(4, 3)); }
    // 0 then 10 is a spare
    { Sheet s = play({0, 10, 5, 0}); CHECK(s.total() == 20); CHECK((s.marks(0) == std::vector<std::string>{"-", "/"})); }
    // 10th frame open: only 2 balls
    { std::vector<int> b(18, 0); b.push_back(3); b.push_back(4); Sheet s = play(b); CHECK(s.finished()); CHECK(s.total() == 7); }

    // game flow: 2 players, turn order, standing pins kept between balls, intro only on a new turn
    {
        Game g({"فهد", "ريم"});
        CHECK(g.phase == Phase::Intro && g.cur == 0);
        g.ready(); g.thrown();
        uint16_t after = ALL_PINS & ~0x7;            // pins 1,2,3 down
        CHECK(g.settled(after) == Outcome::Open);
        CHECK(g.standing == after && g.phase == Phase::Sweep);
        g.sweepDone(); CHECK(g.phase == Phase::Aim && g.cur == 0);   // same player, no intro
        g.thrown();
        CHECK(g.settled(0) == Outcome::Spare);
        CHECK(g.standing == ALL_PINS);
        g.sweepDone(); CHECK(g.phase == Phase::Intro && g.cur == 1);  // next player walks up
        g.ready(); g.thrown();
        CHECK(g.settled(0) == Outcome::Strike);
        g.sweepDone(); CHECK(g.cur == 0 && g.phase == Phase::Intro);
        // split: 7-10
        g.ready(); g.thrown();
        CHECK(g.settled((1 << 6) | (1 << 9)) == Outcome::Split);
        // a pin that was down cannot come back up
        g.sweepDone(); g.thrown();
        g.settled(ALL_PINS);
        CHECK(g.players[0].sheet.rolls.back() == 0);
    }
    // a whole 2-player game of strikes ends
    {
        Game g({"a", "b"});
        int balls = 0;
        while (g.phase != Phase::GameOver && balls < 100) { g.ready(); g.thrown(); g.settled(0); g.sweepDone(); balls++; }
        CHECK(balls == 24); CHECK(g.players[0].sheet.total() == 300 && g.players[1].sheet.total() == 300);
    }
    printf(fails ? "%d FAILED\n" : "all passed\n", fails);
    return fails ? 1 : 0;
}
