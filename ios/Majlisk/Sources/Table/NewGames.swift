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
    private var teams: Bool { c.seats.count == 4 && c.scores.count == 2 }
    private var big: Bool { c.seats.count <= 4 }
    private var lives: Bool { c.game == "n99" && (c.board?.total?.lives ?? 0) > 0 }

    private func infoText(_ s: CardsView.Seat) -> String {
        var parts: [String] = []
        if c.game != "farkle" { parts.append("🂠 \(s.count)") }
        if !s.note.isEmpty { let n: String = tr(s.note); parts.append(n) }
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
        .accessibilityLabel(spokenText("\(name)، \(c.game == "farkle" ? "" : "\(s.count) \(s.count == 1 ? "ورقة" : "أوراق")، ")\(s.note.isEmpty ? "" : "\(s.note)، ")\(score.map { lives ? "الأرواح \($0)" : "النقاط \($0)" } ?? "")\(s.turn ? "، عليه الدور" : "")"))
        .accessibilityAction(named: Text(trSpoken("إبلاغ عن اللاعب"))) { if human { PlayerMenu.shared.open = target } }
    }

    var body: some View {
        HStack(spacing: teams ? 8 : 5) {
            if teams {
                ForEach(0..<2, id: \.self) { t in
                    let pair = c.seats.enumerated().filter { $0.offset % 2 == t }.map { $0.element }
                    let turn = pair.contains { $0.turn }
                    VStack(spacing: 4) {
                        HStack(spacing: 5) { ForEach(pair, id: \.seat) { box($0, score: nil) } }
                        Text(verbatim: "\(c.scores[t].1)").font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.gold)
                            .accessibilityLabel(spokenText("\(c.scores[t].0) \(c.scores[t].1)"))
                    }
                    .padding(6).frame(maxWidth: .infinity)
                    .background(RoundedRectangle(cornerRadius: 16).fill(Color(red: 0.07, green: 0.19, blue: 0.12)))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(turn ? Palette.gold : Color(red: 0.17, green: 0.35, blue: 0.25), lineWidth: turn ? 2 : 1))
                }
            } else {
                ForEach(Array(c.seats.enumerated()), id: \.element.seat) { i, s in box(s, score: c.scores.count == c.seats.count ? c.scores[i].1 : nil) }
            }
        }
    }
}

/// الطاولة العريضة: كل لعبة ومحتواها
struct WideTable: View {
    let v: TableView
    let c: CardsView
    let center: [(Int, CardsCard)]
    let press: (String) -> Void
    var body: some View {
        if c.game == "farkle", let d = c.board?.dice {
            FarkleTray(d: d, mine: d.seat == v.mySeat, press: press)
        } else if c.game == "scopa", let b = c.board {
            felt { ScopaTable(b: b) }.frame(height: 250)
        } else if c.game == "n99", let b = c.board, b.total != nil {
            felt { N99CountView(b: b) }.frame(height: 190)
        } else {
            felt { TricksTable(c: c, center: center) }.frame(height: 200)
        }
    }
    private func felt<V: View>(@ViewBuilder _ content: () -> V) -> some View {
        content()
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(RoundedRectangle(cornerRadius: 28).fill(Look.cardsFelt(c.game)))
            .overlay(RoundedRectangle(cornerRadius: 28).stroke(Look.cardsRim(c.game), lineWidth: 3))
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

/// 99 الحركة (العدّ): المجموع كبير في النص، والسحب وآخر ورقة على الجنبين
private struct N99CountView: View {
    let b: CardsBoardInfo
    var body: some View {
        let t = b.total!
        HStack {
            VStack(spacing: 2) {
                CardBackView(w: 48)
                Text(verbatim: "\(b.stock?.count ?? 0)").font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft)
            }
            Spacer()
            VStack(spacing: 0) {
                Text(trSpoken("المجموع")).font(.system(size: fsT(13))).foregroundColor(Palette.textDim)
                Text(verbatim: "\(t.value)").font(.system(size: 58, weight: .black)).foregroundColor(t.value >= 90 ? Color(red: 1, green: 0.42, blue: 0.36) : Palette.gold)
                Text(trSpoken(t.dir == 1 ? "↻ مع عقارب الساعة" : "↺ عكس عقارب الساعة")).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft)
            }
            Spacer()
            VStack(spacing: 2) {
                if let card = b.discard?.card { CardsFace(c: card, w: 52, h: 74) }
                else { RoundedRectangle(cornerRadius: 6).stroke(Color.white.opacity(0.33), lineWidth: 1).frame(width: 52, height: 74) }
                Text(trSpoken("آخر ورقة")).font(.system(size: fsT(11))).foregroundColor(Palette.textDim)
            }
        }
        .padding(.horizontal, 16)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(b.read))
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
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(c.readLeft))
    }
}

