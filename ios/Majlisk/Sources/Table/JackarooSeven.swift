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

/// السبعة على الأرض (للكل): أزرار الأحجار في لوحة الأزرار تحت أوراقك بمكان ثابت.
/// تضغط حجر فتطلع فوقه قائمة صغيرة من 1 إلى 7، تختار فتتسكر ويمشي عند الكل على طول، والأحجار تبقى قدامك:
/// اللي تضغطه بعده يمشي الباقي (واللي مشى ما ينضغط). ولو ما فيه إلا حجر واحد يكمل، يمشي لحاله
struct JackarooSeven: View {
    let j: JackarooView
    let k: SevenRest
    /// للصور: قائمة أول حجر مفتوحة
    var open = false
    /// قائمة الأرقام مفتوحة (فوق أوراقك)
    var listOpen: (Bool) -> Void = { _ in }
    /// الحركة، وهل خلص اللي عليك
    let play: (JSON, Bool) -> Void
    @State private var first: SevenMarble?
    /// نفس الأزرار ومكانها قبل وبعد ما يمشي الأول
    @State private var kept: [SevenMarble] = []
    /// الخطوة اللي انرسلت (ما تنضغط مرتين)
    @State private var sentAt: String?
    @AccessibilityFocusState private var focus: String?

    private var stage: String { "\(j.moveSig)|\(k.moved == nil)" }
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
    private func place(_ m: SevenMarble) -> String {
        guard let x = marble(m) else { return "" }
        return x.zone == "safe" ? "الأمان \(x.pos + 1)" : "\(x.pos)"
    }
    private func send(_ m: JSON, _ done: Bool) {
        guard !sent else { return }
        let at = stage
        sentAt = at
        first = nil
        play(m, done)
        // انرسلت وما وصل رد (النت): ترجع الأزرار تشتغل
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) { if sentAt == at { sentAt = nil } }
    }

    var body: some View {
        let plan = SevenPlan(moves: k.options)
        let can = plan.marbles
        let a = k.moved == nil ? first.flatMap { can.contains($0) ? $0 : nil } : nil
        let row = Array(Set(kept + can + [k.moved].compactMap { $0 })).sorted { ($0.owner, $0.index) < ($1.owner, $1.index) }
        let steps = a.map { numbers(plan, $0) } ?? []
        let keys = marbles(plan, row, can, a)
        keyRow(keys)
            // الأرقام قائمة صغيرة فوق اللوحة على طول (فوق أوراقك لين تختار)، وما تحرك شي
            .overlay(alignment: .top) {
                if let a { strip("\(shown(a)): كم يمشي؟", steps).fixedSize(horizontal: false, vertical: true).frame(height: 0, alignment: .bottom).offset(y: -14) }
            }
        .disabled(sent)
        .environment(\.layoutDirection, I18n.direction)
        .accessibilityElement(children: .contain)
        .onAppear { if open && first == nil { first = can.first; listOpen(first != nil) } }
        .task(id: row) { kept = row }
        .onChange(of: a != nil) { listOpen($0) }
        .onDisappear { listOpen(false) }
        // المؤشر لأول خيار مع كل خطوة
        .task(id: "\(a?.index ?? -1)-\(k.moved == nil)") { try? await Task.sleep(nanoseconds: 250_000_000); focus = (a == nil ? keys : steps).first { !$0.off }?.id }
    }

    private func keyRow(_ items: [SevenItem]) -> some View {
        HStack(spacing: 4) { ForEach(items) { x in key(x).accessibilityFocused($focus, equals: x.id) } }.frame(maxWidth: 460).frame(height: 44)
    }

    /// مستطيل نحيف: سطر صغير، وتحته الأزرار في صف واحد (يكفي 4 أحجار، أو 7 أرقام)
    private func strip(_ title: String, _ items: [SevenItem]) -> some View {
        VStack(spacing: 3) {
            Text(trSpoken(title)).font(.system(size: 12, weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity).frame(height: 15).accessibilityAddTraits(.isHeader)
            keyRow(items)
        }
        .padding(.horizontal, 6).padding(.vertical, 5).frame(maxWidth: 472)
        .background(RoundedRectangle(cornerRadius: 12).fill(Color(red: 0.043, green: 0.102, blue: 0.078).opacity(0.96)))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold, lineWidth: 1.5))
        .padding(.horizontal, -6)
    }

    /// الحركة تاكل حجر من أحجارك: يعرف قبل ما يضغط
    private func own(_ m: JackarooMove) -> String { m.eatsOwn ? "، ويرجع حجر من أحجارك للبيت" : "" }

    private func numbers(_ plan: SevenPlan, _ a: SevenMarble) -> [SevenItem] {
        let can = plan.steps(a)
        return (1...7).map { s in
            let o = plan.others(a, s)
            guard can.contains(s), let m = plan.find(a, s, o.first) else { return SevenItem(id: "n\(s)", text: "\(s)", spoken: "\(s)", off: true) }
            let rest = s == 7 ? "" : o.count == 1 ? "، والباقي \(7 - s) لـ\(name(o[0]))" : "، والباقي \(7 - s) لحجر ثاني تختاره"
            return SevenItem(id: "n\(s)", text: "\(s)", spoken: "حرك \(s)، يوصل \(plan.landing(m, a))" + rest + own(m)) {
                // (نادر: ما ينفع إلا الثاني يمشي قبله، فتنرسل كاملة بترتيبها)
                if s == 7 || !plan.aFirst(m, a) { send(m.move, true) }
                else { send(["kind": "forward", "marble": a.json, "steps": s], o.count == 1) }
            }
        }
    }

    private func marbles(_ plan: SevenPlan, _ row: [SevenMarble], _ can: [SevenMarble], _ a: SevenMarble?) -> [SevenItem] {
        row.map { b in
            let id = "m\(b.owner)-\(b.index)"
            if b == k.moved { return SevenItem(id: id, text: name(b), spoken: "\(spoken(b))، مشى", place: place(b), off: true) }
            if !can.contains(b) { return SevenItem(id: id, text: name(b), spoken: spoken(b), place: place(b), off: true) }
            if k.moved == nil { return SevenItem(id: id, text: name(b), spoken: spoken(b), place: place(b), on: b == a) { first = b } }
            let m = plan.find(b, k.left, nil)
            let to = m.map { plan.landing($0, b) } ?? ""
            return SevenItem(id: id, text: name(b), spoken: "\(spoken(b))، يمشي \(k.left) ويوصل \(to)\(m.map(own) ?? "")", place: place(b)) { if let m { send(m.move, true) } }
        }
    }

    private func key(_ x: SevenItem) -> some View {
        Button(action: x.go) {
            VStack(spacing: 0) {
                Text(trSpoken(x.text)).font(.system(size: x.place.isEmpty ? 18 : 13, weight: .bold))
                if !x.place.isEmpty { Text(trSpoken(x.place)).font(.system(size: 13, weight: .heavy)) }
            }
            .lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 2).frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .buttonStyle(RaisedStyle(base: x.on ? Palette.green700 : Palette.gold, fg: x.on ? Palette.text : Palette.green900, border: x.on ? Palette.gold : nil, radius: 9))
        .opacity(x.off ? 0.4 : 1).disabled(x.off)
        .accessibilityLabel(spokenText(x.spoken))
    }
}

