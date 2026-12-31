import SwiftUI

/// الشطرنج: ٦٤ مربع (الصف ٠ = الصف 1 جهة الأبيض)، والقطعة «wK» = ملك أبيض. color: لونك (nil مشاهد)
struct ChessView {
    struct Move { let from: Int, to: Int, promo: String?, id: String }
    let board: [String?]
    let color: Int?
    let moves: [Move]
    let lastFrom: Int?, lastTo: Int?
    let check: Int?
    let side: Int
    let taken: [[String]]
    init(_ o: JSON) {
        let b = o["board"] as? [Any] ?? []
        board = (0..<64).map { i in i < b.count ? (b[i] as? String) : nil }
        color = o.intOrNil("color")
        moves = o.objs("moves").map { Move(from: $0.int("from"), to: $0.int("to"), promo: $0.strOrNil("promo"), id: $0.str("id")) }
        let last = o.obj("last")
        lastFrom = last?.intOrNil("from"); lastTo = last?.intOrNil("to")
        check = o.intOrNil("check")
        side = o.int("side")
        let t = o["taken"] as? [[String]] ?? [[], []]
        taken = t.count == 2 ? t : [[], []]
    }
}

private let FILES = ["أ", "ب", "ج", "د", "هـ", "و", "ز", "ح"]
/// اسم الحرف مكتوب لقارئ الشاشة (الحرف لحاله ينقرأ غلط): «باء 1». الحروف نفسها تبان على طرف اللوحة بس
private let FILE_NAMES = ["ألف", "باء", "جيم", "دال", "هاء", "واو", "زاي", "حاء"]
func chessSq(_ i: Int) -> String { "\(FILE_NAMES[i % 8]) \(i / 8 + 1)" }
private let PIECE = ["K": "ملك", "Q": "وزير", "R": "قلعة", "B": "فيل", "N": "حصان", "P": "جندي"]
/// الرموز المصمتة لكل القطع، ونلونها أبيض أو أسود (والـ \u{FE0E} يمنع الجوال يرسمها إيموجي)
/// «حصان أبيض»، و«قلعة بيضاء» (مؤنثة)
private func pieceName(_ p: String) -> String {
    let t = String(p.dropFirst()), fem = t == "R"
    return "\(PIECE[t] ?? "") \(p.hasPrefix("w") ? (fem ? "بيضاء" : "أبيض") : (fem ? "سوداء" : "أسود"))"
}

/// الجوال القصير (مثل SE): ما فيه مساحة لصف الدردشة تحت الطاولة
let SHORT_SCREEN = max(UIScreen.main.bounds.width, UIScreen.main.bounds.height) < 700

/// سؤال «تبغى تستسلم؟» (زره تحت الرقعة في المنتصف)
final class ChessAsk: ObservableObject {
    static let shared = ChessAsk()
    @Published var resign = false
}

/// الشطرنج: لوحة بمنظور مايل (ثلاثي)، والقطع لها ظل ولمعة، والقطعة تنرفع وتنزل وهي تتحرك.
/// اللمس: اضغط قطعتك ثم المربع. VoiceOver: كل مربع زر (اسمه بحروف عربية ووش عليه)، تختار وتنقل بنفس الطريقة.
struct ChessBoardView: View {
    let v: TableView
    let c: CardsView
    let ch: ChessView
    @ObservedObject var conn: TableConnection
    let isOwner: Bool
    @State private var selected: Int?
    @State private var promo: [ChessView.Move] = []
    @ObservedObject private var ask = ChessAsk.shared
    /// الجوال القصير: الشريطين أنحف، فالرقعة تاخذ أكبر مساحة
    private let stripH: CGFloat = SHORT_SCREEN ? 34 : 44
    /// حركة القطعة الأخيرة: 0 = لسا في مكانها القديم (مرفوعة)، 1 = نزلت في مكانها الجديد
    @State private var anim: CGFloat = 1

    private var flip: Bool { ch.color == 1 }
    private var sel: Int? { selected.flatMap { s in ch.moves.contains { $0.from == s } ? s : nil } }
    private var targets: Set<Int> { sel.map { s in Set(ch.moves.filter { $0.from == s }.map(\.to)) } ?? [] }

