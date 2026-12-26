import SwiftUI

/// لغة التطبيق: عربي (الأصل) أو إنجليزي أو فرنسي.
/// كل نص عربي (من التطبيق أو من الخادم) يتترجم وقت العرض أو القراءة من القاموس (i18n.json):
/// نص مطابق، أو قالب فيه أماكن ({0}) تتعبى بأجزاء تتترجم هي بعد، وإلا نقسمه على الفواصل ونترجم كل جزء.
/// تسميات الأوراق الشامية: النصوص (من التطبيق والخادم) بالتسميات الخليجية، ونبدلها وقت العرض والقراءة.
/// الأنواع: سبيت ← بستوني، هاص ← كبة، ديمن ← ديناري، شريا ← سنك. والأكة ← قص (قبل اسم النوع أو لحالها).
/// الشايب والبنت والولد والأرقام نفسها.
enum CardNames {
    private static let suits = ["سبيت": "بستوني", "هاص": "كبة", "ديمن": "ديناري", "شريا": "سنك"]
    private static let suitRe = try! NSRegularExpression(pattern: "(?<![\\p{L}])(ال|لل|بال|وال|لـ|بـ)?(سبيت|هاص|ديمن|شريا)(?![\\p{L}])")
    private static let aceRe = try! NSRegularExpression(pattern: "(?<![\\p{L}])أكة (سبيت|هاص|ديمن|شريا)(?![\\p{L}])")
    private static var cache: [String: String] = [:]
    private static let lock = NSLock()

    private static func sub(_ re: NSRegularExpression, _ s: String, _ f: ([String]) -> String) -> String {
        let ns = s as NSString
        var out = ""
        var last = 0
        for m in re.matches(in: s, range: NSRange(location: 0, length: ns.length)) {
            out += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            let groups = (0..<m.numberOfRanges).map { m.range(at: $0).location == NSNotFound ? "" : ns.substring(with: m.range(at: $0)) }
            out += f(groups)
            last = m.range.location + m.range.length
        }
        return out + ns.substring(from: last)
    }

    static func levant(_ s: String) -> String {
        guard !s.isEmpty, suits.keys.contains(where: { s.contains($0) }) || s == "أكة" else { return s }
        lock.lock(); if let c = cache[s] { lock.unlock(); return c }; lock.unlock()
        // ورقة لحالها (خانة صف التركس)
        var r = s == "أكة" ? "قص" : s
        r = sub(aceRe, r) { g in "قص \(g[1])" }
        r = sub(suitRe, r) { g in g[1] + (suits[g[2]] ?? g[2]) }
        lock.lock(); if cache.count > 3000 { cache.removeAll() }; cache[s] = r; lock.unlock()
        return r
    }
}

final class I18n: ObservableObject {
    static let shared = I18n()
    static let langs: [(code: String, name: String)] = [("ar", "العربية"), ("en", "English"), ("fr", "Français")]
    @Published private(set) var lang: String = UserDefaults.standard.string(forKey: "lang") ?? "ar"
    /// تسميات الأوراق (تبقى لين يغيرها صاحب الجوال): gulf (أكة، هاص، شريا…) أو levant (قص، كبة، سنك…)
    @Published private(set) var cardNames: String = UserDefaults.standard.string(forKey: "cardNames") ?? "gulf"
    func setCardNames(_ v: String) { cardNames = v; UserDefaults.standard.set(v, forKey: "cardNames") }

    private struct Tpl { let re: NSRegularExpression; let out: [String]; let weight: Int }
    private var exact: [String: [String]] = [:]
    private var templates: [Tpl] = []
    private var cache: [String: String] = [:]
    private let lock = NSLock()
    private static let arabic = try! NSRegularExpression(pattern: "[\\u0600-\\u06FF]")

