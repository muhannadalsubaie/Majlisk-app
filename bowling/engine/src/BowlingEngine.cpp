// «مجلسك» bowling runtime: Filament hall renderer + Jolt physics + Karim's
// game core, behind the C interface in bowling_engine.h.
//
// Look (lights, IBL, grading, camera moves) follows Karim's offline renderer
// (renderer/src/main.cpp) that produced the approved theme videos, adapted
// to real time and to phone GPUs with three quality tiers.
#include "bowling_engine.h"
#include "JoltPhysics.h"
#include "majlisak/bowling/Game.h"
#include "majlisak/bowling/Config.h"

#include <filament/Camera.h>
#include <filament/ColorGrading.h>
#include <filament/Engine.h>
#include <filament/IndirectLight.h>
#include <filament/LightManager.h>
#include <filament/MaterialInstance.h>
#include <filament/RenderableManager.h>
#include <filament/Renderer.h>
#include <filament/Scene.h>
#include <filament/Skybox.h>
#include <filament/SwapChain.h>
#include <filament/Texture.h>
#include <filament/TransformManager.h>
#include <filament/View.h>
#include <filament/Viewport.h>
#include <gltfio/AssetLoader.h>
#include <gltfio/FilamentAsset.h>
#include <gltfio/MaterialProvider.h>
#include <gltfio/ResourceLoader.h>
#include <gltfio/TextureProvider.h>
#include <gltfio/materials/uberarchive.h>
#include <ktxreader/Ktx2Reader.h>
#include <filament/TextureSampler.h>
#include <math/mat4.h>
#include <math/quat.h>
#include <math/vec3.h>
#include <utils/EntityManager.h>
#include <utils/NameComponentManager.h>

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <chrono>
#include <thread>
#include <deque>
#include <fstream>
#include <memory>
#include <sstream>
#include <string>
#include <vector>
#include <array>
#include <unordered_map>

using namespace filament;
using namespace filament::math;
namespace mb = majlisak::bowling;
namespace cfg = majlisak::bowling::config;
using bowling_engine::Contact;
using bowling_engine::JoltPhysics;

namespace {

float clampf(float v, float a, float b) { return std::max(a, std::min(b, v)); }
float smoothstep(float t) { t = clampf(t, 0, 1); return t * t * (3 - 2 * t); }
float3 lerp3(float3 a, float3 b, float t) { return a + (b - a) * t; }
float3 toF3(const mb::Vec3& v) { return {v.x, v.y, v.z}; }
float expSmooth(float dt, float tau) { return tau <= 0 ? 1.0f : 1.0f - std::exp(-dt / tau); }

// Critically damped spring (a film dolly): moves toward the target with
// continuous speed - no cuts, no jerks when the target jumps to a new shot.
// smooth = roughly the time to get there.
float3 smoothDamp(float3 cur, float3 target, float3& vel, float smooth, float dt) {
    smooth = std::max(0.0001f, smooth);
    const float omega = 2.0f / smooth;
    const float x = omega * dt;
    const float e = 1.0f / (1.0f + x + 0.48f * x * x + 0.235f * x * x * x);
    const float3 change = cur - target;
    const float3 temp = (vel + omega * change) * dt;
    vel = (vel - omega * temp) * e;
    return target + (change + temp) * e;
}

struct Key { float t; float3 pos; float3 look; };
// Catmull-Rom through the keys (a smooth crane move that keeps its speed
// through each key, instead of stopping at every one), eased at both ends.
static float3 catmull(float3 p0, float3 p1, float3 p2, float3 p3, float u) {
    const float u2 = u * u, u3 = u2 * u;
    return 0.5f * ((2.0f * p1) + (p2 - p0) * u + (2.0f * p0 - 5.0f * p1 + 4.0f * p2 - p3) * u2 + (3.0f * p1 - p0 - 3.0f * p2 + p3) * u3);
}
void sampleKeys(const std::vector<Key>& ks, float t, float3& pos, float3& look) {
    const float t0 = ks.front().t, t1 = ks.back().t;
    if (t <= t0) { pos = ks.front().pos; look = ks.front().look; return; }
    if (t >= t1) { pos = ks.back().pos; look = ks.back().look; return; }
    // ease the whole path in and out, then walk the spline
    const float span = std::max(1e-5f, t1 - t0);
    t = t0 + span * smoothstep((t - t0) / span);
    size_t i = 1;
    while (i < ks.size() - 1 && t > ks[i].t) i++;
    const float u = clampf((t - ks[i - 1].t) / std::max(1e-5f, ks[i].t - ks[i - 1].t), 0, 1);
    const Key& a = ks[i > 1 ? i - 2 : 0];
    const Key& b = ks[i - 1];
    const Key& c = ks[i];
    const Key& d = ks[std::min(i + 1, ks.size() - 1)];
    pos = catmull(a.pos, b.pos, c.pos, d.pos, u);
    look = catmull(a.look, b.look, c.look, d.look, u);
}

// Theme lighting presets (Karim's render_themes.sh values).
struct LightPreset {
    float3 warm, tint;
    float exposure, ibl;
    float3 envLow, envHigh, envNeon;
    float neon = 1.0f;  // sign brightness relative to kSignNeonStrength (bright halls need more to read)
    float3 sky = {0.012f, 0.016f, 0.035f};  // backdrop; it also shows through the gutter channels
    float backWash = 1.0f;  // lamp right at the back wall; a pale wall needs less so the sign reads
    float refl = 1.0f;      // brightness of the lights seen mirrored in the glossy lanes
    bool ssr = false;       // real screen-space mirror of pins, sign and lights in the lanes (top tier)
};
LightPreset presetFor(const std::string& id) {
    if (id == "violet")
        return {{0.92f, 0.80f, 1.0f}, {0.7f, 1.5f, 1.8f}, 1.0f, 26000.0f,
                {0.05f, 0.03f, 0.10f}, {0.10f, 0.06f, 0.20f}, {0.80f, 0.51f, 1.0f}, 1.0f, {0.022f, 0.010f, 0.040f}};
    if (id == "desert")
        return {{1.0f, 0.85f, 0.62f}, {1.7f, 0.7f, 0.4f}, 0.72f, 17000.0f,
                {0.09f, 0.05f, 0.03f}, {0.18f, 0.11f, 0.06f}, {1.0f, 0.62f, 0.32f}, 1.0f, {0.034f, 0.020f, 0.010f}};
    if (id == "royal")  // Royal Navy Gold: navy walls, warm 3200K key, gold neon
        return {{1.0f, 0.82f, 0.56f}, {1.6f, 1.25f, 0.5f}, 0.64f, 13000.0f,
                {0.02f, 0.03f, 0.06f}, {0.05f, 0.07f, 0.13f}, {1.0f, 0.78f, 0.40f}, 1.0f, {0.035f, 0.055f, 0.120f}, 1.0f, 1.6f, true};
    if (id == "midnight")  // Midnight Black: very low ambient, spots carry the scene
        return {{1.0f, 0.84f, 0.62f}, {1.5f, 1.35f, 1.1f}, 0.58f, 8000.0f,
                {0.015f, 0.015f, 0.017f}, {0.04f, 0.04f, 0.045f}, {1.0f, 0.89f, 0.70f}, 1.0f, {0.020f, 0.020f, 0.022f}, 1.0f, 2.6f, true};
    if (id == "ivory")  // Ivory Light: bright daylight interior
        return {{1.0f, 0.94f, 0.84f}, {1.3f, 1.15f, 0.85f}, 0.64f, 8000.0f,
                {0.32f, 0.27f, 0.20f}, {0.58f, 0.52f, 0.42f}, {1.0f, 0.82f, 0.55f}, 2.5f, {0.030f, 0.022f, 0.016f}, 0.15f, 1.2f, true};
    // "dark" (royal gold, default)
    return {{1.0f, 0.80f, 0.50f}, {1.6f, 1.3f, 0.5f}, 0.60f, 11000.0f,
            {0.04f, 0.03f, 0.02f}, {0.09f, 0.07f, 0.04f}, {1.0f, 0.72f, 0.36f}, 1.0f, {0.020f, 0.015f, 0.010f}};
}

// Per-player ball tints (Karim's preview players), multiplied on the GLB ball.
const float4 kBallTints[4] = {{1, 1, 1, 1}, {0.62f, 0.30f, 1.15f, 1}, {0.30f, 0.50f, 1.25f, 1}, {1.25f, 0.32f, 0.28f, 1}};

uint16_t toHalf(float v) {
    uint32_t x;
    std::memcpy(&x, &v, 4);
    uint32_t sign = (x >> 16) & 0x8000;
    int exp = (int)((x >> 23) & 0xff) - 112;
    uint32_t frac = x & 0x7fffff;
    if (exp <= 0) return (uint16_t)sign;
    if (exp >= 31) return (uint16_t)(sign | 0x7c00);
    return (uint16_t)(sign | (exp << 10) | (frac >> 13));
}

std::vector<std::string> splitCsv(const char* s) {
    std::vector<std::string> out;
    if (!s) return out;
    std::stringstream ss(s);
    std::string item;
    while (std::getline(ss, item, ',')) {
        size_t a = item.find_first_not_of(" \t"), b = item.find_last_not_of(" \t");
        out.push_back(a == std::string::npos ? std::string() : item.substr(a, b - a + 1));
    }
    return out;
}

std::string marksFor(const mb::ScoreCard& card) {
    std::string out;
    const auto& r = card.rolls();
    size_t i = 0;
    for (int f = 1; f <= 10 && i < r.size(); f++) {
        if (f > 1) out += '|';
        auto mark = [](int v) { return v == 0 ? std::string("-") : std::to_string(v); };
        if (f < 10) {
            if (r[i] == 10) { out += "X"; i += 1; continue; }
            out += mark(r[i]);
            if (i + 1 < r.size()) out += (r[i] + r[i + 1] == 10) ? "/" : mark(r[i + 1]);
            i += 2;
        } else {
            int standing = 10;
            for (int b = 0; b < 3 && i < r.size(); b++, i++) {
                int v = r[i];
                if (v == standing && standing == 10) { out += "X"; standing = 10; }
                else if (v == standing) { out += "/"; standing = 10; }
                else { out += mark(v); standing -= v; if (b == 1 && standing > 0) { i++; break; } }
            }
        }
    }
    return out;
}

}  // namespace

