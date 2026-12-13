// Filament renderer adapter - see header for integration notes.
#include "FilamentRenderer.h"

#ifdef MAJLISAK_WITH_FILAMENT
#include "majlisak/bowling/Config.h"
#include <filament/IndirectLight.h>
#include <filament/RenderableManager.h>
#include <filament/TransformManager.h>
#include <filament/Viewport.h>
#include <math/vec3.h>
#include <cmath>
#include <cstdio>
#include <fstream>
#include <vector>

namespace majlisak::bowling {
namespace cfg = config;

FilamentRenderer::FilamentRenderer(filament::Engine* engine, filament::View* view)
    : engine_(engine), view_(view) {
    scene_ = engine_->createScene();
    cameraEntity_ = utils::EntityManager::get().create();
    camera_ = engine_->createCamera(cameraEntity_);
    view_->setScene(scene_);
    view_->setCamera(camera_);

    // Bloom sells the gold neon (Majlisak signs, emissive strength 3.5 in the
    // GLB via KHR_materials_emissive_strength). Tune strength on device.
    filament::View::BloomOptions bloom;
    bloom.enabled = true;
    bloom.strength = 0.35f;
    view_->setBloomOptions(bloom);

    // INTEGRATE: build an IndirectLight from your IBL asset (e.g. a warm
    // interior environment) and setIntensity(cfg::kIblIntensity). Without
    // IBL the polished lane reflections will look flat. The GLB also carries
    // KHR_lights_punctual lights (warm key 45000 lux) loaded by gltfio.
}

FilamentRenderer::~FilamentRenderer() {
    // INTEGRATE: destroy asset_/scene_/camera_ through your engine's
    // teardown order (AssetLoader::destroy, Engine::destroy...).
}

bool FilamentRenderer::loadScene(const std::string& glbPath) {
    std::ifstream in(glbPath, std::ios::binary);
    if (!in) return false;
    std::vector<uint8_t> bytes((std::istreambuf_iterator<char>(in)),
                               std::istreambuf_iterator<char>());

    // INTEGRATE: material provider — gltfio needs a MaterialProvider; the
    // usual choice is gltfio::createMaterialGenerator(engine) or your
    // engine's ubershader provider. Ownership stays with your engine.
    // auto* provider = gltfio::createMaterialGenerator(engine_);
    // gltfio::AssetConfiguration config{engine_, provider};
    // auto* loader = gltfio::AssetLoader::create(config);
    // asset_ = loader->createAssetFromBinary(bytes.data(), bytes.size());
    // if (!asset_) return false;
    // gltfio::ResourceLoader resources({engine_, glbPath.c_str()});
    // resources.loadResources(asset_);
    // scene_->addEntities(asset_->getEntities(), asset_->getEntityCount());
    // animator_ = asset_->getAnimator();
    (void)bytes;
    std::fprintf(stderr, "[majlisak] INTEGRATE: wire gltfio AssetLoader here\n");
    return false;  // until the INTEGRATE block above is wired to your engine
}

void FilamentRenderer::playAnimation(const std::string& clip, bool loop) {
    clipLoop_ = loop;
    clipTime_ = 0.0f;
    activeClip_ = -1;
    if (!animator_) return;
    for (std::size_t i = 0; i < animator_->getAnimationCount(); ++i) {
        if (clip == animator_->getAnimationName(i)) {
            activeClip_ = static_cast<int>(i);
            break;
        }
    }
    // Gameplay is first-person: play "turn_intro_pov" (seat -> lane).
    // There is no visible character or hand to animate.
}

void FilamentRenderer::setCameraMode(CameraMode mode) { cameraMode_ = mode; }

void FilamentRenderer::applyBallSkin(const BallSkinDef& skin) {
    // INTEGRATE: swap ONLY the ball material. Texture set: skin.textureBase
    // + {baseColor,normal,roughness,metallic}.png, or the textures_512/
    // mirror when displayProfile_.textureSize == 512 (weak devices).
    // Ball selection is independent of theme; never touch hall materials.
    (void)skin;
}

void FilamentRenderer::applyTheme(const Theme& theme) {
    // INTEGRATE: swap material instances for every HALL surface using
    // theme.textureDir (+ textures_512/ mirror on Low tier) (lane, walls,
    // sofa leather, carpet, trim, score screen, neon), set neon emissive
    // colour/glow, IBL intensity and key-light colour/intensity. Do NOT
    // touch the ball material: ball selection is independent of theme.
    (void)theme;
}

void FilamentRenderer::applyCameraPose(const CameraPose& pose) {
    pose_ = pose;
    hasPose_ = true;
    cameraMode_ = CameraMode::FirstPerson;
}

void FilamentRenderer::setPlayerVisible(bool visible) {
    // INTEGRATE: find entities named player* / guest_* in the asset and
    // toggle RenderableManager visibility. Gameplay is first-person with
    // no visible character or hand, so this is called with false.
    (void)visible;
}

void FilamentRenderer::syncBall(const Vec3& position) {
    ballPos_ = position;
    // INTEGRATE: set the gameplay ball entity transform from physics.
    // Keep the hand ball (player_ball) hidden once Rolling starts.
}

void FilamentRenderer::syncPinStates(const std::array<PinState, 10>& pins) {
    // INTEGRATE: set each pin entity transform from position + tiltDeg /
    // fallDirectionDeg. Used live (Jolt bodies) and in slow-mo replay
    // (recorded samples) identically.
    (void)pins;
}

void FilamentRenderer::syncPins(PinMask standing) {
    // INTEGRATE: pin transforms come from Jolt bodies each frame; the mask
    // is for show/hide of fallen pins after settle (pinsetter sweep).
    (void)standing;
}

void FilamentRenderer::render(float dt) {
    // Animation playback.
    if (animator_ && activeClip_ >= 0) {
        clipTime_ += dt;
        float duration = animator_->getAnimationDuration(activeClip_);
        float t = clipLoop_ && duration > 0.0f
                      ? std::fmod(clipTime_, duration)
                      : std::min(clipTime_, duration);
        animator_->applyAnimation(activeClip_, t);
        animator_->updateBoneMatrices();
    }

    // Portrait camera: vertical FOV adapts to aspect (DisplayProfile) so
    // the lane framing is identical on phones, tablets and foldables.
    // The screen is FIXED: no scrolling; UI stays anchored (FixedLayout).
    const filament::Viewport& vp = view_->getViewport();
    float aspect = vp.height > 0 ? float(vp.width) / float(vp.height) : 0.5625f;
    float fov = displayProfile_.verticalFovDeg > 0.0f
                    ? displayProfile_.verticalFovDeg
                    : verticalFovForAspect(aspect);
    camera_->setProjection(fov, aspect, 0.05f, 80.0f);
    using filament::math::float3;
    switch (cameraMode_) {
        case CameraMode::Intro:
        case CameraMode::FirstPerson:
            if (hasPose_) {
                camera_->lookAt(float3{pose_.position.x, pose_.position.y, pose_.position.z},
                                float3{pose_.lookAt.x, pose_.lookAt.y, pose_.lookAt.z},
                                float3{0.0f, 1.0f, 0.0f});
            }
            break;
        case CameraMode::Aim:
            camera_->lookAt(float3{0.0f, 1.7f, 4.6f}, float3{0.0f, 0.25f, -10.0f},
                            float3{0.0f, 1.0f, 0.0f});
            break;
        case CameraMode::BallFollow: {
            float3 eye{ballPos_.x * 0.55f, 1.25f, ballPos_.z + 3.4f};
            float3 target{ballPos_.x, 0.15f, ballPos_.z - 6.0f};
            camera_->lookAt(eye, target, float3{0.0f, 1.0f, 0.0f});
            break;
        }
        case CameraMode::PinDeck:
            camera_->lookAt(float3{0.0f, 1.1f, -14.5f}, float3{0.0f, 0.25f, -18.6f},
                            float3{0.0f, 1.0f, 0.0f});
            break;
        case CameraMode::SpectatorLane:
            // Other player's turn: elevated above the lane, whole throw live.
            // (Core CameraDirector pose also arrives via applyCameraPose.)
            if (hasPose_) {
                camera_->lookAt(float3{pose_.position.x, pose_.position.y, pose_.position.z},
                                float3{pose_.lookAt.x, pose_.lookAt.y, pose_.lookAt.z},
                                float3{0.0f, 1.0f, 0.0f});
            }
            break;
        case CameraMode::ReplayFollow: {
            // Slow-motion replay follows the recorded ball from a distance.
            float3 eye{ballPos_.x * 0.55f, 3.1f, ballPos_.z + 6.8f};
            float3 target{ballPos_.x, 0.12f, ballPos_.z - 4.5f};
            camera_->lookAt(eye, target, float3{0.0f, 1.0f, 0.0f});
            break;
        }
    }
    // INTEGRATE: your engine's Renderer::render(swapChain, view) call.
}

void FilamentRenderer::applyDisplayProfile(const DisplayProfile& profile) {
    displayProfile_ = profile;
    // Quality tiers: weak devices drop bloom/reflections/soft shadows and
    // use 512 textures; strong devices run 120 fps with everything on.
    filament::View::BloomOptions bloom;
    bloom.enabled = profile.bloom;
    bloom.strength = 0.35f;
    view_->setBloomOptions(bloom);
    // INTEGRATE: view_->setShadowingEnabled(profile.softShadows);
    // INTEGRATE: dynamic resolution via view_->setDynamicResolutionOptions
    // with profile.renderScale; frame pacing to profile.targetFps in the
    // engine loop (120 only when supported, else 60).
}

}  // namespace majlisak::bowling
#endif  // MAJLISAK_WITH_FILAMENT
