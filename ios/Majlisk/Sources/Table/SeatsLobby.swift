import SwiftUI

/// اسم الجالس في مقعد مع وسومه (أنت، روبوت)
func occupantLabel(_ v: TableView, _ i: Int) -> String {
    guard let s = v.seat(i) else { return "فارغ" }
    let tags = [i == v.mySeat ? "أنت" : nil, s.isBot ? "روبوت" : nil].compactMap { $0 }
    return s.username + (tags.isEmpty ? "" : " (\(tags.joined(separator: "، ")))")
}

private struct Candidate: Identifiable { let id: String; let label: String }
private struct Team: Identifiable { let id: String; let seats: [Int] }

/// الألعاب اللي فيها «دق ولد» (البلوت) أو «قرعة» (التركس والطرنيب والدومينو)
/// (والكنكان في الفرق بس)
private let drawKinds: Set<String> = ["baloot", "trix", "tarneeb", "domino", "konkan"]
private func drawName(_ kind: String) -> String { kind == "baloot" ? "دق ولد" : "قرعة" }
private func drawNote(_ kind: String, _ teams: Bool) -> String {
    if kind == "domino" { return "اختر اللاعبين (اثنين أو أكثر)، ويُختار منهم حتى أربعة عشوائياً ويتوزّعون على المقاعد." }
    if kind == "trix" && !teams { return "اختر اللاعبين (أربعة أو أكثر)، ويُختار منهم أربعة عشوائياً ويتوزّعون على المقاعد." }
    return "اختر اللاعبين (أربعة أو أكثر)، ويُختار منهم أربعة عشوائياً ويتوزّعون على الفريقين."
}

/// «دق ولد» / «قرعة»: يختار المالك من الموجودين، وينختار منهم اللاعبين عشوائياً
private struct DaqWaladSheet: View {
    let people: [Person]
    let kind: String
    let teams: Bool
    let conn: TableConnection
    let close: () -> Void
    @State private var picked: Set<String>
    init(people: [Person], kind: String, teams: Bool, conn: TableConnection, close: @escaping () -> Void) {
        // بدون تكرار (نفس الشخص ما ينعرض مرتين)، والكل مختار في البداية
        var seen = Set<String>()
        self.people = people.filter { seen.insert($0.uid).inserted }
        self.kind = kind; self.teams = teams
        self.conn = conn; self.close = close
        _picked = State(initialValue: Set(people.map(\.uid)))
    }
    var body: some View {
        Sheet(title: drawName(kind), onBack: close) {
            Note(drawNote(kind, teams))
            ForEach(people, id: \.uid) { p in
                SwitchRow(label: p.username, isOn: picked.contains(p.uid), onChange: { on in if on { picked.insert(p.uid) } else { picked.remove(p.uid) } })
            }
            MButton(drawName(kind), .primary, enabled: picked.count >= (kind == "domino" ? 2 : 4)) { conn.send("daqWalad", ["uids": Array(picked)]); close() }
        }
    }
}

private enum SeatPanel: Identifiable {
    case invite(Int), add(Int), change(Int)
    var id: String { switch self { case .invite(let s): return "i\(s)"; case .add(let s): return "a\(s)"; case .change(let s): return "c\(s)" } }
}

/// المقاعد قبل بدء المباراة، مقسّمة بالفريقين.
/// مالك الطاولة: يدعو صديقاً لمقعد فارغ، أو "إضافة لاعب" (أحد الموجودين أو روبوت)،
/// ويغيّر من يجلس في كل مقعد، ويُخلي أي مقعد.
struct SeatsLobby: View {
    let v: TableView
    let uid: String
    @ObservedObject var conn: TableConnection
    @State private var panel: SeatPanel?
    /// نافذة إعدادات المباراة (تفتح من «بدء المباراة»)
    @State private var setup = false
    @ObservedObject private var session = Session.shared
    private var pro: Bool { session.profile?.isPro == true }
    private var isOwner: Bool { v.ownerUid == uid }
    @State private var daq = false
    /// الموجودين في الطاولة (الجالسين بدون الروبوتات، والمشاهدين)
    private var daqPeople: [Person] {
        v.seats.enumerated().compactMap { i, s in s.flatMap { $0.isBot ? nil : Person(uid: v.seatUid(i), username: $0.username) } }.filter { !$0.uid.isEmpty } + v.spectators
    }

    /// كل الموجودين الذين يمكن وضعهم في مقعد: الجالسون في مقاعد أخرى والمشاهدون
    private func candidates(_ seat: Int) -> [Candidate] {
        let seated = (0..<max(v.seats.count, 4)).filter { $0 != seat && v.seat($0) != nil }.map { Candidate(id: v.seatUid($0), label: "\(occupantLabel(v, $0)) — من المقعد \($0 + 1)") }
        let watching = v.spectators.map { Candidate(id: $0.uid, label: "\($0.username)\($0.uid == uid ? " (أنت)" : "") — مشاهد") }
        return (seated + watching).filter { !$0.id.isEmpty }
    }

    @State private var targetText = ""
    /// الكنكان والشايب: مقاعد زيادة ضافها المالك (تبدأ أربعة، والباقي بزر «إضافة مقعد»)
    @State private var extraSeats = 0
    /// 99 فرق من اثنين: الفريق الثالث بزر «إضافة فريق» (للمالك)
    @State private var extraTeam = false
    private var addTeamOK: Bool { (v.kind == "n99" || v.kind == "farkle") && v.seats.count >= 6 && n99Teams(v) == 1 }
    private var thirdTeam: Bool { extraTeam || v.seat(2) != nil || v.seat(5) != nil }