// ---------------------------------------------------------------------------
// Renderer: the hall scene, lights, camera. Implements the core IRenderer so
// the core can push ball/pin states (live and replay).
// ---------------------------------------------------------------------------
static constexpr float kSignNeonStrength = 0.6f;            // was 4.2 in the hall file: lit, below the bloom threshold (no halo)

class HallRenderer final : public mb::IRenderer {
public:
    HallRenderer(Engine* engine, int quality, const LightPreset& preset)
        : engine_(engine), quality_(quality), preset_(preset) {
        renderer_ = engine_->createRenderer();
        renderer_->setClearOptions({{0.012f, 0.016f, 0.035f, 1.0f}, 0, true, true});
        scene_ = engine_->createScene();
        view_ = engine_->createView();
        view_->setScene(scene_);
        cameraEntity_ = utils::EntityManager::get().create();
        camera_ = engine_->createCamera(cameraEntity_);
        camera_->setExposure(2.8f, 1.0f / 60.0f, 13.0f * preset_.exposure);
        view_->setCamera(camera_);
        setupView();
        setupEnvironment();
        setupLights();
    }

    ~HallRenderer() override {
        if (asset_) {
            scene_->removeEntities(asset_->getEntities(), asset_->getEntityCount());
            loader_->destroyAsset(asset_);
        }
        for (auto& kv : balls_) for (Texture* t : kv.second) if (t) engine_->destroy(t);
        if (resources_) { resources_->evictResourceData(); delete resources_; }
        delete stb_;
        delete ktx2_;
        if (materials_) { materials_->destroyMaterials(); delete materials_; }
        if (loader_) gltfio::AssetLoader::destroy(&loader_);
        for (auto e : lights_) { engine_->destroy(e); utils::EntityManager::get().destroy(e); }
        if (ibl_) engine_->destroy(ibl_);
        if (envTex_) engine_->destroy(envTex_);
        if (skybox_) engine_->destroy(skybox_);
        if (grading_) engine_->destroy(grading_);
        if (swapChain_) engine_->destroy(swapChain_);
        engine_->destroyCameraComponent(cameraEntity_);
        utils::EntityManager::get().destroy(cameraEntity_);
        engine_->destroy(view_);
        engine_->destroy(scene_);
        engine_->destroy(renderer_);
    }

    bool setSurface(void* nativeWindow, int w, int h) {
        if (swapChain_) { engine_->destroy(swapChain_); swapChain_ = nullptr; }
        if (!nativeWindow) return true;
        swapChain_ = engine_->createSwapChain(nativeWindow, 0);
        resize(w, h);
        return swapChain_ != nullptr;
    }

    bool setHeadless(int w, int h) {  // desktop test harness
        if (swapChain_) engine_->destroy(swapChain_);
        swapChain_ = engine_->createSwapChain(w, h, SwapChain::CONFIG_READABLE);
        resize(w, h);
        return swapChain_ != nullptr;
    }

    void resize(int w, int h) {
        w_ = std::max(1, w);
        h_ = std::max(1, h);
        view_->setViewport({0, 0, (uint32_t)w_, (uint32_t)h_});
    }

    bool loadScene(const std::string& glbPath) override {
        if (!openScene(glbPath)) return false;
        if (!resources_->loadResources(asset_)) { std::fprintf(stderr, "[bowling] glb resources failed\n"); return false; }
        finishScene();
        return true;
    }

    // Lobby preload: the same load spread over frames (textures decode on the
    // worker threads), so the seats page stays smooth while the hall gets ready.
    bool beginScene(const std::string& glbPath) {
        if (!openScene(glbPath)) return false;
        return resources_->asyncBeginLoad(asset_);
    }
    // true once the hall is fully loaded and its shaders are built
    bool stepScene() {
        pump();
        if (!sceneDone_) {
            resources_->asyncUpdateLoad();
            if (resources_->asyncGetLoadProgress() < 1.0f) return false;
            finishScene();
        }
        return shadersReady();
    }

    bool openScene(const std::string& glbPath) {
        std::ifstream in(glbPath, std::ios::binary);
        if (!in) { std::fprintf(stderr, "[bowling] cannot open %s\n", glbPath.c_str()); return false; }
        std::vector<uint8_t> glb((std::istreambuf_iterator<char>(in)), std::istreambuf_iterator<char>());
        names_ = std::make_unique<utils::NameComponentManager>(utils::EntityManager::get());
        materials_ = gltfio::createUbershaderProvider(engine_, UBERARCHIVE_DEFAULT_DATA, UBERARCHIVE_DEFAULT_SIZE);
        loader_ = gltfio::AssetLoader::create({engine_, materials_, names_.get()});
        asset_ = loader_->createAsset(glb.data(), (uint32_t)glb.size());
        if (!asset_) { std::fprintf(stderr, "[bowling] glb parse failed\n"); return false; }
        gltfio::ResourceConfiguration rc{};
        rc.engine = engine_;
        rc.gltfPath = glbPath.c_str();
        rc.normalizeSkinningWeights = true;
        resources_ = new gltfio::ResourceLoader(rc);
        stb_ = gltfio::createStbProvider(engine_);
        ktx2_ = gltfio::createKtx2Provider(engine_);
        resources_->addTextureProvider("image/png", stb_);
        resources_->addTextureProvider("image/jpeg", stb_);
        resources_->addTextureProvider("image/ktx2", ktx2_);
        return true;
    }

    void finishScene() {
        sceneDone_ = true;
        asset_->releaseSourceData();
        scene_->addEntities(asset_->getEntities(), asset_->getEntityCount());
        precompile();

        auto& rcm = engine_->getRenderableManager();
        auto find = [&](const char* name) {
            utils::Entity e;
            if (asset_->getEntitiesByName(name, &e, 1) == 0) std::fprintf(stderr, "[bowling] missing node %s\n", name);
            return e;
        };
        ball_ = find("gameplay_ball");
        for (int i = 0; i < 10; i++) {
            char nm[32];
            std::snprintf(nm, sizeof nm, "pin_lane1_%d", i + 1);
            pins_[i] = find(nm);
        }
        for (utils::Entity e : pins_) if (auto ri = rcm.getInstance(e)) rcm.setCulling(ri, false);
        if (auto ri = rcm.getInstance(ball_)) {
            rcm.setCulling(ri, false);
            ballMat_ = rcm.getMaterialInstanceAt(ri, 0);
        }
        // Shadows: only the moving objects cast (cheap and enough to ground them).
        for (size_t i = 0; i < asset_->getRenderableEntityCount(); i++) {
            auto ri = rcm.getInstance(asset_->getRenderableEntities()[i]);
            if (!ri) continue;
            rcm.setCastShadows(ri, false);
            rcm.setReceiveShadows(ri, quality_ > 0);
        }
        for (utils::Entity e : pins_) if (auto ri = rcm.getInstance(e)) rcm.setCastShadows(ri, quality_ > 0);
        if (auto ri = rcm.getInstance(ball_)) rcm.setCastShadows(ri, quality_ > 0);
        // «مجلسك» sign: real neon tube, not a blown-out white blob. Deeper colour
        // and less strength, so the letters stay readable with a soft halo.
        for (size_t i = 0; i < asset_->getRenderableEntityCount(); i++) {
            auto ri = rcm.getInstance(asset_->getRenderableEntities()[i]);
            if (!ri) continue;
            for (size_t k = 0; k < rcm.getPrimitiveCount(ri); k++) {
                MaterialInstance* mi = rcm.getMaterialInstanceAt(ri, k);
                if (!mi || std::strcmp(mi->getName(), "neon") != 0) continue;
                // The tube itself is dim tinted glass in the theme's neon colour, so the
                // lamps nearby no longer wash it to white.
                if (mi->getMaterial()->hasParameter("emissiveFactor") && mi->getMaterial()->hasParameter("baseColorFactor")) {
                    // gltfio folds the file's emissive strength (4.2) into this factor
                    float3 e = mi->getParameter<float3>("emissiveFactor");
                    float3 tint = e / std::max(1e-3f, std::max(e.x, std::max(e.y, e.z)));
                    mi->setParameter("emissiveFactor", tint * (kSignNeonStrength * preset_.neon));
                    mi->setParameter("baseColorFactor", RgbaType::LINEAR, float4{tint * 0.3f, 1.0f});
                }
            }
        }
    }

    // The ball on screen (for the screen-reader "you are on the ball" spot):
    // x, y in 0..1 of the view (top-left origin), r = radius in 0..1 of height.
    bool ballOnScreen(float out[3]) const {
        if (!camera_ || w_ <= 0 || h_ <= 0) return false;
        const math::mat4 pv = camera_->getProjectionMatrix() * camera_->getViewMatrix();
        const math::double4 c = pv * math::double4(ballPos_.x, ballPos_.y, ballPos_.z, 1.0);
        if (c.w <= 1e-4) return false;
        out[0] = (float)((c.x / c.w + 1.0) * 0.5);
        out[1] = (float)((1.0 - c.y / c.w) * 0.5);
        out[2] = (float)(cfg::kBallRadiusM * camera_->getProjectionMatrix()[1][1] / c.w * 0.5);
        return out[0] > -0.1f && out[0] < 1.1f && out[1] > -0.1f && out[1] < 1.1f;
    }

    // ---- IRenderer (core -> renderer) ----
    void playAnimation(const std::string&, bool) override {}
    void setCameraMode(mb::CameraMode) override {}
    void applyBallSkin(const mb::BallSkinDef&) override {}
    void applyTheme(const mb::Theme&) override {}
    void applyCameraPose(const mb::CameraPose&) override {}
    void setPlayerVisible(bool) override {}
    void syncBall(const mb::Vec3& p) override { ballPos_ = toF3(p); }
    void syncPins(mb::PinMask) override {}
    void syncPinStates(const std::array<mb::PinState, 10>& pins) override { pinStates_ = pins; havePins_ = true; }
    void render(float) override {}

    void setBallTint(int player) {
        if (ballMat_) ballMat_->setParameter("baseColorFactor", kBallTints[std::clamp(player, 0, 3)]);
        curBall_.clear();  // the next skin must re-apply its white factor
    }
    // Karim's ball skins (customization): base colour + metallic-roughness +
    // normal KTX2 from ballsDir, swapped on the hall's gameplay ball.
    void setBallsDir(std::string dir) { ballsDir_ = std::move(dir); }

