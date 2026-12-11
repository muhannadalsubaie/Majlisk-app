// Bowling throw area (iOS). Mirrors src/swipe.h; the Android file uses the same model and the same gesture.
//
// Without VoiceOver: put a finger down, slide sideways to move the ball, swipe up to throw.
// With VoiceOver: the SAME movement after "double-tap and hold": double-tap, keep the second tap down,
//   then slide/swipe. VoiceOver's pass-through sends the finger movement to this view (Apple: "As the
//   person's finger moves around, VoiceOver sends touch events directly to the control"). TalkBack does the
//   same with the same gesture (it is how sliders are dragged there), so blind players learn one method.
// Placing is RELATIVE (the ball moves by how far the finger moved), because VoiceOver starts the
// pass-through at the activation point, not under the finger.
// Not wired into the app: bowling is a separate prototype (proto/bowling).
import SwiftUI
import UIKit

struct BowlingThrow { var x: Float; var speed: Float; var angleDeg: Float; var revs: Float; var axisDeg: Float }

/// Gesture -> throw, same numbers as src/swipe.h and the Android model.
struct SwipeThrowModel {
    static let maxX: Float = 0.42, placeSpan: Float = 0.7, minSwipe: Float = 0.12
    var aimX: Float = 0
    private var startX: Float = 0
    static func laneDelta(_ dx: Float) -> Float { -dx / (placeSpan * 0.5) * maxX }
    mutating func begin() { startX = aimX }
    mutating func move(from x0: Float, to x: Float) { aimX = min(max(startX + Self.laneDelta(x - x0), -Self.maxX), Self.maxX) }
    /// points: (t s, x 0..1 left->right, y 0..1 top->bottom). Returns a throw, or nil when it was only placing.
    mutating func gesture(_ g: [(t: Float, x: Float, y: Float)]) -> BowlingThrow? {
        guard g.count >= 2, let first = g.first, let last = g.last else { return nil }
        begin()
        var k = 0
        while k < g.count && first.y - g[k].y < Self.minSwipe { move(from: first.x, to: g[k].x); k += 1 }
        if k == g.count || g.count < 3 { return nil }
        let i0 = g.firstIndex { $0.y <= last.y + 0.35 } ?? 0
        let a = g[i0]
        let dy = a.y - last.y, dx = last.x - a.x, dt = max(0.02, last.t - a.t)
        let vel = dy / dt
        let L = max(1e-3, (dx * dx + dy * dy).squareRoot())
        var curve: Float = 0
        for p in g[i0...] {
            let d = (dx * (a.y - p.y) - dy * (p.x - a.x)) / L
            if abs(d) > abs(curve) { curve = d }
        }
        let c = min(max(curve / L, -0.3), 0.3), kk = abs(c) / 0.3
        return BowlingThrow(x: aimX,
                            speed: min(max(3.6 + 1.5 * vel, 5), 10.5),
                            angleDeg: min(max(-atan2(dx, dy) * 57.2958 * 0.08, -3), 3),
                            revs: 60 + 400 * kk,
                            axisDeg: (5 + 50 * kk) * (c > 0 ? -1 : 1))
    }
    /// spoken position for screen reader players
    static func zoneName(_ x: Float) -> String {
        let u = -x / maxX   // +1 = right
        if u > 0.8 { return "أقصى اليمين" }
        if u > 0.25 { return "يمين" }
        if u < -0.8 { return "أقصى اليسار" }
        if u < -0.25 { return "يسار" }
        return "وسط"
    }
}

final class BowlingThrowView: UIView {
    var onPlace: ((Float) -> Void)?          // live ball position while placing (lane x, m)
    var onThrow: ((BowlingThrow) -> Void)?
    private var model = SwipeThrowModel()
    private var points: [(t: Float, x: Float, y: Float)] = []
    private var t0: TimeInterval = 0
    private var zone = "وسط"
    private var lastSpoken = Date.distantPast
    private let tick = UISelectionFeedbackGenerator()

    override init(frame: CGRect) {
        super.init(frame: frame)
        isMultipleTouchEnabled = true
        isAccessibilityElement = true
        accessibilityLabel = "منطقة الرمي"
        accessibilityHint = "انقر مرتين وثبّت، ثم اسحب يمين ويسار لمكان الكورة، واسحب لفوق للرمي"
    }
    required init?(coder: NSCoder) { fatalError() }

    // the pass-through drag starts here: bottom centre, where the ball is
    override var accessibilityActivationPoint: CGPoint {
        get { convert(CGPoint(x: bounds.midX, y: bounds.maxY - bounds.height * 0.15), to: nil) }
        set { }
    }

    private func point(_ e: UIEvent?) -> CGPoint? {
        guard let ts = e?.touches(for: self), !ts.isEmpty else { return nil }
        let ps = ts.map { $0.location(in: self) }
        return CGPoint(x: ps.map(\.x).reduce(0, +) / CGFloat(ps.count), y: ps.map(\.y).reduce(0, +) / CGFloat(ps.count))
    }
    private func add(_ e: UIEvent?) {
        guard let p = point(e), bounds.width > 0, bounds.height > 0 else { return }
        let pt = (t: Float((e?.timestamp ?? 0) - t0), x: Float(p.x / bounds.width), y: Float(p.y / bounds.height))
        points.append(pt)
        guard let f = points.first, f.y - pt.y < SwipeThrowModel.minSwipe else { return }
        // still placing: move the ball live (relative to where the finger started)
        var m = model; m.begin(); m.move(from: f.x, to: pt.x)
        onPlace?(m.aimX)
        let z = SwipeThrowModel.zoneName(m.aimX)
        if z != zone {
            zone = z
            if z == "وسط" || z.hasPrefix("أقصى") { tick.selectionChanged() }
            // VoiceOver: say where the ball is, throttled so it doesn't talk over the game sound
            if UIAccessibility.isVoiceOverRunning, Date().timeIntervalSince(lastSpoken) > 0.3 {
                lastSpoken = Date()
                UIAccessibility.post(notification: .announcement, argument: z)
            }
        }
    }
    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        if points.isEmpty { t0 = event?.timestamp ?? 0; tick.prepare() }
        add(event)
    }
    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) { add(event) }
    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        add(event)
        if let all = event?.touches(for: self), all.allSatisfy({ $0.phase == .ended || $0.phase == .cancelled }) { finish() }
    }
    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) { points.removeAll() }
    private func finish() {
        let g = points; points.removeAll()
        if let th = model.gesture(g) { onThrow?(th) } else { onPlace?(model.aimX) }
    }
}

struct BowlingThrowArea: UIViewRepresentable {
    var onPlace: (Float) -> Void
    var onThrow: (BowlingThrow) -> Void
    func makeUIView(context: Context) -> BowlingThrowView { let v = BowlingThrowView(); v.onPlace = onPlace; v.onThrow = onThrow; return v }
    func updateUIView(_ v: BowlingThrowView, context: Context) { v.onPlace = onPlace; v.onThrow = onThrow }
}
