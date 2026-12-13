// MajlisakBridge.swift - iOS bridge built from scratch. All game logic
// lives in the C++ core; this file forwards touch + motion in and renders
// events out (haptics, VoiceOver announcements, realistic spatial audio).
//
// FIXED SCREEN: portrait is locked and scrolling is disabled. In your
// view controller: supportedInterfaceOrientations = .portrait, no
// UIScrollView around the game view, view.isMultipleTouchEnabled as
// needed, and ignore safe-area-driven layout shifts - UI elements are
// anchored (FixedLayout.h) and only the camera FOV adapts to aspect.
//
// Minimum iOS 16. INTEGRATE: expose Bridge.h via bridging header/module
// map and link majlisak_bowling_core.
import Foundation
import CoreMotion
import CoreHaptics
import AVFoundation
import UIKit

final class MajlisakBridge {
    private var game: OpaquePointer?
    private let motion = CMMotionManager()
    private var haptics: CHHapticEngine?
    private var lastMotionTime: TimeInterval = 0

    // Spatial audio: AVAudioEngine with a 3D mixer node for the rolling
    // ball. The core computes pan/gain/pitch; we just apply them.
    private let audioEngine = AVAudioEngine()
    private let environment = AVAudioEnvironmentNode()  // HRTF spatialiser
    private let reverb = AVAudioUnitReverb()            // majlis hall
    private let ballMixer = AVAudioMixerNode()
    private let ballPlayer = AVAudioPlayerNode()
    private var cuePlayer = AVAudioPlayerNode()         // centre-alignment tone
    // Sound bank: SoundId -> file in audio/ (see audio/manifest.json).
    // INTEGRATE: load WAVs from your app bundle into AVAudioPlayerNodes.
    static let soundFiles = ["ball_roll_loop", "pin_crash", "strike_stinger",
        "gutter", "ui_tap", "pin_crash_light", "pin_crash_heavy",
        "spare_stinger", "ready_cue", "centre_cue", "turn_cue",
        "majlis_ambience_loop", "music_loop", "ball_release", "pin_settle"]

    // Multiplayer: 2-4 players, turns rotate; localPlayerIndex is this
    // device's player (seat POV + input). Others are watched live from the
    // elevated lane camera. One name = practice.
    init(playerNames: [String], localPlayerIndex: Int = 0,
         languageCode: String = "ar") {
        game = playerNames.count == 1
            ? majlisak_create(playerNames.joined(separator: ","))
            : majlisak_create_multiplayer(playerNames.joined(separator: ","),
                                          Int32(localPlayerIndex))
        // Accessibility default: cue mode ON is a product choice; the core
        // default is Realistic (0). Flip to 1 when the user enables it.
        // majlisak_set_audio_cue_mode(game, 1)
        majlisak_set_language_code(game, languageCode)  // ar / en / fr
        setupHaptics()
        setupAudio()
    }

    deinit {
        motion.stopDeviceMotionUpdates()
        majlisak_destroy(game)
    }

    func start() { majlisak_start(game) }
    var isLocalTurn: Bool { majlisak_is_local_turn(game) == 1 }
    // Slow-mo replay: strong throws only (strike/spare/8+ pins default).
    func skipReplay() { majlisak_skip_replay(game) }
    func setReplayMinPins(_ pins: Int) {
        majlisak_set_replay_min_pins(game, Int32(pins))
    }
    // Multiplayer sync: apply a remote player's authoritative throw, and
    // drain sync events (turn/throw/ball-state/replay) to broadcast.
    func applyRemoteThrow(player: Int, aim: Float, angle: Float,
                          power: Float, spin: Float) {
        majlisak_apply_remote_throw(game, Int32(player), aim, angle, power, spin)
    }
    func drainSyncEvents(_ send: (_ type: Int32, _ player: Int32,
                                  _ sequence: UInt32, _ throwParams: [Float],
                                  _ ball: [Float]) -> Void) {
        var type: Int32 = 0, player: Int32 = 0, value: Int32 = 0
        var sequence: UInt32 = 0
        var throwOut = [Float](repeating: 0, count: 4)
        var ballOut = [Float](repeating: 0, count: 6)
        while majlisak_poll_sync_event(game, &type, &player, &value,
                                       &sequence, &throwOut, &ballOut) == 1 {
            send(type, player, sequence, throwOut, ballOut)
        }
    }
    func update(dt: Float) {
        majlisak_update(game, dt)
        drainEvents()
        applyBallAudioCue()
    }

    // MARK: - Touch (forward normalised swipe)
    func handleSwipe(start: CGPoint, end: CGPoint, in size: CGSize,
                     duration: TimeInterval, curve: Float) {
        majlisak_swipe(game,
                       Float(start.x / size.width), Float(start.y / size.height),
                       Float(end.x / size.width), Float(end.y / size.height),
                       Float(duration), curve)
    }