    private func send(_ m: ChessView.Move) {
        if UIAccessibility.isVoiceOverRunning { Announcer.interruptNextEvents() }
        conn.send(["type": "cards", "action": ["op": "button", "id": m.id]])
        selected = nil
    }
    private func tap(_ sq: Int) {
        let p = ch.board[sq]
        promo = []
        if let s = sel, targets.contains(sq) {
            let opts = ch.moves.filter { $0.from == s && $0.to == sq }
            if opts.count > 1 { promo = opts } else if let m = opts.first { send(m) }
        } else if ch.moves.contains(where: { $0.from == sq }) {
            selected = sq
            var seen = Set<Int>(); let to = ch.moves.filter { $0.from == sq && seen.insert($0.to).inserted }.map { chessSq($0.to) }
            Announcer.announceNow("اخترت \(pieceName(p ?? "")) \(chessSq(sq))، اسحب لفوق أو لتحت واختار المكان: \(to.joined(separator: "، "))")
        } else if sel != nil { selected = nil; Announcer.announceNow("لغيت الاختيار") }
        else if !c.myTurn { Announcer.announceNow("ليس دورك") }
        else if let p { Announcer.announceNow("\(pieceName(p))، ما يقدر يتحرك") }
    }
    /// المربع في الشاشة (عمود، صف): الأبيض تحت، أو الأسود لو أنت أسود
    private func pos(_ sq: Int) -> (Int, Int) { let r = sq / 8, f = sq % 8; return flip ? (7 - f, r) : (f, 7 - r) }

