import UIKit
import QuartzCore
import CoreMotion
import AVFoundation

/// اللعبة تشتغل: المحرك (C++) + الرسم على CAMetalLayer + اللمس + الإمالة + الأصوات والاهتزاز.
/// كل شي على الخيط الرئيسي (المحرك نفسه يرسم في خيط Filament الداخلي).
final class BowlingGame: NSObject, ObservableObject {
    @Published var hud = BowlingHudState()
    @Published var banner: (text: String, id: Int)? = nil
    @Published var winner: Int? = nil
    @Published var error: String? = nil
    /// القاعة لسا تتجهز (تنعرض شاشة «جاري تجهيز الصالة…» بدل ما تبين الطاولة معلقة)
    @Published var loading = true
    /// قارئ الشاشة: مكان الكورة على الشاشة وقت دورك (x, y من 0 إلى 1، ونصف القطر من الارتفاع)
    @Published var ballSpot: [Float]? = nil

    private(set) var session: OpaquePointer?
    let names: [String]
    /// غرفة الأونلاين (nil = على نفس الجوال)
    let online: BowlingOnline?
    private var audio: BowlingSound?
    private var link: CADisplayLink?
    private var lastStamp: CFTimeInterval = 0
    private let motion = CMMotionManager()
    private var lastRoll: Float = 0
    private var lastPitch: Float = 0
    private var calibrateNext = true
    private var bannerCount = 0
    weak var view: BowlingMetalView?

    private let setup: BowlingSetup

    /// خفيف: التجهيز الثقيل (القاعة والمحرك) في load() بعد ما تنرسم شاشة «جاري تجهيز الصالة…»
    init(setup: BowlingSetup) {
        names = setup.names
        online = setup.online
        self.setup = setup
        super.init()
        BowlingStage.mark("فتح المباراة")
    }

    /// تجهيز القاعة والمحرك (مرة وحدة). ينادى بعد أول رسمة للشاشة
    func load() {
        guard session == nil, error == nil else { return }
        BowlingStage.mark("تجهيز القاعة")
        let tier = BowlingGame.deviceTier()
        guard let scene = BowlingGame.scenePath(setup.theme, lite: tier == 0) ?? BowlingGame.scenePath(setup.theme, lite: false) else {
            error = "ملفات اللعبة ناقصة"; loading = false; return
        }
        let joined = setup.names.map { $0.replacingOccurrences(of: ",", with: " ") }.joined(separator: ",")
        let bots = setup.bots.map(String.init).joined(separator: ",")
        let skins = setup.balls.joined(separator: ",")
        let ballsDir = BowlingPreload.ballsDir
        // الصالة جاهزة من صفحة الطاولة (نفس ثيمك): تفتح على طول. غير كذا تنفتح من جديد
        let pre = BowlingPreload.shared.take(theme: setup.theme, tier: tier)
        session = scene.withCString { sp in setup.theme.withCString { tp in joined.withCString { np in bots.withCString { bp in "ar".withCString { lp in
            skins.withCString { kp in ballsDir.withCString { dp in
                var c = BowlingConfig(sceneGlb: sp, themeId: tp, playerNames: np, botSkills: bp, localPlayer: Int32(setup.local),
                                      passAndPlay: setup.passAndPlay ? 1 : 0, language: lp, quality: Int32(tier),
                                      backend: Int32(BOWLING_BACKEND_METAL.rawValue), accessibleThrow: 0,
                                      online: setup.online != nil ? 1 : 0,
                                      ballSkins: skins.isEmpty ? nil : kp, ballsDir: ballsDir.isEmpty ? nil : dp)
                return bowling_create_with_hall(&c, pre)
            } }
        } } } } }
        if session == nil { error = "ما قدرنا نشغّل اللعبة على هذا الجوال"; loading = false; BowlingStage.mark("فشل تشغيل المحرك"); return }
        BowlingStage.mark("تجهيز الأصوات")
        audio = BowlingSound()
        // loading يبقى لين المحرك يجهز الشيدرات ويرسم أول إطار مخفي (bowling_ready) — شوف tick
        BowlingStage.mark("تجهيز الرسوميات")
        NotificationCenter.default.addObserver(self, selector: #selector(pause), name: UIApplication.willResignActiveNotification, object: nil)
        NotificationCenter.default.addObserver(self, selector: #selector(resume), name: UIApplication.didBecomeActiveNotification, object: nil)
    }

    deinit { stop() }

    /// ضعيف (ذاكرة أقل من 3.5 جيجا): خامات خفيفة وجودة منخفضة
    static func deviceTier() -> Int {
        let gb = Double(ProcessInfo.processInfo.physicalMemory) / 1_000_000_000
        if gb < 3.5 { return 0 }
        if gb < 5.5 { return 1 }
        return 2
    }

    static func scenePath(_ theme: String, lite: Bool) -> String? {
        Bundle.main.path(forResource: "\(theme)_\(lite ? "lite" : "hq")", ofType: "glb", inDirectory: "bowling/halls")
    }

    func attach(_ v: BowlingMetalView) {
        view = v
        // نعطي الشاشة فرصة ترسم «جاري تجهيز الصالة…» قبل التجهيز الثقيل (يوقف الشاشة كم ثانية)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { [weak self] in
            guard let self, self.view != nil, !self.stopped else { return }
            self.load()
            self.surfaceChanged()
            self.start()
        }
    }

    private var surfaceSet = false
    func surfaceChanged() {
        guard let s = session, let v = view else { return }
        let w = Int32(v.metalLayer.drawableSize.width), h = Int32(v.metalLayer.drawableSize.height)
        if w <= 0 || h <= 0 { return }
        // سطح الرسم ينسوى مرة وحدة؛ بعدها تغيير المقاس بس (إعادة إنشائه مع كل ترتيب للشاشة كانت ممكن تعلّق الرسم)
        if surfaceSet { bowling_resize(s, w, h); return }
        surfaceSet = bowling_set_surface(s, Unmanaged.passUnretained(v.metalLayer).toOpaque(), w, h) != 0
        if surfaceSet { BowlingStage.mark("سطح الرسم جاهز") }
    }

    func start() {
        guard session != nil, link == nil else { return }
        // الهدف ضعيف: CADisplayLink يمسك هدفه بقوة، فكانت اللعبة ما تنمسح من الذاكرة بعد ما تطلع (المحرك والصوت يكملون)
        let l = CADisplayLink(target: WeakTick(self), selector: #selector(WeakTick.fire(_:)))
        // 60 إطار ثابتة (حتى على شاشات 120): أهدى على المعالج والحرارة وأثبت
        if #available(iOS 15.0, *) {
            l.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 60, preferred: 60)
        } else {
            l.preferredFramesPerSecond = 60
        }
        l.add(to: .main, forMode: .common)
        link = l
        lastStamp = 0
        startMotion()
    }