    /// المقاعد اللي تنعرض مقسّمة: البلوت وغيره والكنكان فرق فريقين، والفردي (الكنكان والشايب) أربعة وتزيد
    private var groups: [Team] {
        // الشطرنج: لاعبين بس (الأبيض والأسود)، بدون فرق
        if v.seats.count == 2 { return [Team(id: "المقاعد", seats: [0, 1])] }
        // البولينج: كل واحد لنفسه (من 2 إلى 4)
        if v.kind == "bowling" { return [Team(id: "المقاعد", seats: Array(0..<min(4, v.seats.count)))] }
        // 99 كلاسيك: فرق من اثنين (ثلاث فرق) أو من ثلاثة (فريقين)
        // فرق الاثنين: فريقين، والثالث بزر «إضافة فريق» (أو لو أحد جالس فيه)
        if (v.kind == "n99" || v.kind == "farkle") && v.seats.count >= 6 && n99Teams(v) == 1 {
            return [Team(id: "الفريق الأول", seats: [0, 3]), Team(id: "الفريق الثاني", seats: [1, 4])] + (thirdTeam ? [Team(id: "الفريق الثالث", seats: [2, 5])] : [])
        }
        // فردي: «المقاعد» بالترتيب، وفرق: الفريقين
        if v.seats.count <= 4 && !teamsMode(v) { return [Team(id: "المقاعد", seats: Array(0..<v.seats.count))] }
        if v.seats.count <= 4 || v.optControls.contains(where: { $0.key == "teams" && $0.value == 1 }) { return [Team(id: "الفريق الأول", seats: [0, 2]), Team(id: "الفريق الثاني", seats: [1, 3])] }
        let last = (0..<v.seats.count).last { v.seat($0) != nil } ?? -1
        if v.kind == "konkan" && v.optTeams {
            var g = [Team(id: "الفريق الأول", seats: [0, 2]), Team(id: "الفريق الثاني", seats: [1, 3])]
            // أحد جالس برا الفرق (من قبل ما تتغير للفرق): يبان عشان المالك يغيّره
            let outside = (4..<v.seats.count).filter { v.seat($0) != nil }
            if !outside.isEmpty { g.append(Team(id: "مقاعد خارج الفرق", seats: outside)) }
            return g
        }
        return [Team(id: "المقاعد", seats: Array(0..<shownSingles(last)))]
    }
    private func shownSingles(_ last: Int) -> Int { min(v.seats.count, max(4 + extraSeats, last + 1)) }

    /// خيار من اثنين (فردي/فرق، عادي/كومبلكس): المالك يغيّره، والباقين يشوفونه بس
    @ViewBuilder private func choice(_ a: String, _ b: String, second: Bool, send: @escaping (Bool) -> Void) -> some View {
        HStack(spacing: 8) {
            ForEach([false, true], id: \.self) { isB in
                let on = isB == second
                SmallButton(isB ? b : a, primary: on, label: "\(isB ? b : a)\(on ? "، محدد" : "")") { if isOwner && !on { send(isB) } }
                    .disabled(!isOwner && !on)
            }
        }
    }