    private init() {
        guard let url = Bundle.main.url(forResource: "i18n", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: [String: String]] else { return }
        for (k, o) in json {
            let out = [o["en"] ?? k, o["fr"] ?? k]
            if !k.contains("{0}") { exact[k] = out; continue }
            // القالب: الأجزاء الثابتة لازم فيها حرف عربي (وإلا يطابق أي شي)
            let literal = k.replacingOccurrences(of: "\\{\\d\\}", with: "", options: .regularExpression)
            guard literal.range(of: "[\u{0621}-\u{064A}]", options: .regularExpression) != nil else { continue }
            // حرف واحد بعد الرقم («5د» و«9 م»): لازم قبله رقم، وإلا يطابق أي اسم فيه الحرف («محمد» كان يصير «محمm»)
            let unit = k.range(of: "^\\{0\\} ?[ء-نهىي]( .*|\\{1\\})?$", options: .regularExpression) != nil
            var pattern = "^"
            var rest = Substring(k)
            var first = true
            while let r = rest.range(of: "\\{\\d\\}", options: .regularExpression) {
                let lit = String(rest[..<r.lowerBound])
                // مكانين ورا بعض بمسافة ({0} {1}): الثاني كلمة وحدة (رقم أو نقاط)
                pattern += NSRegularExpression.escapedPattern(for: lit) + (!first && lit == " " ? "(\\S+)" : first && unit ? "(.*[0-9٠-٩])" : "(.*?)")
                first = false
                rest = rest[r.upperBound...]
            }
            pattern += NSRegularExpression.escapedPattern(for: String(rest)) + "$"
            if let re = try? NSRegularExpression(pattern: pattern, options: [.dotMatchesLineSeparators]) {
                templates.append(Tpl(re: re, out: out, weight: literal.count))
            }
        }
        templates.sort { $0.weight > $1.weight }
    }

    static func hasArabic(_ s: String) -> Bool { arabic.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) != nil }

    var rtl: Bool { lang == "ar" }
    /// التواريخ والأوقات بلغة التطبيق (الشهور والأرقام)
    static var dateLocale: Locale { Locale(identifier: shared.lang) }
    static var direction: LayoutDirection { shared.rtl ? .rightToLeft : .leftToRight }

    func set(_ l: String) {
        lock.lock(); cache.removeAll(); lock.unlock()
        UserDefaults.standard.set(l, forKey: "lang")
        lang = l
        sync()
    }

    /// نبلغ الخادم بلغتك (الإشعارات توصلك بها) — لو مسجّل دخول
    func sync() {
        let l = lang
        Task { _ = try? await Api.post("/profile/lang", ["lang": l]) }
    }

    func tr(_ s: String) -> String {
        let l = lang
        if l == "ar" { return cardNames == "levant" ? CardNames.levant(s) : s }
        if s.isEmpty || !I18n.hasArabic(s) { return s }
        lock.lock(); if let c = cache[s] { lock.unlock(); return c }; lock.unlock()
        let r = I18n.latinDigits(translate(s, l == "fr" ? 1 : 0, 0))
        lock.lock(); if cache.count > 4000 { cache.removeAll() }; cache[s] = r; lock.unlock()
        return r
    }

    private static let separators: [(String, String, String)] = [("\n", "\n", "\n"), (". ", ". ", ". "), (" — ", " — ", " — "), ("، ", ", ", ", "), ("،", ",", ","), (": ", ": ", " : "), (" · ", " · ", " · "), (" و", " and ", " et ")]

    private func translate(_ s: String, _ i: Int, _ depth: Int) -> String {
        if s.isEmpty || depth > 8 || !I18n.hasArabic(s) { return s }
        if let e = exact[s] { return e[i] }
        let t = s.trimmingCharacters(in: .whitespaces)
        if t.count != s.count, !t.isEmpty, let r = s.range(of: t) {
            return String(s[..<r.lowerBound]) + translate(t, i, depth + 1) + String(s[r.upperBound...])
        }
        let ns = s as NSString
        var best: String? = nil
        for tp in templates {
            guard let m = tp.re.firstMatch(in: s, range: NSRange(location: 0, length: ns.length)) else { continue }
            var out = tp.out[i]
            for n in 1..<m.numberOfRanges {
                let g = ns.substring(with: m.range(at: n))
                out = out.replacingOccurrences(of: "{\(n - 1)}", with: translate(g, i, depth + 1))
            }
            best = out
            break
        }
        if let b = best, I18n.leftover(b) == 0 { return b }
        // نقسم على الفواصل ونترجم كل جزء (لو القالب بلع نص طويل فيه أكثر من جملة، نختار الأنظف)
        for (sep, en, fr) in I18n.separators where s.contains(sep) {
            let rep = i == 1 ? fr : en
            let alt = s.components(separatedBy: sep).map { translate($0, i, depth + 1) }.joined(separator: rep)
            if let b = best, I18n.leftover(alt) >= I18n.leftover(b) { return b }
            return alt
        }
        return best ?? s
    }

    /// الأرقام ٠-٩ في النصوص تصير 0-9 في غير العربي
    private static func latinDigits(_ s: String) -> String {
        guard s.unicodeScalars.contains(where: { (0x0660...0x0669).contains($0.value) }) else { return s }
        var out = String.UnicodeScalarView()
        for u in s.unicodeScalars { out.append((0x0660...0x0669).contains(u.value) ? Unicode.Scalar(UInt8(u.value - 0x0660 + 48)) : u) }
        return String(out)
    }

    /// كم حرف عربي باقي بعد الترجمة
    static func leftover(_ s: String) -> Int { s.unicodeScalars.filter { $0.value >= 0x0621 && $0.value <= 0x064A }.count }
}

