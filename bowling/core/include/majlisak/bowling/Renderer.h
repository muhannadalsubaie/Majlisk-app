#pragma once
#include "CameraPath.h"
#include "DisplayProfile.h"
#include "Theme.h"
#include "Types.h"
#include <array>
#include <string>

namespace majlisak::bowling {

enum class CameraMode : int {
    Intro = 0,     // first-person seated POV: table + cups, logo ahead
    FirstPerson,   // explicit pose from CameraPath (turn intro / aiming)
    Aim,           // behind the player on the approach, portrait
    BallFollow,    // chase the ball down the lane (every throw, everyone)
    PinDeck,       // close on the pins for the settle moment
    SpectatorLane, // other player's turn: elevated behind/above the lane
    ReplayFollow   // slow-motion replay, following the recorded ball
};

// Rendering boundary. adapters/filament implements this with Filament+gltfio;
// the core never includes Filament headers.
class IRenderer {
public:
    virtual ~IRenderer() = default;
    virtual bool loadScene(const std::string& glbPath) = 0;
    virtual void playAnimation(const std::string& clip, bool loop) = 0;
    virtual void setCameraMode(CameraMode mode) = 0;
    // Ball selection is INDEPENDENT of theme (see Theme.h).
    virtual void applyBallSkin(const BallSkinDef& skin) = 0;
    // Apply a complete HALL theme: swap lane/wall/sofa/carpet/trim/score/
    // neon materials, neon colour+glow, lighting. Must NOT touch the ball.
    virtual void applyTheme(const Theme& theme) = 0;
    // First-person camera pose from the core CameraPath. There is no
    // visible player character or hand in gameplay.
    virtual void applyCameraPose(const CameraPose& pose) = 0;
    // Hide the GLB player/guest character nodes (superseded by first-person).
    virtual void setPlayerVisible(bool visible) = 0;
    // Called every frame while Rolling/PinSettle so the visual ball and pins
    // follow physics. Pin transforms come from the physics adapter in the
    // real build; the mask alone is enough for show/hide in simple builds.
    virtual void syncBall(const Vec3& position) = 0;
    virtual void syncPins(PinMask standing) = 0;
    // Full pin transforms (live physics or replay samples). Default no-op
    // for simple renderers that only show/hide by mask.
    virtual void syncPinStates(const std::array<PinState, 10>& pins) { (void)pins; }
    virtual void render(float dtSeconds) = 0;
    // Adaptive FOV/quality for the fixed portrait layout (default no-op).
    virtual void applyDisplayProfile(const DisplayProfile& profile) {
        (void)profile;
    }
};

}  // namespace majlisak::bowling
