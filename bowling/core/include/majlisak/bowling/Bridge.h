#pragma once
// C API surface for the Swift (iOS) and Kotlin/JNI (Android) bridges.
// Bridges stay thin: forward touch + motion samples in, drain events out
// (haptics, screen-reader announcements, spatial-audio cues).
#ifdef __cplusplus
extern "C" {
#endif

typedef struct MajlisakGame MajlisakGame;

// playerNamesCsv: UTF-8, comma-separated player names.
// 1 name = practice; 2-4 names = multiplayer (local player 0).
// Returns NULL for 0 or 5+ names.
MajlisakGame* majlisak_create(const char* playerNamesCsv);
// Multiplayer with explicit local player (2-4 players; NULL if invalid).
MajlisakGame* majlisak_create_multiplayer(const char* playerNamesCsv,
                                          int localPlayerIndex);
int majlisak_player_count(MajlisakGame* game);
int majlisak_local_player(MajlisakGame* game);
int majlisak_is_local_turn(MajlisakGame* game);
int majlisak_camera_mode(MajlisakGame* game);  // CameraMode as int
// Per-player ball (independent of theme and of other players).
int majlisak_set_player_ball_skin(MajlisakGame* game, int player,
                                  const char* ballId);
// Slow-motion replay after each throw (default on, 0.35x). Any tap/swipe
// during Replay also skips it.
void majlisak_set_replay_enabled(MajlisakGame* game, int enabled);
void majlisak_set_replay_speed(MajlisakGame* game, float speed);
// Strong-throw replay threshold: replay on strike/spare or >= pins (default 8).
void majlisak_set_replay_min_pins(MajlisakGame* game, int pins);
void majlisak_skip_replay(MajlisakGame* game);
// Multiplayer sync: apply a remote player's authoritative throw so every
// client watches the same throw live. Returns 1 if accepted.
int majlisak_apply_remote_throw(MajlisakGame* game, int player,
                                float aimOffsetM, float launchAngleDeg,
                                float power, float spin);
// Poll one sync event (ThrowSync/BallStateSync/ReplayStarted/...).
// Returns 1 if written. throwOut[4] = aim, angle, power, spin;
// ballOut[6] = position xyz + velocity xyz.
int majlisak_poll_sync_event(MajlisakGame* game, int* outType,
                             int* outPlayer, int* outValue,
                             unsigned int* outSequence, float* throwOut,
                             float* ballOut);
void majlisak_destroy(MajlisakGame* game);
void majlisak_start(MajlisakGame* game);
void majlisak_update(MajlisakGame* game, float dtSeconds);
void majlisak_skip_camera_move(MajlisakGame* game);

// Touch: normalised swipe (0..1 screen space) + duration + path curve.
int majlisak_swipe(MajlisakGame* game, float startX, float startY,
                   float endX, float endY, float durationSeconds, float curve);

// Device motion: call for every CoreMotion/SensorManager sample.
void majlisak_tilt(MajlisakGame* game, float rollRad, float pitchRad,
                   float dtSeconds);
void majlisak_calibrate_motion(MajlisakGame* game, float rollRad, float pitchRad);
// Deprecated no-op: tilt sensitivity is automatic (fixed medium).
void majlisak_set_steering_sensitivity(MajlisakGame* game, float sensitivity);
void majlisak_set_audio_cue_mode(MajlisakGame* game, int mode);  // 0/1
// Ball selection is independent of theme. 16 ids, e.g. black_gold_marble
// (free), royal_galaxy (free), gold_stripes, emerald_crown, ... Legacy
// v1/v2 ids still resolve. Coin-locked balls are rejected when an unlock
// store is attached in C++; the app checks its wallet before calling.
int majlisak_set_ball_skin(MajlisakGame* game, const char* ballId);
// Complete design theme by id ("royal_gold" default, "violet_nights",
// "red_sea", "desert_sands"). Returns 1 on success; announces in the selected language.
int majlisak_set_theme(MajlisakGame* game, const char* themeId);
// Accessible throw (blind players): DOUBLE-TAP arms, then SWIPE throws.
// Forward touch events in normalised screen space.
void majlisak_tap_down(MajlisakGame* game, float x, float y);
void majlisak_tap_up(MajlisakGame* game, float x, float y);
void majlisak_touch_move(MajlisakGame* game, float x, float y);
int majlisak_throw_armed(MajlisakGame* game);  // 1 after double-tap
// First-person camera pose (position + lookAt), for the renderer.
void majlisak_camera_pose(MajlisakGame* game, float* outPos3, float* outLook3);

int majlisak_state(MajlisakGame* game);            // GameState as int
int majlisak_current_player(MajlisakGame* game);
int majlisak_running_total(MajlisakGame* game, int player);
int majlisak_standing_pins(MajlisakGame* game);    // PinMask bits

// Spatial audio cue for the rolling ball; call each frame while rolling.
void majlisak_ball_audio_cue(MajlisakGame* game, float* outPan,
                             float* outGain, float* outPitchHz);

// Drain one event. Returns 1 if an event was written. messageOut receives a
// NUL-terminated UTF-8 announcement (may be empty for non-announce events).
int majlisak_poll_event(MajlisakGame* game, int* outType, int* outPlayer,
                        int* outValue, char* messageOut, int messageCapacity);


// ---- Complete-package additions -------------------------------------------
// Language: 0 Arabic, 1 English, 2 French (or "ar"/"en"/"fr" code).
void majlisak_set_language(MajlisakGame* game, int language);
int majlisak_set_language_code(MajlisakGame* game, const char* code);
// Audio levels from the app settings (0..1 each).
void majlisak_set_audio_levels(MajlisakGame* game, float master,
                               float effects, float music);
// Bots + disconnect grace (3 minutes, then bot takes over).
void majlisak_set_player_bot(MajlisakGame* game, int player, int skill);
void majlisak_set_player_human(MajlisakGame* game, int player);
int majlisak_is_bot_player(MajlisakGame* game, int player);
void majlisak_player_disconnected(MajlisakGame* game, int player);
void majlisak_player_reconnected(MajlisakGame* game, int player);
float majlisak_disconnect_grace_remaining(MajlisakGame* game, int player);
// Aim: move ball left/right on the start line before throwing (metres).
int majlisak_set_aim_offset(MajlisakGame* game, float aimOffsetM);
int majlisak_adjust_aim_offset(MajlisakGame* game, float deltaM);
float majlisak_aim_offset(MajlisakGame* game);
// Display: portrait fixed layout + quality. out[6] = targetFps, quality,
// textureSize, verticalFovDeg, backend, deviceClass.
void majlisak_set_display(MajlisakGame* game, int widthPx, int heightPx,
                          float densityDpi, float refreshRateHz,
                          float gpuScore, int totalRamMb, int isTablet,
                          int isFoldableOpen, int vulkanSupported,
                          int isApple, int safeTopPx, int safeBottomPx,
                          int safeLeftPx, int safeRightPx, float* out6);
// Economy query: 1 free/unlocked-by-default, 0 coin-locked or unknown.
// (Authoritative unlock state lives in the app wallet.)
int majlisak_content_is_free(const char* id, int isTheme);
int majlisak_content_coin_price(const char* id, int isTheme);
// Server snapshot correction. posMm/velMm are integer millimetres (wire).
int majlisak_apply_snapshot(MajlisakGame* game, unsigned int sequence,
                            int player, const int* posMm, const int* velMm,
                            int standingMask, unsigned int checksum);
// Extended spatial cue out[10]: pan, gain, pitchHz, distanceM, leftGain,
// rightGain, itdSeconds, lowpassHz, reverbWet, dopplerRate.
void majlisak_ball_audio_cue_ex(MajlisakGame* game, float* out10);

#ifdef __cplusplus
}
#endif
