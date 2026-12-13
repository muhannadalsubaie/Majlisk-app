#pragma once
#include "Localization.h"
#include <string>
#include <vector>

namespace majlisak::bowling {

// Complete design themes for the HALL: lane design/textures, sofa colour,
// walls and backgrounds, neon colour+glow, carpet, trim, score-screen
// accent and lighting change together. Ball colour/pattern is a SEPARATE
// independent catalog below: changing theme never changes the selected
// ball, and changing ball never changes the theme. Both selections persist
// separately. Definitions live in the core (mirrored by themes.json).
//
// Texture path convention (asset pack):
//   textures/themes/<theme-id>/lane_wood_{baseColor,normal,roughness,metallic}.png
//   themes/<theme-id>/dark_wall_*.png, leather_dark_*.png (sofa),
//   carpet_dark_*.png, gold_trim_*.png, score_screen_*.png,
//   neon_majlisak_{baseColor,emissive}.png
// Ball textures live outside themes: textures/balls/<id>_*.png
// 512 variants mirror the same paths under textures_512/.
struct BallSkinDef {
    std::string id;          // e.g. "black_gold_marble" (matches asset pack)
    std::string nameAr;
    std::string nameEn;
    std::string nameFr;
    std::string textureBase; // textures/balls/<id>
    float colourRgb[3];
    bool free = false;       // 2 balls free, rest coin-unlocked
    int coinPrice = 0;
    const std::string& name(Language language) const {
        return language == Language::English ? nameEn
             : language == Language::French ? nameFr : nameAr;
    }
};

struct Theme {
    std::string id;
    std::string nameAr;
    std::string nameEn;
    std::string nameFr;
    bool free = false;       // 2 themes free, rest coin-unlocked
    int coinPrice = 0;
    const std::string& name(Language language) const {
        return language == Language::English ? nameEn
             : language == Language::French ? nameFr : nameAr;
    }
    std::string textureDir;              // themes/<id>
    float sofaColourRgb[3];
    float wallColourRgb[3];
    float neonColourRgb[3];
    float neonGlowStrength;
    float carpetColourRgb[3];
    float trimColourRgb[3];
    float scoreAccentRgb[3];
    float laneTintRgb[3];
    float iblIntensity;
    float keyLightLux;
    float keyLightColourRgb[3];
};

const std::vector<Theme>& allThemes();
const Theme& defaultTheme();                    // Royal Gold
const Theme* findTheme(const std::string& id);  // nullptr if unknown

// Independent ball catalog (NOT part of any theme).
const std::vector<BallSkinDef>& allBallSkins();
const BallSkinDef& defaultBallSkin();                    // Black Gold Marble
const BallSkinDef* findBallSkin(const std::string& id); // nullptr if unknown

// Persisted selections, stored separately so one never clobbers the other.
struct SelectionState {
    std::string themeId = "royal_gold";
    std::string ballId = "black_gold_marble";
    std::string serialize() const;                 // "theme=..;ball=.."
    static SelectionState deserialize(const std::string& text);
};

}  // namespace majlisak::bowling