    @objc func pause() {
        link?.invalidate(); link = nil
        motion.stopDeviceMotionUpdates()
        audio?.pause()
    }

    @objc func resume() {
        guard session != nil, !stopped else { return }
        audio?.resume()
        start()
    }

    private var stopped = false
    func stop() {
        stopped = true
        NotificationCenter.default.removeObserver(self)
        link?.invalidate(); link = nil
        motion.stopDeviceMotionUpdates()
        audio?.stopAll(); audio = nil
        if let s = session { bowling_destroy(s); session = nil }
        online?.close()
    }

    private var frames = 0
    @objc fileprivate func tick(_ l: CADisplayLink) {
        guard let s = session else { return }
        let dt = lastStamp == 0 ? 1.0 / 60 : min(max(l.timestamp - lastStamp, 0), 0.1)
        lastStamp = l.timestamp
        if loading {
            // تجهيز الرسوميات تحت شاشة التحميل: المحرك يبني الشيدرات بدون ما يوقف الخيط الرئيسي
            _ = bowling_frame(s, dt)
            if bowling_ready(s) != 0 { loading = false; BowlingStage.mark("القاعة جاهزة") }
            return
        }
        frames += 1
        if frames == 1 { BowlingStage.mark("أول رسمة") }
        // الرسم ماشي (نص ثانية): ما فيه تعليق
        if frames == 30 { BowlingStage.done() }
        // الأونلاين: رسائل الرمية من السيرفر قبل الإطار، واللي طلع منا بعده
        if let o = online { while let m = o.poll() { m.withCString { bowling_net_apply(s, $0) } } }
        _ = bowling_frame(s, dt)
        if let o = online { while let p = bowling_net_take(s) { o.send(String(cString: p)) } }
        drainEvents()
        speakPending()
        var h = BowlingHud()
        bowling_hud(s, &h)
        audio?.roll(gain: h.rollGain, pan: h.rollPan, rate: h.rollRate)
        let next = BowlingHudState(h)
        if next != hud { hud = next }
        if UIAccessibility.isVoiceOverRunning {
            var b: [Float] = [0, 0, 0]
            let ok = bowling_ball_screen(s, &b) != 0
            if !ok { if ballSpot != nil { ballSpot = nil } }
            else if let o = ballSpot, abs(o[0] - b[0]) < 0.004, abs(o[1] - b[1]) < 0.004, abs(o[2] - b[2]) < 0.003 {}
            else { ballSpot = b }
        }
        if next.state == BowlingState.aiming && next.localTurn && calibrateNext {
            bowling_calibrate(s, lastRoll, lastPitch); calibrateNext = false
        }
        if next.state != BowlingState.aiming { calibrateNext = true }
    }

