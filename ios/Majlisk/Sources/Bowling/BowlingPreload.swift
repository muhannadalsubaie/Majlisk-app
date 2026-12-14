import UIKit
import QuartzCore

/// صالة البولينج جاهزة دايم: وأنت في طاولة البولينج، صالتك (الثيم اللي مختاره أنت من الإعدادات)
/// وكور اللاعبين ورسوميات كرت الشاشة تتجهز بالخلفية وتبقى جاهزة، فالمباراة تفتح على طول بأعلى جودة.
/// المحرك على الخيط الرئيسي، والتجهيز موزّع على الإطارات فالصفحة تبقى سلسة.
final class BowlingPreload: NSObject {
    static let shared = BowlingPreload()
    private var hall: OpaquePointer?
    private var key = ""
    private var ready = false
    private var link: CADisplayLink?

    private static func keyOf(_ theme: String, _ tier: Int) -> String { "\(theme)/\(tier)" }

    static var ballsDir: String {
        Bundle.main.resourcePath.map { $0 + "/bowling/balls" }
            .flatMap { FileManager.default.fileExists(atPath: $0) ? $0 : nil } ?? ""
    }

    /// يجهّز صالة الثيم المختار (لو ما هي جاهزة). ينادى من صفحة الطاولة
    func ensure(balls: [String]) {
        let theme = BowlingLooks.hall
        let tier = BowlingGame.deviceTier()
        let k = Self.keyOf(theme, tier)
        if k == key { return }
        release()
        guard let scene = BowlingGame.scenePath(theme, lite: tier == 0) ?? BowlingGame.scenePath(theme, lite: false) else { return }
        let skins = Array(Set(balls.filter { !$0.isEmpty })).joined(separator: ",")
        let dir = Self.ballsDir
        hall = scene.withCString { sp in theme.withCString { tp in dir.withCString { dp in skins.withCString { kp in
            bowling_hall_preload(sp, tp, Int32(tier), Int32(BOWLING_BACKEND_METAL.rawValue), dir.isEmpty ? nil : dp, skins.isEmpty ? nil : kp)
        } } } }
        guard hall != nil else { return }
        key = k; ready = false
        let l = CADisplayLink(target: self, selector: #selector(step))
        l.preferredFramesPerSecond = 60
        l.add(to: .main, forMode: .common)
        link = l
    }

    @objc private func step() {
        guard let h = hall, !ready else { link?.invalidate(); link = nil; return }
        ready = bowling_hall_step(h) != 0
        if ready { link?.invalidate(); link = nil }
    }

    /// المباراة بدأت: تاخذ الصالة الجاهزة (لو هي نفس الثيم والجودة)، والمحرك يتكفل فيها من هنا
    func take(theme: String, tier: Int) -> OpaquePointer? {
        guard let h = hall, key == Self.keyOf(theme, tier) else { return nil }
        link?.invalidate(); link = nil
        hall = nil; key = ""; ready = false
        return h
    }

    /// طلعت من الطاولة: نرجّع الذاكرة
    func release() {
        link?.invalidate(); link = nil
        if let h = hall { bowling_hall_destroy(h) }
        hall = nil; key = ""; ready = false
    }
}
