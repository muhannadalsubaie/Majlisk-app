#pragma once
#include "Accessibility.h"
#include "Config.h"
#include "AccessibleThrow.h"
#include "CameraDirector.h"
#include "CameraPath.h"
#include "MotionInput.h"
#include "Physics.h"
#include "Renderer.h"
#include "Replay.h"
#include "Scoring.h"
#include "SpatialAudio.h"
#include "Theme.h"
#include "Input.h"
#include "Bot.h"
#include "Connection.h"
#include "DisplayProfile.h"
#include "Economy.h"
#include "Localization.h"
#include "NetProtocol.h"
#include <memory>
#include <string>
#include <vector>

namespace majlisak::bowling {

struct GameOptions {
    GameMode mode = GameMode::Multiplayer;  // 2-4 players, rotating turns
    int localPlayerIndex = 0;               // whose seat POV / input is ours
    bool spectator = false;                 // online watcher: no seat, every throw arrives from the room
    bool replayEnabled = true;              // slow-mo replay, strong throws
    float replaySpeed = 0.35f;              // 0.35x slow motion (configurable)
    // Strong-throw threshold: replay triggers on strike, spare, or a throw
    // knocking down at least this many pins. Weaker throws move straight on.
    int replayMinPins = 8;
    Language language = Language::Arabic;  // app language: ar / en / fr
    AudioLevels audioLevels;               // from the app's own settings
    std::uint32_t matchSeed = 0x4D414A4Cu;  // server seed for bot throws
    // Pass-and-play on one device: every human seat is "local" on its own
    // turn (seat-to-lane intro, input, haptics); bots stay spectated.
    bool passAndPlay = false;
    // Online (one seat per device): other seats are remote humans whose
    // throws arrive over the network as quantized params plus the per-tick
    // steering stream; the thrower's result is authoritative.
    bool online = false;
};

// The bowling game: state machine + rules + accessibility, independent of
// rendering/physics backends.
//
// Multiplayer: 2-4 players, turns rotate gradually player 1 -> 2 -> 3 -> 4
// -> next frame. Practice mode keeps the v1 single-player game.
//
// Turn flow:
//   LOCAL turn:  SeatedPov -> CameraMoveToLane (first-person, coffee table
//                + Majlisak logo -> rise -> lane, ball centred, no hand)
//                -> Aiming -> Rolling -> PinSettle -> Replay -> next
//   OTHER turn:  Aiming with spectator lane camera (elevated above the
//                lane, NO seat move) -> Rolling (ball-follow cam, everyone
//                watches the full throw live) -> PinSettle -> Replay -> next
//   Replay:      slow-motion playback of the recorded throw, following
//                camera, skippable by any input.
//
// Events (haptics, announcements, sounds, multiplayer sync) are queued for
// the bridge/engine to drain each frame via pollEvent().
class Game {
public:
    // Throws std::invalid_argument if the player count breaks the mode:
    // Multiplayer requires 2-4 players; Practice requires 1-4.
    explicit Game(std::vector<std::string> playerNames,
                  std::unique_ptr<IPhysics> physics = nullptr,
                  GameOptions options = {});

    void setRenderer(IRenderer* renderer) { renderer_ = renderer; }
    GameMode mode() const { return options_.mode; }
    int localPlayer() const { return options_.spectator ? -1 : options_.localPlayerIndex; }
    bool isSpectator() const { return options_.spectator; }
    bool isLocalTurn() const { return !options_.spectator && currentPlayer_ == options_.localPlayerIndex; }
    // Online with bots: exactly one connected phone (the room picks it) plans
    // and throws for every bot seat; everyone else replays that throw.
    void setBotDriver(bool on) { botDriver_ = on; }
    bool botDriver() const { return botDriver_; }
    // Pins left standing by the last finished throw (the rack may already be reset).
    PinMask lastResultStanding() const { return lastResult_; }
    // This device throws now (its own turn, or a bot it drives).
    bool drivesTurn() const {
        return players_[currentPlayer_].isBot ? (!options_.online || botDriver_) : isLocalTurn();
    }

    // Theme (whole hall) and ball (colour/pattern) are INDEPENDENT
    // selections, and the ball is PER PLAYER: changing one never changes
    // the other, and each player keeps their own ball across turns.
    bool setTheme(const std::string& themeId);
    const Theme& theme() const { return *theme_; }
    bool setBallSkin(const std::string& ballId);  // local player's ball
    bool setPlayerBallSkin(int player, const std::string& ballId);
    const BallSkinDef& ballSkin() const { return ballSkin(options_.localPlayerIndex); }
    const BallSkinDef& ballSkin(int player) const {
        return *players_.at(player).ballSkin;
    }
    SelectionState selections() const { return {theme_->id, ballSkin().id}; }
    void restoreSelections(const SelectionState& state);
    void setAudioCueMode(AudioCueMode mode) { audioMode_ = mode; }
    MotionSteering& motionSteering() { return steering_; }

