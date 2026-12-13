#pragma once
#include <cstdint>
#include <string>

namespace majlisak::bowling {

struct Vec3 {
    float x = 0.0f, y = 0.0f, z = 0.0f;
};

// Bit i (0-based) set = pin (i+1) is standing. Pin numbering is the standard
// triangle:        7 8 9 10
//                    4 5 6
//                     2 3
//                      1
using PinMask = std::uint16_t;
inline constexpr PinMask kFullRackMask = 0x03FFu;

inline int countPins(PinMask mask) {
    int n = 0;
    while (mask) { n += mask & 1u; mask >>= 1; }
    return n;
}

// World position of a pin (1..10) on the centre lane, base centre, y = 0.
Vec3 pinPosition(int pinNumber);

struct ThrowParams {
    float aimOffsetM    = 0.0f;  // lateral release offset, -kMaxAimOffsetM..+
    float launchAngleDeg= 0.0f;  // + = toward +X (right for a right-hander view)
    float power         = 0.65f; // 0..1 -> kMinBallSpeedMps..kMaxBallSpeedMps
    float spin          = 0.0f;  // -1..1, + hooks toward -X late (right-hand hook)
};

enum class BallSkin : int {
    BlackGold = 0, Blue = 1, Red = 2, Purple = 3
};

enum class GameState : int {
    SeatedPov = 0,  // first-person: seated facing table + Majlisak logo
    CameraMoveToLane,  // LOCAL turn only: camera rises and moves to the lane
    Aiming,          // waiting for swipe / throw input (or watching another)
    Rolling,         // ball is live in physics; camera follows the ball
    PinSettle,       // ball done, waiting for pins to stop moving
    Scoring,         // transient: record roll, decide what happens next
    Replay,          // slow-motion replay of the throw just made (skippable)
    GameOver
};

// Multiplayer is 2-4 players taking turns in rotation. Practice is the
// single-player mode kept from v1 (1 player, same logic, no rotation).
enum class GameMode : int { Practice = 0, Multiplayer = 1 };

// State of one pin for rendering/replay. tiltDeg 0 = upright, ~85 = fallen.
struct PinState {
    Vec3 position;
    float tiltDeg = 0.0f;
    float fallDirectionDeg = 0.0f;  // yaw of the fall, 0 = toward -Z (pins)
    bool standing = true;
    // Full body rotation quaternion (x, y, z, w) from rigid-body physics;
    // identity when the backend only reports tilt (SimplePhysics).
    float rotation[4] = {0.0f, 0.0f, 0.0f, 1.0f};
};

enum class EventType : int {
    TurnStarted = 0,     // value = frame number (1..10)
    AimingReady,
    BallReleased,
    BallInGutter,
    PinsHit,             // value = pins knocked down this roll
    Strike,
    Spare,
    FrameComplete,       // value = frame number
    GameComplete,        // value = winning player index
    // ---- Multiplayer sync / spectator events (see README sync model) ----
    ThrowSync,           // authoritative throw: player + throwParams payload
    BallStateSync,       // live ball snapshot: sequence + ball pos/vel
    ReplayStarted,       // value = replay speed x100 (35 = 0.35x)
    ReplayEnded,         // value = 1 if skipped by input, else 0
    CameraModeChanged,   // value = CameraMode as int
    Haptic,              // value = HapticPattern (bridge -> vibration)
    Announce,            // screen-reader announcement, see Event::message
    Sound,               // value = SoundId, bridge/engine plays it
    PlayerDisconnected,  // 3-minute grace period started
    PlayerReconnected,   // returned inside the grace period
    BotTookOver          // grace expired; a bot now plays the seat
};

// Maps 1:1 to files in the audio/ folder (see audio/manifest.json).
enum class SoundId : int {
    BallRoll = 0, PinCrash = 1, StrikeCheer = 2, Gutter = 3, UiTap = 4,
    PinCrashLight = 5, PinCrashHeavy = 6, SpareStinger = 7,
    ReadyCue = 8, CentreCue = 9, TurnCue = 10, AmbienceLoop = 11,
    MusicLoop = 12, BallRelease = 13, PinSettle = 14
};

struct Event {
    EventType type;
    int player = -1;
    int value = 0;
    std::string message;  // announcement text (ar/en/fr) for Announce events
    // Sync payloads (ThrowSync / BallStateSync); unused otherwise.
    ThrowParams throwParams;
    Vec3 ballPosition;
    Vec3 ballVelocity;
    std::uint32_t sequence = 0;
};

}  // namespace majlisak::bowling
