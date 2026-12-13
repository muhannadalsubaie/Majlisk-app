#pragma once
#include "Types.h"

namespace majlisak::bowling {

// A swipe in normalised screen space: (0,0) top-left, (1,1) bottom-right.
// Bowling swipes go upward, so end.y < start.y for a normal throw.
struct Swipe {
    float startX = 0.5f, startY = 0.85f;
    float endX   = 0.5f, endY   = 0.35f;
    float durationSeconds = 0.35f;
    // Optional late curve of the finger path, -1..1 (+ = curving right).
    // Bridges can fill this from touch samples; 0 = straight swipe.
    float curve = 0.0f;
};

// Maps a swipe to throw parameters. Always returns values inside the legal
// ranges from Config.h, whatever the swipe looks like:
//   start X        -> aim offset across the approach
//   horizontal drift -> launch angle
//   swipe speed    -> power
//   path curve     -> spin (hook)
ThrowParams throwFromSwipe(const Swipe& swipe);

// Sighted throw: a touch FLICK. The flick velocity vector (screen heights
// per second; +x right, +y DOWN as in touch coordinates) directly sets the
// ball's initial speed and deviation:
//   upward speed magnitude -> ball speed (power)
//   velocity direction     -> launch deviation angle (flick right = ball
//                             starts right, and vice versa)
//   lateral velocity share -> spin/hook
struct Flick {
    float startX = 0.5f;          // normalised release position across screen
    float velocityX = 0.0f;       // screen widths/sec, + right
    float velocityY = -2.0f;      // screen heights/sec, negative = flick up
    float curve = 0.0f;           // optional path curve -1..1
};
ThrowParams throwFromFlick(const Flick& flick);

}  // namespace majlisak::bowling
