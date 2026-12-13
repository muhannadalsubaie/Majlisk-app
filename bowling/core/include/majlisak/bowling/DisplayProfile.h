#pragma once

namespace majlisak::bowling {

// Portrait on ALL devices (phones, Samsung tablets, iPad). The layout,
// camera FOV and quality adapt automatically to the screen and to device
// power: 120 fps when the display/device supports it, otherwise 60.
enum class DeviceClass : int { Phone = 0, Tablet = 1, Foldable = 2 };
enum class QualityTier : int { Low = 0, Medium = 1, High = 2, Ultra = 3 };
enum class GraphicsBackend : int {
    Metal = 0,        // iOS / iPadOS
    Vulkan = 1,       // Android when supported
    OpenGlEs3 = 2     // Android fallback (Filament chooses)
};

struct DisplayInput {
    int widthPx = 1080;
    int heightPx = 2400;
    float densityDpi = 420.0f;
    float refreshRateHz = 60.0f;   // panel maximum (60 / 90 / 120)
    float gpuScore = 0.5f;         // 0..1 relative GPU power estimate
    int totalRamMb = 4096;
    bool isTablet = false;
    bool isFoldableOpen = false;
    bool vulkanSupported = false;
    bool isApple = false;
    // Safe-area insets in pixels (notch / punch hole / home indicator).
    int safeTopPx = 0, safeBottomPx = 0, safeLeftPx = 0, safeRightPx = 0;
};

struct DisplayProfile {
    DeviceClass deviceClass = DeviceClass::Phone;
    QualityTier quality = QualityTier::Medium;
    GraphicsBackend backend = GraphicsBackend::OpenGlEs3;
    int targetFps = 60;            // 120 only when supported + powerful
    float aspectRatio = 0.45f;     // width / height, portrait < 1
    float verticalFovDeg = 58.0f;  // adapted so the lane fits every aspect
    float horizontalFovDeg = 30.0f;
    int textureSize = 1024;        // 512 variant on weak devices
    bool reflections = true;
    bool softShadows = true;
    bool bloom = true;
    float renderScale = 1.0f;      // dynamic resolution headroom
    // Usable rect after safe areas, in pixels.
    int usableWidthPx = 0, usableHeightPx = 0;
    int safeTopPx = 0, safeBottomPx = 0, safeLeftPx = 0, safeRightPx = 0;
};

// Pure function (unit-tested): same input -> same profile on both platforms.
DisplayProfile computeDisplayProfile(const DisplayInput& input);

// Vertical FOV that keeps the lane width framed at a given portrait aspect.
float verticalFovForAspect(float aspectRatio);

}  // namespace majlisak::bowling
