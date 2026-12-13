#pragma once
#include "Types.h"
#include <string>

namespace majlisak::bowling {

// ---- Haptics -------------------------------------------------------------
// Patterns are decided in the core; bridges render them (CoreHaptics /
// UIImpactFeedbackGenerator on iOS, Vibrator/VibrationEffect on Android).
enum class HapticPattern : int {
    None = 0,
    TurnStart,          // gentle double tap: "your turn"
    ThrowRelease,       // short firm pulse as the ball leaves the hand
    GutterWarning,      // warning buzz when the ball nears the gutter
    PinImpactLight,     // 1-3 pins
    PinImpactMedium,    // 4-7 pins
    PinImpactHeavy,     // 8-9 pins
    StrikeCelebration   // long celebratory pattern
};

struct HapticCommand {
    HapticPattern pattern = HapticPattern::None;
    int intensity = 0;    // 0..100
    int durationMs = 0;
};

HapticCommand hapticForPinImpact(int pinsHit);
HapticCommand hapticForPattern(HapticPattern pattern);

// ---- Screen-reader announcements (ar/en/fr via Localization.h) ----------
// Every meaningful game event produces one of these; the bridge posts it via
// UIAccessibility (iOS) or announceForAccessibility (Android).

// Summary of where the standing pins are (left/centre/right counts), so a
// blind player can plan the spare. Arabic wrappers; see Localization.h.
std::string describeStandingPins(PinMask standing);

std::string announceTurnStart(const std::string& playerName, int frame);
std::string announceAiming(const std::string& playerName, int frame,
                           PinMask standing);
std::string announceThrowResult(int pinsHit, PinMask standingAfter,
                                bool gutter);
std::string announceScore(const std::string& playerName, int frame,
                          int runningTotal);
std::string announceGameEnd(const std::string& winnerName, int winnerScore);
// Spectator turn + replay announcements (everyone hears them).
std::string announceSpectatorTurn(const std::string& playerName, int frame);
std::string announceReplayStart(const std::string& playerName);
std::string announceReplayEnd(bool skipped);

}  // namespace majlisak::bowling