    // Shader warm-up. Metal (iPhone) builds every shader from source the first
    // time it is drawn, which used to stall the first frames for seconds on the
    // main thread. We ask the backend to build the variants the hall needs
    // up front (off the render path) and keep the loading screen until done.
    void precompile() {
        if (!materials_) return;
        using F = UserVariantFilterBit;
        auto mask = UserVariantFilterMask(F::DIRECTIONAL_LIGHTING) | UserVariantFilterMask(F::DYNAMIC_LIGHTING);
        if (quality_ > 0) mask |= UserVariantFilterMask(F::SHADOW_RECEIVER);
        const Material* const* mats = materials_->getMaterials();
        size_t n = materials_->getMaterialsCount();
        for (size_t i = 0; i < n; i++) {
            if (!mats[i]) continue;
            pendingCompiles_++;
            const_cast<Material*>(mats[i])->compile(Material::CompilerPriorityQueue::HIGH, mask, nullptr,
                                                    [this](Material*) { if (pendingCompiles_ > 0) pendingCompiles_--; });
        }
    }
    bool shadersReady() const { return pendingCompiles_ == 0; }
    bool sceneLoaded() const { return sceneDone_; }
    bool hasSurface() const { return swapChain_ != nullptr; }
    int pendingCompiles() const { return pendingCompiles_; }
    void pump() { engine_->flush(); engine_->pumpMessageQueues(); }
    bool setBallSkin(const std::string& id) {
        if (!ballMat_ || ballsDir_.empty() || id.empty()) return false;
        if (id == curBall_) return true;
        auto it = ballTextures(id);
        if (!it->second[0]) return false;
        TextureSampler smp(TextureSampler::MinFilter::LINEAR_MIPMAP_LINEAR, TextureSampler::MagFilter::LINEAR);
        smp.setAnisotropy(quality_ > 0 ? 8.0f : 1.0f);
        ballMat_->setParameter("baseColorFactor", float4{1, 1, 1, 1});
        ballMat_->setParameter("baseColorMap", it->second[0], smp);
        if (it->second[1]) ballMat_->setParameter("metallicRoughnessMap", it->second[1], smp);
        if (it->second[2]) ballMat_->setParameter("normalMap", it->second[2], smp);
        curBall_ = id;
        return true;
    }
    // Every player's ball is decoded up front (not on their first turn, which hitched mid-game).
    void preloadBalls(const std::vector<std::string>& ids) {
        if (ballsDir_.empty()) return;
        for (const auto& id : ids) if (!id.empty()) ballTextures(id);
    }
    std::unordered_map<std::string, std::array<Texture*, 3>>::iterator ballTextures(const std::string& id) {
        auto it = balls_.find(id);
        if (it == balls_.end()) {
            std::array<Texture*, 3> t{loadKtx2(ballsDir_ + "/" + id + "_base.ktx2", true),
                                      loadKtx2(ballsDir_ + "/" + id + "_mr.ktx2", false),
                                      loadKtx2(ballsDir_ + "/" + id + "_normal.ktx2", false)};
            it = balls_.emplace(id, t).first;
        }
        return it;
    }
    Texture* loadKtx2(const std::string& path, bool srgb) {
        std::ifstream f(path, std::ios::binary);
        if (!f) { std::fprintf(stderr, "[bowling] missing %s\n", path.c_str()); return nullptr; }
        std::vector<char> data((std::istreambuf_iterator<char>(f)), std::istreambuf_iterator<char>());
        ktxreader::Ktx2Reader reader(*engine_, true);
        using F = Texture::InternalFormat;
        if (srgb) {
            reader.requestFormat(F::SRGB8_ALPHA8_ASTC_4x4);
            reader.requestFormat(F::ETC2_EAC_SRGBA8);
            reader.requestFormat(F::DXT5_SRGBA);
            reader.requestFormat(F::SRGB8_A8);
        } else {
            reader.requestFormat(F::RGBA_ASTC_4x4);
            reader.requestFormat(F::ETC2_EAC_RGBA8);
            reader.requestFormat(F::DXT5_RGBA);
            reader.requestFormat(F::RGBA8);
        }
        return reader.load(data.data(), data.size(),
                           srgb ? ktxreader::Ktx2Reader::TransferFunction::sRGB
                                : ktxreader::Ktx2Reader::TransferFunction::LINEAR);
    }
    void setBall(float3 pos, quatf rot) { ballPos_ = pos; ballRot_ = rot; }
    void setPins(const std::array<mb::PinState, 10>& pins) { pinStates_ = pins; havePins_ = true; }
    void setCamera(float3 pos, float3 look) { camPos_ = pos; camLook_ = look; }
    float3 syncedBall() const { return ballPos_; }

    bool draw() {
        if (!swapChain_ || !asset_) return false;
        auto& tcm = engine_->getTransformManager();
        if (auto ti = tcm.getInstance(ball_))
            tcm.setTransform(ti, mat4f::translation(ballPos_) * mat4f(ballRot_));
        if (havePins_) {
            for (int k = 0; k < 10; k++) {
                auto ti = tcm.getInstance(pins_[k]);
                if (!ti) continue;
                const mb::PinState& s = pinStates_[k];
                quatf q(s.rotation[3], s.rotation[0], s.rotation[1], s.rotation[2]);
                tcm.setTransform(ti, mat4f::translation(toF3(s.position)) * mat4f(q));
            }
        }
        // Portrait framing: keep the horizontal field of Karim's 9:16 shot
        // (56 deg vertical) on every aspect, so tall phones see the same lane.
        double aspect = (double)w_ / h_;
        double hHalf = std::atan(std::tan(28.0 * M_PI / 180.0) * 0.5625);
        double vFov = 2.0 * std::atan(std::tan(hHalf) / aspect) * 180.0 / M_PI;
        vFov = std::clamp(vFov, 45.0, 74.0);
        camera_->setProjection(vFov, aspect, 0.05, 90.0, Camera::Fov::VERTICAL);
        camera_->lookAt(double3(camPos_), double3(camLook_), double3{0, 1, 0});
        if (renderer_->beginFrame(swapChain_)) {
            renderer_->render(view_);
            renderer_->endFrame();
            return true;
        }
        return false;
    }

    // Desktop harness: draw and read back RGBA (bottom-up rows).
    bool drawAndRead(std::vector<uint8_t>& rgba) {
        if (!swapChain_ || !asset_) return false;
        rgba.assign((size_t)w_ * h_ * 4, 0);
        bool done = false;
        draw();  // transforms + camera
        if (renderer_->beginFrame(swapChain_)) {
            renderer_->render(view_);
            backend::PixelBufferDescriptor pb(rgba.data(), rgba.size(), backend::PixelDataFormat::RGBA,
                                              backend::PixelDataType::UBYTE,
                                              [](void*, size_t, void* u) { *(bool*)u = true; }, &done);
            renderer_->readPixels(0, 0, w_, h_, std::move(pb));
            renderer_->endFrame();
        }
        engine_->flushAndWait();
        return done;
    }

private:
    void setupView() {
        view_->setPostProcessingEnabled(true);
        view_->setAntiAliasing(View::AntiAliasing::FXAA);
        if (quality_ >= 2) {
            MultiSampleAntiAliasingOptions msaa;
            msaa.enabled = true;
            msaa.sampleCount = 4;
            view_->setMultiSampleAntiAliasingOptions(msaa);
        }
        BloomOptions bloom;
        bloom.enabled = true;
        bloom.strength = 0.24f;
        bloom.resolution = quality_ >= 2 ? 512 : (quality_ == 1 ? 384 : 256);
        bloom.levels = quality_ >= 1 ? 7 : 5;
        bloom.threshold = true;
        bloom.quality = quality_ >= 2 ? QualityLevel::HIGH : QualityLevel::MEDIUM;
        view_->setBloomOptions(bloom);
        if (quality_ >= 1) {
            AmbientOcclusionOptions ao;
            ao.enabled = true;
            ao.aoType = quality_ >= 2 ? AmbientOcclusionOptions::AmbientOcclusionType::GTAO
                                      : AmbientOcclusionOptions::AmbientOcclusionType::SAO;
            ao.radius = 0.45f;
            ao.power = 1.15f;
            ao.bias = 0.0005f;
            ao.resolution = 0.5f;
            ao.quality = quality_ >= 2 ? QualityLevel::HIGH : QualityLevel::LOW;
            view_->setAmbientOcclusionOptions(ao);
        }
        if (preset_.ssr && quality_ >= 2) {
            ScreenSpaceReflectionsOptions ssr;
            ssr.enabled = true;
            ssr.thickness = 0.4f;
            ssr.bias = 0.01f;
            ssr.maxDistance = 24.0f;  // the whole lane: pins and the sign show at the far end
            ssr.stride = 1.0f;
            view_->setScreenSpaceReflectionsOptions(ssr);
        }
        VignetteOptions vig;
        vig.enabled = true;
        vig.midPoint = 0.55f;
        vig.roundness = 0.65f;
        vig.feather = 0.55f;
        view_->setVignetteOptions(vig);
        view_->setShadowType(View::ShadowType::PCF);
        view_->setShadowingEnabled(quality_ > 0);
        DynamicResolutionOptions dyn;
        dyn.enabled = quality_ < 2;  // top tier always renders at full native resolution
        dyn.minScale = {quality_ == 0 ? 0.6f : 0.75f};
        dyn.maxScale = {1.0f};
        dyn.quality = QualityLevel::MEDIUM;
        view_->setDynamicResolutionOptions(dyn);
        grading_ = ColorGrading::Builder()
                       .quality(quality_ >= 2 ? ColorGrading::QualityLevel::HIGH : ColorGrading::QualityLevel::MEDIUM)
                       .toneMapping(ColorGrading::ToneMapping::ACES_LEGACY)
                       .exposure(preset_.exposure)
                       .contrast(1.10f)
                       .vibrance(1.16f)
                       .saturation(1.18f)
                       .build(*engine_);
        view_->setColorGrading(grading_);
    }

