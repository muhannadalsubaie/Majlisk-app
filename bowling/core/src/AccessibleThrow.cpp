#include "majlisak/bowling/AccessibleThrow.h"
#include <algorithm>
#include <cmath>

namespace majlisak::bowling {

void AccessibleThrow::reset() { state_ = AccessibleThrowState::Idle; }

GestureFeedback AccessibleThrow::arm() {
    state_ = AccessibleThrowState::Armed;
    GestureFeedback fb;
    fb.armed = true;
    fb.announcement = tr(language_, StringId::ReadyToThrow);
    fb.haptic = HapticPattern::TurnStart;
    fb.cuePitchHz = 880.0f;  // centred/ready tone
    return fb;
}

GestureFeedback AccessibleThrow::onTapDown(float x, float y, double t) {
    GestureFeedback fb;
    if (state_ == AccessibleThrowState::Armed) {
        // Finger down after arming: start tracking the throwing swipe.
        state_ = AccessibleThrowState::Swiping;
        swipeStartTime_ = t;
        swipeStartX_ = lastX_ = x;
        swipeStartY_ = lastY_ = y;
        maxCurve_ = 0.0f;
        fb.armed = true;
    }
    return fb;
}

GestureFeedback AccessibleThrow::onTapUp(float x, float y, double t) {
    GestureFeedback fb;
    switch (state_) {
        case AccessibleThrowState::Idle:
            state_ = AccessibleThrowState::AwaitingSecondTap;
            firstTapUpTime_ = t;
            fb.announcement = tr(language_, StringId::TapAgain);
            fb.haptic = HapticPattern::PinImpactLight;
            fb.cuePitchHz = 587.0f;
            break;
        case AccessibleThrowState::AwaitingSecondTap:
            if (t - firstTapUpTime_ <= kSecondTapWindowSeconds) {
                armedTime_ = t;
                fb = arm();
            } else {
                reset();
                fb.announcement = tr(language_, StringId::SecondTapTimeout);
            }
            break;
        case AccessibleThrowState::Swiping:
            fb = completeSwipe(x, y, t);
            break;
        case AccessibleThrowState::Armed:
            break;  // stray tap-up; stay armed
    }
    return fb;
}

GestureFeedback AccessibleThrow::onMove(float x, float y, double /*t*/) {
    if (state_ == AccessibleThrowState::Swiping) {
        // Track path curve: deviation from the straight start->current line.
        float straightX = swipeStartX_;
        float curve = (x - straightX) * 2.0f;
        if (std::fabs(curve) > std::fabs(maxCurve_)) maxCurve_ = curve;
        lastX_ = x;
        lastY_ = y;
    }
    return {};
}

GestureFeedback AccessibleThrow::completeSwipe(float endX, float endY, double t) {
    GestureFeedback fb;
    float dx = endX - swipeStartX_;
    float dy = swipeStartY_ - endY;  // up positive
    float length = std::sqrt(dx * dx + dy * dy);
    if (length < kMinSwipeLength || dy <= 0.0f) {
        // Too short / not upward: stay armed, prompt again. No accidental throw.
        state_ = AccessibleThrowState::Armed;
        armedTime_ = t;
        fb.armed = true;
        fb.announcement = tr(language_, StringId::SwipeTooShort);
        fb.haptic = HapticPattern::GutterWarning;
        fb.cuePitchHz = 440.0f;
        return fb;
    }
    Swipe swipe{swipeStartX_, swipeStartY_, endX, endY,
                float(std::max(t - swipeStartTime_, 0.01)),
                std::clamp(maxCurve_, -1.0f, 1.0f)};
    fb.shouldThrow = true;
    fb.throwParams = throwFromSwipe(swipe);  // same mapping as sighted flick
    fb.announcement = tr(language_, StringId::Thrown);
    reset();
    return fb;
}

GestureFeedback AccessibleThrow::onSwipe(const Swipe& swipe, double t) {
    if (state_ != AccessibleThrowState::Armed &&
        state_ != AccessibleThrowState::Swiping) {
        GestureFeedback fb;
        fb.announcement = tr(language_, StringId::DoubleTapFirst);
        return fb;
    }
    GestureFeedback fb;
    fb.shouldThrow = true;
    fb.throwParams = throwFromSwipe(swipe);
    fb.announcement = tr(language_, StringId::Thrown);
    (void)t;
    reset();
    return fb;
}

GestureFeedback AccessibleThrow::onFlick(const Flick& flick, double t) {
    if (state_ != AccessibleThrowState::Armed &&
        state_ != AccessibleThrowState::Swiping) {
        GestureFeedback fb;
        fb.announcement = tr(language_, StringId::DoubleTapFirst);
        return fb;
    }
    GestureFeedback fb;
    fb.shouldThrow = true;
    fb.throwParams = throwFromFlick(flick);
    fb.announcement = tr(language_, StringId::Thrown);
    (void)t;
    reset();
    return fb;
}

GestureFeedback AccessibleThrow::update(double t) {
    GestureFeedback fb;
    if (state_ == AccessibleThrowState::AwaitingSecondTap &&
        t - firstTapUpTime_ > kSecondTapWindowSeconds) {
        reset();
        fb.announcement = tr(language_, StringId::SecondTapTimeout);
    } else if (state_ == AccessibleThrowState::Armed &&
               t - armedTime_ > kArmedTimeoutSeconds) {
        reset();
        fb.announcement = tr(language_, StringId::ArmedTimeout);
    }
    return fb;
}

}  // namespace majlisak::bowling
