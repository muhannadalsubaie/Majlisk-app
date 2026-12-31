import SwiftUI
import UIKit
import AVFoundation

// ───── الحالة من الخادم ─────

/// البلياردو: كورة ومكانها بالمتر، ونصوصها لقارئ الشاشة (الطريق، أقرب جيب، مكانها داخل المربع)
struct PoolBall: Equatable { let n: Int; var x: Double, y: Double; let name: String, mine: Bool, way: String, near: String, at: String }
struct PoolSound { let t: Double, kind: String, x: Double, v: Double }
/// آخر ضربة: الكور قبلها، ومسار كل كورة (وقت، س، ص)، والأصوات، والوصف
struct PoolShot {
    let seat: Int, angle: Double, power: Double, dur: Double
    let before: [(n: Int, x: Double, y: Double)], path: [(n: Int, pts: [Double])], potted: Set<Int>
    let text: String, sounds: [PoolSound]
    /// متى تأكد الفاول (ثواني من الضربة)، وبدونه لما توقف الكور
    var foulAt: Double? = nil
}
struct PoolView {
    let balls: [PoolBall]
    let turn: Int, no: Int, practice: Bool, can: Bool
    /// البيضاء بيدك: kitchen ورا الخط، any أي مكان
    let hand: String?
    /// لازم تحدد جيب السوداء
    let call: Bool, undo: Bool
    let pockets: [String], all: String
    let last: PoolShot?
    init(_ p: JSON) {
        func d(_ o: JSON, _ k: String) -> Double { (o[k] as? NSNumber)?.doubleValue ?? 0 }
        balls = p.objs("balls").map { PoolBall(n: $0.int("n"), x: d($0, "x"), y: d($0, "y"), name: $0.str("name"), mine: $0.bool("mine"), way: $0.str("way"), near: $0.str("near"), at: $0.str("at")) }
        turn = p.int("turn"); no = p.int("no"); practice = p.bool("practice"); can = p.bool("can")
        hand = p.strOrNil("hand"); call = p.bool("call"); undo = p.bool("undo"); pockets = p.strs("pockets"); all = p.str("all")
        last = p.obj("last").map { l in
            PoolShot(seat: l.int("seat"), angle: d(l, "angle"), power: d(l, "power"), dur: d(l, "dur"),
                     before: l.objs("before").map { (n: $0.int("n"), x: d($0, "x"), y: d($0, "y")) },
                     path: l.objs("path").map { o in (n: o.int("n"), pts: o.arr("pts").map { ($0 as? NSNumber)?.doubleValue ?? 0 }) }.filter { $0.pts.count >= 3 },
                     potted: Set(l.objs("potted").map { $0.int("n") }), text: l.str("text"),
                     sounds: l.objs("sounds").map { PoolSound(t: d($0, "t"), kind: $0.str("k"), x: d($0, "x"), v: d($0, "v")) },
                     foulAt: (l["foulAt"] as? NSNumber)?.doubleValue)
        }
    }
}

/// حركة ضربة غيرك: لحظة تشوف فيها العصا قبل ما تضرب (مع الأصوات)
let POOL_LEAD = 0.45
/// كم تاخذ حركة الضربة على الشاشة
func poolWait(_ s: PoolShot, _ mySeat: Int?) -> Double { (s.seat == mySeat ? 0 : POOL_LEAD) + s.dur + 0.25 }

// ───── الرسم ─────

/// مقاسات الطاولة بالمتر (نفس الخادم)
/// مربعات قارئ الشاشة: 17 صف × 9 أعمدة (عمود «هاء» والصف 9 في النص بالضبط)
private let CELLS = 153
private let TW = 1.27, TH = 2.54, BR = 0.028575
/// صورة الطاولة: مقاسها، وكم بكسل للمتر، ومكان ركن اللعب فيها
/// واجهة الطاولة الأمامية (تحت الخشب) تنضغط، فالمساحة تروح للعب
private let FRONT_Y = 2206.0, FRONT_END = 2280.0, FULL_H = 2206.0 + 74.0 * 0.4
/// كم يقدر العرض يختلف عن الطول عشان تملأ الشاشة (أكثر من كذا يبان التمطيط)
private let STRETCH = 1.12
private let IMG_W = 1200.0, IMG_H = 2288.0, IMG_S = 783.3239, IMG_X = 102.5893, IMG_Y = 132.134
/// فتحات الجيوب (نفس ترتيب الخادم)
private let POCKETS: [(Double, Double)] = [(0.012, 0.012), (TW - 0.012, 0.012), (-0.002, TH / 2), (TW + 0.002, TH / 2), (0.012, TH - 0.012), (TW - 0.012, TH - 0.012)]

private struct Quat {
    var w: Float = 1, x: Float = 0, y: Float = 0, z: Float = 0
    func unit() -> Quat { let l = max(1e-6, (w * w + x * x + y * y + z * z).squareRoot()); return Quat(w: w / l, x: x / l, y: y / l, z: z / l) }
}

/// يرسم كل كورة كأنها مجسمة: يلف خريطة ألوانها حسب دورانها ويضيف الإضاءة واللمعة
private final class BallArt {
    static let shared = BallArt()
    private var atlas = [UInt8](repeating: 0, count: 1024 * 512 * 4)
    static func image(_ name: String, _ ext: String) -> UIImage? {
        (Bundle.main.path(forResource: name, ofType: ext, inDirectory: "Media/pool") ?? Bundle.main.path(forResource: name, ofType: ext, inDirectory: "pool")).flatMap { UIImage(contentsOfFile: $0) }
    }
    init() {
        guard let cg = BallArt.image("pool_balls", "png")?.cgImage else { return }
        atlas.withUnsafeMutableBytes { p in
            CGContext(data: p.baseAddress, width: 1024, height: 512, bitsPerComponent: 8, bytesPerRow: 4096, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)?
                .draw(cg, in: CGRect(x: 0, y: 0, width: 1024, height: 512))
        }
    }
    func draw(_ n: Int, _ q: Quat, _ d: Int) -> CGImage? {
        let s = d + 2, r = Float(d) / 2
        let w = q.w, x = q.x, y = q.y, z = q.z
        let bx = n % 4 * 256, by = n / 4 * 128
        let m0 = 1 - 2 * (y * y + z * z), m1 = 2 * (x * y - w * z), m2 = 2 * (x * z + w * y)
        let m3 = 2 * (x * y + w * z), m4 = 1 - 2 * (x * x + z * z), m5 = 2 * (y * z - w * x)
        let m6 = 2 * (x * z - w * y), m7 = 2 * (y * z + w * x), m8 = 1 - 2 * (x * x + y * y)
        var out = [UInt8](repeating: 0, count: s * s * 4)
        atlas.withUnsafeBufferPointer { A in
            out.withUnsafeMutableBufferPointer { o in
                for j in 0..<s { for i in 0..<s {
                    let px = (Float(i) + 0.5 - Float(s) / 2) / r, py = (Float(j) + 0.5 - Float(s) / 2) / r
                    let dist = (px * px + py * py).squareRoot()
                    let al = min(1, max(0, (1 - dist) * r + 0.5))
                    if al <= 0 { continue }
                    let k: Float = dist > 0.999 ? 0.999 / dist : 1
                    let nx = px * k, ny = py * k, nz = max(0, 1 - nx * nx - ny * ny).squareRoot()
                    let lx = m0 * nx + m3 * ny + m6 * nz, ly = m1 * nx + m4 * ny + m7 * nz, lz = m2 * nx + m5 * ny + m8 * nz
                    var u = atan2f(lx, lz) / (2 * Float.pi) + 0.25
                    u -= u.rounded(.down)
                    let v = asinf(max(-1, min(1, ly))) / Float.pi + 0.5
                    let fx = u * 256 - 0.5, fy = min(126.99, max(0, v * 128 - 0.5))
                    let x0 = Int(fx.rounded(.down)), y0 = Int(fy), tx = fx - Float(x0), ty = fy - Float(y0)
                    let xa = bx + ((x0 + 256) & 255), xb = bx + ((x0 + 257) & 255)
                    let i00 = ((by + y0) * 1024 + xa) * 4, i10 = ((by + y0) * 1024 + xb) * 4, i01 = i00 + 4096, i11 = i10 + 4096
                    let dot = max(0, -0.28 * nx - 0.42 * ny + 0.863 * nz)
                    let e = 1 - nz, rim = e * e * e
                    let base = (0.30 + 0.80 * dot) * (0.62 + 0.38 * nz) * (1 - 0.45 * rim)
                    // لمعة لمبة الطاولة
                    let a = max(0, -0.16 * nx - 0.30 * ny + 0.94 * nz), a2 = a * a, a4 = a2 * a2, a8 = a4 * a4, a16 = a8 * a8, a64 = a16 * a16 * a16 * a16
                    let spec = 235 * a64 * a64 * a16 + 30 * a8 * a4 * a2
                    let at = (j * s + i) * 4
                    for c in 0..<3 {
                        let top = Float(A[i00 + c]) * (1 - tx) + Float(A[i10 + c]) * tx
                        let bot = Float(A[i01 + c]) * (1 - tx) + Float(A[i11 + c]) * tx
                        let g: Float = c == 0 ? 6 : c == 1 ? 70 : 38
                        let val: Float = (top * (1 - ty) + bot * ty) * base + spec + g * rim * 0.8
                        o[at + c] = UInt8(min(255, max(0, val)) * al)
                    }
                    o[at + 3] = UInt8(al * 255)
                } }
            }
        }
        guard let p = CGDataProvider(data: Data(out) as CFData) else { return nil }
        return CGImage(width: s, height: s, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: s * 4, space: CGColorSpaceCreateDeviceRGB(),
                       bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue), provider: p, decode: nil, shouldInterpolate: true, intent: .defaultIntent)
    }
}

