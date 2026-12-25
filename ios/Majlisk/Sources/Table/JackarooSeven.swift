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

/// رقم 7 في الجاكارو: أزرار فوق أوراقك على طول بمكان ثابت (عائمة، ما تحرك الشاشة):
/// تختار الحجر، ثم كم يمشي، والباقي للحجر الثاني (لو حجر واحد يكمل يمشي تلقائي، ولو أكثر تختاره)
struct JackarooSeven: View {
    let j: JackarooView
    let h: JackarooHandCard
    /// الحجر الأول مشى (وين صار): يبان على اللوحة على طول، والثاني يمشي بعده
    let step: (SevenMarble, Marble) -> Void
    let play: (JSON) -> Void
    let close: () -> Void
    @State private var first: SevenMarble?
    @State private var n: Int?
    /// متى يخلص مشي الأول (nil: ما مشى)
    @State private var walked: Date?
    @State private var sent = false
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

    /// اخترت الحجر وعدده: يمشي على طول، ولو ما فيه إلا حجر ثاني واحد يمشي بالباقي بعده لحاله
    private func choose(_ plan: SevenPlan, _ a: SevenMarble, _ k: Int) {
        let o = plan.others(a, k)
        guard let m = plan.find(a, k, o.first) else { return }
        if k == 7 { play(m.move); return }
        if plan.aFirst(m, a) {
            let to = plan.landing(m, a), num = Int(to.filter(\.isNumber)) ?? 0
            step(a, to.contains("الأمان") ? Marble(zone: "safe", pos: num - 1) : Marble(zone: "track", pos: num))
            Sounds.shared.jackarooSeven(k)
            walked = Date().addingTimeInterval(Double(k) * Sounds.stepGap + 0.3)
        }
        if o.count == 1 { finish(m) } else {
            n = k
            if walked != nil { DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { Announcer.announce("\(name(a)) وصل \(plan.landing(m, a))") } }
        }
    }
    /// الثاني يمشي بعد ما يخلص الأول
    private func finish(_ m: JackarooMove) {
        guard !sent else { return }
        sent = true
        let wait = max(0, walked?.timeIntervalSinceNow ?? 0)
        if wait == 0 { play(m.move) } else { DispatchQueue.main.asyncAfter(deadline: .now() + wait) { play(m.move) } }
    }
    private func back() { if walked != nil { return }; if n != nil { n = nil } else if first != nil { first = nil } else { close() } }

    var body: some View {
        let plan = SevenPlan(moves: h.moves)
        // شريط مستطيل نحيف: سطر صغير، وتحته كل الأزرار في صف واحد (يكفي 4 أحجار، أو 7 أرقام)
        VStack(spacing: 3) {
            Text(trSpoken(first == nil ? "اختر الحجر" : n == nil ? "\(shown(first!)): كم يمشي؟" : "اختر الحجر اللي يمشي \(7 - n!)"))
                .font(.system(size: 12, weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity).frame(height: 15).accessibilityAddTraits(.isHeader)
            HStack(spacing: 4) {
                ForEach(items(plan)) { x in key(x).accessibilityFocused($focus, equals: x.id) }
                // مشى الأول: ما فيه رجوع (ومكان الزر محجوز)
                key(SevenItem(id: -1, text: "رجوع", spoken: "رجوع") { back() }, dark: true).frame(width: 50)
                    .opacity(walked == nil ? 1 : 0).disabled(walked != nil).accessibilityHidden(walked != nil)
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
        .task(id: "\(first?.index ?? -1)-\(n ?? 0)") { try? await Task.sleep(nanoseconds: 250_000_000); focus = 0 }
    }

    private func place(_ m: SevenMarble) -> String {
        guard let x = marble(m) else { return "" }
        return x.zone == "safe" ? "الأمان \(x.pos + 1)" : "\(x.pos)"
    }

    private func items(_ plan: SevenPlan) -> [SevenItem] {
        if let a = first, let k = n {
            return plan.others(a, k).enumerated().map { i, b in
                let m = plan.find(a, k, b)
                let to = m.map { plan.landing($0, b) } ?? ""
                return SevenItem(id: i, text: name(b), place: place(b), spoken: "\(spoken(b))، يمشي \(7 - k) ويوصل \(to)") { if let m { finish(m) } }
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
        .accessibilityLabel(spokenText(x.spoken))
    }
}

/// زر: السطر الأول (حجر 1، أو الرقم)، وتحته رقم خانته
private struct SevenItem: Identifiable { let id: Int; let text: String; var place = ""; let spoken: String; let go: () -> Void }
