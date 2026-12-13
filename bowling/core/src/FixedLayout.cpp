#include "majlisak/bowling/FixedLayout.h"
#include <algorithm>

namespace majlisak::bowling {

const std::vector<LayoutElementDef>& fixedLayoutElements() {
    // Anchors are mirrored automatically for RTL by the app UI layer
    // (Start/End); the core layout is direction-agnostic.
    static const std::vector<LayoutElementDef> elements = {
        // id, anchor, offsetX dp, offsetY dp, width dp, height dp
        {"pause_button",    Anchor::TopStart,     16, 12, 48, 48},
        {"score_bar",       Anchor::TopCenter,     0, 12, 220, 56},
        {"voice_button",    Anchor::TopEnd,       16, 12, 48, 48},
        {"turn_banner",     Anchor::TopCenter,     0, 76, 260, 40},
        {"theme_button",    Anchor::BottomStart,  16, 20, 64, 64},
        {"ball_button",     Anchor::BottomEnd,    16, 20, 64, 64},
        {"throw_hint",      Anchor::BottomCenter,  0, 24, 240, 44},
        {"replay_skip",     Anchor::BottomCenter,  0, 84, 160, 48},
        {"aim_indicator",   Anchor::BottomCenter,  0, 140, 200, 36},
    };
    return elements;
}

float layoutScalePxPerDp(const DisplayInput& input) {
    // 160 dpi = 1 px/dp baseline; clamp the effective scale so a 560-dpi
    // phone and a 220-dpi tablet both get sane, touchable buttons.
    float scale = input.densityDpi / 160.0f;
    return std::clamp(scale, 1.0f, 3.5f);
}

std::vector<LayoutRect> computeFixedLayout(const DisplayInput& input,
                                           const DisplayProfile& profile) {
    const float scale = layoutScalePxPerDp(input);
    const float usableW = static_cast<float>(profile.usableWidthPx);
    const float usableH = static_cast<float>(profile.usableHeightPx);
    const float originX = static_cast<float>(profile.safeLeftPx);
    const float originY = static_cast<float>(profile.safeTopPx);

    std::vector<LayoutRect> rects;
    for (const auto& def : fixedLayoutElements()) {
        LayoutRect r;
        r.id = def.id;
        r.anchor = def.anchor;
        r.widthPx = std::min(def.widthDp * scale, usableW);
        r.heightPx = std::min(def.heightDp * scale, usableH);
        const float ox = def.offsetXDpd * scale;
        const float oy = def.offsetYDpd * scale;

        const int col = static_cast<int>(def.anchor) % 3;  // 0 start 1 centre 2 end
        const int row = static_cast<int>(def.anchor) / 3;  // 0 top 1 centre 2 bottom
        r.xPx = originX + (col == 0 ? ox
                           : col == 2 ? usableW - ox - r.widthPx
                                      : (usableW - r.widthPx) * 0.5f);
        r.yPx = originY + (row == 0 ? oy
                           : row == 2 ? usableH - oy - r.heightPx
                                      : (usableH - r.heightPx) * 0.5f);
        // Hard clamp inside the usable area: nothing ever leaves the screen
        // or shifts to make room; the 3D view absorbs size differences.
        r.xPx = std::clamp(r.xPx, originX, originX + usableW - r.widthPx);
        r.yPx = std::clamp(r.yPx, originY, originY + usableH - r.heightPx);
        r.centreX01 = usableW > 0 ? (r.xPx - originX + r.widthPx * 0.5f) / usableW : 0;
        r.centreY01 = usableH > 0 ? (r.yPx - originY + r.heightPx * 0.5f) / usableH : 0;
        rects.push_back(r);
    }
    return rects;
}

}  // namespace majlisak::bowling
