#pragma once
#include "CameraPath.h"
#include "Renderer.h"
#include "Types.h"

namespace majlisak::bowling {

// Decides what the camera does for every viewer, every moment:
//
//  * LOCAL player's turn  -> first-person seat-to-lane move (coffee table +
//    Majlisak logo -> rise -> approach, ball centred, no hand/person).
//  * OTHER players' turns -> NO seat move. Camera stays on the lane,
//    elevated behind/above it, so everyone watches the live throw in full.
//  * EVERY throw (local or other, live or replay) -> ball-follow camera
//    from a distance above the lane, smoothed, looking ahead toward the
//    pins. Portrait FOV (config::kCameraVerticalFovDeg).
class CameraDirector {
public:
    // Pure mode selection (unit-tested).
    static CameraMode selectMode(GameState state, bool isLocalTurn);

    // Spectator lane pose: elevated behind the approach, whole lane in frame.
    static CameraPose spectatorLanePose();
    // Aiming pose for the local player (end of the seat-to-lane path).
    CameraPose aimPose() const { return seatPath_.endPose(); }
    CameraPose seatedPose() const { return seatPath_.startPose(); }
    const CameraPath& seatPath() const { return seatPath_; }

    // Call every frame. ballPos is the live ball (or replay sample ball).
    CameraPose update(GameState state, bool isLocalTurn, float stateTime,
                      const Vec3& ballPos, float dtSeconds);
    CameraMode mode() const { return mode_; }
    CameraPose pose() const { return pose_; }
    void resetFollow() { followInit_ = false; }

    // Unsmoothed follow pose for a ball position (unit-tested geometry):
    // behind and above the ball, looking ahead of it toward the pins.
    static CameraPose ballFollowPose(const Vec3& ballPos);

private:
    CameraPath seatPath_;
    CameraMode mode_ = CameraMode::Intro;
    CameraPose pose_{};
    Vec3 smoothedBall_{0.0f, 0.108f, 1.8f};
    bool followInit_ = false;
};

}  // namespace majlisak::bowling
