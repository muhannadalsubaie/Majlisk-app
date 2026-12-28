import SwiftUI

// لوحة اللعبة على الطاولة (عقد التريكس، سحب وأرض الكنكان): الخادم يرسلها مع واجهة اللعبة، وكل جزء اختياري.

struct CardsBoardInfo {
    struct Step { let label: String, state: String }
    struct Mark { let card: CardsCard, by: String?, doubled: Bool; var dblBy = "" }
    struct RowInfo { let id: String, title: String, text: String, cards: [CardsCard], low: String?, high: String?, lowMine: Bool, highMine: Bool }
    struct Heap { let count: Int, can: Bool, text: String, card: CardsCard? }
    struct Progress { let value: Int, need: Int, text: String }
    /// الشايب: أوراق اللي تسحب منه (مقلوبة)
    struct Draw { let seat: Int, name: String, count: Int }
    let title: String, sub: String, tone: String
    let steps: [Step]
    let counter: String
    let marks: [Mark]
    let rows: [RowInfo]
    let stock: Heap?, discard: Heap?
    let progress: Progress?
    let read: String
    let draw: Draw?
    /// لونو: اللون المطلوب والاتجاه والعقوبة
    struct Lono { let color: String, dir: Int, penalty: Int }
    /// 99 الحركة: المجموع والاتجاه
    struct Total { let value: Int, dir: Int, lives: Int }
    /// فاركل: نرد اللي عليه الدور
    struct Dice {
        let seat: Int, name: String, values: [Int], held: [Bool], scoring: [Bool], kept: [Int]
        let turnPts: Int, sel: Int, can: Bool, farkle: Bool, hot: Bool, rolls: Int, labels: [String]
    }
    /// سكوبا: المأكول لكل جهة
    struct Taken { let name: String, count: Int, scopas: Int, text: String }
    let lono: Lono?
    let total: Total?
    let dice: Dice?
    let ground: [CardsCard]
    let groundSel: Set<Int>
    let taken: [Taken]
    /// سكوبا: آخر أكل (مين أكل، وهل سكوبا، والأوراق: ورقته أول وبعدها المأكول، ومفتاح يتغير مع كل أكلة)
    let lastCapSeat: Int?
    let lastCapScopa: Bool
    let lastCapCards: [CardsCard]
    let lastCapKey: String

    init(_ b: JSON) {
        func heap(_ o: JSON?) -> Heap? { o.map { Heap(count: $0.int("count"), can: $0.bool("can"), text: $0.str("text"), card: $0.obj("card").map { CardsCard($0) }) } }
        title = b.str("title"); sub = b.str("sub"); tone = b.str("tone")
        steps = b.objs("steps").map { Step(label: $0.str("label"), state: $0.str("state")) }
        counter = b.str("counter")
        marks = b.objs("marks").map { Mark(card: CardsCard($0.obj("card")), by: $0["by"] as? String, doubled: $0.bool("doubled"), dblBy: $0.str("dblBy")) }
        rows = b.objs("rows").map { r in
            RowInfo(id: r.str("id"), title: r.str("title"), text: r.str("text"), cards: r.objs("cards").map { CardsCard($0) },
                    low: r["low"] as? String, high: r["high"] as? String, lowMine: r.bool("lowMine"), highMine: r.bool("highMine"))
        }
        stock = heap(b.obj("stock")); discard = heap(b.obj("discard"))
        progress = b.obj("progress").map { Progress(value: $0.int("value"), need: $0.int("need"), text: $0.str("text")) }
        read = b.str("read")
        draw = b.obj("draw").map { Draw(seat: $0.int("seat"), name: $0.str("name"), count: $0.int("count")) }
        lono = b.obj("lono").map { Lono(color: $0.str("color"), dir: $0.intOrNil("dir") ?? 1, penalty: $0.int("penalty")) }
        total = b.obj("total").map { Total(value: $0.int("value"), dir: $0.intOrNil("dir") ?? 1, lives: $0.int("lives")) }
        dice = b.obj("dice").map { d in
            func bools(_ k: String) -> [Bool] { (d[k] as? [Any] ?? []).map { ($0 as? Bool) ?? (($0 as? NSNumber)?.boolValue ?? false) } }
            return Dice(seat: d.int("seat"), name: d.str("name"), values: d.ints("values"), held: bools("held"), scoring: bools("scoring"), kept: d.ints("kept"),
                        turnPts: d.int("turnPts"), sel: d.int("sel"), can: d.bool("can"), farkle: d.bool("farkle"), hot: d.bool("hot"), rolls: d.int("rolls"), labels: d.strs("labels"))
        }
        ground = b.objs("ground").map { CardsCard($0) }
        groundSel = Set(b.ints("groundSel"))
        taken = b.objs("taken").map { Taken(name: $0.str("name"), count: $0.int("count"), scopas: $0.int("scopas"), text: $0.str("text")) }
        let cap = b.obj("lastCap")
        lastCapSeat = cap?.intOrNil("seat")
        lastCapScopa = cap?.bool("scopa") ?? false
        lastCapCards = cap?.objs("cards").map { CardsCard($0) } ?? []
        lastCapKey = cap?.str("key") ?? ""
    }
}