    var body: some View {
        // كل شي مكانه ثابت: شريط الخصم، الرقعة، شريطك، الأزرار. والمقاسات من المساحة الموجودة:
        // الرقعة بعرض الشاشة كامل، ومربعاتها تطول لين تملأ المساحة بين الشريطين،
        // والاستسلام في لوحة الأزرار آخر الشاشة (مثل كل الألعاب)
        GeometryReader { area in
        let mine = ch.color ?? 0
        let gap: CGFloat = SHORT_SCREEN ? 4 : 8
        // المربع: يطول لين مرة ونص تقريباً، ولو الطول ما يكفي يقصر شوي ثم تصغر الرقعة كلها
        let full: CGFloat = (area.size.width - 12) / 8
        let room: CGFloat = (area.size.height - stripH * 2 - ButtonsBar<EmptyView>.height - gap * 5 - 6) / 8
        let cellH: CGFloat = max(18, min(room, full * 1.4))
        let cellW: CGFloat = max(16, min(full, cellH / 0.85))
        // حجم الحجار: يكبر مع طول المربع، ورأس الملك ما يغطي شريط اللاعب
        let unit: CGFloat = min(cellH * (cellH > cellW ? 0.94 : 1), cellW * 1.24)
        VStack(spacing: gap) {
            Spacer(minLength: 0)
            ChessStrip(v: v, c: c, ch: ch, color: 1 - mine, h: stripH)
            // رقعة مسطحة بإطار أسود لامع ومربعات رخام أبيض وأسود
            ZStack(alignment: .topLeading) {
                    // الرخام: لون كل مربع مع تدرج خفيف وعروق رفيعة
                    Canvas { ctx, size in
                        let cs = size.width / 8, hs = size.height / 8
                        for row in 0..<8 { for col in 0..<8 {
                            let sq = flip ? row * 8 + (7 - col) : (7 - row) * 8 + col
                            let light = (sq / 8 + sq % 8) % 2 == 1
                            let r = CGRect(x: CGFloat(col) * cs, y: CGFloat(row) * hs, width: cs, height: hs)
                            let g = light ? [Color(red: 0.97, green: 0.97, blue: 0.95), Color(red: 0.89, green: 0.88, blue: 0.85)]
                                          : [Color(red: 0.25, green: 0.25, blue: 0.26), Color(red: 0.11, green: 0.11, blue: 0.12)]
                            ctx.fill(Path(r), with: .linearGradient(Gradient(colors: g), startPoint: r.origin, endPoint: CGPoint(x: r.maxX, y: r.maxY)))
                            let grain = light ? Color(red: 0.43, green: 0.43, blue: 0.45).opacity(0.12) : Color.white.opacity(0.11)
                            for k in 0..<5 {
                                let seed = CGFloat((sq * 37 + k * 11) % 17)
                                let y0 = r.minY + hs * (0.12 + CGFloat(k) * 0.19) + seed * 0.2
                                var line = Path(); line.move(to: CGPoint(x: r.minX, y: y0)); line.addLine(to: CGPoint(x: r.maxX, y: y0 + cs * (seed - 8) / 160))
                                ctx.stroke(line, with: .color(grain), lineWidth: 0.4 + CGFloat(Int(seed) % 3) * 0.2)
                            }
                        } }
                    }
                    .accessibilityHidden(true)
                    // المربعات (وهي اللي تنضغط ويقرأها VoiceOver)
                    VStack(spacing: 0) {
                        ForEach(0..<8, id: \.self) { row in
                            HStack(spacing: 0) {
                                ForEach(0..<8, id: \.self) { col in
                                    square(row: row, col: col, w: cellW, h: cellH).accessibilitySortPriority(Double(64 - (row * 8 + col)))
                                }
                            }
                        }
                    }
                    // مجموعة وحدة مرتبة: صف صف من فوق، ومربع مربع، فـ VoiceOver ما ينط بين الصفوف ولا يطلع للميكروفون
                    .accessibilityElement(children: .contain)
                    // القطع فوق المربعات (للعين بس)
                    ForEach(0..<64, id: \.self) { sq in
                        if let p = ch.board[sq] { piece(p, sq: sq, w: cellW, h: cellH, unit: unit).zIndex(Double(pos(sq).1) + (sq == ch.lastTo && anim < 1 ? 10 : 0)) }
                    }
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
            .frame(width: cellW * 8, height: cellH * 8)
            .padding(3)
            .background(LinearGradient(colors: [Color(red: 0.18, green: 0.18, blue: 0.19), Color(red: 0.06, green: 0.06, blue: 0.07), Color(red: 0.13, green: 0.13, blue: 0.14)], startPoint: .topLeading, endPoint: .bottomTrailing).shadow(color: .black.opacity(0.5), radius: 12, y: 8))
            .environment(\.layoutDirection, .leftToRight)
            // رأس القطعة العالية يطلع شوي فوق الصف الأول
            .zIndex(1)
            ChessStrip(v: v, c: c, ch: ch, color: mine, h: stripH)
            Spacer(minLength: 0)
            // مكانه محجوز دائماً، فما يتحرك شي
            // الاستسلام في المنتصف بالضبط، وعرض التعادل (أو قبوله ورفضه) على جنبيه
            ButtonsBar(wide: false) { if !promo.isEmpty { promoBar } else { HStack(spacing: 6) {
                HStack(spacing: 0) { drawButton("drawYes", primary: true) }.frame(maxWidth: .infinity)
                if c.buttons.contains(where: { $0.id == "resign" }) { SmallButton("استسلام") { ask.resign = true } }
                if c.over && isOwner { NewMatchButton(label: "مباراة جديدة", v: v, conn: conn, small: true) }
                HStack(spacing: 0) { drawButton("draw"); drawButton("drawNo") }.frame(maxWidth: .infinity)
            } } }
        }
        .frame(width: area.size.width, height: area.size.height)
        }
        .padding(.horizontal, -16)
        .onChange(of: "\(ch.lastFrom ?? -1)-\(ch.lastTo ?? -1)") { _ in
            guard ch.lastTo != nil else { return }
            anim = 0
            withAnimation(.easeInOut(duration: 0.42)) { anim = 1 }
        }
        .onChange(of: c.myTurn) { t in if !t { promo = [] } }
        .alert(isPresented: $ask.resign) {
            Alert(title: Text(trSpoken("تبغى تستسلم؟")),
                  primaryButton: .destructive(Text(trSpoken("نعم، أستسلم"))) { conn.send(["type": "cards", "action": ["op": "button", "id": "resign"]]) },
                  secondaryButton: .cancel(Text(trSpoken("لا"))))
        }
    }

    /// الترقية: تختار القطعة من لوحة الأزرار تحت
    private var promoBar: some View {
        let items: [(String, () -> Void)] = ["Q", "R", "B", "N"].compactMap { t in
            promo.first { $0.promo == t }.map { m in (PIECE[t] ?? "", { promo = []; send(m) }) }
        }
        return BarChoices("الجندي يترقى إلى", items)
    }

    /// زر من أزرار التعادل (يطلع بس لو الخادم أرسله)
    @ViewBuilder private func drawButton(_ id: String, primary: Bool = false) -> some View {
        if let b = c.buttons.first(where: { $0.id == id }) {
            SmallButton(b.label, primary: primary) { conn.send(["type": "cards", "action": ["op": "button", "id": id]]) }
        }
    }

    @ViewBuilder private func square(row: Int, col: Int, w: CGFloat, h: CGFloat) -> some View {
        let cell = min(w, h)
        let sq = flip ? row * 8 + (7 - col) : (7 - row) * 8 + col
        let light = (sq / 8 + sq % 8) % 2 == 1
        let p = ch.board[sq]
        let isLast = sq == ch.lastFrom || sq == ch.lastTo
        let canMove = ch.moves.contains { $0.from == sq }
        let state = [sq == sel ? "محدد، الأماكن في الإجراءات: اسحب لفوق أو لتحت" : nil,
                     targets.contains(sq) ? (p != nil ? "تقدر تاخذه" : "تقدر تنقل هنا") : nil,
                     sq != sel && canMove ? "تقدر تحركه" : nil,
                     sq == ch.check ? "مكشوف" : nil,
                     isLast ? "آخر نقلة" : nil].compactMap { $0 }.joined(separator: "، ")
        // القطعة المحددة: كل مكان تقدر تروح له إجراء (VoiceOver: اسحب لفوق أو لتحت)
        let actions = sq == sel ? ch.moves.filter { $0.from == sq } : []
        let coord = light ? Color(red: 0.23, green: 0.23, blue: 0.24) : Color(red: 0.95, green: 0.95, blue: 0.93)
        Button { tap(sq) } label: {
            ZStack {
                if sq == sel { Color(red: 0.18, green: 0.49, blue: 0.20).opacity(0.48) }
                else if isLast { (light ? Color(red: 0.79, green: 0.83, blue: 0.35).opacity(0.40) : Color(red: 0.69, green: 0.72, blue: 0.22).opacity(0.44)) }
                else { Color.clear }
                if sq == ch.check { RadialGradient(colors: [Color(red: 1, green: 0.16, blue: 0.10).opacity(0.9), Color(red: 0.83, green: 0.18, blue: 0.18).opacity(0.5), .clear], center: .center, startRadius: 0, endRadius: cell * 0.6) }
                if targets.contains(sq) {
                    if p == nil { Circle().fill(light ? Color.black.opacity(0.33) : Color.white.opacity(0.4)).frame(width: cell * 0.3, height: cell * 0.3) }
                    else { Circle().stroke(light ? Color.black.opacity(0.4) : Color.white.opacity(0.5), lineWidth: cell * 0.08).padding(cell * 0.04).frame(width: cell, height: cell) }
                }
                if row == 7 { Text(verbatim: FILES[sq % 8]).font(.system(size: 10, weight: .bold)).foregroundColor(coord).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing).padding(.trailing, 2) }
                if col == 0 { Text(verbatim: "\(sq / 8 + 1)").font(.system(size: 10, weight: .bold)).foregroundColor(coord).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).padding(.leading, 2) }
            }
            .frame(width: w, height: h)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText("\(chessSq(sq))، \(light ? "فاتح" : "غامق")، \(p.map(pieceName) ?? "فاضي")"))
        .accessibilityValue(spokenText(state))
        .accessibilityActions {
            ForEach(actions, id: \.id) { m in
                let cap = ch.board[m.to].map { "، تاخذ \(PIECE[String($0.dropFirst())] ?? "")" } ?? ""
                let pr = m.promo.map { "، يترقى \(PIECE[$0] ?? "")" } ?? ""
                Button { send(m) } label: { spokenText("روح \(chessSq(m.to))\(cap)\(pr)") }
            }
        }
    }

    @ViewBuilder private func piece(_ p: String, sq: Int, w: CGFloat, h: CGFloat, unit: CGFloat) -> some View {
        let (cx, cy) = pos(sq)
        let moving = sq == ch.lastTo && ch.lastFrom != nil && anim < 1
        let from = ch.lastFrom.map(pos) ?? (cx, cy)
        // المتحركة: تبدأ من مكانها القديم مرفوعة وتنزل في مكانها الجديد
        let dx = moving ? CGFloat(from.0 - cx) * w * (1 - anim) : 0
        let dy = moving ? CGFloat(from.1 - cy) * h * (1 - anim) - w * 0.3 * (1 - anim) : 0
        ChessPieceView(p: p, size: unit, lift: moving ? 1 - anim : 0)
            .scaleEffect(moving ? 1 + 0.15 * (1 - anim) : 1)
            .frame(width: w, height: h, alignment: .bottom)
            .offset(x: CGFloat(cx) * w + dx, y: CGFloat(cy) * h + dy)
    }

}