    // VoiceOver: كل إعلان جديد كان يقطع اللي قبله (النتيجة وكم باقي، ثم المجموع، ثم الإعادة)، فما ينسمع كم طاح.
    // نجمع اللي يجي مع بعض في جملة وحدة، واللي بعده ينتظر لين يخلص الكلام (تقدير بطول النص)
    private var pendingSpeech: [String] = []
    private var speechBusyUntil: CFTimeInterval = 0
    private func speakPending() {
        guard !pendingSpeech.isEmpty else { return }
        let now = CACurrentMediaTime()
        guard now >= speechBusyUntil else { return }
        let text = pendingSpeech.joined(separator: "، ")
        pendingSpeech.removeAll()
        UIAccessibility.post(notification: .announcement, argument: text)
        speechBusyUntil = now + 0.7 + 0.075 * Double(text.count)
    }

    private func drainEvents() {
        guard let s = session else { return }
        var e = BowlingEvent()
        while bowling_poll_event(s, &e) != 0 {
            switch Int(e.type) {
            case Int(BOWLING_EV_SOUND.rawValue): audio?.play(Int(e.value), gain: e.gain, pan: e.pan, rate: e.rate)
            case Int(BOWLING_EV_HAPTIC.rawValue): BowlingGame.haptic(Int(e.value), ms: Int(e.duration))
            case Int(BOWLING_EV_ANNOUNCE.rawValue):
                let text = cString(e.text)
                if UIAccessibility.isVoiceOverRunning && !text.isEmpty { pendingSpeech.append(text) }
            case Int(BOWLING_EV_TURN.rawValue):
                let p = Int(e.player)
                let name = p < names.count ? names[p] : ""
                show(e.local != 0 ? (names.count == 1 ? "الجولة \(e.value)" : "دورك يا \(name)") : "دور \(name)")
            case Int(BOWLING_EV_RESULT.rawValue):
                let n = Int(e.value)
                switch e.pattern {
                case 1: show("سترايك! 🎳")
                case 2: show("سبير! ✨")
                case 3: show("طاحت في القناة")
                default: show(n == 0 ? "ما طاح شي" : n == 1 ? "طاحت قارورة وحدة" : n == 2 ? "طاحت قارورتين" : "طاحت \(n) قوارير")
                }
            case Int(BOWLING_EV_GAME_OVER.rawValue): winner = Int(e.player)
            default: break
            }
        }
    }

    func show(_ text: String) { bannerCount += 1; banner = (text, bannerCount) }

    private static func haptic(_ intensity: Int, ms: Int) {
        if intensity <= 0 || ms <= 0 { return }
        let style: UIImpactFeedbackGenerator.FeedbackStyle = ms >= 120 ? .heavy : (ms >= 50 ? .medium : .light)
        let g = UIImpactFeedbackGenerator(style: style)
        g.impactOccurred(intensity: CGFloat(min(max(intensity, 1), 100)) / 100)
    }

    // ───── الإمالة (توجيه الكورة وهي تتدحرج) ─────
    private func startMotion() {
        guard motion.isDeviceMotionAvailable, !motion.isDeviceMotionActive else { return }
        motion.deviceMotionUpdateInterval = 1.0 / 60
        var lastT: TimeInterval = 0
        motion.startDeviceMotionUpdates(to: .main) { [weak self] m, _ in
            guard let self, let m else { return }
            let g = m.gravity
            // الإمالة يمين = طرف الجوال اليمين ينزل (نفس معادلة أندرويد بإشارة جاذبية iOS)
            self.lastRoll = Float(atan2(g.x, sqrt(g.y * g.y + g.z * g.z)))
            self.lastPitch = Float(atan2(-g.z, -g.y))
            let dt = lastT == 0 ? 0.016 : min(max(m.timestamp - lastT, 0), 0.1)
            lastT = m.timestamp
            if let s = self.session { bowling_tilt(s, self.lastRoll, self.lastPitch, Float(dt)) }
        }
    }

