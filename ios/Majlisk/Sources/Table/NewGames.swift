import SwiftUI

// الألعاب الجديدة (لونو، 99، فاركل، سكوبا): نفس تصميم الأندرويد.

/// الألعاب اللي طاولتها عريضة واللاعبين في مربعات فوق
let WIDE_GAMES: Set<String> = ["n99", "farkle", "scopa"]

func lonoColorOf(_ c: String) -> LonoColor {
    switch c { case "R": return .red; case "Y": return .yellow; case "G": return .green; case "B": return .blue; default: return .wild }
}
func lonoValueOf(_ v: String) -> String {
    switch v { case "rev": return "reverse"; case "d2": return "draw2"; case "w4": return "wild4"; default: return v }
}
private func hexColor(_ v: UInt32) -> Color { Color(red: Double((v >> 16) & 0xFF) / 255, green: Double((v >> 8) & 0xFF) / 255, blue: Double(v & 0xFF) / 255) }

private let boxFill = Color(red: 0.09, green: 0.24, blue: 0.17)

/// مربعات اللاعبين فوق الطاولة: اسمه، وملاحظته، ونقاطه (سكوبا فرق: مربع لكل فريق)
struct NewGamePlayers: View {
    let v: TableView
    let c: CardsView
    /// عدد الفرق (٢ أو ٣)، والشريكين بينهم عدد الفرق في ترتيب المقاعد
    private var sides: Int { c.scores.count }
    private var teams: Bool { (2...3).contains(sides) && c.seats.count == sides * 2 }
    private var big: Bool { c.seats.count <= 4 }
    private var lives: Bool { c.game == "n99" && (c.board?.total?.lives ?? 0) > 0 }

    /// سكوبا: عدد السكوبات لكل جهة (فردي: لكل لاعب، فرق: للفريق)
    private func scopaOf(_ i: Int) -> Int? {
        guard c.game == "scopa", let b = c.board, i >= 0 else { return nil }
        let k = teams ? i % sides : i
        return k < b.taken.count ? b.taken[k].scopas : nil
    }
    private func seatScopas(_ s: CardsView.Seat) -> Int? { teams ? nil : scopaOf(c.seats.firstIndex { $0.seat == s.seat } ?? -1) }

    private func infoText(_ s: CardsView.Seat) -> String {
        var parts: [String] = []
        if c.game != "farkle" { parts.append("🂠 \(s.count)") }
        if !s.note.isEmpty { let n: String = tr(s.note); parts.append(n) }
        if let sc = seatScopas(s) { parts.append("سكوبا \(sc)") }
        return parts.joined(separator: " · ")
    }