/// ترجمة نص للغة التطبيق
func tr(_ s: String) -> String { I18n.shared.tr(s) }
func tr(_ s: Substring) -> String { I18n.shared.tr(String(s)) }
func tr(_ s: String?) -> String? { s.map { I18n.shared.tr($0) } }

/// القراءة ثنائية اللغة: نقسم النص لأجزاء حسب الحروف (عربي / لاتيني)، وكل جزء ياخذ لغته،
/// فـ VoiceOver يقرأ العربي بالناطق العربي والإنجليزي بالإنجليزي. المسافات والأرقام والرموز تمشي مع اللي قبلها.
func langRuns(_ s: String) -> [(Range<String.Index>, String)] {
    // رموز اللغة العامة (ar / en / fr): صوت العربي في الآيفون لغته ar-001 مو ar-SA، فـ «ar-SA» ما يلقى له صوت
    // ويرجع VoiceOver لصوت لغة الجهاز (فينقرأ الكلام العربي بالإنجليزي). الرمز العام يطابق أي صوت عربي
    let latin = I18n.shared.lang == "fr" ? "fr" : "en"
    func cls(_ u: Unicode.Scalar) -> String? {
        let v = u.value
        if (0x0600...0x06FF).contains(v) || (0x0750...0x077F).contains(v) || (0xFB50...0xFDFF).contains(v) || (0xFE70...0xFEFF).contains(v) { return "ar" }
        if (0x41...0x5A).contains(v) || (0x61...0x7A).contains(v) || ((0xC0...0x24F).contains(v) && CharacterSet.letters.contains(u)) { return latin }
        return nil
    }
    var out: [(Range<String.Index>, String)] = []
    var start = s.startIndex
    var cur: String? = nil
    // نهاية آخر حرف من لغة القطعة الحالية: بعد اسم إنجليزي، الفاصلة والأرقام تروح مع العربي اللي بعده
    // («Mohanad: 10 هاص» ينقرأ «Mohanad» بالإنجليزي، ثم «10 هاص» بالعربي: الرقم مع اسم الورقة)
    var lastEnd = s.startIndex
    var prevLetter: String? = nil
    var i = s.startIndex
    while i < s.endIndex {
        let u = s[i].unicodeScalars.first
        var k = u.flatMap(cls)
        // رقم ملتصق باسم إنجليزي (مثل ibrahim997) يبقى جزء من الاسم
        if k == nil, s[i].isNumber, prevLetter == latin { k = latin }
        if let k {
            if cur == nil { cur = k } else if k != cur {
                // من إنجليزي لعربي: الأرقام بينهم مع العربي (مع اسم الورقة). ومن عربي لإنجليزي: تبقى مع العربي
                let cut = cur == "ar" ? i : lastEnd
                out.append((start..<cut, cur!)); start = cut; cur = k
            }
            lastEnd = s.index(after: i)
        }
        if !s[i].isNumber { prevLetter = k }
        i = s.index(after: i)
    }
    // آخر النص رقم بعد اسم إنجليزي (مثل النتيجة: «فريق سعود وMohanad 34»): الرقم ينقرأ عربي مو إنجليزي
    if cur == latin, I18n.shared.rtl, lastEnd < s.endIndex, s[lastEnd...].contains(where: { $0.isNumber }) {
        out.append((start..<lastEnd, latin))
        out.append((lastEnd..<s.endIndex, "ar"))
    } else {
        out.append((start..<s.endIndex, cur ?? (I18n.shared.rtl ? "ar" : latin)))
    }
    return out
}