private final class Ball {
    let n: Int
    var x: Double, y: Double
    var q = Quat()
    var alpha = 1.0
    var dirty = true
    let layer = CALayer(), shadow = CALayer()
    init(_ n: Int, _ x: Double, _ y: Double) { self.n = n; self.x = x; self.y = y }
    /// الكورة تدحرجت هالمسافة
    func roll(_ dx: Double, _ dy: Double) {
        let d = hypot(dx, dy)
        if d < 1e-6 { return }
        let h = Float(d / BR / 2), s = sinf(h) / Float(d)
        let aw = cosf(h), ax = -Float(dy) * s, ay = Float(dx) * s
        q = Quat(w: aw * q.w - ax * q.x - ay * q.y, x: aw * q.x + ax * q.w + ay * q.z, y: aw * q.y - ax * q.z + ay * q.w, z: aw * q.z + ax * q.y - ay * q.x).unit()
        dirty = true
    }
}

/// عنصر في الطبقة المخفية (قارئ الشاشة بس)
private final class PoolCell: UIAccessibilityElement {
    let id: Int
    weak var table: PoolTableUIView?
    init(_ id: Int, _ t: PoolTableUIView) { self.id = id; table = t; super.init(accessibilityContainer: t) }
    override var accessibilityFrame: CGRect { get { table.map { UIAccessibility.convertToScreenCoordinates($0.rect(id), in: $0) } ?? .zero } set {} }
    override var accessibilityAttributedLabel: NSAttributedString? { get { table.map { spokenAttributed(tr($0.label(id))) } } set {} }
    override var accessibilityLabel: String? { get { table.map { tr($0.label(id)) } } set {} }
    override var accessibilityTraits: UIAccessibilityTraits { get { id == PoolTableUIView.SHOOT || id == PoolTableUIView.BACK ? .button : id >= PoolTableUIView.AIM ? .adjustable : .none } set {} }
    override var accessibilityCustomActions: [UIAccessibilityCustomAction]? {
        get { table?.actions(id).map { a in UIAccessibilityCustomAction(name: tr(a.0)) { _ in a.1(); return true } } } set {}
    }
    override func accessibilityElementDidBecomeFocused() { table?.focusedOn(id) }
    override func accessibilityActivate() -> Bool { table?.click(id); return true }
    override func accessibilityIncrement() { table?.step(id, 1) }
    override func accessibilityDecrement() { table?.step(id, -1) }
    override func accessibilityPerformEscape() -> Bool { table?.back() ?? false }
    override func accessibilityPerformMagicTap() -> Bool { table?.magic() ?? false }
}

/// طاولة البلياردو. المبصر: يلمس الطاولة ويحرك إصبعه فتدور العصا، ويسحب العصا لورا ويتركها فتضرب،
/// ويضغط البيضاء فيختار نقطة الضرب. ما فيه خط تصويب ولا أزرار على الطاولة.
/// الكفيف: طبقة مخفية (8 أعمدة و16 صف) ما ترسم أبداً، يقراها قارئ الشاشة بس.
final class PoolTableUIView: UIView {
    var send: (String) -> Void = { _ in }
    private var ui: PoolView?
    /// لون الطاولة المختار من «المظهر» (المشترك)، وغيره الأخضر
    private let table = UIImageView(image: PoolArt.table(Look.poolTable)), front = UIImageView()
    private let shadows = CALayer(), top = CALayer(), cueLayer = CALayer(), cueShadow = CALayer()
    private let over = PoolOverlay()
    private var balls: [Int: Ball] = [:]
    private var link: CADisplayLink?

    // العرض: مقياس الصورة ومكانها. العرض له مقياس والطول له مقياس (تملأ الشاشة)، والكور والعصا مقاسها بينهم فتبقى دائرية
    private var kx = 1.0, ky = 1.0, ox = 0.0, oy = 0.0
    fileprivate var s: Double { IMG_S * (kx * ky).squareRoot() }
    fileprivate func px(_ x: Double) -> Double { ox + (IMG_X + x * IMG_S) * kx }
    fileprivate func py(_ y: Double) -> Double { oy + (IMG_Y + y * IMG_S) * ky }
    private func mx(_ p: Double) -> Double { ((p - ox) / kx - IMG_X) / IMG_S }
    private func my(_ p: Double) -> Double { ((p - oy) / ky - IMG_Y) / IMG_S }
    /// زاوية اللعب كيف تبان على الشاشة (راديان)، والعكس: اتجاه الإصبع من البيضاء بزاوية اللعب
    private func onScreen(_ a: Double) -> Double { let r: Double = a * .pi / 180; let x: Double = cos(r) * kx, y: Double = sin(r) * ky; return atan2(y, x) }
    private func degAt(_ p: CGPoint, _ c: PoolBall) -> Double { deg(mx(p.x) - c.x, my(p.y) - c.y) }

    // الحركة
    private var shown = -1
    private var anim: PoolShot?
    private var animFrom = 0.0, settleFrom = 0.0
    private var settleQ: [Int: Quat] = [:]
    private var moving: Bool { anim != nil }

    // التصويب (بالدرجات: 0 يمين، 270 فوق)
    private var angle = 270.0
    fileprivate var power = 0.0
    fileprivate var sx = 0.0, sy = 0.0
    /// نقطة ضربتك الأخيرة: العصا تضرب من مكانها وما ترجع للنص قبل الضربة
    private var hitX = 0.0, hitY = 0.0
    fileprivate var callPocket: Int?
    private var sentAt = 0.0
    private var cueSpot: (Double, Double)?
    fileprivate var spinOpen = false
    private func now() -> Double { CACurrentMediaTime() }
    private var canShoot: Bool { ui?.can == true && !moving && now() - sentAt > 2.5 }
    fileprivate var showCall: Bool { ui?.call == true && canShoot }
    private var stripShown = false
    fileprivate var showStrip: Bool { canShoot && !Announcer.readerOn }
    fileprivate var pulling: Bool { (touch == .pull || touch == .strip) && power > 0 }
    /// خط القوة على الخشبة السفلية بين الجيبين: تسحب عليه من اليمين لليسار، وكل ما بعدت زادت القوة
    fileprivate var stripOn: Bool { touch == .strip }
    fileprivate var stripY: Double { py(TH + 0.062) }
    fileprivate var stripX0: Double { px(TW * 0.3) }
    fileprivate var stripX1: Double { px(TW * 0.7) }
    private func cue() -> PoolBall? {
        guard var b = ui?.balls.first(where: { $0.n == 0 }) else { return nil }
        if let c = cueSpot { b.x = c.0; b.y = c.1 }
        return b
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        isMultipleTouchEnabled = false
        // العصا ما تطلع برا الطاولة: لما يضرب أحد من فوق تمر تحت النقاط وما تغطيها
        clipsToBounds = true
        table.contentMode = .scaleToFill
        table.layer.contentsRect = CGRect(x: 0, y: 0, width: 1, height: FRONT_Y / IMG_H)
        front.image = table.image; front.contentMode = .scaleToFill
        front.layer.contentsRect = CGRect(x: 0, y: FRONT_Y / IMG_H, width: 1, height: (FRONT_END - FRONT_Y) / IMG_H)
        addSubview(table); addSubview(front)
        for l in [shadows, cueShadow, top, cueLayer] { layer.addSublayer(l) }
        cueShadow.opacity = 0.35
        over.table = self; over.isOpaque = false; over.backgroundColor = .clear; over.isUserInteractionEnabled = false
        addSubview(over)
        isAccessibilityElement = false
    }
    required init?(coder: NSCoder) { fatalError() }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        link?.invalidate(); link = nil
        if window != nil {
            let l = CADisplayLink(target: PoolTick(self), selector: #selector(PoolTick.tick)); l.isPaused = true
            l.add(to: .main, forMode: .common); link = l; wake()
        }
    }
    private func wake() { link?.isPaused = false }

