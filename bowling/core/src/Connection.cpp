#include "majlisak/bowling/Connection.h"
#include <algorithm>

namespace majlisak::bowling {

ConnectionManager::ConnectionManager(int playerCount)
    : seats_(static_cast<std::size_t>(std::max(playerCount, 0))) {}

void ConnectionManager::setBotSeat(int player, bool isBot) {
    if (player < 0 || player >= static_cast<int>(seats_.size())) return;
    seats_[player].state = isBot ? SeatState::BotControlled
                                 : SeatState::HumanConnected;
    seats_[player].graceElapsed = 0.0f;
}

bool ConnectionManager::isBotSeat(int player) const {
    return botControls(player);
}

SeatState ConnectionManager::seatState(int player) const {
    if (player < 0 || player >= static_cast<int>(seats_.size()))
        return SeatState::BotControlled;
    return seats_[player].state;
}

bool ConnectionManager::botControls(int player) const {
    if (player < 0 || player >= static_cast<int>(seats_.size())) return false;
    return seats_[player].state == SeatState::BotControlled;
}

float ConnectionManager::graceRemainingSeconds(int player) const {
    if (seatState(player) != SeatState::HumanGracePeriod) return 0.0f;
    return std::max(0.0f, kDisconnectGraceSeconds -
                              seats_[player].graceElapsed);
}

void ConnectionManager::onDisconnected(int player) {
    if (player < 0 || player >= static_cast<int>(seats_.size())) return;
    Seat& seat = seats_[player];
    if (seat.state != SeatState::HumanConnected) return;  // bots never drop
    seat.state = SeatState::HumanGracePeriod;
    seat.graceElapsed = 0.0f;
    events_.push_back({ConnectionEventType::PlayerDisconnected, player});
}

void ConnectionManager::onReconnected(int player) {
    if (player < 0 || player >= static_cast<int>(seats_.size())) return;
    Seat& seat = seats_[player];
    if (seat.state != SeatState::HumanGracePeriod) return;
    seat.state = SeatState::HumanConnected;
    seat.graceElapsed = 0.0f;
    events_.push_back({ConnectionEventType::PlayerReconnected, player});
}

void ConnectionManager::tick(float dtSeconds) {
    if (dtSeconds <= 0.0f) return;
    for (int i = 0; i < static_cast<int>(seats_.size()); ++i) {
        Seat& seat = seats_[i];
        if (seat.state != SeatState::HumanGracePeriod) continue;
        seat.graceElapsed += dtSeconds;
        if (seat.graceElapsed >= kDisconnectGraceSeconds) {
            seat.state = SeatState::BotControlled;
            seat.graceElapsed = 0.0f;
            events_.push_back({ConnectionEventType::BotTookOver, i});
        }
    }
}

bool ConnectionManager::pollEvent(ConnectionEvent& out) {
    if (cursor_ >= events_.size()) return false;
    out = events_[cursor_++];
    if (cursor_ == events_.size()) { events_.clear(); cursor_ = 0; }
    return true;
}

}  // namespace majlisak::bowling
