#pragma once
#include "Types.h"
#include <string>

namespace majlisak::bowling {

// The app ships in three languages. Every screen-reader announcement and
// every player-facing game string exists in all three; the bridge tells the
// core which language the app is currently using.
enum class Language : int { Arabic = 0, English = 1, French = 2 };

// Returns false for an unknown code; accepts "ar", "en", "fr" (any case,
// optional region suffix such as "ar-SA" / "en_US" / "fr-FR").
bool languageFromCode(const std::string& code, Language& out);
const char* languageCode(Language language);  // "ar" / "en" / "fr"

// UI / announcement string keys. Values may contain {name}, {frame},
// {pins}, {score}, {theme}, {ball} placeholders.
enum class StringId : int {
    TurnStart = 0,
    SpectatorTurn,
    AimingHint,
    ReadyToThrow,
    TapAgain,
    SecondTapTimeout,
    ArmedTimeout,
    SwipeTooShort,
    DoubleTapFirst,
    Thrown,
    Gutter,
    GutterWarningRight,
    GutterWarningLeft,
    Strike,
    NoPinsHit,
    PinsHit,
    ScoreAfterFrame,
    ReplayStart,
    ReplaySkipped,
    ReplayEnded,
    GameEnd,
    ThemeChanged,
    BallChanged,
    AimPosition,
    BotTookOver,
    PlayerDisconnected,
    PlayerReconnected,
    Count
};

const char* tr(Language language, StringId id);
// Replaces {key} placeholders from parallel key/value lists.
std::string formatString(const char* pattern,
                         const std::string& name = {},
                         int frame = -1, int pins = -1, int score = -1,
                         const std::string& extra = {});

// Localized announcement builders (Arabic versions are the originals).
std::string describeStandingPins(Language language, PinMask standing);
std::string announceTurnStart(Language language, const std::string& name, int frame);
std::string announceSpectatorTurn(Language language, const std::string& name, int frame);
std::string announceAiming(Language language, const std::string& name, int frame,
                           PinMask standing);
std::string announceThrowResult(Language language, int pinsHit,
                                PinMask standingAfter, bool gutter);
std::string announceScore(Language language, const std::string& name, int frame,
                          int runningTotal);
std::string announceReplayStart(Language language, const std::string& name);
std::string announceReplayEnd(Language language, bool skipped);
std::string announceGameEnd(Language language, const std::string& winner, int score);

}  // namespace majlisak::bowling
