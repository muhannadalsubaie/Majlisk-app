#pragma once
#include "DisplayProfile.h"
#include <string>
#include <vector>

namespace majlisak::bowling {

// ---------------------------------------------------------------------------
// FIXED screen layout. The bowling screen never scrolls and never moves
// like a browser page: portrait is locked, overscroll/bounce is disabled
// in the bridges, and every UI element is ANCHORED to a fixed edge/corner
// inside the safe area. Different screen sizes are absorbed by:
//   * camera FOV adaptation (DisplayProfile::verticalFovDeg),
//   * anchor offsets in density-independent pixels (dp),
//   * safe-area insets (notch / punch hole / home indicator),
//   * DPI scaling clamped so buttons stay finger-sized on every device.
// Elements never change anchor, order, or relative position between aspect
// ratios (19.5:9 phones, 16:9 phones, 4:3 tablets, foldables): only the
// empty 3D space between the anchored bars grows or shrinks.
// ---------------------------------------------------------------------------

enum class Anchor : int {
    TopStart = 0, TopCenter, TopEnd,
    CenterStart, Center, CenterEnd,
    BottomStart, BottomCenter, BottomEnd
};

struct LayoutElementDef {
    std::string id;
    Anchor anchor;
    float offsetXDpd = 0.0f;  // inward from the anchored edge, dp
    float offsetYDpd = 0.0f;
    float widthDp = 48.0f;
    float heightDp = 48.0f;
};

struct LayoutRect {
    std::string id;
    Anchor anchor;
    float xPx = 0, yPx = 0, widthPx = 0, heightPx = 0;
    // Normalised centre (0..1 of usable area) for anchor-table checks.
    float centreX01 = 0, centreY01 = 0;
};

// The fixed element set (app chrome around the clean 3D scene; the scene
// itself has no HUD). Order is stable and part of the spec.
const std::vector<LayoutElementDef>& fixedLayoutElements();

// Compute pixel rects for a display. Pure function, unit-tested across
// aspect ratios: anchored elements stay glued to their edge/corner.
std::vector<LayoutRect> computeFixedLayout(const DisplayInput& input,
                                           const DisplayProfile& profile);

// dp -> px scale for a display, clamped so UI neither shrinks below touch
// size on dense phones nor balloons on tablets.
float layoutScalePxPerDp(const DisplayInput& input);

}  // namespace majlisak::bowling
