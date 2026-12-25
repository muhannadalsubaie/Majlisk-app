import SwiftUI
import UIKit
import CoreText

/// ألوان أوراق لونو. wild للأوراق اللي تغيّر اللون
enum LonoColor: String, CaseIterable {
    case red, yellow, green, blue, wild
    /// ألوان صافية مشبعة (مثل صورة التصميم): أحمر أحمر، وأخضر أخضر
    var rgb: UInt32 {
        switch self { case .red: 0xE3141E; case .yellow: 0xFFC400; case .green: 0x0BA43C; case .blue: 0x1250C4; case .wild: 0x111316 }
    }
    var label: String {
        switch self { case .red: "حمراء"; case .yellow: "صفراء"; case .green: "خضراء"; case .blue: "زرقاء"; case .wild: "" }
    }
}

/// رسم أوراق لونو بالكود (بدون صور)، والصورة تنحفظ لكل نوع ولون ومقاس
enum LonoCards {
    static let ratio: CGFloat = 0.64
    /// "0".."9" و skip و reverse و draw2، ولأوراق تغيير اللون: wild و wild4
    static let values = (0...9).map { "\($0)" } + ["skip", "reverse", "draw2"]
    private static let gold: UInt32 = 0xE8B54A, navy: UInt32 = 0x0A1A33, saduRed: UInt32 = 0xB8322A, cream: UInt32 = 0xF6E3AE

    /// نص VoiceOver بالأرقام العربية: «بطاقة حمراء رقم ٥»
    static func label(_ color: LonoColor, _ value: String, faceUp: Bool = true) -> String {
        if !faceUp { return "بطاقة مقلوبة" }
        let ar = String(value.map { c in c.isASCII && c.isNumber ? Character(UnicodeScalar(0x0660 + Int(String(c))!)!) : c })
        switch value {
        case "wild": return "بطاقة تغيير اللون"
        case "wild4": return "بطاقة تغيير اللون واسحب ٤"
        case "skip": return "بطاقة \(color.label) تخطي"
        case "reverse": return "بطاقة \(color.label) عكس الاتجاه"
        case "draw2": return "بطاقة \(color.label) اسحب ٢"
        default: return "بطاقة \(color.label) رقم \(ar)"
        }
    }

    private static let cache: NSCache<NSString, UIImage> = { let c = NSCache<NSString, UIImage>(); c.totalCostLimit = 24 * 1024 * 1024; return c }()
    /// خط الرقعة لكلمة «مجلسك» (Aref Ruqaa، رخصة OFL): نسجله من ملفات التطبيق أول مرة
    private static let ruqaaName: String? = {
        guard let url = Bundle.main.url(forResource: "ArefRuqaa-Bold", withExtension: "ttf", subdirectory: "Media"),
              let data = try? Data(contentsOf: url) as CFData, let prov = CGDataProvider(data: data), let font = CGFont(prov) else { return nil }
        CTFontManagerRegisterGraphicsFont(font, nil)
        return font.postScriptName as String?
    }()

    static func image(_ color: LonoColor, _ value: String, faceUp: Bool, width: CGFloat, scale: CGFloat) -> UIImage {
        let key = "\(color.rawValue)/\(value)/\(faceUp)/\(Int(width * scale))" as NSString
        if let i = cache.object(forKey: key) { return i }
        let w = width, h = width / ratio
        let fmt = UIGraphicsImageRendererFormat()
        fmt.scale = scale
        fmt.opaque = false
        let img = UIGraphicsImageRenderer(size: CGSize(width: w, height: h), format: fmt).image { ctx in
            draw(ctx.cgContext, w: w, h: h, color: color, value: value, faceUp: faceUp)
        }
        cache.setObject(img, forKey: key, cost: Int(w * h * scale * scale * 4))
        return img
    }

    // ───── الرسم ─────