    // Language (ar/en/fr) + app audio levels. Sensitivity/haptics automatic.
    void setLanguage(Language language);
    Language language() const { return options_.language; }
    void setAudioLevels(const AudioLevels& levels) { options_.audioLevels = levels; }
    AudioLevels audioLevels() const { return options_.audioLevels; }

    // Bots: any seat can be a bot (2-4 players, any real/bot mix, even
    // 1 real + bots). Bot turns throw automatically after a think pause.
    void setPlayerBot(int player, BotSkill skill);
    void setPlayerHuman(int player);
    bool isBotPlayer(int player) const;
    // Disconnect rule: 3-minute grace, then a bot takes the seat.
    void onPlayerDisconnected(int player);
    void onPlayerReconnected(int player);
    SeatState seatState(int player) const { return connection_.seatState(player); }
    float disconnectGraceRemaining(int player) const {
        return connection_.graceRemainingSeconds(player);
    }

    // Aim: move the ball left/right on the start line before throwing.
    bool setAimOffset(float aimOffsetM);
    bool adjustAimOffset(float deltaM);
    float aimOffset() const { return aimOffsetM_; }

    // Adaptive fixed layout + quality (portrait everywhere, anchored UI).
    DisplayProfile setDisplay(const DisplayInput& input);
    const DisplayProfile& displayProfile() const { return displayProfile_; }

    // Economy: 2 balls + 2 themes free, rest coin-unlocked via app store.
    void setUnlockStore(IUnlockStore* store) { unlockStore_ = store; }
    bool canUseBall(const std::string& ballId) const;
    bool canUseTheme(const std::string& themeId) const;

    // Server snapshot correction (authoritative ball/pin state).
    bool applySnapshot(const BallSnapshotMsg& snapshot);

    // Replay settings (slow motion after every throw, skippable).
    void setReplayEnabled(bool enabled) { options_.replayEnabled = enabled; }
    bool replayEnabled() const { return options_.replayEnabled; }
    void setReplaySpeed(float speed);
    float replaySpeed() const { return replayPlayer_.speed(); }
    void setReplayMinPins(int pins);
    int replayMinPins() const { return options_.replayMinPins; }
    // Strong-throw test (unit-tested): strike/spare always replay.
    static bool shouldReplay(int pinsHit, bool strike, bool spare,
                             int minPins) {
        (void)pinsHit; (void)spare; (void)minPins;
        return strike;  // slow-mo replay for strikes only
    }
    void skipReplay();                     // any input during Replay
    const ReplayRecording& lastReplay() const { return lastReplay_; }

    void startGame();
    void update(float dtSeconds);
    void skipCameraMove();

    // Input (only honoured in Aiming on the LOCAL player's turn).
    bool throwBall(const ThrowParams& params);
    bool throwFromSwipe(const Swipe& swipe);
    bool throwFromFlick(const Flick& flick);
    // Multiplayer sync: apply another player's authoritative throw params
    // (received over the network) so every client watches the same throw.
    bool applyRemoteThrow(int player, const ThrowParams& params);
    // Accessible throw (blind players): DOUBLE-TAP arms, then SWIPE throws.
    void accessibleTapDown(float x, float y, double timeSeconds);
    void accessibleTapUp(float x, float y, double timeSeconds);
    void accessibleTouchMove(float x, float y, double timeSeconds);
    void accessibleSwipe(const Swipe& swipe);
    bool throwArmed() const { return accessibleThrow_.isArmed(); }

    CameraPose cameraPose() const { return cameraDirector_.pose(); }
    CameraMode cameraMode() const {
        return CameraDirector::selectMode(state_, isLocalTurn());
    }
    // Device motion: feed every sample; steering applies while Rolling
    // on the local player's throw only.
    void onTiltSample(const TiltSample& sample, float dtSeconds);
    void calibrateMotion(const TiltSample& neutral);

    GameState state() const { return state_; }
    int currentPlayer() const { return currentPlayer_; }
    int playerCount() const { return static_cast<int>(players_.size()); }
    const std::string& playerName(int i) const { return players_.at(i).name; }
    const ScoreCard& scoreCard(int i) const { return players_.at(i).card; }
    PinMask standingPins() const { return standing_; }
    Vec3 ballPosition() const;
    // Spatial cue for the rolling ball, for the bridge audio engine.
    SpatialCue ballAudioCue() const;
    AudioCueMode audioCueMode() const { return audioMode_; }

    bool pollEvent(Event& out);
    // Multiplayer sync events only (turn/throw/ball-state/replay), for the
    // networking layer; independent cursor, does not drain pollEvent().
    bool pollSyncEvent(Event& out);