    override func layoutSubviews() {
        super.layoutSubviews()
        let w = Double(bounds.width), h = Double(bounds.height), k = min(w / IMG_W, h / FULL_H)
        kx = min(w / IMG_W, k * STRETCH); ky = min(h / FULL_H, k * STRETCH)
        ox = (w - IMG_W * kx) / 2; oy = (h - FULL_H * ky) / 2
        let sc = Double(window?.screen.scale ?? 3), seam = ((oy + FRONT_Y * ky) * sc).rounded() / sc
        table.frame = CGRect(x: ox, y: oy, width: IMG_W * kx, height: seam - oy)
        front.frame = CGRect(x: ox, y: seam, width: IMG_W * kx, height: oy + FULL_H * ky - seam)
        over.frame = bounds
        balls.values.forEach { $0.dirty = true }
        buildCue()
        // نرسم على طول بالمقاس الجديد (العصا كانت تبقى أفقية وبعيدة عن البيضاء لين تلمس الطاولة)
        if window != nil { tick() }
        wake()
    }

    // ───── العصا المباشرة: الكل يشوف عصا صاحب الدور وهي تتحرك قبل الضربة ─────
    /// يرسل عصاك وأنت تصوّب
    var onCue: (String) -> Void = { _ in }
    private var cueSent = "", cueSentAt = 0.0
    /// الدور على غيرك: نعرض عصاه
    private var watch = false
    private struct Remote { let no: Int; let angle, power: Double; let spot: (Double, Double)? }
    private var rem: Remote?
    private var remAt = 0.0
    /// وين كانت العصا لما ضرب (تكمل منها بدون قفزة)
    private var leadAngle = 270.0, leadPull = 0.0

    /// يرسل عصاك لو تغيرت (12 مرة بالثانية بالكثير). ترجع: باقي شي ينتظر
    private func pushCue(_ t: Double) -> Bool {
        guard let p = ui, p.can, canShoot else { return false }
        let a = Int((wrap(angle) * 10).rounded()), pw = Int(power.rounded())
        let at = cueSpot.map { ",\"x\":\(Int(($0.0 * 1000).rounded())),\"y\":\(Int(($0.1 * 1000).rounded()))" } ?? ""
        let text = "{\"type\":\"cue\",\"n\":\(p.no),\"a\":\(a),\"p\":\(pw)\(at)}"
        if text == cueSent { return false }
        if t - cueSentAt < 0.08 { return true }
        cueSent = text; cueSentAt = t; onCue(text)
        return false
    }
    /// وصلت حركة عصا غيرك
    func remote(_ m: JSON) {
        guard let n = m["n"] as? Int, let a = m["a"] as? Int, let p = m["p"] as? Int else { return }
        var spot: (Double, Double)?
        if let x = m["x"] as? Int, let y = m["y"] as? Int { spot = (Double(x) / 1000, Double(y) / 1000) }
        rem = Remote(no: n, angle: Double(a) / 10, power: Double(p), spot: spot)
        wake()
    }
    /// العصا والبيضاء تمشي بنعومة للمكان اللي وصل. ترجع: لسا تتحرك
    private func follow(_ t: Double) -> Bool {
        guard let p = ui, let r = rem, r.no == p.no else { return false }
        let f = 1 - exp(-min(0.06, max(0, t - remAt)) / 0.055)
        remAt = t
        let d = wrap(r.angle - angle + 180) - 180, dp = r.power - power
        angle = wrap(angle + d * f); power += dp * f
        var far = false
        if let b = balls[0], let s0 = p.balls.first(where: { $0.n == 0 }) {
            let x = r.spot?.0 ?? s0.x, y = r.spot?.1 ?? s0.y
            if hypot(x - b.x, y - b.y) > 0.0004 {
                let dx = (x - b.x) * f, dy = (y - b.y) * f
                b.roll(dx, dy); b.x += dx; b.y += dy; far = true
            }
        }
        return far || abs(d) > 0.05 || abs(dp) > 0.3
    }
    /// عصا غيرك قبل ما يوصل تصويبه: على أقرب كورة للبيضاء
    private func aimWatch() {
        guard let p = ui, rem?.no != p.no, let c = balls[0] else { return }
        power = 0
        if let b = p.balls.filter({ $0.n != 0 }).min(by: { hypot($0.x - c.x, $0.y - c.y) < hypot($1.x - c.x, $1.y - c.y) }) { angle = wrap(deg(b.x - c.x, b.y - c.y)) }
    }

    // ───── الحالة ─────
    func update(_ p: PoolView, mySeat: Int?, watching: Bool = false) {
        let old = ui
        ui = p; watch = watching
        let changed = old == nil || p.balls != old!.balls || p.can != old!.can
        if (changed && touch != .ball) || !p.can { cueSpot = nil }
        if p.no < shown { rem = nil; cueSent = "" }
        if old == nil || p.no < shown || (p.no > shown && p.last == nil) { shown = p.no; anim = nil; place(p, smooth: old != nil) }
        else if p.no > shown, let l = p.last {
            leadAngle = angle; leadPull = power / 100 * 0.24
            shown = p.no; sentAt = 0; mode = .grid; spinOpen = false; hitX = l.seat == mySeat ? sx : 0; hitY = l.seat == mySeat ? sy : 0; sx = 0; sy = 0; spin = 0; callPocket = nil; power = 0
            setBalls(l.before)
            animFrom = now() + (l.seat == mySeat ? 0 : POOL_LEAD)
            if l.seat != mySeat { angle = l.angle }
            anim = l
        } else if anim == nil && changed { place(p, smooth: true); sentAt = 0 }
        if anim == nil && p.can && (old == nil || old!.no != p.no || !old!.can) { aimDefault() }
        if anim == nil && watch && (old == nil || old!.no != p.no) { aimWatch() }
        freshen()
        over.setNeedsDisplay(); wake()
    }
    private func setBalls(_ list: [(n: Int, x: Double, y: Double)]) {
        let keep = Set(list.map { $0.n })
        for (n, b) in balls where !keep.contains(n) { b.layer.removeFromSuperlayer(); b.shadow.removeFromSuperlayer(); balls[n] = nil }
        for it in list {
            let b = balls[it.n] ?? { let b = Ball(it.n, it.x, it.y); top.addSublayer(b.layer); shadows.addSublayer(b.shadow); balls[it.n] = b; return b }()
            b.x = it.x; b.y = it.y; b.alpha = 1
        }
    }
    private func place(_ p: PoolView, smooth: Bool) {
        setBalls(p.balls.map { (n: $0.n, x: $0.x, y: $0.y) })
        if let c = cueSpot, let b = balls[0] { b.x = c.0; b.y = c.1 }
        // الأرقام ترجع قدامك بهدوء بعد ما توقف الكور (تتعرف على الكورة على طول)
        settleQ = balls.mapValues { $0.q }
        settleFrom = smooth ? now() : 0
    }
    private func deg(_ dx: Double, _ dy: Double) -> Double { atan2(dy, dx) * 180 / .pi }
    private func wrap(_ a: Double) -> Double { let r = a.truncatingRemainder(dividingBy: 360); return r < 0 ? r + 360 : r }
    /// بداية الدور: العصا على أقرب كورة لك
    private func aimDefault() {
        guard let c = cue(), let b = ui?.balls.filter({ $0.mine }).min(by: { hypot($0.x - c.x, $0.y - c.y) < hypot($1.x - c.x, $1.y - c.y) }) else { return }
        angle = wrap(deg(b.x - c.x, b.y - c.y))
    }

    // ───── كل إطار ─────
    fileprivate func tick() {
        guard let p = ui, kx > 0, bounds.width > 0 else { link?.isPaused = true; return }
        let t = now()
        CATransaction.begin(); CATransaction.setDisableActions(true)
        if let shot = anim { step(shot, t) } else if settleFrom > 0 { settle(t) }
        let following = watch && anim == nil && follow(t)
        let waiting = pushCue(t)
        for b in balls.values { layout(b) }
        // العصا
        var show = false
        if let shot = anim, t < animFrom + 0.26, let from = shot.before.first(where: { $0.n == 0 }) {
            // قبل الضربة: العصا ترجع لورا، ثم تضرب وتختفي
            let e = t - animFrom
            // تكمل من مكانها: تلف للاتجاه الأخير، وترجع لورا
            let g = e + POOL_LEAD, q = 1 - min(1, max(0, g) / 0.2)
            let pull = e < 0 ? leadPull + (0.18 * shot.power / 100 - leadPull) * min(1, g / 0.33) : 0
            let turn = e < 0 ? (wrap(shot.angle - leadAngle + 180) - 180) * q * q : 0
            placeCue(from.x, from.y, shot.angle - turn, pull, e < 0 ? 1 : 1 - e / 0.26, hitX, hitY); show = true
        } else if anim == nil, p.can, let c = cue() { placeCue(c.x, c.y, angle, power / 100 * 0.24, 1, sx, sy); show = true }
        else if anim == nil, watch, let b = balls[0] { placeCue(b.x, b.y, angle, power / 100 * 0.24, 1); show = true }
        cueLayer.isHidden = !show; cueShadow.isHidden = !show
        CATransaction.commit()
        if showCall || showStrip != stripShown { stripShown = showStrip; over.setNeedsDisplay() }
        if anim == nil && settleFrom == 0 && !showCall && !following && !waiting && t - sentAt > 2.6 { link?.isPaused = true }
    }

