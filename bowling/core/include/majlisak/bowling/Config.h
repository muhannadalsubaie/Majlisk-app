#pragma once
// Majlisak bowling - central constants.
// Values come from the scene asset (majlisak_hall.glb / SCENE.md / manifest.json).
// Coordinate system: metres, Y up, lane runs toward -Z, foul line at z = 0.
namespace majlisak::bowling::config {

// ---- Lane geometry (real bowling dimensions) ----
inline constexpr float kLaneWidthM        = 1.054f;
inline constexpr float kLaneHalfWidthM    = kLaneWidthM * 0.5f;
inline constexpr float kGutterWidthM      = 0.235f;
inline constexpr float kFoulLineZ         = 0.0f;
// v2 (2026-12-13): lane extended 18.288 -> 21.6 m for Bowling-King travel
// feel; at 7.6 m/s release the roll lasts ~3.15 s = usable tilt window.
inline constexpr float kLaneLengthM       = 21.6f;
inline constexpr float kHeadPinZ          = -21.6f;    // foul line -> pin 1
inline constexpr float kPinSpacingM       = 0.3048f;   // centre-to-centre
inline constexpr float kPinRowDepthM      = 0.264f;
inline constexpr float kPinDeckEndZ       = -22.95f;
inline constexpr float kApproachEndZ      = 4.8f;      // approach z = 0..4.8
inline constexpr float kLaneCentresX[3]   = {-1.62f, 0.0f, 1.62f};  // centre = playable

// ---- Ball & pins ----
inline constexpr float kBallRadiusM       = 0.108f;
inline constexpr float kBallMassKg        = 6.35f;     // 14 lb default
inline constexpr float kPinHeightM        = 0.381f;
inline constexpr float kPinMaxRadiusM     = 0.0605f;
inline constexpr float kPinMassKg         = 1.55f;
inline constexpr int   kPinCount          = 10;
inline constexpr int   kFrameCount        = 10;

// ---- Throw mapping ----
inline constexpr float kBallStartZ        = 1.8f;      // release point on approach
inline constexpr float kBallStartY        = kBallRadiusM;
inline constexpr float kMinBallSpeedMps   = 5.0f;
inline constexpr float kMaxBallSpeedMps   = 11.0f;
inline constexpr float kMaxAimOffsetM     = 0.42f;     // lateral start offset
inline constexpr float kMaxLaunchAngleDeg = 4.0f;
inline constexpr float kMaxSpinRadPerSec  = 28.0f;     // side roll at release

// Oil pattern: slick in the middle/front, drier at the back end and edges.
// Friction coefficients used by both the fallback sim and the Jolt adapter.
inline constexpr float kOilFrictionCentre = 0.04f;
inline constexpr float kOilFrictionEdge   = 0.12f;
inline constexpr float kDryFriction       = 0.22f;
inline constexpr float kOilEndZ           = -17.7f;    // scaled with 21.6 m lane

// Device-motion steering sensitivity is AUTOMATIC (no manual setting):
// fixed HIGH calibration (1.6) with deadzone + smoothing in MotionInput.
// Volume/effects levels come from the app settings (AudioLevels).
inline constexpr float kDefaultSteeringSensitivity = 1.6f;  // high (= kSteeringSensitivityHigh)
inline constexpr float kSteeringSensitivityLow     = 0.6f;
inline constexpr float kSteeringSensitivityHigh    = 1.6f;
inline constexpr float kMaxSteeringAccelMps2       = 0.45f;  // tuned in renderer v2
inline constexpr float kTiltWindowStartZ           = -2.0f;  // tilt active z in [-2,-19]
inline constexpr float kTiltWindowEndZ             = -19.0f;

// ---- Animation / state timing (seconds) ----
inline constexpr float kCameraMoveToLaneSeconds  = 5.6f;      // first-person camera path
inline constexpr float kSitIdleSeconds    = 2.0f;      // seated POV idle sway loop
inline constexpr float kPinSettleSeconds  = 1.4f;      // wait for pins to stop
inline constexpr float kRollTimeoutSeconds= 14.0f;     // safety net if physics stalls
inline constexpr float kPhysicsStepSeconds= 1.0f / 120.0f;  // fixed, fps-independent
inline constexpr float kDisconnectGraceSeconds = 180.0f;    // then bot takes over
inline constexpr float kBotThinkSecondsDefault = 1.8f;

// ---- Multiplayer / camera / replay ----
inline constexpr int   kMinPlayersMultiplayer = 2;
inline constexpr int   kMaxPlayers            = 4;
inline constexpr float kReplayDefaultSpeed    = 0.35f;  // slow motion
// Replay ONLY for strong throws: strike, spare, or >= this many pins.
inline constexpr int   kReplayMinPinsDefault  = 8;
inline constexpr float kReplaySampleSeconds   = 1.0f / 30.0f;
inline constexpr float kBallSyncSeconds       = 0.1f;   // live sync cadence
// CameraDirector v2: MY turn = table POV (cups foreground, neon far) ->
// rise 3D angle of lanes -> CLOSE behind centred ball to aim -> follow
// behind ball centred. SPECTATOR = no table intro, directly on the lanes.
inline constexpr float kSpectatorCameraHeightM = 1.8f;
inline constexpr float kSpectatorCameraZ       = 2.9f;
inline constexpr float kAimCameraBackM         = 1.95f;  // close behind ball
inline constexpr float kAimCameraHeightM       = 0.78f;
// Ball-follow camera (every throw, everyone): close behind, ball centred.
inline constexpr float kFollowCameraBackM        = 3.4f;
inline constexpr float kFollowCameraHeightM      = 1.18f;
inline constexpr float kFollowCameraMaxZ         = 2.9f;
inline constexpr float kFollowCameraLateralFactor= 0.78f;
inline constexpr float kFollowLookAheadM         = 4.5f;
inline constexpr float kFollowSmoothingSeconds   = 0.18f;

// ---- Look (from manifest.json) ----
inline constexpr float kCameraVerticalFovDeg = 58.0f;  // portrait
inline constexpr float kNeonGlowStrength     = 3.5f;   // emissive multiplier
inline constexpr float kScoreScreenGlow      = 1.2f;
// Neon gold #FFC766, score gold #FFCD69, wall dark #1A1512, gold trim #C9A227.
inline constexpr float kNeonColourRgb[3]     = {1.0f, 0.780f, 0.400f};
inline constexpr float kIblIntensity         = 12000.0f;
inline constexpr float kKeyLightLux          = 45000.0f;

}  // namespace majlisak::bowling::config

// ---- Quality tiers v2 (automatic by device; video rendered at max) ----
// Hero textures 2048 (lane/ball/pins), 4096 where visibly helps on flagship;
// standard 2048, weak devices 1024/512. IBL prefiltered cubemap reflections,
// clearcoat lane/ball, bloom+GTAO, SSR/DOF on high tier. 120 fps if the
// display supports it else 60, dynamic resolution scaling. Audio 48 kHz.
