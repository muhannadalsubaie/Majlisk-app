#include "majlisak/bowling/Types.h"
#include "majlisak/bowling/Config.h"

namespace majlisak::bowling {

Vec3 pinPosition(int pinNumber) {
    // Row 0: pin 1. Row 1: pins 2,3. Row 2: 4,5,6. Row 3: 7,8,9,10.
    static constexpr int kRowOf[11]  = {0, 0, 1, 1, 2, 2, 2, 3, 3, 3, 3};
    static constexpr int kSlotOf[11] = {0, 0, 0, 1, 0, 1, 2, 0, 1, 2, 3};
    if (pinNumber < 1) pinNumber = 1;
    if (pinNumber > 10) pinNumber = 10;
    int row = kRowOf[pinNumber];
    int slot = kSlotOf[pinNumber];
    float x = (slot - row * 0.5f) * config::kPinSpacingM;
    float z = config::kHeadPinZ - row * config::kPinRowDepthM;
    return {x, 0.0f, z};
}

}  // namespace majlisak::bowling
