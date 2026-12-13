#include "majlisak/bowling/Bridge.h"
#include "majlisak/bowling/Game.h"
#include <cstring>
#include <sstream>
#include <string>
#include <vector>

using namespace majlisak::bowling;

struct MajlisakGame {
    Game game;
    MajlisakGame(std::vector<std::string> names, GameOptions options)
        : game(std::move(names), nullptr, options) {}
};

static std::vector<std::string> parseNames(const char* csv) {
    std::vector<std::string> names;
    if (!csv) return names;
    std::stringstream ss(csv);
    std::string item;
    while (std::getline(ss, item, ','))
        if (!item.empty()) names.push_back(item);
    return names;
}
static MajlisakGame* makeGame(std::vector<std::string> names,
                              GameOptions options) {
    try {
        return new MajlisakGame(std::move(names), options);
    } catch (...) {
        return nullptr;  // invalid player count / local index
    }
}

extern "C" {

MajlisakGame* majlisak_create(const char* playerNamesCsv) {
    auto names = parseNames(playerNamesCsv);
    GameOptions options;
    options.mode = names.size() == 1 ? GameMode::Practice
                                     : GameMode::Multiplayer;
    options.localPlayerIndex = 0;
    return makeGame(std::move(names), options);
}
MajlisakGame* majlisak_create_multiplayer(const char* playerNamesCsv,
                                          int localPlayerIndex) {
    GameOptions options;
    options.mode = GameMode::Multiplayer;
    options.localPlayerIndex = localPlayerIndex;
    return makeGame(parseNames(playerNamesCsv), options);
}
int majlisak_player_count(MajlisakGame* g) { return g ? g->game.playerCount() : 0; }
int majlisak_local_player(MajlisakGame* g) { return g ? g->game.localPlayer() : -1; }
int majlisak_is_local_turn(MajlisakGame* g) {
    return (g && g->game.isLocalTurn()) ? 1 : 0;
}
int majlisak_camera_mode(MajlisakGame* g) {
    return g ? static_cast<int>(g->game.cameraMode()) : -1;
}
int majlisak_set_player_ball_skin(MajlisakGame* g, int player,
                                  const char* ballId) {
    return (g && ballId && g->game.setPlayerBallSkin(player, ballId)) ? 1 : 0;
}
void majlisak_set_replay_enabled(MajlisakGame* g, int enabled) {
    if (g) g->game.setReplayEnabled(enabled != 0);
}
void majlisak_set_replay_speed(MajlisakGame* g, float speed) {
    if (g) g->game.setReplaySpeed(speed);
}
void majlisak_skip_replay(MajlisakGame* g) { if (g) g->game.skipReplay(); }
void majlisak_set_replay_min_pins(MajlisakGame* g, int pins) {
    if (g) g->game.setReplayMinPins(pins);
}
int majlisak_poll_sync_event(MajlisakGame* g, int* type, int* player,
                             int* value, unsigned int* sequence,
                             float* throwOut, float* ballOut) {
    if (!g) return 0;
    Event e;
    if (!g->game.pollSyncEvent(e)) return 0;
    if (type) *type = static_cast<int>(e.type);
    if (player) *player = e.player;
    if (value) *value = e.value;
    if (sequence) *sequence = e.sequence;
    if (throwOut) {
        throwOut[0] = e.throwParams.aimOffsetM;
        throwOut[1] = e.throwParams.launchAngleDeg;
        throwOut[2] = e.throwParams.power;
        throwOut[3] = e.throwParams.spin;
    }
    if (ballOut) {
        ballOut[0] = e.ballPosition.x; ballOut[1] = e.ballPosition.y;
        ballOut[2] = e.ballPosition.z; ballOut[3] = e.ballVelocity.x;
        ballOut[4] = e.ballVelocity.y; ballOut[5] = e.ballVelocity.z;
    }
    return 1;
}
int majlisak_apply_remote_throw(MajlisakGame* g, int player, float aim,
                                float angle, float power, float spin) {
    if (!g) return 0;
    ThrowParams p;
    p.aimOffsetM = aim; p.launchAngleDeg = angle;
    p.power = power; p.spin = spin;
    return g->game.applyRemoteThrow(player, p) ? 1 : 0;
}
void majlisak_destroy(MajlisakGame* g) { delete g; }
void majlisak_start(MajlisakGame* g) { if (g) g->game.startGame(); }
void majlisak_update(MajlisakGame* g, float dt) { if (g) g->game.update(dt); }
void majlisak_skip_camera_move(MajlisakGame* g) { if (g) g->game.skipCameraMove(); }

int majlisak_swipe(MajlisakGame* g, float sx, float sy, float ex, float ey,
                   float duration, float curve) {
    if (!g) return 0;
    return g->game.throwFromSwipe({sx, sy, ex, ey, duration, curve}) ? 1 : 0;
}

void majlisak_tilt(MajlisakGame* g, float roll, float pitch, float dt) {
    if (g) g->game.onTiltSample({roll, pitch, 0.0}, dt);
}
void majlisak_calibrate_motion(MajlisakGame* g, float roll, float pitch) {
    if (g) g->game.calibrateMotion({roll, pitch, 0.0});
}
void majlisak_set_steering_sensitivity(MajlisakGame*, float) {
    // No-op by design: sensitivity is automatic (fixed medium calibration).
}
void majlisak_set_audio_cue_mode(MajlisakGame* g, int mode) {
    if (g) g->game.setAudioCueMode(static_cast<AudioCueMode>(mode));
}
int majlisak_set_ball_skin(MajlisakGame* g, const char* ballId) {
    return (g && ballId && g->game.setBallSkin(ballId)) ? 1 : 0;
}

int majlisak_set_theme(MajlisakGame* g, const char* themeId) {
    return (g && themeId && g->game.setTheme(themeId)) ? 1 : 0;
}
void majlisak_tap_down(MajlisakGame* g, float x, float y) {
    if (g) g->game.accessibleTapDown(x, y, 0.0);
}
void majlisak_tap_up(MajlisakGame* g, float x, float y) {
    if (g) g->game.accessibleTapUp(x, y, 0.0);
}
void majlisak_touch_move(MajlisakGame* g, float x, float y) {
    if (g) g->game.accessibleTouchMove(x, y, 0.0);
}
int majlisak_throw_armed(MajlisakGame* g) {
    return (g && g->game.throwArmed()) ? 1 : 0;
}
void majlisak_camera_pose(MajlisakGame* g, float* pos, float* look) {
    CameraPose pose = g ? g->game.cameraPose() : CameraPose{};
    if (pos) { pos[0]=pose.position.x; pos[1]=pose.position.y; pos[2]=pose.position.z; }
    if (look) { look[0]=pose.lookAt.x; look[1]=pose.lookAt.y; look[2]=pose.lookAt.z; }
}
int majlisak_state(MajlisakGame* g) { return g ? static_cast<int>(g->game.state()) : -1; }
int majlisak_current_player(MajlisakGame* g) { return g ? g->game.currentPlayer() : -1; }
int majlisak_running_total(MajlisakGame* g, int player) {
    if (!g || player < 0 || player >= g->game.playerCount()) return 0;
    return g->game.scoreCard(player).runningTotal();
}
int majlisak_standing_pins(MajlisakGame* g) { return g ? g->game.standingPins() : 0; }

void majlisak_ball_audio_cue(MajlisakGame* g, float* pan, float* gain, float* pitch) {
    SpatialCue cue = g ? g->game.ballAudioCue() : SpatialCue{};
    if (pan) *pan = cue.pan;
    if (gain) *gain = cue.gain;
    if (pitch) *pitch = cue.pitchHz;
}

int majlisak_poll_event(MajlisakGame* g, int* type, int* player, int* value,
                        char* messageOut, int messageCapacity) {
    if (!g) return 0;
    Event e;
    if (!g->game.pollEvent(e)) return 0;
    if (type) *type = static_cast<int>(e.type);
    if (player) *player = e.player;
    if (value) *value = e.value;
    if (messageOut && messageCapacity > 0) {
        std::strncpy(messageOut, e.message.c_str(),
                     static_cast<std::size_t>(messageCapacity - 1));
        messageOut[messageCapacity - 1] = '\0';
    }
    return 1;
}


void majlisak_set_language(MajlisakGame* g, int language) {
    if (g && language >= 0 && language <= 2)
        g->game.setLanguage(static_cast<Language>(language));
}
int majlisak_set_language_code(MajlisakGame* g, const char* code) {
    Language language;
    if (!g || !code || !languageFromCode(code, language)) return 0;
    g->game.setLanguage(language);
    return 1;
}
void majlisak_set_audio_levels(MajlisakGame* g, float master, float effects,
                               float music) {
    if (g) g->game.setAudioLevels({master, effects, music});
}
void majlisak_set_player_bot(MajlisakGame* g, int player, int skill) {
    if (g) g->game.setPlayerBot(player, static_cast<BotSkill>(
        skill < 0 ? 0 : skill > 3 ? 3 : skill));
}
void majlisak_set_player_human(MajlisakGame* g, int player) {
    if (g) g->game.setPlayerHuman(player);
}
int majlisak_is_bot_player(MajlisakGame* g, int player) {
    return (g && g->game.isBotPlayer(player)) ? 1 : 0;
}
void majlisak_player_disconnected(MajlisakGame* g, int player) {
    if (g) g->game.onPlayerDisconnected(player);
}
void majlisak_player_reconnected(MajlisakGame* g, int player) {
    if (g) g->game.onPlayerReconnected(player);
}
float majlisak_disconnect_grace_remaining(MajlisakGame* g, int player) {
    return g ? g->game.disconnectGraceRemaining(player) : 0.0f;
}
int majlisak_set_aim_offset(MajlisakGame* g, float aim) {
    return (g && g->game.setAimOffset(aim)) ? 1 : 0;
}
int majlisak_adjust_aim_offset(MajlisakGame* g, float delta) {
    return (g && g->game.adjustAimOffset(delta)) ? 1 : 0;
}
float majlisak_aim_offset(MajlisakGame* g) { return g ? g->game.aimOffset() : 0.0f; }
void majlisak_set_display(MajlisakGame* g, int w, int h, float dpi,
                          float refresh, float gpu, int ramMb, int tablet,
                          int foldable, int vulkan, int apple, int safeTop,
                          int safeBottom, int safeLeft, int safeRight,
                          float* out6) {
    if (!g) return;
    DisplayInput in;
    in.widthPx = w; in.heightPx = h; in.densityDpi = dpi;
    in.refreshRateHz = refresh; in.gpuScore = gpu; in.totalRamMb = ramMb;
    in.isTablet = tablet != 0; in.isFoldableOpen = foldable != 0;
    in.vulkanSupported = vulkan != 0; in.isApple = apple != 0;
    in.safeTopPx = safeTop; in.safeBottomPx = safeBottom;
    in.safeLeftPx = safeLeft; in.safeRightPx = safeRight;
    DisplayProfile profile = g->game.setDisplay(in);
    if (out6) {
        out6[0] = static_cast<float>(profile.targetFps);
        out6[1] = static_cast<float>(static_cast<int>(profile.quality));
        out6[2] = static_cast<float>(profile.textureSize);
        out6[3] = profile.verticalFovDeg;
        out6[4] = static_cast<float>(static_cast<int>(profile.backend));
        out6[5] = static_cast<float>(static_cast<int>(profile.deviceClass));
    }
}
int majlisak_content_is_free(const char* id, int isTheme) {
    const CatalogEntry* e = id ? findCatalogEntry(id, isTheme != 0) : nullptr;
    return (e && e->free) ? 1 : 0;
}
int majlisak_content_coin_price(const char* id, int isTheme) {
    const CatalogEntry* e = id ? findCatalogEntry(id, isTheme != 0) : nullptr;
    return e ? e->coinPrice : -1;
}
int majlisak_apply_snapshot(MajlisakGame* g, unsigned int sequence, int player,
                            const int* posMm, const int* velMm,
                            int standingMask, unsigned int checksumValue) {
    if (!g || !posMm || !velMm) return 0;
    BallSnapshotMsg msg;
    msg.sequence = sequence;
    msg.player = player;
    for (int i = 0; i < 3; ++i) {
        msg.posMm[i] = posMm[i];
        msg.velMmPerSec[i] = velMm[i];
    }
    msg.standing = static_cast<PinMask>(standingMask);
    msg.checksum = checksumValue;
    return g->game.applySnapshot(msg) ? 1 : 0;
}
void majlisak_ball_audio_cue_ex(MajlisakGame* g, float* out10) {
    if (!out10) return;
    SpatialCue cue = g ? g->game.ballAudioCue() : SpatialCue{};
    out10[0] = cue.pan; out10[1] = cue.gain; out10[2] = cue.pitchHz;
    out10[3] = cue.distanceM; out10[4] = cue.leftGain;
    out10[5] = cue.rightGain; out10[6] = cue.itdSeconds;
    out10[7] = cue.lowpassHz; out10[8] = cue.reverbWet;
    out10[9] = cue.dopplerRate;
}

}  // extern "C"