    private static func ui(_ rgb: UInt32, _ a: CGFloat = 1) -> UIColor {
        UIColor(red: CGFloat((rgb >> 16) & 0xFF) / 255, green: CGFloat((rgb >> 8) & 0xFF) / 255, blue: CGFloat(rgb & 0xFF) / 255, alpha: a)
    }
    private static func mix(_ rgb: UInt32, white: Bool, _ a: CGFloat) -> UIColor {
        let t: CGFloat = white ? 1 : 0
        let r = CGFloat((rgb >> 16) & 0xFF) / 255, g = CGFloat((rgb >> 8) & 0xFF) / 255, b = CGFloat(rgb & 0xFF) / 255
        return UIColor(red: r + (t - r) * a, green: g + (t - g) * a, blue: b + (t - b) * a, alpha: 1)
    }
    private static func gradient(_ c: CGContext, _ colors: [UIColor], _ locs: [CGFloat], _ p0: CGPoint, _ p1: CGPoint) {
        let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors.map(\.cgColor) as CFArray, locations: locs)!
        c.drawLinearGradient(g, start: p0, end: p1, options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
    }
    private static func poly(_ c: CGContext, _ pts: [CGPoint], _ fill: UIColor) {
        c.beginPath(); c.addLines(between: pts); c.closePath(); c.setFillColor(fill.cgColor); c.fillPath()
    }
    /// نص في منتصف النقطة
    private static func text(_ s: String, _ x: CGFloat, _ y: CGFloat, size: CGFloat, color: UIColor, font: UIFont? = nil) {
        let f = font ?? UIFont.systemFont(ofSize: size, weight: .black)
        let a = NSAttributedString(string: s, attributes: [.font: f, .foregroundColor: color])
        let b = a.size()
        a.draw(at: CGPoint(x: x - b.width / 2, y: y - b.height / 2))
    }
    /// شكل اللون لعمى الألوان: الأحمر مثلث، الأصفر دائرة، الأخضر مربع، الأزرق معيّن
    private static func suitShape(_ c: CGContext, _ color: LonoColor, _ cx: CGFloat, _ cy: CGFloat, _ s: CGFloat, _ fill: UIColor) {
        switch color {
        case .red: poly(c, [CGPoint(x: cx, y: cy - s * 0.55), CGPoint(x: cx + s * 0.55, y: cy + s * 0.45), CGPoint(x: cx - s * 0.55, y: cy + s * 0.45)], fill)
        case .yellow: c.setFillColor(fill.cgColor); c.fillEllipse(in: CGRect(x: cx - s * 0.48, y: cy - s * 0.48, width: s * 0.96, height: s * 0.96))
        case .green: c.setFillColor(fill.cgColor); c.fill(CGRect(x: cx - s * 0.42, y: cy - s * 0.42, width: s * 0.84, height: s * 0.84))
        case .blue: poly(c, [CGPoint(x: cx, y: cy - s * 0.58), CGPoint(x: cx + s * 0.48, y: cy), CGPoint(x: cx, y: cy + s * 0.58), CGPoint(x: cx - s * 0.48, y: cy)], fill)
        case .wild: break
        }
    }
    /// المعيّن بالألوان الأربعة (أوراق تغيير اللون)
    private static func diamond4(_ c: CGContext, _ cx: CGFloat, _ cy: CGFloat, _ s: CGFloat) {
        for (col, dx, dy) in [(LonoColor.red, -1.0, -1.0), (.blue, 1, -1), (.green, 1, 1), (.yellow, -1, 1)] as [(LonoColor, CGFloat, CGFloat)] {
            poly(c, [CGPoint(x: cx, y: cy), CGPoint(x: cx + dx * s, y: cy), CGPoint(x: cx, y: cy + dy * s * 1.25)], ui(col.rgb))
        }
        c.beginPath(); c.addLines(between: [CGPoint(x: cx, y: cy - s * 1.25), CGPoint(x: cx + s, y: cy), CGPoint(x: cx, y: cy + s * 1.25), CGPoint(x: cx - s, y: cy)]); c.closePath()
        c.setStrokeColor(UIColor.white.cgColor); c.setLineWidth(s * 0.08); c.setLineJoin(.round); c.strokePath()
    }
    private static func arcArrow(_ c: CGContext, _ cx: CGFloat, _ cy: CGFloat, _ r: CGFloat, _ a0: CGFloat, _ a1: CGFloat, _ lw: CGFloat, _ col: UIColor) {
        c.beginPath(); c.addArc(center: CGPoint(x: cx, y: cy), radius: r, startAngle: a0, endAngle: a1, clockwise: false)
        c.setStrokeColor(col.cgColor); c.setLineWidth(lw); c.setLineCap(.round); c.strokePath()
        let ex = cx + r * cos(a1), ey = cy + r * sin(a1), t = a1 + .pi / 2, hs = lw * 1.6
        poly(c, [CGPoint(x: ex + cos(t) * hs * 1.2, y: ey + sin(t) * hs * 1.2), CGPoint(x: ex + cos(a1) * hs, y: ey + sin(a1) * hs), CGPoint(x: ex - cos(a1) * hs, y: ey - sin(a1) * hs)], col)
    }
    private static func skipIcon(_ c: CGContext, _ cx: CGFloat, _ cy: CGFloat, _ s: CGFloat, _ col: UIColor) {
        c.setStrokeColor(col.cgColor); c.setLineWidth(s * 0.13); c.setLineCap(.round)
        c.strokeEllipse(in: CGRect(x: cx - s * 0.36, y: cy - s * 0.36, width: s * 0.72, height: s * 0.72))
        c.beginPath(); c.move(to: CGPoint(x: cx - s * 0.25, y: cy + s * 0.25)); c.addLine(to: CGPoint(x: cx + s * 0.25, y: cy - s * 0.25)); c.strokePath()
    }
    private static func reverseIcon(_ c: CGContext, _ cx: CGFloat, _ cy: CGFloat, _ s: CGFloat, _ col: UIColor) {
        arcArrow(c, cx, cy, s * 0.33, .pi * 1.05, .pi * 1.75, s * 0.11, col)
        arcArrow(c, cx, cy, s * 0.33, .pi * 0.05, .pi * 0.75, s * 0.11, col)
    }
    private static func strokedText(_ s: String, _ x: CGFloat, _ y: CGFloat, size: CGFloat, fill: UIColor, stroke: UIColor, width: CGFloat) {
        let f = UIFont.systemFont(ofSize: size, weight: .black)
        let o = NSAttributedString(string: s, attributes: [.font: f, .foregroundColor: fill, .strokeColor: stroke, .strokeWidth: width / size * 100])
        let b = o.size()
        o.draw(at: CGPoint(x: x - b.width / 2, y: y - b.height / 2))
        text(s, x, y, size: size, color: fill)
    }

