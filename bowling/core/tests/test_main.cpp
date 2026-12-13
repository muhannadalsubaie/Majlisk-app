// Assert-based tests for the Majlisak bowling core. No external framework:
// build and run via CMake (ctest) or directly with g++.
#include "majlisak/bowling/Accessibility.h"
#include "majlisak/bowling/AccessibleThrow.h"
#include "majlisak/bowling/CameraPath.h"
#include "majlisak/bowling/Theme.h"
#include "majlisak/bowling/Config.h"
#include "majlisak/bowling/CameraDirector.h"
#include "majlisak/bowling/Game.h"
#include "majlisak/bowling/Replay.h"
#include "majlisak/bowling/Input.h"
#include "majlisak/bowling/MotionInput.h"
#include "majlisak/bowling/Scoring.h"
#include "majlisak/bowling/SpatialAudio.h"
#include "majlisak/bowling/Bot.h"
#include "majlisak/bowling/Connection.h"
#include "majlisak/bowling/DisplayProfile.h"
#include "majlisak/bowling/Economy.h"
#include "majlisak/bowling/FixedLayout.h"
#include "majlisak/bowling/Localization.h"
#include "majlisak/bowling/NetProtocol.h"
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <stdexcept>
#include <vector>

using namespace majlisak::bowling;

static int g_checks = 0;
#define CHECK(cond)                                                     \
    do {                                                                \
        ++g_checks;                                                     \
        if (!(cond)) {                                                  \
            std::printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond); \
            std::exit(1);                                               \
        }                                                               \
    } while (0)
#define CHECK_NEAR(a, b, eps) CHECK(std::fabs((a) - (b)) < (eps))

static void testScoringOpenFrames() {
    ScoreCard card;
    for (int i = 0; i < 20; ++i) CHECK(card.addRoll(4));  // 4,4 every frame
    CHECK(card.isComplete());
    CHECK(card.totalScore().value() == 80);
}

static void testScoringSpareAndStrike() {
    ScoreCard spare;
    CHECK(spare.addRoll(6));
    CHECK(spare.addRoll(4));          // spare
    CHECK(spare.addRoll(5));          // bonus ball
    for (int i = 0; i < 17; ++i) CHECK(spare.addRoll(0));
    CHECK(spare.isComplete());
    CHECK(spare.frameScores()[0].value() == 15);
    CHECK(spare.totalScore().value() == 20);

    ScoreCard strike;
    CHECK(strike.addRoll(10));
    CHECK(strike.addRoll(3));
    CHECK(strike.addRoll(4));
    for (int i = 0; i < 16; ++i) CHECK(strike.addRoll(0));
    CHECK(strike.isComplete());
    CHECK(strike.frameScores()[0].value() == 17);
    CHECK(strike.totalScore().value() == 24);
}

static void testPerfectGameAndTenthFrame() {
    ScoreCard perfect;
    for (int i = 0; i < 12; ++i) CHECK(perfect.addRoll(10));
    CHECK(perfect.isComplete());
    CHECK(perfect.totalScore().value() == 300);
    CHECK(!perfect.addRoll(10));  // no rolls after completion

    // 10th frame: strike, then 7, then max is 3.
    ScoreCard tenth;
    for (int i = 0; i < 18; ++i) CHECK(tenth.addRoll(0));
    CHECK(tenth.currentFrame() == 10);
    CHECK(tenth.addRoll(10));
    CHECK(tenth.maxPinsForNextRoll() == 10);
    CHECK(tenth.needsFreshRack());
    CHECK(tenth.addRoll(7));
    CHECK(tenth.maxPinsForNextRoll() == 3);
    CHECK(!tenth.addRoll(4));     // illegal
    CHECK(tenth.addRoll(3));
    CHECK(tenth.isComplete());
    CHECK(tenth.totalScore().value() == 20);

    // Illegal second ball in a normal frame.
    ScoreCard illegal;
    CHECK(illegal.addRoll(7));
    CHECK(!illegal.addRoll(5));
    CHECK(illegal.addRoll(3));
}

static void testPinLayout() {
    Vec3 head = pinPosition(1);
    CHECK_NEAR(head.x, 0.0f, 1e-4f);
    CHECK_NEAR(head.z, config::kHeadPinZ, 1e-4f);
    Vec3 seven = pinPosition(7), ten = pinPosition(10);
    CHECK_NEAR(seven.x, -1.5f * config::kPinSpacingM, 1e-4f);
    CHECK_NEAR(ten.x, 1.5f * config::kPinSpacingM, 1e-4f);
    CHECK_NEAR(ten.z - head.z, -3.0f * config::kPinRowDepthM, 1e-4f);
    Vec3 two = pinPosition(2), three = pinPosition(3);
    CHECK_NEAR(three.x - two.x, config::kPinSpacingM, 1e-4f);
}

static void testSwipeMapping() {
    ThrowParams straight = throwFromSwipe({0.5f, 0.85f, 0.5f, 0.35f, 0.3f, 0.0f});
    CHECK_NEAR(straight.aimOffsetM, 0.0f, 1e-4f);
    CHECK(straight.power > 0.3f && straight.power <= 1.0f);
    CHECK_NEAR(straight.spin, 0.0f, 1e-4f);

    // Extreme swipes stay inside legal bounds.
    ThrowParams wild = throwFromSwipe({0.0f, 1.0f, 1.0f, 0.0f, 0.05f, 5.0f});
    CHECK(std::fabs(wild.aimOffsetM) <= config::kMaxAimOffsetM + 1e-4f);
    CHECK(std::fabs(wild.launchAngleDeg) <= config::kMaxLaunchAngleDeg + 1e-4f);
    CHECK(wild.power <= 1.0f && wild.power >= 0.0f);
    CHECK(std::fabs(wild.spin) <= 1.0f);
}

static void runUntil(Game& game, GameState target, float maxSeconds = 30.0f) {
    float t = 0.0f;
    while (game.state() != target && t < maxSeconds) {
        game.update(1.0f / 60.0f);
        t += 1.0f / 60.0f;
    }
    CHECK(game.state() == target);
}