/// سكوبا: أوراق الأرض بعرض الطاولة، والدك فوق، والمأكول لكل جهة تحت
private struct ScopaTable: View {
    let b: CardsBoardInfo
    var body: some View {
        let w: CGFloat = b.ground.count > 10 ? 42 : 46
        VStack(spacing: 6) {
            HStack {
                Text(trSpoken("الدك \(b.stock?.count ?? 0)")).font(.system(size: fsT(12), weight: .bold)).foregroundColor(Palette.goldSoft)
                    .padding(.horizontal, 8).padding(.vertical, 2).background(Capsule().fill(Color.black.opacity(0.2)))
                Spacer()
            }
            .accessibilityHidden(true)
            Spacer(minLength: 0)
            WrapRows(items: b.ground, width: w) { f in
                CardsFace(c: f, w: w, h: w * 1.42, selected: b.groundSel.contains(f.id))
            }
            .overlay { if b.ground.isEmpty { Text(trSpoken("الأرض فاضية")).font(.system(size: fsT(13))).foregroundColor(Palette.textDim) } }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText("الأرض: \(b.read)"))
            Spacer(minLength: 0)
            HStack(spacing: 6) {
                ForEach(Array(b.taken.enumerated()), id: \.offset) { _, t in
                    Text(trSpoken("\(t.name): \(t.count)\(t.scopas > 0 ? " · سكوبا \(t.scopas)" : "")")).font(.system(size: fsT(10))).foregroundColor(Palette.text)
                        .lineLimit(1).minimumScaleFactor(0.7)
                        .padding(.horizontal, 6).padding(.vertical, 2).background(Capsule().fill(Color.black.opacity(0.2)))
                }
            }
            .accessibilityHidden(true)
        }
        .padding(10)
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
    private let wood = LinearGradient(colors: [Color(red: 0.54, green: 0.35, blue: 0.17), Color(red: 0.37, green: 0.23, blue: 0.09)], startPoint: .top, endPoint: .bottom)
    private let edge = Color(red: 0.23, green: 0.14, blue: 0.05)

