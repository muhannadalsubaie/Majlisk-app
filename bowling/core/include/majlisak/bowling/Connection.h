#pragma once
#include <cstdint>
#include <vector>

namespace majlisak::bowling {

// Disconnect handling, mirroring the app rule: when a real player drops,
// the game waits a 3-minute grace period for them to reconnect; if they do
// not return, a bot takes over their seat for the rest of the match.
// Reconnecting inside the grace period resumes the seat as a human.
// The app/server reports connect/disconnect; this class owns the timing
// and emits events the game turns into announcements + bot activation.
inline constexpr float kDisconnectGraceSeconds = 180.0f;  // 3 minutes

enum class SeatState : int {
    HumanConnected = 0,
    HumanGracePeriod,   // disconnected, waiting up to 3 minutes
    BotControlled       // bot seat from the start, or after grace expired
};

enum class ConnectionEventType : int {
    PlayerDisconnected = 0,  // grace period started
    PlayerReconnected,       // back inside the grace period
    BotTookOver              // grace expired, bot now plays the seat
};

struct ConnectionEvent {
    ConnectionEventType type;
    int player = -1;
};

class ConnectionManager {
public:
    explicit ConnectionManager(int playerCount);

    // Mark a seat as a bot from match start (never disconnects).
    void setBotSeat(int player, bool isBot);
    bool isBotSeat(int player) const;
    SeatState seatState(int player) const;
    // True when a bot should throw for this seat right now.
    bool botControls(int player) const;
    // Seconds left in the grace period (0 when not in grace).
    float graceRemainingSeconds(int player) const;

    void onDisconnected(int player);
    void onReconnected(int player);
    // Advance timers; call from Game::update with frame dt.
    void tick(float dtSeconds);

    bool pollEvent(ConnectionEvent& out);

private:
    struct Seat {
        SeatState state = SeatState::HumanConnected;
        float graceElapsed = 0.0f;
    };
    std::vector<Seat> seats_;
    std::vector<ConnectionEvent> events_;
    std::size_t cursor_ = 0;
};

}  // namespace majlisak::bowling
