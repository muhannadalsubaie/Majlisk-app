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
/// اسم المربع بحروف عربية: «ز1»
func chessSq(_ i: Int) -> String { "\(FILES[i % 8])\(i / 8 + 1)" }
private let PIECE = ["K": "ملك", "Q": "وزير", "R": "طابية", "B": "فيل", "N": "حصان", "P": "جندي"]
/// الرموز المصمتة لكل القطع، ونلونها أبيض أو أسود (والـ \u{FE0E} يمنع الجوال يرسمها إيموجي)
private let GLYPH = ["K": "♚", "Q": "♛", "R": "♜", "B": "♝", "N": "♞", "P": "♟"]
private func pieceName(_ p: String) -> String { "\(PIECE[String(p.dropFirst())] ?? "") \(p.hasPrefix("w") ? "أبيض" : "أسود")" }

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
            Announcer.announceNow("اخترت \(pieceName(p ?? "")) \(chessSq(sq))، يقدر يروح: \(to.joined(separator: "، "))")
        } else if sel != nil { selected = nil; Announcer.announceNow("لغيت الاختيار") }
        else if !c.myTurn { Announcer.announceNow("ليس دورك") }
        else if let p { Announcer.announceNow("\(pieceName(p))، ما يقدر يتحرك") }
    }
    /// المربع في الشاشة (عمود، صف): الأبيض تحت، أو الأسود لو أنت أسود
    private func pos(_ sq: Int) -> (Int, Int) { let r = sq / 8, f = sq % 8; return flip ? (7 - f, r) : (f, 7 - r) }

    var body: some View {
        VStack(spacing: 6) {
            let mine = ch.color ?? 0
            takenRow(ch.taken[mine], color: mine)
            GeometryReader { geo in
                let cell = geo.size.width / 8
                ZStack(alignment: .topLeading) {
                    // المربعات (وهي اللي تنضغط ويقرأها VoiceOver)
                    VStack(spacing: 0) {
                        ForEach(0..<8, id: \.self) { row in
                            HStack(spacing: 0) {
                                ForEach(0..<8, id: \.self) { col in square(row: row, col: col, cell: cell) }
                            }
                        }
                    }
                    // القطع فوق المربعات (للعين بس)
                    ForEach(0..<64, id: \.self) { sq in
                        if let p = ch.board[sq] { piece(p, sq: sq, cell: cell) }
                    }
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
                }
            }
            .aspectRatio(1, contentMode: .fit)
            .padding(8)
            .background(RoundedRectangle(cornerRadius: 10).fill(LinearGradient(colors: [Color(red: 0.35, green: 0.23, blue: 0.12), Color(red: 0.23, green: 0.14, blue: 0.07)], startPoint: .topLeading, endPoint: .bottomTrailing)))
            .shadow(color: .black.opacity(0.5), radius: 14, y: 10)
            .environment(\.layoutDirection, .leftToRight)
            // المنظور المايل: الرقعة مايلة للخلف، والجهة البعيدة أصغر
            .rotation3DEffect(.degrees(22), axis: (x: 1, y: 0, z: 0), anchor: .bottom, perspective: 0.55)
            .padding(.horizontal, 6)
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
        let base = light ? Color(red: 0.94, green: 0.85, blue: 0.71) : Color(red: 0.70, green: 0.49, blue: 0.31)
        let tint: Color = sq == sel ? Color(red: 0.91, green: 0.78, blue: 0.35)
            : sq == ch.check ? Color(red: 0.85, green: 0.33, blue: 0.31)
            : isLast ? (light ? Color(red: 0.95, green: 0.89, blue: 0.54) : Color(red: 0.80, green: 0.69, blue: 0.32)) : base
        let state = [sq == sel ? "محدد" : nil,
                     targets.contains(sq) ? (p != nil ? "تقدر تاخذه" : "تقدر تنقل هنا") : nil,
                     sq == ch.check ? "مكشوف" : nil,
                     isLast ? "آخر نقلة" : nil].compactMap { $0 }.joined(separator: "، ")
        let coord = light ? Color(red: 0.54, green: 0.35, blue: 0.19) : Color(red: 0.95, green: 0.89, blue: 0.77)
        Button { tap(sq) } label: {
            ZStack {
                tint
                if targets.contains(sq) {
                    if p == nil { Circle().fill(Color.black.opacity(0.4)).frame(width: cell * 0.28, height: cell * 0.28) }
                    else { Circle().stroke(Color.black.opacity(0.6), lineWidth: 3).padding(2) }
                }
                if row == 7 { Text(verbatim: FILES[sq % 8]).font(.system(size: 8)).foregroundColor(coord).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing).padding(.trailing, 2) }
                if col == 0 { Text(verbatim: "\(sq / 8 + 1)").font(.system(size: 8)).foregroundColor(coord).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).padding(.leading, 2) }
            }
            .frame(width: cell, height: cell)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText("\(chessSq(sq))، \(p.map(pieceName) ?? "فاضي")"))
        .accessibilityValue(spokenText(state))
    }

    @ViewBuilder private func piece(_ p: String, sq: Int, cell: CGFloat) -> some View {
        let (cx, cy) = pos(sq)
        let moving = sq == ch.lastTo && ch.lastFrom != nil && anim < 1
        let from = ch.lastFrom.map(pos) ?? (cx, cy)
        // المتحركة: تبدأ من مكانها القديم مرفوعة وتنزل في مكانها الجديد
        let dx = moving ? CGFloat(from.0 - cx) * cell * (1 - anim) : 0
        let dy = moving ? CGFloat(from.1 - cy) * cell * (1 - anim) - cell * 0.35 * (1 - anim) : 0
        let white = p.hasPrefix("w")
        Text(verbatim: "\(GLYPH[String(p.dropFirst())] ?? "")\u{FE0E}")
            .font(.system(size: cell * 0.78, weight: .bold))
            .foregroundColor(white ? Color(red: 0.98, green: 0.96, blue: 0.92) : Color(red: 0.12, green: 0.10, blue: 0.09))
            .shadow(color: white ? Color(red: 0.16, green: 0.10, blue: 0.05).opacity(0.85) : Color.white.opacity(0.5), radius: 3 + (1 - anim) * 4, x: 0, y: white ? 3 : 2)
            .scaleEffect(x: 1, y: 1.12)
            .scaleEffect(moving ? 1 + 0.18 * (1 - anim) : 1)
            .frame(width: cell, height: cell)
            .offset(x: CGFloat(cx) * cell + dx, y: CGFloat(cy) * cell + dy - cell * 0.08)
    }

    @ViewBuilder private func takenRow(_ pieces: [String], color: Int) -> some View {
        Text(verbatim: pieces.isEmpty ? " " : pieces.map { "\(GLYPH[$0] ?? "")\u{FE0E}" }.joined())
            .font(.system(size: 18))
            .foregroundColor(color == 0 ? Color(red: 0.98, green: 0.96, blue: 0.92) : Color(red: 0.12, green: 0.10, blue: 0.09))
            .shadow(color: color == 0 ? .black.opacity(0.6) : .white.opacity(0.5), radius: 2, y: 1)
            .frame(maxWidth: .infinity)
            .accessibilityLabel(spokenText(pieces.isEmpty ? "ما انأخذ شي من \(color == 0 ? "الأبيض" : "الأسود")"
                : "مأخوذ من \(color == 0 ? "الأبيض" : "الأسود"): \(pieces.map { PIECE[$0] ?? "" }.joined(separator: "، "))"))
    }
}
