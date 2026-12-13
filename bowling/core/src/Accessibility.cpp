#include "majlisak/bowling/Accessibility.h"
#include "majlisak/bowling/Config.h"
#include "majlisak/bowling/Localization.h"

namespace majlisak::bowling {

HapticCommand hapticForPattern(HapticPattern pattern) {
    switch (pattern) {
        case HapticPattern::TurnStart:         return {pattern, 40, 120};
        case HapticPattern::ThrowRelease:      return {pattern, 65, 80};
        case HapticPattern::GutterWarning:     return {pattern, 80, 200};
        case HapticPattern::PinImpactLight:    return {pattern, 45, 120};
        case HapticPattern::PinImpactMedium:   return {pattern, 70, 200};
        case HapticPattern::PinImpactHeavy:    return {pattern, 90, 320};
        case HapticPattern::StrikeCelebration: return {pattern, 100, 700};
        default:                               return {HapticPattern::None, 0, 0};
    }
}

HapticCommand hapticForPinImpact(int pinsHit) {
    if (pinsHit >= 10) return hapticForPattern(HapticPattern::StrikeCelebration);
    if (pinsHit >= 8)  return hapticForPattern(HapticPattern::PinImpactHeavy);
    if (pinsHit >= 4)  return hapticForPattern(HapticPattern::PinImpactMedium);
    if (pinsHit >= 1)  return hapticForPattern(HapticPattern::PinImpactLight);
    return hapticForPattern(HapticPattern::None);
}

// Arabic wrappers kept for compatibility; the trilingual builders live in
// Localization.cpp and Game uses the app's selected language.
std::string describeStandingPins(PinMask standing) {
    return describeStandingPins(Language::Arabic, standing);
}
std::string announceTurnStart(const std::string& name, int frame) {
    return announceTurnStart(Language::Arabic, name, frame);
}
std::string announceAiming(const std::string& name, int frame, PinMask standing) {
    return announceAiming(Language::Arabic, name, frame, standing);
}
std::string announceThrowResult(int pinsHit, PinMask standingAfter, bool gutter) {
    return announceThrowResult(Language::Arabic, pinsHit, standingAfter, gutter);
}
std::string announceScore(const std::string& name, int frame, int runningTotal) {
    return announceScore(Language::Arabic, name, frame, runningTotal);
}
std::string announceSpectatorTurn(const std::string& name, int frame) {
    return announceSpectatorTurn(Language::Arabic, name, frame);
}
std::string announceReplayStart(const std::string& name) {
    return announceReplayStart(Language::Arabic, name);
}
std::string announceReplayEnd(bool skipped) {
    return announceReplayEnd(Language::Arabic, skipped);
}
std::string announceGameEnd(const std::string& winner, int score) {
    return announceGameEnd(Language::Arabic, winner, score);
}

}  // namespace majlisak::bowling
