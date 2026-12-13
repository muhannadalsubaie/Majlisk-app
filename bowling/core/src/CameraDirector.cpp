#include "majlisak/bowling/CameraDirector.h"
#include "majlisak/bowling/Config.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {
namespace cfg = config;

CameraMode CameraDirector::selectMode(GameState state, bool isLocalTurn) {
    switch (state) {
        case GameState::SeatedPov:
            return isLocalTurn ? CameraMode::Intro : CameraMode::SpectatorLane;
        case GameState::CameraMoveToLane:
            // Only the local player ever gets the seat-to-lane move; the
            // game never enters this state for other players, but if asked,
            // spectators stay on the lane.
            return isLocalTurn ? CameraMode::FirstPerson
                               : CameraMode::SpectatorLane;
        case GameState::Aiming:
            return isLocalTurn ? CameraMode::Aim : CameraMode::SpectatorLane;
        case GameState::Rolling:
            return CameraMode::BallFollow;      // everyone, every throw
        case GameState::PinSettle:
            return CameraMode::PinDeck;
        case GameState::Replay:
            return CameraMode::ReplayFollow;
        case GameState::Scoring:
            return CameraMode::PinDeck;
        case GameState::GameOver:
            return CameraMode::Intro;
    }
    return CameraMode::Intro;
}

CameraPose CameraDirector::spectatorLanePose() {
    // Elevated behind/above the approach: whole lane, pins and neon in a
    // portrait frame; the thrower is never shown as a character.
    return {{0.0f, cfg::kSpectatorCameraHeightM, cfg::kSpectatorCameraZ},
            {0.0f, 0.15f, -11.0f}};
}

CameraPose CameraDirector::ballFollowPose(const Vec3& ball) {
    // From a distance: behind and above the ball, drifting with it but
    // never past the pin deck; look ahead of the ball toward the pins so
    // the impact stays in frame.
    float camZ = std::min(ball.z + cfg::kFollowCameraBackM,
                          cfg::kFollowCameraMaxZ);
    camZ = std::max(camZ, cfg::kHeadPinZ + 3.2f);
    Vec3 pos{ball.x * cfg::kFollowCameraLateralFactor,
             cfg::kFollowCameraHeightM, camZ};
    Vec3 look{ball.x * 0.8f, 0.12f,
              std::max(ball.z - cfg::kFollowLookAheadM, cfg::kHeadPinZ)};
    return {pos, look};
}

CameraPose CameraDirector::update(GameState state, bool isLocalTurn,
                                  float stateTime, const Vec3& ballPos,
                                  float dtSeconds) {
    mode_ = selectMode(state, isLocalTurn);
    switch (mode_) {
        case CameraMode::Intro:
            pose_ = seatPath_.startPose();
            followInit_ = false;
            break;
        case CameraMode::FirstPerson:
            pose_ = seatPath_.sample(stateTime);
            followInit_ = false;
            break;
        case CameraMode::Aim:
            pose_ = seatPath_.endPose();
            followInit_ = false;
            break;
        case CameraMode::SpectatorLane:
            pose_ = spectatorLanePose();
            followInit_ = false;
            break;
        case CameraMode::BallFollow:
        case CameraMode::ReplayFollow: {
            if (!followInit_) {
                smoothedBall_ = ballPos;
                followInit_ = true;
            } else if (dtSeconds > 0.0f) {
                // Exponential smoothing: no jitter, no lag spikes.
                float a = 1.0f - std::exp(-dtSeconds /
                                          cfg::kFollowSmoothingSeconds);
                smoothedBall_.x += (ballPos.x - smoothedBall_.x) * a;
                smoothedBall_.y += (ballPos.y - smoothedBall_.y) * a;
                smoothedBall_.z += (ballPos.z - smoothedBall_.z) * a;
            }
            pose_ = ballFollowPose(smoothedBall_);
            break;
        }
        case CameraMode::PinDeck:
            pose_ = {{0.0f, 1.9f, cfg::kHeadPinZ + 4.6f},
                     {0.0f, 0.25f, cfg::kHeadPinZ - 0.4f}};
            break;
    }
    return pose_;
}

}  // namespace majlisak::bowling
