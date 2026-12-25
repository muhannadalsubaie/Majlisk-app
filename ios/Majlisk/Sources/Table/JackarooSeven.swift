import SwiftUI

/// خيارات السبعة من حركات الخادم: الحجر، ثم كم يمشي، ثم الحجر الثاني
struct SevenPlan {
    let moves: [JackarooMove]
    private func ref(_ o: JSON?) -> SevenMarble? { SevenMarble(o) }
    private func parts(_ m: JackarooMove) -> [(SevenMarble, Int)] {
        if m.move.str("kind") == "forward", let r = ref(m.move.obj("marble")) { return [(r, m.move.int("steps"))] }
        return m.move.objs("parts").compactMap { p in ref(p.obj("marble")).map { ($0, p.int("steps")) } }
    }
    var marbles: [SevenMarble] { Array(Set(moves.flatMap { parts($0).map(\.0) })).sorted { ($0.owner, $0.index) < ($1.owner, $1.index) } }
    /// كم يقدر يمشي هالحجر
    func steps(_ a: SevenMarble) -> [Int] { Array(Set(moves.flatMap { parts($0).filter { $0.0 == a }.map(\.1) })).sorted() }
    /// الأحجار اللي تكمل الباقي
    func others(_ a: SevenMarble, _ n: Int) -> [SevenMarble] {
        let all = n == 7 ? [] : marbles.filter { b in b != a && find(a, n, b) != nil }
        let after = all.filter { b in find(a, n, b).map { aFirst($0, a) } == true }
        return after.isEmpty ? all : after
    }
    /// هالحجر هو اللي يمشي أول في الحركة
    func aFirst(_ m: JackarooMove, _ a: SevenMarble) -> Bool { parts(m).first?.0 == a }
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

/// رقم 7 في الجاكارو (للكل): أزرار فوق أوراقك على طول بمكان ثابت (عائمة، ما تحرك الشاشة):
/// تختار الحجر، ثم كم يمشي، فيمشي عند الكل على طول. والباقي للحجر الثاني: لو واحد بس يمشي لحاله بعده،
/// ولو أكثر تبقى الأزرار وتختاره (اللي مشى ما ينضغط)
struct JackarooSeven: View {
    let j: JackarooView
    /// ورقة السبعة (nil: انلعبت ومشى الأول)
    let h: JackarooHandCard?
    /// الحركة، والورقة، وهل خلص اللي عليك
    let play: (JSON, JackarooCard, Bool) -> Void
    let close: () -> Void
    @State private var first: SevenMarble?
    /// الخطوة اللي انرسلت (ما تنضغط مرتين)
    @State private var sentAt: String?
    @AccessibilityFocusState private var focus: Int?

    private var stage: String { "\(j.moveSig)|\(j.seven == nil)" }
    private var sent: Bool { sentAt == stage }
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

    /// اخترت الحجر وعدده: يمشي عند الكل، والباقي للثاني
    private func choose(_ plan: SevenPlan, _ a: SevenMarble, _ k: Int) {
        let o = plan.others(a, k)
        guard let m = plan.find(a, k, o.first), let h else { return }
        // (نادر: ما ينفع إلا الثاني يمشي قبله، فتنرسل كاملة بترتيبها)
        if k == 7 || !plan.aFirst(m, a) { send(m.move, h.card, true) }
        else { send(["kind": "forward", "marble": a.json, "steps": k], h.card, o.count == 1) }
    }
    private func send(_ m: JSON, _ c: JackarooCard, _ done: Bool) {
        guard !sent else { return }
        let at = stage
        sentAt = at
        play(m, c, done)
        // انرسلت وما وصل رد (النت): ترجع الأزرار تشتغل
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) { if sentAt == at { sentAt = nil } }
    }
    private func back() { if j.seven != nil || sent { return }; if first != nil { first = nil } else { close() } }