    var body: some View {
        let waiting = d.values.isEmpty
        // دورك وما رميت: نردك الست قدامك. دور غيرك وما رمى: الصينية فاضية
        let faces: [Int] = waiting ? (mine ? Array(repeating: 0, count: 6) : []) : (shown.count == d.values.count ? shown : d.values)
        VStack(spacing: 6) {
            Text(trSpoken(mine ? "نردك" : "نرد \(d.name)")).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Color(red: 0.95, green: 0.89, blue: 0.75))
                .accessibilityHidden(true)
            ZStack {
                RoundedRectangle(cornerRadius: 18).fill(Look.cardsFelt("farkle"))
                RoundedRectangle(cornerRadius: 18).stroke(Color.black.opacity(0.33), lineWidth: 2)
                VStack(spacing: 10) {
                    ForEach(Array(stride(from: 0, to: faces.count, by: 3)), id: \.self) { r in
                        HStack(spacing: 12) {
                            ForEach(r..<min(r + 3, faces.count), id: \.self) { i in
                                let held = i < d.held.count && d.held[i]
                                let scoring = i >= d.scoring.count || d.scoring[i]
                                DieView(value: faces[i], held: held, dim: !waiting && !rolling && !scoring && !d.farkle,
                                        tilt: rolling ? Double.random(in: -25...25) : Double((i * 37) % 13 - 6))
                                    .onTapGesture { if d.can && !waiting { press("die:\(i)") } }
                                    .accessibilityElement(children: .ignore)
                                    .accessibilityLabel(spokenText(waiting ? "نرد" : (i < d.labels.count ? d.labels[i] : "")))
                                    .accessibilityAddTraits(d.can && !waiting ? .isButton : [])
                                    .accessibilityAction { if d.can && !waiting { press("die:\(i)") } }
                            }
                        }
                    }
                }
                if d.farkle {
                    Text(trSpoken("فاركل!")).font(.system(size: 34, weight: .black)).foregroundColor(Color(red: 1, green: 0.35, blue: 0.29))
                        .padding(.horizontal, 14).background(RoundedRectangle(cornerRadius: 12).fill(Color.black.opacity(0.67))).accessibilityHidden(true)
                } else if d.hot {
                    Text(trSpoken("نرد حار!")).font(.system(size: 18, weight: .black)).foregroundColor(Color(red: 1, green: 0.69, blue: 0.23))
                        .frame(maxHeight: .infinity, alignment: .top).padding(.top, 4).accessibilityHidden(true)
                }
            }
            .frame(height: 170)
            HStack {
                HStack(spacing: 3) { ForEach(Array(d.kept.enumerated()), id: \.offset) { _, k in DieView(value: k, size: 22) } }
                Spacer()
                Text(trSpoken("الدور \(d.turnPts + d.sel)\(d.sel > 0 ? " (+\(d.sel))" : "")")).font(.system(size: fsT(15), weight: .bold))
                    .foregroundColor(Color(red: 1, green: 0.9, blue: 0.66))
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText("نقاط الدور \(d.turnPts + d.sel)\(d.sel > 0 ? "، منها المحدد \(d.sel)" : "")"))
        }
        .padding(9)
        .background(RoundedRectangle(cornerRadius: 26).fill(wood))
        .overlay(RoundedRectangle(cornerRadius: 26).stroke(edge, lineWidth: 3))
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
            RoundedRectangle(cornerRadius: size * 0.2).fill(held ? Color(red: 1, green: 0.95, blue: 0.77) : Color(red: 0.98, green: 0.97, blue: 0.94))
            RoundedRectangle(cornerRadius: size * 0.2).stroke(held ? Palette.gold : Color(red: 0.73, green: 0.70, blue: 0.64), lineWidth: held ? 3 : 1)
            GeometryReader { g in
                let inset = size * 0.16
                let r = (g.size.width - 2 * inset) * 0.11
                let span = g.size.width - 2 * inset - 2 * r
                ForEach(Array(pips.enumerated()), id: \.offset) { _, p in
                    Circle().fill(value == 1 ? Color(red: 0.75, green: 0.22, blue: 0.17) : Color(red: 0.12, green: 0.12, blue: 0.12))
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
    let onStock: () -> Void
    var body: some View {
        VStack(spacing: 4) {
            HStack(spacing: 18) {
                let can = b.stock?.can == true
                ZStack(alignment: .bottom) {
                    LonoCardView(color: .wild, value: "0", faceUp: false, highlighted: can, width: 54).accessibilityHidden(true)
                    Text(verbatim: "\(b.stock?.count ?? 0)").font(.system(size: 11, weight: .bold)).foregroundColor(.white)
                        .padding(.horizontal, 4).background(RoundedRectangle(cornerRadius: 6).fill(Color.black.opacity(0.6))).accessibilityHidden(true)
                }
                .onTapGesture { if can { onStock() } }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(b.stock?.text ?? ""))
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
            .background(Color(red: 0.04, green: 0.14, blue: 0.10).opacity(0.8))
            .accessibilityHidden(true)
    }
}