    @ViewBuilder private func box(_ s: CardsView.Seat, score: Int?) -> some View {
        let me = s.seat == v.mySeat
        let target = v.seatUid(s.seat)
        let human = !me && !target.isEmpty && !target.hasPrefix("bot-") && v.seat(s.seat)?.isBot != true
        let name = me ? "أنت" : s.name
        let info = infoText(s)
        VStack(spacing: 2) {
            Text(trSpoken(s.turn ? "⏱ \(name)" : name)).font(.system(size: fsT(big ? 14 : 12), weight: .bold))
                .foregroundColor(s.turn ? Palette.gold : Palette.text).lineLimit(1).minimumScaleFactor(0.7)
            Text(verbatim: info.isEmpty ? " " : info).font(.system(size: fsT(big ? 11 : 10))).foregroundColor(Palette.textDim).lineLimit(1).minimumScaleFactor(0.7)
            if let score { Text(verbatim: lives ? "❤ \(score)" : "\(score)").font(.system(size: fsT(big ? 18 : 15), weight: .bold)).foregroundColor(Palette.gold) }
        }
        .frame(maxWidth: .infinity).padding(.vertical, 5).padding(.horizontal, 4)
        .background(RoundedRectangle(cornerRadius: 12).fill(boxFill))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(s.turn ? Palette.gold : .clear, lineWidth: 2))
        .contentShape(Rectangle())
        .onTapGesture { if human { PlayerMenu.shared.open = target } }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(name)\(lvlSay(v, s.seat))، \(c.game == "farkle" ? "" : "\(s.count) \(s.count == 1 ? "ورقة" : "أوراق")، ")\(s.note.isEmpty ? "" : "\(s.note)، ")\(seatScopas(s).map { "سكوبا \($0)، " } ?? "")\(score.map { lives ? "الأرواح \($0)" : "النقاط \($0)" } ?? "")\(s.turn ? "، عليه الدور" : "")"))
        .accessibilityAction(named: Text(trSpoken("إبلاغ عن اللاعب"))) { if human { PlayerMenu.shared.open = target } }
    }

    var body: some View {
        HStack(spacing: teams && big ? 8 : 5) {
            if teams {
                ForEach(0..<sides, id: \.self) { t in
                    let pair = c.seats.enumerated().filter { $0.offset % sides == t }.map { $0.element }
                    let turn = pair.contains { $0.turn }
                    VStack(spacing: 4) {
                        // ثلاث فرق: الشريكين فوق بعض (عشان الأسماء تبان)
                        if big { HStack(spacing: 5) { ForEach(pair, id: \.seat) { box($0, score: nil) } } }
                        else { ForEach(pair, id: \.seat) { box($0, score: nil) } }
                        let tsc = scopaOf(t)
                        Text(verbatim: tsc.map { "\(c.scores[t].1) · سكوبا \($0)" } ?? "\(c.scores[t].1)").font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.gold)
                            .accessibilityLabel(spokenText("\(c.scores[t].0) \(c.scores[t].1)\(tsc.map { "، سكوبا \($0)" } ?? "")"))
                    }
                    .padding(big ? 6 : 4).frame(maxWidth: .infinity)
                    .background(RoundedRectangle(cornerRadius: 16).fill(Color(red: 0.07, green: 0.19, blue: 0.12)))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(turn ? Palette.gold : Color(red: 0.17, green: 0.35, blue: 0.25), lineWidth: turn ? 2 : 1))
                }
            } else {
                ForEach(Array(c.seats.enumerated()), id: \.element.seat) { i, s in box(s, score: c.scores.count == c.seats.count ? c.scores[i].1 : nil) }
            }
        }
        // سكوبا: كم باقي في الدك
        if c.game == "scopa", let st = c.board?.stock {
            Text(trSpoken("الدك: \(st.count) \((3...10).contains(st.count) ? "أوراق" : "ورقة")")).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft).frame(maxWidth: .infinity)
        }
    }
}

/// الطاولة العريضة: كل لعبة ومحتواها
struct WideTable: View {
    let v: TableView
    let c: CardsView
    let center: [(Int, CardsCard)]
    let press: (String) -> Void
    /// 99: الطاولة مايلة ومربعها عند قارئ الشاشة يطلع أكبر من شكلها وينزل على الأوراق.
    /// فالرسم مخفي عنه، وفوقه عنصر واحد مستوي داخل حدود الطاولة بالضبط
    private func flat<T: View>(_ read: String, @ViewBuilder _ content: @escaping () -> T) -> some View {
        Table3D(game: c.game) { content().accessibilityElement(children: .ignore).accessibilityHidden(true) }
            .accessibilityHidden(true)
            .overlay { Color.clear.accessibilityElement(children: .ignore).accessibilityLabel(spokenText(read)).padding(.vertical, 8) }
    }
    var body: some View {
        if c.game == "farkle", let d = c.board?.dice {
            FarkleTray(d: d, mine: d.seat == v.mySeat, press: press).frame(minHeight: 220, maxHeight: 520).frame(maxHeight: .infinity, alignment: .bottom)
        } else if c.game == "scopa", let b = c.board {
            Table3D(game: c.game) { ScopaTable(v: v, c: c, b: b) }.frame(minHeight: 240, maxHeight: .infinity)
        } else if c.game == "n99", let b = c.board, b.total != nil {
            flat(b.read) { N99CountView(b: b) }.frame(minHeight: 260, maxHeight: .infinity)
        } else {
            flat(c.readLeft) { TricksTable(c: c, center: center) }.frame(minHeight: 220, maxHeight: .infinity)
        }
    }
}

