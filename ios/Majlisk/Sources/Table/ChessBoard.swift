import SwiftUI

/// الشطرنج: ٦٤ مربع (الصف ٠ = الصف 1 جهة الأبيض)، والقطعة «wK» = ملك أبيض. color: لونك (nil مشاهد)
struct ChessView {
    struct Move { let from: Int, to: Int, promo: String?, id: String }
    var board: [String?]
    let color: Int?
    var moves: [Move]
    var lastFrom: Int?, lastTo: Int?
    var check: Int?
    var side: Int
    var taken: [[String]]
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

    /// التبييت: الملك ينتقل مربعين
    func isCastle(_ m: Move) -> Bool { board[m.from]?.hasSuffix("K") == true && abs(m.to - m.from) == 2 }
    /// الأخذ بالتجاوز: الجندي يغيّر عموده لمربع فاضي
    private func isPassant(_ m: Move) -> Bool { board[m.from]?.hasSuffix("P") == true && m.from % 8 != m.to % 8 && board[m.to] == nil }
    func isCapture(_ m: Move) -> Bool { board[m.to] != nil || isPassant(m) }

    /// اللوحة بعد حركتك (نفس play في الخادم)
    func after(_ m: Move) -> ChessView {
        guard let p = board[m.from] else { return self }
        var out = self
        if isPassant(m) { out.board[m.from / 8 * 8 + m.to % 8] = nil }
        out.board[m.to] = m.promo.map { "\(p.prefix(1))\($0)" } ?? p
        out.board[m.from] = nil
        if isCastle(m) { let r = ChessView.castleRook(m.from, m.to); out.board[r.to] = out.board[r.from]; out.board[r.from] = nil }
        // القطع المأخوذة: الناقص من كل لون عن البداية
        let b = out.board
        out.taken = ["w", "b"].map { (col: String) -> [String] in
            ChessView.start.flatMap { (s: (String, Int)) -> [String] in
                let have = b.filter { $0 == col + s.0 }.count
                return Array(repeating: s.0, count: max(0, s.1 - have))
            }
        }
        out.moves = []; out.lastFrom = m.from; out.lastTo = m.to; out.check = nil; out.side = 1 - side
        return out
    }
    private static let start: [(String, Int)] = [("Q", 1), ("R", 2), ("B", 2), ("N", 2), ("P", 8)]
    static let value = ["P": 1, "N": 3, "B": 3, "R": 5, "Q": 9]
    /// قلعة التبييت: من وين لوين
    static func castleRook(_ from: Int, _ to: Int) -> (from: Int, to: Int) { to > from ? (to + 1, to - 1) : (to - 2, to + 1) }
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

/// الشطرنج: مربعات متساوية وكل قطعة داخل مربعها، والقطعة تمشي وقت الضغط بحركة سريعة.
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
    /// نقلة ما تنعاد حركتها: اللي كانت وقت فتح الطاولة، أو اللي رجعنا لها لأن الخادم رفض حركتك
    @State private var quiet: String?
    @State private var cur: String?
    @State private var prev: String?
    private var lastKey: String { "\(ch.lastFrom ?? -1)-\(ch.lastTo ?? -1)" }
    /// القطع اللي تتحرك: مكانها الجديد ← مكانها القديم (وفي التبييت القلعة معها)
    private var slides: [Int: Int] {
        guard let f = ch.lastFrom, let t = ch.lastTo, let cur, lastKey != quiet, !(lastKey == prev && lastKey != cur) else { return [:] }
        if ch.board[t]?.hasSuffix("K") == true, f / 8 == t / 8, abs(t - f) == 2 { let r = ChessView.castleRook(f, t); return [t: f, r.to: r.from] }
        return [t: f]
    }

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
        // الرقعة بعرض الشاشة كامل بمربعات متساوية في نص المساحة بين الشريطين،
        // والاستسلام في لوحة الأزرار آخر الشاشة (مثل كل الألعاب)
        GeometryReader { area in
        let mine = ch.color ?? 0
        let gap: CGFloat = SHORT_SCREEN ? 4 : 8
        // boxH المساحة بين الشريطين (لكل صف)، والمربع متساوي: يصغر بس لو الطول ما يكفي
        let full: CGFloat = (area.size.width - 12) / 8
        let room: CGFloat = (area.size.height - stripH * 2 - ButtonsBar<EmptyView>.height - gap * 5 - 6) / 8
        let boxH: CGFloat = max(18, min(room, full * 1.4))
        let cell: CGFloat = min(full, boxH)
        let slides = self.slides
        VStack(spacing: gap) {
            Spacer(minLength: 0)
            ChessStrip(v: v, c: c, ch: ch, color: 1 - mine, h: stripH)
            // رقعة مسطحة بإطار أسود لامع ومربعات فاتحة وغامقة
            ZStack(alignment: .topLeading) {
                    // لون كل مربع مع تدرج خفيف
                    Canvas { ctx, size in
                        let cs = size.width / 8, hs = size.height / 8
                        for row in 0..<8 { for col in 0..<8 {
                            let sq = flip ? row * 8 + (7 - col) : (7 - row) * 8 + col
                            let light = (sq / 8 + sq % 8) % 2 == 1
                            let r = CGRect(x: CGFloat(col) * cs, y: CGFloat(row) * hs, width: cs, height: hs)
                            let g = light ? [Color(red: 0.97, green: 0.97, blue: 0.95), Color(red: 0.89, green: 0.88, blue: 0.85)]
                                          : [Color(red: 0.29, green: 0.29, blue: 0.30), Color(red: 0.165, green: 0.165, blue: 0.173)]
                            ctx.fill(Path(r), with: .linearGradient(Gradient(colors: g), startPoint: r.origin, endPoint: CGPoint(x: r.maxX, y: r.maxY)))
                        } }
                    }
                    .accessibilityHidden(true)
                    // المربعات (وهي اللي تنضغط ويقرأها VoiceOver)
                    VStack(spacing: 0) {
                        ForEach(0..<8, id: \.self) { row in
                            HStack(spacing: 0) {
                                ForEach(0..<8, id: \.self) { col in
                                    square(row: row, col: col, w: cell, h: cell).accessibilitySortPriority(Double(64 - (row * 8 + col)))
                                }
                            }
                        }
                    }
                    // مجموعة وحدة مرتبة: صف صف من فوق، ومربع مربع، فـ VoiceOver ما ينط بين الصفوف ولا يطلع للميكروفون
                    .accessibilityElement(children: .contain)
                    // القطع فوق المربعات (للعين بس)
                    ForEach(0..<64, id: \.self) { sq in
                        if let p = ch.board[sq] {
                            let to = pos(sq), from = slides[sq].map(pos) ?? to
                            // النقلة الجديدة = قطعة جديدة تبدأ من مكانها القديم
                            ChessSlide(p: p, size: cell, dx: CGFloat(from.0 - to.0) * cell, dy: CGFloat(from.1 - to.1) * cell)
                                .id(slides[sq] == nil ? "s" : lastKey)
                                .transition(.identity)
                                .offset(x: CGFloat(to.0) * cell, y: CGFloat(to.1) * cell)
                                .zIndex(slides[sq] == nil ? 0 : 1)
                        }
                    }
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
            .frame(width: cell * 8, height: cell * 8)
            .padding(3)
            .background(LinearGradient(colors: [Color(red: 0.18, green: 0.18, blue: 0.19), Color(red: 0.06, green: 0.06, blue: 0.07), Color(red: 0.13, green: 0.13, blue: 0.14)], startPoint: .topLeading, endPoint: .bottomTrailing).shadow(color: .black.opacity(0.5), radius: 12, y: 8))
            .environment(\.layoutDirection, .leftToRight)
            .frame(height: boxH * 8 + 6)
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
        .onAppear { if cur == nil { cur = lastKey; quiet = lastKey } }
        .onChange(of: lastKey) { k in quiet = k == prev ? k : nil; prev = cur; cur = k }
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

}

/// القطعة في مربعها: المتحركة تنزلق من مكانها القديم (dx, dy) بسرعة
private struct ChessSlide: View {
    let p: String
    let size: CGFloat, dx: CGFloat, dy: CGFloat
    /// 0 = في مكانها القديم، 1 = في مكانها الجديد
    @State private var t: CGFloat
    init(p: String, size: CGFloat, dx: CGFloat, dy: CGFloat) {
        self.p = p; self.size = size; self.dx = dx; self.dy = dy
        _t = State(initialValue: dx == 0 && dy == 0 ? 1 : 0)
    }
    var body: some View {
        ChessPieceView(p: p, size: size)
            .scaleEffect(1 + 0.08 * (1 - t))
            .offset(x: dx * (1 - t), y: dy * (1 - t))
            .onAppear { if t == 0 { withAnimation(.easeOut(duration: 0.16)) { t = 1 } } }
    }
}

/// قطعة شطرنج: طقم مجلسك (مرسوم من الصفر: mockups/chess-fit/pieces.py)، وكل قطعة داخل مربعها.
/// الأبيض عاجي بحد غامق، والأسود فحمي وله حد فاتح عشان يبان على المربع الغامق
/// عرض القطعة المأخوذة من ارتفاعها
private let LOST_W: CGFloat = 0.8
struct ChessPieceView: View {
    let p: String
    let size: CGFloat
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
        ZStack {
            if let img = ChessPieceView.image(p) { Image(uiImage: img).resizable().interpolation(.high).scaledToFit() }
        }
        .frame(width: size, height: size)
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
                                ChessPieceView(p: (color == 0 ? "b" : "w") + t, size: size)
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