/// قطعة شطرنج واقعية: صورة المجسّم ثلاثي الأبعاد (طقم شطرنج Poly Haven، رخصة CC0) بإضاءة حقيقية،
/// وتحتها ظل بيضاوي على المربع (يكبر ويخف لما تنرفع القطعة وهي تتحرك).
/// الأسود لامع وله حد فاتح عشان يبان على المربع الأسود، والأبيض له حد غامق. القطعة العالية يطلع رأسها فوق مربعها
private let PIECE_H: [Character: CGFloat] = ["K": 1.26, "Q": 1.21, "B": 1.13, "N": 1.05, "R": 1.01, "P": 0.95]
/// عرض القطعة المأخوذة من ارتفاعها
private let LOST_W: CGFloat = 0.7
struct ChessPieceView: View {
    let p: String
    let size: CGFloat
    let lift: CGFloat
    /// الصور تنحمّل مرة وحدة
    private static var cache: [String: UIImage] = [:]
    private static func image(_ p: String) -> UIImage? {
        let name = "chess_\(p.prefix(1))\(p.dropFirst().lowercased())"
        if let i = cache[name] { return i }
        let i = mediaImage(name)
        cache[name] = i
        return i
    }
    var body: some View {
        ZStack(alignment: .bottom) {
            Ellipse()
                .fill(RadialGradient(colors: [Color.black.opacity(0.6 - lift * 0.2), .clear], center: .center, startRadius: 0, endRadius: size * 0.36))
                .frame(width: size * (0.72 + lift * 0.12), height: size * (0.17 + lift * 0.04))
                .offset(y: lift * size * 0.3)
            if let img = ChessPieceView.image(p) {
                Image(uiImage: img).resizable().interpolation(.high).scaledToFit().frame(height: size * (PIECE_H[p.last ?? "P"] ?? 1))
                    .offset(y: -size * 0.01)
            }
        }
        .frame(width: size, height: size, alignment: .bottom)
    }
}