/// طاولة مجسّمة مثل البلوت: مايلة كأنك جالس عليها، بحافة ومفرش وشكل من «المظهر» (لكل لعبة لحالها).
/// اللعب كله داخلها في النص
struct Table3D<Content: View>: View {
    let game: String
    var tilt: Double = 22
    @ViewBuilder let content: () -> Content
    @ObservedObject private var look = Look.shared
    var body: some View {
        let shape = Look.wideShape(game)
        content()
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(RadialGradient(colors: Look.feltColors(game), center: UnitPoint(x: 0.5, y: 0.42), startRadius: 0, endRadius: 360))
            .clipShape(shape)
            .overlay(shape.stroke(Color(red: 0.83, green: 0.69, blue: 0.22).opacity(0.33), lineWidth: 1))
            .padding(9)
            .background(shape.fill(LinearGradient(colors: Look.rimColors(game), startPoint: .top, endPoint: .bottom)))
            .compositingGroup()
            .shadow(color: .black.opacity(0.55), radius: 12, y: 10)
            .rotation3DEffect(.degrees(tilt), axis: (x: 1, y: 0, z: 0), anchor: .center, perspective: 0.45)
            .padding(.horizontal, 2)
    }
}

/// ظهر ورقة بسيط (كومة السحب)
struct CardBackView: View {
    let w: CGFloat
    var body: some View {
        let cream = Color(red: 0.91, green: 0.85, blue: 0.65)
        RoundedRectangle(cornerRadius: 6)
            .fill(LinearGradient(colors: [Color(red: 0.48, green: 0.12, blue: 0.17), Color(red: 0.29, green: 0.06, blue: 0.09)], startPoint: .topLeading, endPoint: .bottomTrailing))
            .overlay(RoundedRectangle(cornerRadius: 6).stroke(cream, lineWidth: 2))
            .overlay(Text(verbatim: "م").font(.system(size: w * 0.4, weight: .bold)).foregroundColor(cream))
            .frame(width: w, height: w * 1.42)
    }
}

private extension View {
    /// خلفية غامقة ورا الكلام المكتوب على الطاولة أو حافتها (لونها يختاره المشترك وممكن يكون فاتح)
    func labelBack() -> some View { padding(.horizontal, 9).padding(.vertical, 1).background(Capsule().fill(Color.black.opacity(0.6))) }
}

/// 99 الحركة والكلاسيك (العدّ): المجموع في دائرة بارزة في نص الطاولة، والسحب وآخر ورقة تحتها
private struct N99CountView: View {
    let b: CardsBoardInfo
    var body: some View {
        let t = b.total!
        let danger = t.value >= 90
        let red = Color(red: 1, green: 0.42, blue: 0.36)
        VStack(spacing: 14) {
            ZStack {
                Circle().fill(RadialGradient(colors: [Color.white.opacity(0.2), Color.black.opacity(0.4)], center: UnitPoint(x: 0.5, y: 0.35), startRadius: 0, endRadius: 80))
                Circle().stroke(danger ? red : Palette.gold, lineWidth: 3)
                VStack(spacing: 0) {
                    Text(verbatim: "\(t.value)").font(.system(size: 58, weight: .black)).foregroundColor(danger ? red : .white)
                        .shadow(color: .black.opacity(0.65), radius: 4, y: 4)
                    Text(trSpoken("المجموع")).font(.system(size: fsT(13))).foregroundColor(Palette.goldSoft)
                }
            }
            .frame(width: 150, height: 150)
            .shadow(color: .black.opacity(0.5), radius: 8, y: 6)
            Text(trSpoken(t.dir == 1 ? "↻ مع عقارب الساعة" : "↺ عكس عقارب الساعة")).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft).labelBack()
            HStack(alignment: .bottom, spacing: 28) {
                VStack(spacing: 2) {
                    CardBackView(w: 46)
                    Text(verbatim: "\(b.stock?.count ?? 0)").font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft).labelBack()
                }
                VStack(spacing: 2) {
                    if let card = b.discard?.card { CardsFace(c: card, w: 52, h: 74) }
                    else { RoundedRectangle(cornerRadius: 6).stroke(Color.white.opacity(0.33), lineWidth: 1).frame(width: 52, height: 74) }
                    Text(trSpoken("آخر ورقة")).font(.system(size: fsT(11))).foregroundColor(Palette.goldSoft).labelBack()
                }
            }
        }
        .padding(16)
    }
}