    // Procedural prefiltered environment (no cmgen asset): the hall's
    // neon band, ceiling strips and side panels in the theme colours, so the
    // glossy lane and ball get real streak reflections.
    void setupEnvironment() {
        skybox_ = Skybox::Builder().color({preset_.sky.x, preset_.sky.y, preset_.sky.z, 1.0f}).build(*engine_);
        scene_->setSkybox(skybox_);
        const LightPreset P = preset_;
        auto envColor = [P](float3 d) -> float3 {
            float3 col = lerp3(P.envLow, P.envHigh, clampf(d.y * 0.5f + 0.5f, 0.0f, 1.0f));
            float neon = std::pow(clampf(-d.z, 0.0f, 1.0f), 6.0f) * std::exp(-std::pow((d.y - 0.18f) * 4.5f, 2.0f));
            col += P.envNeon * neon * 14.0f * P.refl;
            float strip = std::pow(clampf(d.y, 0.0f, 1.0f), 24.0f) * (0.55f + 0.45f * std::sin(d.x * 22.0f));
            col += P.warm * strip * 9.0f * P.refl;
            float side = std::pow(std::fabs(d.x), 8.0f) * std::exp(-std::pow(d.y * 3.0f, 2.0f));
            col += P.envNeon * side * 3.0f * P.refl;
            float floorGlow = std::pow(clampf(-d.y, 0.0f, 1.0f), 3.0f);
            col += P.envHigh * floorGlow * 2.0f;
            return col;
        };
        const int ENV = 64, MIP = 7;
        envTex_ = Texture::Builder().width(ENV).height(ENV).levels(MIP).sampler(Texture::Sampler::SAMPLER_CUBEMAP)
                      .format(Texture::InternalFormat::RGBA16F).build(*engine_);
        uint32_t rng = 1234567u;
        auto rnd = [&]() { rng = rng * 1664525u + 1013904223u; return (rng >> 8) / 16777216.0f; };
        for (int mip = 0; mip < MIP; mip++) {
            int sz = ENV >> mip;
            float rough = mip / (float)(MIP - 1);
            size_t bytes = (size_t)sz * sz * 6 * 4 * sizeof(uint16_t);
            auto* data = (uint16_t*)std::malloc(bytes);
            for (int face = 0; face < 6; face++)
                for (int y = 0; y < sz; y++)
                    for (int x = 0; x < sz; x++) {
                        float u = (x + 0.5f) / sz * 2 - 1, v = (y + 0.5f) / sz * 2 - 1;
                        float3 d;
                        switch (face) {
                            case 0: d = {1, -v, -u}; break;
                            case 1: d = {-1, -v, u}; break;
                            case 2: d = {u, 1, v}; break;
                            case 3: d = {u, -1, -v}; break;
                            case 4: d = {u, -v, 1}; break;
                            default: d = {-u, -v, -1}; break;
                        }
                        d = normalize(d);
                        float3 acc{0, 0, 0};
                        int samples = mip == 0 ? 1 : 16;
                        float3 tang = normalize(cross(d, std::fabs(d.y) < 0.9f ? float3{0, 1, 0} : float3{1, 0, 0}));
                        float3 bitan = cross(d, tang);
                        for (int s = 0; s < samples; s++) {
                            float3 dir = d;
                            if (samples > 1) {
                                float a = rnd() * 6.28318f, r = std::sqrt(rnd()) * rough * 1.15f;
                                dir = normalize(d + tang * (std::cos(a) * r) + bitan * (std::sin(a) * r));
                            }
                            acc += envColor(dir);
                        }
                        acc = acc * (1.0f / samples);
                        size_t o = (((size_t)face * sz + y) * sz + x) * 4;
                        data[o] = toHalf(acc.x);
                        data[o + 1] = toHalf(acc.y);
                        data[o + 2] = toHalf(acc.z);
                        data[o + 3] = toHalf(1.0f);
                    }
            backend::PixelBufferDescriptor pb(data, bytes, backend::PixelDataFormat::RGBA, backend::PixelDataType::HALF,
                                              [](void* buf, size_t, void*) { std::free(buf); });
            envTex_->setImage(*engine_, mip, std::move(pb));
        }
        float3 sh[9] = {P.envHigh * 2.2f, P.envLow * 0.3f, P.envHigh * 0.8f, {0, 0, 0}, {0, 0, 0},
                        P.envLow * 0.4f, {0, 0, 0}, {0, 0, 0}, P.envLow * -0.3f};
        ibl_ = IndirectLight::Builder().reflections(envTex_).irradiance(3, sh).intensity(P.ibl).build(*engine_);
        scene_->setIndirectLight(ibl_);
    }

    void setupLights() {
        const float3 warm = preset_.warm;
        const float3 gold = {warm.x, warm.y * 0.85f, warm.z * 0.7f};
        auto add = [&](LightManager::Type type, float3 pos, float3 dir, float3 color, float intensity, float falloff,
                       float inner, float outer, bool shadow) {
            utils::Entity e = utils::EntityManager::get().create();
            LightManager::Builder b(type);
            b.color(color).intensity(intensity).position(pos).direction(dir).castShadows(shadow && quality_ > 0);
            if (falloff > 0) b.falloff(falloff);
            if (outer > 0) b.spotLightCone(inner, outer);
            if (shadow && quality_ > 0) {
                LightManager::ShadowOptions so;
                so.mapSize = quality_ >= 2 ? 2048 : 1024;
                so.shadowCascades = 1;
                so.constantBias = 0.01f;
                so.normalBias = 1.2f;
                b.shadowOptions(so);
            }
            b.build(*engine_, e);
            scene_->addEntity(e);
            lights_.push_back(e);
        };
        using T = LightManager::Type;
        add(T::DIRECTIONAL, {0, 8, 2}, normalize(float3{0.15f, -1, -0.25f}), {0.90f, 0.82f, 1.0f}, 3000.0f, 0, 0, 0, false);
        add(T::FOCUSED_SPOT, {0, 4.9f, -4.7f}, {0, -1, -0.15f}, warm, 16500.0f, 16.0f, 0.55f, 0.95f, true);
        add(T::FOCUSED_SPOT, {0, 4.9f, -13.0f}, {0, -1, -0.1f}, warm, 16500.0f, 16.0f, 0.55f, 0.95f, false);
        add(T::FOCUSED_SPOT, {0, 4.6f, -20.4f}, {0, -1, -0.25f}, {0.96f, 0.90f, 1.0f}, 21000.0f, 12.0f, 0.45f, 0.8f, true);
        add(T::POINT, {0, 3.4f, -22.9f}, {0, -1, 0}, gold, 3500.0f * preset_.backWash, 9.0f, 0, 0, false);
        add(T::POINT, {-3.6f, 2.8f, -9.5f}, {0, -1, 0}, gold, 1400.0f, 10.0f, 0, 0, false);
        add(T::POINT, {3.6f, 2.8f, -9.5f}, {0, -1, 0}, gold, 1400.0f, 10.0f, 0, 0, false);
        add(T::POINT, {0, 3.0f, 7.2f}, {0, -1, 0}, warm, 2600.0f, 10.0f, 0, 0, false);
        add(T::POINT, {0, 2.6f, 2.2f}, {0, -1, 0}, warm, 1500.0f, 8.0f, 0, 0, false);
    }

    Engine* engine_;
    int quality_;
    LightPreset preset_;
    Renderer* renderer_ = nullptr;
    Scene* scene_ = nullptr;
    View* view_ = nullptr;
    Camera* camera_ = nullptr;
    utils::Entity cameraEntity_;
    SwapChain* swapChain_ = nullptr;
    ColorGrading* grading_ = nullptr;
    Skybox* skybox_ = nullptr;
    Texture* envTex_ = nullptr;
    IndirectLight* ibl_ = nullptr;
    std::vector<utils::Entity> lights_;
    std::unique_ptr<utils::NameComponentManager> names_;
    gltfio::MaterialProvider* materials_ = nullptr;
    int pendingCompiles_ = 0;
    bool sceneDone_ = false;
    gltfio::AssetLoader* loader_ = nullptr;
    gltfio::FilamentAsset* asset_ = nullptr;
    gltfio::ResourceLoader* resources_ = nullptr;
    gltfio::TextureProvider* stb_ = nullptr;
    gltfio::TextureProvider* ktx2_ = nullptr;
    utils::Entity ball_;
    utils::Entity pins_[10];
    MaterialInstance* ballMat_ = nullptr;
    std::string ballsDir_, curBall_;
    std::unordered_map<std::string, std::array<Texture*, 3>> balls_;
    std::array<mb::PinState, 10> pinStates_{};
    bool havePins_ = false;
    float3 ballPos_{0, 0.108f, 1.2f};
    quatf ballRot_{1, 0, 0, 0};
    float3 camPos_{0, 1.18f, 7.05f}, camLook_{0, 0.85f, -10.0f};
    int w_ = 1080, h_ = 1920;
};

// ---------------------------------------------------------------------------
// Session: owns the engine, the game, input and the camera director.
// ---------------------------------------------------------------------------
static constexpr float kLiftM = 0.17f;       // how high the held ball rises
static constexpr float kRollInS = 1.5f;      // ball slides in from the side at the start of a turn (seen clearly)
static constexpr float kRollInFromM = 1.15f; // from the ball return on the right, off screen

struct BowlingSession {
    Engine* engine = nullptr;
    std::unique_ptr<HallRenderer> hall;
    std::unique_ptr<mb::Game> game;
    JoltPhysics* physics = nullptr;  // owned by game
    std::vector<std::string> names;
    std::deque<BowlingEvent> events;
    bool accessible = false;
    std::vector<std::string> skins;  // ball id per seat

    // online
    bool online = false;
    std::deque<std::string> netOut;
    std::string netCur;
    bool netLocal = false;       // this device's throw is in flight
    int droveSeat = -1;          // bot seat this device is throwing for (online)
    bool netDoneSent = false;
    size_t steerSent = 0;
    bool acceptSelf = false;     // server auto-threw for this seat

    // state tracking
    mb::GameState lastState = mb::GameState::GameOver;
    float stateTime = 0.0f;
    double clock = 0.0;
    double warm = 0.0;     // seconds spent waiting for shaders
    bool ready = false;
    int turnPlayer = -1;
    int thrower = 0;

    // camera
    float3 camPos{0, 1.18f, 7.05f}, camLook{0, 0.85f, -10.0f};
    // Cinematic camera: one continuous rig gliding between shots
    float3 camVel{0, 0, 0}, lookVel{0, 0, 0};
    float shotT = 10.0f;  // time since the shot changed (longer, softer glide right after a change)
    bool camInit = false;

    // look only (physics and the synced throw are untouched):
    // lift = 0..1 while the player holds the ball (picked up), rolled in when the turn starts
    float lift = 0.0f;