/// لون العقد: شايب الهاص أحمر، البنات بنفسجي، الديمن ذهبي، اللطوش أزرق، التركس أخضر
func boardTone(_ tone: String) -> Color {
    switch tone {
    case "red": return Color(red: 0.90, green: 0.45, blue: 0.45)
    case "purple": return Color(red: 0.70, green: 0.62, blue: 0.86)
    case "blue": return Color(red: 0.51, green: 0.72, blue: 0.91)
    case "green": return Color(red: 0.50, green: 0.81, blue: 0.60)
    default: return Palette.gold
    }
}

/// رأس اللوحة: اسم العقد بلونه، وتحته وش تتجنب، وعقود المملكة (انلعب، الحين، باقي)
struct CardsBoardHeader: View {
    let b: CardsBoardInfo
    var body: some View {
        let tone = boardTone(b.tone)
        VStack(spacing: 3) {
            if !b.title.isEmpty {
                Text(trSpoken(b.title)).font(.system(size: fsT(18), weight: .heavy)).foregroundColor(tone).lineLimit(1).accessibilityAddTraits(.isHeader)
            }
            if !b.sub.isEmpty {
                Text(trSpoken(b.sub)).font(.system(size: fsT(12))).foregroundColor(Palette.textDim).multilineTextAlignment(.center).lineLimit(SHORT_SCREEN ? 1 : 2, reservesSpace: true).minimumScaleFactor(SHORT_SCREEN ? 0.5 : 0.8)
            }
            if !b.steps.isEmpty {
                // صف واحد (ما ينزل لسطر ثاني ويدف الطاولة)
                HStack(spacing: 4) {
                    ForEach(Array(b.steps.enumerated()), id: \.offset) { _, st in
                        let now = st.state == "now"
                        Text(trSpoken(st.state == "done" ? "✓ \(st.label)" : st.label))
                            .font(.system(size: fsT(11), weight: now ? .bold : .regular))
                            .foregroundColor(now ? Color(red: 0.1, green: 0.08, blue: 0.02) : st.state == "done" ? Palette.textDim : Palette.text)
                            .lineLimit(1).minimumScaleFactor(0.6)
                            .padding(.horizontal, 6).padding(.vertical, 2)
                            .background(Capsule().fill(now ? tone : Color.white.opacity(0.08)))
                            .opacity(st.state == "done" ? 0.6 : 1)
                    }
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText("العقود: " + b.steps.map { "\($0.label) \($0.state == "done" ? "انلعب" : $0.state == "now" ? "الحين" : "باقي")" }.joined(separator: "، ")))
            }
        }
        .frame(maxWidth: .infinity)
    }
}