    /// يمشّي الكور حسب المسار الجاهز من الخادم
    private func step(_ shot: PoolShot, _ time: Double) {
        let t = time - animFrom
        if t >= 0 { for path in shot.path {
            guard let b = balls[path.n] else { continue }
            let pts = path.pts, end = pts.count / 3 - 1
            var lo = 0, hi = end
            while lo < hi { let m = (lo + hi + 1) / 2; if pts[m * 3] <= t { lo = m } else { hi = m - 1 } }
            var nx = pts[lo * 3 + 1], ny = pts[lo * 3 + 2]
            if lo < end {
                let f = min(1, max(0, (t - pts[lo * 3]) / max(1e-4, pts[lo * 3 + 3] - pts[lo * 3])))
                nx += (pts[lo * 3 + 4] - nx) * f; ny += (pts[lo * 3 + 5] - ny) * f
            }
            b.roll(nx - b.x, ny - b.y); b.x = nx; b.y = ny
            if shot.potted.contains(b.n) { b.alpha = min(1, max(0, 1 - (t - (pts[end * 3] - 0.05)) / 0.12)) }
        } }
        if t >= shot.dur + 0.1 {
            anim = nil
            if let p = ui { place(p, smooth: true); if p.can { aimDefault() } else if watch { aimWatch() } }
            freshen()
            over.setNeedsDisplay()
        }
    }
    private func settle(_ time: Double) {
        let f = Float(min(1, max(0, (time - settleFrom) / 0.38))), e = f * f * (3 - 2 * f)
        for b in balls.values {
            guard let q = settleQ[b.n], q.w <= 0.9999 else { continue }
            // أقصر طريق للرقم لقدام
            let sg: Float = q.w < 0 ? -1 : 1, r = 1 - e
            b.q = Quat(w: sg * q.w * r + e, x: sg * q.x * r, y: sg * q.y * r, z: sg * q.z * r).unit(); b.dirty = true
        }
        if f >= 1 { settleFrom = 0 }
    }