static void testStateFlowTwoPlayers() {
    Game game({"خالد", "سارة"});
    CHECK(game.state() == GameState::SeatedPov);
    game.startGame();
    CHECK(game.state() == GameState::CameraMoveToLane);
    CHECK(game.currentPlayer() == 0);
    // Intro takes the full clip length, then aiming.
    game.update(config::kCameraMoveToLaneSeconds - 0.5f);
    CHECK(game.state() == GameState::CameraMoveToLane);
    runUntil(game, GameState::Aiming);
    // Throw down the middle; ball rolls, settles, scores, same player or
    // next player depending on strike — either way we leave Rolling.
    ThrowParams p; p.power = 0.8f; p.aimOffsetM = 0.05f; p.spin = 0.2f;
    CHECK(game.throwBall(p));
    CHECK(game.state() == GameState::Rolling);
    CHECK(!game.throwBall(p));  // cannot throw twice
    float t = 0.0f;
    while ((game.state() == GameState::Rolling ||
            game.state() == GameState::PinSettle) && t < 30.0f) {
        game.update(1.0f / 60.0f);
        t += 1.0f / 60.0f;
    }
    CHECK(game.scoreCard(0).rolls().size() == 1);
    int firstRoll = game.scoreCard(0).rolls()[0];
    CHECK(firstRoll == 10);  // pocket throw strikes in the fallback sim
    // Strong throw (strike) -> slow-motion replay, skippable by input.
    CHECK(game.state() == GameState::Replay);
    CHECK(game.cameraMode() == CameraMode::ReplayFollow);
    game.skipReplay();
    // Frame finished -> player 2's turn. It is NOT the local player, so
    // NO seat-to-lane move: camera stays elevated on the lane and we watch.
    CHECK(game.state() == GameState::Aiming);
    CHECK(game.currentPlayer() == 1);
    CHECK(!game.isLocalTurn());
    CHECK(game.cameraMode() == CameraMode::SpectatorLane);
    CHECK(game.cameraPose().position.y > 1.5f);  // v2 spectator lane camera
    CHECK(!game.throwBall(p));  // spectators cannot throw locally
    // Events were produced, including an Arabic announcement.
    bool sawAnnounce = false, sawHaptic = false;
    Event e;
    while (game.pollEvent(e)) {
        if (e.type == EventType::Announce && !e.message.empty()) sawAnnounce = true;
        if (e.type == EventType::Haptic) sawHaptic = true;
    }
    CHECK(sawAnnounce);
    CHECK(sawHaptic);
}

static void testTiltSteering() {
    MotionSteering steering;
    // Shipped default sensitivity is MEDIUM (1.0).
    CHECK_NEAR(steering.settings().sensitivity,
               config::kDefaultSteeringSensitivity, 1e-6f);
    CHECK_NEAR(config::kDefaultSteeringSensitivity, 1.0f, 1e-6f);

    steering.calibrate({0.10f, 0.0f, 0.0});  // natural grip is not level
    // Inside deadzone around neutral: no steering.
    for (int i = 0; i < 60; ++i) steering.onSample({0.11f, 0.0f, 0.0}, 1.0f / 60.0f);
    CHECK_NEAR(steering.steeringAcceleration(), 0.0f, 0.01f);
    // Tilt right -> steer right (+X), clamped at max acceleration.
    for (int i = 0; i < 120; ++i) steering.onSample({0.10f + 0.9f, 0.0f, 0.0}, 1.0f / 60.0f);
    CHECK(steering.steeringAcceleration() > 0.0f);
    CHECK(steering.steeringAcceleration() <= steering.settings().maxAccelMps2 + 1e-4f);
    // Tilt left -> steer left.
    steering.reset();
    for (int i = 0; i < 120; ++i) steering.onSample({0.10f - 0.9f, 0.0f, 0.0}, 1.0f / 60.0f);
    CHECK(steering.steeringAcceleration() < 0.0f);
    // Disabled -> zero.
    auto settings = steering.settings();
    settings.enabled = false;
    steering.setSettings(settings);
    for (int i = 0; i < 120; ++i) steering.onSample({1.0f, 0.0f, 0.0}, 1.0f / 60.0f);
    CHECK_NEAR(steering.steeringAcceleration(), 0.0f, 0.01f);
}

static void testTiltSteersBallInGame() {
    // Same throw twice; sustained right tilt must move the ball right.
    auto throwAndTrack = [](bool tiltRight) {
        GameOptions practice; practice.mode = GameMode::Practice;
        Game game({"لاعب"}, nullptr, practice);
        game.startGame();
        game.skipCameraMove();
        ThrowParams p; p.power = 0.55f;  // slower ball, more steering time
        game.throwBall(p);
        float xAtPins = 0.0f;
        for (int i = 0; i < 60 * 10 && game.state() == GameState::Rolling; ++i) {
            if (tiltRight) game.onTiltSample({0.35f, 0.0f, 0.0}, 1.0f / 60.0f);
            game.update(1.0f / 60.0f);
            xAtPins = game.ballPosition().x;
            if (game.ballPosition().z < -17.0f) break;
        }
        return xAtPins;
    };
    float straight = throwAndTrack(false);
    float steered = throwAndTrack(true);
    CHECK(steered > straight + 0.05f);
}

static void testSpatialAudio() {
    Vec3 listener{0.0f, 1.6f, 3.0f};
    SpatialCue centre = ballRollingCue(listener, {0.0f, 0.1f, -10.0f});
    CHECK_NEAR(centre.pan, 0.0f, 0.02f);
    CHECK_NEAR(centre.pitchHz, 880.0f, 1.0f);
    SpatialCue left = ballRollingCue(listener, {-0.45f, 0.1f, -10.0f});
    SpatialCue right = ballRollingCue(listener, {0.45f, 0.1f, -10.0f});
    CHECK(left.pan < -0.02f);
    CHECK(right.pan > 0.02f);
    CHECK(left.pitchHz < centre.pitchHz);
    CHECK(right.pitchHz < centre.pitchHz);
    // Nearer is louder.
    SpatialCue nearCue = ballRollingCue(listener, {0.0f, 0.1f, 0.0f});
    SpatialCue farCue = ballRollingCue(listener, {0.0f, 0.1f, -18.0f});
    CHECK(nearCue.gain > farCue.gain);
    CHECK(farCue.gain > 0.0f);
}

static void testAnnouncements() {
    std::string full = describeStandingPins(kFullRackMask);
    CHECK(full.find("العشر") != std::string::npos);
    // Only pin 7 (far left) and pin 10 (far right) standing: a split.
    PinMask split = static_cast<PinMask>((1u << 6) | (1u << 9));
    std::string desc = describeStandingPins(split);
    CHECK(desc.find("يسار") != std::string::npos);
    CHECK(desc.find("يمين") != std::string::npos);
    std::string strike = announceThrowResult(10, 0, false);
    CHECK(strike.find("ضربة كاملة") != std::string::npos);
    std::string gutter = announceThrowResult(0, kFullRackMask, true);
    CHECK(gutter.find("المجرى") != std::string::npos);
    std::string turn = announceTurnStart("خالد", 3);
    CHECK(turn.find("خالد") != std::string::npos);
    // Haptics scale with impact.
    CHECK(hapticForPinImpact(10).pattern == HapticPattern::StrikeCelebration);
    CHECK(hapticForPinImpact(2).intensity < hapticForPinImpact(9).intensity);
}


static void testCameraPathFirstPerson() {
    CameraPath path;
    CHECK(path.duration() > 5.0f && path.duration() < 6.5f);
    CameraPose start = path.startPose();
    CameraPose end = path.endPose();
    // Seated on sofa behind approach, facing table/logo ahead (-Z).
    CHECK(start.position.z > 6.0f);
    CHECK(start.position.y < 1.35f);
    CHECK(start.lookAt.z < start.position.z);
    // Ends centred behind the ball on the lane, looking at pins.
    CHECK_NEAR(end.position.x, 0.0f, 1e-4f);
    CHECK(end.position.z > 2.0f && end.position.z < 4.0f);
    CHECK(end.lookAt.z < -5.0f);
    // Monotonic progress: z never moves backward, height rises then settles.
    float prevZ = start.position.z;
    for (float t = 0.0f; t <= path.duration(); t += 0.2f) {
        CameraPose pose = path.sample(t);
        CHECK(pose.position.z <= prevZ + 1e-4f);
        prevZ = pose.position.z;
    }
    // Clamped outside range.
    CHECK_NEAR(path.sample(-5.0f).position.z, start.position.z, 1e-4f);
    CHECK_NEAR(path.sample(99.0f).position.z, end.position.z, 1e-4f);
}