    // ball visual rotation for replay (integrated from velocity)
    quatf replayRot{1, 0, 0, 0};
    float3 lastReplayBall{0, 0, 0};

    // touch
    struct TouchSample { float x, y; double t; };
    std::vector<TouchSample> touch;
    bool touchActive = false;
    bool dragAim = false;
    float aimAtDown = 0.0f;
    int aimStep = 0;  // last 6 cm step the dragged ball was heard at
    int aimSay = 0;        // last spoken position (5 steps each side, 0 = centre)
    bool aimSaid = false;  // spoken during this drag already

    // sounds per throw
    int crashSounds = 0;
    bool firstPinHit = false;
    double lastPinSound = -1.0;
    float tiltShown = 0.0f;
    bool camForced = false;
    float3 forcedPos, forcedLook;

    void push(BowlingEvent e) { events.push_back(e); }
    void sound(int id, float gain, float pan = 0.0f, float rate = 1.0f) {
        BowlingEvent e{};
        e.type = BOWLING_EV_SOUND;
        e.value = id;
        e.gain = clampf(gain, 0, 1);
        e.pan = clampf(pan, -1, 1);
        e.rate = rate;
        push(e);
    }
    void haptic(int intensity, int ms, int pattern = 0) {
        BowlingEvent e{};
        e.type = BOWLING_EV_HAPTIC;
        e.value = std::clamp(intensity, 0, 100);
        e.duration = ms;
        e.pattern = pattern;
        push(e);
    }
};

namespace {

void cameraFor(BowlingSession* s, float dt, float3& pos, float3& look) {
    mb::Game& g = *s->game;
    const mb::GameState st = g.state();
    const bool local = g.isLocalTurn() && !g.isBotPlayer(g.currentPlayer());
    const float t = s->stateTime;
    const float aim = g.aimOffset();
    float3 ball = toF3(g.ballPosition());
    switch (st) {
        case mb::GameState::SeatedPov:
        case mb::GameState::CameraMoveToLane: {
            // MY turn: seated at the majlis table (cups in the foreground, the
            // «مجلسك» neon far ahead) -> rise with a 3D angle of the lanes ->
            // close behind the centred ball. Karim's approved POV path,
            // stretched over the core's 5.6 s move.
            static const std::vector<Key> pov = {
                {0.0f, {0, 1.18f, 7.05f}, {0, 0.85f, -10.0f}},
                {1.3f, {0, 1.20f, 7.05f}, {0, 0.86f, -10.0f}},
                {2.4f, {0, 1.34f, 7.0f}, {0, 0.8f, -8.0f}},
                {3.6f, {0.0f, 2.2f, 5.6f}, {0.0f, 0.3f, -12.0f}},
                {4.6f, {0.0f, 1.35f, 3.9f}, {0.0f, 0.2f, -6.0f}},
                {5.6f, {0.0f, 0.80f, 2.45f}, {0.0f, 0.08f, -6.0f}},
            };
            sampleKeys(pov, st == mb::GameState::SeatedPov ? 0.0f : t, pos, look);
            break;
        }
        case mb::GameState::Aiming:
            if (local) {  // close behind the ball for precise aiming
                pos = {aim * 0.85f, 0.80f, 2.45f};
                look = {aim * 0.45f, 0.08f, -6.0f};
            } else {      // spectator: straight to the lanes, elevated side angle
                static const std::vector<Key> spec = {
                    {0.0f, {2.6f, 2.1f, 3.2f}, {0, 0.2f, -8.0f}},
                    {0.9f, {1.9f, 1.8f, 2.6f}, {0, 0.15f, -8.0f}},
                    {1.8f, {1.35f, 1.55f, 2.9f}, {0, 0.12f, -7.0f}},
                };
                sampleKeys(spec, t, pos, look);
                look.x += aim * 0.4f;
            }
            break;
        case mb::GameState::Rolling:
        case mb::GameState::PinSettle:
        case mb::GameState::Scoring: {
            float bz = ball.z;
            float3 desired{ball.x * 0.78f, 1.18f + clampf(-bz * 0.010f, 0, 0.30f), bz + 3.4f};
            if (bz < -18.5f || st != mb::GameState::Rolling) desired = {ball.x * 0.3f, 1.3f, -17.9f};
            float3 lookTarget = lerp3(ball, float3{0, 0.25f, -21.9f}, clampf((-bz - 8.0f) / 16.0f, 0.08f, 0.55f));
            if (st != mb::GameState::Rolling) lookTarget = {0, 0.18f, -22.0f};
            // the rig glides behind the ball (smoothing in advance())
            pos = desired;
            look = lookTarget;
            return;
        }
        case mb::GameState::Replay: {
            ball = s->hall->syncedBall();
            pos = {2.35f, 1.05f, ball.z + 1.6f};
            look = lerp3(ball, float3{0, 0.25f, -21.9f}, 0.35f);
            break;
        }
        case mb::GameState::GameOver: {
            float u = smoothstep(t / 3.2f);
            pos = lerp3(float3{0, 1.7f, -16.5f}, float3{0, 2.4f, 8.6f}, u);
            look = lerp3(float3{0, 0.3f, -21.9f}, float3{0, 1.0f, -6.0f}, u);
            break;
        }
    }
}

// How softly the rig follows each shot (seconds); a shot change always glides slower.
float shotSmooth(BowlingSession* s, bool lookAt) {
    mb::Game& g = *s->game;
    const bool local = g.isLocalTurn() && !g.isBotPlayer(g.currentPlayer());
    float base;
    switch (g.state()) {
        case mb::GameState::Aiming: base = local ? 0.10f : 0.45f; break;   // aiming: right with your finger
        case mb::GameState::Rolling: base = lookAt ? 0.16f : 0.26f; break;
        case mb::GameState::PinSettle:
        case mb::GameState::Scoring: base = 0.55f; break;
        case mb::GameState::Replay: base = 0.30f; break;
        case mb::GameState::GameOver: base = 0.6f; break;
        default: base = 0.18f; break;                                       // keyed paths are smooth already
    }
    // right after the shot changes: a slow cinematic move that settles into the shot's own pace
    const float glide = s->game->state() == mb::GameState::Rolling ? 0.45f : 0.9f;
    const float u = smoothstep(std::min(1.0f, s->shotT / 1.6f));
    return glide + (base - glide) * u;
}

// Send this device's steering ticks (chunks of >= 12, or everything when the
// roll has ended) and the end-of-roll tick count.
void netFlush(BowlingSession* s, bool final) {
    if (!s->netLocal) return;
    mb::Game& g = *s->game;
    const auto& log = g.localSteerLog();
    const bool rolling = g.state() == mb::GameState::Rolling;
    while (log.size() > s->steerSent && (final || !rolling || log.size() - s->steerSent >= 12)) {
        size_t n = std::min<size_t>(log.size() - s->steerSent, 240);
        std::string m = "{\"t\":\"steer\",\"p\":" + std::to_string(g.currentPlayer()) + ",\"k\":" +
                        std::to_string(s->steerSent) + ",\"v\":[";
        for (size_t i = 0; i < n; i++) {
            if (i) m += ',';
            m += std::to_string(log[s->steerSent + i]);
        }
        m += "]}";
        s->netOut.push_back(std::move(m));
        s->steerSent += n;
    }
    if ((final || !rolling) && !s->netDoneSent) {
        s->netOut.push_back("{\"t\":\"done\",\"p\":" + std::to_string(g.currentPlayer()) + ",\"n\":" +
                            std::to_string(g.throwTicks()) + "}");
        s->netDoneSent = true;
    }
}

void emitCoreEvents(BowlingSession* s) {
    mb::Event e;
    mb::Game& g = *s->game;
    while (g.pollEvent(e)) {
        switch (e.type) {
            case mb::EventType::TurnStarted: {
                BowlingEvent b{};
                b.type = BOWLING_EV_TURN;
                b.player = e.player >= 0 ? e.player : g.currentPlayer();
                b.value = e.value;
                b.local = g.isLocalTurn() && !g.isBotPlayer(g.currentPlayer());
                s->push(b);
                s->sound(BOWLING_SND_TURN, 0.5f);
                break;
            }
            case mb::EventType::BallReleased:
                s->thrower = g.currentPlayer();
                s->sound(BOWLING_SND_RELEASE, 0.85f, clampf(g.aimOffset() * 1.5f, -0.6f, 0.6f));
                s->crashSounds = 0;
                s->firstPinHit = false;
                break;
            case mb::EventType::ThrowSync:
                // This device threw: tell the room (quantized, as simulated).
                // (or threw for a bot it drives for the room)
                if (s->online && !g.activeRemoteThrow() && g.drivesTurn()) {
                    s->droveSeat = g.isLocalTurn() ? -1 : g.currentPlayer();
                    mb::QuantizedThrow q = mb::quantizeThrow(e.throwParams);
                    char buf[160];
                    std::snprintf(buf, sizeof buf, "{\"t\":\"throw\",\"p\":%d,\"a\":%d,\"g\":%d,\"w\":%d,\"s\":%d}",
                                  g.currentPlayer(), q.aimOffsetMm, q.launchAngleMdeg, q.powerPermille, q.spinPermille);
                    s->netOut.emplace_back(buf);
                    s->netLocal = true;
                    s->netDoneSent = false;
                    s->steerSent = 0;
                }
                break;
            case mb::EventType::PinsHit: {
                if (s->netLocal) {
                    netFlush(s, true);
                    char buf[96];
                    std::snprintf(buf, sizeof buf, "{\"t\":\"result\",\"p\":%d,\"m\":%d}", s->thrower, (int)g.lastResultStanding());
                    s->netOut.emplace_back(buf);
                    s->netLocal = false;
                }
                BowlingEvent b{};
                b.type = BOWLING_EV_RESULT;
                b.player = s->thrower;
                b.value = e.value;
                b.pattern = s->physics->ballInGutter() && e.value == 0 ? 3 : 0;
                s->push(b);
                break;
            }
            case mb::EventType::Strike:
                for (auto it = s->events.rbegin(); it != s->events.rend(); ++it)
                    if (it->type == BOWLING_EV_RESULT) { it->pattern = 1; break; }
                s->sound(BOWLING_SND_STRIKE, 0.9f);
                s->haptic(100, 420, (int)mb::HapticPattern::StrikeCelebration);
                break;
            case mb::EventType::Spare:
                for (auto it = s->events.rbegin(); it != s->events.rend(); ++it)
                    if (it->type == BOWLING_EV_RESULT) { it->pattern = 2; break; }
                s->sound(BOWLING_SND_SPARE, 0.85f);
                break;
            case mb::EventType::BallInGutter:
                // Felt as well as heard (the gutter sound pans to its side).
                if (g.isLocalTurn() && !g.isBotPlayer(g.currentPlayer()))
                    s->haptic(70, 300, (int)mb::HapticPattern::GutterWarning);
                break;
            case mb::EventType::GameComplete: {
                BowlingEvent b{};
                b.type = BOWLING_EV_GAME_OVER;
                b.player = e.value;
                s->push(b);
                break;
            }
            case mb::EventType::Haptic: {
                auto cmd = mb::hapticForPattern((mb::HapticPattern)e.value);
                if (cmd.pattern != mb::HapticPattern::StrikeCelebration)
                    s->haptic(cmd.intensity, cmd.durationMs, (int)cmd.pattern);
                break;
            }
            case mb::EventType::Announce: {
                BowlingEvent b{};
                b.type = BOWLING_EV_ANNOUNCE;
                std::snprintf(b.text, sizeof b.text, "%s", e.message.c_str());
                s->push(b);
                break;
            }
            case mb::EventType::Sound:
                // Ball roll is a continuous loop (HUD); impacts come from the
                // real physics contacts below, at the moment they happen.
                if (e.value == (int)mb::SoundId::Gutter) s->sound(BOWLING_SND_GUTTER, 0.8f, clampf(g.ballPosition().x, -1, 1));
                else if (e.value == (int)mb::SoundId::ReadyCue || e.value == (int)mb::SoundId::CentreCue)
                    s->sound(e.value, 0.7f);
                break;
            default:
                break;
        }
    }
}

void emitContacts(BowlingSession* s) {
    for (const Contact& c : s->physics->drainContacts()) {
        float pan = clampf(c.x * 1.2f, -0.8f, 0.8f);
        switch (c.kind) {
            case Contact::BallPin:
                if (!s->firstPinHit) {
                    s->firstPinHit = true;
                    bool heavy = c.intensity > 0.45f;
                    s->sound(heavy ? BOWLING_SND_CRASH_HEAVY : BOWLING_SND_PIN_CRASH, 0.75f + 0.25f * c.intensity, pan);
                    if (s->game->isLocalTurn()) s->haptic(heavy ? 95 : 70, heavy ? 180 : 110, (int)mb::HapticPattern::PinImpactHeavy);
                    s->lastPinSound = s->clock;
                }
                break;
            case Contact::PinPin:
            case Contact::Wall:
                if (s->crashSounds < 10 && s->clock - s->lastPinSound > 0.05) {
                    s->crashSounds++;
                    s->lastPinSound = s->clock;
                    s->sound(BOWLING_SND_CRASH_LIGHT, 0.35f + 0.5f * c.intensity, pan, 0.9f + 0.2f * c.intensity);
                    if (s->game->isLocalTurn() && c.intensity > 0.25f) s->haptic((int)(30 + 50 * c.intensity), 25);
                }
                break;
            case Contact::PinDeck:
                if (s->clock - s->lastPinSound > 0.08 && c.intensity > 0.12f) {
                    s->lastPinSound = s->clock;
                    s->sound(BOWLING_SND_PIN_SETTLE, 0.25f + 0.4f * c.intensity, pan);
                }
                break;
            case Contact::Gutter:
                break;
        }
    }
}

}  // namespace

