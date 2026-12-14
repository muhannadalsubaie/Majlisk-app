#include "majlisak/bowling/Game.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>
#include <stdexcept>

namespace majlisak::bowling {
namespace cfg = config;

Game::Game(std::vector<std::string> playerNames,
           std::unique_ptr<IPhysics> physics, GameOptions options)
    : options_(options),
      physics_(physics ? std::move(physics)
                       : std::unique_ptr<IPhysics>(new SimplePhysics())) {
    const int count = static_cast<int>(playerNames.size());
    if (options_.mode == GameMode::Multiplayer &&
        (count < cfg::kMinPlayersMultiplayer || count > cfg::kMaxPlayers))
        throw std::invalid_argument(
            "multiplayer bowling requires 2-4 players");
    if (options_.mode == GameMode::Practice &&
        (count < 1 || count > cfg::kMaxPlayers))
        throw std::invalid_argument("practice bowling requires 1-4 players");
    if (options_.localPlayerIndex < 0 || options_.localPlayerIndex >= count)
        throw std::invalid_argument("localPlayerIndex out of range");
    connection_ = ConnectionManager(count);
    for (int i = 0; i < count; ++i) {
        Player player;
        player.name = playerNames[i];
        player.bot.reseed(options_.matchSeed ^
                          (0x9E3779B9u * static_cast<std::uint32_t>(i + 1)));
        players_.push_back(std::move(player));
    }
    accessibleThrow_.setLanguage(options_.language);
    displayProfile_ = computeDisplayProfile(DisplayInput{});
    replayPlayer_.setSpeed(options_.replaySpeed);
    physics_->resetRack(standing_);
    cameraDirector_.update(state_, isLocalTurn(), 0.0f,
                           physics_->ballPosition(), 0.0f);
}

bool Game::setTheme(const std::string& themeId) {
    const Theme* theme = findTheme(themeId);
    if (!theme) return false;
    if (unlockStore_ && !canUseTheme(themeId)) return false;  // coin-locked
    theme_ = theme;  // ball selections deliberately untouched
    if (renderer_) renderer_->applyTheme(*theme_);
    emitAnnounce(formatString(tr(options_.language, StringId::ThemeChanged),
                              "", -1, -1, -1, theme_->name(options_.language)));
    return true;
}

bool Game::setBallSkin(const std::string& ballId) {
    return setPlayerBallSkin(options_.localPlayerIndex, ballId);
}

bool Game::setPlayerBallSkin(int player, const std::string& ballId) {
    const BallSkinDef* skin = findBallSkin(ballId);
    if (!skin || player < 0 || player >= playerCount()) return false;
    if (unlockStore_ && !canUseBall(skin->id)) return false;  // coin-locked
    players_[player].ballSkin = skin;  // theme + other players untouched
    if (renderer_ && player == currentPlayer_) renderer_->applyBallSkin(*skin);
    emitAnnounce(formatString(tr(options_.language, StringId::BallChanged),
                              players_[player].name, -1, -1, -1,
                              skin->name(options_.language)));
    return true;
}

void Game::restoreSelections(const SelectionState& state) {
    if (const Theme* t = findTheme(state.themeId)) {
        theme_ = t;
        if (renderer_) renderer_->applyTheme(*theme_);
    }
    if (const BallSkinDef* b = findBallSkin(state.ballId)) {
        players_[options_.localPlayerIndex].ballSkin = b;
        if (renderer_) renderer_->applyBallSkin(*b);
    }
}

void Game::setReplaySpeed(float speed) {
    options_.replaySpeed = speed;
    replayPlayer_.setSpeed(speed);
}

void Game::setReplayMinPins(int pins) {
    options_.replayMinPins = std::clamp(pins, 1, 10);
}

void Game::emit(EventType type, int value, std::string message) {
    emitFor(currentPlayer_, type, value, std::move(message));
}
void Game::pushEvent(const Event& e) {
    events_.push_back(e);
    switch (e.type) {
        case EventType::TurnStarted:
        case EventType::ThrowSync:
        case EventType::BallStateSync:
        case EventType::ReplayStarted:
        case EventType::ReplayEnded:
        case EventType::PlayerDisconnected:
        case EventType::PlayerReconnected:
        case EventType::BotTookOver:
            syncEvents_.push_back(e);
            break;
        default:
            break;
    }
}

void Game::emitFor(int player, EventType type, int value, std::string message) {
    Event e;
    e.type = type;
    e.player = player;
    e.value = value;
    e.message = std::move(message);
    pushEvent(e);
}

bool Game::pollSyncEvent(Event& out) {
    if (syncCursor_ >= syncEvents_.size()) return false;
    out = syncEvents_[syncCursor_++];
    if (syncCursor_ == syncEvents_.size()) {
        syncEvents_.clear();
        syncCursor_ = 0;
    }
    return true;
}
void Game::emitHaptic(HapticPattern pattern) {
    emit(EventType::Haptic, static_cast<int>(pattern));
}
void Game::emitAnnounce(std::string message) {
    emit(EventType::Announce, 0, std::move(message));
}

bool Game::pollEvent(Event& out) {
    if (eventCursor_ >= events_.size()) return false;
    out = events_[eventCursor_++];
    if (eventCursor_ == events_.size()) { events_.clear(); eventCursor_ = 0; }
    return true;
}

void Game::enterState(GameState next) {
    state_ = next;
    stateTime_ = 0.0f;
}

void Game::setCameraMode(CameraMode mode) {
    if (renderer_) renderer_->setCameraMode(mode);
    emit(EventType::CameraModeChanged, static_cast<int>(mode));
}

void Game::startGame() {
    for (auto& p : players_) p.card = ScoreCard();
    currentPlayer_ = 0;
    beginTurn();
}

void Game::beginTurn() {
    if (options_.passAndPlay && !players_[currentPlayer_].isBot)
        options_.localPlayerIndex = currentPlayer_;
    const ScoreCard& card = players_[currentPlayer_].card;
    standing_ = card.needsFreshRack() ? kFullRackMask : standing_;
    physics_->resetRack(standing_);
    steering_.reset();
    aimOffsetM_ = 0.0f;
    aimOffsetSet_ = false;
    botThinkTimer_ = 0.0f;
    physicsAccumulator_.reset();
    gutterWarned_ = false;
    gutterAnnounced_ = false;
    if (renderer_) {
        renderer_->setPlayerVisible(false);  // first-person, no character
        renderer_->applyBallSkin(ballSkin(currentPlayer_));
        renderer_->syncPins(standing_);
    }
    emit(EventType::TurnStarted, card.currentFrame());
    if (isLocalTurn() && !players_[currentPlayer_].isBot) {
        emitHaptic(HapticPattern::TurnStart);
        emitAnnounce(announceTurnStart(options_.language, players_[currentPlayer_].name,
                                       card.currentFrame()));
        // Local turn: first-person seat-to-lane camera move.
        enterState(GameState::CameraMoveToLane);
        setCameraMode(CameraMode::FirstPerson);
        cameraDirector_.update(state_, true, 0.0f, physics_->ballPosition(), 0.0f);
        if (renderer_) renderer_->applyCameraPose(cameraPose());
    } else {
        // Other player's turn: camera stays on the lane, elevated, and
        // everyone watches the whole throw live. No seat move.
        emitAnnounce(announceSpectatorTurn(options_.language, players_[currentPlayer_].name,
                                           card.currentFrame()));
        beginAiming(true);
    }
}

void Game::beginAiming(bool spectator) {
    enterState(GameState::Aiming);
    setCameraMode(spectator ? CameraMode::SpectatorLane : CameraMode::Aim);
    cameraDirector_.update(state_, isLocalTurn(), 0.0f,
                           physics_->ballPosition(), 0.0f);
    if (renderer_) renderer_->applyCameraPose(cameraPose());
    emit(EventType::AimingReady);
    botThinkTimer_ = 0.0f;
    if (!spectator && !players_[currentPlayer_].isBot)
        emitAnnounce(announceAiming(options_.language, players_[currentPlayer_].name,
                                    players_[currentPlayer_].card.currentFrame(),
                                    standing_));
}

void Game::skipCameraMove() {
    if (state_ != GameState::CameraMoveToLane) return;
    beginAiming(false);
}

bool Game::throwBall(const ThrowParams& params) {
    if (!isLocalTurn() || players_[currentPlayer_].isBot) return false;
    ThrowParams p = params;
    if (aimOffsetSet_) p.aimOffsetM = aimOffsetM_;  // start-line position wins
    return launchThrow(p, false);
}

bool Game::applyRemoteThrow(int player, const ThrowParams& params) {
    if (player != currentPlayer_ || isLocalTurn()) return false;
    return launchThrow(params, true);
}

bool Game::launchThrow(const ThrowParams& rawParams, bool remote) {
    if (state_ != GameState::Aiming) return false;
    // Determinism: every client/server simulates the QUANTIZED throw, so
    // iPhone and Android produce the identical result (NetProtocol.h).
    const ThrowParams params = dequantizeThrow(quantizeThrow(rawParams));
    standingBeforeThrow_ = standing_;
    steering_.reset();
    steerLog_.clear();
    steerTick_ = 0;
    owedSteps_ = 0;
    rollSettled_ = false;
    waitingResult_ = false;
    resultWait_ = 0.0f;
    hasLocalOverride_ = false;
    gutterWarned_ = false;
    gutterAnnounced_ = false;
    physics_->launchBall(params);
    replayRecorder_.begin(currentPlayer_,
                          players_[currentPlayer_].card.currentFrame(), params);
    replayRecorder_.record(0.0f, physics_->ballPosition(),
                           physics_->ballVelocity(), physics_->pinStates(),
                           standing_, false);
    rollTime_ = 0.0f;
    syncTimer_ = 0.0f;
    enterState(GameState::Rolling);
    cameraDirector_.resetFollow();
    setCameraMode(CameraMode::BallFollow);  // follows every throw, everyone
    emit(EventType::BallReleased);
    // Authoritative throw for multiplayer sync: every client simulates /
    // renders this exact throw live (see README sync model).
    Event sync;
    sync.type = EventType::ThrowSync;
    sync.player = currentPlayer_;
    sync.throwParams = params;
    sync.sequence = ++syncSequence_;
    pushEvent(sync);
    if (!remote && !players_[currentPlayer_].isBot) emitHaptic(HapticPattern::ThrowRelease);
    emit(EventType::Sound, static_cast<int>(SoundId::BallRoll));
    return true;
}

bool Game::throwFromSwipe(const Swipe& swipe) {
    return throwBall(::majlisak::bowling::throwFromSwipe(swipe));
}

bool Game::throwFromFlick(const Flick& flick) {
    return throwBall(::majlisak::bowling::throwFromFlick(flick));
}

void Game::accessibleTapDown(float x, float y, double t) {
    if (state_ == GameState::Replay) { skipReplay(); return; }
    if (state_ != GameState::Aiming || !isLocalTurn()) return;
    (void)t; auto fb = accessibleThrow_.onTapDown(x, y, clockSeconds_);
    if (!fb.announcement.empty()) emitAnnounce(fb.announcement);
    if (fb.haptic != HapticPattern::None) emitHaptic(fb.haptic);
}
void Game::accessibleTapUp(float x, float y, double t) {
    if (state_ != GameState::Aiming || !isLocalTurn()) return;
    (void)t; auto fb = accessibleThrow_.onTapUp(x, y, clockSeconds_);
    if (!fb.announcement.empty()) emitAnnounce(fb.announcement);
    if (fb.haptic != HapticPattern::None) emitHaptic(fb.haptic);
    if (fb.shouldThrow) throwBall(fb.throwParams);
}
void Game::accessibleTouchMove(float x, float y, double t) {
    (void)t; accessibleThrow_.onMove(x, y, clockSeconds_);
}
void Game::accessibleSwipe(const Swipe& swipe) {
    if (state_ == GameState::Replay) { skipReplay(); return; }
    if (state_ != GameState::Aiming || !isLocalTurn()) return;
    auto fb = accessibleThrow_.onSwipe(swipe, clockSeconds_);
    if (!fb.announcement.empty()) emitAnnounce(fb.announcement);
    if (fb.haptic != HapticPattern::None) emitHaptic(fb.haptic);
    if (fb.shouldThrow) throwBall(fb.throwParams);
}

void Game::onTiltSample(const TiltSample& sample, float dtSeconds) {
    // Quantize to milli-radians: identical steering inputs on all devices.
    TiltSample q = sample;
    q.rollRad = dequantizeMilliRad(quantizeTilt(0, sample.rollRad, 0).rollMrad);
    q.pitchRad = dequantizeMilliRad(quantizeTilt(0, 0, sample.pitchRad).pitchMrad);
    steering_.onSample(q, dtSeconds);
}

void Game::calibrateMotion(const TiltSample& neutral) {
    steering_.calibrate(neutral);
}

Vec3 Game::ballPosition() const {
    if (state_ == GameState::Replay)
        return replayPlayer_.currentSample().ballPosition;
    return physics_->ballPosition();
}

SpatialCue Game::ballAudioCue() const {
    // Listener = player behind the foul line, facing down the lane.
    return ballRollingCue({0.0f, 1.6f, 3.0f}, ballPosition(), physics_->ballVelocity());
}

void Game::update(float dt) {
    if (dt <= 0.0f) return;
    stateTime_ += dt;
    clockSeconds_ += dt;
    connection_.tick(dt);
    ConnectionEvent connEvent;
    while (connection_.pollEvent(connEvent)) {
        const std::string& name = players_[connEvent.player].name;
        if (connEvent.type == ConnectionEventType::BotTookOver) {
            players_[connEvent.player].isBot = true;
            emitFor(connEvent.player, EventType::BotTookOver);
            emitAnnounce(formatString(tr(options_.language, StringId::BotTookOver), name));
        } else if (connEvent.type == ConnectionEventType::PlayerDisconnected) {
            emitFor(connEvent.player, EventType::PlayerDisconnected);
            emitAnnounce(formatString(tr(options_.language, StringId::PlayerDisconnected), name));
        } else {
            emitFor(connEvent.player, EventType::PlayerReconnected);
            emitAnnounce(formatString(tr(options_.language, StringId::PlayerReconnected), name));
        }
    }
    if (options_.online) serviceRemoteQueue();
    switch (state_) {
        case GameState::SeatedPov:
            break;
        case GameState::CameraMoveToLane:
            if (stateTime_ >= cameraDirector_.seatPath().duration())
                skipCameraMove();
            break;
        case GameState::Aiming: {
            if (players_[currentPlayer_].isBot) {
                // Online: only the room's bot driver plans the throw; the
                // others get it through the remote queue.
                if (options_.online && !botDriver_) break;
                botThinkTimer_ += dt;
                if (botThinkTimer_ >= players_[currentPlayer_].bot.thinkSeconds()) {
                    ThrowParams botThrow = players_[currentPlayer_].bot.planThrow(
                        standing_, players_[currentPlayer_].card.currentFrame(), 0);
                    launchThrow(botThrow, !isLocalTurn());
                }
            } else if (isLocalTurn()) {
                auto fb = accessibleThrow_.update(clockSeconds_);
                if (!fb.announcement.empty()) emitAnnounce(fb.announcement);
                if (fb.haptic != HapticPattern::None) emitHaptic(fb.haptic);
                if (fb.cuePitchHz > 0.0f)
                    emit(EventType::Sound, static_cast<int>(fb.cuePitchHz));
            }
            break;
        }
        case GameState::Rolling: {
            rollTime_ += dt;
            // Fixed 1/120 s physics steps, independent of 60/120 fps
            // rendering: identical simulation on every device.
            owedSteps_ += physicsAccumulator_.advance(dt, 24);
            // Catch up at most 48 ticks per frame (remote data may arrive late).
            for (int done = 0; owedSteps_ > 0 && done < 48; ++done) {
                float accel = 0.0f;
                if (activeRemote_) {
                    // Remote throw: the thrower's exact per-tick steering.
                    const RemoteThrow& rt = remoteQ_.front();
                    if (steerTick_ < rt.steer.size()) accel = static_cast<float>(rt.steer[steerTick_]) / 1000.0f;
                    else if (rt.doneTicks < 0) break;  // wait for more data
                } else if (isLocalTurn() && !players_[currentPlayer_].isBot) {
                    // Tilt steering only steers the LOCAL human player's ball.
                    accel = steering_.steeringAcceleration();
                    if (options_.online) {
                        // Quantize so every device simulates the same input.
                        const auto q = static_cast<std::int32_t>(std::lround(accel * 1000.0f));
                        steerLog_.push_back(q);
                        accel = static_cast<float>(q) / 1000.0f;
                    }
                }
                physics_->applySteeringAcceleration(accel);
                physics_->step(cfg::kPhysicsStepSeconds);
                ++steerTick_;
                --owedSteps_;
                // Settle is decided per tick (not per frame) so every
                // device stops at the identical simulation step.
                if (physics_->isSettled() ||
                    steerTick_ * cfg::kPhysicsStepSeconds > cfg::kRollTimeoutSeconds) {
                    rollSettled_ = true;
                    owedSteps_ = 0;
                    break;
                }
            }
            Vec3 ball = physics_->ballPosition();
            replayRecorder_.record(rollTime_, ball, physics_->ballVelocity(),
                                   physics_->pinStates(),
                                   physics_->standingMask(),
                                   physics_->ballInGutter());
            // Live ball-state sync points for spectators/other clients.
            syncTimer_ += dt;
            if (syncTimer_ >= cfg::kBallSyncSeconds) {
                syncTimer_ = 0.0f;
                Event sync;
                sync.type = EventType::BallStateSync;
                sync.player = currentPlayer_;
                sync.ballPosition = ball;
                sync.ballVelocity = physics_->ballVelocity();
                sync.sequence = ++syncSequence_;
                pushEvent(sync);
            }
            if (renderer_) {
                renderer_->syncBall(ball);
                renderer_->syncPinStates(physics_->pinStates());
            }
            if (isLocalTurn() && !players_[currentPlayer_].isBot && !gutterWarned_ && !physics_->ballInGutter() &&
                std::fabs(ball.x) > cfg::kLaneHalfWidthM - 0.09f &&
                ball.z < -2.0f && ball.z > cfg::kHeadPinZ) {
                gutterWarned_ = true;
                emitHaptic(HapticPattern::GutterWarning);
                emitAnnounce(tr(options_.language,
                                ball.x > 0 ? StringId::GutterWarningRight
                                           : StringId::GutterWarningLeft));
            }
            if (physics_->ballInGutter() && !gutterAnnounced_) {
                gutterAnnounced_ = true;
                emit(EventType::BallInGutter);
                emit(EventType::Sound, static_cast<int>(SoundId::Gutter));
            }
            // Tick-based timeout: identical on every device.
            if (rollSettled_) {
                enterState(GameState::PinSettle);
                setCameraMode(CameraMode::PinDeck);
                if (renderer_) renderer_->syncPins(physics_->standingMask());
            }
            break;
        }
        case GameState::PinSettle:
            // Keep recording the pins toppling for the replay.
            replayRecorder_.record(rollTime_ + stateTime_,
                                   physics_->ballPosition(),
                                   physics_->ballVelocity(),
                                   physics_->pinStates(),
                                   physics_->standingMask(),
                                   physics_->ballInGutter());
            if (renderer_) renderer_->syncPinStates(physics_->pinStates());
            if (stateTime_ >= cfg::kPinSettleSeconds) {
                // Remote throw: wait for the thrower's official result. Online the
                // room always sends one (the thrower's, or the server's own when the
                // thrower is gone), so there is no local fallback that could drift.
                if (activeRemote_ && !remoteQ_.front().hasResult && (options_.online || resultWait_ < 8.0f)) {
                    waitingResult_ = true;
                    resultWait_ += dt;
                    break;
                }
                waitingResult_ = false;
                finishRoll();
            }
            break;
        case GameState::Replay: {
            bool still = replayPlayer_.update(dt);
            ReplaySample sample = replayPlayer_.currentSample();
            if (renderer_) {
                renderer_->syncBall(sample.ballPosition);
                renderer_->syncPinStates(sample.pins);
            }
            if (!still) {
                emit(EventType::ReplayEnded, 0);
                emitAnnounce(announceReplayEnd(options_.language, false));
                proceedAfterReplay();
            }
            break;
        }
        case GameState::Scoring:
        case GameState::GameOver:
            break;
    }
    // One camera decision for every viewer, every frame.
    cameraDirector_.update(state_, isLocalTurn(), stateTime_,
                           ballPosition(), dt);
    if (renderer_) {
        renderer_->applyCameraPose(cameraPose());
        renderer_->render(dt);
    }
}

void Game::skipReplay() {
    if (state_ != GameState::Replay) return;
    replayPlayer_.skip();
    emit(EventType::ReplayEnded, 1);  // skipped by a touch: silently, no announcement
    proceedAfterReplay();
}

void Game::finishRoll() {
    enterState(GameState::Scoring);
    lastReplay_ = replayRecorder_.finish();
    standing_ = physics_->standingMask();
    if (activeRemote_) {
        const RemoteThrow& rt = remoteQ_.front();
        // The thrower's result is official (any pins only ever fall).
        if (rt.hasResult) standing_ = rt.result & standingBeforeThrow_;
        remoteQ_.erase(remoteQ_.begin());
        activeRemote_ = false;
    } else if (hasLocalOverride_) {
        // The room settled our own throw (we were away when it finished).
        standing_ = localOverride_ & standingBeforeThrow_;
        hasLocalOverride_ = false;
    }
    lastResult_ = standing_;
    int pinsHit = countPins(standingBeforeThrow_) - countPins(standing_);
    pinsHit = std::max(pinsHit, 0);
    Player& player = players_[currentPlayer_];
    int frameBefore = player.card.currentFrame();
    bool wasFreshRack = countPins(standingBeforeThrow_) == 10;
    player.card.addRoll(pinsHit);

    lastThrowPins_ = pinsHit;
    lastThrowStrike_ = (pinsHit == 10 && wasFreshRack);
    lastThrowSpare_ = (pinsHit > 0 && standing_ == 0 && !wasFreshRack);
    emit(EventType::PinsHit, pinsHit);
    emit(EventType::Sound, static_cast<int>(SoundId::PinCrash));
    if (pinsHit == 10 && wasFreshRack) {
        emit(EventType::Strike);
        emit(EventType::Sound, static_cast<int>(SoundId::StrikeCheer));
    } else if (pinsHit > 0 && standing_ == 0 && !wasFreshRack) {
        emit(EventType::Spare);
    }
    if (isLocalTurn() && !players_[currentPlayer_].isBot) {
        auto haptic = hapticForPinImpact(pinsHit);
        if (haptic.pattern != HapticPattern::None) emitHaptic(haptic.pattern);
    }
    // Results are announced to everyone, whoever threw.
    emitAnnounce(announceThrowResult(options_.language, pinsHit, standing_,
                                     physics_->ballInGutter()));

    bool frameDone = player.card.isComplete() ||
                     player.card.currentFrame() != frameBefore;
    if (frameDone) {
        emit(EventType::FrameComplete, frameBefore);
        emitAnnounce(announceScore(options_.language, player.name, frameBefore,
                                   player.card.runningTotal()));
    }

    bool allComplete = true;
    for (auto& p : players_) allComplete = allComplete && p.card.isComplete();
    if (allComplete) {
        winner_ = 0;
        for (int i = 1; i < playerCount(); ++i)
            if (players_[i].card.runningTotal() >
                players_[winner_].card.runningTotal())
                winner_ = i;
        afterReplay_ = AfterReplay::GameOver;
    } else if (frameDone) {
        afterReplay_ = AfterReplay::NextPlayerTurn;
    } else {
        afterReplay_ = AfterReplay::SamePlayerAim;
    }
    startReplayOrProceed();
}

void Game::startReplayOrProceed() {
    // Slow-motion replay ONLY for strong throws (strike/spare/8+ pins by
    // default); weaker throws skip straight to the next turn.
    if (options_.replayEnabled && !lastReplay_.empty() &&
        shouldReplay(lastThrowPins_, lastThrowStrike_, lastThrowSpare_,
                     options_.replayMinPins)) {
        replayPlayer_.play(lastReplay_);
        enterState(GameState::Replay);
        cameraDirector_.resetFollow();
        setCameraMode(CameraMode::ReplayFollow);
        emit(EventType::ReplayStarted,
             static_cast<int>(replayPlayer_.speed() * 100.0f + 0.5f));
        emitAnnounce(announceReplayStart(options_.language, players_[currentPlayer_].name));
        return;
    }
    proceedAfterReplay();
}

void Game::proceedAfterReplay() {
    switch (afterReplay_) {
        case AfterReplay::GameOver: {
            enterState(GameState::GameOver);
            setCameraMode(CameraMode::Intro);
            emit(EventType::GameComplete, winner_);
            emitAnnounce(announceGameEnd(
                options_.language, players_[winner_].name,
                players_[winner_].card.runningTotal()));
            return;
        }
        case AfterReplay::NextPlayerTurn: {
            // Turns rotate gradually: 1 -> 2 -> 3 -> 4 -> next frame,
            // skipping anyone already complete (10th-frame edge cases).
            do {
                currentPlayer_ = (currentPlayer_ + 1) % playerCount();
            } while (players_[currentPlayer_].card.isComplete());
            beginTurn();
            return;
        }
        case AfterReplay::SamePlayerAim: {
            Player& player = players_[currentPlayer_];
            if (player.card.needsFreshRack()) standing_ = kFullRackMask;
            physics_->resetRack(standing_);
            steering_.reset();
            if (renderer_) renderer_->syncPins(standing_);
            // Same player, next ball: local stays at the lane (no seat
            // move again); spectators stay on the lane camera.
            beginAiming(!isLocalTurn() || players_[currentPlayer_].isBot);
            return;
        }
    }
}


void Game::setLanguage(Language language) {
    options_.language = language;
    accessibleThrow_.setLanguage(language);
}

void Game::setPlayerBot(int player, BotSkill skill) {
    if (player < 0 || player >= playerCount()) return;
    players_[player].isBot = true;
    players_[player].bot.setSkill(skill);
    connection_.setBotSeat(player, true);
}

void Game::setPlayerHuman(int player) {
    if (player < 0 || player >= playerCount()) return;
    players_[player].isBot = false;
    connection_.setBotSeat(player, false);
}

bool Game::isBotPlayer(int player) const {
    if (player < 0 || player >= playerCount()) return false;
    return players_[player].isBot || connection_.botControls(player);
}

void Game::onPlayerDisconnected(int player) { connection_.onDisconnected(player); }
void Game::onPlayerReconnected(int player) { connection_.onReconnected(player); }

bool Game::setAimOffset(float aimOffsetM) {
    if (state_ != GameState::Aiming || !isLocalTurn() ||
        players_[currentPlayer_].isBot) return false;
    aimOffsetM_ = std::clamp(aimOffsetM, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM);
    aimOffsetSet_ = true;
    physics_->setBallAimOffset(aimOffsetM_);
    if (renderer_) renderer_->syncBall(physics_->ballPosition());
    return true;
}

bool Game::adjustAimOffset(float deltaM) {
    if (!setAimOffset(aimOffsetM_ + deltaM)) return false;
    // Announce the new start-line position for blind players.
    const int cm = static_cast<int>(std::lround(aimOffsetM_ * 100.0f));
    std::string where;
    if (options_.language == Language::English)
        where = cm == 0 ? "centre" : std::to_string(std::abs(cm)) +
                (cm > 0 ? " cm right of centre" : " cm left of centre");
    else if (options_.language == Language::French)
        where = cm == 0 ? "au centre" : std::to_string(std::abs(cm)) +
                (cm > 0 ? " cm à droite du centre" : " cm à gauche du centre");
    else
    {
        // بخطوات: 5 كل جهة، و0 النص («2 من 5 يمين»)
        const int step = static_cast<int>(std::lround(aimOffsetM_ / (config::kMaxAimOffsetM / 5.0f)));
        where = step == 0 ? "0" : std::to_string(std::abs(step)) + " من 5" +
                (step > 0 ? " يمين" : " يسار");
    }
    emitAnnounce(formatString(tr(options_.language, StringId::AimPosition),
                              "", -1, -1, -1, where));
    return true;
}

DisplayProfile Game::setDisplay(const DisplayInput& input) {
    displayProfile_ = computeDisplayProfile(input);
    if (renderer_) renderer_->applyDisplayProfile(displayProfile_);
    return displayProfile_;
}

bool Game::canUseBall(const std::string& ballId) const {
    const BallSkinDef* skin = findBallSkin(ballId);
    return skin && canUseContent(skin->id, false, unlockStore_);
}
bool Game::canUseTheme(const std::string& themeId) const {
    return canUseContent(themeId, true, unlockStore_);
}

bool Game::applySnapshot(const BallSnapshotMsg& snapshot) {
    if (!verifyChecksum(snapshot)) return false;
    if (snapshot.sequence <= lastSnapshotSequence_) return false;  // stale
    lastSnapshotSequence_ = snapshot.sequence;
    Vec3 pos{snapshot.posMm[0] / 1000.0f, snapshot.posMm[1] / 1000.0f,
             snapshot.posMm[2] / 1000.0f};
    Vec3 vel{snapshot.velMmPerSec[0] / 1000.0f,
             snapshot.velMmPerSec[1] / 1000.0f,
             snapshot.velMmPerSec[2] / 1000.0f};
    standing_ = snapshot.standing;
    bool applied = physics_->applySnapshot(pos, vel, snapshot.standing);
    if (applied && renderer_) {
        renderer_->syncBall(pos);
        renderer_->syncPinStates(physics_->pinStates());
    }
    return applied;
}

// ---------------------------------------------------------------------------
// Online sync
// ---------------------------------------------------------------------------
void Game::netThrow(int player, const ThrowParams& params) {
    if (player < 0 || player >= playerCount()) return;
    RemoteThrow rt;
    rt.player = player;
    rt.params = params;
    remoteQ_.push_back(rt);
}

void Game::netSteer(int player, std::uint32_t startTick, const std::int32_t* values, int count) {
    for (auto& rt : remoteQ_) {
        if (rt.player != player || rt.doneTicks >= 0) continue;
        if (startTick > rt.steer.size()) rt.steer.resize(startTick, 0);
        for (int i = 0; i < count; ++i) {
            const std::size_t at = startTick + static_cast<std::size_t>(i);
            if (at < rt.steer.size()) rt.steer[at] = values[i];
            else rt.steer.push_back(values[i]);
        }
        return;
    }
}

void Game::netDone(int player, std::uint32_t totalTicks) {
    for (auto& rt : remoteQ_) {
        if (rt.player != player || rt.doneTicks >= 0) continue;
        rt.doneTicks = totalTicks;
        if (rt.steer.size() > totalTicks) rt.steer.resize(totalTicks);
        return;
    }
}

void Game::netLocalResult(PinMask standingAfter) {
    if (!options_.online || activeRemote_) return;
    if (state_ != GameState::Rolling && state_ != GameState::PinSettle) return;
    localOverride_ = standingAfter;
    hasLocalOverride_ = true;
}

void Game::netResult(int player, PinMask standingAfter) {
    for (auto& rt : remoteQ_) {
        if (rt.player != player || rt.hasResult) continue;
        rt.hasResult = true;
        rt.result = standingAfter;
        if (rt.doneTicks < 0) rt.doneTicks = rt.steer.size();
        return;
    }
}

void Game::serviceRemoteQueue() {
    if (remoteQ_.empty() || activeRemote_) return;
    RemoteThrow& rt = remoteQ_.front();
    if (rt.launched) return;
    if (rt.player != currentPlayer_) return;  // previous throw still resolving
    // Catch up: skip intro / replay so the remote throw plays live.
    if (state_ == GameState::Replay) { skipReplay(); return; }
    if (state_ == GameState::SeatedPov || state_ == GameState::CameraMoveToLane) {
        beginAiming(!isLocalTurn());
        return;
    }
    if (state_ != GameState::Aiming) return;
    rt.launched = true;
    activeRemote_ = true;
    launchThrow(rt.params, true);
}

}  // namespace majlisak::bowling