/// 99 المجلس: الأكلة في النص (ورقة كل لاعب واسمه تحتها)، ويد اللي كشف تحتها
private struct TricksTable: View {
    let c: CardsView
    let center: [(Int, CardsCard)]
    var body: some View {
        let names = Dictionary(c.seats.map { ($0.seat, $0.name) }, uniquingKeysWith: { a, _ in a })
        VStack(spacing: 6) {
            HStack(spacing: 14) {
                ForEach(Array(center.enumerated()), id: \.offset) { _, p in
                    VStack(spacing: 2) {
                        CardsFace(c: p.1, w: 50, h: 72)
                        Text(trSpoken(names[p.0] ?? "")).font(.system(size: fsT(11))).foregroundColor(Palette.goldSoft).lineLimit(1)
                    }
                }
            }
            if let (seat, cards) = c.reveal.first(where: { !$0.value.isEmpty }) {
                Text(trSpoken("يد \(names[seat] ?? "") المكشوفة")).font(.system(size: fsT(11))).foregroundColor(Palette.textDim)
                HStack(spacing: 2) { ForEach(cards, id: \.id) { CardsFace(c: $0, w: 22, h: 32) } }
            }
        }
        .padding(10)
    }
}

/// سكوبا: الطاولة كاملة بعرض الشاشة (مثل التركس). فوق: الدك ونقاط كل جهة وسكوباتها.
/// الخصوم حول الأرض وأوراقهم مقلوبة مثل المروحة، والأرض صفين بالكثير وتصغر كل ما زادت.
/// الأكل: ورقة اللي أكل تنزل على المأكول، وبعدين ينشالون لجهته.
private struct ScopaTable: View {
    let v: TableView
    let c: CardsView
    let b: CardsBoardInfo
    @State private var capCards: [CardsCard] = []
    @State private var capDir: CGSize = .zero
    @State private var landed = false
    @State private var flown = false
    @State private var seenKey: String? = nil
    @Environment(\.layoutDirection) private var layoutDir

    private var seats: [CardsView.Seat] { c.seats }
    private var teams: Bool { seats.count == 4 && c.scores.count == 2 }
    private var myIdx: Int? { seats.firstIndex { $0.seat == v.mySeat } }
    private var others: [CardsView.Seat] {
        let n = seats.count
        guard let m = myIdx else { return Array(seats.dropFirst()) }
        return (1..<n).map { seats[(m + $0) % n] }
    }
    private var top: CardsView.Seat? { others.count == 1 ? others[0] : others.count == 3 ? others[1] : nil }
    private var side1: CardsView.Seat? { others.count == 2 || others.count == 3 ? others[0] : nil }
    private var side2: CardsView.Seat? { others.count == 2 ? others[1] : others.count == 3 ? others[2] : nil }
    private var mySide: Int { guard let m = myIdx else { return -1 }; return teams ? m % 2 : m }
    private var partner: Int? { guard teams, let m = myIdx else { return nil }; return seats[(m + 2) % 4].seat }

    private func dir(_ seat: Int?) -> CGSize {
        guard let seat else { return .zero }
        if seat == v.mySeat { return CGSize(width: 0, height: 1) }
        if seat == top?.seat { return CGSize(width: 0, height: -1) }
        // اليمين واليسار مثل ترتيب الجنبين في الشاشة (العربي: الأول يمين)
        let rtl = layoutDir == .rightToLeft
        if seat == side1?.seat { return CGSize(width: rtl ? 1 : -1, height: 0) }
        if seat == side2?.seat { return CGSize(width: rtl ? -1 : 1, height: 0) }
        return .zero
    }