/// الوقت للقراءة: «9 دقيقة و12 ثانية»
private func spokenTime(_ t: Double) -> String {
    let sec = Int(max(0, t).rounded(.up)), m = sec / 60, r = sec % 60
    return m == 0 ? "\(r) ثانية" : r == 0 ? "\(m) دقيقة" : "\(m) دقيقة و\(r) ثانية"
}
private func clockText(_ t: Double) -> String { let sec = Int(max(0, t).rounded(.up)); return String(format: "%d:%02d", sec / 60, sec % 60) }

/// شريط اللاعب فوق الرقعة أو تحتها: اسمه ونقاطه، والقطع اللي أخذها، وساعته (تعد تنازلياً من لحظة وصول الحالة).
/// VoiceOver: الشريط كله عنصر واحد، وينبهك لما يبقى لك دقيقة، ثم ٣٠ ثانية، ثم ١٠ ثواني.
struct ChessStrip: View {
    let v: TableView
    let c: CardsView
    let ch: ChessView
    let color: Int
    let h: CGFloat
    @State private var warned: Set<Int> = []

    private var clocks: Bool { v.chessMins > 0 && v.chessLeft.count == 2 }
    private var lost: [String] { ch.taken[1 - color] }
    private func left(_ now: Date) -> Double { clocks ? max(0, v.chessLeft[color] - (v.chessSide == color ? now.timeIntervalSince(v.chessAt) : 0)) : 0 }

