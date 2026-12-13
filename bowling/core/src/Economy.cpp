#include "majlisak/bowling/Economy.h"

namespace majlisak::bowling {

// Placeholder coin prices: tune server-side. Exactly 2 balls + 2 themes free.
const std::vector<CatalogEntry>& ballCatalog() {
    static const std::vector<CatalogEntry> entries = {
        {"black_gold_marble", false, true, 0},
        {"royal_galaxy", false, true, 0},
        {"gold_stripes", false, false, 300},
        {"emerald_crown", false, false, 500},
        {"violet_marble", false, false, 300},
        {"violet_galaxy", false, false, 450},
        {"violet_stripes", false, false, 300},
        {"violet_crown", false, false, 500},
        {"teal_marble", false, false, 300},
        {"ocean_galaxy", false, false, 450},
        {"turquoise_stripes", false, false, 300},
        {"teal_crown", false, false, 500},
        {"bronze_marble", false, false, 300},
        {"desert_galaxy", false, false, 450},
        {"sand_stripes", false, false, 300},
        {"bronze_crown", false, false, 600},
    };
    return entries;
}

const std::vector<CatalogEntry>& themeCatalog() {
    static const std::vector<CatalogEntry> entries = {
        {"royal_gold", true, true, 0},
        {"red_sea", true, true, 0},
        {"violet_nights", true, false, 800},
        {"desert_sands", true, false, 800},
    };
    return entries;
}

const CatalogEntry* findCatalogEntry(const std::string& id, bool isTheme) {
    const auto& entries = isTheme ? themeCatalog() : ballCatalog();
    for (const auto& entry : entries)
        if (entry.id == id) return &entry;
    return nullptr;
}

int freeBallCount() {
    int n = 0;
    for (const auto& e : ballCatalog()) n += e.free ? 1 : 0;
    return n;
}
int freeThemeCount() {
    int n = 0;
    for (const auto& e : themeCatalog()) n += e.free ? 1 : 0;
    return n;
}

bool canUseContent(const std::string& id, bool isTheme,
                   const IUnlockStore* store) {
    const CatalogEntry* entry = findCatalogEntry(id, isTheme);
    if (!entry) return false;
    if (entry->free) return true;
    return store && store->isUnlocked(id, isTheme);
}

}  // namespace majlisak::bowling