    var body: some View {
        let plan = SevenPlan(moves: h?.moves ?? [])
        let row = items(plan)
        // شريط مستطيل نحيف: سطر صغير، وتحته كل الأزرار في صف واحد (يكفي 4 أحجار، أو 7 أرقام)
        VStack(spacing: 3) {
            Text(trSpoken(j.seven.map { "اختر الحجر اللي يمشي \($0.left)" } ?? first.map { "\(shown($0)): كم يمشي؟" } ?? "اختر الحجر"))
                .font(.system(size: 12, weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity).frame(height: 15).accessibilityAddTraits(.isHeader)
            HStack(spacing: 4) {
                ForEach(row) { x in key(x).accessibilityFocused($focus, equals: x.id) }
                // مشى الأول: ما فيه رجوع (ومكان الزر محجوز)
                key(SevenItem(id: -1, text: "رجوع", spoken: "رجوع") { back() }, dark: true).frame(width: 50)
                    .opacity(j.seven == nil ? 1 : 0).disabled(j.seven != nil).accessibilityHidden(j.seven != nil)
            }
            .frame(height: 42).disabled(sent)
        }
        .padding(.horizontal, 6).padding(.vertical, 4).frame(maxWidth: 420)
        .background(RoundedRectangle(cornerRadius: 12).fill(Color(red: 0.043, green: 0.102, blue: 0.078).opacity(0.96)))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold, lineWidth: 1.5))
        .padding(.horizontal, 6)
        .environment(\.layoutDirection, I18n.direction)
        .accessibilityElement(children: .contain).accessibilityAction(.escape) { back() }
        // المؤشر لأول خيار مع كل خطوة
        .task(id: "\(first?.index ?? -1)-\(j.seven == nil)") { try? await Task.sleep(nanoseconds: 250_000_000); focus = row.first { !$0.off }?.id }
    }

    private func place(_ m: SevenMarble) -> String {
        guard let x = marble(m) else { return "" }
        return x.zone == "safe" ? "الأمان \(x.pos + 1)" : "\(x.pos)"
    }

    private func items(_ plan: SevenPlan) -> [SevenItem] {
        if let r = j.seven {
            let left = SevenPlan(moves: r.options)
            let row = (left.marbles + [r.moved]).sorted { ($0.owner, $0.index) < ($1.owner, $1.index) }
            return row.enumerated().map { i, b in
                if b == r.moved { return SevenItem(id: i, text: name(b), place: place(b), off: true, spoken: "\(spoken(b))، مشى") { } }
                let m = left.find(b, r.left, nil)
                let to = m.map { left.landing($0, b) } ?? ""
                return SevenItem(id: i, text: name(b), place: place(b), spoken: "\(spoken(b))، يمشي \(r.left) ويوصل \(to)") {
                    if let m { send(m.move, JackarooCard(rank: "7", suit: j.pile.last?.suit ?? ""), true) }
                }
            }
        }
        if let a = first {
            return plan.steps(a).enumerated().map { i, k in
                let o = plan.others(a, k)
                let to = plan.find(a, k, o.first).map { plan.landing($0, a) } ?? ""
                let rest = k == 7 ? "" : o.count == 1 ? "، والباقي \(7 - k) لـ\(name(o[0]))" : "، والباقي \(7 - k) لحجر ثاني تختاره"
                return SevenItem(id: i, text: "\(k)", spoken: "حرك \(k)، يوصل \(to)" + rest) { choose(plan, a, k) }
            }
        }
        return plan.marbles.enumerated().map { i, a in SevenItem(id: i, text: name(a), place: place(a), spoken: spoken(a)) { first = a } }
    }

    private func key(_ x: SevenItem, dark: Bool = false) -> some View {
        Button(action: x.go) {
            VStack(spacing: 0) {
                Text(trSpoken(x.text)).font(.system(size: x.place.isEmpty && !dark ? 18 : 13, weight: .bold))
                if !x.place.isEmpty { Text(trSpoken(x.place)).font(.system(size: 13, weight: .heavy)) }
            }
            .lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 2).frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .buttonStyle(RaisedStyle(base: dark ? Palette.green700 : Palette.gold, fg: dark ? Palette.text : Palette.green900, border: dark ? Palette.gold : nil, radius: 9))
        .opacity(x.off ? 0.4 : 1).disabled(x.off)
        .accessibilityLabel(spokenText(x.spoken))
    }
}

/// زر: السطر الأول (حجر 1، أو الرقم)، وتحته رقم خانته
private struct SevenItem: Identifiable { let id: Int; let text: String; var place = ""; /// ما ينضغط (الحجر اللي مشى)
    var off = false; let spoken: String; let go: () -> Void }