/// كلام الزر المختصر (سطرين) من حركة الخادم: الحجر ورقم خانته. ولو نفس الحجر له حركتين (الأكة ١ أو ١١) ينكتب معه كم يمشي. الجملة الكاملة تبقى لـVoiceOver
extension JackarooMove {
    func brief(_ all: [JackarooMove]) -> (String, String) {
        func hit(_ p: String) -> [String]? {
            guard let r = try? NSRegularExpression(pattern: p), let m = r.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) else { return nil }
            return (0..<m.numberOfRanges).map { i in Range(m.range(at: i), in: text).map { String(text[$0]) } ?? "" }
        }
        let rtl = I18n.shared.rtl
        func short(_ p: String) -> String { p.replacingOccurrences(of: "الأمان", with: rtl ? "أمان" : "★") }
        switch move.str("kind") {
        case "discardNext": return ("ورقة", "\(move.int("index") + 1)")
        case "skipNext": return ("يحرق", text.components(separatedBy: " يحرق ورقة")[0])
        case "out":
            let who = hit("^إنزال (حجر.*?) إلى")?[1] ?? "حجرك"
            return ("نزّل", who == "حجرك" ? "حجر" : who)
        case "swap":
            if let m = hit("^تبديل حجرك اللي في (.+?) مع حجر (.+) اللي في (.+?)$") { return ("مع \(m[2])", "\(short(m[1])) ⇄ \(short(m[3]))") }
        default:
            // ترجّع حجر من أحجارك للبيت: علامة تنبيه
            if let m = hit("^(حجر.*) من (الأمان [0-9]+|البيت|[0-9]+) إلى (الأمان [0-9]+|البيت|[0-9]+)(،.*)?$") {
                let mine = SevenMarble(move.obj("marble"))
                let twice = all.filter { $0.move.str("kind") != "out" && SevenMarble($0.move.obj("marble")) == mine }.count > 1
                return ((eatsOwn ? "⚠️ " : "") + m[1] + (twice ? " +\(move.int("steps"))" : ""), short(m[2]))
            }
        }
        return (text, "")
    }
}