    /// خيارات اللعبة فوق المقاعد
    @ViewBuilder private var options: some View {
        // الخيارين جنب بعض (فردي/فرق، عادي/كومبلكس) بعرض الشاشة
        let teamsOpt = ["ludo", "domino", "trix", "konkan"].contains(v.kind), complexOpt = ["jackaroo", "trix"].contains(v.kind)
        if teamsOpt || complexOpt {
            HStack(spacing: 8) {
                if teamsOpt { Segmented(label: "", choices: ["فردي", "فرق"], value: v.optTeams ? 1 : 0, isOwner: isOwner) { conn.send("setOptions", ["teams": $0 == 1]) } }
                if complexOpt { Segmented(label: "", choices: ["عادي", "كومبلكس"], value: v.optComplex ? 1 : 0, isOwner: isOwner) { conn.send("setOptions", ["complex": $0 == 1]) } }
            }
        }
        // الشطرنج: مستوى الروبوت
        if v.kind == "chess" {
            Note("مستوى الروبوت")
            HStack(spacing: 8) {
                ForEach([(1, "سهل"), (2, "متوسط"), (3, "صعب")], id: \.0) { lv, name in
                    let on = v.optLevel == lv
                    SmallButton(name, primary: on, label: "مستوى الروبوت \(name)\(on ? "، محدد" : "")") { if isOwner && !on { conn.send("setOptions", ["level": lv]) } }
                        .disabled(!isOwner && !on)
                }
            }
        }
        // الدومينو والطرنيب والكونكان: المالك يكتب الرقم اللي تنتهي عنده المباراة
        if v.kind == "domino" || v.kind == "tarneeb" || v.kind == "konkan" {
            if isOwner {
                HalfRow {
                    TextField(tr("نهاية المباراة"), text: $targetText)
                        .keyboardType(.numberPad)
                        .padding(10).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 10))
                        .accessibilityLabel(spokenText("نهاية المباراة، الحالية \(v.optTarget)"))
                    SmallButton("حفظ", primary: true, label: "حفظ نهاية المباراة") {
                        if let n = Int(targetText.filter(\.isNumber)) { conn.send("setOptions", ["target": n]) }
                    }
                }
                .onAppear { targetText = "\(v.optTarget)" }
                .onChange(of: v.optTarget) { targetText = "\($0)" }
            } else {
                Note("نهاية المباراة: \(v.optTarget)")
            }
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            options
            // الألعاب الجديدة (لونو، 99، فاركل، سكوبا): الخادم يرسل الأدوات ونرسمها كما هي
            // الاختيارات والمفاتيح: اثنين في كل سطر بعرض الشاشة، والأرقام كل واحد بسطره (خانة نص الشاشة وجنبها حفظ)
            let picks = v.optControls.filter { $0.kind != "number" && $0.kind != "toggle" }
            ForEach(Array(stride(from: 0, to: picks.count, by: 2)), id: \.self) { i in
                HStack(spacing: 8) {
                    ForEach(picks[i..<min(i + 2, picks.count)], id: \.key) { oc in
                        Segmented(label: oc.label, choices: oc.kind == "toggle" ? ["مطفي", "مفعّل"] : oc.choices, value: oc.value, isOwner: isOwner) { conn.send("setOptions", ["key": oc.key, "value": $0]) }
                    }
                    if i + 1 >= picks.count { Color.clear.frame(maxWidth: .infinity, maxHeight: 1) }
                }
            }
            ForEach(v.optControls.filter { $0.kind == "number" && $0.at != "start" }, id: \.key) { oc in OptControlView(oc: oc, isOwner: isOwner) { conn.send("setOptions", ["key": oc.key, "value": $0]) } }
            SectionTitle("المقاعد")
            // «دق ولد» (البلوت) / «قرعة» (التركس والطرنيب والدومينو) لمالك الطاولة
            if isOwner && drawKinds.contains(v.kind) && (v.kind != "konkan" || v.optTeams) {
                HStack { SmallButton(drawName(v.kind), primary: true) { daq = true }; Spacer() }
            }
            // الكنكان والشايب: حتى 7 مقاعد بدون فرق
            ForEach(groups) { team in
                // «المقاعد» مكتوبة فوق مرة وحدة، فما نكررها
                if team.id != "المقاعد" { Text(trSpoken(team.id)).foregroundColor(Palette.goldSoft).accessibilityAddTraits(.isHeader) }
                ForEach(team.seats, id: \.self) { i in
                    ItemRow {
                        // مكان الصورة محجوز (المقعد الفاضي مكانها فاضي) والاسم سطر واحد: لما يجلس أحد أو يقوم ما يتحرك شي
                        if let m = v.seat(i) { Avatar(uid: v.seatUid(i), name: m.username, size: 32) } else { Color.clear.frame(width: 32, height: 32).accessibilityHidden(true) }
                        // الضغط على اسم اللاعب (شخص): يفتح ملفه الشخصي
                        let who: String? = (v.seat(i).map { !$0.isBot } ?? false) && !v.seatUid(i).isEmpty && !conn.local ? v.seatUid(i) : nil
                        Text(trSpoken("\(seatName(v, i)): \(occupantLabel(v, i))")).lineLimit(1).truncationMode(.tail).frame(maxWidth: .infinity, alignment: .leading)
                            .contentShape(Rectangle())
                            .onTapGesture { if let who { Players.shared.show(who, v.seat(i)?.username) } }
                            .accessibilityAddTraits(who != nil ? .isButton : [])
                            .accessibilityHint(who != nil ? tr("فتح ملفه") : "")
                        if isOwner {
                            if v.seat(i) == nil {
                                SmallButton("دعوة صديق", label: "دعوة صديق للمقعد \(i + 1)") { panel = .invite(i) }.needsNet(conn.local, "دعوة صديق للمقعد \(i + 1)")
                                SmallButton("إضافة لاعب", label: "إضافة لاعب: \(seatName(v, i))") { panel = .add(i) }
                            } else {
                                SmallButton("تغيير", label: "تغيير \(seatName(v, i))") { panel = .change(i) }
                            }
                        }
                    }
                }
            }
            // الكنكان والشايب فردي: زر يضيف مقعد بدل ما تطلع سبعة مقاعد مرة وحدة
            // للمالك بس: فرق الاثنين في 99 «إضافة فريق» (الألعاب اللي فيها أكثر من فريقين)
            if isOwner && addTeamOK && !thirdTeam { HStack { SmallButton("إضافة فريق", label: "إضافة فريق، الفريق الثالث") { extraTeam = true }; Spacer() } }
            if isOwner && v.seats.count > 4 && groups.count == 1 && groups[0].id == "المقاعد" {
                if !(v.kind == "konkan" && v.optTeams) {
                    let shown = shownSingles((0..<v.seats.count).last { v.seat($0) != nil } ?? -1)
                    if shown < v.seats.count { HStack { SmallButton("إضافة مقعد", label: "إضافة مقعد \(shown + 1)") { extraSeats = shown - 3 }; Spacer() } }
                }
            }
            // سطر المشاهدين محجوز دائماً (سطر واحد، وVoiceOver يقرأه كامل): لما يدخل أو يطلع مشاهد ما تنزل الأزرار تحته
            Text(trSpoken("المشاهدون: " + (v.spectators.isEmpty ? "لا أحد" : v.spectators.map { $0.uid == uid ? "\($0.username) (أنت)" : $0.username }.joined(separator: "، "))))
                .font(.system(size: fsT(14))).foregroundColor(Palette.textDim).lineLimit(1).truncationMode(.tail).frame(maxWidth: .infinity, alignment: .leading)
            // «بدء المباراة» يفتح نافذة إعدادات المباراة: فيها وقت كل دور (قائمة منسدلة) وأي إعدادات تنضاف بعدين، ثم «ابدأ»
            if isOwner {
                // البولينج: ما فيه وقت للدور، تبدأ على طول بالقاعة اللي اخترتها من «المظهر»
                MButton("بدء المباراة", .primary, enabled: v.startCounts.contains(v.seats.filter { $0 != nil }.count)) {
                    setup = true
                }
            }
            else { BodyText("بانتظار مالك الطاولة لبدء المباراة") }
        }
        // النافذة لها حالتها الخاصة: كانت تفتح على نسخة قديمة من الاختيار (الكل مطفي، والمفاتيح ما تتحرك)
        .sheet(isPresented: $daq) { DaqWaladSheet(people: daqPeople, kind: v.kind, teams: v.optTeams, conn: conn) { daq = false } }
        .sheet(isPresented: $setup) { StartMatchSheet(v: v, conn: conn) { setup = false } }
        .sheet(item: $panel) { p in
            switch p {
            case .invite(let seat):
                InviteFriendsSheet(tableId: v.id, seat: seat, title: "دعوة صديق للمقعد \(seat + 1)") { panel = nil }
            case .add(let seat):
                Sheet(title: "إضافة لاعب في المقعد \(seat + 1)", onBack: { panel = nil }) {
                    let list = candidates(seat)
                    ForEach(list) { c in MButton(c.label) { conn.send("replace", ["seat": seat, "uid": c.id]); panel = nil } }
                    if list.isEmpty { BodyText("لا يوجد أحد آخر في الطاولة.") }
                    MButton(conn.local ? "إضافة روبوت" : "إضافة روبوت (1 🪙)", .primary, label: conn.local ? "إضافة روبوت" : "إضافة روبوت، عملة واحدة") { conn.send("addBot", ["seat": seat]); panel = nil }
                }
            case .change(let seat):
                Sheet(title: "\(seatName(v, seat)): \(occupantLabel(v, seat))", onBack: { panel = nil }) {
                    let list = candidates(seat)
                    ForEach(list) { c in MButton(c.label) { conn.send("replace", ["seat": seat, "uid": c.id]); panel = nil } }
                    if list.isEmpty { BodyText("لا يوجد أحد آخر في الطاولة.") }
                    let info = v.seat(seat)
                    if info?.isBot != true {
                        MButton(conn.local ? "روبوت مكانه" : "روبوت مكانه (1 🪙)", .primary, label: conn.local ? "روبوت مكانه" : "روبوت مكانه، عملة واحدة") { conn.send("replace", ["seat": seat, "uid": "bot"]); panel = nil }
                    }
                    MButton(info?.isBot == true ? "إزالة الروبوت" : seat == v.mySeat ? "أخلِ مقعدي وأصبح مشاهداً" : "إخلاء المقعد (يصبح مشاهداً)", .danger) {
                        conn.send("vacate", ["seat": seat]); panel = nil
                    }
                }
            }
        }
    }
}