    private static let shadowImage: CGImage? = UIGraphicsImageRenderer(size: CGSize(width: 96, height: 96)).image { c in
        let cols = [0.62, 0.62, 0.34, 0].map { UIColor(white: 0, alpha: $0).cgColor } as CFArray
        if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: cols, locations: [0, 0.28, 0.7, 1]) {
            c.cgContext.drawRadialGradient(g, startCenter: CGPoint(x: 48, y: 48), startRadius: 0, endCenter: CGPoint(x: 48, y: 48), endRadius: 48, options: [])
        }
    }.cgImage
    private func layout(_ b: Ball) {
        let sc = window?.screen.scale ?? 3
        let d = 2 * BR * s, dp = max(8, Int((d * sc).rounded()))
        if b.dirty { b.layer.contents = BallArt.shared.draw(b.n, b.q, dp); b.dirty = false }
        let size = Double(dp + 2) / sc * (0.7 + 0.3 * b.alpha)
        b.layer.bounds = CGRect(x: 0, y: 0, width: size, height: size)
        b.layer.position = CGPoint(x: px(b.x), y: py(b.y)); b.layer.opacity = Float(b.alpha)
        if b.shadow.contents == nil { b.shadow.contents = PoolTableUIView.shadowImage }
        b.shadow.bounds = CGRect(x: 0, y: 0, width: d * 1.44, height: d * 1.44)
        b.shadow.position = CGPoint(x: px(b.x) + d * 0.10, y: py(b.y) + d * 0.26); b.shadow.opacity = Float(b.alpha)
    }

    /// صورة العصا (راسها على اليسار)، ترسم مرة لكل مقاس
    private func buildCue() {
        guard kx > 0, bounds.width > 0 else { return }
        let d = 2 * BR * s, len = 1.05 * s, w0 = d * 0.2, w1 = d * 0.46
        let size = CGSize(width: len, height: w1)
        CATransaction.begin(); CATransaction.setDisableActions(true)
        for (l, flat) in [(cueLayer, false), (cueShadow, true)] {
            l.contents = PoolArt.cueImage(len: len, w0: w0, w1: w1, color: Look.poolCue, shape: Look.poolCueShape, flat: flat).cgImage; l.contentsScale = UIScreen.main.scale
            l.bounds = CGRect(origin: .zero, size: size)
        }
        CATransaction.commit()
    }
    /// العصا خلف البيضاء: pull كم رجعت لورا (متر). وراسها على نقطة الضرب: tx يمين ويسار، وty فوق (يركب على الكورة) وتحت (يبعد عنها)
    private func placeCue(_ x: Double, _ y: Double, _ ang: Double, _ pull: Double, _ alpha: Double, _ tx: Double = 0, _ ty: Double = 0) {
        let d = 2 * BR * s, r = onScreen(ang) + .pi
        let mid = d * (0.62 - 0.24 * ty) + pull * s + 0.525 * s, side = d * 0.3 * tx
        let p = CGPoint(x: px(x) + cos(r) * mid + sin(r) * side, y: py(y) + sin(r) * mid - cos(r) * side)
        cueLayer.position = p; cueLayer.setAffineTransform(CGAffineTransform(rotationAngle: r)); cueLayer.opacity = Float(max(0, alpha))
        cueShadow.position = CGPoint(x: p.x + d * 0.22, y: p.y + d * 0.42); cueShadow.setAffineTransform(CGAffineTransform(rotationAngle: r)); cueShadow.opacity = Float(max(0, alpha)) * 0.35
    }

    // ───── اللمس (المبصر) ─────
    /// cue: لمست العصا نفسها، وأول حركة تحدد: على طولها = قوة، وعلى الجنب = تدوير
    private enum Touch { case none, aim, cue, turn, pull, ball, spin, strip }
    private var touch = Touch.none
    private var down = CGPoint.zero
    private var prevA = 0.0, room = 1.0
    private var moved = false
    fileprivate var spinR: Double { min(bounds.width * 0.27, 120) }

    override func touchesBegan(_ t: Set<UITouch>, with e: UIEvent?) {
        guard let p = t.first?.location(in: self) else { return }
        touch = .none; moved = false; power = 0; down = p
        if Announcer.readerOn {
            // ضغطة مطولة مع قارئ الشاشة: مكان الكورة داخل المربع
            let w = DispatchWorkItem { [weak self] in guard let self, self.focusId >= 0, self.focusId < CELLS else { return }; self.whereIs(self.focusId) }
            hold = w; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4, execute: w)
            return
        }
        guard canShoot, let c = cue(), let u = ui else { return }
        if spinOpen {
            if hypot(p.x - bounds.midX, p.y - bounds.midY) <= spinR * 1.15 { touch = .spin; setSpin(p) } else { spinOpen = false; over.setNeedsDisplay() }
            return
        }
        if abs(p.y - stripY) < 22, p.x > stripX0 - 16, p.x < stripX1 + 16 { touch = .strip; return }
        if u.call, let i = POCKETS.indices.min(by: { hypot(mx(p.x) - POCKETS[$0].0, my(p.y) - POCKETS[$0].1) < hypot(mx(p.x) - POCKETS[$1].0, my(p.y) - POCKETS[$1].1) }),
           hypot(mx(p.x) - POCKETS[i].0, my(p.y) - POCKETS[i].1) < 0.11 { callPocket = i; Sounds.shared.pool("tick"); over.setNeedsDisplay(); return }
        let dx = p.x - px(c.x), dy = p.y - py(c.y), r = onScreen(angle)
        let behind = -(dx * cos(r) + dy * sin(r)), side = abs(-dx * sin(r) + dy * cos(r))
        if hypot(dx, dy) < max(20, BR * s * 1.5) { touch = .ball }
        else if behind > 0 && behind < 1.15 * s && side < 30 { touch = .cue }
        else { touch = .aim }
        prevA = degAt(p, c)
        // كم يقدر إصبعك يرجع لورا قبل طرف الشاشة
        let g = convert(p, to: nil), b = window?.bounds ?? bounds, bx = -cos(r), by = -sin(r)
        let ex = bx > 0.01 ? (b.width - g.x) / bx : bx < -0.01 ? -g.x / bx : 1e6
        let ey = by > 0.01 ? (b.height - g.y) / by : by < -0.01 ? -g.y / by : 1e6
        room = min(170, max(56, min(ex, ey) * 0.9))
    }
    override func touchesMoved(_ t: Set<UITouch>, with e: UIEvent?) {
        guard let p = t.first?.location(in: self) else { return }
        if hypot(p.x - down.x, p.y - down.y) > 7 { moved = true; if hypot(p.x - down.x, p.y - down.y) > 14 { hold?.cancel() } }
        guard let c = cue() else { return }
        switch touch {
        case .cue:
            guard moved else { break }
            let r = CGFloat(onScreen(angle)), mx = p.x - down.x, my = p.y - down.y
            let back = -(mx * cos(r) + my * sin(r)), side = abs(-mx * sin(r) + my * cos(r))
            touch = back > side ? .pull : .turn
            if touch == .turn { prevA = degAt(p, c) }
        case .turn:
            // ماسك العصا نفسها: تمشي مع إصبعك بالضبط، لفة كاملة
            let a = degAt(p, c)
            if hypot(p.x - px(c.x), p.y - py(c.y)) > 14 { angle = wrap(angle + a - prevA) }
            prevA = a
        case .aim:
            guard moved else { break }
            // حركة الإصبع حول البيضاء تدوّر العصا نصها: كل ما بعد إصبعك صار أدق
            let a = degAt(p, c)
            var d = a - prevA; if d > 180 { d -= 360 }; if d < -180 { d += 360 }
            angle = wrap(angle + d * 0.5); prevA = a
        case .pull:
            let r = onScreen(angle)
            power = min(100, max(0, -((p.x - down.x) * cos(r) + (p.y - down.y) * sin(r)) / room * 100)); over.setNeedsDisplay()
        case .ball:
            if moved, ui?.hand != nil { moveCue(mx(p.x), my(p.y)) }
            // البيضاء مو بيدك: السحب من عندها يدوّر العصا
            else if moved, hypot(p.x - px(c.x), p.y - py(c.y)) > 30 { touch = .aim; prevA = degAt(p, c) }
        case .spin: setSpin(p)
        case .strip:
            let was = power
            power = min(100, max(0, (down.x - p.x) / max(40, stripX1 - stripX0) * 100))
            if Int(power / 10) != Int(was / 10) { UISelectionFeedbackGenerator().selectionChanged() }
            over.setNeedsDisplay()
        case .none: break
        }
        wake()
    }
    override func touchesEnded(_ t: Set<UITouch>, with e: UIEvent?) {
        hold?.cancel()
        guard let p = t.first?.location(in: self) else { return }
        let was = touch; touch = .none
        switch was {
        case .aim: if !moved, let c = cue() { angle = wrap(degAt(p, c)) }
        case .pull, .strip: if power >= 4 { shoot(power) } else { power = 0 }
        case .ball: if !moved { spinOpen = true } else if let c = cueSpot { send("p:\(Int((c.0 * 1000).rounded())):\(Int((c.1 * 1000).rounded()))") }
        default: break
        }
        over.setNeedsDisplay(); wake()
    }
    override func touchesCancelled(_ t: Set<UITouch>, with e: UIEvent?) { hold?.cancel(); touch = .none; power = 0; over.setNeedsDisplay(); wake() }
    private func setSpin(_ p: CGPoint) {
        var a = (p.x - bounds.midX) / (spinR * 0.55), b = -(p.y - bounds.midY) / (spinR * 0.55)
        let l = hypot(a, b)
        if l > 1 { a /= l; b /= l }
        if l < 0.08 { a = 0; b = 0 }
        sx = a; sy = b; over.setNeedsDisplay(); wake()
    }
    private var minY: Double { ui?.hand == "kitchen" ? TH * 0.75 : BR }
    private func free(_ x: Double, _ y: Double) -> Bool {
        x >= BR && x <= TW - BR && y >= minY - 0.0005 && y <= TH - BR && !(ui?.balls ?? []).contains { $0.n != 0 && hypot($0.x - x, $0.y - y) < 2 * BR + 0.001 }
    }
    private func moveCue(_ x0: Double, _ y0: Double) {
        let x = min(TW - BR - 0.001, max(BR + 0.001, x0)), y = min(TH - BR - 0.001, max(minY + 0.001, y0))
        guard free(x, y) else { return }
        cueSpot = (x, y)
        if let b = balls[0] { b.roll(x - b.x, y - b.y); b.x = x; b.y = y }
    }
    /// يرسل الضربة: الخادم يحسبها ويرجع المسار للكل
    private func shoot(_ p: Double) {
        guard let u = ui else { return }
        guard canShoot else { whyNot(); return }
        if u.call && callPocket == nil { power = 0; say("حدد جيب السوداء أول"); Sounds.shared.illegal(); wake(); return }
        sentAt = now()
        send("s:\(Int((angle * 1000).rounded()) % 360_000):\(min(100, max(1, Int(p.rounded())))):\(Int((sx * 100).rounded())):\(Int((sy * 100).rounded())):\(callPocket.map(String.init) ?? "-")")
        wake()
    }

    // ───── قارئ الشاشة: الطبقة المخفية ─────
    fileprivate static let AIM = 200, POWER = 201, SPIN = 202, CALL = 203, SHOOT = 204, BACK = 205
    private enum Mode { case grid, aim }
    private var mode = Mode.grid
    private var focusId = -1
    private var hold: DispatchWorkItem?
    /// آخر مربع اختار كورته
    private var lastPick = -1
    /// الهدف: كورة أو مربع فاضي، والإزاحة عن نصها (٥٠ = طرفها)
    private var target: PoolBall?
    private var tx = 0.0, ty = 0.0
    private var off = 0, pow = 5, spin = 0
    private lazy var cells: [PoolCell] = (0..<CELLS).map { PoolCell($0, self) }
    private lazy var aims: [PoolCell] = [PoolTableUIView.AIM, PoolTableUIView.POWER, PoolTableUIView.SPIN, PoolTableUIView.CALL, PoolTableUIView.SHOOT, PoolTableUIView.BACK].map { PoolCell($0, self) }
    private var aimItems: [PoolCell] { aims.filter { $0.id != PoolTableUIView.CALL || ui?.call == true } }
    override var accessibilityElements: [Any]? { get { ui == nil ? [] : mode == .aim ? aimItems : cells } set {} }
    private func say(_ t: String) { Announcer.announceNow(t) }
    private func later(_ t: String) { DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { Announcer.announceNow(t) } }
    private func focus(_ id: Int) {
        guard let el = id < CELLS ? cells[max(0, id)] : aims.first(where: { $0.id == id }) else { return }
        UIAccessibility.post(notification: .layoutChanged, argument: el)
    }

    private static let files = ["ألف", "باء", "جيم", "دال", "هاء", "واو", "زاي", "حاء", "طاء"]
    private static let spins: [(String, Double, Double)] = [("النص", 0, 0), ("فوق", 0, 0.8), ("فوق يمين", 0.7, 0.7), ("يمين", 0.8, 0), ("تحت يمين", 0.7, -0.7), ("تحت", 0, -0.8), ("تحت يسار", -0.7, -0.7), ("يسار", -0.8, 0), ("فوق يسار", -0.7, 0.7)]
    private func cellOf(_ x: Double, _ y: Double) -> Int { min(16, max(0, Int(y / (TH / 17)))) * 9 + min(8, max(0, 8 - Int(x / (TW / 9)))) }
    private func cellX(_ id: Int) -> Double { (Double(8 - id % 9) + 0.5) * TW / 9 }
    private func cellY(_ id: Int) -> Double { (Double(id / 9) + 0.5) * TH / 17 }
    /// الكور الحين، والبيضاء في مكانها الجديد من لحظة ما تحطها (قبل رد الخادم)
    private var ballsNow: [PoolBall] { (ui?.balls ?? []).map { b in guard b.n == 0, let c = cueSpot else { return b }; var m = b; m.x = c.0; m.y = c.1; return m } }
    /// VoiceOver يحفظ اسم العنصر وإجراءاته أول ما يوقف عليه وما يسأل عنها ثاني: لو تغيّر المربع اللي هو عليه نحدّثه له على طول
    private var freshKey = ""
    private func freshen() {
        guard UIAccessibility.isVoiceOverRunning, anim == nil, window != nil else { return }
        // ضربت من عناصر التصويب وهي اختفت: المؤشر يرجع لمربع الكورة بمحتواه الجديد
        if mode == .grid && focusId >= CELLS { focusId = -1; focus(max(0, lastPick)); return }
        guard mode == .grid, focusId >= 0 else { freshKey = ""; return }
        let key = keyOf(focusId), was = freshKey
        freshKey = key
        guard was != key, was.hasPrefix("\(focusId)|"), cells[focusId].accessibilityElementIsFocused() else { return }
        UIAccessibility.post(notification: .layoutChanged, argument: cells[focusId])
    }
    private func keyOf(_ id: Int) -> String { "\(id)|\(label(id))|" + actions(id).map { $0.0 }.joined(separator: "|") }
    private func ballsIn(_ id: Int) -> [PoolBall] { ballsNow.filter { cellOf($0.x, $0.y) == id } }
    private func pocketAt(_ id: Int) -> String? {
        let r = id / 9, c = id % 9
        guard c == 0 || c == 8 else { return nil }
        return r == 0 || r == 16 ? "جيب الزاوية" : r == 8 ? "جيب النص" : nil
    }
    private func cellText(_ id: Int) -> String {
        let b = ballsIn(id), p = pocketAt(id)
        var out = ["\(PoolTableUIView.files[id % 9]) \(id / 9 + 1)"]
        if b.isEmpty && p == nil { out.append("فاضي") }
        out += b.map { $0.name }
        if let p { out.append(p) }
        return out.joined(separator: "، ")
    }
    fileprivate func label(_ id: Int) -> String { id < CELLS ? cellText(id) : aimText(id) }
    /// المربع على الشاشة (الأطراف توصل لطرف الشاشة، فتلقاها بسهولة)
    fileprivate func rect(_ id: Int) -> CGRect {
        if id >= CELLS {
            let items = aimItems, i = items.firstIndex { $0.id == id } ?? 0, h = bounds.height / CGFloat(max(1, items.count))
            return CGRect(x: 0, y: CGFloat(i) * h, width: bounds.width, height: h)
        }
        let c = Double(8 - id % 9), r = Double(id / 9)
        let x0 = c == 0 ? 0 : px(c * TW / 9), x1 = c == 8 ? bounds.width : px((c + 1) * TW / 9)
        let y0 = r == 0 ? 0 : py(r * TH / 17), y1 = r == 16 ? bounds.height : py((r + 1) * TH / 17)
        return CGRect(x: x0, y: y0, width: x1 - x0, height: y1 - y0)
    }

    private let soft = UIImpactFeedbackGenerator(style: .light), hard = UIImpactFeedbackGenerator(style: .heavy)
    private func buzz(_ g: UIImpactFeedbackGenerator, _ times: [Double]) {
        // المحادثة الصوتية تعيد ضبط الصوت وقت ما ينفتح المايك: نتأكد كل مرة إن الاهتزاز مسموح وقت التسجيل
        try? AVAudioSession.sharedInstance().setAllowHapticsAndSystemSoundsDuringRecording(true)
        for t in times { DispatchQueue.main.asyncAfter(deadline: .now() + t) { g.impactOccurred() } } }
    /// لمست مربع: نغمة حسب الصف (تعلى لفوق) من جهة العمود، واهتزاز حسب وش فيه
    fileprivate func focusedOn(_ id: Int) {
        guard id != focusId else { return }
        focusId = id
        guard id < CELLS else { return }
        freshKey = keyOf(id)
        Sounds.shared.poolTone(id / 9 + 1, pan: 1 - 2 * Double(id % 9) / 8)
        let b = ballsIn(id), c = id % 9, r = id / 9
        if b.contains(where: { $0.n == 0 }) { buzz(hard, [0, 0.03, 0.06, 0.09]) }
        else if b.contains(where: { $0.mine }) { buzz(hard, [0]) }
        else if !b.isEmpty { buzz(hard, [0, 0.12]) }
        else if pocketAt(id) != nil { buzz(soft, [0, 0.09, 0.18]) }
        else if c == 0 || c == 8 || r == 0 || r == 16 { buzz(soft, [0]) }
    }
    private func whereIs(_ id: Int) {
        let b = ballsIn(id)
        if b.isEmpty { say(cellText(id) + (cue().map { "، " + away(cellX(id) - $0.x, cellY(id) - $0.y) } ?? "")); return }
        say(b.map { "\($0.name) \($0.at). \($0.near)\($0.n != 0 && !$0.way.isEmpty ? ". \($0.way)" : "")" }.joined(separator: ". "))
    }
    private func away(_ dx: Double, _ dy: Double) -> String {
        let h = Int((dx / (TW / 9)).rounded()), v = Int((dy / (TH / 17)).rounded())
        func sq(_ n: Int) -> String { n == 1 ? "مربع" : n == 2 ? "مربعين" : n <= 10 ? "\(n) مربعات" : "\(n) مربع" }
        var out: [String] = []
        if v != 0 { out.append(sq(abs(v)) + (v < 0 ? " لفوق" : " لتحت")) }
        if h != 0 { out.append(sq(abs(h)) + (h < 0 ? " يسار" : " يمين")) }
        return "من البيضاء: " + (out.isEmpty ? "نفس المربع" : out.joined(separator: "، و"))
    }
    private func whyNot() { say(moving ? "الكور لسه تتحرك" : "ليس دورك") }
    /// ضغطتين على مربع: العصا تتوجه لكورته (أو للمربع نفسه لو فاضي)
    private func choose(_ id: Int) {
        guard canShoot, let c = cue() else { whyNot(); return }
        let here = ballsIn(id), b = here.first { $0.n != 0 }
        if b == nil && !here.isEmpty { say(ui?.hand != nil ? "البيضاء بيدك: روح لمربع فاضي واختر من الإجراءات حط البيضاء هنا" : "هذي البيضاء، اختر الكورة اللي تبي تضربها"); return }
        lastPick = id; target = b; tx = b?.x ?? cellX(id); ty = b?.y ?? cellY(id); off = 0
        mode = .aim; turnCue(c); focus(PoolTableUIView.AIM)
        later(b.map { "العصا على \($0.name). \($0.way). القوة \(pow)" } ?? "العصا على \(cellText(id)). \(hitText())")
    }
    private func turnCue(_ c: PoolBall) {
        let d = max(hypot(tx - c.x, ty - c.y), 2 * BR)
        angle = wrap(deg(tx - c.x, ty - c.y) + asin(min(1, max(-1, Double(off) / 50 * 2 * BR / d))) * 180 / .pi)
        wake()
    }
    /// أول كورة تلمسها البيضاء بهالاتجاه
    private func firstHit() -> PoolBall? {
        guard let c = cue() else { return nil }
        let r = angle * .pi / 180, dx = cos(r), dy = sin(r)
        var best: (PoolBall, Double)?
        for b in ui?.balls ?? [] where b.n != 0 {
            let rx = b.x - c.x, ry = b.y - c.y, along = rx * dx + ry * dy, sd = -rx * dy + ry * dx
            if along <= 0 || abs(sd) >= 2 * BR { continue }
            let at = along - (4 * BR * BR - sd * sd).squareRoot()
            if best == nil || at < best!.1 { best = (b, at) }
        }
        return best?.0
    }
    private func hitText() -> String {
        let h = firstHit()
        if let t = target, h?.n == t.n { return off == 0 ? "نص الكورة" : "\(off > 0 ? "يمينها" : "يسارها") \(abs(off))\(abs(off) >= 42 ? "، رقيقة" : "")" }
        if let h { return "تلمس \(h.name) أول" }
        return target != nil ? "ما تلمس الكورة" : "ما فيه كورة قدامها"
    }
    private func aimStep(_ d: Int) {
        guard let c = cue() else { return }
        let n = min(60, max(-60, off + d))
        if n == off { Sounds.shared.pool("off"); return }
        off = n; turnCue(c)
        Sounds.shared.pool("tick")
        let h = firstHit()
        if let t = target {
            if h?.n != t.n { Sounds.shared.pool(h == nil ? "off" : "wrong", pan: Double(off) / 60) }
            else if off == 0 { Sounds.shared.pool("center") }
            // النغمة على الكورة نفسها: كل ما بعدت عن نصها نزلت، ومن جهة اللمسة
            else { Sounds.shared.poolTone(1 + abs(off) * 13 / 50, pan: Double(off) / 50) }
        } else if h != nil { Sounds.shared.pool("wrong") }
        say(hitText())
    }
    private func powStep(_ d: Int) { pow = min(10, max(1, pow + d)); Sounds.shared.pool("tick"); say("القوة \(pow)") }
    private func spinStep(_ d: Int) { spin = (spin + d + 9) % 9; sx = PoolTableUIView.spins[spin].1; sy = PoolTableUIView.spins[spin].2; Sounds.shared.pool("tick"); say("نقطة الضرب: \(PoolTableUIView.spins[spin].0)") }
    private func callStep(_ d: Int) {
        callPocket = callPocket.map { ($0 + d + 6) % 6 } ?? (d > 0 ? 0 : 5)
        Sounds.shared.pool("tick"); say("جيب السوداء: \(pocketName)"); over.setNeedsDisplay()
    }
    private var pocketName: String { callPocket.flatMap { i in ui.flatMap { i < $0.pockets.count ? $0.pockets[i] : nil } } ?? "ما اخترته" }
    private func fire() {
        if ui?.call == true && callPocket == nil { focus(PoolTableUIView.CALL); later("حدد جيب السوداء أول، اسحب لفوق أو لتحت"); return }
        Announcer.interruptNextEvents(); shoot(Double(pow) * 10)
    }
    /// ضغطتين بإصبعين: اضرب
    fileprivate func magic() -> Bool { guard mode == .aim else { return false }; fire(); return true }
    /// يرجع للطاولة بدون ضربة
    fileprivate func back() -> Bool {
        guard mode == .aim else { return false }
        mode = .grid; focus(max(0, lastPick)); later("لغيت الاختيار")
        return true
    }
    private func jump(_ down: Bool) {
        let ids = Array(Set(ballsNow.map { cellOf($0.x, $0.y) })).sorted()
        guard let first = ids.first, let last = ids.last else { return }
        if focusId < 0 || focusId >= CELLS { focus(first); return }
        focus(down ? ids.first { $0 > focusId } ?? first : ids.last { $0 < focusId } ?? last)
    }
    /// سحب بثلاث أصابع: وقت الاستكشاف ينقلك بين الكور، ووقت التصويب خطوة دقيقة وقوة.
    /// (الاتجاه العمودي يوصل معكوس: سحب الأصابع لتحت = up)
    func swipe(_ d: SwipeDir, reads: (String, String)) {
        if mode == .aim {
            switch d { case .down: aimStep(1); case .up: aimStep(-1); case .right: powStep(1); case .left: powStep(-1) }
        } else {
            switch d { case .down: jump(false); case .up: jump(true); case .left: say(reads.0); case .right: say(reads.1) }
        }
    }
    private func placeHere(_ id: Int) {
        guard canShoot, ui?.hand != nil else { whyNot(); return }
        let q = TW / 9 * 0.3
        let tries: [(Double, Double)] = [(0, 0), (-q, 0), (q, 0), (0, -q), (0, q), (-q, -q), (q, q), (-q, q), (q, -q)]
        guard let t = tries.first(where: { free(cellX(id) + $0.0, cellY(id) + $0.1) }) else {
            Sounds.shared.illegal(); say(ui?.hand == "kitchen" && id / 9 < 13 ? "حطها ورا الخط: الصفوف من 14 إلى 17" : "المكان مو فاضي"); return
        }
        let at = (cellX(id) + t.0, cellY(id) + t.1)
        cueSpot = at; balls[0]?.x = at.0; balls[0]?.y = at.1
        send("p:\(Int((at.0 * 1000).rounded())):\(Int((at.1 * 1000).rounded()))")
        Sounds.shared.pool("rail"); say("البيضاء صارت في \(PoolTableUIView.files[id % 9]) \(id / 9 + 1)"); wake()
    }
    /// إجراءات (اسحب لفوق أو لتحت ثم ضغطتين)
    fileprivate func actions(_ id: Int) -> [(String, () -> Void)] {
        guard let u = ui else { return [] }
        var out: [(String, () -> Void)] = []
        if id < CELLS {
            if canShoot && u.hand != nil && ballsIn(id).isEmpty { out.append(("حط البيضاء هنا", { [weak self] in self?.placeHere(id) })) }
            out.append(("المكان بالضبط", { [weak self] in self?.whereIs(id) }))
        } else {
            out.append(("اضرب", { [weak self] in self?.fire() })); out.append(("ارجع للطاولة", { [weak self] in _ = self?.back() }))
        }
        out.append(("وصف الطاولة كاملة", { [weak self] in self?.say(u.all) }))
        if let l = u.last {
            out.append(("وش تغيّر", { [weak self] in self?.say(l.text) }))
            out.append(("أعد سماع آخر ضربة", { Sounds.shared.poolShot(l.sounds) }))
        }
        if id < CELLS && lastPick >= 0 { out.append(("ارجع لآخر كورة اخترتها", { [weak self] in guard let self else { return }; self.focus(self.lastPick) })) }
        if u.practice && canShoot {
            out.append(("رتّب الكور من جديد", { [weak self] in self?.mode = .grid; self?.send("rack") }))
            if u.undo { out.append(("ارجع قبل الضربة", { [weak self] in self?.mode = .grid; self?.send("undo") })) }
        }
        return out
    }
    fileprivate func click(_ id: Int) {
        switch id {
        case 0..<CELLS: choose(id)
        case PoolTableUIView.SHOOT: fire()
        case PoolTableUIView.BACK: _ = back()
        default: say(aimText(id))
        }
    }
    /// سحب بإصبع لفوق ولتحت على عنصر التصويب: الخطوة الكبيرة
    fileprivate func step(_ id: Int, _ d: Int) {
        switch id {
        case PoolTableUIView.AIM: aimStep(5 * d)
        case PoolTableUIView.POWER: powStep(d)
        case PoolTableUIView.SPIN: spinStep(d)
        case PoolTableUIView.CALL: callStep(d)
        default: break
        }
    }
    private func aimText(_ id: Int) -> String {
        switch id {
        case PoolTableUIView.AIM: return "التصويب: \(hitText())"
        case PoolTableUIView.POWER: return "القوة \(pow)"
        case PoolTableUIView.SPIN: return "نقطة الضرب: \(PoolTableUIView.spins[spin].0)"
        case PoolTableUIView.CALL: return "جيب السوداء: \(pocketName)"
        case PoolTableUIView.SHOOT: return "اضرب"
        default: return "ارجع للطاولة"
        }
    }
}