    @ViewBuilder private func opponent(_ s: CardsView.Seat, vertical: Bool) -> some View {
        let target = v.seatUid(s.seat)
        let human = !target.isEmpty && !target.hasPrefix("bot-") && v.seat(s.seat)?.isBot != true
        let name = s.name + (s.seat == partner ? " (شريكك)" : "")
        let k = min(s.count, 3)
        VStack(spacing: 4) {
            Text(trSpoken(s.turn ? "⏱ \(name)" : name)).font(.system(size: fsT(12))).foregroundColor(s.turn ? Palette.gold : Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.7)
                .padding(.horizontal, 8).padding(.vertical, 2)
                .background(Capsule().fill(Color.black.opacity(0.4)))
                .overlay(Capsule().stroke(s.turn ? Palette.gold : .clear, lineWidth: 1.5))
            // المروحة: كل ورقة مقلوبة مايلة شوي عن اللي قبلها
            ZStack {
                ForEach(0..<k, id: \.self) { i in
                    let off = CGFloat(i) - CGFloat(k - 1) / 2
                    CardBackView(w: 32)
                        .rotationEffect(.degrees(vertical ? 90 + Double(off) * 8 : Double(off) * 10))
                        .offset(x: vertical ? 0 : off * 14, y: vertical ? off * 14 : 0)
                }
            }
            .frame(width: vertical ? 74 : 70, height: vertical ? 74 : 52)
        }
        .contentShape(Rectangle())
        .onTapGesture { if human { PlayerMenu.shared.open = target } }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(name)\(lvlSay(v, s.seat))، \(s.count) \(s.count == 1 ? "ورقة" : "أوراق")\(s.turn ? "، عليه الدور" : "")"))
        .accessibilityAction(named: Text(trSpoken("خيارات اللاعب"))) { if human { PlayerMenu.shared.open = target } }
    }

    var body: some View {
        VStack(spacing: 6) {
            if let t = top { opponent(t, vertical: false) }
            GeometryReader { geo in
                let sideW: CGFloat = (side1 != nil || side2 != nil) ? 62 : 0
                let avail = geo.size.width - sideW * 2 - 8
                let count = b.ground.count
                // صف واحد لين 4 أوراق، وبعدها صفين (الأوراق تصغر كل ما زادت)
                let perRow = count <= 4 ? max(count, 1) : (count + 1) / 2
                let gap: CGFloat = 6
                let rowsN = CGFloat(max(1, (count + perRow - 1) / perRow))
                let byW = (avail - gap * CGFloat(perRow - 1)) / CGFloat(perRow)
                let byH = (geo.size.height - gap * (rowsN - 1)) / rowsN / 1.42
                let w = max(28, min(72, byW, byH))
                let chunks = stride(from: 0, to: count, by: perRow).map { Array(b.ground[$0..<min($0 + perRow, count)]) }
                ZStack {
                    HStack(spacing: 0) {
                        Group { if let s = side1 { opponent(s, vertical: true) } }.frame(width: sideW)
                        VStack(spacing: gap) {
                            if count == 0 { Text(trSpoken("الأرض فاضية")).font(.system(size: fsT(13))).foregroundColor(Palette.textDim) }
                            ForEach(Array(chunks.enumerated()), id: \.offset) { _, row in
                                HStack(spacing: gap) { ForEach(row, id: \.id) { f in CardsFace(c: f, w: w, h: w * 1.42, selected: b.groundSel.contains(f.id)) } }
                            }
                        }
                        .frame(maxWidth: .infinity)
                        // مربع قارئ الشاشة أضيق شوي: ما يركب على مربعات اللاعبين على الجنبين
                        .accessibilityHidden(true)
                        .overlay { Color.clear.accessibilityElement(children: .ignore).accessibilityLabel(spokenText("الأرض: \(b.read)")).padding(.horizontal, 8).allowsHitTesting(false) }
                        Group { if let s = side2 { opponent(s, vertical: true) } }.frame(width: sideW)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    if !capCards.isEmpty {
                        let reach = max(geo.size.width, geo.size.height) * 0.6
                        HStack(spacing: -18) {
                            ForEach(Array(capCards.dropFirst()), id: \.id) { CardsFace(c: $0, w: 52, h: 74) }
                            if let played = capCards.first {
                                // الورقة اللي أكل فيها: تجي من جهته وتنزل فوقهم
                                CardsFace(c: played, w: 52, h: 74)
                                    .rotationEffect(.degrees(8))
                                    .offset(x: landed ? 0 : capDir.width * reach * 0.8, y: (landed ? 0 : capDir.height * reach * 0.8) - 10)
                            }
                        }
                        .scaleEffect(flown ? 0.6 : 1)
                        .offset(x: flown ? capDir.width * reach : 0, y: flown ? capDir.height * reach : 0)
                        .opacity(flown ? 0 : 1)
                        .accessibilityHidden(true)
                        if b.lastCapScopa {
                            Text(trSpoken("سكوبا!")).font(.system(size: 30, weight: .black)).foregroundColor(Palette.gold)
                                .frame(maxHeight: .infinity, alignment: .top).opacity(flown ? 0 : 1).accessibilityHidden(true)
                        }
                    }
                }
            }
            .frame(minHeight: 170)
            if myIdx == nil, let s = seats.first { opponent(s, vertical: false) }
        }
        .padding(8)
        // task(id:) تاخذ الحالة الجديدة نفسها (onChange تقرأ اللي قبلها، فتطلع أوراق الأخذة السابقة)
        .task(id: b.lastCapKey) {
            let key = b.lastCapKey
            guard seenKey != nil, !key.isEmpty, key != seenKey else { seenKey = key; return }
            seenKey = key
            capCards = b.lastCapCards; capDir = dir(b.lastCapSeat); landed = false; flown = false
            withAnimation(.easeOut(duration: 0.45)) { landed = true }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                withAnimation(.easeIn(duration: 0.6)) { flown = true }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.65) { if seenKey == key { capCards = [] } }
            }
        }
    }

    private func chip(_ text: AttributedString, mine: Bool, color: Color) -> some View {
        Text(text).font(.system(size: fsT(12))).foregroundColor(color).lineLimit(1).minimumScaleFactor(0.7)
            .padding(.horizontal, 8).padding(.vertical, 3)
            .background(Capsule().fill(Color.black.opacity(0.4)))
            .overlay(Capsule().stroke(mine ? Palette.gold : .clear, lineWidth: 1.5))
    }
}