/// قائمة الأصدقاء مع حالة الاتصال (تُحدَّث كل 10 ثوانٍ) وزر دعوة للمتصلين
struct InviteFriendsSheet: View {
    let tableId: String
    let seat: Int?
    let title: String
    let onClose: () -> Void
    @State private var friends: [Friend]?
    @State private var busy = ""

    var body: some View {
        Sheet(title: title, onBack: onClose) {
            // الأصدقاء اللي موجودين في نفس الطاولة (جالسين أو يتفرجون) ما يطلعون في الدعوة
            let outside = (friends ?? []).filter { $0.tableId != tableId }
            if friends == nil { BodyText("جارٍ التحميل…") }
            else if friends!.isEmpty { BodyText("لا يوجد أصدقاء بعد. أضفهم من شاشة الأصدقاء، أو أضف روبوتاً.") }
            else if outside.isEmpty { BodyText("كل أصدقائك موجودين في الطاولة.") }
            ForEach(outside.sorted { $0.online && !$1.online }) { f in
                ItemRow {
                    Text(trSpoken("\(f.username)، \(f.online ? "متصل" : "غير متصل")")).frame(maxWidth: .infinity, alignment: .leading)
                    // غير المتصل تصله الدعوة إشعار على جواله
                    Group {
                        SmallButton("دعوة", enabled: busy != f.uid, label: "دعوة \(f.username)") {
                            busy = f.uid
                            Task { @MainActor in
                                do {
                                    try await Social.inviteFriend(tableId: tableId, uid: f.uid, seat: seat)
                                    // الخادم يعلن للكل «فلان أرسل دعوة إلى فلان» (وتنكتب في الدردشة)، فما نكررها هنا
                                    if seat != nil { onClose() }
                                } catch { Announcer.announce(Social.error(error)) }
                                busy = ""
                            }
                        }
                    }
                }
            }
        }
        .task {
            while !Task.isCancelled {
                if let s = try? await Social.listFriends() { friends = s.friends } else if friends == nil { friends = [] }
                try? await Task.sleep(nanoseconds: 10_000_000_000)
            }
        }
    }
}

private struct MatchGroup: Identifiable { let id: Int; let hands: [HandRecord] }
private struct Numbered: Identifiable { let id: Int; let record: HandRecord }

private let LEVELS = [2: "دبل", 3: "ثري", 4: "فور"]

/// سجل المباراة: كل صكة بأبناطها ثم مشاريعها ثم نقاطها، كلٌّ في سطر — فقرة واحدة تُقرأ دفعة واحدة
struct HistoryView: View {
    let history: [HandRecord]
    let onClose: () -> Void