/// المؤقت ما يمسك الطاولة (تنمسح لما تطلع)
private final class PoolTick: NSObject {
    weak var v: PoolTableUIView?
    init(_ v: PoolTableUIView) { self.v = v }
    @objc func tick() { v?.tick() }
}

/// فوق الطاولة: القوة وأنت تسحب، ودوائر جيب السوداء، وكورة نقطة الضرب
private final class PoolOverlay: UIView {
    weak var table: PoolTableUIView?
    override func draw(_ rect: CGRect) {
        guard let t = table, let c = UIGraphicsGetCurrentContext() else { return }
        if t.showCall { for i in 0..<6 {
            let on = t.callPocket == i, r = 0.068 * t.s
            c.setLineWidth(on ? 4 : 2)
            c.setStrokeColor(UIColor(red: 1, green: 0.84, blue: 0.42, alpha: on ? 1 : 0.45 + 0.3 * sin(CACurrentMediaTime() * 3.3)).cgColor)
            c.strokeEllipse(in: CGRect(x: t.px(POCKETS[i].0) - r, y: t.py(POCKETS[i].1) - r, width: 2 * r, height: 2 * r))
        } }
        if t.showStrip {
            // خط رفيع بين الجيبين السفليين، يتعبى من اليمين لليسار مع القوة
            let x0 = t.stripX0, x1 = t.stripX1, y = t.stripY, hh = 2.5
            c.setFillColor(UIColor(white: 0, alpha: 0.55).cgColor)
            c.addPath(UIBezierPath(roundedRect: CGRect(x: x0, y: y - hh, width: x1 - x0, height: 2 * hh), cornerRadius: hh).cgPath); c.fillPath()
            c.setStrokeColor(UIColor(red: 1, green: 0.84, blue: 0.42, alpha: 0.55).cgColor); c.setLineWidth(0.8)
            c.addPath(UIBezierPath(roundedRect: CGRect(x: x0, y: y - hh, width: x1 - x0, height: 2 * hh), cornerRadius: hh).cgPath); c.strokePath()
            if t.stripOn && t.power > 0 {
                let w = (x1 - x0) * t.power / 100
                c.saveGState()
                c.addPath(UIBezierPath(roundedRect: CGRect(x: x1 - w, y: y - hh, width: w, height: 2 * hh), cornerRadius: hh).cgPath); c.clip()
                let cols = [UIColor(red: 0.26, green: 0.77, blue: 0.42, alpha: 1).cgColor, UIColor(red: 0.95, green: 0.79, blue: 0.3, alpha: 1).cgColor, UIColor(red: 0.92, green: 0.3, blue: 0.24, alpha: 1).cgColor] as CFArray
                if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: cols, locations: nil) { c.drawLinearGradient(g, start: CGPoint(x: x1, y: y), end: CGPoint(x: x0, y: y), options: []) }
                c.restoreGState()
            }
        }
        if t.pulling && !t.stripOn {
            let x = t.px(-0.085), y0 = t.py(TH * 0.56), y1 = t.py(TH * 0.94)
            c.setFillColor(UIColor(white: 0, alpha: 0.8).cgColor); c.addPath(UIBezierPath(roundedRect: CGRect(x: x - 2.5, y: y0, width: 5, height: y1 - y0), cornerRadius: 2.5).cgPath); c.fillPath()
            let h = (y1 - y0) * t.power / 100
            c.addPath(UIBezierPath(roundedRect: CGRect(x: x - 2.5, y: y1 - h, width: 5, height: h), cornerRadius: 2.5).cgPath); c.clip()
            let cols = [UIColor(red: 0.26, green: 0.77, blue: 0.42, alpha: 1).cgColor, UIColor(red: 0.95, green: 0.79, blue: 0.3, alpha: 1).cgColor, UIColor(red: 0.92, green: 0.3, blue: 0.24, alpha: 1).cgColor] as CFArray
            if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: cols, locations: nil) { c.drawLinearGradient(g, start: CGPoint(x: 0, y: y1), end: CGPoint(x: 0, y: y0), options: []) }
            c.resetClip()
        }
        if t.spinOpen {
            let r = t.spinR, m = CGPoint(x: bounds.midX, y: bounds.midY), sc = contentScaleFactor
            c.setFillColor(UIColor(white: 0, alpha: 0.35).cgColor); c.fill(bounds)
            if let im = BallArt.shared.draw(0, Quat(), Int(2 * r * sc)) { UIImage(cgImage: im, scale: sc, orientation: .up).draw(in: CGRect(x: m.x - r, y: m.y - r, width: 2 * r, height: 2 * r)) }
            c.setStrokeColor(UIColor(white: 0, alpha: 0.33).cgColor); c.setLineWidth(1)
            c.move(to: CGPoint(x: m.x - r * 0.55, y: m.y)); c.addLine(to: CGPoint(x: m.x + r * 0.55, y: m.y)); c.move(to: CGPoint(x: m.x, y: m.y - r * 0.55)); c.addLine(to: CGPoint(x: m.x, y: m.y + r * 0.55)); c.strokePath()
            // راس المضرب نفسه على النقطة، ويمشي مع إصبعك
            let h = CGPoint(x: m.x + t.sx * r * 0.55, y: m.y - t.sy * r * 0.55), hr = r * 0.17
            c.setShadow(offset: CGSize(width: 0, height: 4), blur: 8, color: UIColor(white: 0, alpha: 0.6).cgColor)
            for (k, col) in [(1.35, PoolArt.head(Look.poolCue)), (1.0, 0xF4EFE0), (0.8, 0x2B6FB8), (0.42, 0x69B0EE)] as [(Double, UInt32)] {
                c.setFillColor(PoolArt.color(col).cgColor); c.fillEllipse(in: CGRect(x: h.x - hr * k, y: h.y - hr * k, width: 2 * hr * k, height: 2 * hr * k))
                c.setShadow(offset: .zero, blur: 0, color: nil)
            }
        }
    }
}