/// صفوف أوراق تنزل لسطر جديد لما ما يكفي العرض (أوراق الأرض)
private struct WrapRows<Content: View>: View {
    let items: [CardsCard]
    let width: CGFloat
    let content: (CardsCard) -> Content
    var body: some View {
        GeometryReader { geo in
            let per = max(1, Int((geo.size.width + 5) / (width + 5)))
            let rows = stride(from: 0, to: items.count, by: per).map { Array(items[$0..<min($0 + per, items.count)]) }
            VStack(spacing: 5) {
                ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                    HStack(spacing: 5) { ForEach(row, id: \.id) { content($0) } }
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
        .frame(height: 150)
    }
}

// ───── فاركل: صينية نرد خشبية ─────
private struct FarkleTray: View {
    let d: CardsBoardInfo.Dice
    let mine: Bool
    let press: (String) -> Void
    @State private var shown: [Int] = []
    @State private var rolling = false
    private let edge = Color(red: 0.23, green: 0.14, blue: 0.05)

    var body: some View {
        let waiting = d.values.isEmpty
        // دورك وما رميت: نردك الست قدامك. دور غيرك وما رمى: الصينية فاضية
        let faces: [Int] = waiting ? (mine ? Array(repeating: 0, count: 6) : []) : (shown.count == d.values.count ? shown : d.values)
        VStack(spacing: 6) {
            Text(trSpoken(mine ? "نردك" : "نرد \(d.name)")).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Color(red: 0.95, green: 0.89, blue: 0.75)).lineLimit(1)
                .labelBack()
                .accessibilityHidden(true)
            ZStack {
                // الطاولة تملأ المساحة، والنرد يكبر على قدها
                GeometryReader { geo in
                let die: CGFloat = min(96, max(40, min((geo.size.width - 64) / 3, (geo.size.height - 24) / 2.3)))
                VStack(spacing: die * 0.3) {
                    ForEach(Array(stride(from: 0, to: faces.count, by: 3)), id: \.self) { r in
                        HStack(spacing: die * 0.24) {
                            ForEach(r..<min(r + 3, faces.count), id: \.self) { i in
                                let held = i < d.held.count && d.held[i]
                                let scoring = i >= d.scoring.count || d.scoring[i]
                                DieView(value: faces[i], held: held, dim: !waiting && !rolling && !scoring && !d.farkle,
                                        tilt: rolling ? Double.random(in: -25...25) : Double((i * 37) % 13 - 6), size: die)
                                    .onTapGesture { if d.can && !waiting { press("die:\(i)") } }
                                    .accessibilityElement(children: .ignore)
                                    .accessibilityLabel(spokenText(waiting ? "نرد" : (i < d.labels.count ? d.labels[i] : "")))
                                    .accessibilityAddTraits(d.can && !waiting ? .isButton : [])
                                    .accessibilityAction { if d.can && !waiting { press("die:\(i)") } }
                            }
                        }
                    }
                }
                .frame(width: geo.size.width, height: geo.size.height)
                }
                if d.farkle {
                    Text(trSpoken("فاركل!")).font(.system(size: 34, weight: .black)).foregroundColor(Color(red: 1, green: 0.35, blue: 0.29))
                        .padding(.horizontal, 14).background(RoundedRectangle(cornerRadius: 12).fill(Color.black.opacity(0.67))).accessibilityHidden(true)
                } else if d.hot {
                    Text(trSpoken("نرد مشتعل!")).font(.system(size: 18, weight: .black)).foregroundColor(Color(red: 1, green: 0.69, blue: 0.23))
                        .frame(maxHeight: .infinity, alignment: .top).padding(.top, 4).accessibilityHidden(true)
                }
            }
            .frame(maxHeight: .infinity)
            HStack(spacing: 10) {
                if !d.kept.isEmpty { HStack(spacing: 3) { ForEach(Array(d.kept.enumerated()), id: \.offset) { _, k in DieView(value: k, size: 22) } } }
                Text(trSpoken("الدور \(d.turnPts + d.sel)\(d.sel > 0 ? " (+\(d.sel))" : "")")).font(.system(size: fsT(15), weight: .bold))
                    .foregroundColor(Color(red: 1, green: 0.9, blue: 0.66)).labelBack()
            }
            .frame(maxWidth: .infinity).frame(height: 24)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText("نقاط الدور \(d.turnPts + d.sel)\(d.sel > 0 ? "، منها المحدد \(d.sel)" : "")"))
        }
        .padding(.horizontal, 8).padding(.vertical, 10)
        // المفرش بنفس شكل الطاولة، والكلام كله داخله (ما تقصه الزوايا)
        .background(Look.wideShape("farkle").fill(RadialGradient(colors: Look.feltColors("farkle"), center: .center, startRadius: 0, endRadius: 260)))
        .overlay(Look.wideShape("farkle").stroke(Color.black.opacity(0.33), lineWidth: 2).allowsHitTesting(false))
        .padding(12)
        // صينية مجسّمة: حافتها وشكلها ومفرشها من «المظهر» (فاركل)
        .background(Look.wideShape("farkle").fill(LinearGradient(colors: Look.rimColors("farkle"), startPoint: .top, endPoint: .bottom)))
        .overlay(Look.wideShape("farkle").stroke(edge, lineWidth: 2))
        .compositingGroup()
        .shadow(color: .black.opacity(0.5), radius: 10, y: 8)
        // الميلان من الحافة اللي تحت، فما تطلع الطاولة برا مكانها
        .rotation3DEffect(.degrees(8), axis: (x: 1, y: 0, z: 0), anchor: .bottom, perspective: 0.4)
        // الرمي: النرد يتقلب لحظة قبل ما يوقف على الأرقام
        .task(id: "\(d.seat)-\(d.rolls)") {
            guard !d.values.isEmpty else { shown = []; return }
            rolling = true
            for _ in 0..<7 { shown = d.values.map { _ in Int.random(in: 1...6) }; try? await Task.sleep(nanoseconds: 80_000_000) }
            shown = d.values
            rolling = false
        }
        .onChange(of: d.values) { vals in if !rolling { shown = vals } }
    }
}