    private static func draw(_ c: CGContext, w: CGFloat, h: CGFloat, color: LonoColor, value: String, faceUp: Bool) {
        let r = w * 0.08
        let body = UIBezierPath(roundedRect: CGRect(x: 0, y: 0, width: w, height: h), cornerRadius: r)
        c.saveGState()
        c.addPath(body.cgPath); c.clip()
        let wild = value == "wild" || value == "wild4"
        let base = !faceUp ? navy : (wild ? LonoColor.wild.rgb : color.rgb)
        gradient(c, [mix(base, white: true, 0.04), ui(base), mix(base, white: false, 0.06)], [0, 0.5, 1], .zero, CGPoint(x: 0, y: h))
        // نقشة السدو: معيّنات صغيرة متناوبة
        let st = w * 0.1
        let dot = faceUp ? UIColor.white.withAlphaComponent(0.035) : ui(gold, 0.08)
        var y: CGFloat = 0, i = 0
        while y < h + st {
            var x: CGFloat = i % 2 == 1 ? st / 2 : 0
            while x < w + st {
                poly(c, [CGPoint(x: x, y: y - st * 0.22), CGPoint(x: x + st * 0.16, y: y), CGPoint(x: x, y: y + st * 0.22), CGPoint(x: x - st * 0.16, y: y)], dot)
                x += st
            }
            y += st * 0.7; i += 1
        }
        // الإطار الذهبي على حافة الورقة (بتدرج لمعة الذهب)، وخط رفيع داخله
        c.saveGState()
        c.addPath(body.cgPath); c.setLineWidth(w * 0.07); c.replacePathWithStrokedPath(); c.clip()
        gradient(c, [ui(0xF7D98A), ui(0xD9A43A), ui(0xF2CF7A)], [0, 0.5, 1], .zero, CGPoint(x: w, y: h))
        c.restoreGState()
        c.addPath(UIBezierPath(roundedRect: CGRect(x: w * 0.035, y: w * 0.035, width: w * 0.93, height: h - w * 0.07), cornerRadius: w * 0.05).cgPath)
        c.setStrokeColor(ui(0x78500A, 0.35).cgColor); c.setLineWidth(w * 0.006); c.strokePath()
        let white = UIColor.white
        if !faceUp {
            // الظهر: شريط سدو (مثلثات ذهبية وحمراء متناوبة) داخل الإطار، وفي الوسط شبكة معيّنات خفيفة
            let b0 = w * 0.06
            c.setFillColor(ui(navy).cgColor); c.fill(CGRect(x: b0, y: b0, width: w - 2 * b0, height: h - 2 * b0))
            let n = Int(((w - 2 * b0) / (w * 0.07)).rounded()), sx = (w - 2 * b0) / CGFloat(n)
            for k in 0..<n {
                let col = ui(k % 2 == 1 ? saduRed : gold), x0 = b0 + CGFloat(k) * sx
                poly(c, [CGPoint(x: x0, y: b0 + sx), CGPoint(x: x0 + sx / 2, y: b0), CGPoint(x: x0 + sx, y: b0 + sx)], col)
                poly(c, [CGPoint(x: x0, y: h - b0 - sx), CGPoint(x: x0 + sx / 2, y: h - b0), CGPoint(x: x0 + sx, y: h - b0 - sx)], col)
            }
            let m = Int(((h - 2 * b0 - 2 * sx) / sx).rounded()), sy = (h - 2 * b0 - 2 * sx) / CGFloat(m)
            for k in 0..<m {
                let col = ui(k % 2 == 1 ? saduRed : gold), y0 = b0 + sx + CGFloat(k) * sy
                poly(c, [CGPoint(x: b0, y: y0), CGPoint(x: b0 + sx, y: y0 + sy / 2), CGPoint(x: b0, y: y0 + sy)], col)
                poly(c, [CGPoint(x: w - b0, y: y0), CGPoint(x: w - b0 - sx, y: y0 + sy / 2), CGPoint(x: w - b0, y: y0 + sy)], col)
            }
            let inn = b0 + sx + w * 0.01
            let inner = CGRect(x: inn, y: inn, width: w - 2 * inn, height: h - 2 * inn)
            c.addPath(UIBezierPath(roundedRect: inner, cornerRadius: w * 0.02).cgPath)
            c.setStrokeColor(ui(gold).cgColor); c.setLineWidth(w * 0.008); c.strokePath()
            c.saveGState(); c.clip(to: inner)
            c.setStrokeColor(ui(gold, 0.14).cgColor); c.setLineWidth(w * 0.005)
            var x = -h
            while x < w + h {
                c.move(to: CGPoint(x: x, y: 0)); c.addLine(to: CGPoint(x: x + h * 0.8, y: h))
                c.move(to: CGPoint(x: x + h * 0.8, y: 0)); c.addLine(to: CGPoint(x: x, y: h))
                x += w * 0.16
            }
            c.strokePath(); c.restoreGState()
            let oval = CGRect(x: w / 2 - w * 0.36, y: h / 2 - w * 0.25, width: w * 0.72, height: w * 0.5)
            c.setFillColor(ui(navy).cgColor); c.fillEllipse(in: oval)
            c.setStrokeColor(ui(gold).cgColor); c.setLineWidth(w * 0.01); c.strokeEllipse(in: oval)
            for s in [-1.0, 1.0] as [CGFloat] {
                let yy = h / 2 + s * w * 0.34
                poly(c, [CGPoint(x: w / 2, y: yy - w * 0.04), CGPoint(x: w / 2 + w * 0.03, y: yy), CGPoint(x: w / 2, y: yy + w * 0.04), CGPoint(x: w / 2 - w * 0.03, y: yy)], ui(gold))
            }
            let font = ruqaaName.flatMap { UIFont(name: $0, size: w * 0.26) } ?? UIFont.systemFont(ofSize: w * 0.22, weight: .bold)
            text("مجلسك", w / 2, h / 2 + w * 0.02, size: w * 0.26, color: ui(gold), font: font)
        } else {
            let cx = w / 2, cy = h / 2, rr = w * 0.31
            // الحلقة البيضاء في الوسط
            c.setStrokeColor(white.cgColor); c.setLineWidth(w * 0.03)
            c.strokeEllipse(in: CGRect(x: cx - rr, y: cy - rr, width: rr * 2, height: rr * 2))
            // لون الرموز الصغيرة: نفس لون الورقة (الأصفر أغمق شوي عشان يبان على اللسان الكريمي)
            let dark = wild ? ui(LonoColor.wild.rgb) : (color == .yellow ? ui(0xC98A00) : ui(color.rgb))
            let digit = value.count == 1 && value.first!.isNumber
            if digit {
                text(value, cx + w * 0.008, cy + w * 0.03, size: w * 0.42, color: UIColor.black.withAlphaComponent(0.18))
                text(value, cx, cy + w * 0.02, size: w * 0.42, color: white)
                // خط تحت الستة والتسعة عشان ما يختلطون
                if value == "6" || value == "9" { c.setFillColor(white.cgColor); c.fill(CGRect(x: cx - w * 0.08, y: cy + w * 0.2, width: w * 0.16, height: w * 0.025)) }
            } else {
                let s = w * 0.5
                switch value {
                case "skip": skipIcon(c, cx, cy, s, white)
                case "reverse": reverseIcon(c, cx, cy, s, white)
                case "wild": diamond4(c, cx, cy, s * 0.33)
                case "draw2", "wild4":
                    let top = cy - s * 0.2
                    if value == "draw2" {
                        for (dx, a) in [(-0.08, -0.22), (0.08, 0.18)] as [(CGFloat, CGFloat)] {
                            c.saveGState(); c.translateBy(x: cx + dx * s, y: top); c.rotate(by: a)
                            c.setFillColor(white.cgColor)
                            c.addPath(UIBezierPath(roundedRect: CGRect(x: -s * 0.13, y: -s * 0.19, width: s * 0.26, height: s * 0.38), cornerRadius: s * 0.04).cgPath); c.fillPath()
                            c.addPath(UIBezierPath(roundedRect: CGRect(x: -s * 0.09, y: -s * 0.15, width: s * 0.18, height: s * 0.3), cornerRadius: s * 0.025).cgPath)
                            c.setStrokeColor(dark.cgColor); c.setLineWidth(s * 0.025); c.strokePath()
                            c.restoreGState()
                        }
                    } else { diamond4(c, cx, top, s * 0.17) }
                    strokedText(value == "draw2" ? "+2" : "+4", cx, cy + s * 0.25, size: s * 0.4, fill: white, stroke: dark, width: s * 0.07)
                default: break
                }
            }
            // الزوايا: لسان كريمي فيه الرقم وشكل اللون، واللي تحت مقلوب
            for rot in 0...1 {
                c.saveGState()
                if rot == 1 { c.translateBy(x: w, y: h); c.rotate(by: .pi) }
                let a = w * 0.035
                c.beginPath()
                c.move(to: CGPoint(x: a, y: a)); c.addLine(to: CGPoint(x: w * 0.31, y: a)); c.addLine(to: CGPoint(x: w * 0.31, y: w * 0.43 - w * 0.12))
                c.addQuadCurve(to: CGPoint(x: w * 0.31 - w * 0.12, y: w * 0.43), control: CGPoint(x: w * 0.31, y: w * 0.43))
                c.addLine(to: CGPoint(x: a, y: w * 0.43)); c.closePath()
                c.setFillColor(ui(cream).cgColor); c.fillPath()
                let tx = w * 0.17, ty = w * 0.17
                if digit { text(value, tx, ty, size: w * 0.24, color: dark) }
                else if value == "draw2" || value == "wild4" { text(value == "draw2" ? "+2" : "+4", tx, ty, size: w * 0.16, color: dark) }
                else if value == "wild" { diamond4(c, tx, ty, w * 0.08) }
                else if value == "skip" { skipIcon(c, tx, ty, w * 0.22, dark) }
                else if value == "reverse" { reverseIcon(c, tx, ty, w * 0.22, dark) }
                if !wild { suitShape(c, color, tx, w * 0.345, w * 0.085, dark) }
                c.restoreGState()
            }
        }
        // اللمعة: ضوء مايل من فوق يسار
        gradient(c, [white.withAlphaComponent(0.12), white.withAlphaComponent(0.03), white.withAlphaComponent(0)], [0, 0.35, 0.36], .zero, CGPoint(x: w, y: h * 0.7))
        c.restoreGState()
        c.addPath(UIBezierPath(roundedRect: CGRect(x: w * 0.003, y: w * 0.003, width: w * 0.994, height: h - w * 0.006), cornerRadius: r).cgPath)
        c.setStrokeColor(ui(0x6E4605, 0.8).cgColor); c.setLineWidth(w * 0.006); c.strokePath()
    }
}

