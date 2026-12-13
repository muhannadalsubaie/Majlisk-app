#pragma once
#include <optional>
#include <vector>

namespace majlisak::bowling {

// Full tenpin scoring for one player, including strike/spare bonuses and the
// three-ball 10th frame. Rolls are validated against the rack state, so an
// illegal roll (e.g. 7 then 5 in one frame) is rejected.
class ScoreCard {
public:
    // Records a roll. Returns false if the roll is impossible right now
    // (game complete, or more pins than are standing).
    bool addRoll(int pins);

    const std::vector<int>& rolls() const { return rolls_; }
    bool isComplete() const;
    int currentFrame() const;              // 1..10, frame of the next roll
    int maxPinsForNextRoll() const;        // pins standing for the next roll
    bool needsFreshRack() const;           // next roll starts from a full rack

    // Cumulative score after each frame; nullopt while bonuses are unknown.
    std::vector<std::optional<int>> frameScores() const;
    std::optional<int> totalScore() const; // set once the game is complete
    int runningTotal() const;              // best-known total so far

private:
    std::vector<int> rolls_;
};

}  // namespace majlisak::bowling
