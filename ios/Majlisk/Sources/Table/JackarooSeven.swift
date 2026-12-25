import SwiftUI

/// حجر في حركة السبعة: صاحبه ورقمه
struct SevenMarble: Hashable { let owner: Int; let index: Int }

/// خيارات السبعة من حركات الخادم: الحجر، ثم كم يمشي، ثم الحجر الثاني
struct SevenPlan {
    let moves: [JackarooMove]
    private func ref(_ o: JSON?) -> SevenMarble? { o.map { SevenMarble(owner: $0.int("owner"), index: $0.int("index")) } }
    private func parts(_ m: JackarooMove) -> [(SevenMarble, Int)] {
        if m.move.str("kind") == "forward", let r = ref(m.move.obj("marble")) { return [(r, m.move.int("steps"))] }
        return m.move.objs("parts").compactMap { p in ref(p.obj("marble")).map { ($0, p.int("steps")) } }
    }
    var marbles: [SevenMarble] { Array(Set(moves.flatMap { parts($0).map(\.0) })).sorted { ($0.owner, $0.index) < ($1.owner, $1.index) } }
    /// كم يقدر يمشي هالحجر
    func steps(_ a: SevenMarble) -> [Int] { Array(Set(moves.flatMap { parts($0).filter { $0.0 == a }.map(\.1) })).sorted() }
    /// الأحجار اللي تكمل الباقي
    func others(_ a: SevenMarble, _ n: Int) -> [SevenMarble] {
        n == 7 ? [] : marbles.filter { b in b != a && find(a, n, b) != nil }
    }
    /// الحجر اللي اخترته يمشي أول (ولو ما ينفع إلا بالعكس نلعبها بالعكس)
    func find(_ a: SevenMarble, _ n: Int, _ b: SevenMarble?) -> JackarooMove? {
        guard let b else { return moves.first { let p = parts($0); return p.count == 1 && p[0].0 == a && p[0].1 == n } }
        let hit = moves.filter { let p = parts($0); return p.count == 2 && p.contains { $0.0 == a && $0.1 == n } && p.contains { $0.0 == b } }
        return hit.first { parts($0)[0].0 == a } ?? hit.first
    }
    /// وين يوصل الحجر (من نص الخادم: «حجرك من 24 إلى 26 يتقدم 2، و…»)
    func landing(_ m: JackarooMove, _ a: SevenMarble) -> String {
        let i = parts(m).firstIndex { $0.0 == a } ?? 0
        let texts = m.text.components(separatedBy: "، و")
        guard i < texts.count, let r = texts[i].range(of: " إلى ") else { return "" }
        return (texts[i][r.upperBound...].components(separatedBy: " يتقدم").first ?? "").trimmingCharacters(in: CharacterSet(charactersIn: "، "))
    }
}

/// رقم 7 في الجاكارو: أزرار فوق أوراقك على طول بمكان ثابت (عائمة، ما تحرك الشاشة):
/// تختار الحجر، ثم كم يمشي، والباقي للحجر الثاني (لو حجر واحد يكمل يمشي تلقائي، ولو أكثر تختاره)
struct JackarooSeven: View {
    let j: JackarooView
    let h: JackarooHandCard
    let play: (JSON) -> Void
    let close: () -> Void
    @State private var first: SevenMarble?
    @State private var n: Int?
    @AccessibilityFocusState private var focus: Int?

    private func name(_ m: SevenMarble) -> String { "حجر \(m.index + 1)" }
    private func marble(_ m: SevenMarble) -> Marble? { m.owner < j.marbles.count && m.index < j.marbles[m.owner].count ? j.marbles[m.owner][m.index] : nil }
    private func shown(_ m: SevenMarble) -> String {
        guard let x = marble(m) else { return name(m) }
        return x.zone == "safe" ? "\(name(m)) (الأمان \(x.pos + 1))" : "\(name(m)) (\(x.pos))"
    }
    private func spoken(_ m: SevenMarble) -> String {
        guard let x = marble(m) else { return name(m) }
        return "\(name(m))، \(x.zone == "safe" ? "في الأمان \(x.pos + 1)" : "في الخانة \(x.pos)")"
    }

    private func back() { if n != nil { n = nil } else if first != nil { first = nil } else { close() } }

    var body: some View {
        let plan = SevenPlan(moves: h.moves)
        VStack(spacing: 6) {
            HStack(spacing: 8) {
                SmallButton("رجوع", compact: true) { back() }
                Text(trSpoken(first == nil ? "اختر الحجر" : n == nil ? "\(shown(first!)): كم يمشي؟" : "اختر الحجر اللي يمشي \(7 - n!)"))
                    .font(.system(size: fsT(15), weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.6)
                    .frame(maxWidth: .infinity).accessibilityAddTraits(.isHeader)
            }
            .frame(height: 38)
            Group {
                if let a = first, let k = n {
                    grid(plan.others(a, k).enumerated().map { i, b in
                        let m = plan.find(a, k, b)
                        return (i, shown(b), "\(spoken(b))، يمشي \(7 - k) ويوصل \(m.map { plan.landing($0, b) } ?? "")", { if let m { play(m.move) } })
                    }, 2)
                } else if let a = first {
                    grid(plan.steps(a).enumerated().map { i, k in
                        let o = plan.others(a, k)
                        let m = plan.find(a, k, o.first)
                        let to = "حرك \(k)، يوصل \(m.map { plan.landing($0, a) } ?? "")"
                        let rest = k == 7 ? "" : o.count == 1 ? "، والباقي \(7 - k) لـ\(name(o[0]))" : "، والباقي \(7 - k) لحجر ثاني تختاره"
                        return (i, "حرك \(k)", to + rest, { if k == 7 || o.count == 1 { if let m { play(m.move) } } else { n = k } })
                    }, 4)
                } else {
                    grid(plan.marbles.enumerated().map { i, a in (i, shown(a), spoken(a), { first = a }) }, 2)
                }
            }
            .frame(height: 94, alignment: .top)
        }
        .padding(8).frame(maxWidth: 420)
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(red: 0.043, green: 0.102, blue: 0.078).opacity(0.96)))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold, lineWidth: 1.5))
        .padding(.horizontal, 8)
        .environment(\.layoutDirection, I18n.direction)
        .accessibilityElement(children: .contain).accessibilityAction(.escape) { back() }
        // المؤشر لأول خيار مع كل خطوة
        .task(id: "\(first?.index ?? -1)-\(n ?? 0)") { try? await Task.sleep(nanoseconds: 250_000_000); focus = 0 }
    }

    private func grid(_ items: [(Int, String, String, () -> Void)], _ cols: Int) -> some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: cols), spacing: 6) {
            ForEach(items, id: \.0) { x in
                SmallButton(x.1, primary: true, label: x.2, action: x.3).frame(maxWidth: .infinity).accessibilityFocused($focus, equals: x.0)
            }
        }
    }
}