/// ورقة لونو: مرسومة بالكود، والصورة تنحفظ لكل نوع ومقاس.
/// highlighted: محددة (تنرفع شوي بتوهج ذهبي). disabled: ما تنلعب (باهتة).
struct LonoCardView: View {
    let color: LonoColor
    let value: String
    var faceUp = true
    var highlighted = false
    var disabled = false
    var width: CGFloat = 64
    @Environment(\.displayScale) private var scale
    var body: some View {
        Image(uiImage: LonoCards.image(color, value, faceUp: faceUp, width: width, scale: scale))
            .resizable()
            .frame(width: width, height: width / LonoCards.ratio)
            .saturation(disabled ? 0.25 : 1)
            .opacity(disabled ? 0.5 : 1)
            .shadow(color: highlighted ? Palette.gold.opacity(0.9) : .black.opacity(0.45), radius: highlighted ? 10 : 4, y: highlighted ? 0 : 3)
            .offset(y: highlighted ? -width * 0.1 : 0)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(LonoCards.label(color, value, faceUp: faceUp))
            .accessibilityValue([highlighted ? "محددة" : nil, disabled ? "ما تنلعب" : nil].compactMap { $0 }.joined(separator: "، "))
    }
}

/// معاينة كل الأوراق (للمقارنة مع التصميم): الدك كامل مكشوف وظهر الورقة
struct LonoCardsPreview: View {
    let onClose: () -> Void
    private let cols = [GridItem(.adaptive(minimum: 64, maximum: 64), spacing: 8)]
    var body: some View {
        ZStack {
            Palette.green800.ignoresSafeArea()
            VStack(spacing: 0) {
                HStack(spacing: 8) {
                    TopBarBack(tabRoot: false, action: onClose)
                    Text(trSpoken("معاينة أوراق لونو")).font(.system(size: fs(21), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
                        .multilineTextAlignment(.center).frame(maxWidth: .infinity, alignment: .center)
                    Color.clear.frame(width: 44, height: 44).accessibilityHidden(true)
                }.padding(.horizontal, 16).padding(.vertical, 8)
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        ForEach([LonoColor.red, .yellow, .green, .blue], id: \.self) { c in
                            LazyVGrid(columns: cols, alignment: .leading, spacing: 8) {
                                ForEach(LonoCards.values, id: \.self) { v in LonoCardView(color: c, value: v) }
                            }
                        }
                        Text(trSpoken("تغيير اللون، والمحددة، واللي ما تنلعب، والظهر")).foregroundColor(Palette.goldSoft).font(.system(size: fs(14)))
                        LazyVGrid(columns: cols, alignment: .leading, spacing: 8) {
                            LonoCardView(color: .wild, value: "wild")
                            LonoCardView(color: .wild, value: "wild4")
                            LonoCardView(color: .blue, value: "7", highlighted: true).padding(.top, 8)
                            LonoCardView(color: .green, value: "3", disabled: true)
                            LonoCardView(color: .red, value: "0", faceUp: false)
                        }
                        Text(trSpoken("بمقاس كبير")).foregroundColor(Palette.goldSoft).font(.system(size: fs(14)))
                        HStack(spacing: 10) {
                            LonoCardView(color: .red, value: "7", width: 110)
                            LonoCardView(color: .wild, value: "wild4", width: 110)
                            LonoCardView(color: .red, value: "0", faceUp: false, width: 110)
                        }
                    }
                    .padding(12)
                    .environment(\.layoutDirection, .leftToRight)
                }
            }
        }
        .environment(\.layoutDirection, I18n.direction)
        .accessibilityAddTraits(.isModal)
    }
}