/// الأوراق الخطرة في العقد: اللي ما انأكلت واضحة، واللي انأكلت باهتة وتحتها اسم اللي أكلها
struct CardsMarksRow: View {
    let b: CardsBoardInfo
    /// داخل الطاولة: أصغر عشان ما يقصها إطار الطاولة
    var small = false
    var body: some View {
        HStack(spacing: small ? 4 : 6) {
            ForEach(Array(b.marks.enumerated()), id: \.offset) { _, m in
                VStack(spacing: 1) {
                    // اللي دبّل الورقة: اسمه فوقها (السطر محجوز دايماً فالطاولة ما تتحرك)
                    Text(verbatim: m.dblBy.isEmpty ? " " : "×2 \(m.dblBy)").font(.system(size: fsT(small ? 8 : 9), weight: .bold)).foregroundColor(Palette.gold).lineLimit(1).frame(width: small ? 44 : 52)
                    CardsFace(c: m.card, w: small ? 20 : 26, h: small ? 29 : 38).opacity(m.by == nil ? 1 : 0.4)
                        // مدبلة (الكمبلكس): علامة ×2
                        .overlay(alignment: .topTrailing) {
                            if m.doubled { Text(verbatim: "×2").font(.system(size: fsT(9), weight: .bold)).foregroundColor(Color(red: 0.1, green: 0.08, blue: 0.02)).padding(.horizontal, 2).background(RoundedRectangle(cornerRadius: 4).fill(Palette.gold)) }
                        }
                    Text(trSpoken(m.by ?? " ")).font(.system(size: fsT(small ? 8 : 9))).foregroundColor(boardTone(b.tone)).lineLimit(1).frame(width: small ? 40 : 44)
                }
            }
        }
        .accessibilityHidden(true)
    }
}

/// صفوف التركس على الطاولة: كل نوع صف، والخانة الفاضية مكان الورقة اللي تنزل بعدها (ذهبية إذا معك)
struct TrixRows: View {
    let rows: [CardsBoardInfo.RowInfo]
    /// أوراق أكبر متراكبة (يبان رقم ونوع كل ورقة والأخيرة كاملة)، في الجوال القصير والطويل.
    /// المقاس من الشاشة بس (ما يتغير وقت اللعب): الجوال الطويل تكبر في المساحة الفاضية
    private let ch: CGFloat = SHORT_SCREEN ? 45 : 56 + min(11, max(0, (UIScreen.main.bounds.height - 700) / 20)).rounded(.down)
    private var cw: CGFloat { (ch * 24 / 34).rounded(.down) }
    /// المسافة بين أوراق الصف: الصف القصير جنب بعض، والطويل يتراكب على قد العرض (مع مكان الخانتين ورمز النوع)
    private func gap(_ r: CardsBoardInfo.RowInfo) -> CGFloat {
        let n = CGFloat(r.cards.count)
        if n < 2 { return 3 }
        let slots = CGFloat((r.low == nil ? 0 : 1) + (r.high == nil ? 0 : 1))
        let room = UIScreen.main.bounds.width - 16 - 22 - 6 - slots * (cw + 3)
        return min(3, ((room - cw) / (n - 1)).rounded(.down) - cw)
    }
    private func slot(_ label: String, _ mine: Bool) -> some View {
        Text(trSpoken(label)).font(.system(size: fsT(ch * 0.26))).foregroundColor(mine ? Palette.gold : Palette.textDim).lineLimit(1).minimumScaleFactor(0.6)
            .frame(width: cw, height: ch)
            .background(RoundedRectangle(cornerRadius: 6).fill(mine ? Palette.gold.opacity(0.35) : Color.white.opacity(0.06)))
            .overlay(RoundedRectangle(cornerRadius: 6).stroke(mine ? Palette.gold : Color.white.opacity(0.33), style: StrokeStyle(lineWidth: 1, dash: [3, 2])))
    }
    var body: some View {
        VStack(spacing: SHORT_SCREEN ? 4 : 5) {
            ForEach(rows, id: \.id) { r in
                let red = r.id.hasSuffix("H") || r.id.hasSuffix("D")
                HStack(spacing: 6) {
                    // رمز النوع بلونه بدل اسمه (الاسم لقارئ الشاشة)، فالعرض كله للأوراق
                    Text(verbatim: r.id.hasSuffix("S") ? "♠" : r.id.hasSuffix("H") ? "♥" : r.id.hasSuffix("D") ? "♦" : r.id.hasSuffix("C") ? "♣" : r.title)
                        .font(.system(size: fsT(16), weight: .bold)).foregroundColor(red ? Color(red: 0.94, green: 0.33, blue: 0.31) : Palette.text).lineLimit(1).frame(width: 22).frame(width: 40, alignment: .leading)
                    HStack(spacing: 3) {
                        if let low = r.low { slot(low, r.lowMine) }
                        HStack(spacing: gap(r)) {
                            ForEach(Array(r.cards.enumerated()), id: \.offset) { _, f in CardsFace(c: f, w: cw, h: ch) }
                        }
                        if let high = r.high { slot(high, r.highMine) }
                    }
                    .frame(maxWidth: .infinity)
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(r.text))
            }
        }
        .padding(.horizontal, 8).padding(.vertical, 6)
    }
}

