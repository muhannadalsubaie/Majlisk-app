import SwiftUI
import UIKit

/// كم تبقى بطاقة نتيجة التسجيلة
private let QAID_CARD_SHOW: Double = 1.5
private let QAID_GOLD = Color(red: 1, green: 0.85, blue: 0.41)
private let TRICK_NAMES = ["الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة"]
private let FREE_KINDS = [("noTrump", "ما دق بالحكم"), ("noRaise", "ما طلع بالحكم"), ("revoke", "قاطع")]
private let BAD_PROJECT = ("badProject", "مشروع غلط")

/// القيد الحر فوق الطاولة: شاشة المسجّل، و«فلان يسجّل» للباقين، وبطاقة النتيجة للكل
struct FreeQaidLayer: View {
    let v: TableView
    let g: GameView
    let demo: Bool
    let act: (JSON) -> Void
    @State private var showing = false
    private var key: String { g.qaidShown.map { "\($0.by)|\($0.target)|\($0.kind)|\($0.card?.image ?? "")" } ?? "" }

    var body: some View {
        ZStack {
            if let p = g.qaidPick {
                if let hands = p.hands, p.seat == v.mySeat { FreeQaidPicker(v: v, g: g, pick: p, hands: hands, act: act) }
                else if p.seat == v.mySeat { QaidKindPicker(v: v, pick: p, act: act) }
                else { waiting(p) }
            } else if let r = g.qaidShown, showing || demo { result(r).transition(.scale(scale: 0.85).combined(with: .opacity)) }
        }
        .animation(.easeOut(duration: 0.18), value: showing)
        .onChange(of: key) { k in
            guard !k.isEmpty else { showing = false; return }
            showing = true
            DispatchQueue.main.asyncAfter(deadline: .now() + QAID_CARD_SHOW) { if key == k { showing = false } }
        }
    }

    private func name(_ s: Int) -> String { v.seat(s)?.username ?? "لاعب" }