// ───── الشاشة ─────

/// يوصّل الطاولة بإيماءات قارئ الشاشة
private final class PoolRef: ObservableObject {
    weak var view: PoolTableUIView?
    /// اللي يبان الحين: النتيجة والدور يتغيرون بعد ما توقف الكور، مو قبل
    @Published var seen: CardsView?
    private var no = 0
    private var work: DispatchWorkItem?
    func push(_ c: CardsView, _ mySeat: Int?) {
        work?.cancel()
        let n = c.pool?.no ?? 0
        let wait = seen != nil && n > no ? c.pool?.last.map { poolWait($0, mySeat) } ?? 0 : max(0, until - CACurrentMediaTime())
        no = n
        if wait <= 0 { seen = c; return }
        until = CACurrentMediaTime() + wait
        let w = DispatchWorkItem { [weak self] in self?.seen = c }
        work = w; DispatchQueue.main.asyncAfter(deadline: .now() + wait, execute: w)
    }
    private var until = 0.0
}

private struct PoolTableRep: UIViewRepresentable {
    let p: PoolView, mySeat: Int?, watching: Bool, ref: PoolRef, conn: TableConnection, send: (String) -> Void
    func makeUIView(context: Context) -> PoolTableUIView {
        let v = PoolTableUIView(); ref.view = v
        v.onCue = { [weak conn] s in conn?.sendCue(s) }
        if let m = conn.cue { v.remote(m) }
        conn.onCue = { [weak v] m in v?.remote(m) }
        return v
    }
    func updateUIView(_ v: PoolTableUIView, context: Context) { v.send = send; v.update(p, mySeat: mySeat, watching: watching) }
}

