#include "majlisak/bowling/Scoring.h"
#include <algorithm>

namespace majlisak::bowling {
namespace {

// Splits rolls into frames. Returns roll index where the 10th frame starts,
// or -1 if frames 1-9 are not finished yet.
int tenthFrameStart(const std::vector<int>& rolls) {
    std::size_t i = 0;
    for (int frame = 0; frame < 9; ++frame) {
        if (i >= rolls.size()) return -1;
        if (rolls[i] == 10) { i += 1; continue; }        // strike
        if (i + 1 >= rolls.size()) return -1;
        i += 2;
    }
    return static_cast<int>(i);
}

}  // namespace

bool ScoreCard::isComplete() const {
    int start = tenthFrameStart(rolls_);
    if (start < 0) return false;
    std::size_t n = rolls_.size() - static_cast<std::size_t>(start);
    if (n < 2) return false;
    int first = rolls_[start], second = rolls_[start + 1];
    bool earnsThird = (first == 10) || (first + second == 10);
    return earnsThird ? (n >= 3) : (n >= 2);
}

int ScoreCard::currentFrame() const {
    std::size_t i = 0;
    for (int frame = 1; frame <= 9; ++frame) {
        if (i >= rolls_.size()) return frame;
        if (rolls_[i] == 10) { i += 1; continue; }
        if (i + 1 >= rolls_.size()) return frame;
        i += 2;
    }
    return 10;
}

int ScoreCard::maxPinsForNextRoll() const {
    if (isComplete()) return 0;
    int start = tenthFrameStart(rolls_);
    if (start < 0) {
        // Frames 1-9: first ball 10 standing, second ball the remainder.
        std::size_t i = 0;
        for (int frame = 0; frame < 9; ++frame) {
            if (i >= rolls_.size()) return 10;
            if (rolls_[i] == 10) { i += 1; continue; }
            if (i + 1 >= rolls_.size()) return 10 - rolls_[i];
            i += 2;
        }
        return 10;
    }
    std::size_t n = rolls_.size() - static_cast<std::size_t>(start);
    if (n == 0) return 10;
    int first = rolls_[start];
    if (n == 1) return first == 10 ? 10 : 10 - first;
    // Third ball of the 10th.
    int second = rolls_[start + 1];
    if (first == 10 && second != 10) return 10 - second;
    return 10;  // spare fill ball, or after two strikes
}

bool ScoreCard::needsFreshRack() const {
    if (rolls_.empty()) return true;
    int start = tenthFrameStart(rolls_);
    if (start < 0) {
        // Fresh rack at the start of any of frames 1-9.
        std::size_t i = 0;
        for (int frame = 0; frame < 9; ++frame) {
            if (i == rolls_.size()) return true;
            if (rolls_[i] == 10) { i += 1; continue; }
            if (i + 1 == rolls_.size()) return false;  // second ball, same rack
            i += 2;
        }
        return true;
    }
    std::size_t n = rolls_.size() - static_cast<std::size_t>(start);
    if (n == 0) return true;
    int first = rolls_[start];
    if (n == 1) return first == 10;                    // strike -> new rack
    if (n == 2) {
        int second = rolls_[start + 1];
        if (first == 10) return second == 10;          // strike again -> new rack
        return first + second == 10;                   // spare -> fill ball, new rack
    }
    return false;
}

bool ScoreCard::addRoll(int pins) {
    if (pins < 0 || pins > maxPinsForNextRoll()) return false;
    rolls_.push_back(pins);
    return true;
}

std::vector<std::optional<int>> ScoreCard::frameScores() const {
    std::vector<std::optional<int>> out;
    int total = 0;
    std::size_t i = 0;
    auto rollAt = [&](std::size_t idx) -> std::optional<int> {
        if (idx < rolls_.size()) return rolls_[idx];
        return std::nullopt;
    };
    for (int frame = 0; frame < 9; ++frame) {
        auto first = rollAt(i);
        if (!first) { out.push_back(std::nullopt); continue; }
        if (*first == 10) {  // strike: 10 + next two rolls
            auto b1 = rollAt(i + 1), b2 = rollAt(i + 2);
            if (!b1 || !b2) { out.push_back(std::nullopt); }
            else { total += 10 + *b1 + *b2; out.push_back(total); }
            i += 1;
        } else {
            auto second = rollAt(i + 1);
            if (!second) { out.push_back(std::nullopt); i += 1; continue; }
            if (*first + *second == 10) {  // spare: 10 + next roll
                auto bonus = rollAt(i + 2);
                if (!bonus) { out.push_back(std::nullopt); }
                else { total += 10 + *bonus; out.push_back(total); }
            } else {
                total += *first + *second;
                out.push_back(total);
            }
            i += 2;
        }
    }
    // 10th frame: plain sum of its rolls once complete.
    if (isComplete()) {
        int sum = 0;
        for (std::size_t k = i; k < rolls_.size(); ++k) sum += rolls_[k];
        out.push_back(total + sum);
    } else {
        out.push_back(std::nullopt);
    }
    return out;
}

std::optional<int> ScoreCard::totalScore() const {
    if (!isComplete()) return std::nullopt;
    return frameScores().back();
}

int ScoreCard::runningTotal() const {
    int best = 0;
    for (auto s : frameScores()) if (s) best = *s;
    return best;
}

}  // namespace majlisak::bowling