    // ───── أزرار قارئ الشاشة ─────
    func skip() { if let s = session { bowling_skip(s) } }
    func nudge(_ d: Float) { if let s = session { bowling_nudge_aim(s, d) } }
    /// بدون ما تقول اللعبة المكان (VoiceOver يقرأ القيمة بنفسه)
    func nudgeQuiet(_ d: Float) { if let s = session { bowling_nudge_aim_quiet(s, d) } }
    func touch(_ action: Int32, _ p: CGPoint, in size: CGSize, at t: TimeInterval) {
        guard let s = session, size.width > 0, size.height > 0 else { return }
        bowling_touch(s, action, Float(p.x / size.width), Float(p.y / size.height), t)
    }

    func name(_ p: Int) -> String { p >= 0 && p < names.count ? names[p] : "" }
}

/// نص C ثابت الطول (char[N]) إلى String
func cString<T>(_ tuple: T) -> String {
    withUnsafeBytes(of: tuple) { raw in
        let bytes = raw.prefix { $0 != 0 }
        return String(decoding: bytes, as: UTF8.self)
    }
}

enum BowlingState {
    static let seated = 0, moveToLane = 1, aiming = 2, rolling = 3, pinSettle = 4, scoring = 5, replay = 6, gameOver = 7
}

/// لقطة من حالة اللعبة لكل إطار (للواجهة فوق المشهد)
struct BowlingHudState: Equatable {
    var state = 0, current = 0, players = 1, frame = 1, ball = 1
    var localTurn = false, isBot = false, armed = false, replay = false
    var standing = 0x3FF
    var totals: [Int] = []
    var marks: [String] = []
    var aim: Float = 0, tilt: Float = 0

    init() {}
    init(_ h: BowlingHud) {
        state = Int(h.state); current = Int(h.currentPlayer); players = min(max(Int(h.playerCount), 1), 4)
        frame = Int(h.frame); ball = Int(h.ball)
        localTurn = h.localTurn != 0; isBot = h.isBot != 0; armed = h.armed != 0; replay = h.replay != 0
        standing = Int(h.standing)
        let n = players
        totals = withUnsafeBytes(of: h.totals) { raw in (0..<n).map { Int(raw.load(fromByteOffset: $0 * 4, as: Int32.self)) } }
        marks = withUnsafeBytes(of: h.marks) { raw in
            (0..<n).map { p in String(decoding: raw[(p * 64)..<(p * 64 + 64)].prefix { $0 != 0 }, as: UTF8.self) }
        }
        aim = h.aim; tilt = h.tilt
    }
}

/// سطح الرسم: CAMetalLayer يرسم عليه Filament، واللمس يروح للمحرك
final class BowlingMetalView: UIView {
    override class var layerClass: AnyClass { CAMetalLayer.self }
    var metalLayer: CAMetalLayer { layer as! CAMetalLayer }
    weak var game: BowlingGame?
    private var lastSize: CGSize = .zero

    override init(frame: CGRect) {
        super.init(frame: frame)
        isMultipleTouchEnabled = false
        backgroundColor = .black
        // الطبقة معتمة: بدونها الآيفون يدمج الصورة بشفافية فوق خلفية بيضاء (الشاشة البيضاء)
        isOpaque = true
        metalLayer.isOpaque = true
        metalLayer.pixelFormat = .bgra8Unorm
        metalLayer.framebufferOnly = true
        isAccessibilityElement = true
        accessibilityLabel = "ملعب البولينج"
    }
    required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        // الدقة الكاملة للشاشة (أعلى جودة)
        let scale = window?.screen.nativeScale ?? UIScreen.main.nativeScale
        contentScaleFactor = scale
        let px = CGSize(width: bounds.width * scale, height: bounds.height * scale)
        if px != lastSize, px.width > 0 {
            lastSize = px
            metalLayer.drawableSize = px
            game?.surfaceChanged()
        }
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        if window != nil { setNeedsLayout() }
    }

    private func send(_ action: Int32, _ touches: Set<UITouch>, _ event: UIEvent?) {
        guard let t = touches.first, let game else { return }
        if action == 1, let co = event?.coalescedTouches(for: t) {
            // اللمسات المتراكمة بين الإطارات تعطي سرعة سحب أدق
            for c in co { game.touch(1, c.location(in: self), in: bounds.size, at: c.timestamp) }
        } else {
            game.touch(action, t.location(in: self), in: bounds.size, at: t.timestamp)
        }
    }
    override func touchesBegan(_ t: Set<UITouch>, with e: UIEvent?) { send(0, t, e) }
    override func touchesMoved(_ t: Set<UITouch>, with e: UIEvent?) { send(1, t, e) }
    override func touchesEnded(_ t: Set<UITouch>, with e: UIEvent?) { send(2, t, e) }
    override func touchesCancelled(_ t: Set<UITouch>, with e: UIEvent?) { send(3, t, e) }
}