    var body: some View {
        if clocks { TimelineView(.periodic(from: .now, by: 0.25)) { t in strip(left(t.date)).onChange(of: Int(left(t.date).rounded(.up))) { warn($0) } } }
        else { strip(nil) }
    }

    private func strip(_ time: Double?) -> some View {
        let s = c.scores[safe: color] ?? ("", 0)
        let turn = ch.side == color && !c.over
        let running = v.chessSide == color
        let who = color == 0 ? "الأبيض" : "الأسود", other = color == 0 ? "الأسود" : "الأبيض"
        let said = lost.isEmpty ? "ما أخذ شي" : "أخذ من \(other): \(lost.map { PIECE[$0] ?? "" }.joined(separator: "، "))"
        let clock = time.map { "، \(ch.color == color ? "وقتك" : "وقت \(who)") \(spokenTime($0))\(v.chessSide == nil ? "، الساعة واقفة" : "")" } ?? ""
        return HStack(spacing: 8) {
            Text(trSpoken(s.0)).font(.system(size: 14, weight: .bold)).foregroundColor(turn ? Palette.gold : Palette.text)
                .lineLimit(1).minimumScaleFactor(0.6).frame(maxWidth: 140, alignment: .leading)
            Text(verbatim: "\(s.1)").font(.system(size: 16, weight: .bold)).foregroundColor(Palette.gold).lineLimit(1).frame(width: 26)
            // القطع اللي أخذها: مكانها ثابت، وكل ما كثرت تصغر (ولو صغرت كثير تصير سطرين)، فما يتحرك شي
            GeometryReader { g in
                let n = max(lost.count, 1), half = (n + 1) / 2
                let one: CGFloat = min(21, g.size.width / CGFloat(n) / LOST_W)
                let two: CGFloat = min((h - 8) / 2 / 1.1, g.size.width / CGFloat(half) / LOST_W)
                let lines = one >= two ? [lost] : [Array(lost.prefix(half)), Array(lost.dropFirst(half))]
                let size = max(1, max(one, two))
                VStack(spacing: 0) {
                    ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                        HStack(spacing: 0) {
                            ForEach(Array(line.enumerated()), id: \.offset) { _, t in
                                ChessPieceView(p: (color == 0 ? "b" : "w") + t, size: size, lift: 0)
                                    .frame(width: size * LOST_W, height: size * (one >= two ? 1 : 1.1), alignment: .bottom)
                            }
                        }
                    }
                }
                .frame(width: g.size.width, height: g.size.height)
            }
            if let time {
                Text(verbatim: clockText(time)).font(.system(size: 19, weight: .bold).monospacedDigit())
                    .foregroundColor(running && time <= 10 && time > 0 ? Color(red: 1, green: 0.42, blue: 0.35) : running ? Palette.gold : Palette.text)
                    .lineLimit(1).frame(width: 66)
            }
        }
        .padding(.horizontal, 12)
        .frame(maxWidth: 560).frame(height: h)
        .background(RoundedRectangle(cornerRadius: 12).fill(turn ? Palette.gold.opacity(0.14) : Color.black.opacity(0.28)))
        // إطار ذهبي على المستطيل كامل لصاحب الدور: ينرسم من داخل المستطيل ومقاسه ثابت، فما يتحرك شي
        .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(turn ? Palette.gold : Color.white.opacity(0.2), lineWidth: turn ? 3 : 1))
        .padding(.horizontal, 8)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(s.0)، النقاط \(s.1)، \(said)\(clock)"))
    }

    /// التنبيهات لساعتك بس، مرة وحدة لكل حد
    private func warn(_ sec: Int) {
        guard ch.color == color, v.chessSide == color, sec >= 0 else { return }
        if sec > 60 { if !warned.isEmpty { warned = [] }; return }
        guard let mark = [10, 30, 60].first(where: { sec <= $0 && !warned.contains($0) && sec > $0 - 5 }) else { return }
        warned.insert(mark)
        Announcer.announce(mark == 60 ? "باقي لك دقيقة" : "باقي لك \(mark) ثانية")
    }
}