/// نرد: نقاط مرسومة. value 0 = ما انرمى بعد
struct DieView: View {
    let value: Int
    var held = false
    var dim = false
    var tilt: Double = 0
    var size: CGFloat = 50
    var body: some View {
        let pips: [(CGFloat, CGFloat)] = {
            switch value {
            case 1: return [(0.5, 0.5)]
            case 2: return [(0, 0), (1, 1)]
            case 3: return [(0, 0), (0.5, 0.5), (1, 1)]
            case 4: return [(0, 0), (1, 0), (0, 1), (1, 1)]
            case 5: return [(0, 0), (1, 0), (0.5, 0.5), (0, 1), (1, 1)]
            case 6: return [(0, 0), (1, 0), (0, 0.5), (1, 0.5), (0, 1), (1, 1)]
            default: return []
            }
        }()
        ZStack {
            // ألوان النرد من «المظهر» (المحفوظ يتميز بإطار ذهبي)
            let d = Look.farkleDiceColors
            RoundedRectangle(cornerRadius: size * 0.2).fill(d[0])
            RoundedRectangle(cornerRadius: size * 0.2).stroke(held ? Palette.gold : d[1].opacity(0.35), lineWidth: held ? 3 : 1)
            GeometryReader { g in
                let inset = size * 0.16
                let r = (g.size.width - 2 * inset) * 0.11
                let span = g.size.width - 2 * inset - 2 * r
                ForEach(Array(pips.enumerated()), id: \.offset) { _, p in
                    Circle().fill(d[1])
                        .frame(width: r * 2, height: r * 2)
                        .position(x: inset + r + span * p.0, y: inset + r + span * p.1)
                }
            }
        }
        .frame(width: size, height: size)
        .rotationEffect(.degrees(tilt))
        .offset(y: held ? -8 : 0)
        .opacity(dim ? 0.45 : 1)
    }
}