    // MARK: - Device motion steering (tilt right/left steers the ball)
    func startMotion() {
        guard motion.isDeviceMotionAvailable else { return }
        motion.deviceMotionUpdateInterval = 1.0 / 120.0  // matches physics
        // Calibrate on the first sample so the player's natural grip is
        // "straight ahead". Re-calibrate from settings if they ask.
        var calibrated = false
        motion.startDeviceMotionUpdates(to: .main) { [weak self] data, _ in
            guard let self, let data else { return }
            let roll = Float(data.attitude.roll)   // + = tilt right
            let pitch = Float(data.attitude.pitch)
            if !calibrated {
                majlisak_calibrate_motion(self.game, roll, pitch)
                calibrated = true
            }
            let now = data.timestamp
            let dt = self.lastMotionTime == 0 ? 1.0 / 120.0 : now - self.lastMotionTime
            self.lastMotionTime = now
            majlisak_tilt(self.game, roll, pitch, Float(dt))
        }
    }

    // Accessible throw: double-tap arms, then swipe throws. Forward raw
    // touch down/up/move (normalised) and let the core run the gesture.
    func handleTapDown(at point: CGPoint, in size: CGSize) {
        majlisak_tap_down(game, Float(point.x / size.width), Float(point.y / size.height))
    }
    func handleTapUp(at point: CGPoint, in size: CGSize) {
        majlisak_tap_up(game, Float(point.x / size.width), Float(point.y / size.height))
    }
    func handleTouchMove(at point: CGPoint, in size: CGSize) {
        majlisak_touch_move(game, Float(point.x / size.width), Float(point.y / size.height))
    }
    // Complete design theme: royal_gold / violet_nights / red_sea / desert_sands
    func setTheme(_ themeId: String) { majlisak_set_theme(game, themeId) }

    // Tilt sensitivity + haptics are AUTOMATIC (fixed medium calibration);
    // there is deliberately no sensitivity setting. Volume comes from the
    // app settings:
    func setAudioLevels(master: Float, effects: Float, music: Float) {
        majlisak_set_audio_levels(game, master, effects, music)
        audioEngine.mainMixerNode.outputVolume = master
        ballMixer.outputVolume = effects
    }
    func setLanguage(code: String) { majlisak_set_language_code(game, code) }
    // Bots + disconnect grace (3 minutes, then bot takes over).
    func setPlayerBot(_ player: Int, skill: Int32) {
        majlisak_set_player_bot(game, Int32(player), skill)
    }
    func playerDisconnected(_ player: Int) {
        majlisak_player_disconnected(game, Int32(player))
    }
    func playerReconnected(_ player: Int) {
        majlisak_player_reconnected(game, Int32(player))
    }
    // Aim: move the ball left/right on the start line before throwing.
    func setAimOffset(_ metres: Float) { majlisak_set_aim_offset(game, metres) }
    func adjustAimOffset(_ deltaMetres: Float) {
        majlisak_adjust_aim_offset(game, deltaMetres)
    }
    // Display: report size/safe area/refresh; core returns fps/quality/FOV.
    // Call on viewDidLayoutSubviews - layout stays anchored, never scrolls.
    @discardableResult
    func reportDisplay(view: UIView) -> [Float] {
        let screen = UIScreen.main
        let insets = view.safeAreaInsets
        var out = [Float](repeating: 0, count: 6)
        let isTablet = UIDevice.current.userInterfaceIdiom == .pad
        majlisak_set_display(
            game,
            Int32(view.bounds.width * screen.scale),
            Int32(view.bounds.height * screen.scale),
            Float(screen.scale * 160),  // approximate density
            Float(screen.maximumFramesPerSecond),  // 120 on ProMotion
            0.85,  // INTEGRATE: GPU score estimate for this device class
            6144, isTablet ? 1 : 0, 0, 0, 1,  // tablet, foldable, vulkan, apple
            Int32(insets.top * screen.scale),
            Int32(insets.bottom * screen.scale),
            Int32(insets.left * screen.scale),
            Int32(insets.right * screen.scale), &out)
        return out  // [fps, quality, textureSize, fovDeg, backend, deviceClass]
    }
    // Fixed-layout helper for the app chrome: anchor, never scroll.
    static func lockPortrait(_ vc: UIViewController) {
        // INTEGRATE in the hosting view controller:
        //   override var supportedInterfaceOrientations: .portrait
        //   override var shouldAutorotate: false
        // and do not embed the game view in a UIScrollView.
        _ = vc
    }