    private func lines(_ r: HandRecord, _ n: Int) -> String {
        let level = r.gahwa ? "قهوة" : LEVELS[r.level] ?? ""
        let tm = { (x: Int) in r.teams[safe: x] ?? "" }
        let p = r.projects ?? []
        let projects = (p[safe: 0] ?? 0) != 0 || (p[safe: 1] ?? 0) != 0 ? "\(tm(0)) \(p[0])، \(tm(1)) \(p[1])" : "لا توجد"
        return ([
            "الصكة \(n): \(r.contract)\(level.isEmpty ? "" : " \(level)")\(r.kaboot != nil ? "، كبوت" : "").",
            "المشتري: \(r.buyer) (\(tm(r.buyerTeam))).",
            "الأبناط: \(tm(0)) \(r.abnat[safe: 0] ?? 0)، \(tm(1)) \(r.abnat[safe: 1] ?? 0).",
            "المشاريع: \(projects).",
            "النقاط: \(tm(0)) \(r.points[safe: 0] ?? 0)، \(tm(1)) \(r.points[safe: 1] ?? 0).",
        ] + (r.qaid.map { q in ["التسجيلة: \(q.by) سجّل على \(q.target)، \(q.kind)، \(q.correct ? "صحيحة" : "غلط")."] } ?? [])).joined(separator: "\n")
    }

    var body: some View {
        Sheet(title: "السجل", onBack: onClose) {
            if history.isEmpty { BodyText("لم تنتهِ أي صكة بعد") }
            let matches = Dictionary(grouping: history, by: \.match).sorted { $0.key > $1.key }.map { MatchGroup(id: $0.key, hands: $0.value) }
            ForEach(matches) { m in
                let match = m.id
                let hands = m.hands
                let t0 = hands.reduce(0) { $0 + ($1.points[safe: 0] ?? 0) }
                let t1 = hands.reduce(0) { $0 + ($1.points[safe: 1] ?? 0) }
                Text(trSpoken("المباراة \(match): \(hands[0].teams[safe: 0] ?? "") \(t0)، \(hands[0].teams[safe: 1] ?? "") \(t1)"))
                    .foregroundColor(Palette.goldSoft).accessibilityAddTraits(.isHeader)
                ForEach(hands.enumerated().map { Numbered(id: $0.offset, record: $0.element) }) { n in
                    Text(trSpoken(lines(n.record, n.id + 1)))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(10).background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 10))
                }
            }
        }
    }
}

/// زر المحادثة الصوتية — للاعبين والمشاهدين.
/// ضغطة: فتح/كتم الميكروفون. ومن إجراءات VoiceOver (أو الضغط المطول): انضمام/مغادرة.
/// بعد ما تلعب ورقة: مؤشر VoiceOver ينتقل لزر الميكروفون بصمت (اسمه مخفي لحظات)،
/// فتسمع ورقتك وباقي اللعب بدل اسم الزر، ويُقرأ عادي لما تحرك المؤشر.
final class MicFocus: ObservableObject {
    static let shared = MicFocus()
    @Published private(set) var request = 0
    @Published private(set) var silent = false

    func take() {
        guard UIAccessibility.isVoiceOverRunning else { return }
        silent = true
        Announcer.interruptNextEvents()
        request += 1
        let n = request
        DispatchQueue.main.asyncAfter(deadline: .now() + 4) { if self.request == n { self.silent = false } }
    }
}

struct VoiceButton: View {
    let tableId: String
    let uid: String
    /// البولينج: علامة ميكروفون صغيرة بس (بلا كتابة)، والحالة لقارئ الشاشة
    var iconOnly = false
    /// بلوت «أوراق كبيرة»: علامة ميكروفون بنفس شكل أزرار أعلى الطاولة
    var glass = false
    @ObservedObject private var voice = Voice.shared
    @ObservedObject private var micFocus = MicFocus.shared
    @AccessibilityFocusState private var focused: Bool