/// ورقة الكومة (السحب والأرض): أصغر في الجوال القصير عشان التنزيلات يبقى لها مكان
private let HEAP_W: CGFloat = SHORT_SCREEN ? 32 : 40
private let HEAP_H: CGFloat = SHORT_SCREEN ? 46 : 58

/// ظهر الورقة (كومة السحب)
private struct CardBack: View {
    var body: some View {
        RoundedRectangle(cornerRadius: 7)
            .fill(LinearGradient(colors: [Color(red: 0.48, green: 0.18, blue: 0.18), Color(red: 0.29, green: 0.10, blue: 0.10)], startPoint: .topLeading, endPoint: .bottomTrailing))
            .overlay(RoundedRectangle(cornerRadius: 7).stroke(Color(red: 0.91, green: 0.84, blue: 0.65), lineWidth: 2))
            .frame(width: HEAP_W, height: HEAP_H)
    }
}

/// الكنكان: كومة السحب (مقلوبة) وكومة الأرض (آخر ورقة مكشوفة)، وتنضغط إذا تقدر تسحب منها
struct KonkanHeaps: View {
    let stock: CardsBoardInfo.Heap?, discard: CardsBoardInfo.Heap?
    let onStock: () -> Void, onDiscard: () -> Void
    var body: some View {
        HStack(spacing: 28) {
            if let st = stock {
                Button(action: onStock) {
                    VStack(spacing: 2) {
                        ZStack { CardBack(); CardBack().offset(x: 3, y: 3) }
                        Text(trSpoken("السحب \(st.count)")).font(.system(size: fsT(10))).foregroundColor(Palette.textDim)
                    }
                    .padding(4)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(st.can ? Palette.gold : .clear, lineWidth: 2))
                }
                .buttonStyle(.plain).disabled(!st.can)
                .accessibilityElement(children: .ignore).accessibilityLabel(spokenText(st.text)).accessibilityAddTraits(st.can ? .isButton : [])
            }
            if let d = discard {
                Button(action: onDiscard) {
                    VStack(spacing: 2) {
                        if let card = d.card { CardsFace(c: card, w: HEAP_W, h: HEAP_H) }
                        else { RoundedRectangle(cornerRadius: 7).stroke(Color.white.opacity(0.33), lineWidth: 1).frame(width: HEAP_W, height: HEAP_H) }
                        Text(trSpoken("الأرض \(d.count)")).font(.system(size: fsT(10))).foregroundColor(Palette.textDim)
                    }
                    .padding(4)
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(d.can ? Palette.gold : .clear, lineWidth: 2))
                }
                .buttonStyle(.plain).disabled(!d.can)
                .accessibilityElement(children: .ignore).accessibilityLabel(spokenText(d.text)).accessibilityAddTraits(d.can ? .isButton : [])
            }
        }
    }
}

