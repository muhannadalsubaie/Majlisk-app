#pragma once
#include "Types.h"
#include <cstdint>

namespace majlisak::bowling {

// Bot players fill any seat: 2-4 players in any mix of real players and
// bots, including one real player against bots. A bot only produces the
// same ThrowParams a human swipe would, so physics, replay, camera and
// multiplayer sync treat bot throws exactly like human throws.
//
// Determinism: the bot RNG is a seeded xorshift32. The server seeds it
// (match seed + player index + throw number) so every client that
// simulates a bot turn derives the identical throw.
enum class BotSkill : int { Beginner = 0, Casual = 1, Skilled = 2, Pro = 3 };

class BotPlayer {
public:
    explicit BotPlayer(BotSkill skill = BotSkill::Casual,
                       std::uint32_t seed = 0x9E3779B9u)
        : skill_(skill), rngState_(seed ? seed : 0x9E3779B9u) {}

    BotSkill skill() const { return skill_; }
    void setSkill(BotSkill skill) { skill_ = skill; }
    void reseed(std::uint32_t seed) { rngState_ = seed ? seed : 0x9E3779B9u; }
    std::uint32_t rngState() const { return rngState_; }

    // Plan one throw at the standing pins. Fresh rack: aim for the pocket
    // (between pins 1 and 3) with hook. Partial rack (spare): aim at the
    // centroid of the standing pins, straighter and a touch slower.
    // frame/rollInFrame only feed the deterministic seed mixing.
    ThrowParams planThrow(PinMask standing, int frame = 1, int rollInFrame = 0);

    // Seconds a bot "thinks" before throwing, so turns feel human-paced.
    float thinkSeconds() const;

private:
    float nextUnit();          // deterministic [0,1)
    float nextSigned();        // deterministic [-1,1)
    float errorScale() const;  // aim error by skill

    BotSkill skill_;
    std::uint32_t rngState_;
    int throwsPlanned_ = 0;
};

}  // namespace majlisak::bowling