    var body: some View {
        // أثناء إعادة الاتصال الصامتة يبقى الزر على حاله: في المحادثة والميكروفون مغلق
        let joined = voice.joined || voice.reconnecting
        let muted = voice.muted || voice.reconnecting
        let status = voice.busy && !voice.reconnecting ? "جارٍ الاتصال بالمحادثة الصوتية" : !joined ? "المحادثة الصوتية: اضغط مطولاً للانضمام" : muted ? "الميكروفون مغلق" : "الميكروفون مفتوح"
        // نفس ألوان زر الميكروفون في التطبيق الحالي: ذهبي مفتوح، وأخضر بإطار ذهبي مغلق، وباهت خارج المحادثة
        let on = joined && !muted
        Group {
            if glass {
                TableIcon.face(joined && muted ? "mic.slash.fill" : "mic.fill")
                    .foregroundColor(!joined ? Palette.textDim : muted ? Palette.goldSoft : Palette.green900)
                    .background(on ? Palette.gold : Palette.green700)
                    .overlay(LinearGradient(colors: [.white.opacity(0.22), .clear, .black.opacity(0.18)], startPoint: .top, endPoint: .bottom).allowsHitTesting(false))
                    .clipShape(RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold, lineWidth: 1))
                    .shadow(color: .black.opacity(0.5), radius: 5, y: 4)
            } else {
        Text(iconOnly ? "🎤" : trSpoken("🎤 \(status)"))
            // سطر واحد بخط أصغر (كان ياخذ سطرين): لو ما كفّى يصغر الخط شوي بدل ما ينزل سطر ثاني
            .font(.system(size: iconOnly ? 18 : fsT(11), weight: .bold))
            .lineLimit(1).minimumScaleFactor(0.75)
            .padding(.horizontal, iconOnly ? 0 : 10).padding(.vertical, iconOnly ? 0 : 5)
            .frame(width: iconOnly ? 44 : nil, height: iconOnly ? 44 : nil)
            // على قد الكلام مثل الأندرويد (كان maxWidth يمدّه لين ٢٦٠ فيغطي الشاشة تحت)
            .frame(minHeight: iconOnly ? 44 : 32)
            .fixedSize()
            .foregroundColor(!joined ? Palette.textDim : muted ? Palette.gold : Palette.green900)
            .background(on ? Palette.gold : Palette.green700)
            .clipShape(RoundedRectangle(cornerRadius: iconOnly ? 22 : 20))
            .overlay(RoundedRectangle(cornerRadius: iconOnly ? 22 : 20).stroke(Palette.gold, lineWidth: joined && muted ? 2 : 1))
            }
        }
            .contentShape(Rectangle())
            .onTapGesture(perform: toggleMute)
            .onLongPressGesture(perform: toggleJoin)
            .accessibilityElement(children: .ignore)
            // صامت بعد لعب ورقة: بلا أي نص
            .accessibilityLabel(spokenText(micFocus.silent ? "" : status))
            // صامت بعد لعب ورقة: ما ينطق شي أبداً (ولا «زر»)، عشان تسمع لعب اللي بعدك
            .accessibilityAddTraits(micFocus.silent ? [] : .isButton)
            .accessibilityRemoveTraits(micFocus.silent ? [.isButton, .isStaticText] : [])
            .accessibilityAction { toggleMute() }
            .accessibilityAction(named: Text(trSpoken(voice.joined ? "الخروج من المحادثة الصوتية" : "الانضمام للمحادثة الصوتية"))) { toggleJoin() }
            .accessibilityFocused($focused)
            .onChange(of: micFocus.request) { _ in focused = true }
    }

    private func toggleMute() {
        guard !voice.busy else { return }
        // خرجت بنفسك: الضغطة العادية لا تعيدك، العودة بالضغط المطول فقط
        if !voice.joined { Announcer.announce("للانضمام للمحادثة الصوتية اضغط ضغطة مطولة"); return }
        Voice.shared.setMuted(!voice.muted)
    }

    private func toggleJoin() {
        guard !voice.busy else { return }
        if voice.joined { Voice.shared.leave() } else { Voice.shared.join(tableId, uid: uid) }
    }
}

/// إعدادات المباراة قبل ما تبدأ: وقت كل دور، وخيارات الباقة الاحترافية في البلوت.
/// نفس النافذة من «بدء المباراة» في صفحة المقاعد، ومن «مباراة جديدة» بعد ما تخلص المباراة.
/// لها حالتها الخاصة (كانت تفتح على نسخة قديمة من الاختيار لما كانت حالتها في الصفحة)
/// شرح مفاتيح اللعبة في إعدادات المباراة (لقارئ الشاشة)
func optToggleHelp(_ key: String) -> String {
    switch key {
    case "doubles": return "أكثر من 30 ورقة والباقين أقل من 10 نقطتين، والديمن كله نقطتين، والسبعات الأربع 3 نقاط"
    case "three": return "اللي يطلع له فاركل ثلاث أدوار ورا بعض ينقص من مجموعه 1000"
    case "minBank": return "بعد أول دخول، كل حفظ لازم يكون على الأقل هالرقم. بدون: ما فيه حد"
    default: return ""
    }
}

struct StartMatchSheet: View {
    let v: TableView
    @ObservedObject var conn: TableConnection
    let close: () -> Void
    @ObservedObject private var session = Session.shared
    @State private var turnLimit = 0
    /// الشطرنج: ساعة لكل لاعب بدل مؤقت الدور (يبقى اختيار المباراة اللي قبلها)
    @State private var chessMins: Int
    @State private var manual: Bool
    @State private var qaid: Bool
    @State private var freeQaid: Bool
    @State private var pickProject: Bool
    @State private var sawa = true
    @State private var autoLast = true
    /// التريكس فرق: كشف أوراق ٢ في عقد التركس (يبقى اختيار المباراة اللي قبلها)
    @State private var twos: Bool
    /// مفاتيح اللعبة (المضاعفات في السكوبا الإسبانية، ثلاث فاركل): هنا مع المؤقت بدل صفحة المقاعد
    @State private var tog: [String: Bool]
    private var toggles: [TableView.OptControl] { v.optControls.filter { $0.kind == "toggle" } }
    /// أرقام إعدادات المباراة (أقل حفظ في فاركل): قائمة، و٠ = بدون
    @State private var nums: [String: Int]
    private var startNums: [TableView.OptControl] { v.optControls.filter { $0.kind == "number" && $0.at == "start" } }
    private func numLabel(_ n: Int) -> String { n == 0 ? "بدون" : "\(n)" }
    private var pro: Bool { session.profile?.isPro == true }

    init(v: TableView, conn: TableConnection, close: @escaping () -> Void) {
        self.v = v; self.conn = conn; self.close = close
        // خيارات المباراة اللي قبلها تبقى محددة (يقدر يغيرها)
        _manual = State(initialValue: v.manualProjects)
        _qaid = State(initialValue: v.qaid)
        _freeQaid = State(initialValue: v.freeQaid)
        _pickProject = State(initialValue: v.pickProject)
        _twos = State(initialValue: v.optTwos)
        _chessMins = State(initialValue: v.chessMins)
        _tog = State(initialValue: Dictionary(v.optControls.filter { $0.kind == "toggle" }.map { ($0.key, $0.value == 1) }, uniquingKeysWith: { a, _ in a }))
        _nums = State(initialValue: Dictionary(v.optControls.filter { $0.kind == "number" && $0.at == "start" }.map { ($0.key, $0.value) }, uniquingKeysWith: { a, _ in a }))
    }