/// شريط الفتح في الكنكان: مجموع تنزيلك من الـ51 (يصير أخضر لما يكمل)
struct KonkanProgress: View {
    let p: CardsBoardInfo.Progress
    var body: some View {
        let done = p.value >= p.need
        let frac = min(1, max(0, CGFloat(p.value) / CGFloat(max(p.need, 1))))
        let color = done ? Color(red: 0.50, green: 0.81, blue: 0.60) : Palette.gold
        VStack(alignment: .leading, spacing: 3) {
            Text(trSpoken(p.text)).font(.system(size: fsT(12))).foregroundColor(done ? color : Palette.goldSoft).lineLimit(SHORT_SCREEN ? 1 : 2, reservesSpace: true).minimumScaleFactor(SHORT_SCREEN ? 0.6 : 0.8)
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.13))
                    Capsule().fill(color).frame(width: g.size.width * frac)
                }
            }
            .frame(height: 6)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(p.text))
    }
}


/// مكان صف السحب في الشايب بنفس طوله (مخفي): يحجز المكان طول اللعب
struct ShayebDrawSlot: View {
    var body: some View {
        VStack(spacing: 3) {
            Text(verbatim: " ").font(.system(size: fsT(12), weight: .bold))
            Color.clear.frame(height: 38)
        }
        .frame(maxWidth: .infinity)
    }
}

/// الشايب: أوراق اللي تسحب منه مقلوبة صغيرة فوق الطاولة. تضغط وحدة: تنقلب (3D) وتنزل لأوراقك وتنرسل الحركة.
/// قارئ الشاشة: عنصر واحد «اسحب من فلان»، والإجراءات «كرت 1، كرت 2…».
struct ShayebDrawRow: View {
    let d: CardsBoardInfo.Draw
    let onPick: (Int) -> Void
    @State private var picked: Int?
    private func pick(_ i: Int) {
        guard picked == nil else { return }
        // صوت السحب على طول وقت الضغط (ما ينعاد لما يوصل رد الخادم)
        Sounds.shared.cardsFx(["c-draw"], won: nil); Sounds.shared.markLocal("cards")
        withAnimation(.easeIn(duration: 0.3)) { picked = i }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.32) { onPick(i); picked = nil }
    }
    var body: some View {
        VStack(spacing: 3) {
            Text(trSpoken("اسحب من \(d.name)")).font(.system(size: fsT(12), weight: .bold)).foregroundColor(Palette.goldSoft)
            HStack(spacing: d.count > 9 ? -8 : 4) {
                ForEach(0..<d.count, id: \.self) { i in
                    let on = picked == i
                    RoundedRectangle(cornerRadius: 5)
                        .fill(LinearGradient(colors: [Color(red: 0.48, green: 0.18, blue: 0.18), Color(red: 0.29, green: 0.10, blue: 0.10)], startPoint: .topLeading, endPoint: .bottomTrailing))
                        .overlay(RoundedRectangle(cornerRadius: 5).stroke(on ? Palette.gold : Color(red: 0.91, green: 0.84, blue: 0.65), lineWidth: 1.5))
                        .frame(width: 26, height: 38)
                        .rotation3DEffect(.degrees(on ? 180 : 0), axis: (x: 0, y: 1, z: 0), perspective: 0.6)
                        .scaleEffect(on ? 1.25 : 1)
                        .offset(y: on ? 60 : 0)
                        .onTapGesture { pick(i) }
                }
            }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("اسحب من \(d.name): معه \(d.count) \(d.count == 1 ? "ورقة" : "أوراق") مقلوبة. اختر كرت من الإجراءات"))
        .accessibilityActions {
            ForEach(0..<d.count, id: \.self) { i in Button(tr("كرت \(i + 1)")) { pick(i) } }
        }
    }
}