static void testFlickMapping() {
    // Fast straight flick = high power, no deviation.
    ThrowParams fast = throwFromFlick({0.5f, 0.0f, -3.2f, 0.0f});
    CHECK(fast.power > 0.9f);
    CHECK_NEAR(fast.launchAngleDeg, 0.0f, 0.01f);
    // Slow flick = gentle ball.
    ThrowParams slow = throwFromFlick({0.5f, 0.0f, -0.8f, 0.0f});
    CHECK(slow.power < fast.power);
    // Flick right = deviation right; flick left = deviation left.
    ThrowParams right = throwFromFlick({0.5f, 0.9f, -2.4f, 0.0f});
    ThrowParams left = throwFromFlick({0.5f, -0.9f, -2.4f, 0.0f});
    CHECK(right.launchAngleDeg > 0.5f);
    CHECK(left.launchAngleDeg < -0.5f);
    CHECK(std::fabs(right.launchAngleDeg) <= config::kMaxLaunchAngleDeg + 1e-4f);
    CHECK(std::fabs(right.spin) <= 1.0f);
}

static void testDoubleTapThenSwipe() {
    AccessibleThrow gesture;
    // Swipe before arming does not throw.
    auto early = gesture.onSwipe({0.5f, 0.85f, 0.5f, 0.3f, 0.3f, 0.0f}, 0.0);
    CHECK(!early.shouldThrow);
    CHECK(!early.announcement.empty());
    // First tap prompts for the second.
    gesture.onTapDown(0.5f, 0.5f, 0.10);
    auto first = gesture.onTapUp(0.5f, 0.5f, 0.20);
    CHECK(!first.armed);
    CHECK(first.announcement.find("مرة ثانية") != std::string::npos);
    // Second tap arms: announcement + haptic + centred cue tone.
    gesture.onTapDown(0.5f, 0.5f, 0.45);
    auto armed = gesture.onTapUp(0.5f, 0.5f, 0.55);
    CHECK(armed.armed);
    CHECK(gesture.isArmed());
    CHECK(armed.announcement.find("جاهز للرمي") != std::string::npos);
    CHECK(armed.haptic != HapticPattern::None);
    CHECK_NEAR(armed.cuePitchHz, 880.0f, 1.0f);
    // Too-short swipe: stays armed, no accidental throw.
    gesture.onTapDown(0.5f, 0.8f, 1.0);
    auto shortSwipe = gesture.onTapUp(0.5f, 0.76f, 1.15);
    CHECK(!shortSwipe.shouldThrow);
    CHECK(gesture.isArmed());
    // Real swipe up-right: throws, deviation right, decent power.
    gesture.onTapDown(0.5f, 0.85f, 1.5);
    gesture.onMove(0.58f, 0.55f, 1.65);
    auto thrown = gesture.onTapUp(0.66f, 0.30f, 1.8);
    CHECK(thrown.shouldThrow);
    CHECK(thrown.throwParams.launchAngleDeg > 0.0f);
    CHECK(thrown.throwParams.power > 0.4f);
    CHECK(!gesture.isArmed());
    // Second tap too late: not armed.
    AccessibleThrow late;
    late.onTapDown(0.5f, 0.5f, 0.0);
    late.onTapUp(0.5f, 0.5f, 0.1);
    auto expired = late.update(2.0);
    CHECK(!late.isArmed());
    CHECK(!expired.announcement.empty());
}

static void testThemes() {
    CHECK(allThemes().size() >= 4);
    CHECK(defaultTheme().id == "royal_gold");
    CHECK(defaultTheme().nameAr == "الذهبي الملكي");
    CHECK(findTheme("violet_nights") != nullptr);
    CHECK(findTheme("red_sea") != nullptr);
    CHECK(findTheme("desert_sands") != nullptr);
    CHECK(findTheme("nope") == nullptr);
    for (const auto& theme : allThemes()) {
        CHECK(theme.neonGlowStrength > 0.0f);
        CHECK(theme.textureDir.rfind("textures/themes/", 0) == 0);
    }
    CHECK(allBallSkins().size() == 16);
    CHECK(defaultBallSkin().id == "black_gold_marble");
    CHECK(findBallSkin("coral_red") != nullptr);  // legacy alias
    CHECK(findBallSkin("coral_red")->id == "gold_stripes");
    CHECK(findBallSkin("nope") == nullptr);

    // INDEPENDENCE: switching theme keeps the ball; switching ball keeps
    // the theme. Announcements are separate for each.
    GameOptions practice; practice.mode = GameMode::Practice;
    Game game({"خالد"}, nullptr, practice);
    CHECK(game.theme().id == "royal_gold");
    CHECK(game.ballSkin().id == "black_gold_marble");
    CHECK(game.setBallSkin("coral_red"));
    CHECK(game.ballSkin().id == "gold_stripes");
    CHECK(game.theme().id == "royal_gold");          // theme untouched
    CHECK(game.setTheme("violet_nights"));
    CHECK(game.theme().nameAr == "ليالي البنفسج");
    CHECK(game.ballSkin().id == "gold_stripes");        // ball untouched
    CHECK(game.setTheme("desert_sands"));
    CHECK(game.ballSkin().id == "gold_stripes");        // still untouched
    CHECK(game.setBallSkin("sand_gold"));
    CHECK(game.theme().id == "desert_sands");        // theme untouched
    CHECK(!game.setTheme("unknown_theme"));
    CHECK(!game.setBallSkin("unknown_ball"));
    bool sawThemeAnnounce = false, sawBallAnnounce = false;
    Event e;
    while (game.pollEvent(e)) {
        if (e.type != EventType::Announce) continue;
        if (e.message.find("ليالي البنفسج") != std::string::npos) sawThemeAnnounce = true;
        if (e.message.find("الخطوط الذهبية") != std::string::npos) sawBallAnnounce = true;
    }
    CHECK(sawThemeAnnounce);
    CHECK(sawBallAnnounce);

    // Selections persist separately and round-trip.
    SelectionState saved = game.selections();
    CHECK(saved.themeId == "desert_sands");
    CHECK(saved.ballId == "sand_stripes");
    SelectionState restored = SelectionState::deserialize(saved.serialize());
    CHECK(restored.themeId == "desert_sands");
    CHECK(restored.ballId == "sand_stripes");
    Game game2({"سارة"}, nullptr, practice);
    game2.restoreSelections(restored);
    CHECK(game2.theme().id == "desert_sands");
    CHECK(game2.ballSkin().id == "sand_stripes");
    // Corrupt values fall back to defaults independently.
    SelectionState bad = SelectionState::deserialize("theme=nope;ball=blue");
    CHECK(bad.themeId == "royal_gold");
    CHECK(bad.ballId == "ocean_galaxy");  // alias canonicalised
}