    private func panel<C: View>(@ViewBuilder _ c: () -> C) -> some View {
        VStack(spacing: 12, content: c)
            .padding(.vertical, 22).padding(.horizontal, 18)
            .frame(maxWidth: 330)
            .background(RoundedRectangle(cornerRadius: 24).fill(Color(red: 0.06, green: 0.086, blue: 0.114).opacity(0.96)))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(Palette.gold, lineWidth: 1))
            .shadow(color: .black.opacity(0.8), radius: 20, y: 12)
            .padding(.horizontal, 28)
    }

    /// الباقين: اللعب متوقف، ويقدرون يستخدمون الدردشة والقائمة
    private func waiting(_ p: QaidPick) -> some View {
        panel {
            QaidClock(deadline: p.deadline, total: p.total)
            Text(trSpoken("\(name(p.seat)) يسجّل على \(name(p.target))")).font(.system(size: 20, weight: .heavy)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
            Text(trSpoken("اللعب متوقف لين يختار")).font(.system(size: 15)).foregroundColor(Palette.text)
        }
        .allowsHitTesting(false)
        .accessibilityElement(children: .combine)
    }

    /// النتيجة: السيرفر ينطقها لقارئ الشاشة، فالبطاقة للعرض بس
    private func result(_ r: QaidShown) -> some View {
        panel {
            Text(trSpoken(r.correct ? "تسجيلة صحيحة" : "تسجيلة غلط")).font(.system(size: 23, weight: .heavy))
                .foregroundColor(r.correct ? Color(red: 0.5, green: 0.88, blue: 0.63) : Color(red: 1, green: 0.48, blue: 0.44))
            Text(trSpoken("\(name(r.by)) سجّل على \(name(r.target)): \(r.kind)")).font(.system(size: 16)).foregroundColor(Palette.text).multilineTextAlignment(.center)
            if let c = r.card { QaidCardFace(card: c, w: 96, selected: true) }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// القيد العادي: اللعب واقف عند الكل، والمسجّل يختار نوع الغلط قبل ما يخلص وقته
private struct QaidKindPicker: View {
    let v: TableView
    let pick: QaidPick
    let act: (JSON) -> Void
    @State private var sent = false
    var body: some View {
        ZStack {
            // الطاولة وراها ما تنضغط
            Color.black.opacity(0.45).ignoresSafeArea().accessibilityHidden(true)
            VStack(spacing: 10) {
                QaidClock(deadline: pick.deadline, total: pick.total)
                Text(trSpoken("تسجيلة على \(v.seat(pick.target)?.username ?? "لاعب")")).font(.system(size: 20, weight: .heavy)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center).accessibilityAddTraits(.isHeader)
                Text(trSpoken("اختر نوع الغلط")).font(.system(size: 14)).foregroundColor(Palette.text)
                ForEach(QAID_OPTIONS.filter { $0.0 != "badSawa" || v.sawaOn }, id: \.0) { kind, name in
                    MButton(name, .primary, enabled: !sent) {
                        sent = true
                        act(["type": "qaid", "target": pick.target, "kind": kind])
                        // ما وصلت (انقطع الاتصال): يقدر يضغط مرة ثانية
                        DispatchQueue.main.asyncAfter(deadline: .now() + 3) { sent = false }
                    }
                }
            }
            .padding(.vertical, 18).padding(.horizontal, 18)
            .frame(maxWidth: 330)
            .background(RoundedRectangle(cornerRadius: 24).fill(Color(red: 0.06, green: 0.086, blue: 0.114)))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(Palette.gold, lineWidth: 1))
            .padding(.horizontal, 28)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .onAppear { DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { UIAccessibility.post(notification: .screenChanged, argument: nil) } }
    }
}

/// العدّاد: ثواني المسجّل
private struct QaidClock: View {
    let deadline: Date
    let total: Double
    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.25)) { ctx in
            let left = min(total, max(0, deadline.timeIntervalSince(ctx.date)))
            ZStack {
                Circle().stroke(Color.white.opacity(0.15), lineWidth: 4.5)
                Circle().trim(from: 0, to: left / total).stroke(Palette.gold, style: StrokeStyle(lineWidth: 4.5, lineCap: .round)).rotationEffect(.degrees(-90))
                Text("\(Int(left.rounded(.up)))").font(.system(size: 19, weight: .heavy)).foregroundColor(Palette.goldSoft).monospacedDigit()
            }
            .frame(width: 46, height: 46)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText("باقي \(Int(left.rounded(.up))) ثانية"))
        }
    }
}

private struct QaidCardFace: View {
    let card: Card
    let w: CGFloat
    var selected = false
    var body: some View {
        let r = max(3, w * 0.09)
        CardFace(card: card).frame(width: w, height: w * 1.45)
            .background(Color.white, ignoresSafeAreaEdges: [])
            .clipShape(RoundedRectangle(cornerRadius: r))
            .overlay(RoundedRectangle(cornerRadius: r).stroke(selected ? QAID_GOLD : Look.edge, lineWidth: selected ? 3 : 0.5))
            .shadow(color: selected ? QAID_GOLD.opacity(0.8) : .black.opacity(0.4), radius: selected ? 7 : 2, y: selected ? 0 : 1)
            .environment(\.layoutDirection, .leftToRight)
    }
}

/// شاشة المسجّل: النوع فوق، وكل الأكلات، والأوراق الباقية مع كل لاعب، وزر التسجيل
private struct FreeQaidPicker: View {
    let v: TableView
    let g: GameView
    let pick: QaidPick
    let hands: [[Card]]
    let act: (JSON) -> Void
    @State private var kind: String?
    @State private var card: Card?
    @State private var sent = false

