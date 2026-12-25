import UIKit

/// أشكال البلياردو اللي تختارها من «المظهر»: لون الطاولة، ولون العصا، وشكلها (نفس بيانات الأندرويد)
enum PoolArt {
    /// لون الطاولة: الاسم، وملف صورتها، ولونين لمربع الاختيار
    static let tables: [(name: String, file: String, light: UInt32, dark: UInt32)] = [
        ("أخضر", "pool_table_green", 0x1E8A5A, 0x0B4A30),
        ("كحلي", "pool_table_navy", 0x2B62A8, 0x102C58),
        ("عنابي", "pool_table_wine", 0xA82E44, 0x55101E),
        ("بنفسجي", "pool_table_purple", 0x7A4FC0, 0x35206A),
        ("رمادي فحمي", "pool_table_gray", 0x66707A, 0x2A3036),
        ("فيروزي", "pool_table_teal", 0x1C9AA6, 0x0A4A54),
        ("رملي", "pool_table_sand", 0xD8B878, 0x8F7038),
    ]
    /// لون العصا: الخشب، والمقبض، والحلقات
    struct Cue { let name: String; let shaft, butt, inlay: [UInt32] }
    static let cues: [Cue] = [
        Cue(name: "خشبي", shaft: [0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433], butt: [0x3A1512, 0x8F3F2F, 0x5A221A, 0x230B09], inlay: [0xA07B2C, 0xFFE9A8, 0x7F5F1D]),
        Cue(name: "أسود", shaft: [0x26282B, 0x8A9096, 0x3B3F43, 0x101113], butt: [0x0B0B0C, 0x4B4D50, 0x1B1C1E, 0x050505], inlay: [0x8C9094, 0xFFFFFF, 0x74787C]),
        Cue(name: "أزرق", shaft: [0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433], butt: [0x0A1C44, 0x3F74CC, 0x17408C, 0x06102A], inlay: [0x8C9094, 0xFFFFFF, 0x74787C]),
        Cue(name: "أخضر", shaft: [0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433], butt: [0x06301F, 0x2F9A68, 0x0F5A3A, 0x031A11], inlay: [0xA07B2C, 0xFFE9A8, 0x7F5F1D]),
        Cue(name: "عنابي", shaft: [0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433], butt: [0x3D0712, 0xB8304A, 0x741527, 0x21030A], inlay: [0xA07B2C, 0xFFE9A8, 0x7F5F1D]),
        Cue(name: "أبيض", shaft: [0xBDB7A6, 0xFFFFFF, 0xE9E4D6, 0x8F8977], butt: [0x9A9484, 0xFFFFFF, 0xDAD4C4, 0x6F6A5C], inlay: [0xA07B2C, 0xFFE9A8, 0x7F5F1D]),
        Cue(name: "ذهبي", shaft: [0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433], butt: [0x7A5A16, 0xFFE9A8, 0xD9B45A, 0x5A4110], inlay: [0x0B0B0C, 0x4B4D50, 0x050505]),
        Cue(name: "بنفسجي", shaft: [0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433], butt: [0x24104A, 0x8A5CD0, 0x4A2A8C, 0x150A2E], inlay: [0x8C9094, 0xFFFFFF, 0x74787C]),
    ]
    /// لون خشب العصا (لراسها لما تشوفه من قدام)
    static func head(_ i: Int) -> UInt32 { cues[cues.indices.contains(i) ? i : 0].shaft[2] }
    static let shapes = ["كلاسيكي", "مثلثات", "ألماس", "حلقات"]

    private static let black: [UInt32] = [0x120D0B, 0x574236, 0x0C0807], ivory: [UInt32] = [0xD9D4C5, 0xFFFFFF, 0xA9A492], tip: [UInt32] = [0x2B6FB8, 0x69B0EE, 0x1D4F88]
    static func color(_ h: UInt32) -> UIColor { UIColor(red: CGFloat(h >> 16 & 255) / 255, green: CGFloat(h >> 8 & 255) / 255, blue: CGFloat(h & 255) / 255, alpha: 1) }

    /// صورة طاولة (الاختيار غير الموجود = الأولى)
    static func table(_ i: Int) -> UIImage? {
        let f = tables[tables.indices.contains(i) ? i : 0].file
        return (Bundle.main.path(forResource: f, ofType: "webp", inDirectory: "Media/pool") ?? Bundle.main.path(forResource: f, ofType: "webp", inDirectory: "pool")).flatMap { UIImage(contentsOfFile: $0) }
    }

