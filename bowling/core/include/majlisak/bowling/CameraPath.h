#pragma once
#include "Types.h"
#include <vector>

namespace majlisak::bowling {

struct CameraPose {
    Vec3 position;
    Vec3 lookAt;
};

struct CameraKeyframe {
    float timeSeconds;
    Vec3 position;
    Vec3 lookAt;
};

// First-person turn intro. NO visible character or hand: the camera itself
// is the player. It starts seated on the sofa facing the coffee table with
// cups and the Majlisak logo ahead, rises, moves around the table to the
// approach, and settles behind the ball centred on the lane, ready to aim.
// (This supersedes the GLB "turn_intro" character clip for gameplay; hide
// the player nodes in the renderer — see Filament adapter.)
class CameraPath {
public:
    CameraPath();  // default Majlisak seating -> lane path
    explicit CameraPath(std::vector<CameraKeyframe> keyframes);

    float duration() const { return keyframes_.back().timeSeconds; }
    // Eased pose at time t (clamped). Progress is monotonic in t.
    CameraPose sample(float timeSeconds) const;
    CameraPose startPose() const { return sample(0.0f); }
    CameraPose endPose() const { return sample(duration()); }

private:
    std::vector<CameraKeyframe> keyframes_;
};

}  // namespace majlisak::bowling