    var body: some View {
        Sheet(title: "إعدادات المباراة", onBack: { close() }) {
            if v.kind == "chess" {
            Menu {
                ForEach(CHESS_MINS, id: \.self) { m in
                    Button(m == chessMins ? "✓ \(chessMinsLabel(m))" : chessMinsLabel(m)) { chessMins = m }
                }
            } label: {
                Text(trSpoken("ساعة الشطرنج: \(chessMinsLabel(chessMins)) ▾"))
                    .font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.text)
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold.opacity(0.6), lineWidth: 1))
            }
            .accessibilityLabel(spokenText("ساعة الشطرنج، \(chessMinsLabel(chessMins))"))
            Note("كل لاعب له نفس الوقت، وساعته تمشي بس وقت دوره. اللي يخلص وقته يخسر، إلا لو خصمه ما معه إلا الملك فتصير تعادل.")
            } else {
            Menu {
                ForEach(TURN_LIMITS, id: \.self) { s in
                    Button(s == turnLimit ? "✓ \(turnLimitLabel(s))" : turnLimitLabel(s)) { turnLimit = s }
                }
            } label: {
                Text(trSpoken("وقت كل دور: \(turnLimitLabel(turnLimit)) ▾"))
                    .font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.text)
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold.opacity(0.6), lineWidth: 1))
            }
            .accessibilityLabel(spokenText("وقت كل دور، \(turnLimitLabel(turnLimit))"))
            Note("لو خلص وقت اللاعب، الروبوت يلعب عنه أفضل حركة.")
            }
            ForEach(toggles, id: \.key) { oc in
                SwitchRow(label: oc.label, isOn: tog[oc.key] == true, onChange: { tog[oc.key] = $0 }, description: optToggleHelp(oc.key))
            }
            ForEach(startNums, id: \.key) { oc in
                let cur = nums[oc.key] ?? oc.value
                Menu {
                    ForEach(Array(stride(from: oc.min, through: oc.max, by: Swift.max(1, oc.step))), id: \.self) { n in
                        Button(n == cur ? "✓ \(numLabel(n))" : numLabel(n)) { nums[oc.key] = n }
                    }
                } label: {
                    Text(trSpoken("\(oc.label): \(numLabel(cur)) ▾"))
                        .font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.text)
                        .frame(maxWidth: .infinity, minHeight: 50)
                        .background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 14))
                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold.opacity(0.6), lineWidth: 1))
                }
                .accessibilityLabel(spokenText("\(oc.label)، \(numLabel(cur))"))
                if !optToggleHelp(oc.key).isEmpty { Note(optToggleHelp(oc.key)) }
            }
            if v.kind == "trix" && v.optTeams {
                SwitchRow(label: "كشف الثنينات", isOn: twos, onChange: { twos = $0 })
            }
            if v.kind == "baloot" {
                if pro {
                    SwitchRow(label: "إعلان المشاريع يدوي", isOn: manual, onChange: { manual = $0; if !$0 { pickProject = false } })
                    SwitchRow(label: "القيد والقطع", isOn: qaid, onChange: { qaid = $0 })
                    if qaid { SwitchRow(label: "قيد حر، تحديد الأوراق يدوي", isOn: freeQaid, onChange: { freeQaid = $0 }, description: "المسجّل يشوف الأكلات والأوراق الباقية، ويحدد نوع الغلط والورقة اللي تثبته خلال 15 ثانية. لو اختار غلط تنحسب عليه") }
                    if qaid && freeQaid { SwitchRow(label: "تحديد المشروع يدوي", isOn: pickProject, onChange: { pickProject = $0; if $0 { manual = true } }, description: "اللاعب يحدد أوراق مشروعه بنفسه وقت الفرش، والناقص أو الغلط ينمسك بتسجيلة «مشروع غلط». يشغّل معه إعلان المشاريع يدوي") }
                    SwitchRow(label: "زر سوا", isOn: sawa, onChange: { sawa = $0 })
                    SwitchRow(label: "السحب التلقائي للورقة الأخيرة", isOn: autoLast, onChange: { autoLast = $0 })
                    Note("🔒 هذي الخيارات تتفعل بس لو كل اللاعبين مشتركين في الباقة، وتنضبط قبل بداية المباراة بس. بعد ما تبدأ يتغير المؤقت فقط.")
                } else if session.profile?.proAccess == true {
                    Note("👑 إعلان المشاريع يدوي، والقيد والقطع، وتغيير المؤقت أثناء اللعب: للمشتركين في الباقة الاحترافية.")
                }
            }
            MButton("ابدأ", .primary, enabled: v.startCounts.contains(v.seats.filter { $0 != nil }.count)) {
                close()
                for oc in toggles { let on = tog[oc.key] == true; if on != (oc.value == 1) { conn.send("setOptions", ["key": oc.key, "value": on ? 1 : 0]) } }
                for oc in startNums { let n = nums[oc.key] ?? oc.value; if n != oc.value { conn.send("setOptions", ["key": oc.key, "value": n]) } }
                conn.send("start", ["turnLimit": v.kind == "chess" ? 0 : turnLimit, "chessClock": v.kind == "chess" ? chessMins : 0, "manualProjects": pro && manual, "qaid": pro && qaid, "freeQaid": pro && qaid && freeQaid, "pickProject": pro && qaid && freeQaid && pickProject, "sawa": !pro || sawa, "autoLast": !pro || autoLast, "twos": twos])
            }
        }
    }
}

