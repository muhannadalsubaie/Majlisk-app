import SwiftUI

/// شكل المشترك: إطار الصورة (f) ولون الاسم (c من ١ إلى ٧)
struct ProLookData: Equatable { var f: String? = nil; var c = 0 }

/// أشكال اللاعبين (المشتركين بس يرجع لهم شكل من الخادم): تنطلب مع بعض كل شوي وتنحفظ،
/// فالصورة والاسم يطلعون بإطارهم ولونهم في الطاولة والأصدقاء والمتصدرين والملف
final class ProLooks: ObservableObject {
    static let shared = ProLooks()
    @Published var map: [String: ProLookData] = [:]
    private var asked = Set<String>()
    private var pending: [String] = []
    private var queued = false

    static let frames = ["bronze", "silver", "gold", "crown"]
    static let frameNames = ["bronze": "برونزي", "silver": "فضي", "gold": "ذهبي", "crown": "التاج"]
    /// ألوان الاسم على خلفية غامقة، وتحتها نفس اللون بدرجة غامقة (للشريط الأبيض والمظهر الفاتح)
    static let colors: [Color] = [0xF5D77A, 0x7FE0A0, 0x7CC4FF, 0xFF8A8A, 0xC9A0FF, 0xFFB36B, 0xFF9FD6].map(hex)
    static let dark: [Color] = [0x8A6516, 0x0A6B3A, 0x0E5A8A, 0xA32020, 0x5B2A99, 0xA8520A, 0xA3236E].map(hex)
    static let colorNames = ["ذهبي", "أخضر", "أزرق", "أحمر", "بنفسجي", "برتقالي", "وردي"]
    static func hex(_ v: Int) -> Color { Color(red: Double((v >> 16) & 255) / 255, green: Double((v >> 8) & 255) / 255, blue: Double(v & 255) / 255) }

    func want(_ uid: String?) {
        guard let uid, !uid.isEmpty, !uid.hasPrefix("bot-"), !asked.contains(uid) else { return }
        asked.insert(uid); pending.append(uid)
        guard !queued else { return }
        queued = true
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 150_000_000)
            queued = false
            let batch = Array(pending.prefix(40)); pending.removeFirst(batch.count)
            if let r = try? await Api.post("/profile/looks", ["uids": batch]), let o = r["looks"] as? JSON {
                for u in batch { if let l = o[u] as? JSON { map[u] = ProLookData(f: (l["f"] as? String).flatMap { $0.isEmpty ? nil : $0 }, c: (l["c"] as? NSNumber)?.intValue ?? 0) } }
            } else { batch.forEach { asked.remove($0) } }
            if !pending.isEmpty { let more = pending; pending = []; more.forEach { asked.remove($0); want($0) } }
        }
    }

    func of(_ uid: String?) -> ProLookData? {
        // الطلب بعد ما يخلص رسم الشاشة (ما نغيّر حالة منشورة وسط الرسم)
        if let uid, !asked.contains(uid) { DispatchQueue.main.async { self.want(uid) } }
        return uid.flatMap { map[$0] }
    }

    /// المظهر الحالي فاتح (الكتابة غامقة)
    static var lightUi: Bool {
        var w: CGFloat = 0; UIColor(Palette.text).getWhite(&w, alpha: nil); return w < 0.5
    }

    /// لون الاسم: onLight = الاسم على خلفية فاتحة (الشريط الأبيض أو المظهر الفاتح)
    func nameColor(_ uid: String?, onLight: Bool? = nil) -> Color? {
        guard let c = of(uid)?.c, (1...7).contains(c) else { return nil }
        return (onLight ?? Self.lightUi) ? Self.dark[c - 1] : Self.colors[c - 1]
    }
}

/// الإطار حول الصورة (برا حدودها شوي، فما يغيّر مقاسها ولا يحرك شي)
struct ProFrame: View {
    let f: String?
    let size: CGFloat
    var body: some View {
        let colors: (Color, Color)? = {
            switch f {
            case "bronze": return (ProLooks.hex(0xC98B4E), ProLooks.hex(0x6B3F1B))
            case "silver": return (ProLooks.hex(0xD5D8DC), ProLooks.hex(0x7B8187))
            case "gold", "crown": return (ProLooks.hex(0xE9C25A), ProLooks.hex(0x8A6516))
            default: return nil
            }
        }()
        if let (inner, outer) = colors {
            let w = max(2, size / 2 * 0.14)
            ZStack {
                if f == "gold" || f == "crown" { Circle().fill(ProLooks.hex(0xFFE08A).opacity(0.35)).frame(width: size + w * 4.4, height: size + w * 4.4) }
                Circle().fill(outer).frame(width: size + w * 3, height: size + w * 3)
                Circle().stroke(inner, lineWidth: w).frame(width: size + w, height: size + w)
            }
            .frame(width: size, height: size)
            .allowsHitTesting(false)
        }
    }
}