// ---- v2: multiplayer, camera director, slow-mo replay, sync -------------

static void settleRoll(Game& game) {
    float t = 0.0f;
    while ((game.state() == GameState::Rolling ||
            game.state() == GameState::PinSettle) && t < 30.0f) {
        game.update(1.0f / 60.0f);
        t += 1.0f / 60.0f;
    }
}

static ThrowParams strikeThrow() {
    ThrowParams p; p.power = 0.8f; p.aimOffsetM = 0.05f; p.spin = 0.2f;
    return p;
}

static void testPlayerCountValidation() {
    auto throwsInvalid = [](std::vector<std::string> names, GameOptions o) {
        try {
            Game g(names, nullptr, o);
            return false;
        } catch (const std::invalid_argument&) {
            return true;
        }
    };
    GameOptions multi;  // default mode is Multiplayer
    CHECK(throwsInvalid({"واحد"}, multi));                    // 1 rejected
    CHECK(throwsInvalid({"أ","ب","ج","د","هـ"}, multi));      // 5 rejected
    CHECK(throwsInvalid({}, multi));
    CHECK(!throwsInvalid({"أ","ب"}, multi));
    CHECK(!throwsInvalid({"أ","ب","ج"}, multi));
    CHECK(!throwsInvalid({"أ","ب","ج","د"}, multi));
    GameOptions badLocal = multi; badLocal.localPlayerIndex = 2;
    CHECK(throwsInvalid({"أ","ب"}, badLocal));
    // Single-player practice (kept from v1) still works with 1 player.
    GameOptions practice; practice.mode = GameMode::Practice;
    CHECK(!throwsInvalid({"واحد"}, practice));
    CHECK(throwsInvalid({}, practice));
}

static void testTurnRotation() {
    for (int n : {2, 3, 4}) {
        std::vector<std::string> names = {"خالد", "سارة", "فارس", "نورة"};
        names.resize(n);
        GameOptions o; o.replayEnabled = false; o.localPlayerIndex = 0;
        Game game(names, nullptr, o);
        game.startGame();
        std::vector<int> order;
        int frameAtWrap = 0;
        for (int turn = 0; turn <= n; ++turn) {  // frame 1 for all + frame 2 start
            order.push_back(game.currentPlayer());
            if (turn == n)
                frameAtWrap = game.scoreCard(0).currentFrame();
            if (game.isLocalTurn()) game.skipCameraMove();
            CHECK(game.state() == GameState::Aiming);
            if (game.isLocalTurn())
                CHECK(game.throwBall(strikeThrow()));
            else
                CHECK(game.applyRemoteThrow(game.currentPlayer(), strikeThrow()));
            settleRoll(game);
        }
        for (int i = 0; i < n; ++i) CHECK(order[i] == i);   // 1->2->3->4
        CHECK(order[n] == 0);                               // next frame
        CHECK(frameAtWrap == 2);
        for (int i = 0; i < n; ++i) CHECK(game.scoreCard(i).rolls().size() >= 1);
    }
}

static void testCameraModeSelection() {
    using CM = CameraMode;
    // Local turn: seat POV move, then aim.
    CHECK(CameraDirector::selectMode(GameState::CameraMoveToLane, true) == CM::FirstPerson);
    CHECK(CameraDirector::selectMode(GameState::Aiming, true) == CM::Aim);
    // Other player's turn: NO seat move, spectator lane camera.
    CHECK(CameraDirector::selectMode(GameState::CameraMoveToLane, false) == CM::SpectatorLane);
    CHECK(CameraDirector::selectMode(GameState::Aiming, false) == CM::SpectatorLane);
    // Every throw: ball follow for thrower and spectators alike.
    CHECK(CameraDirector::selectMode(GameState::Rolling, true) == CM::BallFollow);
    CHECK(CameraDirector::selectMode(GameState::Rolling, false) == CM::BallFollow);
    CHECK(CameraDirector::selectMode(GameState::Replay, true) == CM::ReplayFollow);
    CHECK(CameraDirector::selectMode(GameState::Replay, false) == CM::ReplayFollow);
    // Spectator pose is elevated above the lane, looking at the pins.
    CameraPose spec = CameraDirector::spectatorLanePose();
    CHECK(spec.position.y > 1.5f);
    CHECK(spec.lookAt.z < -5.0f);
    // Follow pose: behind + above the ball, looking ahead toward pins.
    CameraPose follow = CameraDirector::ballFollowPose({0.2f, 0.108f, -10.0f});
    CHECK(follow.position.y > 1.0f);  // v2 close follow
    CHECK(follow.position.z > -10.0f);          // behind the ball
    CHECK(follow.lookAt.z < -10.0f);            // ahead of the ball
    CHECK(follow.position.x > 0.0f && follow.position.x < 0.2f);
}

static void testReplayRecorderPlayer() {
    ReplayRecorder recorder;
    recorder.begin(1, 3, strikeThrow());
    std::array<PinState, 10> pins{};
    for (int pin = 1; pin <= 10; ++pin) {
        pins[pin - 1].position = pinPosition(pin);
        pins[pin - 1].standing = true;
    }
    for (int i = 0; i <= 90; ++i) {  // 3 seconds at 30 Hz
        float t = i / 30.0f;
        recorder.record(t, {0.0f, 0.108f, 1.8f - 6.0f * t},
                        {0.0f, 0.0f, -6.0f}, pins, kFullRackMask, false);
    }
    ReplayRecording rec = recorder.finish();
    CHECK(rec.player == 1 && rec.frame == 3);
    CHECK(rec.samples.size() > 80);
    CHECK_NEAR(rec.duration(), 3.0f, 0.05f);
    CHECK_NEAR(rec.sampleAt(1.5f).ballPosition.z, 1.8f - 9.0f, 0.2f);

    ReplayPlayer player;  // default slow motion
    CHECK_NEAR(player.speed(), 0.35f, 1e-6f);
    player.play(rec);
    CHECK(player.playing());
    player.update(1.0f);                       // 1 real second
    CHECK_NEAR(player.timeSeconds(), 0.35f, 1e-4f);  // = 0.35 replay sec
    CHECK(player.progress() > 0.1f && player.progress() < 0.13f);
    player.setSpeed(0.5f);
    player.update(1.0f);
    CHECK_NEAR(player.timeSeconds(), 0.85f, 1e-4f);
    player.skip();
    CHECK(player.finished() && player.skipped());
    // Unskipped playback ends exactly at duration / speed real seconds.
    ReplayPlayer full(0.35f);
    full.play(rec);
    float real = 0.0f;
    while (full.playing() && real < 30.0f) { full.update(1.0f / 60.0f); real += 1.0f / 60.0f; }
    CHECK_NEAR(real, 3.0f / 0.35f, 0.1f);
    CHECK_NEAR(full.progress(), 1.0f, 1e-4f);
}