/// أصوات البولينج (ملفات كريم في bowling/audio): أصوات قصيرة بتوزيع يمين/يسار،
/// صوت تدحرج الكورة حلقة يتغير مع الكورة. (بدون موسيقى بالخلفية: شلناها بطلب صاحب التطبيق)
/// (جو المجلس majlis_ambience_loop شلناه: ضوضاء مركّبة تنسمع «هوا» مزعج)
final class BowlingSound {
    // نفس ترتيب SoundId في الكود الأساسي (bowling/docs/audio_manifest.json)
    private static let files = [
        "ball_roll_loop", "pin_crash", "strike_stinger", "gutter", "ui_tap", "pin_crash_light", "pin_crash_heavy",
        "spare_stinger", "ready_cue", "centre_cue", "turn_cue", "majlis_ambience_loop", "music_loop", "ball_release", "pin_settle",
    ]
    private var voices: [[AVAudioPlayer]] = []
    private var next: [Int] = []
    private var rollPlayer: AVAudioPlayer?
    private var loops: [AVAudioPlayer] = []

    init() {
        for (i, f) in BowlingSound.files.enumerated() {
            let url = Bundle.main.url(forResource: f, withExtension: "wav", subdirectory: "bowling/audio")
            var list: [AVAudioPlayer] = []
            if let url, i != 0, i != 11, i != 12 {
                let n = (i == 5 || i == 1) ? 4 : 2   // ضربات القوارير تتداخل
                for _ in 0..<n { if let p = try? AVAudioPlayer(contentsOf: url) { p.enableRate = true; p.prepareToPlay(); list.append(p) } }
            }
            voices.append(list); next.append(0)
            if i == 0, let url { rollPlayer = try? AVAudioPlayer(contentsOf: url); rollPlayer?.enableRate = true; rollPlayer?.numberOfLoops = -1; rollPlayer?.volume = 0 }
        }
    }

    func play(_ id: Int, gain: Float, pan: Float, rate: Float) {
        guard id >= 0, id < voices.count, !voices[id].isEmpty else { return }
        let p = voices[id][next[id] % voices[id].count]
        next[id] += 1
        p.currentTime = 0
        p.volume = min(max(gain, 0), 1)
        p.pan = min(max(pan, -1), 1)
        p.rate = min(max(rate, 0.5), 2)
        p.play()
    }

    func roll(gain: Float, pan: Float, rate: Float) {
        guard let r = rollPlayer else { return }
        if gain <= 0.01 { if r.isPlaying { r.pause() }; return }
        r.volume = min(gain, 1); r.pan = min(max(pan, -1), 1); r.rate = min(max(rate, 0.5), 2)
        if !r.isPlaying { r.play() }
    }

    func pause() { loops.forEach { $0.pause() }; rollPlayer?.pause() }
    func resume() { loops.forEach { $0.play() } }
    func stopAll() { loops.forEach { $0.stop() }; rollPlayer?.stop(); voices.flatMap { $0 }.forEach { $0.stop() } }
}

/// يوصل نبضات الشاشة للعبة بدون ما يمسكها (عشان تنمسح لما تطلع)
private final class WeakTick: NSObject {
    weak var game: BowlingGame?
    init(_ g: BowlingGame) { game = g }
    @objc func fire(_ l: CADisplayLink) {
        if let g = game { g.tick(l) } else { l.invalidate() }
    }
}

/// آخر خطوة وصلت لها المباراة في هالجوال (تنحفظ): لو علقت، المرة الجاية تنعرض «المرة الماضية وقفت عند: …»
enum BowlingStage {
    private static let key = "bowlingStage"
    /// الخطوة اللي وقفت عندها المرة الماضية قبل أول رسمة (تنقرى قبل أول mark)، أو nil لو اشتغلت عادي
    private(set) static var lastStuck: String?
    private static var read = false
    static func mark(_ s: String) {
        if !read { read = true; lastStuck = UserDefaults.standard.string(forKey: key) }
        UserDefaults.standard.set(s, forKey: key)
    }
    /// وصلت أول رسمة (أو طلعت): ما فيه تعليق
    static func done() { read = false; lastStuck = nil; UserDefaults.standard.removeObject(forKey: key) }
}
