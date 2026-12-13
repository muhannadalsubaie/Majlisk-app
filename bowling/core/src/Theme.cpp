#include "majlisak/bowling/Theme.h"
#include <utility>

namespace majlisak::bowling {
namespace {

std::vector<Theme> makeThemes() {
    std::vector<Theme> themes;

    Theme royal;
    royal.id = "royal_gold";
    royal.nameAr = "الذهبي الملكي";
    royal.nameEn = "Royal Gold"; royal.nameFr = "Or Royal";
    royal.free = true; royal.coinPrice = 0;
    royal.textureDir = "textures/themes/royal_gold";
    royal.sofaColourRgb[0] = 0.10f; royal.sofaColourRgb[1] = 0.32f; royal.sofaColourRgb[2] = 0.26f;  // emerald
    royal.wallColourRgb[0] = 0.10f; royal.wallColourRgb[1] = 0.08f; royal.wallColourRgb[2] = 0.07f;
    royal.neonColourRgb[0] = 1.00f; royal.neonColourRgb[1] = 0.78f; royal.neonColourRgb[2] = 0.40f;  // #FFC766
    royal.neonGlowStrength = 3.5f;
    royal.carpetColourRgb[0] = 0.08f; royal.carpetColourRgb[1] = 0.07f; royal.carpetColourRgb[2] = 0.10f;
    royal.trimColourRgb[0] = 0.79f; royal.trimColourRgb[1] = 0.64f; royal.trimColourRgb[2] = 0.15f;  // #C9A227
    royal.scoreAccentRgb[0] = 1.00f; royal.scoreAccentRgb[1] = 0.80f; royal.scoreAccentRgb[2] = 0.41f;
    royal.laneTintRgb[0] = 1.00f; royal.laneTintRgb[1] = 0.96f; royal.laneTintRgb[2] = 0.90f;
    royal.iblIntensity = 12000.0f;
    royal.keyLightLux = 45000.0f;
    royal.keyLightColourRgb[0] = 1.00f; royal.keyLightColourRgb[1] = 0.88f; royal.keyLightColourRgb[2] = 0.72f;
    themes.push_back(royal);

    Theme violet;
    violet.id = "violet_nights";
    violet.nameAr = "ليالي البنفسج";
    violet.nameEn = "Violet Nights"; violet.nameFr = "Nuits Violettes";
    violet.free = false; violet.coinPrice = 800;
    violet.textureDir = "textures/themes/violet_nights";
    violet.sofaColourRgb[0] = 0.24f; violet.sofaColourRgb[1] = 0.12f; violet.sofaColourRgb[2] = 0.38f;
    violet.wallColourRgb[0] = 0.09f; violet.wallColourRgb[1] = 0.06f; violet.wallColourRgb[2] = 0.16f;
    violet.neonColourRgb[0] = 0.78f; violet.neonColourRgb[1] = 0.45f; violet.neonColourRgb[2] = 1.00f;
    violet.neonGlowStrength = 3.8f;
    violet.carpetColourRgb[0] = 0.10f; violet.carpetColourRgb[1] = 0.06f; violet.carpetColourRgb[2] = 0.18f;
    violet.trimColourRgb[0] = 0.75f; violet.trimColourRgb[1] = 0.70f; violet.trimColourRgb[2] = 0.90f;
    violet.scoreAccentRgb[0] = 0.85f; violet.scoreAccentRgb[1] = 0.60f; violet.scoreAccentRgb[2] = 1.00f;
    violet.laneTintRgb[0] = 0.94f; violet.laneTintRgb[1] = 0.90f; violet.laneTintRgb[2] = 1.00f;
    violet.iblIntensity = 10000.0f;
    violet.keyLightLux = 40000.0f;
    violet.keyLightColourRgb[0] = 0.90f; violet.keyLightColourRgb[1] = 0.82f; violet.keyLightColourRgb[2] = 1.00f;
    themes.push_back(violet);

    Theme redSea;
    redSea.id = "red_sea";
    redSea.nameAr = "البحر الأحمر";
    redSea.nameEn = "Red Sea"; redSea.nameFr = "Mer Rouge";
    redSea.free = true; redSea.coinPrice = 0;
    redSea.textureDir = "textures/themes/red_sea";
    redSea.sofaColourRgb[0] = 0.05f; redSea.sofaColourRgb[1] = 0.38f; redSea.sofaColourRgb[2] = 0.42f;
    redSea.wallColourRgb[0] = 0.05f; redSea.wallColourRgb[1] = 0.11f; redSea.wallColourRgb[2] = 0.15f;
    redSea.neonColourRgb[0] = 1.00f; redSea.neonColourRgb[1] = 0.45f; redSea.neonColourRgb[2] = 0.35f;
    redSea.neonGlowStrength = 3.2f;
    redSea.carpetColourRgb[0] = 0.06f; redSea.carpetColourRgb[1] = 0.14f; redSea.carpetColourRgb[2] = 0.18f;
    redSea.trimColourRgb[0] = 0.85f; redSea.trimColourRgb[1] = 0.55f; redSea.trimColourRgb[2] = 0.30f;
    redSea.scoreAccentRgb[0] = 1.00f; redSea.scoreAccentRgb[1] = 0.55f; redSea.scoreAccentRgb[2] = 0.40f;
    redSea.laneTintRgb[0] = 1.00f; redSea.laneTintRgb[1] = 0.94f; redSea.laneTintRgb[2] = 0.86f;
    redSea.iblIntensity = 13000.0f;
    redSea.keyLightLux = 48000.0f;
    redSea.keyLightColourRgb[0] = 1.00f; redSea.keyLightColourRgb[1] = 0.90f; redSea.keyLightColourRgb[2] = 0.80f;
    themes.push_back(redSea);

    Theme desert;
    desert.id = "desert_sands";
    desert.nameAr = "رمال الصحراء";
    desert.nameEn = "Desert Sands"; desert.nameFr = "Sables du Désert";
    desert.free = false; desert.coinPrice = 800;
    desert.textureDir = "textures/themes/desert_sands";
    desert.sofaColourRgb[0] = 0.55f; desert.sofaColourRgb[1] = 0.38f; desert.sofaColourRgb[2] = 0.22f;
    desert.wallColourRgb[0] = 0.20f; desert.wallColourRgb[1] = 0.14f; desert.wallColourRgb[2] = 0.09f;
    desert.neonColourRgb[0] = 1.00f; desert.neonColourRgb[1] = 0.72f; desert.neonColourRgb[2] = 0.38f;
    desert.neonGlowStrength = 3.0f;
    desert.carpetColourRgb[0] = 0.32f; desert.carpetColourRgb[1] = 0.20f; desert.carpetColourRgb[2] = 0.12f;
    desert.trimColourRgb[0] = 0.72f; desert.trimColourRgb[1] = 0.48f; desert.trimColourRgb[2] = 0.22f;
    desert.scoreAccentRgb[0] = 1.00f; desert.scoreAccentRgb[1] = 0.75f; desert.scoreAccentRgb[2] = 0.45f;
    desert.laneTintRgb[0] = 1.02f; desert.laneTintRgb[1] = 0.98f; desert.laneTintRgb[2] = 0.88f;
    desert.iblIntensity = 14000.0f;
    desert.keyLightLux = 52000.0f;
    desert.keyLightColourRgb[0] = 1.00f; desert.keyLightColourRgb[1] = 0.92f; desert.keyLightColourRgb[2] = 0.78f;
    themes.push_back(desert);

    return themes;
}

}  // namespace

const std::vector<Theme>& allThemes() {
    static const std::vector<Theme> themes = makeThemes();
    return themes;
}

const Theme& defaultTheme() { return allThemes().front(); }

const Theme* findTheme(const std::string& id) {
    for (const auto& theme : allThemes())
        if (theme.id == id) return &theme;
    return nullptr;
}

const std::vector<BallSkinDef>& allBallSkins() {
    // The 16 asset-pack balls. Exactly the first two are free; the rest are
    // coin-unlocked (see Economy.cpp, prices must stay in sync).
    static const std::vector<BallSkinDef> skins = {
        {"black_gold_marble", "الأسود الذهبي الرخامي", "Black Gold Marble", "Marbre Noir et Or", "textures/balls/black_gold_marble", {0.05f, 0.05f, 0.06f}, true, 0},
        {"royal_galaxy", "المجرة الملكية", "Royal Galaxy", "Galaxie Royale", "textures/balls/royal_galaxy", {0.10f, 0.08f, 0.35f}, true, 0},
        {"gold_stripes", "الخطوط الذهبية", "Gold Stripes", "Rayures Dorées", "textures/balls/gold_stripes", {0.85f, 0.65f, 0.20f}, false, 300},
        {"emerald_crown", "تاج الزمرد", "Emerald Crown", "Couronne d'Émeraude", "textures/balls/emerald_crown", {0.05f, 0.45f, 0.30f}, false, 500},
        {"violet_marble", "رخام البنفسج", "Violet Marble", "Marbre Violet", "textures/balls/violet_marble", {0.33f, 0.09f, 0.59f}, false, 300},
        {"violet_galaxy", "مجرة البنفسج", "Violet Galaxy", "Galaxie Violette", "textures/balls/violet_galaxy", {0.40f, 0.12f, 0.70f}, false, 450},
        {"violet_stripes", "خطوط البنفسج", "Violet Stripes", "Rayures Violettes", "textures/balls/violet_stripes", {0.45f, 0.20f, 0.75f}, false, 300},
        {"violet_crown", "تاج البنفسج", "Violet Crown", "Couronne Violette", "textures/balls/violet_crown", {0.38f, 0.10f, 0.62f}, false, 500},
        {"teal_marble", "رخام البحر", "Teal Marble", "Marbre Sarcelle", "textures/balls/teal_marble", {0.02f, 0.45f, 0.50f}, false, 300},
        {"ocean_galaxy", "مجرة المحيط", "Ocean Galaxy", "Galaxie Océane", "textures/balls/ocean_galaxy", {0.03f, 0.25f, 0.65f}, false, 450},
        {"turquoise_stripes", "خطوط الفيروز", "Turquoise Stripes", "Rayures Turquoise", "textures/balls/turquoise_stripes", {0.10f, 0.75f, 0.75f}, false, 300},
        {"teal_crown", "تاج البحر", "Teal Crown", "Couronne Sarcelle", "textures/balls/teal_crown", {0.02f, 0.50f, 0.45f}, false, 500},
        {"bronze_marble", "رخام البرونز", "Bronze Marble", "Marbre Bronze", "textures/balls/bronze_marble", {0.55f, 0.35f, 0.18f}, false, 300},
        {"desert_galaxy", "مجرة الصحراء", "Desert Galaxy", "Galaxie du Désert", "textures/balls/desert_galaxy", {0.65f, 0.40f, 0.20f}, false, 450},
        {"sand_stripes", "خطوط الرمال", "Sand Stripes", "Rayures de Sable", "textures/balls/sand_stripes", {0.85f, 0.65f, 0.35f}, false, 300},
        {"bronze_crown", "تاج البرونز", "Bronze Crown", "Couronne de Bronze", "textures/balls/bronze_crown", {0.60f, 0.38f, 0.16f}, false, 600},
    };
    return skins;
}

const BallSkinDef& defaultBallSkin() { return allBallSkins().front(); }

const BallSkinDef* findBallSkin(const std::string& id) {
    for (const auto& skin : allBallSkins())
        if (skin.id == id) return &skin;
    // Legacy v1/v2 ids keep working and resolve to the closest asset ball.
    static const std::pair<const char*, const char*> kAliases[] = {
        {"black_gold", "black_gold_marble"}, {"blue", "ocean_galaxy"},
        {"red", "gold_stripes"}, {"purple", "violet_marble"},
        {"purple_galaxy", "violet_galaxy"}, {"magenta", "violet_stripes"},
        {"coral_red", "gold_stripes"}, {"deep_teal", "teal_marble"},
        {"sand_gold", "sand_stripes"}, {"terracotta", "bronze_marble"},
        {"oasis_green", "emerald_crown"}, {"night_black", "black_gold_marble"},
    };
    for (const auto& alias : kAliases)
        if (id == alias.first) return findBallSkin(alias.second);
    return nullptr;
}

std::string SelectionState::serialize() const {
    return "theme=" + themeId + ";ball=" + ballId;
}

SelectionState SelectionState::deserialize(const std::string& text) {
    SelectionState out;
    std::size_t pos = 0;
    while (pos < text.size()) {
        std::size_t semi = text.find(';', pos);
        std::string part = text.substr(pos, semi == std::string::npos
                                                ? std::string::npos : semi - pos);
        std::size_t eq = part.find('=');
        if (eq != std::string::npos) {
            std::string key = part.substr(0, eq), value = part.substr(eq + 1);
            if (key == "theme" && findTheme(value)) out.themeId = value;
            if (key == "ball") { if (const BallSkinDef* b = findBallSkin(value)) out.ballId = b->id; }
        }
        if (semi == std::string::npos) break;
        pos = semi + 1;
    }
    return out;
}

}  // namespace majlisak::bowling