/// البلياردو: صف اللاعبين فوق، والطاولة تحته ثابتة في مكانها. أي شي يطلع يصير فوق الطاولة وما يحركها
struct PoolBoard: View {
    let v: TableView
    let c: CardsView
    let p: PoolView
    @ObservedObject var conn: TableConnection
    let isOwner: Bool
    @StateObject private var ref = PoolRef()
    /// كم تنزل الطاولة تحت حد الأمان (يبقى مكان خط الجهاز)
    static var bleed: CGFloat {
        let w = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.windows.first }.first
        return max(0, (w?.safeAreaInsets.bottom ?? 0) - 12)
    }

    private func send(_ id: String) {
        if UIAccessibility.isVoiceOverRunning { Announcer.interruptNextEvents() }
        conn.send(["type": "cards", "action": ["op": "button", "id": id] as JSON])
    }
    private var stamp: String { "\(p.no)|\(c.status)|\(c.over)|\(c.buttons.count)|" + c.seats.map { "\($0.name)\($0.note)\($0.turn)" }.joined() + c.readLeft }

    var body: some View {
        let seen = ref.seen ?? c
        VStack(spacing: 4) {
            if !p.practice {
                HStack(spacing: 6) { ForEach(seen.seats, id: \.seat) { box($0, over: seen.over) } }.frame(height: 42)
            }
            PoolTableRep(p: p, mySeat: v.mySeat, watching: !p.can && !c.over && c.seats.contains { $0.turn && $0.seat != v.mySeat }, ref: ref, conn: conn, send: send)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .overlay(alignment: .bottom) { if !seen.buttons.isEmpty || seen.over { panel(seen) } }
                // من طرف الشاشة لطرفها، وتنزل لآخرها (هوامش الصفحة ما تنطبق عليها)
                .padding(.horizontal, -16).padding(.bottom, p.practice ? 0 : -(8 + PoolBoard.bleed))
            // التدريب: أزراره ثابتة تحت الطاولة
            if p.practice {
                ButtonsBar {
                    HStack(spacing: 6) {
                        SmallButton("رتّب الكور من جديد", enabled: p.can, compact: true) { send("rack") }.frame(maxWidth: .infinity)
                        SmallButton("ارجع قبل الضربة", enabled: p.can && p.undo, compact: true) { send("undo") }.frame(maxWidth: .infinity)
                    }
                }
            }
        }
        .onAppear {
            ref.push(c, v.mySeat)
            Gestures.shared.set("pool") { [ref] d in
                guard let t = ref.view else { return false }
                t.swipe(d, reads: (ref.seen?.readLeft ?? "", ref.seen?.readRight ?? "")); return true
            }
        }
        .onDisappear { Gestures.shared.clear("pool") }
        // task(id:) تاخذ الحالة الجديدة نفسها (onChange كانت تعطي الحالة اللي قبلها، فيطلع الدور والنتيجة مقلوبين)
        .task(id: stamp) { ref.push(c, v.mySeat) }
    }

    private func panel(_ seen: CardsView) -> some View {
        VStack(spacing: 10) {
            Text(trSpoken(seen.status)).font(.system(size: fsT(16), weight: .bold)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
            ForEach(seen.buttons, id: \.id) { b in SmallButton(b.label, primary: b.primary) { send(b.id) } }
            if seen.over && isOwner { NewMatchButton(label: "مباراة جديدة", v: v, conn: conn, small: true) }
        }
        .padding(16).frame(maxWidth: 300)
        .background(RoundedRectangle(cornerRadius: 18).fill(Color(red: 0.06, green: 0.06, blue: 0.07).opacity(0.95)))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold.opacity(0.5), lineWidth: 1))
        .padding(12)
    }

    /// اسم اللاعب ونوع كوره وكم باقي له، واللي عليه الدور مضيء
    private func box(_ s: CardsView.Seat, over: Bool) -> some View {
        let me = s.seat == v.mySeat
        let target = v.seatUid(s.seat)
        let human = !me && !target.isEmpty && !target.hasPrefix("bot-") && v.seat(s.seat)?.isBot != true
        let name = me ? "أنت" : s.name
        let on = s.turn && !over
        return VStack(spacing: 0) {
            Text(trSpoken(name)).font(.system(size: 13, weight: .bold)).foregroundColor(on ? Palette.gold : Palette.text).lineLimit(1).minimumScaleFactor(0.7)
            Text(trSpoken(s.note)).font(.system(size: 11)).foregroundColor(Palette.textDim).lineLimit(1).minimumScaleFactor(0.7)
        }
        .padding(.horizontal, 6).frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(RoundedRectangle(cornerRadius: 12).fill(on ? Palette.gold.opacity(0.18) : Color.black.opacity(0.4)))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(on ? Palette.gold : Color.white.opacity(0.25), lineWidth: on ? 2 : 1))
        .contentShape(Rectangle())
        .onTapGesture { if human { PlayerMenu.shared.open = target } }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(name)\(lvlSay(v, s.seat))، \(s.note)\(on ? "، عليه الدور" : "")"))
        .accessibilityAction(named: Text(trSpoken("خيارات اللاعب"))) { if human { PlayerMenu.shared.open = target } }
    }
}