/// صفحة حسابي: «شكلي» للمشترك (الإطار من الميداليات، ولون الاسم)
struct ProLookSection: View {
    let uid: String
    let username: String
    @ObservedObject private var session = Session.shared
    @State private var frames: [String]?
    @State private var look = ProLookData()
    @State private var busy = false

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(trSpoken("شكلي (للمشتركين)")).font(.system(size: fs(16), weight: .bold)).foregroundColor(Palette.goldSoft).accessibilityAddTraits(.isHeader)
            if session.profile?.isPro != true {
                Text(trSpoken("إطار الصورة ولون الاسم للمشتركين في مجلسك برو.")).font(.system(size: fs(13))).foregroundColor(Palette.textDim)
            } else {
                Text(trSpoken("إطار الصورة")).font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.text)
                HStack {
                    ForEach([String?](arrayLiteral: nil) + ProLooks.frames.map { Optional($0) }, id: \.self) { f in frameOption(f) }
                }
                .padding(.top, 14)
                Text(trSpoken("الإطار تفتحه الميداليات: برونزية، فضية، ذهبية. والتاج لبطل بطولة.")).font(.system(size: fs(12))).foregroundColor(Palette.textDim)
                Text(trSpoken("لون الاسم")).font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.text)
                HStack {
                    ForEach(0...7, id: \.self) { c in colorOption(c) }
                }
                Text(trSpoken("يطلع في الطاولة، والأصدقاء، والمتصدرين، وملفك.")).font(.system(size: fs(12))).foregroundColor(Palette.textDim)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .task(id: uid) {
            guard let r = try? await Api.post("/profile/view", ["uid": uid]) else { return }
            frames = (r["frames"] as? [Any])?.compactMap { $0 as? String } ?? []
            if let l = r["look"] as? JSON { look = ProLookData(f: (l["f"] as? String).flatMap { $0.isEmpty ? nil : $0 }, c: (l["c"] as? NSNumber)?.intValue ?? 0) }
        }
    }

    private func frameOption(_ f: String?) -> some View {
        let open = f == nil || frames?.contains(f!) == true
        let name = f.flatMap { ProLooks.frameNames[$0] } ?? "بدون"
        let sel = look.f == f
        return Button { save(ProLookData(f: f, c: look.c)) } label: {
            VStack(spacing: 6) {
                Avatar(uid: uid, name: username, size: 48, frame: f ?? "")
                Text(trSpoken(open ? name : "\(name) 🔒")).font(.system(size: fs(11))).foregroundColor(Palette.text)
            }
            .padding(4)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(sel ? Palette.goldSoft : .clear, lineWidth: 2))
            .opacity(open ? 1 : 0.35)
            .frame(maxWidth: .infinity)
        }
        .buttonStyle(.plain).disabled(!open || busy)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(open ? "إطار \(name)" : "إطار \(name)، مقفل"))
        .accessibilityAddTraits(sel ? [.isButton, .isSelected] : .isButton)
    }

    private func colorOption(_ c: Int) -> some View {
        let sel = look.c == c
        let name = c == 0 ? "أبيض" : ProLooks.colorNames[c - 1]
        return Button { save(ProLookData(f: look.f, c: c)) } label: {
            Circle().fill(c == 0 ? Color.white : ProLooks.colors[c - 1])
                .overlay(Circle().stroke(Color.black.opacity(0.4), lineWidth: 1))
                .padding(sel ? 4 : 0)
                .overlay(Circle().stroke(sel ? Palette.goldSoft : .clear, lineWidth: 2))
                .frame(width: 34, height: 34)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.plain).disabled(busy)
        .accessibilityLabel(spokenText("لون الاسم \(name)"))
        .accessibilityAddTraits(sel ? [.isButton, .isSelected] : .isButton)
    }

    private func save(_ n: ProLookData) {
        guard !busy else { return }
        busy = true
        Task { @MainActor in
            defer { busy = false }
            var b: JSON = [:]
            if let f = n.f { b["f"] = f }
            if (1...7).contains(n.c) { b["c"] = n.c }
            do {
                _ = try await Api.post("/profile/look", b)
                look = n
                ProLooks.shared.map[uid] = n.f == nil && n.c == 0 ? nil : n
                Announcer.announce("انحفظ")
            } catch { Announcer.announce("تعذّر الحفظ، حاول مرة ثانية") }
        }
    }
}