    /// «مشروع غلط» يطلع مع خيار «تحديد المشروع يدوي» بس
    private var kinds: [(String, String)] { v.pickProject ? FREE_KINDS + [BAD_PROJECT] : FREE_KINDS }
    /// ما تحتاج ورقة: «تربيع بحكم مقفل» لو الحكم مقفل، و«سوا غلط» وقت كشف أوراق سوا. صف ثاني تحت الأنواع
    private var special: [(String, String)] {
        (g.doubling.locked ? [("lockedLead", "تربيع بحكم مقفل")] : []) + (g.sawaHands != nil && v.sawaOn ? [("badSawa", "سوا غلط")] : [])
    }
    private var noCard: Bool { special.contains { $0.0 == kind } }
    /// وش يسوي الحين. ومع «مشروع غلط»: الأوراق اللي فرشها، عشان يعرف الناقصة
    private var hint: String {
        if noCard { return "ما يحتاج ورقة: اضغط «سجّل»" }
        guard kind == BAD_PROJECT.0 else { return "اختر نوع الغلط، ثم الورقة اللي تثبته" }
        let shown = g.declared.filter { $0.seat == pick.target && !$0.faces.isEmpty }
        if shown.isEmpty { return "ما فرش مشروع" }
        return shown.map { "فرش \($0.kinds.joined(separator: " و")): \($0.faces.map(\.label).joined(separator: "، "))" }.joined(separator: ". ")
    }
    private var tricks: [[PlayedCard]] { pick.tricks ?? [] }
    private func name(_ s: Int) -> String { v.seat(s)?.username ?? "لاعب" }
    /// اللي تسجّل عليه أول، ثم الباقين، وأنت آخر واحد
    private var order: [Int] {
        [pick.target] + (0..<hands.count).filter { $0 != pick.target && $0 != pick.seat } + [pick.seat]
    }
    private var playText: String {
        guard let c = g.contract else { return "" }
        let what = c.mode == "sun" ? "صن" : "حكم \(SUIT_NAMES[c.trump ?? ""] ?? "")"
        return "\(what) — المشتري \(name(c.buyer))"
    }