    // MARK: - Events out
    private func drainEvents() {
        var type: Int32 = 0, player: Int32 = 0, value: Int32 = 0
        var buffer = [CChar](repeating: 0, count: 512)
        while majlisak_poll_event(game, &type, &player, &value, &buffer, 512) == 1 {
            switch type {
            case 9:  // Haptic — value is HapticPattern
                playHaptic(pattern: value)
            case 10: // Announce - screen-reader text (ar/en/fr)
                let text = String(cString: buffer)
                if !text.isEmpty {
                    UIAccessibility.post(notification: .announcement, argument: text)
                }
            case 11: // Sound - value is SoundId, play Self.soundFiles[value]
                playSound(id: Int(value))
            case 12, 13, 14: // disconnect / reconnect / bot takeover
                break // announcement already posted; update seat UI
            default:
                break // TurnStarted/AimingReady/Strike/... drive your UI
            }
        }
    }

    // MARK: - Haptics (CoreHaptics, UIKit fallback)
    private func setupHaptics() {
        guard CHHapticEngine.capabilitiesForHardware().supportsHaptics else { return }
        haptics = try? CHHapticEngine()
        try? haptics?.start()
    }

    private func playHaptic(pattern: Int32) {
        // Pattern ids: 1 turn, 2 release, 3 gutter warning,
        // 4/5/6 pin impact light/medium/heavy, 7 strike celebration.
        guard (1...7).contains(pattern) else { return }
        let intensity: Float = [0, 0.4, 0.65, 0.8, 0.45, 0.7, 0.9, 1.0][Int(pattern)]
        let duration: TimeInterval = [0, 0.12, 0.08, 0.2, 0.12, 0.2, 0.32, 0.7][Int(pattern)]
        if let haptics {
            let event = CHHapticEvent(
                eventType: .hapticContinuous,
                parameters: [CHHapticEventParameter(parameterID: .hapticIntensity, value: intensity),
                             CHHapticEventParameter(parameterID: .hapticSharpness, value: 0.6)],
                relativeTime: 0, duration: duration)
            if let player = try? haptics.makePlayer(with: CHHapticPattern(events: [event], parameters: [])) {
                try? player.start(atTime: CHHapticTimeImmediate)
                return
            }
        }
        UIImpactFeedbackGenerator(style: intensity > 0.7 ? .heavy : .medium).impactOccurred()
    }

    // MARK: - Realistic spatial audio (HRTF + hall reverb + Doppler-lite)
    private func setupAudio() {
        // AVAudioEnvironmentNode does true HRTF binaural rendering with
        // headphones; the core supplies position/pan/gain/filter/reverb
        // parameters computed identically on both platforms.
        environment.renderingAlgorithm = .HRTF
        environment.listenerPosition = AVAudio3DPoint(x: 0, y: 1.6, z: 3.0)
        environment.listenerAngularOrientation =
            AVAudio3DAngularOrientation(yaw: 180, pitch: 0, roll: 0)
        reverb.loadFactoryPreset(.mediumHall)  // furnished majlis hall
        reverb.wetDryMix = 18
        audioEngine.attach(ballPlayer)
        audioEngine.attach(ballMixer)
        audioEngine.attach(environment)
        audioEngine.attach(reverb)
        audioEngine.connect(ballPlayer, to: ballMixer, format: nil)
        audioEngine.connect(ballMixer, to: environment, format: nil)
        audioEngine.connect(environment, to: reverb, format: nil)
        audioEngine.connect(reverb, to: audioEngine.mainMixerNode, format: nil)
        try? audioEngine.start()
    }

    private func playSound(id: Int) {
        guard Self.soundFiles.indices.contains(id) else { return }
        // INTEGRATE: schedule the loaded buffer for Self.soundFiles[id]
        // on a player node routed through `environment` at the ball/pin
        // position, with the cue parameters from applyBallAudioCue().
    }

    private func applyBallAudioCue() {
        var cue = [Float](repeating: 0, count: 10)
        majlisak_ball_audio_cue_ex(game, &cue)
        // cue: pan, gain, pitchHz, distanceM, leftGain, rightGain,
        //      itdSeconds, lowpassHz, reverbWet, dopplerRate
        ballMixer.pan = cue[0]
        ballMixer.outputVolume = cue[1]
        reverb.wetDryMix = cue[8] * 100  // wetter down the lane
        ballPlayer.rate = cue[9]         // Doppler-lite playback rate
        // INTEGRATE: position the environment source at the ball position
        // (majlisak_camera_pose / ball sync) and set an AVAudioUnitEQ
        // lowpass at cue[7] Hz for air absorption / occlusion. In
        // accessibility cue mode, drive a tone at cue[2] Hz (880 centre
        // -> 440 gutter) alongside the roll sound.
        _ = cue[2]
    }
}