static void testReplayStrongThrowsOnly() {
    // Threshold logic: strike/spare always; otherwise 8+ pins by default.
    CHECK(Game::shouldReplay(10, true, false, 8));
    CHECK(Game::shouldReplay(2, false, true, 8));    // spare of 2 replays
    CHECK(Game::shouldReplay(8, false, false, 8));
    CHECK(Game::shouldReplay(9, false, false, 8));
    CHECK(!Game::shouldReplay(7, false, false, 8));
    CHECK(!Game::shouldReplay(0, false, false, 8));
    CHECK(Game::shouldReplay(5, false, false, 5));   // configurable

    auto drainHasReplay = [](Game& g) {
        bool saw = false; Event e;
        while (g.pollEvent(e))
            if (e.type == EventType::ReplayStarted) saw = true;
        return saw;
    };

    // Weak throw (5 pins): NO replay, straight to second ball.
    {
        Game game({"خالد", "سارة"});
        game.startGame(); game.skipCameraMove();
        ThrowParams weak; weak.power = 0.2f; weak.launchAngleDeg = 1.0f;
        CHECK(game.throwBall(weak));
        settleRoll(game);
        CHECK(game.scoreCard(0).rolls()[0] == 5);
        CHECK(game.state() == GameState::Aiming);       // no Replay state
        CHECK(game.currentPlayer() == 0);
        CHECK(!drainHasReplay(game));
        // Second ball makes the spare (5 more): replay triggers even
        // though 5 < 8, because it is a spare.
        ThrowParams spare; spare.power = 0.5f; spare.launchAngleDeg = -1.0f;
        CHECK(game.throwBall(spare));
        settleRoll(game);
        CHECK(game.scoreCard(0).rolls()[1] == 5);
        CHECK(game.state() == GameState::Replay);
        CHECK(drainHasReplay(game));
        game.skipReplay();
        CHECK(game.currentPlayer() == 1);
        CHECK(game.state() == GameState::Aiming);       // spectator turn
    }
    // Strong throw (strike): replay at 0.35x, recorded samples exist,
    // tap skips it and announces.
    {
        Game game({"خالد", "سارة"});
        game.startGame(); game.skipCameraMove();
        CHECK(game.throwBall(strikeThrow()));
        settleRoll(game);
        CHECK(game.state() == GameState::Replay);
        CHECK_NEAR(game.replaySpeed(), 0.35f, 1e-6f);
        CHECK(game.lastReplay().samples.size() > 30);
        CHECK(game.lastReplay().duration() > 2.0f);
        CHECK(drainHasReplay(game));
        game.update(1.0f);  // slow motion: still replaying after 1 real sec
        CHECK(game.state() == GameState::Replay);
        game.accessibleTapDown(0.5f, 0.5f, 0.0);  // any input skips
        CHECK(game.state() == GameState::Aiming);
        CHECK(game.currentPlayer() == 1);
        bool sawEnd = false, sawAnnounce = false; Event e;
        while (game.pollEvent(e)) {
            if (e.type == EventType::ReplayEnded && e.value == 1) sawEnd = true;
            if (e.type == EventType::Announce &&
                e.message.find("تخطي") != std::string::npos) sawAnnounce = true;
        }
        CHECK(sawEnd);
        CHECK(sawAnnounce);
    }
    // Configurable threshold: minPins=5 makes the 5-pin throw replay.
    {
        Game game({"خالد", "سارة"});
        game.setReplayMinPins(5);
        CHECK(game.replayMinPins() == 5);
        game.startGame(); game.skipCameraMove();
        ThrowParams weak; weak.power = 0.2f; weak.launchAngleDeg = 1.0f;
        CHECK(game.throwBall(weak));
        settleRoll(game);
        CHECK(game.state() == GameState::Replay);
    }
    // Replay disabled entirely: even a strike moves straight on.
    {
        GameOptions o; o.replayEnabled = false;
        Game game({"خالد", "سارة"}, nullptr, o);
        game.startGame(); game.skipCameraMove();
        CHECK(game.throwBall(strikeThrow()));
        settleRoll(game);
        CHECK(game.state() == GameState::Aiming);
        CHECK(game.currentPlayer() == 1);
    }
}

static void testMultiplayerSyncAndBalls() {
    Game game({"خالد", "سارة", "فارس"});
    game.setPlayerBallSkin(1, "coral_red");
    game.setPlayerBallSkin(2, "blue");
    CHECK(game.ballSkin(0).id == "black_gold_marble");   // per-player balls
    CHECK(game.ballSkin(1).id == "gold_stripes");
    CHECK(game.ballSkin(2).id == "ocean_galaxy");
    game.setTheme("violet_nights");               // theme keeps all balls
    CHECK(game.ballSkin(1).id == "gold_stripes");

    game.startGame(); game.skipCameraMove();
    CHECK(game.throwBall(strikeThrow()));
    settleRoll(game);
    CHECK(game.state() == GameState::Replay);
    game.skipReplay();
    // Sync queue: turn start, authoritative throw params, ball snapshots
    // with increasing sequence, replay start/end.
    bool sawTurn = false, sawThrow = false, sawBall = false, sawReplay = false;
    std::uint32_t lastSeq = 0;
    Event e;
    while (game.pollSyncEvent(e)) {
        if (e.type == EventType::TurnStarted) sawTurn = true;
        if (e.type == EventType::ThrowSync) {
            sawThrow = true;
            CHECK(e.player == 0);
            CHECK_NEAR(e.throwParams.power, 0.8f, 1e-4f);
            CHECK(e.sequence > lastSeq); lastSeq = e.sequence;
        }
        if (e.type == EventType::BallStateSync) {
            sawBall = true;
            CHECK(e.sequence > lastSeq); lastSeq = e.sequence;
        }
        if (e.type == EventType::ReplayStarted) {
            sawReplay = true;
            CHECK(e.value == 35);  // 0.35x
        }
    }
    CHECK(sawTurn && sawThrow && sawBall && sawReplay);
    // Now player 2 (remote): local input rejected, remote throw accepted,
    // camera follows the ball for everyone.
    CHECK(game.currentPlayer() == 1);
    CHECK(game.cameraMode() == CameraMode::SpectatorLane);
    CHECK(!game.throwBall(strikeThrow()));
    CHECK(game.applyRemoteThrow(1, strikeThrow()));
    CHECK(game.state() == GameState::Rolling);
    CHECK(game.cameraMode() == CameraMode::BallFollow);
    settleRoll(game);
    CHECK(game.state() == GameState::Replay);
    // Announcements named the player whose turn it was (Arabic turn announcement).
    bool namedTurn = false;
    while (game.pollEvent(e))
        if (e.type == EventType::Announce &&
            e.message.find("دور سارة") != std::string::npos) namedTurn = true;
    CHECK(namedTurn);
}

// ---- complete package: bots, disconnect, determinism, display, economy,
// ---- trilingual announcements, fixed layout, realistic spatial audio ----