extern "C" {

}  // extern "C"

// A hall loaded ahead of the match (seats page): engine + scene + shaders + balls.
struct BowlingHall {
    Engine* engine = nullptr;
    std::unique_ptr<HallRenderer> hall;
    std::string scene, theme;
    int quality = 0;
    bool ready = false;
};

static backend::Backend backendOf(int b) {
    if (b == BOWLING_BACKEND_OPENGL) return backend::Backend::OPENGL;
    if (b == BOWLING_BACKEND_VULKAN) return backend::Backend::VULKAN;
    if (b == BOWLING_BACKEND_METAL) return backend::Backend::METAL;
    return backend::Backend::DEFAULT;
}

extern "C" {

BowlingHall* bowling_hall_preload(const char* sceneGlb, const char* themeId, int quality, int backend,
                                  const char* ballsDir, const char* ballSkins) {
    if (!sceneGlb) return nullptr;
    auto h = std::make_unique<BowlingHall>();
    h->scene = sceneGlb;
    h->theme = themeId ? themeId : "dark";
    h->quality = std::clamp(quality, 0, 2);
    h->engine = Engine::create(backendOf(backend));
    if (!h->engine) return nullptr;
    h->hall = std::make_unique<HallRenderer>(h->engine, h->quality, presetFor(h->theme.c_str()));
    if (ballsDir) h->hall->setBallsDir(ballsDir);
    if (!h->hall->beginScene(sceneGlb)) { h->hall.reset(); Engine::destroy(&h->engine); return nullptr; }
    h->hall->preloadBalls(splitCsv(ballSkins));
    return h.release();
}

int bowling_hall_step(BowlingHall* h) {
    if (!h) return 0;
    if (!h->ready) h->ready = h->hall->stepScene();
    return h->ready ? 1 : 0;
}

void bowling_hall_destroy(BowlingHall* h) {
    if (!h) return;
    h->hall.reset();
    if (h->engine) Engine::destroy(&h->engine);
    delete h;
}

BowlingSession* bowling_create(const BowlingConfig* c) { return bowling_create_with_hall(c, nullptr); }

BowlingSession* bowling_create_with_hall(const BowlingConfig* c, BowlingHall* pre) {
    // the preloaded hall is ours from here on: used if it is the same hall, else dropped
    std::unique_ptr<BowlingHall, void (*)(BowlingHall*)> owned(pre, bowling_hall_destroy);
    if (!c || !c->sceneGlb) return nullptr;
    auto s = std::make_unique<BowlingSession>();
    s->names = splitCsv(c->playerNames);
    if (s->names.empty() || s->names.size() > 4) return nullptr;
    std::vector<int> bots(s->names.size(), -1);
    auto botCsv = splitCsv(c->botSkills);
    for (size_t i = 0; i < bots.size() && i < botCsv.size(); i++) bots[i] = std::atoi(botCsv[i].c_str());

    const std::string theme = c->themeId ? c->themeId : "dark";
    if (owned && owned->scene == c->sceneGlb && owned->theme == theme && owned->quality == std::clamp(c->quality, 0, 2)) {
        // finish whatever the seats page had not done yet, then adopt it
        while (!owned->hall->sceneLoaded()) { owned->hall->stepScene(); std::this_thread::sleep_for(std::chrono::milliseconds(1)); }
        s->engine = owned->engine; owned->engine = nullptr;
        s->hall = std::move(owned->hall);
        owned.reset();
    } else {
        owned.reset();
        s->engine = Engine::create(backendOf(c->backend));
        if (!s->engine) return nullptr;
        s->hall = std::make_unique<HallRenderer>(s->engine, std::clamp(c->quality, 0, 2), presetFor(theme.c_str()));
        if (c->ballsDir) s->hall->setBallsDir(c->ballsDir);
        if (!s->hall->loadScene(c->sceneGlb)) { s->hall.reset(); Engine::destroy(&s->engine); return nullptr; }
    }

    auto physics = std::make_unique<JoltPhysics>();
    s->physics = physics.get();
    mb::GameOptions opt;
    opt.mode = s->names.size() == 1 ? mb::GameMode::Practice : mb::GameMode::Multiplayer;
    opt.localPlayerIndex = std::clamp(c->localPlayer, 0, (int)s->names.size() - 1);
    // Online watcher (localPlayer < 0): sits nowhere, replays everyone's throws.
    opt.spectator = c->online != 0 && c->localPlayer < 0;
    opt.passAndPlay = c->passAndPlay != 0;
    opt.online = c->online != 0;
    s->online = opt.online;
    mb::Language lang = mb::Language::Arabic;
    if (c->language) mb::languageFromCode(c->language, lang);
    opt.language = lang;
    try {
        s->game = std::make_unique<mb::Game>(s->names, std::move(physics), opt);
    } catch (...) {
        s->hall.reset();
        Engine::destroy(&s->engine);
        return nullptr;
    }
    for (size_t i = 0; i < bots.size(); i++)
        if (bots[i] >= 0) s->game->setPlayerBot((int)i, (mb::BotSkill)std::clamp(bots[i], 0, 3));
    s->game->setRenderer(s->hall.get());
    s->accessible = c->accessibleThrow != 0;
    s->skins = splitCsv(c->ballSkins);
    if (c->ballsDir) s->hall->setBallsDir(c->ballsDir);
    s->hall->preloadBalls(s->skins);
    s->game->startGame();
    return s.release();
}

void bowling_destroy(BowlingSession* s) {
    if (!s) return;
    s->game.reset();
    s->hall.reset();
    if (s->engine) Engine::destroy(&s->engine);
    delete s;
}

int bowling_set_surface(BowlingSession* s, void* win, int w, int h) {
    if (!s) return 0;
#ifdef BOWLING_DESKTOP
    if (!win) return s->hall->setHeadless(w, h) ? 1 : 0;
#endif
    return s->hall->setSurface(win, w, h) ? 1 : 0;
}

void bowling_resize(BowlingSession* s, int w, int h) { if (s) s->hall->resize(w, h); }

static void advance(BowlingSession* s, double dtIn) {
    float dt = (float)std::clamp(dtIn, 0.0, 0.1);
    s->clock += dt;
    mb::Game& g = *s->game;
    mb::GameState before = g.state();
    g.update(dt);
    mb::GameState st = g.state();
    if (st != s->lastState || before != st) {
        if (st != s->lastState) {
            // every shot change glides (no cuts)
            s->shotT = 0.0f;
            s->stateTime = 0.0f;
            if (st == mb::GameState::Replay) s->replayRot = quatf{1, 0, 0, 0};
        }
        s->lastState = st;
    } else {
        s->stateTime += dt;
    }
    emitContacts(s);
    emitCoreEvents(s);
    if (s->online) netFlush(s, false);

    // Ball + pins for the renderer: live physics, or the replay sample.
    float3 ball = toF3(g.ballPosition());
    HallRenderer& hall = *s->hall;
    {
        const int cp = g.currentPlayer();
        if (!(cp < (int)s->skins.size() && hall.setBallSkin(s->skins[cp]))) hall.setBallTint(cp);
    }
    // Picked up: while the player holds the ball it rises like it's in a real hand,
    // and drops back (or onto the lane when thrown) when the finger lifts.
    {
        const float target = (st == mb::GameState::Aiming && s->touchActive) ? 1.0f : 0.0f;
        const float rate = target > s->lift ? dt / 0.16f : dt / 0.12f;
        s->lift = target > s->lift ? std::min(target, s->lift + rate) : std::max(target, s->lift - rate);
    }
    const float liftY = kLiftM * smoothstep(s->lift);
    if (st == mb::GameState::Rolling || st == mb::GameState::PinSettle || st == mb::GameState::Scoring) {
        float q[4];
        s->physics->ballRotation(q);
        hall.setBall(ball + float3{0, liftY, 0}, quatf(q[3], q[0], q[1], q[2]));
        hall.setPins(s->physics->pinStates());
    } else if (st == mb::GameState::Replay) {
        // The core pushes replay ball/pins through syncBall/syncPinStates;
        // spin the ball from its travel so it still rolls in slow motion.
        float3 rb = hall.syncedBall();
        float3 d = rb - s->lastReplayBall;
        float dist = length(d);
        if (dist > 1e-4f && dist < 1.0f) {
            float3 axis = normalize(cross(float3{0, 1, 0}, d));
            s->replayRot = quatf::fromAxisAngle(axis, dist / 0.108f) * s->replayRot;
        }
        s->lastReplayBall = rb;
        hall.setBall(rb, s->replayRot);
    } else {
        // Turn starts: the ball rolls in from the ball return (right side) and stops in the middle
        float x = g.aimOffset();
        quatf rot{1, 0, 0, 0};
        if (st == mb::GameState::Aiming && s->stateTime < kRollInS) {
            const float u = s->stateTime / kRollInS;
            const float e = 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);  // eases to a stop
            const float off = kRollInFromM * (1.0f - e);
            x += off;
            rot = quatf::fromAxisAngle(float3{0, 0, 1}, off / 0.108f);
        }
        hall.setBall({x, 0.108f + liftY, 1.2f}, rot);
        hall.setPins(s->physics->pinStates());
    }

    float3 pos, look;
    cameraFor(s, dt, pos, look);
    s->shotT += dt;
    if (!s->camInit) { s->camInit = true; s->camPos = pos; s->camLook = look; }
    else if (dt > 0) {
        pos = smoothDamp(s->camPos, pos, s->camVel, shotSmooth(s, false), dt);
        look = smoothDamp(s->camLook, look, s->lookVel, shotSmooth(s, true), dt);
    }
    if (s->camForced) { pos = s->forcedPos; look = s->forcedLook; }
    s->camPos = pos;
    s->camLook = look;
    hall.setCamera(pos, look);
}