/// زر «مباراة جديدة» بعد ما تخلص المباراة (لكل الألعاب): يفتح نفس نافذة إعدادات المباراة
struct NewMatchButton: View {
    let label: String
    let v: TableView
    @ObservedObject var conn: TableConnection
    var small = false
    @State private var setup = false
    var body: some View {
        Group {
            if small { SmallButton(label, primary: true) { setup = true } }
            else { MButton(label, .primary) { setup = true } }
        }
        .sheet(isPresented: $setup) { StartMatchSheet(v: v, conn: conn) { setup = false } }
    }
}

/// اسم المقعد: في الشطرنج «اللاعب الأول (الأبيض)» و«اللاعب الثاني (الأسود)»، وفي الباقي «المقعد ٣»
func seatName(_ v: TableView, _ i: Int) -> String {
    if v.kind == "chess" { return i == 0 ? "اللاعب الأول (الأبيض)" : "اللاعب الثاني (الأسود)" }
    // فردي: «المقعد الأول، الثاني…»
    if !teamsMode(v) { return "المقعد \(i < SEAT_ORDINALS.count ? SEAT_ORDINALS[i] : "\(i + 1)")" }
    return "المقعد \(i + 1)"
}

private let SEAT_ORDINALS = ["الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع"]

/// اللعبة فرق الحين (البلوت والطرنيب والجاكارو دايماً، والباقي حسب اختيار فردي/فرق)
func teamsMode(_ v: TableView) -> Bool {
    switch v.kind {
    case "baloot", "tarneeb", "jackaroo": return true
    case "ludo", "domino", "trix", "konkan": return v.optTeams
    default: return v.optControls.contains { $0.key == "teams" && $0.value >= 1 }
    }
}

/// 99 كلاسيك: 0 فردي، 1 فرق من اثنين، 2 فرق من ثلاثة
func n99Teams(_ v: TableView) -> Int { v.optControls.first { $0.key == "teams" }?.value ?? 0 }

/// خانة الرقم وزر الحفظ في نص الشاشة
struct HalfRow<C: View>: View {
    @ViewBuilder let content: () -> C
    var body: some View {
        HStack(spacing: 8) {
            HStack(spacing: 8) { content() }.frame(maxWidth: .infinity)
            Color.clear.frame(maxWidth: .infinity, maxHeight: 1).accessibilityHidden(true)
        }
    }
}

/// اختيار من خيارين أو أكثر في شريط واحد بعرض محدد: المحدد ذهبي. للمالك يغيّر، والباقين يشوفون بس
struct Segmented: View {
    let label: String
    let choices: [String]
    let value: Int
    let isOwner: Bool
    let send: (Int) -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            if !label.isEmpty { Text(tr(label)).font(.system(size: 12)).foregroundColor(Palette.textDim).lineLimit(1).accessibilityHidden(true) }
            HStack(spacing: 0) {
                ForEach(Array(choices.enumerated()), id: \.offset) { i, name in
                    let on = i == value
                    Button { if isOwner && !on { send(i) } } label: {
                        Text(tr(name)).font(.system(size: 13, weight: .bold)).lineLimit(1).minimumScaleFactor(0.75)
                            .foregroundColor(on ? Palette.green900 : Palette.text)
                            .frame(maxWidth: .infinity, minHeight: 38).padding(.horizontal, 3)
                            .background(on ? Palette.gold : Palette.green700)
                    }
                    .buttonStyle(.plain)
                    .disabled(!isOwner && !on)
                    .accessibilityLabel(spokenText("\(label.isEmpty ? "" : "\(label): ")\(name)\(on ? "، محدد" : "")"))
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Palette.gold.opacity(0.5), lineWidth: 1))
        }
        .frame(maxWidth: .infinity)
    }
}

/// أداة خيار من الخادم: أزرار اختيار، أو رقم بزر حفظ، أو مفتاح
private struct OptControlView: View {
    let oc: TableView.OptControl
    let isOwner: Bool
    let send: (Int) -> Void
    @State private var text = ""
    var body: some View {
        switch oc.kind {
        case "choice":
            VStack(alignment: .leading, spacing: 4) {
                Note(oc.label)
                HStack(spacing: 8) {
                    ForEach(Array(oc.choices.enumerated()), id: \.offset) { i, name in
                        let on = i == oc.value
                        SmallButton(name, primary: on, label: "\(oc.label): \(name)\(on ? "، محدد" : "")") { if isOwner && !on { send(i) } }
                            .disabled(!isOwner && !on)
                    }
                }
            }
        case "toggle":
            let on = oc.value == 1
            HStack(spacing: 8) {
                SmallButton(on ? "مفعّل" : "مطفي", primary: on, label: "\(oc.label)، \(on ? "مفعّل" : "مطفي")") { if isOwner { send(on ? 0 : 1) } }
                    .disabled(!isOwner)
                Note(oc.label)
            }
        default:
            if isOwner {
                HalfRow {
                    TextField(tr("\(oc.label) (\(oc.min) إلى \(oc.max))"), text: $text)
                        .keyboardType(.numberPad)
                        .padding(10).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 10))
                        .accessibilityLabel(spokenText("\(oc.label)، الحالي \(oc.value)، من \(oc.min) إلى \(oc.max)"))
                    SmallButton("حفظ", primary: true, label: "حفظ \(oc.label)") { if let n = Int(text.filter(\.isNumber)) { send(n) } }
                }
                .onAppear { text = "\(oc.value)" }
                .onChange(of: oc.value) { text = "\($0)" }
            } else {
                Note("\(oc.label): \(oc.value)")
            }
        }
    }
}