    /// آخر العصا بس (من from إلى نهايتها) بعرض width: لصفحة المظهر
    static func cueButt(width: Double, h: Double, color: Int, shape: Int, from: Double) -> UIImage {
        let len = width / (1 - from), full = cueImage(len: len, w0: h * 0.43, w1: h, color: color, shape: shape)
        return UIGraphicsImageRenderer(size: CGSize(width: width, height: h)).image { _ in full.draw(at: CGPoint(x: -from * len, y: 0)) }
    }

    /// العصا أفقية، راسها يسار ومقبضها يمين: len طولها، وw0 عرض الراس، وw1 عرض المقبض. flat: ظلها (سوداء كلها)
    static func cueImage(len: Double, w0: Double, w1: Double, color ci: Int, shape: Int, flat: Bool = false) -> UIImage {
        let col = cues[cues.indices.contains(ci) ? ci : 0], m = w1 / 2
        func w(_ t: Double) -> Double { w0 + (w1 - w0) * t }
        return UIGraphicsImageRenderer(size: CGSize(width: len, height: w1)).image { r in
            let g = r.cgContext
            func fill(_ pts: [(Double, Double)], _ h: Double, _ cs: [UInt32]) {
                g.saveGState(); defer { g.restoreGState() }
                g.addLines(between: pts.map { CGPoint(x: $0.0, y: $0.1 + m) }); g.closePath(); g.clip()
                if flat { g.setFillColor(UIColor.black.cgColor); g.fill(CGRect(x: 0, y: 0, width: len, height: w1)); return }
                guard let gr = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: cs.map { color($0).cgColor } as CFArray, locations: nil) else { return }
                g.drawLinearGradient(gr, start: CGPoint(x: 0, y: m - h / 2), end: CGPoint(x: 0, y: m + h / 2), options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
            }
            func part(_ a: Double, _ b: Double, _ cs: [UInt32]) {
                let wa = w(a) / 2, wb = w(b) / 2
                fill([(a * len, -wa), (b * len, -wb), (b * len, wb), (a * len, wa)], wb * 2, cs)
            }
            if flat { part(0, 1, black); return }
            // شكل داخل العصا: نقاطه (على الطول 0..1، وعلى العرض -1..1)
            func poly(_ cs: [UInt32], _ v: [(Double, Double)]) { fill(v.map { ($0.0 * len, $0.1 * w($0.0) / 2) }, w(0.7), cs) }
            func ring(_ a: Double, _ b: Double) { part(a, b, col.inlay) }
            part(0, 0.012, tip); part(0.012, 0.035, ivory); part(0.035, 0.6, col.shaft)
            switch shape {
            case 1: // رؤوس طويلة تدخل في الخشب
                part(0.72, 0.985, col.butt); part(0.6, 0.72, col.shaft)
                poly(col.inlay, [(0.605, 0), (0.72, -1), (0.72, 1)]); poly(col.butt, [(0.622, 0), (0.72, -0.82), (0.72, 0.82)])
                ring(0.6, 0.606); ring(0.76, 0.768); part(0.768, 0.9, black); ring(0.9, 0.908)
            case 2: // معينات صدف
                ring(0.6, 0.612); part(0.612, 0.985, col.butt)
                for t in [0.65, 0.7, 0.75] { poly(ivory, [(t - 0.021, 0), (t, -0.62), (t + 0.021, 0), (t, 0.62)]) }
                ring(0.79, 0.796); part(0.796, 0.9, black); ring(0.9, 0.906)
                poly(ivory, [(0.925, 0), (0.944, -0.62), (0.963, 0), (0.944, 0.62)])
            case 3: // حلقات
                ring(0.6, 0.61); part(0.61, 0.985, col.butt)
                for t in [0.632, 0.654, 0.676, 0.698, 0.905, 0.927, 0.949] { ring(t, t + 0.007) }
                part(0.72, 0.88, black); ring(0.713, 0.72); ring(0.88, 0.887)
            default:
                ring(0.6, 0.615); part(0.615, 0.68, black); part(0.68, 0.9, col.butt); part(0.9, 0.985, black)
            }
            ring(0.985, 1)
        }
    }
}