extension JackarooHandCard {
    /// السطر فوق أوراقك: وش تختار (البنت السوداء: ورقة من أوراق اللي بعدك)
    func ask(_ complex: Bool) -> String {
        if let f = moves.first, moves.allSatisfy({ $0.move.str("kind") == "discardNext" }) { return "احرق ورقة من أوراق \(f.text.components(separatedBy: " من أوراق ").last ?? "")" }
        return "\(card.spoken(complex)): اختر الحركة"
    }
}

/// اختيار الحركة في لوحة الأزرار: كل الأزرار قدامك بدون سحب، تتقاسم العرض
struct JackarooMoves: View {
    let title: String
    let moves: [JackarooMove]
    let play: (JackarooMove) -> Void
    @AccessibilityFocusState private var focus: Int?
    var body: some View {
        HStack(spacing: 5) {
            ForEach(Array(moves.enumerated()), id: \.offset) { i, m in
                let b = m.brief(moves)
                Button { play(m) } label: {
                    VStack(spacing: 0) {
                        Text(trSpoken(b.0)).font(.system(size: 13, weight: .bold))
                        if !b.1.isEmpty { Text(trSpoken(b.1)).font(.system(size: 16, weight: .heavy)) }
                    }
                    .lineLimit(1).minimumScaleFactor(0.5).padding(.horizontal, 2).frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .buttonStyle(RaisedStyle(base: Palette.gold, fg: Palette.green900, border: nil, radius: 9))
                .accessibilityLabel(spokenText(m.text))
                .accessibilityFocused($focus, equals: i)
            }
        }
        .frame(maxWidth: 460).frame(height: 44)
        .environment(\.layoutDirection, I18n.direction)
        .task(id: title) {
            guard UIAccessibility.isVoiceOverRunning else { return }
            Announcer.announceNow(title)
            try? await Task.sleep(nanoseconds: 250_000_000); focus = 0
        }
    }
}

/// زر: السطر الأول (حجر 1، أو الرقم)، وتحته رقم خانته. off = ما ينضغط، on = الحجر المختار
private struct SevenItem: Identifiable {
    let id: String
    let text: String
    let spoken: String
    var place = ""
    var off = false
    var on = false
    var go: () -> Void = {}
}
