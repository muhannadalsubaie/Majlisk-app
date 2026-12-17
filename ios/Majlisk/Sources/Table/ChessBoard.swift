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
    @State private var askResign = false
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
        VStack(spacing: 6) {
            if v.chessMins > 0 && v.chessLeft.count == 2 { ChessClocksView(v: v, me: ch.color) }
            let mine = ch.color ?? 0
            takenRow(ch.taken[mine], color: mine)
            // رقعة مسطحة مربعة بنفس مقاس لوحة اللودو، بإطار أسود لامع ومربعات رخام أبيض وأسود
            GeometryReader { geo in
                let cell = geo.size.width / 8
                ZStack(alignment: .topLeading) {
                    // الرخام: لون كل مربع مع تدرج خفيف وعروق رفيعة
                    Canvas { ctx, size in
                        let cs = size.width / 8
                        for row in 0..<8 { for col in 0..<8 {
                            let sq = flip ? row * 8 + (7 - col) : (7 - row) * 8 + col
                            let light = (sq / 8 + sq % 8) % 2 == 1
                            let r = CGRect(x: CGFloat(col) * cs, y: CGFloat(row) * cs, width: cs, height: cs)
                            let g = light ? [Color(red: 0.97, green: 0.97, blue: 0.95), Color(red: 0.89, green: 0.88, blue: 0.85)]
                                          : [Color(red: 0.25, green: 0.25, blue: 0.26), Color(red: 0.11, green: 0.11, blue: 0.12)]
                            ctx.fill(Path(r), with: .linearGradient(Gradient(colors: g), startPoint: r.origin, endPoint: CGPoint(x: r.maxX, y: r.maxY)))
                            let grain = light ? Color(red: 0.43, green: 0.43, blue: 0.45).opacity(0.12) : Color.white.opacity(0.11)
                            for k in 0..<5 {
                                let seed = CGFloat((sq * 37 + k * 11) % 17)
                                let y0 = r.minY + cs * (0.12 + CGFloat(k) * 0.19) + seed * 0.2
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
                                    square(row: row, col: col, cell: cell).accessibilitySortPriority(Double(64 - (row * 8 + col)))
                                }
                            }
                        }
                    }
                    // مجموعة وحدة مرتبة: صف صف من فوق، ومربع مربع، فـ VoiceOver ما ينط بين الصفوف ولا يطلع للميكروفون
                    .accessibilityElement(children: .contain)
                    // القطع فوق المربعات (للعين بس)
                    ForEach(0..<64, id: \.self) { sq in
                        if let p = ch.board[sq] { piece(p, sq: sq, cell: cell) }
                    }
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
                }
            }
            .aspectRatio(1, contentMode: .fit)
            .overlay(Rectangle().stroke(Color.black, lineWidth: 1))
            .padding(6)
            .background(RoundedRectangle(cornerRadius: 8).fill(LinearGradient(colors: [Color(red: 0.18, green: 0.18, blue: 0.19), Color(red: 0.06, green: 0.06, blue: 0.07), Color(red: 0.13, green: 0.13, blue: 0.14)], startPoint: .topLeading, endPoint: .bottomTrailing)))
            .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color.white.opacity(0.25), lineWidth: 1))
            .shadow(color: .black.opacity(0.5), radius: 12, y: 8)
            .environment(\.layoutDirection, .leftToRight)
            // اللوحة بأكبر مقاس تسمح فيه الشاشة: كل العرض، إلا لو الطول ما يكفي
            .frame(maxWidth: .infinity)
            let other = 1 - mine
            takenRow(ch.taken[other], color: other)
            HStack(spacing: 8) {
                if c.buttons.contains(where: { $0.id == "resign" }) { SmallButton("استسلام") { askResign = true } }
                if c.over && isOwner { NewMatchButton(label: "مباراة جديدة", v: v, conn: conn, small: true) }
            }
            .frame(maxWidth: .infinity, minHeight: 44)
        }
        .onChange(of: "\(ch.lastFrom ?? -1)-\(ch.lastTo ?? -1)") { _ in
            guard ch.lastTo != nil else { return }
            anim = 0
            withAnimation(.easeInOut(duration: 0.42)) { anim = 1 }
        }
        .sheet(isPresented: Binding(get: { !promo.isEmpty }, set: { if !$0 { promo = [] } })) {
            Sheet(title: "الجندي يترقى إلى") {
                ForEach(["Q", "R", "B", "N"], id: \.self) { t in
                    if let m = promo.first(where: { $0.promo == t }) { MButton(PIECE[t] ?? "") { promo = []; send(m) } }
                }
            }
        }
        .alert(isPresented: $askResign) {
            Alert(title: Text(trSpoken("تبغى تستسلم؟")),
                  primaryButton: .destructive(Text(trSpoken("نعم، أستسلم"))) { conn.send(["type": "cards", "action": ["op": "button", "id": "resign"]]) },
                  secondaryButton: .cancel(Text(trSpoken("لا"))))
        }
    }

    @ViewBuilder private func square(row: Int, col: Int, cell: CGFloat) -> some View {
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
                    else { Circle().stroke(light ? Color.black.opacity(0.4) : Color.white.opacity(0.5), lineWidth: cell * 0.08).padding(cell * 0.04) }
                }
                if row == 7 { Text(verbatim: FILES[sq % 8]).font(.system(size: 9, weight: .bold)).foregroundColor(coord).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing).padding(.trailing, 2) }
                if col == 0 { Text(verbatim: "\(sq / 8 + 1)").font(.system(size: 9, weight: .bold)).foregroundColor(coord).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).padding(.leading, 2) }
            }
            .frame(width: cell, height: cell)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText("\(chessSq(sq))، \(p.map(pieceName) ?? "فاضي")"))
        .accessibilityValue(spokenText(state))
        .accessibilityActions {
            ForEach(actions, id: \.id) { m in
                let cap = ch.board[m.to].map { "، تاخذ \(PIECE[String($0.dropFirst())] ?? "")" } ?? ""
                let pr = m.promo.map { "، يترقى \(PIECE[$0] ?? "")" } ?? ""
                Button { send(m) } label: { spokenText("روح \(chessSq(m.to))\(cap)\(pr)") }
            }
        }
    }

    @ViewBuilder private func piece(_ p: String, sq: Int, cell: CGFloat) -> some View {
        let (cx, cy) = pos(sq)
        let moving = sq == ch.lastTo && ch.lastFrom != nil && anim < 1
        let from = ch.lastFrom.map(pos) ?? (cx, cy)
        // المتحركة: تبدأ من مكانها القديم مرفوعة وتنزل في مكانها الجديد
        let dx = moving ? CGFloat(from.0 - cx) * cell * (1 - anim) : 0
        let dy = moving ? CGFloat(from.1 - cy) * cell * (1 - anim) - cell * 0.3 * (1 - anim) : 0
        ChessPieceView(p: p, size: cell, lift: moving ? 1 - anim : 0)
            .scaleEffect(moving ? 1 + 0.15 * (1 - anim) : 1)
            .frame(width: cell, height: cell)
            .offset(x: CGFloat(cx) * cell + dx, y: CGFloat(cy) * cell + dy)
    }

    @ViewBuilder private func takenRow(_ pieces: [String], color: Int) -> some View {
        HStack(spacing: 0) {
            ForEach(Array(pieces.enumerated()), id: \.offset) { _, t in ChessPieceView(p: (color == 0 ? "w" : "b") + t, size: 22, lift: 0).frame(width: 22, height: 22) }
        }
        .frame(maxWidth: .infinity, minHeight: 26)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(pieces.isEmpty ? "ما انأخذ شي من \(color == 0 ? "الأبيض" : "الأسود")"
            : "مأخوذ من \(color == 0 ? "الأبيض" : "الأسود"): \(pieces.map { PIECE[$0] ?? "" }.joined(separator: "، "))"))
    }
}