/// لونو: السحب (تضغطه تسحب) والأرض، وتحتهم اللون المطلوب والاتجاه والعقوبة
struct LonoCenter: View {
    let b: CardsBoardInfo
    /// عليك «اسحب 4»: لمسة وحدة على الكومة تسحب لك الأربع
    let take4: Bool
    let onStock: () -> Void
    var body: some View {
        VStack(spacing: 4) {
            HStack(spacing: 18) {
                let can = b.stock?.can == true || take4
                ZStack(alignment: .bottom) {
                    LonoCardView(color: .wild, value: "0", faceUp: false, highlighted: can, width: 54).accessibilityHidden(true)
                    Text(verbatim: "\(b.stock?.count ?? 0)").font(.system(size: 11, weight: .bold)).foregroundColor(.white)
                        .padding(.horizontal, 4).background(RoundedRectangle(cornerRadius: 6).fill(Color.black.opacity(0.6))).accessibilityHidden(true)
                }
                .contentShape(Rectangle())
                .onTapGesture { if can { onStock() } }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText((b.stock?.text ?? "") + (take4 ? "، اضغط تسحب \((b.lono?.penalty ?? 0) > 0 ? b.lono!.penalty : 4)" : "")))
                .accessibilityAddTraits(can ? .isButton : [])
                .accessibilityAction { if can { onStock() } }
                if let f = b.discard?.card, let lc = f.lonoC, let lv = f.lonoV {
                    LonoCardView(color: lonoColorOf(lc), value: lonoValueOf(lv), width: 58)
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(spokenText(b.discard?.text ?? ""))
                }
            }
            if let l = b.lono {
                HStack(spacing: 6) {
                    Circle().fill(hexColor(lonoColorOf(l.color).rgb)).frame(width: 14, height: 14).overlay(Circle().stroke(Color.white, lineWidth: 1))
                    Text(verbatim: l.dir == 1 ? "↻" : "↺").font(.system(size: 18, weight: .bold)).foregroundColor(Palette.gold)
                    if l.penalty > 0 { Text(verbatim: "+\(l.penalty)").font(.system(size: 15, weight: .black)).foregroundColor(Color(red: 1, green: 0.42, blue: 0.36)) }
                }
                .accessibilityHidden(true)
            }
        }
    }
}

/// نص صغير تحت الورقة في اليد (99: وش يصير المجموع، سكوبا: وش تاكل)
struct HandTip: View {
    let tip: String
    var body: some View {
        Text(trSpoken(tip)).font(.system(size: 9)).foregroundColor(.white).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.7)
            .frame(maxWidth: .infinity)
            .background(Color(red: 0.04, green: 0.14, blue: 0.10).opacity(0.8), ignoresSafeAreaEdges: [])
            .accessibilityHidden(true)
    }
}
