#include "majlisak/bowling/DisplayProfile.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {

float verticalFovForAspect(float aspectRatio) {
    // Reference: 58 degrees vertical at a tall-phone aspect (~0.46).
    // Wider portrait screens (tablets, foldables) need less vertical FOV to
    // keep the same horizontal framing; narrower screens need a bit more.
    float aspect = std::clamp(aspectRatio, 0.35f, 0.95f);
    float fov = 58.0f * std::pow(0.46f / aspect, 0.35f);
    return std::clamp(fov, 46.0f, 66.0f);
}

DisplayProfile computeDisplayProfile(const DisplayInput& in) {
    DisplayProfile out;
    const int w = std::max(in.widthPx, 1);
    const int h = std::max(in.heightPx, 1);
    out.aspectRatio = static_cast<float>(w) / static_cast<float>(h);
    out.safeTopPx = std::max(in.safeTopPx, 0);
    out.safeBottomPx = std::max(in.safeBottomPx, 0);
    out.safeLeftPx = std::max(in.safeLeftPx, 0);
    out.safeRightPx = std::max(in.safeRightPx, 0);
    out.usableWidthPx = std::max(1, w - out.safeLeftPx - out.safeRightPx);
    out.usableHeightPx = std::max(1, h - out.safeTopPx - out.safeBottomPx);

    // Device class: explicit flags win, aspect is the fallback signal.
    if (in.isFoldableOpen || (out.aspectRatio > 0.72f && !in.isTablet))
        out.deviceClass = DeviceClass::Foldable;
    else if (in.isTablet || out.aspectRatio > 0.62f)
        out.deviceClass = DeviceClass::Tablet;
    else
        out.deviceClass = DeviceClass::Phone;

    out.verticalFovDeg = verticalFovForAspect(out.aspectRatio);
    const float halfV = out.verticalFovDeg * 0.5f * 3.14159265f / 180.0f;
    out.horizontalFovDeg =
        2.0f * std::atan(std::tan(halfV) * out.aspectRatio) * 180.0f /
        3.14159265f;

    // Quality by device power. Old Android 7-era hardware lands in Low:
    // 512 textures, no reflections/soft shadows/bloom, reduced render scale.
    const float power = std::clamp(in.gpuScore, 0.0f, 1.0f) * 0.75f +
                        std::clamp(in.totalRamMb / 8192.0f, 0.0f, 1.0f) * 0.25f;
    if (power >= 0.78f) out.quality = QualityTier::Ultra;
    else if (power >= 0.55f) out.quality = QualityTier::High;
    else if (power >= 0.32f) out.quality = QualityTier::Medium;
    else out.quality = QualityTier::Low;

    switch (out.quality) {
        case QualityTier::Ultra:
            out.textureSize = 1024; out.reflections = true;
            out.softShadows = true; out.bloom = true; out.renderScale = 1.0f;
            break;
        case QualityTier::High:
            out.textureSize = 1024; out.reflections = true;
            out.softShadows = true; out.bloom = true; out.renderScale = 0.9f;
            break;
        case QualityTier::Medium:
            out.textureSize = 1024; out.reflections = false;
            out.softShadows = false; out.bloom = true; out.renderScale = 0.8f;
            break;
        case QualityTier::Low:
            out.textureSize = 512; out.reflections = false;
            out.softShadows = false; out.bloom = false; out.renderScale = 0.65f;
            break;
    }

    // 120 fps only when the panel supports it AND the device is strong
    // enough to hold it; everyone else runs a stable 60.
    out.targetFps = (in.refreshRateHz >= 119.0f &&
                     out.quality >= QualityTier::High) ? 120 : 60;

    out.backend = in.isApple ? GraphicsBackend::Metal
                  : in.vulkanSupported ? GraphicsBackend::Vulkan
                                       : GraphicsBackend::OpenGlEs3;
    return out;
}

}  // namespace majlisak::bowling
