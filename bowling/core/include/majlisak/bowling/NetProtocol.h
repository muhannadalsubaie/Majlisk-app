#pragma once
#include "Types.h"
#include <cstdint>

namespace majlisak::bowling {

// ---------------------------------------------------------------------------
// Online determinism contract (same throw, same result, iPhone + Android):
//
// 1. Inputs are QUANTIZED before simulation: throw parameters and tilt
//    samples are snapped to fixed grids, so tiny float differences between
//    devices can never enter the simulation.
// 2. Physics runs on a FIXED timestep (config::kPhysicsStepSeconds,
//    1/120 s) accumulated from frame time, independent of 60/120 fps
//    rendering. Jolt is built with CROSS_PLATFORM_DETERMINISTIC (see
//    CMakeLists.txt option MAJLISAK_JOLT_DETERMINISTIC).
// 3. The SERVER is authoritative: clients send ThrowCommand messages, the
//    server re-simulates (or validates) and broadcasts ThrowAccepted with
//    the quantized params plus periodic BallSnapshot corrections and the
//    final ThrowResult. Clients simulate the same quantized throw locally
//    for instant visuals and apply snapshots to correct any drift.
// 4. Every message carries a sequence number and a checksum so stale or
//    corrupted packets are dropped, never applied.
//
// No networking stack lives here: the app already has servers and voice
// chat. These structs are the wire contract to serialize (any format).
// ---------------------------------------------------------------------------

// Quantized throw: integers only, identical on every platform.
struct QuantizedThrow {
    std::int32_t aimOffsetMm = 0;      // millimetres, -420..420
    std::int32_t launchAngleMdeg = 0;  // milli-degrees, -4000..4000
    std::int32_t powerPermille = 650;  // 0..1000
    std::int32_t spinPermille = 0;     // -1000..1000
    bool operator==(const QuantizedThrow& o) const {
        return aimOffsetMm == o.aimOffsetMm &&
               launchAngleMdeg == o.launchAngleMdeg &&
               powerPermille == o.powerPermille &&
               spinPermille == o.spinPermille;
    }
};

QuantizedThrow quantizeThrow(const ThrowParams& params);
ThrowParams dequantizeThrow(const QuantizedThrow& q);
bool isLegalThrow(const QuantizedThrow& q);

// Tilt samples quantized to milli-radians with a simulation tick stamp.
struct QuantizedTilt {
    std::uint32_t tick = 0;        // physics tick the sample applies to
    std::int32_t rollMrad = 0;
    std::int32_t pitchMrad = 0;
};
QuantizedTilt quantizeTilt(std::uint32_t tick, float rollRad, float pitchRad);
float dequantizeMilliRad(std::int32_t mrad);

enum class NetMessageType : int {
    ThrowCommand = 0,    // client -> server: I want to throw this
    ThrowAccepted,       // server -> all: authoritative quantized throw
    TiltCommand,         // client -> server: steering sample stream
    BallSnapshot,        // server -> all: correction snapshot
    ThrowResult,         // server -> all: official pins/result
    PlayerDisconnected,  // server -> all
    PlayerReconnected,   // server -> all
    BotTookOver          // server -> all: grace expired
};

struct ThrowCommandMsg {
    std::uint32_t sequence = 0;
    int player = -1;
    int frame = 1;
    QuantizedThrow throwParams;
    std::uint32_t checksum = 0;
};

struct BallSnapshotMsg {
    std::uint32_t sequence = 0;
    std::uint32_t tick = 0;
    int player = -1;
    // Ball position/velocity in millimetres and mm/s (integers on the wire).
    std::int32_t posMm[3] = {0, 0, 0};
    std::int32_t velMmPerSec[3] = {0, 0, 0};
    PinMask standing = kFullRackMask;
    std::uint32_t checksum = 0;
};

struct ThrowResultMsg {
    std::uint32_t sequence = 0;
    int player = -1;
    int frame = 1;
    int pinsHit = 0;
    PinMask standingAfter = kFullRackMask;
    bool strike = false;
    bool spare = false;
    bool gutter = false;
    std::uint32_t checksum = 0;
};

// FNV-1a checksums over the canonical integer fields.
std::uint32_t checksum(const ThrowCommandMsg& msg);
std::uint32_t checksum(const BallSnapshotMsg& msg);
std::uint32_t checksum(const ThrowResultMsg& msg);
bool verifyChecksum(const ThrowCommandMsg& msg);
bool verifyChecksum(const BallSnapshotMsg& msg);
bool verifyChecksum(const ThrowResultMsg& msg);

BallSnapshotMsg makeSnapshot(std::uint32_t sequence, std::uint32_t tick,
                             int player, const Vec3& pos, const Vec3& vel,
                             PinMask standing);

// Server-side validation decision for a client throw command.
enum class ThrowValidation : int {
    Accept = 0,
    RejectIllegalParams,
    RejectWrongPlayer,
    RejectStaleSequence,
    RejectBadChecksum
};
ThrowValidation validateThrowCommand(const ThrowCommandMsg& msg,
                                     int expectedPlayer,
                                     std::uint32_t lastSequence);

// Fixed-timestep accumulator: feed frame dt, get whole physics steps.
// Rendering may run at 60 or 120 fps; physics always steps at 1/120 s.
class FixedStepAccumulator {
public:
    explicit FixedStepAccumulator(float stepSeconds);
    // Returns how many fixed steps to run now (capped to avoid spirals).
    int advance(float frameDtSeconds, int maxSteps = 12);
    float remainderSeconds() const { return remainder_; }
    std::uint64_t totalTicks() const { return ticks_; }
    void reset() { remainder_ = 0.0f; ticks_ = 0; }

private:
    float step_;
    float remainder_ = 0.0f;
    std::uint64_t ticks_ = 0;
};

}  // namespace majlisak::bowling