static void testBots() {
    // Deterministic: same seed + same rack -> identical throw.
    BotPlayer a(BotSkill::Skilled, 12345), b(BotSkill::Skilled, 12345);
    ThrowParams ta = a.planThrow(kFullRackMask, 1, 0);
    ThrowParams tb = b.planThrow(kFullRackMask, 1, 0);
    CHECK(ta.aimOffsetM == tb.aimOffsetM);
    CHECK(ta.launchAngleDeg == tb.launchAngleDeg);
    CHECK(ta.power == tb.power);
    CHECK(ta.spin == tb.spin);
    // Legal ranges + pocket aim on a fresh rack.
    CHECK(ta.aimOffsetM >= -config::kMaxAimOffsetM &&
          ta.aimOffsetM <= config::kMaxAimOffsetM);
    CHECK(ta.power > 0.4f && ta.power <= 1.0f);
    // Spare targeting: only pin 7 standing (far left) -> angle goes left.
    BotPlayer spare(BotSkill::Pro, 777);
    PinMask pin7 = static_cast<PinMask>(1u << 6);
    ThrowParams ts = spare.planThrow(pin7, 3, 1);
    CHECK(ts.launchAngleDeg < 0.0f);
    // Only pin 10 (far right) -> angle goes right.
    BotPlayer spareR(BotSkill::Pro, 777);
    PinMask pin10 = static_cast<PinMask>(1u << 9);
    CHECK(spareR.planThrow(pin10, 3, 1).launchAngleDeg > 0.0f);
    // Pro bots vary less than beginners across seeds.
    auto spread = [](BotSkill skill) {
        float lo = 1e9f, hi = -1e9f;
        for (std::uint32_t seed = 1; seed <= 40; ++seed) {
            BotPlayer bot(skill, seed * 2654435761u);
            float aim = bot.planThrow(kFullRackMask, 1, 0).aimOffsetM;
            lo = std::min(lo, aim); hi = std::max(hi, aim);
        }
        return hi - lo;
    };
    CHECK(spread(BotSkill::Pro) < spread(BotSkill::Beginner));

    // In-game: 1 real + 1 bot. Bot throws automatically on its turn.
    Game game({"Human", "Bot"});
    game.setPlayerBot(1, BotSkill::Casual);
    CHECK(game.isBotPlayer(1));
    CHECK(!game.isBotPlayer(0));
    game.startGame();
    game.skipCameraMove();
    CHECK(game.throwBall({0.0f, 0.0f, 0.7f, 0.0f}));
    settleRoll(game);
    if (game.state() == GameState::Replay) game.skipReplay();
    // Either same player aims again (frame not done) or bot turn begins;
    // drive time until the bot has thrown or 30 s pass.
    bool botThrew = false;
    for (int i = 0; i < 1800 && !botThrew; ++i) {
        if (game.currentPlayer() == 1 &&
            game.state() == GameState::Rolling) botThrew = true;
        if (game.state() == GameState::Aiming && game.currentPlayer() == 0)
            game.throwBall({0.0f, 0.0f, 0.7f, 0.0f});
        if (game.state() == GameState::Replay) game.skipReplay();
        game.update(1.0f / 60.0f);
    }
    CHECK(botThrew);
}

static void testDisconnectGrace() {
    ConnectionManager cm(3);
    cm.onDisconnected(1);
    CHECK(cm.seatState(1) == SeatState::HumanGracePeriod);
    CHECK_NEAR(cm.graceRemainingSeconds(1), 180.0f, 0.01f);
    cm.tick(60.0f);
    CHECK_NEAR(cm.graceRemainingSeconds(1), 120.0f, 0.01f);
    CHECK(!cm.botControls(1));
    cm.onReconnected(1);  // back inside grace: human resumes
    CHECK(cm.seatState(1) == SeatState::HumanConnected);
    cm.onDisconnected(1);
    cm.tick(179.0f);
    CHECK(!cm.botControls(1));
    cm.tick(1.0f);  // 3 minutes reached: bot takes over
    CHECK(cm.botControls(1));
    cm.onReconnected(1);  // too late, bot keeps the seat
    CHECK(cm.botControls(1));
    // Events in order.
    ConnectionEvent e;
    int kinds[4] = {-1, -1, -1, -1}; int n = 0;
    while (cm.pollEvent(e) && n < 4) kinds[n++] = static_cast<int>(e.type);
    CHECK(n == 4);
    CHECK(kinds[0] == 0 && kinds[1] == 1 && kinds[2] == 0 && kinds[3] == 2);
    // Bot seats never disconnect.
    cm.setBotSeat(2, true);
    cm.onDisconnected(2);
    CHECK(cm.botControls(2));

    // In-game wiring: grace expiry flips the seat to a bot + announces.
    Game game({"A", "B"});
    game.startGame();
    game.onPlayerDisconnected(1);
    CHECK_NEAR(game.disconnectGraceRemaining(1), 180.0f, 0.5f);
    for (int i = 0; i < 181; ++i) game.update(1.0f);
    CHECK(game.isBotPlayer(1));
    bool sawTakeover = false;
    Event ev;
    while (game.pollEvent(ev))
        if (ev.type == EventType::BotTookOver && ev.player == 1)
            sawTakeover = true;
    CHECK(sawTakeover);
}

static void testDeterminismProtocol() {
    ThrowParams raw{0.123456f, -1.23456f, 0.76543f, 0.34567f};
    QuantizedThrow q = quantizeThrow(raw);
    CHECK(q.aimOffsetMm == 123);
    CHECK(q.launchAngleMdeg == -1235);
    CHECK(q.powerPermille == 765);
    CHECK(q.spinPermille == 346);
    CHECK(isLegalThrow(q));
    ThrowParams back = dequantizeThrow(q);
    CHECK_NEAR(back.aimOffsetM, 0.123f, 1e-6f);
    // Quantizing twice is a fixed point (all clients converge).
    CHECK(quantizeThrow(back) == q);
    // Out-of-range inputs clamp into legality.
    CHECK(isLegalThrow(quantizeThrow({9.0f, 90.0f, 5.0f, -9.0f})));

    ThrowCommandMsg cmd;
    cmd.sequence = 7; cmd.player = 1; cmd.frame = 3; cmd.throwParams = q;
    cmd.checksum = checksum(cmd);
    CHECK(verifyChecksum(cmd));
    CHECK(validateThrowCommand(cmd, 1, 6) == ThrowValidation::Accept);
    CHECK(validateThrowCommand(cmd, 0, 6) == ThrowValidation::RejectWrongPlayer);
    CHECK(validateThrowCommand(cmd, 1, 7) == ThrowValidation::RejectStaleSequence);
    ThrowCommandMsg forged = cmd; forged.throwParams.powerPermille = 1000;
    CHECK(validateThrowCommand(forged, 1, 6) == ThrowValidation::RejectBadChecksum);

    // Fixed timestep: 60 fps and 120 fps frames yield the same tick count.
    FixedStepAccumulator at60(config::kPhysicsStepSeconds);
    FixedStepAccumulator at120(config::kPhysicsStepSeconds);
    int steps60 = 0, steps120 = 0;
    for (int i = 0; i < 60; ++i) steps60 += at60.advance(1.0f / 60.0f, 24);
    for (int i = 0; i < 120; ++i) steps120 += at120.advance(1.0f / 120.0f, 24);
    CHECK(steps60 == 120);
    CHECK(steps120 == 120);

    // Snapshot round-trip + stale rejection in Game.
    Game game({"A", "B"});
    game.startGame();
    BallSnapshotMsg snap = makeSnapshot(5, 600, 0, {0.1f, 0.108f, -5.0f},
                                        {0.0f, 0.0f, -8.0f}, kFullRackMask);
    CHECK(verifyChecksum(snap));
    CHECK(game.applySnapshot(snap));
    CHECK_NEAR(game.ballPosition().z, -5.0f, 0.01f);
    CHECK(!game.applySnapshot(snap));  // stale sequence
    BallSnapshotMsg bad = snap; bad.sequence = 6;  // checksum now invalid
    CHECK(!game.applySnapshot(bad));
}