    // ---- Online (options.online) ----
    // Steering is quantized to mm/s^2 per 1/120 s physics tick so every
    // device feeds Jolt the identical input stream.
    // Local throw: the logged stream so far (send it as it grows).
    const std::vector<std::int32_t>& localSteerLog() const { return steerLog_; }
    std::uint32_t throwTicks() const { return steerTick_; }
    bool activeRemoteThrow() const { return activeRemote_; }
    // Incoming, in arrival order. A throw opens a new entry; steer/done/
    // result fill the oldest entry still missing them for that player.
    void netThrow(int player, const ThrowParams& params);
    void netSteer(int player, std::uint32_t startTick, const std::int32_t* values, int count);
    void netDone(int player, std::uint32_t totalTicks);
    void netResult(int player, PinMask standingAfter);
    // True while a remote throw waits for its official result.
    // The room's official result for THIS device's throw still rolling here
    // (the server finished it while we were away): used instead of physics.
    void netLocalResult(PinMask standingAfter);
    bool waitingForResult() const { return waitingResult_; }

private:
    struct Player {
        std::string name;
        ScoreCard card;
        const BallSkinDef* ballSkin = &defaultBallSkin();
        bool isBot = false;
        BotPlayer bot;
    };
    enum class AfterReplay { SamePlayerAim, NextPlayerTurn, GameOver };

    void enterState(GameState next);
    void beginTurn();
    void beginAiming(bool announceSpectator);
    bool launchThrow(const ThrowParams& params, bool remote);
    void finishRoll();
    void startReplayOrProceed();
    void proceedAfterReplay();
    void setCameraMode(CameraMode mode);
    void emit(EventType type, int value = 0, std::string message = {});
    void emitFor(int player, EventType type, int value = 0,
                 std::string message = {});
    void pushEvent(const Event& e);  // main queue + sync queue if sync type
    void emitHaptic(HapticPattern pattern);
    void emitAnnounce(std::string message);

    std::vector<Player> players_;
    GameOptions options_;
    std::unique_ptr<IPhysics> physics_;
    IRenderer* renderer_ = nullptr;
    MotionSteering steering_;
    ConnectionManager connection_{0};
    DisplayProfile displayProfile_;
    IUnlockStore* unlockStore_ = nullptr;
    FixedStepAccumulator physicsAccumulator_{config::kPhysicsStepSeconds};
    float aimOffsetM_ = 0.0f;
    bool aimOffsetSet_ = false;
    float botThinkTimer_ = 0.0f;
    std::uint32_t lastSnapshotSequence_ = 0;
    AccessibleThrow accessibleThrow_;
    CameraDirector cameraDirector_;
    ReplayRecorder replayRecorder_;
    ReplayPlayer replayPlayer_;
    ReplayRecording lastReplay_;
    const Theme* theme_ = &defaultTheme();
    double clockSeconds_ = 0.0;
    AudioCueMode audioMode_ = AudioCueMode::Realistic;

    GameState state_ = GameState::SeatedPov;
    float stateTime_ = 0.0f;
    float rollTime_ = 0.0f;
    float syncTimer_ = 0.0f;
    std::uint32_t syncSequence_ = 0;
    int currentPlayer_ = 0;
    int winner_ = 0;
    AfterReplay afterReplay_ = AfterReplay::NextPlayerTurn;
    PinMask standing_ = kFullRackMask;
    PinMask standingBeforeThrow_ = kFullRackMask;
    bool gutterWarned_ = false;
    bool gutterAnnounced_ = false;
    int lastThrowPins_ = 0;
    bool lastThrowStrike_ = false;
    bool lastThrowSpare_ = false;
    struct RemoteThrow {
        int player = -1;
        ThrowParams params;
        bool launched = false;
        std::vector<std::int32_t> steer;
        long long doneTicks = -1;   // -1 = still streaming
        bool hasResult = false;
        PinMask result = kFullRackMask;
    };
    std::vector<RemoteThrow> remoteQ_;
    std::vector<std::int32_t> steerLog_;
    bool botDriver_ = false;
    PinMask lastResult_ = kFullRackMask;  // pins left standing by the last finished throw
    std::uint32_t steerTick_ = 0;
    int owedSteps_ = 0;
    bool rollSettled_ = false;
    bool activeRemote_ = false;
    bool waitingResult_ = false;
    float resultWait_ = 0.0f;
    bool hasLocalOverride_ = false;
    PinMask localOverride_ = 0;
    void serviceRemoteQueue();
    std::vector<Event> events_;
    std::size_t eventCursor_ = 0;
    std::vector<Event> syncEvents_;
    std::size_t syncCursor_ = 0;
};

}  // namespace majlisak::bowling
