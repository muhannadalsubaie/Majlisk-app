#pragma once
// Filament renderer adapter - INTEGRATION SKELETON.
// Compiled only with -DMAJLISAK_WITH_FILAMENT=ON and Filament headers/libs
// from your engine build. It was NOT compiled against Filament in the
// environment where this skeleton was written; expect small API adjustments
// for your Filament version. Integration points are marked INTEGRATE:.
#include "majlisak/bowling/DisplayProfile.h"
#include "majlisak/bowling/Renderer.h"

#ifdef MAJLISAK_WITH_FILAMENT
#include <filament/Camera.h>
#include <filament/Engine.h>
#include <filament/Scene.h>
#include <filament/View.h>
#include <gltfio/AssetLoader.h>
#include <gltfio/Animator.h>
#include <gltfio/FilamentAsset.h>
#include <gltfio/ResourceLoader.h>
#include <utils/Entity.h>
#include <memory>
#include <string>

namespace majlisak::bowling {

class FilamentRenderer final : public IRenderer {
public:
    // INTEGRATE: pass your engine's filament::Engine (created with Metal on
    // iOS, Vulkan/OpenGL ES on Android) and the View bound to your swapchain.
    FilamentRenderer(filament::Engine* engine, filament::View* view);
    ~FilamentRenderer() override;

    bool loadScene(const std::string& glbPath) override;
    void playAnimation(const std::string& clip, bool loop) override;
    void setCameraMode(CameraMode mode) override;
    void applyBallSkin(const BallSkinDef& skin) override;
    void applyTheme(const Theme& theme) override;
    void applyCameraPose(const CameraPose& pose) override;
    void setPlayerVisible(bool visible) override;
    void syncBall(const Vec3& position) override;
    void syncPins(PinMask standing) override;
    void syncPinStates(const std::array<PinState, 10>& pins) override;
    void render(float dtSeconds) override;
    // Adaptive fixed layout: FOV/quality from DisplayProfile; UI anchors
    // never move (FixedLayout.h). Backend: Metal iOS, Vulkan else GLES3.
    void applyDisplayProfile(const DisplayProfile& profile);

private:
    filament::Engine* engine_ = nullptr;   // not owned
    filament::View* view_ = nullptr;       // not owned
    filament::Scene* scene_ = nullptr;
    filament::Camera* camera_ = nullptr;
    utils::Entity cameraEntity_;
    gltfio::FilamentAsset* asset_ = nullptr;
    gltfio::Animator* animator_ = nullptr;
    int activeClip_ = -1;
    bool clipLoop_ = false;
    float clipTime_ = 0.0f;
    CameraMode cameraMode_ = CameraMode::FirstPerson;
    CameraPose pose_{};
    bool hasPose_ = false;
    Vec3 ballPos_{0.0f, 0.108f, 1.8f};
    DisplayProfile displayProfile_;
};

}  // namespace majlisak::bowling
#endif  // MAJLISAK_WITH_FILAMENT