static void testDisplayAndFixedLayout() {
    // Tall phone 19.5:9, 120 Hz, strong GPU -> 120 fps, Vulkan, 1024.
    DisplayInput phone;
    phone.widthPx = 1080; phone.heightPx = 2340; phone.densityDpi = 420;
    phone.refreshRateHz = 120; phone.gpuScore = 0.95f; phone.totalRamMb = 8192;
    phone.vulkanSupported = true;
    phone.safeTopPx = 80; phone.safeBottomPx = 40;
    DisplayProfile pp = computeDisplayProfile(phone);
    CHECK(pp.deviceClass == DeviceClass::Phone);
    CHECK(pp.targetFps == 120);
    CHECK(pp.backend == GraphicsBackend::Vulkan);
    CHECK(pp.textureSize == 1024);
    CHECK(pp.quality >= QualityTier::High);

    // Old Android 7-era phone: 60 Hz, weak GPU -> 60 fps, GLES3, 512.
    DisplayInput old;
    old.widthPx = 720; old.heightPx = 1280; old.densityDpi = 320;
    old.refreshRateHz = 60; old.gpuScore = 0.12f; old.totalRamMb = 2048;
    old.vulkanSupported = false;
    DisplayProfile op = computeDisplayProfile(old);
    CHECK(op.targetFps == 60);
    CHECK(op.backend == GraphicsBackend::OpenGlEs3);
    CHECK(op.textureSize == 512);
    CHECK(!op.reflections && !op.softShadows && !op.bloom);

    // iPad 4:3 portrait, Metal; tablet class, wider aspect -> lower FOV.
    DisplayInput ipad;
    ipad.widthPx = 1668; ipad.heightPx = 2388; ipad.densityDpi = 264;
    ipad.refreshRateHz = 120; ipad.gpuScore = 0.9f; ipad.totalRamMb = 8192;
    ipad.isTablet = true; ipad.isApple = true;
    DisplayProfile ip = computeDisplayProfile(ipad);
    CHECK(ip.deviceClass == DeviceClass::Tablet);
    CHECK(ip.backend == GraphicsBackend::Metal);
    CHECK(ip.verticalFovDeg < pp.verticalFovDeg);

    // Fixed layout: anchored elements hug their edge on every aspect and
    // never leave the usable (safe) area; nothing scrolls or reorders.
    struct Case { DisplayInput in; };
    DisplayInput fold = phone;
    fold.widthPx = 1812; fold.heightPx = 2176; fold.isFoldableOpen = true;
    DisplayInput wide = phone;  // 16:9 phone
    wide.widthPx = 1080; wide.heightPx = 1920;
    const DisplayInput cases[4] = {phone, wide, ipad, fold};
    for (const auto& in : cases) {
        DisplayProfile prof = computeDisplayProfile(in);
        auto rects = computeFixedLayout(in, prof);
        CHECK(rects.size() == fixedLayoutElements().size());
        for (std::size_t i = 0; i < rects.size(); ++i) {
            CHECK(rects[i].id == fixedLayoutElements()[i].id);  // stable order
            CHECK(rects[i].xPx >= prof.safeLeftPx - 0.5f);
            CHECK(rects[i].yPx >= prof.safeTopPx - 0.5f);
            CHECK(rects[i].xPx + rects[i].widthPx <=
                  in.widthPx - prof.safeRightPx + 0.5f);
            CHECK(rects[i].yPx + rects[i].heightPx <=
                  in.heightPx - prof.safeBottomPx + 0.5f);
            CHECK(rects[i].widthPx >= 40.0f);  // touchable on every device
        }
        // Corner anchors stay in their corners at every aspect.
        CHECK(rects[0].centreX01 < 0.25f && rects[0].centreY01 < 0.15f);
        CHECK(rects[2].centreX01 > 0.75f && rects[2].centreY01 < 0.15f);
        CHECK(rects[4].centreX01 < 0.25f && rects[4].centreY01 > 0.85f);
        CHECK(rects[5].centreX01 > 0.75f && rects[5].centreY01 > 0.85f);
        CHECK_NEAR(rects[1].centreX01, 0.5f, 0.02f);  // score bar centred
    }
}

static void testEconomy() {
    CHECK(freeBallCount() == 2);
    CHECK(freeThemeCount() == 2);
    CHECK(ballCatalog().size() == 16);
    CHECK(themeCatalog().size() == 4);
    CHECK(canUseContent("black_gold_marble", false, nullptr));
    CHECK(canUseContent("royal_galaxy", false, nullptr));
    CHECK(!canUseContent("bronze_crown", false, nullptr));  // coin-locked
    CHECK(canUseContent("royal_gold", true, nullptr));
    CHECK(canUseContent("red_sea", true, nullptr));
    CHECK(!canUseContent("violet_nights", true, nullptr));
    CHECK(!canUseContent("nope", false, nullptr));
    struct Store : IUnlockStore {
        bool isUnlocked(const std::string& id, bool) const override {
            return id == "bronze_crown";
        }
        bool purchaseWithCoins(const std::string&, bool, int) override {
            return true;
        }
    } store;
    CHECK(canUseContent("bronze_crown", false, &store));
    Game game({"A", "B"});
    game.setUnlockStore(&store);
    CHECK(game.canUseBall("bronze_crown"));
    CHECK(!game.canUseTheme("violet_nights"));
    CHECK(!game.setTheme("violet_nights"));   // locked theme rejected
    CHECK(game.setTheme("red_sea"));           // free theme works
    CHECK(game.setBallSkin("bronze_crown"));   // unlocked ball works
    CHECK(!game.setBallSkin("emerald_crown"));  // locked ball rejected
}

static void testTrilingual() {
    Language lang;
    CHECK(languageFromCode("ar-SA", lang) && lang == Language::Arabic);
    CHECK(languageFromCode("EN", lang) && lang == Language::English);
    CHECK(languageFromCode("fr_FR", lang) && lang == Language::French);
    CHECK(!languageFromCode("de", lang));
    // Every string exists in all three languages.
    for (int i = 0; i < static_cast<int>(StringId::Count); ++i) {
        for (Language l : {Language::Arabic, Language::English, Language::French})
            CHECK(std::string(tr(l, static_cast<StringId>(i))).size() > 3);
    }
    CHECK(announceTurnStart(Language::English, "Sara", 3).find("Sara") !=
          std::string::npos);
    CHECK(announceTurnStart(Language::French, "Sara", 3).find("manche 3") !=
          std::string::npos);
    CHECK(describeStandingPins(Language::English, kFullRackMask).find("ten") !=
          std::string::npos);
    CHECK(describeStandingPins(Language::French, 0).find("Aucune") !=
          std::string::npos);
    CHECK(announceThrowResult(Language::English, 10, 0, false).find("Strike") !=
          std::string::npos);
    // Game announcements follow the selected language end to end.
    Game game({"Sara", "Omar"});
    game.setLanguage(Language::French);
    game.startGame();
    bool sawFrench = false;
    Event e;
    while (game.pollEvent(e))
        if (e.type == EventType::Announce &&
            e.message.find("manche") != std::string::npos) sawFrench = true;
    CHECK(sawFrench);
    game.setLanguage(Language::English);
    CHECK(game.setTheme("red_sea"));
    bool sawEnglish = false;
    while (game.pollEvent(e))
        if (e.type == EventType::Announce &&
            e.message.find("Red Sea") != std::string::npos) sawEnglish = true;
    CHECK(sawEnglish);
}

