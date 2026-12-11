// Bowling throw area (iOS): the same drag-to-place / swipe-up-to-throw for everyone, with or without VoiceOver.
// VoiceOver: the area has the .allowsDirectInteraction trait, so once VoiceOver reaches it, touches go
// straight to the game (no VoiceOver gestures inside it). One finger or two fingers both work, so the
// two-finger swipe taught for Android works here too.
// Not wired into the app: bowling is a separate prototype (proto/bowling). Mirrors src/swipe.h.
import SwiftUI
import UIKit

struct BowlingThrow { var x: Float; var speed: Float; var angleDeg: Float; var revs: Float; var axisDeg: Float }

/// Gesture -> throw, same numbers as src/swipe.h (SwipeThrow).
struct SwipeThrowModel {
    static let maxX: Float = 0.42, placeSpan: Float = 0.7, minSwipe: Float = 0.12
    var aimX: Float = 0
    static func laneX(_ sx: Float) -> Float { -min(max((sx - 0.5) / (placeSpan * 0.5), -1), 1) * maxX }
    mutating func drag(_ sx: Float) { aimX = Self.laneX(sx) }
    /// points: (t seconds, x 0..1 left->right, y 0..1 top->bottom). Returns a throw, or nil when it was a placement.
    mutating func gesture(_ g: [(t: Float, x: Float, y: Float)]) -> BowlingThrow? {
        guard g.count >= 3, let first = g.first, let last = g.last else { return nil }
        if first.y - last.y < Self.minSwipe { drag(last.x); return nil }
        let i0 = g.firstIndex { $0.y <= last.y + 0.35 } ?? 0
        let a = g[i0]
        let dy = a.y - last.y, dx = last.x - a.x, dt = max(0.02, last.t - a.t)
        let vel = dy / dt
        let L = max(1e-3, (dx * dx + dy * dy).squareRoot())
        var curve: Float = 0
        for p in g[i0...] {
            let cx = p.x - a.x, cy = a.y - p.y
            let d = (dx * cy - dy * cx) / L
            if abs(d) > abs(curve) { curve = d }
        }
        let c = min(max(curve / L, -0.3), 0.3), k = abs(c) / 0.3
        return BowlingThrow(x: aimX,
                            speed: min(max(3.6 + 1.5 * vel, 5), 10.5),
                            angleDeg: min(max(-atan2(dx, dy) * 57.2958 * 0.08, -3), 3),
                            revs: 60 + 400 * k,
                            axisDeg: (5 + 50 * k) * (c > 0 ? -1 : 1))
    }
}

final class BowlingThrowView: UIView {
    var onPlace: ((Float) -> Void)?          // live ball position while placing (lane x, m)
    var onThrow: ((BowlingThrow) -> Void)?
    private var model = SwipeThrowModel()
    private var points: [(t: Float, x: Float, y: Float)] = []
    private var t0: TimeInterval = 0
    private var lastTick: Int = 0
    private let tick = UISelectionFeedbackGenerator()

    override init(frame: CGRect) {
        super.init(frame: frame)
        isMultipleTouchEnabled = true
        isAccessibilityElement = true
        accessibilityLabel = "منطقة الرمي"
        accessibilityHint = "اسحب يمين ويسار لمكان الكورة، واسحب لفوق بإصبع أو إصبعين للرمي"
        accessibilityTraits = [.allowsDirectInteraction]
    }
    required init?(coder: NSCoder) { fatalError() }

    // two fingers: follow their midpoint, so a two-finger swipe reads like a one-finger swipe
    private func point(_ e: UIEvent?) -> CGPoint? {
        guard let ts = e?.touches(for: self), !ts.isEmpty else { return nil }
        let ps = ts.map { $0.location(in: self) }
        return CGPoint(x: ps.map(\.x).reduce(0, +) / CGFloat(ps.count), y: ps.map(\.y).reduce(0, +) / CGFloat(ps.count))
    }
    private func add(_ e: UIEvent?) {
        guard let p = point(e), bounds.width > 0, bounds.height > 0 else { return }
        let t = Float((e?.timestamp ?? 0) - t0)
        let x = Float(p.x / bounds.width), y = Float(p.y / bounds.height)
        points.append((t, x, y))
        // placing (finger mostly sideways): the ball follows live, with a tick at centre and edges
        if let f = points.first, f.y - y < SwipeThrowModel.minSwipe {
            let lx = SwipeThrowModel.laneX(x)
            onPlace?(lx)
            let zone = abs(lx) < 0.03 ? 1 : (abs(lx) > SwipeThrowModel.maxX - 0.01 ? 2 : 0)
            if zone != 0 && zone != lastTick { tick.selectionChanged() }
            lastTick = zone
        }
    }
    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        if points.isEmpty { t0 = event?.timestamp ?? 0; tick.prepare() }
        add(event)
    }
    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) { add(event) }
    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        add(event)
        // wait for the last finger to lift
        if let all = event?.touches(for: self), all.allSatisfy({ $0.phase == .ended || $0.phase == .cancelled }) { finish() }
    }
    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) { points.removeAll() }
    private func finish() {
        let g = points; points.removeAll()
        if let th = model.gesture(g) { onThrow?(th) } else if let l = g.last { model.drag(l.x); onPlace?(model.aimX) }
    }
}

struct BowlingThrowArea: UIViewRepresentable {
    var onPlace: (Float) -> Void
    var onThrow: (BowlingThrow) -> Void
    func makeUIView(context: Context) -> BowlingThrowView { let v = BowlingThrowView(); v.onPlace = onPlace; v.onThrow = onThrow; return v }
    func updateUIView(_ v: BowlingThrowView, context: Context) { v.onPlace = onPlace; v.onThrow = onThrow }
}