static bool warmUp(BowlingSession* s, double dt) {
    if (s->ready) return true;
    s->hall->pump();
    s->warm += std::clamp(dt, 0.0, 0.1);
    // 8 s cap: never trap a player on the loading screen if a driver never answers.
    if ((s->hall->shadersReady() && s->hall->hasSurface()) || s->warm > 8.0) {
        // One hidden frame under the loading screen builds the post-effects
        // (bloom, AO, tone map) too, so the first visible frame is not a hitch.
        advance(s, 0.0);
        s->hall->draw();
        s->ready = true;
        return false;
    }
    return false;
}

int bowling_ready(BowlingSession* s) { return s && s->ready ? 1 : 0; }

int bowling_frame(BowlingSession* s, double dt) {
    if (!s) return -1;
    if (!warmUp(s, dt)) return (int)s->game->state();
    advance(s, dt);
    s->hall->draw();
    return (int)s->game->state();
}

static constexpr float kAimStepM = 0.06f;  // one heard/felt step of the ball's start position
static void aimFeedback(BowlingSession* s);
// The spoken position: 5 steps each side of the centre (matches the announcement).
static int aimSayStep(float aim) { return (int)std::lround(aim / (cfg::kMaxAimOffsetM / 5.0f)); }

void bowling_touch(BowlingSession* s, int action, float x, float y, double t) {
    if (!s) return;
    mb::Game& g = *s->game;
    if (action == BOWLING_TOUCH_DOWN) {
        if (g.state() == mb::GameState::Replay) { g.skipReplay(); return; }
        if (g.state() == mb::GameState::CameraMoveToLane || g.state() == mb::GameState::SeatedPov) {
            g.skipCameraMove();
            return;
        }
    }
    if (s->accessible) {
        if (action == BOWLING_TOUCH_DOWN) g.accessibleTapDown(x, y, t);
        else if (action == BOWLING_TOUCH_MOVE) g.accessibleTouchMove(x, y, t);
        else if (action == BOWLING_TOUCH_UP) g.accessibleTapUp(x, y, t);
        return;
    }
    if (g.state() != mb::GameState::Aiming || !g.isLocalTurn() || g.isBotPlayer(g.currentPlayer())) {
        s->touch.clear();
        s->touchActive = false;
        return;
    }
    switch (action) {
        case BOWLING_TOUCH_DOWN:
            s->touch.clear();
            s->touch.push_back({x, y, t});
            s->touchActive = true;
            s->dragAim = false;
            s->aimAtDown = g.aimOffset();
            s->aimStep = (int)std::lround(s->aimAtDown / kAimStepM);
            s->aimSay = aimSayStep(s->aimAtDown);
            s->aimSaid = false;
            break;
        case BOWLING_TOUCH_MOVE: {
            if (!s->touchActive) break;
            s->touch.push_back({x, y, t});
            const auto& a = s->touch.front();
            float dx = x - a.x, dy = y - a.y;
            // Sideways drag before any upward flick slides the ball along the
            // approach (aim); an upward flick throws.
            if (!s->dragAim && std::fabs(dx) > 0.03f && std::fabs(dx) > std::fabs(dy) * 1.4f) s->dragAim = true;
            if (s->dragAim) {
                g.setAimOffset(clampf(s->aimAtDown + dx * 1.4f, -cfg::kMaxAimOffsetM, cfg::kMaxAimOffsetM));
                // Every 6 cm the ball passes: a tick from its side (stereo) and a
                // light pulse; the centre has its own tone, so a blind player
                // dragging the ball hears and feels exactly where it stands.
                const int step = (int)std::lround(g.aimOffset() / kAimStepM);
                if (step != s->aimStep) { s->aimStep = step; aimFeedback(s); }
                // The screen reader speaks the position with the tone, while dragging:
                // «2 من 5 يمين»، «0» في النص
                const int say = aimSayStep(g.aimOffset());
                if (say != s->aimSay) { s->aimSay = say; s->aimSaid = true; g.adjustAimOffset(0.0f); }
            }
            break;
        }
        case BOWLING_TOUCH_UP: {
            if (!s->touchActive) break;
            s->touch.push_back({x, y, t});
            s->touchActive = false;
            if (s->dragAim) {
                // a drag that ends with a fast upward flick still throws
                const auto& b = s->touch.back();
                size_t k = s->touch.size() - 1;
                while (k > 0 && b.t - s->touch[k - 1].t < 0.09) k--;
                float vy = (b.y - s->touch[k].y) / (float)std::max(1e-3, b.t - s->touch[k].t);
                if (vy > -0.9f) {
                    if (!s->aimSaid) g.adjustAimOffset(0.0f);  // ball placed: say where (unless the drag already said it)
                    break;
                }
            }
            // Velocity over the last ~90 ms of the gesture.
            const auto& b = s->touch.back();
            size_t k = s->touch.size() - 1;
            while (k > 0 && b.t - s->touch[k - 1].t < 0.09) k--;
            const auto& a = s->touch[k == s->touch.size() - 1 && k > 0 ? k - 1 : k];
            float dtt = (float)std::max(1e-3, b.t - a.t);
            float vx = (b.x - a.x) / dtt, vy = (b.y - a.y) / dtt;
            const auto& first = s->touch.front();
            float travel = first.y - b.y;
            if (vy > -0.6f || travel < 0.08f) break;  // not a throw
            // curve: lateral bow of the path relative to its chord
            float curve = 0.0f;
            if (s->touch.size() > 4) {
                const auto& mid = s->touch[s->touch.size() / 2];
                float chordX = first.x + (b.x - first.x) * ((mid.y - first.y) / std::min(-1e-3f, b.y - first.y));
                curve = clampf((mid.x - chordX) * -8.0f, -1, 1);
            }
            mb::Flick f;
            f.startX = 0.5f + g.aimOffset() / (2.0f * cfg::kMaxAimOffsetM);
            f.velocityX = vx;
            f.velocityY = vy;
            f.curve = curve;
            g.throwFromFlick(f);
            break;
        }
        default:
            s->touch.clear();
            s->touchActive = false;
            break;
    }
}

void bowling_tilt(BowlingSession* s, float roll, float pitch, float dt) {
    if (!s) return;
    mb::TiltSample t;
    t.rollRad = roll;
    t.pitchRad = pitch;
    t.timestampSeconds = s->clock;
    s->game->onTiltSample(t, dt);
}

void bowling_calibrate(BowlingSession* s, float roll, float pitch) {
    if (!s) return;
    mb::TiltSample t;
    t.rollRad = roll;
    t.pitchRad = pitch;
    s->game->calibrateMotion(t);
}

int bowling_ball_screen(BowlingSession* s, float out[3]) {
    if (!s || !s->hall || !out) return 0;
    mb::Game& g = *s->game;
    if (g.state() != mb::GameState::Aiming || !g.isLocalTurn() || g.isBotPlayer(g.currentPlayer())) return 0;
    return s->hall->ballOnScreen(out) ? 1 : 0;
}

void bowling_nudge_aim(BowlingSession* s, float d) {
    if (!s || !s->game->adjustAimOffset(d)) return;
    aimFeedback(s);
}

void bowling_nudge_aim_quiet(BowlingSession* s, float d) {
    if (!s || !s->game->setAimOffset(s->game->aimOffset() + d)) return;
    aimFeedback(s);  // the tone and the vibration stay
}