/// نص مترجم ومعلّم بلغاته (للعرض ولـ VoiceOver)
func trSpoken(_ s0: String) -> AttributedString {
    let s = tr(s0)
    guard !s.isEmpty, !I18n.shared.rtl else { return AttributedString(s) }
    return (try? AttributedString(spokenAttributed(s), including: \.uiKit)) ?? AttributedString(s)
}
func trSpoken(_ s: Substring) -> AttributedString { trSpoken(String(s)) }

/// نص للقراءة: كل قطعة بلغتها
/// العربي: بدون تعليم لغة، VoiceOver يقرأ كل شي بصوته العربي (مثل قبل ثنائي اللغة).
/// الإنجليزي والفرنسي: الكلام بلغة التطبيق (عشان ما ينقرأ بصوت عربي لو لغة القارئ في الجوال عربي)،
/// والأسماء والكلمات العربية داخله تنقرأ بالصوت العربي (الصوت الإنجليزي يتخطاها)
func spokenAttributed(_ s: String, _ base: [NSAttributedString.Key: Any] = [:]) -> NSAttributedString {
    guard !I18n.shared.rtl, !s.isEmpty else { return NSAttributedString(string: s, attributes: base) }
    let m = NSMutableAttributedString()
    for (r, l) in langRuns(s) where !r.isEmpty {
        var attrs = base
        attrs[.accessibilitySpeechLanguage] = l
        m.append(NSAttributedString(string: String(s[r]), attributes: attrs))
    }
    return m
}

/// وصف قارئ الشاشة مترجم ومعلّم بلغاته
func spokenText(_ s0: String) -> Text {
    let s = tr(s0)
    return Text((try? AttributedString(spokenAttributed(s), including: \.uiKit)) ?? AttributedString(s))
}


/// حجم الخط يكبر ويصغر مع إعداد حجم الخط في الجوال (Dynamic Type)، بحد أعلى ١٫٦ ضعف حتى ما تخرب الشاشات
func fs(_ size: CGFloat) -> CGFloat { size * fontFactor(max: 1.6) }
/// الطاولة وبطاقات الألعاب: مساحتها محدودة، فالتكبير لين ١٫٢٥ ضعف بس
func fsT(_ size: CGFloat) -> CGFloat { size * fontFactor(max: 1.25) }
private func fontFactor(max hi: CGFloat) -> CGFloat {
    let f = UIFontMetrics(forTextStyle: .body).scaledValue(for: 100) / 100
    return min(max(f, 0.85), hi)
}

/// الجذر: اتجاه الشاشة من لغة التطبيق، ويعاد بناؤه كله لما تتغير اللغة
struct LangRoot<Content: View>: View {
    @ObservedObject private var i18n = I18n.shared
    /// تغيّر حجم الخط من إعدادات الجوال: الشاشات تنرسم من جديد بالحجم الجديد
    @Environment(\.dynamicTypeSize) private var typeSize
    let content: () -> Content
    var body: some View {
        let _ = typeSize
        content()
            // اللغة بس تعيد بناء التطبيق كله. تسميات الأوراق لا: كانت تعيد بناءه وأنت على الطاولة
            // فينقطع الاتصال وتطلع من المحادثة الصوتية. التسميات الجديدة تطلع مع أول تحديث للشاشة والإعلانات
            .id(i18n.lang)
            .environment(\.layoutDirection, i18n.rtl ? .rightToLeft : .leftToRight)
            .environment(\.locale, Locale(identifier: i18n.lang))
    }
}

/// زر تغيير اللغة (🌐): قبل تسجيل الدخول فوق، وفي الإعدادات
struct LanguageButton: View {
    @ObservedObject private var i18n = I18n.shared
    var body: some View {
        let cur = I18n.langs.first { $0.code == i18n.lang }?.name ?? "العربية"
        Menu {
            ForEach(I18n.langs, id: \.code) { l in
                Button(l.code == i18n.lang ? "✓ \(l.name)" : l.name) { i18n.set(l.code) }
            }
        } label: {
            Text(verbatim: "🌐 \(cur) ▾")
                .font(.system(size: 16, weight: .bold)).foregroundColor(Palette.text)
                .padding(.horizontal, 14).padding(.vertical, 8)
                .background(Palette.green800).clipShape(Capsule())
                .overlay(Capsule().stroke(Palette.gold, lineWidth: 1))
        }
        .accessibilityLabel(Text(verbatim: "Language, اللغة: \(cur)"))
    }
}