    var body: some View {
        VStack(spacing: 8) {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(trSpoken("تسجيلة على \(name(pick.target))")).font(.system(size: 21, weight: .heavy)).foregroundColor(Palette.goldSoft).accessibilityAddTraits(.isHeader)
                    Text(trSpoken(hint)).font(.system(size: 13)).foregroundColor(Palette.textDim)
                }
                .lineLimit(1).minimumScaleFactor(0.6)
                Spacer(minLength: 0)
                QaidClock(deadline: pick.deadline, total: pick.total)
            }
            .accessibilitySortPriority(5)
            VStack(spacing: 7) {
                kindRow(kinds)
                if !special.isEmpty { kindRow(special) }
            }
            .accessibilityElement(children: .contain).accessibilitySortPriority(4)
            GeometryReader { geo in ScrollView(showsIndicators: false) { grid(geo.size) } }
                .accessibilityElement(children: .contain).accessibilitySortPriority(3)
            MButton(label, .primary, enabled: kind != nil && (noCard || card != nil) && !sent) {
                guard let kind else { return }
                if noCard { sent = true; act(["type": "qaid", "target": pick.target, "kind": kind]) }
                else if let card { sent = true; act(["type": "qaid", "target": pick.target, "kind": kind, "card": card.json]) }
                else { return }
                // ما وصلت (انقطع الاتصال): يقدر يضغط مرة ثانية
                DispatchQueue.main.asyncAfter(deadline: .now() + 3) { sent = false }
            }
            .accessibilitySortPriority(1)
        }
        .padding(.horizontal, 14).padding(.vertical, 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(LinearGradient(colors: [Color(red: 0.106, green: 0.145, blue: 0.188), Color(red: 0.043, green: 0.059, blue: 0.078)], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .onAppear { DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { UIAccessibility.post(notification: .screenChanged, argument: nil) } }
    }

    private var label: String {
        guard let k = (kinds + special).first(where: { $0.0 == kind })?.1 else { return "اختر النوع والورقة" }
        if noCard { return "سجّل: \(k)" }
        guard let card else { return "اختر الورقة" }
        return "سجّل: \(k)، \(card.label)"
    }

    /// صف أزرار نوع الغلط (ينقسم عرض الصف)
    private func kindRow(_ list: [(String, String)]) -> some View {
        HStack(spacing: 7) {
            ForEach(list, id: \.0) { k, label in
                let on = kind == k
                Button { kind = k } label: {
                    Text(trSpoken(label)).font(.system(size: 15, weight: .bold)).lineLimit(2).minimumScaleFactor(0.6).multilineTextAlignment(.center)
                        .foregroundColor(on ? Palette.green900 : Palette.text).padding(.horizontal, 4)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(RoundedRectangle(cornerRadius: 13).fill(on ? QAID_GOLD : Palette.green700))
                        .overlay(RoundedRectangle(cornerRadius: 13).stroke(on ? Color.white.opacity(0.7) : Palette.gold.opacity(0.45), lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? [.isSelected] : [])
            }
        }
    }

    /// كل شي يكفي الشاشة بدون تمرير: حجم الأوراق يتحسب من المساحة وعدد الصفوف
    private func grid(_ size: CGSize) -> some View {
        let most = hands.map(\.count).max() ?? 0
        let tRows = (tricks.count + 1) / 2
        // أوراق كثيرة: كل لاعب سطر كامل، وقليلة: لاعبين في السطر
        let hCols = most > 4 ? 1 : 2
        let hRows = most == 0 ? 0 : 4 / hCols
        let labels: CGFloat = CGFloat((tRows > 0 ? 1 : 0) + (hRows > 0 ? 1 : 0)) * 25
        let rows = CGFloat(max(1, tRows + hRows))
        // الجوال القصير: الأوراق ما تصغر عن حجم ينقرا وينضغط، والباقي يتمرر
        let rowH = min(108, max(84, (size.height - labels - 6 * rows) / rows))
        let half = (size.width - 6) / 2
        let tW = max(16, min((half - 14 - 12) / 4, (rowH - 38) / 1.45))
        let hW = max(16, min(((hCols == 1 ? size.width : half) - 14 - CGFloat(max(0, most - 1)) * 4) / CGFloat(max(1, most)), (rowH - 28) / 1.45))
        return VStack(alignment: .leading, spacing: 6) {
            if tRows > 0 {
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        section("الأكلات")
                        Spacer(minLength: 0)
                        // الشكل بلونه دائماً مهما كان لون الواجهة
                        if let s = g.contract?.trump { Text(SUIT_SYMBOLS[s] ?? "").font(.system(size: 14, weight: .bold)).foregroundColor(s == "H" || s == "D" ? Color(red: 1, green: 0.36, blue: 0.32) : .white).accessibilityHidden(true) }
                        Text(trSpoken(playText)).font(.system(size: 13, weight: .bold)).foregroundColor(Palette.text).lineLimit(1).minimumScaleFactor(0.6)
                    }
                    .frame(height: 19)
                    LazyVGrid(columns: [GridItem(.fixed(half), spacing: 6), GridItem(.fixed(half), spacing: 6)], spacing: 6) {
                        ForEach(Array(tricks.enumerated()), id: \.offset) { i, t in trickCell(i, t, w: tW, h: rowH) }
                    }
                }
                .accessibilityElement(children: .contain).accessibilitySortPriority(1)
            }
            if hRows > 0 {
                VStack(alignment: .leading, spacing: 6) {
                    section("الأوراق الباقية").frame(height: 19)
                    LazyVGrid(columns: Array(repeating: GridItem(.fixed(hCols == 1 ? size.width : half), spacing: 6), count: hCols), spacing: 6) {
                        ForEach(order, id: \.self) { s in handCell(s, w: hW, h: rowH) }
                    }
                }
                .accessibilityElement(children: .contain).accessibilitySortPriority(2)
            }
            Spacer(minLength: 0)
        }
        .frame(width: size.width, alignment: .top)
        .frame(minHeight: size.height, alignment: .top)
    }

    private func section(_ t: String) -> some View {
        Text(trSpoken(t)).font(.system(size: 14, weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
    }

    private func trickCell(_ i: Int, _ t: [PlayedCard], w: CGFloat, h: CGFloat) -> some View {
        let title = "الأكلة \(i < TRICK_NAMES.count ? TRICK_NAMES[i] : "\(i + 1)")"
        return VStack(alignment: .leading, spacing: 2) {
            Text(trSpoken(title)).font(.system(size: 11)).foregroundColor(Palette.textDim).frame(height: 13).accessibilityHidden(true)
            HStack(alignment: .top, spacing: 4) {
                ForEach(t, id: \.seat) { p in
                    VStack(spacing: 1) {
                        button(p.card, w: w, said: "\(p.card.label)، لعبها \(name(p.seat))، \(title)")
                        Text(name(p.seat)).font(.system(size: 10, weight: p.seat == pick.target ? .heavy : .regular))
                            .foregroundColor(p.seat == pick.target ? QAID_GOLD : Palette.textDim)
                            .lineLimit(1).minimumScaleFactor(0.7).frame(width: w + 3, height: 12).accessibilityHidden(true)
                    }
                }
            }
        }
        .padding(.horizontal, 7).padding(.vertical, 4)
        .frame(maxWidth: .infinity, minHeight: h, maxHeight: h, alignment: .topLeading)
        .background(RoundedRectangle(cornerRadius: 12).fill(Color.white.opacity(0.05)))
    }

    private func handCell(_ s: Int, w: CGFloat, h: CGFloat) -> some View {
        let target = s == pick.target
        return VStack(alignment: .leading, spacing: 3) {
            Text(trSpoken(s == pick.seat ? "\(name(s)) (أنت)" : name(s))).font(.system(size: 13, weight: .bold)).foregroundColor(target ? QAID_GOLD : Palette.text)
                .lineLimit(1).frame(height: 15).accessibilityAddTraits(.isHeader)
            HStack(spacing: 4) {
                ForEach(sortHand(hands[s]).reversed(), id: \.self) { c in button(c, w: w, said: "\(c.label)، مع \(name(s))") }
            }
        }
        .padding(.horizontal, 7).padding(.vertical, 4)
        .frame(maxWidth: .infinity, minHeight: h, maxHeight: h, alignment: .topLeading)
        .background(RoundedRectangle(cornerRadius: 12).fill(target ? Palette.gold.opacity(0.14) : Color.white.opacity(0.05)))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(target ? Palette.gold : .clear, lineWidth: 1))
    }

    private func button(_ c: Card, w: CGFloat, said: String) -> some View {
        Button { card = c } label: { QaidCardFace(card: c, w: w, selected: card == c) }
            .buttonStyle(.plain)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText(said))
            .accessibilityAddTraits(card == c ? [.isButton, .isSelected] : .isButton)
            .accessibilityAction { card = c }
    }
}

/// نافذة «افرش مشروعك» مفتوحة؟ (من الزر، أو من إجراءات قارئ الشاشة على أوراقك)
final class ProjectPick: ObservableObject {
    static let shared = ProjectPick()
    @Published var open = false
}

/// تحديد المشروع يدوي: يحدد أوراق مشروعه بنفسه. ما فيه تنبيه لو ناقص أو غلط، الخصم هو اللي يمسكه
struct ProjectPickSheet: View {
    let v: TableView
    let g: GameView
    let act: (JSON) -> Void
    let close: () -> Void
    @State private var chosen: [Card] = []
    /// المشاريع اللي أعلنها ولسا ما فرشها
    private var kinds: [String] {
        var left = g.kindDeclared.filter { $0.seat == v.mySeat }.map(\.kind)
        for d in g.declared where d.seat == v.mySeat { for k in d.kinds { if let i = left.firstIndex(of: k) { left.remove(at: i) } } }
        return left
    }
    var body: some View {
        Sheet(title: "افرش مشروعك", onBack: close) {
            Text(trSpoken("أعلنت: \(kinds.joined(separator: " و"))")).font(.system(size: 18, weight: .bold)).foregroundColor(Palette.goldSoft).frame(maxWidth: .infinity)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4), spacing: 12) {
                ForEach(sortHand(g.myInitial).reversed(), id: \.self) { c in
                    let on = chosen.contains(c)
                    Button { if on { chosen.removeAll { $0 == c } } else { chosen.append(c) } } label: { QaidCardFace(card: c, w: 66, selected: on) }
                        .buttonStyle(.plain)
                        .accessibilityLabel(spokenText(c.label))
                        .accessibilityAddTraits(on ? [.isButton, .isSelected] : .isButton)
                }
            }
            .frame(maxWidth: 420).frame(maxWidth: .infinity)
            MButton(chosen.isEmpty ? "حدد أوراق المشروع" : "افرش \(chosen.count) أوراق", .primary, enabled: (1...5).contains(chosen.count)) {
                close()
                act(["type": "showProject", "cards": chosen.map(\.json)])
            }
            Note("حدد كل أوراق المشروع بنفسك، ثم اضغط افرش. لو نقصت ورقة أو غلطت يقدر الخصم يسجّل عليك")
        }
    }
}