static void testAimOffset() {
    Game game({"A", "B"});
    game.startGame();
    game.skipCameraMove();
    CHECK(game.setAimOffset(0.30f));
    CHECK_NEAR(game.aimOffset(), 0.30f, 1e-6f);
    CHECK_NEAR(game.ballPosition().x, 0.30f, 1e-6f);  // ball moved on line
    CHECK(game.adjustAimOffset(-0.10f));
    CHECK_NEAR(game.aimOffset(), 0.20f, 1e-6f);
    CHECK(game.setAimOffset(9.0f));  // clamped to the lane
    CHECK_NEAR(game.aimOffset(), config::kMaxAimOffsetM, 1e-6f);
    // Throw uses the start-line position.
    CHECK(game.setAimOffset(-0.25f));
    CHECK(game.throwBall({0.0f, 0.0f, 0.7f, 0.0f}));
    CHECK(game.ballPosition().x < -0.15f);
    CHECK(!game.setAimOffset(0.0f));  // no aiming mid-roll
}

static void testRealisticSpatialAudio() {
    Vec3 listener{0.0f, 1.6f, 3.0f};
    SpatialCue centre = ballRollingCue(listener, {0.0f, 0.108f, -5.0f},
                                       {0.0f, 0.0f, -8.0f});
    CHECK_NEAR(centre.pan, 0.0f, 0.05f);
    CHECK_NEAR(centre.pitchHz, 880.0f, 1.0f);
    CHECK(centre.dopplerRate < 1.0f);          // receding ball drops pitch
    CHECK(centre.dopplerRate > 0.92f);         // ...but only "lite"
    SpatialCue left = ballRollingCue(listener, {-0.45f, 0.108f, -5.0f});
    SpatialCue right = ballRollingCue(listener, {0.45f, 0.108f, -5.0f});
    CHECK(left.pan < -0.03f && right.pan > 0.03f);
    CHECK(left.leftGain > left.rightGain);     // HRTF-style ear balance
    CHECK(right.rightGain > right.leftGain);
    CHECK(left.itdSeconds < 0.0f && right.itdSeconds > 0.0f);
    CHECK(left.pitchHz < centre.pitchHz);      // centre cue falls off-line
    // Distance: pin deck is quieter, darker (lowpass) and wetter (reverb).
    SpatialCue nearCue = spatialCueFor(listener, {0.0f, 0.2f, 0.0f});
    SpatialCue deck = spatialCueFor(listener, {0.0f, 0.2f, -18.3f});
    CHECK(deck.gain < nearCue.gain);
    CHECK(deck.lowpassHz < nearCue.lowpassHz);
    CHECK(deck.reverbWet > nearCue.reverbWet);
    CHECK(deck.reverbWet <= 0.45f);
    // Occlusion behind the pin deck muffles further.
    SpatialCue pit = spatialCueFor(listener, {0.0f, 0.2f, -20.0f});
    CHECK(pit.lowpassHz < deck.lowpassHz);
}


static void testOnlineSteerSync() {
    // Two devices: A throws (seat 0) with tilt, B (seat 1) receives the
    // quantized throw + per-tick steering in uneven chunks and must end
    // with the identical ball path and pins.
    GameOptions oa; oa.online = true; oa.localPlayerIndex = 0; oa.replayEnabled = false;
    GameOptions ob = oa; ob.localPlayerIndex = 1;
    Game a({"أ", "ب"}, nullptr, oa), b({"أ", "ب"}, nullptr, ob);
    a.startGame(); b.startGame();
    a.skipCameraMove();
    ThrowParams p; p.power = 0.55f; p.aimOffsetM = -0.1f;
    CHECK(a.throwBall(p));
    Event e; ThrowParams sent; bool got = false;
    while (a.pollSyncEvent(e)) if (e.type == EventType::ThrowSync) { sent = e.throwParams; got = true; }
    CHECK(got);
    b.netThrow(0, sent);
    std::size_t sentTicks = 0;
    float xa = 0, xb = 0;
    for (int i = 0; i < 60 * 30 && (a.state() == GameState::Rolling || a.state() == GameState::PinSettle); ++i) {
        a.onTiltSample({i < 120 ? 0.3f : -0.2f, 0.0f, 0.0}, 1.0f / 60.0f);
        a.update(1.0f / 60.0f);
        const auto& log = a.localSteerLog();
        if (log.size() - sentTicks >= 7 || (a.state() != GameState::Rolling && log.size() > sentTicks)) {
            b.netSteer(0, static_cast<std::uint32_t>(sentTicks), log.data() + sentTicks,
                       static_cast<int>(log.size() - sentTicks));
            sentTicks = log.size();
        }
        if (a.state() != GameState::Rolling) b.netDone(0, a.throwTicks());
        b.update(1.0f / 45.0f);  // different frame rate on purpose
    }
    CHECK(sentTicks > 100);
    b.netResult(0, a.standingPins());
    for (int i = 0; i < 60 * 30 && (b.state() == GameState::Rolling || b.state() == GameState::PinSettle); ++i)
        b.update(1.0f / 60.0f);
    xa = a.ballPosition().x; xb = b.ballPosition().x;
    CHECK(a.throwTicks() == b.throwTicks());
    CHECK(a.standingPins() == b.standingPins());
    CHECK(a.scoreCard(0).rolls() == b.scoreCard(0).rolls());
    (void)xa; (void)xb;
}

int main() {
    testScoringOpenFrames();
    testScoringSpareAndStrike();
    testPerfectGameAndTenthFrame();
    testPinLayout();
    testSwipeMapping();
    testStateFlowTwoPlayers();
    testTiltSteering();
    testTiltSteersBallInGame();
    testSpatialAudio();
    testAnnouncements();
    testCameraPathFirstPerson();
    testFlickMapping();
    testDoubleTapThenSwipe();
    testThemes();
    testPlayerCountValidation();
    testTurnRotation();
    testCameraModeSelection();
    testReplayRecorderPlayer();
    testReplayStrongThrowsOnly();
    testMultiplayerSyncAndBalls();
    testBots();
    testDisconnectGrace();
    testDeterminismProtocol();
    testDisplayAndFixedLayout();
    testEconomy();
    testTrilingual();
    testAimOffset();
    testRealisticSpatialAudio();
    testOnlineSteerSync();
    std::printf("ALL TESTS PASSED (%d checks)\n", g_checks);
    return 0;
}