// Hear and feel where the ball now stands (blind players): a tick from the
// ball's side, and a distinct tone + double pulse right at the centre.
static void aimFeedback(BowlingSession* s) {
    const float aim = s->game->aimOffset();
    if (std::fabs(aim) < kAimStepM * 0.5f) {
        s->sound(BOWLING_SND_CENTRE, 0.7f, 0.0f);
        s->haptic(60, 60);
    } else {
        s->sound(BOWLING_SND_UI_TAP, 0.6f, clampf(aim / 0.45f, -0.9f, 0.9f));
        s->haptic(25, 15);
    }
}

void bowling_skip(BowlingSession* s) {
    if (!s) return;
    if (s->game->state() == mb::GameState::Replay) s->game->skipReplay();
    else s->game->skipCameraMove();
}

void bowling_set_accessible_throw(BowlingSession* s, int on) { if (s) s->accessible = on != 0; }

int bowling_poll_event(BowlingSession* s, BowlingEvent* out) {
    if (!s || !out || s->events.empty()) return 0;
    *out = s->events.front();
    s->events.pop_front();
    return 1;
}

void bowling_hud(BowlingSession* s, BowlingHud* h) {
    if (!s || !h) return;
    std::memset(h, 0, sizeof *h);
    mb::Game& g = *s->game;
    h->state = (int)g.state();
    h->currentPlayer = g.currentPlayer();
    h->playerCount = g.playerCount();
    const mb::ScoreCard& cur = g.scoreCard(g.currentPlayer());
    h->frame = cur.currentFrame();
    {
        // ball number within the current frame
        const auto& r = cur.rolls();
        int f = 1, ballInFrame = 1;
        size_t i = 0;
        while (i < r.size() && f < 10) {
            if (r[i] == 10) { i++; f++; continue; }
            if (i + 1 < r.size()) { i += 2; f++; } else { ballInFrame = 2; i++; }
        }
        if (f == 10) ballInFrame = (int)(r.size() - i) + 1;
        h->ball = ballInFrame;
    }
    h->localTurn = g.isLocalTurn() && !g.isBotPlayer(g.currentPlayer());
    h->isBot = g.isBotPlayer(g.currentPlayer());
    h->armed = g.throwArmed();
    h->standing = g.standingPins();
    h->replay = g.state() == mb::GameState::Replay;
    h->aim = g.aimOffset();
    for (int p = 0; p < g.playerCount() && p < 4; p++) {
        const mb::ScoreCard& c = g.scoreCard(p);
        h->totals[p] = c.runningTotal();
        auto fs = c.frameScores();
        for (int f = 0; f < 10; f++) h->frameScores[p][f] = f < (int)fs.size() && fs[f] ? *fs[f] : -1;
        std::snprintf(h->marks[p], sizeof h->marks[p], "%s", marksFor(c).c_str());
    }
    if (g.state() == mb::GameState::Rolling) {
        mb::Vec3 b = g.ballPosition(), v = s->physics->ballVelocity();
        float speed = std::sqrt(v.x * v.x + v.z * v.z);
        bool onLane = b.y < 0.2f && b.z > -22.9f;
        h->rollGain = onLane ? clampf(speed / 7.0f, 0, 1) * (s->physics->ballInGutter() ? 0.6f : 0.9f) : 0.0f;
        h->rollPan = clampf(b.x / 0.6f, -1, 1);
        h->rollRate = s->physics->ballInGutter() ? 0.8f : 0.85f + clampf(speed / 30.0f, 0, 0.35f);
    }
    h->tilt = clampf(g.motionSteering().steeringAcceleration() / cfg::kMaxSteeringAccelMps2, -1, 1);
}

// ---- online ----
namespace {
// Minimal reader for the flat relay messages (see bowling_engine.h).
bool jsonInt(const std::string& j, const char* key, long long& out) {
    std::string k = std::string("\"") + key + "\":";
    size_t at = j.find(k);
    if (at == std::string::npos) return false;
    at += k.size();
    while (at < j.size() && j[at] == ' ') at++;
    char* end = nullptr;
    out = std::strtoll(j.c_str() + at, &end, 10);
    return end != j.c_str() + at;
}
std::string jsonStr(const std::string& j, const char* key) {
    std::string k = std::string("\"") + key + "\":\"";
    size_t at = j.find(k);
    if (at == std::string::npos) return {};
    at += k.size();
    size_t e = j.find('"', at);
    return e == std::string::npos ? std::string() : j.substr(at, e - at);
}
std::vector<std::int32_t> jsonArr(const std::string& j, const char* key) {
    std::vector<std::int32_t> v;
    std::string k = std::string("\"") + key + "\":[";
    size_t at = j.find(k);
    if (at == std::string::npos) return v;
    const char* p = j.c_str() + at + k.size();
    while (*p && *p != ']') {
        char* end = nullptr;
        long x = std::strtol(p, &end, 10);
        if (end == p) { p++; continue; }
        v.push_back((std::int32_t)x);
        p = end;
        while (*p == ',' || *p == ' ') p++;
    }
    return v;
}
}  // namespace

const char* bowling_net_take(BowlingSession* s) {
    if (!s || s->netOut.empty()) return nullptr;
    s->netCur = std::move(s->netOut.front());
    s->netOut.pop_front();
    return s->netCur.c_str();
}

void bowling_net_apply(BowlingSession* s, const char* json) {
    if (!s || !json || !s->online) return;
    mb::Game& g = *s->game;
    const std::string j(json);
    const std::string t = jsonStr(j, "t");
    long long p = -1;
    if (!jsonInt(j, "p", p) || p < 0 || p >= g.playerCount()) return;
    if (t == "driver") {
        // The room picked the phone that throws for the bots.
        // "me":1 = the app saw its own account in "u" (also a watcher, when only bots play)
        long long d = -1, me = 0;
        jsonInt(j, "d", d);
        jsonInt(j, "me", me);
        g.setBotDriver(me == 1 || (d >= 0 && (int)d == g.localPlayer()));
        return;
    }
    if (t == "bot") {
        // A player left the table: a bot finishes the match for them.
        if ((int)p != g.localPlayer()) g.setPlayerBot((int)p, mb::BotSkill::Casual);
        return;
    }
    // Our own messages come back from the room: our seat, or the bot we threw for.
    const bool self = (int)p == g.localPlayer() || (int)p == s->droveSeat;
    if (t == "throw") {
        long long autoThrow = 0;
        jsonInt(j, "auto", autoThrow);
        if (self && !autoThrow) return;  // our own echo
        if (self) {
            // The server threw for us (time ran out). Ignore if we already threw.
            if (s->netLocal || g.state() == mb::GameState::Rolling || g.state() == mb::GameState::PinSettle) return;
            s->acceptSelf = true;
        }
        long long a = 0, ang = 0, w = 650, sp = 0;
        jsonInt(j, "a", a); jsonInt(j, "g", ang); jsonInt(j, "w", w); jsonInt(j, "s", sp);
        mb::QuantizedThrow q;
        q.aimOffsetMm = (std::int32_t)a; q.launchAngleMdeg = (std::int32_t)ang;
        q.powerPermille = (std::int32_t)w; q.spinPermille = (std::int32_t)sp;
        if (!mb::isLegalThrow(q)) return;
        g.netThrow((int)p, mb::dequantizeThrow(q));
        return;
    }
    if (self && !s->acceptSelf) {
        // The room settled our throw while it was still rolling here (we were
        // gone too long): take its result so every device keeps the same score.
        if (t == "result" && s->netLocal) {
            long long m = 0x3FF;
            jsonInt(j, "m", m);
            g.netLocalResult((mb::PinMask)(m & 0x3FF));
            s->netLocal = false;
        }
        if (t == "result" && (int)p == s->droveSeat) s->droveSeat = -1;
        return;
    }
    if (t == "steer") {
        long long k = 0;
        jsonInt(j, "k", k);
        auto v = jsonArr(j, "v");
        if (k >= 0 && !v.empty()) g.netSteer((int)p, (std::uint32_t)k, v.data(), (int)v.size());
    } else if (t == "done") {
        long long n = 0;
        jsonInt(j, "n", n);
        g.netDone((int)p, (std::uint32_t)std::max(0LL, n));
    } else if (t == "result") {
        long long m = 0x3FF;
        jsonInt(j, "m", m);
        g.netResult((int)p, (mb::PinMask)(m & 0x3FF));
        if (self) s->acceptSelf = false;
        if ((int)p == s->droveSeat) s->droveSeat = -1;
    }
}

int bowling_net_waiting(BowlingSession* s) { return s && s->game->waitingForResult() ? 1 : 0; }

int bowling_ball_count(void) { return (int)mb::allBallSkins().size(); }
const char* bowling_ball_id(int i) {
    const auto& b = mb::allBallSkins();
    return i >= 0 && i < (int)b.size() ? b[i].id.c_str() : "";
}
const char* bowling_ball_name(int i, const char* language) {
    const auto& b = mb::allBallSkins();
    if (i < 0 || i >= (int)b.size()) return "";
    mb::Language lang = mb::Language::Arabic;
    if (language) mb::languageFromCode(language, lang);
    return b[i].name(lang).c_str();
}
void bowling_ball_colour(int i, float rgb[3]) {
    const auto& b = mb::allBallSkins();
    if (!rgb || i < 0 || i >= (int)b.size()) return;
    for (int k = 0; k < 3; k++) rgb[k] = b[i].colourRgb[k];
}

#ifdef BOWLING_DESKTOP
void bowling_debug_step(BowlingSession* s, double dt) { advance(s, dt); }
int bowling_debug_pending(BowlingSession* s) { return s->hall->pendingCompiles(); }
void bowling_debug_ball(BowlingSession* s, float out[3]) {
    const auto p = s->game->ballPosition();
    out[0] = p.x; out[1] = p.y; out[2] = p.z;
}
void bowling_debug_camera(BowlingSession* s, const float* pos, const float* look) {
    s->camForced = true;
    s->forcedPos = {pos[0], pos[1], pos[2]};
    s->forcedLook = {look[0], look[1], look[2]};
}
int bowling_debug_capture(BowlingSession* s, double dt, unsigned char* rgba) {
    advance(s, dt);
    std::vector<uint8_t> px;
    if (!s->hall->drawAndRead(px)) return 0;
    std::memcpy(rgba, px.data(), px.size());
    return 1;
}
#endif

const char* bowling_player_name(BowlingSession* s, int p) {
    if (!s || p < 0 || p >= (int)s->names.size()) return "";
    return s->names[p].c_str();
}

}  // extern "C"
