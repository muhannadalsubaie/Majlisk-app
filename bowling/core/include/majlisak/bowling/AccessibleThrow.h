#pragma once
#include "Accessibility.h"
#include "Input.h"
#include "Localization.h"
#include "Types.h"
#include <string>

namespace majlisak::bowling {

// Accessible throw gesture for blind players: DOUBLE-TAP, then SWIPE.
//   1. Double-tap arms/readies the throw: screen-reader prompt + haptic +
//      audio cue, ball centred. (This prevents accidental throws while
//      exploring the screen by touch with a screen reader.)
//   2. Then a swipe/flick throws: swipe SPEED determines ball speed and
//      swipe DIRECTION determines deviation — exactly the same mapping as
//      the sighted flick (throwFromFlick / throwFromSwipe in Input.h).
// There is no hold-to-charge in the primary gesture. The state machine is
// pure core logic with caller-supplied timestamps, so it is unit-testable;
// bridges forward touch down/up/move in normalised screen space.
enum class AccessibleThrowState : int {
    Idle = 0,
    AwaitingSecondTap,  // first tap done, waiting for the second tap
    Armed,              // double-tap complete: next swipe throws
    Swiping             // finger down after arming, tracking the swipe
};

struct GestureFeedback {
    std::string announcement;              // screen-reader prompt, if any
    HapticPattern haptic = HapticPattern::None;
    float cuePitchHz = 0.0f;               // audio cue tone, 0 = silent
    bool armed = false;                    // throw is armed and ready
    bool shouldThrow = false;              // swipe completed: throw now
    ThrowParams throwParams{};             // valid when shouldThrow
};

class AccessibleThrow {
public:
    void setLanguage(Language language) { language_ = language; }
    Language language() const { return language_; }
    static constexpr float kSecondTapWindowSeconds = 0.9f;
    static constexpr float kArmedTimeoutSeconds = 20.0f;  // generous, no rush
    static constexpr float kMinSwipeLength = 0.08f;       // normalised screen

    AccessibleThrowState state() const { return state_; }
    bool isArmed() const {
        return state_ == AccessibleThrowState::Armed ||
               state_ == AccessibleThrowState::Swiping;
    }
    void reset();

    // Touch events, normalised screen space (0..1), monotonic seconds.
    GestureFeedback onTapDown(float x, float y, double timeSeconds);
    GestureFeedback onTapUp(float x, float y, double timeSeconds);
    GestureFeedback onMove(float x, float y, double timeSeconds);
    // Direct swipe entry (bridge already recognised a swipe/flick).
    GestureFeedback onSwipe(const Swipe& swipe, double timeSeconds);
    GestureFeedback onFlick(const Flick& flick, double timeSeconds);
    // Call every frame for armed-timeout handling.
    GestureFeedback update(double timeSeconds);

private:
    GestureFeedback arm();
    GestureFeedback completeSwipe(float endX, float endY, double t);

    Language language_ = Language::Arabic;
    AccessibleThrowState state_ = AccessibleThrowState::Idle;
    double firstTapUpTime_ = 0.0;
    double armedTime_ = 0.0;
    double swipeStartTime_ = 0.0;
    float swipeStartX_ = 0.5f, swipeStartY_ = 0.5f;
    float lastX_ = 0.5f, lastY_ = 0.5f;
    float maxCurve_ = 0.0f;
};

}  // namespace majlisak::bowling
