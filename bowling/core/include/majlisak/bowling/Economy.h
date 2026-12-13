#pragma once
#include <string>
#include <vector>

namespace majlisak::bowling {

// Content economy: 2 balls and 2 hall themes are free; everything else is
// unlocked with coins. The coin wallet/store already exists in the app, so
// the core only exposes catalog data + an unlock check interface. Prices
// are placeholders for the app team to tune server-side.
struct CatalogEntry {
    std::string id;
    bool isTheme = false;   // false = ball
    bool free = false;
    int coinPrice = 0;      // 0 when free
};

const std::vector<CatalogEntry>& ballCatalog();
const std::vector<CatalogEntry>& themeCatalog();
const CatalogEntry* findCatalogEntry(const std::string& id, bool isTheme);
int freeBallCount();
int freeThemeCount();

// Implemented by the app (backed by its coin/unlock storage).
class IUnlockStore {
public:
    virtual ~IUnlockStore() = default;
    virtual bool isUnlocked(const std::string& id, bool isTheme) const = 0;
    // Ask the app to spend coins; returns true when the unlock succeeded.
    virtual bool purchaseWithCoins(const std::string& id, bool isTheme,
                                   int coinPrice) = 0;
};

// Free content is always usable; paid content needs the store to say yes.
// A null store means "only free content" (safe default).
bool canUseContent(const std::string& id, bool isTheme,
                   const IUnlockStore* store);

}  // namespace majlisak::bowling
