# Packaging & Accessibility

## Native module packaging (like a Unity module, but native)
C++ core (best performance) + clean Swift/Kotlin bridges. Small public API:
`start(config)`, `stop()`, `selectTheme(id)`, `selectBall(id)`,
events: `onScore`, `onTurn`, `onAudioCue`, `onHaptic`, `onAnnounce`.

### iOS — XCFramework / SPM
```
ios/
  Package.swift            (binaryTarget -> MajlisakBowling.xcframework)
  build_xcframework.sh     (cmake ios presets: arm64 device + simulator,
                            xcodebuild -create-xcframework)
  Sources/MajlisakBowling/ (Swift bridge: touch, motion, haptics, VoiceOver)
```
Integration: add SPM package → `import MajlisakBowling` → embed
`MajlisakBowlingView` → call `start()` / `stop()`.

### Android — AAR / Gradle module
```
android/
  majlisak-bowling/        (Gradle library module, prefab publishing)
    build.gradle.kts       (externalNativeBuild cmake, prefabPublishing)
    src/main/java/...      (Kotlin bridge: touch, sensors, haptics, TalkBack)
  CMakePresets.json        (arm64-v8a, armeabi-v7a, x86_64; minSdk 24)
```
Integration: `implementation(project(":majlisak-bowling"))` → embed
`MajlisakBowlingView` → `start()` / `stop()`.

### Why not Unity
Custom C++ engine already exists; native keeps app size small, deterministic
cross-platform physics (same result iPhone/Android), direct screen-reader
control, no runtime licence/overhead, Filament Metal/Vulkan/GLES backends.

## Accessibility (VoiceOver + TalkBack, live)
- iOS: `UIAccessibility` announcements with priority queue (assertive only
  for own turn/result; polite queue for score/others, no overlap/spam),
  semantic labels/hints/actions on all controls, logical focus order,
  adjustable action for aim position, reduce-motion respected (skip tour).
- Android: live regions — `polite` for score/turn, `assertive` only own
  turn/result; contentDescription + hints, focus order, adjustable aim.
- Announcements ar/en/fr synced with haptics + spatial audio cues.
- Blind throw: double-tap to arm, swipe to throw; tilt steering with
  centre-alignment audio cue.

### Accessibility test checklist
- [ ] VoiceOver: full round playable eyes-free (arm/aim/throw/result)
- [ ] TalkBack: same, live regions not spamming
- [ ] Announcements never overlap; own-turn assertive only
- [ ] Aim adjustable action moves ball + announces position
- [ ] Reduce-motion: tour/replay shortened, no camera sway
- [ ] ar/en/fr announcement parity; haptic+audio cue sync
- [ ] Focus order logical on all screens/sizes; buttons anchored