/// قطعة شطرنج «حقيقية»: أبيض للأبيض وأسود لامع للأسود (بحد فاتح عشان يبان على المربع الأسود)، بتدرج ضوء من فوق، وحد غامق، وظل تحتها
/// قطعة شطرنج واقعية: صورة المجسّم ثلاثي الأبعاد (طقم شطرنج Poly Haven، رخصة CC0) بإضاءة حقيقية،
/// وتحتها ظل بيضاوي على المربع (يكبر ويخف لما تنرفع القطعة وهي تتحرك)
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
        ZStack {
            Ellipse()
                .fill(RadialGradient(colors: [Color.black.opacity(0.55 - lift * 0.2), .clear], center: .center, startRadius: 0, endRadius: size * 0.3))
                .frame(width: size * (0.46 + lift * 0.12), height: size * (0.13 + lift * 0.04))
                .offset(y: size * 0.4 + lift * size * 0.3)
            if let img = ChessPieceView.image(p) {
                Image(uiImage: img).resizable().interpolation(.high).scaledToFit().frame(width: size, height: size)
            }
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

/// ساعة الشطرنج: ساعتك وساعة خصمك، واللي تمشي مضيئة. تعد تنازلياً من لحظة وصول الحالة.
/// VoiceOver: ينبهك لما يبقى لك دقيقة، ثم ٣٠ ثانية، ثم ١٠ ثواني، وتقدر تسمع الوقتين من الصف نفسه.
struct ChessClocksView: View {
    let v: TableView
    let me: Int?
    @State private var warned: Set<Int> = []

    private func left(_ color: Int, _ now: Date) -> Double {
        max(0, v.chessLeft[color] - (v.chessSide == color ? now.timeIntervalSince(v.chessAt) : 0))
    }
    private func label(_ color: Int) -> String {
        guard let me else { return color == 0 ? "الأبيض" : "الأسود" }
        return color == me ? "وقتك" : "وقت خصمك"
    }

    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.25)) { ctx in
            let first = me ?? 0, second = 1 - first
            HStack(spacing: 10) {
                ForEach([first, second], id: \.self) { color in
                    let running = v.chessSide == color, t = left(color, ctx.date)
                    Text(verbatim: "\(running ? "⏱ " : "")\(tr(label(color))) \(clockText(t))")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(running && t <= 10 && t > 0 ? Color(red: 1, green: 0.42, blue: 0.35) : running ? Palette.gold : Palette.text)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .background(running ? Palette.gold.opacity(0.22) : Color.black.opacity(0.2))
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(running ? Palette.gold : Color.white.opacity(0.33), lineWidth: running ? 2 : 1))
                }
            }
            .frame(height: 36)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText("\(label(first)) \(spokenTime(left(first, ctx.date)))، \(label(second)) \(spokenTime(left(second, ctx.date)))\(v.chessSide == nil ? "، الساعة واقفة" : "")"))
            .onChange(of: me.map { Int(left($0, ctx.date).rounded(.up)) } ?? -1) { sec in warn(sec) }
        }
    }

    /// التنبيهات لساعتك بس، مرة وحدة لكل حد
    private func warn(_ sec: Int) {
        guard let me, v.chessSide == me, sec >= 0 else { return }
        if sec > 60 { if !warned.isEmpty { warned = [] }; return }
        guard let mark = [10, 30, 60].first(where: { sec <= $0 && !warned.contains($0) && sec > $0 - 5 }) else { return }
        warned.insert(mark)
        Announcer.announce(mark == 60 ? "باقي لك دقيقة" : "باقي لك \(mark) ثانية")
    }
}
