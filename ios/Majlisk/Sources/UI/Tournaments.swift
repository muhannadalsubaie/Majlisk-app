import SwiftUI
import FirebaseAuth

private let cardBg = Color(red: 0x12 / 255, green: 0x39 / 255, blue: 0x2C / 255)
private let liveRed = Color(red: 0xE5 / 255, green: 0x48 / 255, blue: 0x4D / 255)
private let winGreen = Color(red: 0x2F / 255, green: 0xA8 / 255, blue: 0x4F / 255)

/// تبويب «البطولات»: كل البطولات للكل (الجدول والنتايج والتفرج)، وإنشاء بطولة للمشترك، وبطولة عامة للمطور
struct ToursScreen: View {
    let profile: Profile?
    let navigate: (Route) -> Void
    let openTable: (String) -> Void
    @ObservedObject private var tours = Tours.shared
    @State private var openId: String?
    @State private var creating = 0 // ١ بطولة أصدقاء، ٢ بطولة عامة (المطور)
    /// ٠ مباشر، ١ بطولاتي، ٢ البطولات، ٣ النتائج (يبقى مكانه لما ترجع من صفحة بطولة)
    @State var tab = 0
    var body: some View {
        Group {
            if creating != 0 { TourCreateScreen(open: creating == 2, onBack: { creating = 0 }) { id in creating = 0; openId = id } }
            else if let openId { TourPage(id: openId, onBack: { self.openId = nil }, openTable: openTable).id(openId) }
            else { ToursList(profile: profile, navigate: navigate, tab: $tab, openTable: openTable, onOpen: { openId = $0 }, onCreate: { creating = $0 }) }
        }
        .onAppear { take() }
        .onChange(of: tours.openId) { _ in take() }
    }
    private func take() { if let id = tours.openId { openId = id; creating = 0; tours.openId = nil } }
}

private func phaseText(_ phase: String, _ open: Bool) -> String {
    switch phase {
    case "run": return "شغالة"
    case "done": return "انتهت"
    case "cancel": return "انلغت"
    default: return open ? "التسجيل مفتوح" : "تنتظر الموافقات"
    }
}

private struct Pill: View {
    let text: String; let color: Color
    var body: some View {
        Text(tr(text)).font(.system(size: 12, weight: .bold)).foregroundColor(color)
            .padding(.horizontal, 8).padding(.vertical, 2)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(color.opacity(0.6), lineWidth: 1))
    }
}

private struct ToursList: View {
    let profile: Profile?
    let navigate: (Route) -> Void
    @Binding var tab: Int
    let openTable: (String) -> Void
    let onOpen: (String) -> Void
    let onCreate: (Int) -> Void
    @ObservedObject private var tours = Tours.shared
    @State private var list: [JSON]?
    @State private var err: String?
    var body: some View {
        Screen {
            TopBar("البطولات", onBack: { navigate(.menu) }, tabRoot: true)
            Segmented(label: "", choices: ["مباشر", "بطولاتي", "البطولات", "النتائج"], value: tab, isOwner: true) { tab = $0 }
            if tab == 1 { create }
            if let err { Note(err) }
            if let list { rows(list) } else if err == nil { Note("جارٍ التحميل…") }
        }
        .task(id: tours.bump) {
            while !Task.isCancelled {
                do { list = try await Tours.list(); err = nil } catch { if list == nil { err = Tours.error(error) } }
                // «مباشر»: النتايج تتحدث أسرع
                try? await Task.sleep(nanoseconds: tab == 0 ? 15_000_000_000 : 30_000_000_000)
            }
        }
    }

    @ViewBuilder private var create: some View {
        if profile?.isPro == true {
            MButton(tours.quota?.button("➕ إنشاء بطولة") ?? "➕ إنشاء بطولة", .primary, enabled: tours.quota?.full != true) { onCreate(1) }
                .task(id: tours.bump) { await Tours.loadQuota() }
        } else { Note("إنشاء البطولات للمشتركين في الباقة، والمشاركة والتفرج للكل.") }
        if profile?.dev == true { MButton("📣 بطولة عامة (للمطور)") { onCreate(2) } }
    }

    private func ended(_ t: JSON) -> Bool { ["done", "cancel"].contains(t.str("phase")) }

    @ViewBuilder private func rows(_ l: [JSON]) -> some View {
        switch tab {
        case 0: section(l.filter { !$0.objs("lives").isEmpty }, empty: "ما فيه مباريات مباشرة الحين.")
        case 1:
            let my = l.filter { $0.bool("isOwner") || $0.bool("joined") || $0.bool("invited") }
            let old = my.filter { ended($0) }
            if my.isEmpty { Note("ما عندك بطولات الحين.") }
            section(my.filter { !ended($0) && $0.bool("isOwner") }, title: "بطولات أنشأتها")
            section(my.filter { !ended($0) && !$0.bool("isOwner") }, title: "بطولات مسجل فيها")
            section(old, title: "انتهت وانلغت", note: "تختفي بعد 24 ساعة.")
        case 2: section(l.filter { !ended($0) }, empty: "ما فيه بطولات الحين.")
        default: section(l.filter { $0.str("phase") == "done" }.sorted { $0.num("endedAt") > $1.num("endedAt") }, empty: "ما فيه بطولات خلصت في آخر 24 ساعة.")
        }
    }

    @ViewBuilder private func section(_ l: [JSON], title: String = "", note: String = "", empty: String = "") -> some View {
        if l.isEmpty { if !empty.isEmpty { Note(empty) } } else {
            if !title.isEmpty { SectionTitle(title) }
            if !note.isEmpty { Note(note) }
            ForEach(Array(l.enumerated()), id: \.offset) { _, t in
                TourRow(t: t, tab: tab, watch: { watch(t.str("id"), $0) }) { onOpen(t.str("id")) }
            }
        }
    }

    private func watch(_ id: String, _ match: String) {
        Task { @MainActor in
            do { let tid = try await Tours.act("watch", id, ["match": match]).str("tableId"); if !tid.isEmpty { openTable(tid) } }
            catch { Announcer.announce(Tours.error(error)) }
        }
    }
}

/// بطاقة البطولة: الضغط عليها يفتح صفحتها. وتحتها (حسب التبويب) المباريات المباشرة، أو التسجيل والمواعيد
private struct TourRow: View {
    let t: JSON
    let tab: Int
    let watch: (String) -> Void
    let onClick: () -> Void

    private var phase: String { t.str("phase") }
    private var joined: Bool { t.bool("joined") || t.bool("isOwner") }
    private var friend: Bool { t.bool("friend") && !joined }
    private var now: Double { Date().timeIntervalSince1970 * 1000 }
    private var canJoin: Bool {
        guard let o = t.obj("open"), !t.bool("joined") else { return false }
        return o.num("openAt") <= now && now < o.num("closeAt") && o.int("count") < o.int("max")
    }
    private var state: String {
        if t.bool("invited") && phase == "invite" { return "تنتظر ردك" }
        if t.int("live") > 0 { return "مباشر" }
        guard phase == "invite" else { return phaseText(phase, false) }
        guard let o = t.obj("open") else { return "تنتظر" }
        return o.num("openAt") > now ? "التسجيل قريب" : canJoin || t.bool("joined") ? "التسجيل مفتوح" : "تنتظر"
    }
    private var stateColor: Color {
        switch state {
        case "مباشر": return liveRed
        case "التسجيل مفتوح", "شغالة": return winGreen
        case "انتهت", "انلغت": return Palette.textDim
        default: return Palette.gold
        }
    }
    private var lines: [String] {
        var out = ["\(t.str("game"))، \(Tours.formatName(t.str("format")))، \(t.int("teams")) \(t.int("teamSize") == 2 ? "فريق" : "لاعب")"]
        if tab == 0 { return out }
        if tab == 2 { out.append("المنظم \(t.str("owner"))") }
        if phase == "done" {
            if tab == 3 { out += places.map { "\($0.1): \($0.2)" } }
            else if !t.str("champ").isEmpty { out.append("البطل \(t.str("champ"))") }
        } else if phase == "invite" {
            let o = t.obj("open")
            if let o {
                out.append(o.num("openAt") > now ? "التسجيل يفتح \(Tours.whenText(o.num("openAt")))، وينقفل \(Tours.whenText(o.num("closeAt")))." : "التسجيل مفتوح لين \(Tours.whenText(o.num("closeAt"))).")
            }
            if t.num("startAt") > 0 { out.append("تبدأ \(Tours.whenText(t.num("startAt")))") }
            else if o == nil { out.append("تبدأ أول ما يكتمل العدد") }
        } else if tab == 1 && t.num("myNext") > 0 { out.append("مباراتك الجاية \(Tours.whenText(t.num("myNext")))") }
        else if t.num("next") > 0 { out.append("المباراة الجاية \(Tours.whenText(t.num("next")))") }
        return out
    }
    /// (الميدالية، المركز، الاسم)
    private var places: [(String, String, String)] {
        [("🥇", "الأول", t.str("champ")), ("🥈", "الثاني", t.str("second")), ("🥉", "الثالث", t.str("third"))].filter { !$0.2.isEmpty }
    }
    private var spoken: String {
        let tags = (joined && tab != 1 ? ["أنت فيها"] : []) + (friend ? ["فيها أخوياك"] : [])
        return ([t.str("name"), state] + tags + lines.map { $0.hasSuffix(".") ? String($0.dropLast()) : $0 }).joined(separator: "، ")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(action: onClick) { head.contentShape(Rectangle()) }
                .buttonStyle(.plain)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(spoken))
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { onClick() }
            if tab == 0 { ForEach(Array(t.objs("lives").enumerated()), id: \.offset) { _, m in LiveLine(m: m) { watch(m.str("id")) } } }
            if tab == 2 { extra }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
        .background(cardBg).clipShape(RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(joined ? Palette.gold : Palette.gold.opacity(0.18), lineWidth: joined ? 1.5 : 1))
    }

    private var head: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Text("🏆").font(.system(size: 22))
                Text(t.str("name")).font(.system(size: fs(17), weight: .heavy)).foregroundColor(Palette.text).lineLimit(1)
                Spacer()
                Pill(text: state, color: stateColor).fixedSize()
            }
            ForEach(Array((tab == 3 ? Array(lines.prefix(1)) : lines).enumerated()), id: \.offset) { _, x in
                Text(tr(x)).font(.system(size: fs(13))).foregroundColor(Palette.textDim).multilineTextAlignment(.leading)
            }
            if tab == 3 {
                ForEach(places, id: \.1) { p in Text("\(p.0) \(p.2)").font(.system(size: fs(14))).foregroundColor(Palette.text) }
            }
            if (joined && tab != 1) || friend {
                HStack(spacing: 6) {
                    if joined && tab != 1 { Pill(text: "أنت فيها", color: Palette.gold) }
                    if friend { Pill(text: "فيها أخوياك", color: winGreen) }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder private var extra: some View {
        let rounds = t.objs("rounds")
        if !rounds.isEmpty && !t.bool("instant") {
            Text(trSpoken(rounds.map { "\($0.str("label")): \(Tours.whenText($0.num("at")))" }.joined(separator: "\n")))
                .font(.system(size: fs(13))).foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading).modifier(Inset())
        }
        if let o = t.obj("open") {
            HStack(spacing: 8) {
                Text(trSpoken("المسجلين \(o.int("count")) من \(o.int("max"))")).font(.system(size: fs(13))).foregroundColor(Palette.text)
                Spacer()
                // التسجيل من صفحتها (فردي أو مع شريك)
                if canJoin { SmallButton("سجّل", primary: true, label: "سجّل في \(t.str("name"))", action: onClick) }
            }
            .modifier(Inset())
        }
    }
}

private struct Inset: ViewModifier {
    func body(content: Content) -> some View {
        content.padding(.horizontal, 11).padding(.vertical, 8).background(Color.black.opacity(0.25)).clipShape(RoundedRectangle(cornerRadius: 11))
    }
}

/// مباراة مباشرة: مين ضد مين والنتيجة، والضغط يدخلك الطاولة متفرج (أو مقعدك لو هي مباراتك)
private struct LiveLine: View {
    let m: JSON
    let go: () -> Void
    var body: some View {
        let score = m.str("score").isEmpty ? (m.str("st") == "open" ? "الطاولة مفتوحة، بتبدأ بعد شوي" : "") : m.str("score")
        let button = m.bool("mine") ? "ادخل" : "تفرج"
        let who = "\(m.str("a")) ضد \(m.str("b"))"
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(m.str("label"))).font(.system(size: fs(12))).foregroundColor(Palette.goldSoft)
                Text(tr(who)).font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.text)
                if !score.isEmpty { Text(tr(score)).font(.system(size: fs(12))).foregroundColor(Palette.textDim) }
            }
            .multilineTextAlignment(.leading)
            Spacer(minLength: 0)
            SmallButton(button, primary: true, action: go)
        }
        .modifier(Inset())
        .contentShape(Rectangle()).onTapGesture(perform: go)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(button)، \(m.str("label"))، \(who)" + (score.isEmpty ? "" : "، \(score)")))
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { go() }
    }
}

// ───── صفحة البطولة ─────

struct Entrant { let id: String; let name: String; let uids: [String]; let names: [String]; let me: Bool }

private func sideName(_ e: Entrant?, _ name: String, _ hint: String) -> String {
    if let e, !e.names.isEmpty { return e.names.joined(separator: " و") }
    return name.isEmpty ? (hint.isEmpty ? "لسا ما انعرف" : hint) : name
}

private func matchSentence(_ m: JSON, _ ea: Entrant?, _ eb: Entrant?) -> String {
    let a = sideName(ea, m.str("a"), m.str("ha")), b = sideName(eb, m.str("b"), m.str("hb"))
    let st = m.str("st"), label = m.str("label")
    let head = "\(label): \(a) ضد \(b)"
    let score = m.ints("score")
    if m.bool("bye") { return "\(label): \(a) تأهل مباشر" }
    switch st {
    case "done":
        let w = m.str("win") == "a" ? a : b
        return head + "، فاز \(w)" + (m.bool("forfeit") ? " لغياب الخصم" : score.count == 2 ? "، النتيجة \(score[0]) مقابل \(score[1])" : "")
    case "live": return "\(head)، مباشر الحين"
    case "open": return "\(head)، الطاولة مفتوحة"
    default: return head + (m.num("at") > 0 ? "، \(Tours.whenText(m.num("at")))" : "") + (m.bool("postponed") ? "، مؤجلة" : "")
    }
}

struct TourPage: View {
    let id: String
    let onBack: () -> Void
    let openTable: (String) -> Void
    @ObservedObject private var tours = Tours.shared
    @State private var t: JSON?
    @State private var err: String?
    @State private var busy = false
    @State private var reload = 0
    @State private var tab: Int?
    @State private var confirmCancel = false
    @State private var partner = ""
    /// المنظّم يغيّر موعد جولة
    @State private var roundEdit: RoundEdit?

    var body: some View {
        Screen {
            TopBar(t?.str("name") ?? "البطولة", onBack: onBack)
            if let v = t { content(v) } else { Note(err ?? "جارٍ التحميل…") }
        }
        .task(id: "\(tours.bump)-\(reload)") {
            while !Task.isCancelled {
                do { t = try await Tours.get(id); err = nil } catch { err = Tours.error(error) }
                // الفورية تتحدث أسرع
                let fast = (t?.obj("spec")?.bool("instant") ?? false) && ["invite", "run"].contains(t?.str("phase") ?? "")
                try? await Task.sleep(nanoseconds: fast ? 5_000_000_000 : 20_000_000_000)
            }
        }
        .alert(tr("إلغاء البطولة"), isPresented: $confirmCancel) {
            Button(tr("إلغاء البطولة"), role: .destructive) { act("cancel", [:], "انلغت البطولة") }
            Button(tr("رجوع"), role: .cancel) {}
        } message: { Text(tr("تلغي «\(t?.str("name") ?? "")»؟ يوصل إشعار للكل\(t?.str("phase") == "run" ? "، والطاولات المفتوحة تنقفل بدون نتايج" : "").")) }
        .sheet(item: $roundEdit) { r in RoundTimeSheet(edit: r) { at in roundEdit = nil; act("round-time", ["key": r.id, "at": at], "تغيّر موعد الجولة ووصل إشعار للاعبين") } onCancel: { roundEdit = nil } }
    }

    private func act(_ path: String, _ extra: JSON, _ done: String?) {
        busy = true
        Task { @MainActor in
            do {
                let r = try await Tours.act(path, id, extra)
                if let done { Announcer.announce(done) }
                reload += 1
                if path == "respond" && (extra["ok"] as? Bool ?? false) { Tours.shared.afterJoin(id, r) }
            }
            catch { Announcer.announce(Tours.error(error)) }
            busy = false
        }
    }
    private func watch(_ match: String) {
        Task { @MainActor in
            do { let tid = try await Tours.act("watch", id, ["match": match]).str("tableId"); if !tid.isEmpty { openTable(tid) } }
            catch { Announcer.announce(Tours.error(error)) }
        }
    }

    @ViewBuilder private func content(_ v: JSON) -> some View {
        let entrants = Dictionary(uniqueKeysWithValues: v.objs("entrants").map { ($0.str("id"), Entrant(id: $0.str("id"), name: $0.str("name"), uids: $0.strs("uids"), names: $0.strs("names"), me: $0.bool("me"))) })
        let spec = v.obj("spec") ?? [:]
        let phase = v.str("phase")
        let open = v.obj("open")
        let teamGame = spec.int("teamSize") == 2
        Note([v.str("game"), Tours.formatName(spec.str("format")), spec.int("bestOf") == 3 ? "أفضل ٢ من ٣" : "مباراة وحدة", "المنظم \(v.str("owner"))", phaseText(phase, open != nil)].joined(separator: " · "))
        if phase == "done" && !v.str("champ").isEmpty { ChampionCard(v: v, entrants: entrants) }
        // اختيار الشركاء: البطولة شغالة من البداية، فالمدعو يقبل من هنا لين ينتهي وقت الاختيار
        if phase == "run" && (v.obj("pick")?.bool("open") ?? false) && v.str("myInvite") == "p" {
            BodyText("\(v.str("owner")) دعاك لبطولة «\(v.str("name"))».")
            HStack(spacing: 10) {
                MButton("قبول", .primary, enabled: !busy) { act("respond", ["ok": true], "قبلت الدعوة") }
                MButton("رفض", enabled: !busy) { act("respond", ["ok": false], "رفضت الدعوة") }
            }
        }
        // غرفة الانتظار (للمشاركين)
        if let room = v.strOrNil("waitRoom"), !room.isEmpty { MButton("غرفة الانتظار", .primary) { openTable(room) } }
        if phase == "cancel" { BodyText("البطولة انلغت.") }
        if phase == "invite" {
            if let open { openRegistration(v, open, teamGame) } else { invitePhase(v, teamGame) }
        }
        if phase == "run" || phase == "done" {
            let cur = tab ?? (v.obj("next") != nil ? 0 : 1)
            Segmented(label: "", choices: ["مبارياتي", "الجدول", "الترتيب", "الإحصائيات"], value: cur, isOwner: true) { tab = $0 }
            let matches = v.objs("matches")
            switch cur {
            case 0: myMatches(v, matches, entrants, spec)
            case 1: schedule(matches, entrants, owner: v.bool("isOwner") && phase == "run")
            case 2: standings(v, entrants)
            default: stats(v)
            }
        }
        // المنظّم يلغيها أي وقت قبل ما تخلص (حتى بعد ما وافق الكل)
        if v.bool("canCancel") { MButton("إلغاء البطولة", .danger) { confirmCancel = true } }
    }

    @ViewBuilder private func invitePhase(_ v: JSON, _ teamGame: Bool) -> some View {
        if v.str("myInvite") == "p" {
            BodyText("\(v.str("owner")) دعاك لبطولة «\(v.str("name"))».")
            HStack(spacing: 10) {
                MButton("قبول", .primary, enabled: !busy) { act("respond", ["ok": true], "قبلت الدعوة") }
                MButton("رفض", enabled: !busy) { act("respond", ["ok": false], "رفضت الدعوة") }
            }
        }
        if v.obj("spec")?.bool("instant") ?? false {
            InstantWait(v: v, teamGame: teamGame, busy: busy) { mode, done in act("fill", ["mode": mode], done) }
        } else if v.num("inviteBy") > 0 { Note("آخر وقت للموافقة \(Tours.whenText(v.num("inviteBy"))). البطولة تبدأ أول ما يوافق الكل.") }
        SectionTitle("المدعوين")
        ForEach(Array(v.objs("players").enumerated()), id: \.offset) { _, p in
            PlayerLine(uid: p.str("uid"), name: p.str("name"), status: p.str("st") == "a" ? "وافق" : p.str("st") == "d" ? "رفض" : "ينتظر")
        }
        if teamGame && (v.obj("spec")?.bool("draw") ?? false) { Note("الفرق بالقرعة أول ما تبدأ البطولة.") }
    }

    @ViewBuilder private func openRegistration(_ v: JSON, _ open: JSON, _ teamGame: Bool) -> some View {
        let max = open.int("max"), count = open.int("count")
        let myTeam = v.objs("myTeam")
        let out = v.obj("partnerOut")
        let openAt = open.num("openAt")
        let notYet = openAt > Date().timeIntervalSince1970 * 1000
        if notYet { BodyText("التسجيل يفتح \(Tours.whenText(openAt))، وينقفل \(Tours.whenText(open.num("closeAt"))).") }
        else { BodyText("التسجيل مفتوح لين \(Tours.whenText(open.num("closeAt"))).") }
        // الفورية العامة: أول ما ينقفل التسجيل تبدأ
        if v.obj("spec")?.bool("instant") == true { Note("أول ما ينتهي التسجيل المباريات تبدأ بعد ٥ دقايق. وقبلها بـ٣ دقايق تدخل غرفة الانتظار تلقائياً، وبعدها طاولتك. اللي ما يدخل ينحسب غايب.") }
        Note("المسجلين \(count) من \(max) \(teamGame ? "فريق" : "لاعب")\(teamGame ? ". اللي يسجل لحاله ينحط مع شريك بالقرعة" : "").")
        if !myTeam.isEmpty {
            BodyText("مسجل كفريق مع \(myTeam.map { $0.str("name") }.joined(separator: " و")).")
            MButton("إلغاء التسجيل", enabled: !busy) { act("unregister", [:], "ألغيت التسجيل") }
        } else if v.bool("registered") {
            BodyText(teamGame ? "مسجل لحالك، وشريكك بالقرعة." : "أنت مسجل.")
            MButton("إلغاء التسجيل", enabled: !busy) { act("unregister", [:], "ألغيت التسجيل") }
        } else if let out {
            BodyText("أرسلت دعوة شراكة لـ\(out.str("name"))، تنتظر رده.")
            MButton("إلغاء الدعوة", enabled: !busy) { act("unregister", [:], "ألغيت الدعوة") }
        } else if notYet {
            Note("زر التسجيل يطلع لما يفتح التسجيل.")
        } else if count >= max {
            BodyText("اكتمل العدد.")
        } else {
            MButton(teamGame ? "تسجيل لحالي" : "تسجيل", .primary, enabled: !busy) { act("register", [:], "تم التسجيل") }
            if teamGame {
                SectionTitle("تسجيل كفريق")
                Field(label: "اسم المستخدم لشريكك", text: $partner, ltr: true)
                MButton("إرسال", enabled: !busy && !partner.trimmingCharacters(in: .whitespaces).isEmpty, label: "إرسال دعوة الشراكة") {
                    act("partner", ["username": partner.trimmingCharacters(in: .whitespaces)], "وصلت الدعوة لشريكك")
                }
            }
        }
        ForEach(Array(v.objs("partnerIn").enumerated()), id: \.offset) { _, r in
            VStack(alignment: .leading, spacing: 8) {
                BodyText("\(r.str("name")) يبيك شريكه في البطولة.")
                HStack(spacing: 10) {
                    MButton("قبول", .primary, enabled: !busy) { act("partner-answer", ["from": r.str("uid"), "ok": true], "تسجلتوا فريق") }
                    MButton("رفض", enabled: !busy) { act("partner-answer", ["from": r.str("uid"), "ok": false], "رفضت") }
                }
            }
            .padding(12).background(cardBg).clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold, lineWidth: 1))
        }
    }

    @ViewBuilder private func myMatches(_ v: JSON, _ matches: [JSON], _ entrants: [String: Entrant], _ spec: JSON) -> some View {
        let mine = matches.filter { $0.bool("mine") }
        if mine.isEmpty { Note("ما عندك مباريات في هذي البطولة. تقدر تتفرج من الجدول.") }
        else {
            if let next = v.obj("next") {
                SectionTitle("مباراتك الجاية")
                if next.str("st") == "wait" && next.num("at") > 0 {
                    TimelineView(.periodic(from: .now, by: 30)) { _ in
                        Text(tr("تبدأ \(Tours.leftText(next.num("at") - Date().timeIntervalSince1970 * 1000))، والطاولة تنفتح قبلها بخمس دقايق"))
                            .font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.gold)
                    }
                }
                MatchCard(m: next, entrants: entrants, hero: true, watch: watch)
                PostponeBox(m: next, spec: spec, busy: busy) { p, e, d in act(p, e, d) }
            }
            SectionTitle("كل مبارياتي")
            ForEach(Array(mine.filter { $0.str("id") != v.obj("next")?.str("id") }.enumerated()), id: \.offset) { _, m in
                MatchCard(m: m, entrants: entrants, watch: watch)
            }
        }
    }

    @ViewBuilder private func schedule(_ matches: [JSON], _ entrants: [String: Entrant], owner: Bool = false) -> some View {
        let sorted = matches.sorted { x, y in
            let kx = ["G", "L", "X"].contains(x.str("stage")) ? 0 : 1, ky = ["G", "L", "X"].contains(y.str("stage")) ? 0 : 1
            if kx != ky { return kx < ky }
            if x.int("round") != y.int("round") { return x.int("round") < y.int("round") }
            if x.int("group") != y.int("group") { return x.int("group") < y.int("group") }
            return x.num("at") < y.num("at")
        }
        let keys = sorted.reduce(into: [String]()) { acc, m in
            let k = m.str("label").components(separatedBy: "،").first!.trimmingCharacters(in: .whitespaces)
            if !acc.contains(k) { acc.append(k) }
        }
        ForEach(keys, id: \.self) { k in
            SectionTitle(k)
            // المنظّم: يغيّر يوم ووقت الجولة (لو ما بدأت مبارياتها)
            let list = sorted.filter { $0.str("label").components(separatedBy: "،").first!.trimmingCharacters(in: .whitespaces) == k }
            if owner, let first = list.first, !first.str("key").isEmpty, list.allSatisfy({ $0.str("st") == "wait" }), Set(list.map { $0.str("key") }).count == 1 {
                MButton("🗓️ تغيير موعد \(k)", enabled: !busy) { roundEdit = RoundEdit(id: first.str("key"), title: k, at: first.num("at")) }
            }
            ForEach(Array(sorted.filter { $0.str("label").components(separatedBy: "،").first!.trimmingCharacters(in: .whitespaces) == k }.enumerated()), id: \.offset) { _, m in
                MatchCard(m: m, entrants: entrants, watch: watch)
            }
        }
    }

    @ViewBuilder private func standings(_ v: JSON, _ entrants: [String: Entrant]) -> some View {
        let league = v["league"] as? [Any]
        let groups = v.objs("groups")
        if league != nil { StandingTable(title: "الترتيب", rows: v.objs("league"), entrants: entrants) }
        ForEach(Array(groups.enumerated()), id: \.offset) { _, g in StandingTable(title: g.str("name"), rows: g.objs("rows"), entrants: entrants) }
        if league == nil && groups.isEmpty {
            let out = Set(v.objs("matches").filter { $0.str("st") == "done" && !$0.bool("bye") }.map { $0.str("win") == "a" ? $0.str("eb") : $0.str("ea") })
            let all = entrants.values.sorted { $0.id < $1.id }
            SectionTitle("الباقين في البطولة")
            ForEach(all.filter { !out.contains($0.id) }, id: \.id) { e in PlayerLine(uid: e.uids.first ?? "", name: e.names.isEmpty ? e.name : e.names.joined(separator: " و"), status: "باقي") }
            if !out.isEmpty {
                SectionTitle("طلعوا")
                ForEach(all.filter { out.contains($0.id) }, id: \.id) { e in PlayerLine(uid: e.uids.first ?? "", name: e.names.isEmpty ? e.name : e.names.joined(separator: " و"), status: "طلع") }
            }
        }
    }

    @ViewBuilder private func stats(_ v: JSON) -> some View {
        let s = v.obj("stats") ?? [:]
        BodyText("المباريات: \(s.int("played")) من \(s.int("total"))")
        BodyText("المباشرة الحين: \(s.int("live"))")
        BodyText("بالغياب: \(s.int("forfeits"))")
        BodyText("المشاركين: \(v.arr("entrants").count)")
    }
}

private struct PlayerLine: View {
    let uid: String; let name: String; let status: String
    var body: some View {
        HStack(spacing: 10) {
            Avatar(uid: uid, name: name, size: 34)
            Text(name).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text)
            Spacer()
            Text(tr(status)).font(.system(size: fs(13))).foregroundColor(status == "وافق" || status == "باقي" ? winGreen : Palette.textDim)
        }
        .padding(10).background(cardBg).clipShape(RoundedRectangle(cornerRadius: 12))
        .accessibilityElement(children: .ignore).accessibilityLabel(spokenText("\(name)، \(status)"))
    }
}

/// فريق: صورتين واسمين (أو صورة واسم للفردي)
private struct TeamSide: View {
    let e: Entrant?; let fallback: String; let winner: Bool
    var body: some View {
        VStack(spacing: 4) {
            if let e, !e.uids.isEmpty {
                HStack(spacing: 2) { ForEach(Array(e.uids.enumerated()), id: \.offset) { i, u in Avatar(uid: u, name: e.names.indices.contains(i) ? e.names[i] : e.name, size: 38) } }
                ForEach(e.names, id: \.self) { n in
                    Text(n).font(.system(size: fs(13), weight: winner ? .heavy : .bold)).foregroundColor(winner ? Palette.gold : Palette.text).lineLimit(1)
                }
            } else {
                Circle().fill(Palette.green700).frame(width: 38, height: 38).overlay(Text("؟").foregroundColor(Palette.textDim))
                Text(tr(fallback.isEmpty ? "لسا ما انعرف" : fallback)).font(.system(size: fs(12))).foregroundColor(Palette.textDim).multilineTextAlignment(.center).lineLimit(2)
            }
        }.frame(maxWidth: .infinity)
    }
}

private struct MatchCard: View {
    let m: JSON
    let entrants: [String: Entrant]
    var hero = false
    let watch: (String) -> Void
    var body: some View {
        let ea = entrants[m.str("ea")], eb = entrants[m.str("eb")]
        let st = m.str("st"), mine = m.bool("mine")
        let border = st == "live" ? liveRed : mine ? Palette.gold : Palette.gold.opacity(0.18)
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(m.str("label")).font(.system(size: fs(12))).foregroundColor(Palette.textDim)
                    Spacer()
                    if st == "live" { Pill(text: "● مباشر", color: liveRed) }
                    else if st == "open" { Pill(text: "الطاولة مفتوحة", color: Palette.gold) }
                    else if st == "done" && m.bool("forfeit") { Pill(text: "غياب", color: Palette.textDim) }
                    else if m.bool("postponed") { Pill(text: "مؤجلة", color: Palette.gold) }
                }
                if m.bool("bye") {
                    Text(tr("\(sideName(ea, m.str("a"), "")) تأهل مباشر")).font(.system(size: fs(14))).foregroundColor(Palette.text)
                } else {
                    HStack(alignment: .center) {
                        TeamSide(e: ea, fallback: m.str("ha"), winner: st == "done" && m.str("win") == "a")
                        VStack(spacing: 2) {
                            let score = m.ints("score")
                            if st == "done" && score.count == 2 && !m.bool("forfeit") {
                                Text("\(score[0]) - \(score[1])").font(.system(size: fs(18), weight: .heavy)).foregroundColor(Palette.gold)
                            } else { Text(tr("ضد")).font(.system(size: fs(15), weight: .heavy)).foregroundColor(Palette.gold) }
                            if st == "wait" && m.num("at") > 0 {
                                Text(tr(Tours.whenText(m.num("at")))).font(.system(size: fs(11))).foregroundColor(Palette.textDim).multilineTextAlignment(.center)
                            }
                        }.frame(width: hero ? 90 : 70)
                        TeamSide(e: eb, fallback: m.str("hb"), winner: st == "done" && m.str("win") == "b")
                    }
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText(matchSentence(m, ea, eb)))
            if m.bool("canWatch") {
                SmallButton(mine ? "ادخل الطاولة" : "👁 تفرج", primary: mine, label: mine ? "ادخل طاولة مباراتك" : "تفرج على \(m.str("label"))") { watch(m.str("id")) }
            }
        }
        .padding(12).frame(maxWidth: .infinity, alignment: .leading)
        .background(cardBg).clipShape(RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(border, lineWidth: st == "live" || mine ? 1.5 : 1))
    }
}

/// التأجيل: أي واحد من الفريقين يطلب، وأي واحد من الفريق الثاني يقبل أو يرفض
private struct PostponeBox: View {
    let m: JSON; let spec: JSON; let busy: Bool
    let act: (String, JSON, String?) -> Void
    @State private var pick = false
    var body: some View {
        let match = m.str("id")
        if let post = m.obj("post") {
            let time = Tours.whenText(post.num("at"))
            VStack(alignment: .leading, spacing: 8) {
                if post.str("by") == m.str("side") { BodyText("طلبتوا التأجيل إلى \(time)، ينتظر رد الفريق الثاني.") }
                else {
                    BodyText("الفريق الثاني يطلب تأجيل المباراة إلى \(time). لو وافقت، الفريقين خلص تأجيلهم في البطولة.")
                    HStack(spacing: 10) {
                        MButton("موافق", .primary, enabled: !busy) { act("postpone-answer", ["match": match, "ok": true], "تأجلت المباراة") }
                        MButton("رفض", enabled: !busy) { act("postpone-answer", ["match": match, "ok": false], "رفضت التأجيل") }
                    }
                }
            }
            .padding(12).background(cardBg).clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold, lineWidth: 1))
        } else if m.bool("canPostpone") {
            MButton("طلب تأجيل", enabled: !busy) { pick = true }
            Note("التأجيل قبل المباراة بنص ساعة على الأقل، وطلبين بالكثير. لو انقبل، الفريقين ما يقدرون يأجلون مباراة ثانية.")
                .sheet(isPresented: $pick) {
                    Sheet(title: "موعد جديد", onBack: { pick = false }) {
                        let slot = Double(max(spec.int("slotMins", 60), 20))
                        ForEach(1...6, id: \.self) { k in
                            let at = m.num("at") + Double(k) * slot * 60_000
                            MButton(Tours.whenText(at)) { pick = false; act("postpone", ["match": match, "at": at], "وصل طلب التأجيل للفريق الثاني") }
                        }
                    }
                }
        }
    }
}

private struct StandingTable: View {
    let title: String; let rows: [JSON]; let entrants: [String: Entrant]
    var body: some View {
        SectionTitle(title)
        ForEach(Array(rows.enumerated()), id: \.offset) { i, r in
            let e = entrants[r.str("id")]
            let name = (e?.names.isEmpty == false) ? e!.names.joined(separator: " و") : r.str("name")
            let form = r.str("form")
            let spoken = "المركز \(i + 1)، \(name)، \(r.int("pts")) نقطة، لعب \(r.int("p"))، فاز \(r.int("w"))، خسر \(r.int("l"))، الفارق \(r.int("diff"))"
                + (form.isEmpty ? "" : "، آخر النتايج: " + form.map { $0 == "W" ? "فوز" : "خسارة" }.joined(separator: " "))
            HStack(spacing: 8) {
                Text("\(i + 1)").font(.system(size: fs(16), weight: .heavy)).foregroundColor(Palette.gold).frame(width: 22)
                HStack(spacing: 2) { ForEach(Array((e?.uids ?? []).enumerated()), id: \.offset) { k, u in Avatar(uid: u, name: e!.names.indices.contains(k) ? e!.names[k] : "", size: 30) } }
                VStack(alignment: .leading, spacing: 3) {
                    Text(name).font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.text).lineLimit(1)
                    HStack(spacing: 3) { ForEach(Array(form.enumerated()), id: \.offset) { _, c in Circle().fill(c == "W" ? winGreen : liveRed).frame(width: 8, height: 8) } }
                }
                Spacer()
                Text("\(r.int("w"))-\(r.int("l"))").font(.system(size: fs(12))).foregroundColor(Palette.textDim)
                Text("\(r.int("pts"))").font(.system(size: fs(17), weight: .heavy)).foregroundColor(Palette.gold)
            }
            .padding(10).background(e?.me == true ? Palette.gold.opacity(0.12) : cardBg).clipShape(RoundedRectangle(cornerRadius: 12))
            .accessibilityElement(children: .ignore).accessibilityLabel(spokenText(spoken))
        }
    }
}

private struct ChampionCard: View {
    let v: JSON; let entrants: [String: Entrant]
    var body: some View {
        let champ = entrants[v.str("champId")], second = entrants[v.str("secondId")], third = entrants[v.str("thirdId")]
        let names = (champ?.names.isEmpty == false) ? champ!.names.joined(separator: " و") : v.str("champ")
        VStack(spacing: 8) {
            Text("🏆").font(.system(size: 44))
            Text(tr("البطل")).font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.gold)
            HStack(spacing: 8) { ForEach(Array((champ?.uids ?? []).enumerated()), id: \.offset) { i, u in Avatar(uid: u, name: champ!.names.indices.contains(i) ? champ!.names[i] : "", size: 54) } }
            Text(names).font(.system(size: fs(19), weight: .heavy)).foregroundColor(Palette.text).multilineTextAlignment(.center)
            if let second { Text(tr("🥈 المركز الثاني: \(second.names.joined(separator: " و"))")).font(.system(size: fs(13))).foregroundColor(Palette.textDim) }
            if let third { Text(tr("🥉 المركز الثالث: \(third.names.joined(separator: " و"))")).font(.system(size: fs(13))).foregroundColor(Palette.textDim) }
        }
        .padding(16).frame(maxWidth: .infinity)
        .background(Palette.gold.opacity(0.14)).clipShape(RoundedRectangle(cornerRadius: 20))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Palette.gold, lineWidth: 2))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("بطل \(v.str("name")): \(names)" + (second.map { "، والمركز الثاني \($0.names.joined(separator: " و"))" } ?? "") + (third.map { "، والمركز الثالث \($0.names.joined(separator: " و"))" } ?? "")))
    }
}

// ───── الإنشاء ─────

private func roundHalf(_ t: Double) -> Double { ((t + 1_799_999) / 1_800_000).rounded(.down) * 1_800_000 }
private func hourText(_ h: Int) -> String {
    if h == 0 || h == 24 { return "١٢ بالليل" }
    if h == 12 { return "١٢ الظهر" }
    return h < 12 ? "\(h) الصبح" : "\(h - 12) المسا"
}

/// تاريخ ووقت بخطوات (بتوقيت السعودية): يوم ± ونص ساعة ±
private struct TimeStepper: View {
    let label: String; let value: Double; let onChange: (Double) -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(tr("\(label): \(Tours.whenText(value))")).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text).accessibilityAddTraits(.isHeader)
            HStack(spacing: 6) {
                SmallButton("− يوم", label: "\(label) يوم قبل", compact: true) { onChange(value - 86_400_000) }
                SmallButton("+ يوم", label: "\(label) يوم بعد", compact: true) { onChange(value + 86_400_000) }
                SmallButton("− ½ ساعة", label: "\(label) نص ساعة قبل", compact: true) { onChange(value - 1_800_000) }
                SmallButton("+ ½ ساعة", label: "\(label) نص ساعة بعد", compact: true) { onChange(value + 1_800_000) }
            }
        }
        .padding(12).frame(maxWidth: .infinity, alignment: .leading).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

private struct Stepper2: View {
    let text: String; let less: String; let more: String; let onLess: () -> Void; let onMore: () -> Void
    var body: some View {
        HStack(spacing: 8) {
            Text(tr(text)).font(.system(size: fs(15))).foregroundColor(Palette.text)
            Spacer()
            SmallButton("−", label: less, compact: true, action: onLess)
            SmallButton("+", label: more, compact: true, action: onMore)
        }
        .padding(10).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

/// بطاقة قسم في صفحة الإنشاء: عنوان ذهبي، والمحتوى تحته
private struct CreateCard<Content: View>: View {
    let title: String
    var badge: String? = nil
    @ViewBuilder let content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Text(tr(title)).font(.system(size: fs(14), weight: .heavy)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
                if let badge {
                    Text(tr(badge)).font(.system(size: fs(12), weight: .bold)).foregroundColor(Palette.gold)
                        .padding(.horizontal, 8).padding(.vertical, 2).background(Palette.gold.opacity(0.15)).clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
            content()
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
        .background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 18))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold.opacity(0.18), lineWidth: 1))
    }
}

/// رقم بزر ناقص وزايد في كبسولة وحدة (VoiceOver: عنصر قابل للتعديل بالسحب لفوق وتحت)
private struct NumberStepper: View {
    let label: String; let value: Int; let min: Int; let max: Int; let step: Int
    var text: String? = nil
    let onChange: (Int) -> Void
    var body: some View {
        let t = text ?? "\(value)"
        HStack {
            Text(tr(label)).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text)
            Spacer()
            HStack(spacing: 0) {
                Button { onChange(Swift.max(min, value - step)) } label: {
                    Text("−").font(.system(size: 20, weight: .bold)).foregroundColor(value > min ? Palette.gold : Palette.textDim).frame(width: 40, height: 40).background(Palette.green700)
                }.disabled(value <= min)
                Text(t).font(.system(size: fs(15), weight: .heavy)).foregroundColor(Palette.goldSoft).frame(width: 84)
                Button { onChange(Swift.min(max, value + step)) } label: {
                    Text("+").font(.system(size: 20, weight: .bold)).foregroundColor(value < max ? Palette.gold : Palette.textDim).frame(width: 40, height: 40).background(Palette.green700)
                }.disabled(value >= max)
            }
            .background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold.opacity(0.2), lineWidth: 1))
        }
        .frame(minHeight: 48)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(trSpoken(label))).accessibilityValue(Text(trSpoken(t)))
        .accessibilityAdjustableAction { d in
            switch d {
            case .increment: onChange(Swift.min(max, value + step))
            case .decrement: onChange(Swift.max(min, value - step))
            @unknown default: break
            }
        }
    }
}

/// صف فيه عنوان وكبسولة تفتح اختيار (تاريخ ووقت، أو ساعة)
private struct PickRow: View {
    let label: String; let value: String
    var badge: String? = nil
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Text(tr(label)).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text).lineLimit(1)
                if let badge {
                    Text(tr(badge)).font(.system(size: fs(11))).foregroundColor(Palette.gold)
                        .padding(.horizontal, 6).padding(.vertical, 2).background(Palette.gold.opacity(0.15)).clipShape(RoundedRectangle(cornerRadius: 8))
                }
                Spacer(minLength: 4)
                Text(trSpoken(value)).font(.system(size: fs(14), weight: .heavy)).foregroundColor(Palette.goldSoft).lineLimit(1)
                    .padding(.horizontal, 12).padding(.vertical, 9).background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold.opacity(0.2), lineWidth: 1))
            }
            .frame(minHeight: 48)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(trSpoken("\(label): \(value)\(badge.map { "، \($0)" } ?? "")")))
        .accessibilityHint(Text(trSpoken("اضغط للتغيير")))
        .accessibilityAddTraits(.isButton)
    }
}

private func hourShort(_ h: Int) -> String {
    if h == 0 || h == 24 { return "١٢ ص" }
    if h == 12 { return "١٢ م" }
    return h < 12 ? "\(h) ص" : "\(h - 12) م"
}

/// خيارات كل لعبة في البطولة (نفس حدود السيرفر)
private struct GameOpt { let key: String; let label: String; let min: Int; let max: Int; let step: Int; let def: Int; var toggle = false; var choices: [String]? = nil }

private func gameOptsFor(_ kind: String, spanish: Bool, _ o: [String: Int], teams: Bool = false) -> [GameOpt] {
    switch kind {
    case "lono": return [GameOpt(key: "target", label: "الهدف", min: 50, max: 5000, step: 50, def: 500)]
    case "n99":
        // فرق 99: الكلاسيك بس
        return (teams ? [] : [GameOpt(key: "mode", label: "النوع", min: 0, max: 1, step: 1, def: 0, choices: ["99 كلاسيك", "99 الحركة"])])
            + ((teams || (o["mode"] ?? 0) == 0) ? [GameOpt(key: "points", label: "النقاط", min: 1, max: 50, step: 1, def: 10)] : [GameOpt(key: "lives", label: "الأرواح", min: 1, max: 50, step: 1, def: 3)])
    case "farkle":
        return [
            GameOpt(key: "target", label: "الهدف", min: 1000, max: 100000, step: 1000, def: 10000),
            GameOpt(key: "entry", label: "أول دخول", min: 100, max: Swift.min(10000, o["target"] ?? 10000), step: 100, def: 500),
            GameOpt(key: "minBank", label: "أقل حفظ بعد الدخول", min: 0, max: 1000, step: 100, def: 0),
            GameOpt(key: "three", label: "ثلاث فاركل ورا بعض تنقص ١٠٠٠", min: 0, max: 1, step: 1, def: 0, toggle: true),
        ]
    case "scopa":
        return [GameOpt(key: "target", label: "الفوز من", min: 11, max: 51, step: 1, def: spanish ? 21 : 11)]
            + (spanish ? [GameOpt(key: "doubles", label: "المضاعفات", min: 0, max: 1, step: 1, def: 0, toggle: true)] : [])
    case "tarneeb": return [GameOpt(key: "target", label: "الهدف", min: 5, max: 500, step: 1, def: 31)]
    case "domino": return [GameOpt(key: "target", label: "الهدف", min: 10, max: 1000, step: 10, def: 100)]
    case "trix": return [GameOpt(key: "twos", label: "كشف الثنينات", min: 0, max: 1, step: 1, def: 1, toggle: true)]
    case "konkan": return [GameOpt(key: "open", label: "أول نزول", min: 0, max: 1, step: 1, def: 0, choices: ["51", "72"]), GameOpt(key: "target", label: "نهاية المباراة", min: 50, max: 5000, step: 1, def: 501)]
    default: return []
    }
}

/// جولات البطولة المتوقعة (نفس مفاتيح السيرفر): K0 النهائي، K1 نصف النهائي…، L0 الجولة ١، G0 أول جولة مجموعات
private func expectedRounds(_ format: Int, _ n: Int) -> [(String, String)] {
    func pow2(_ x: Int) -> Int { var p = 1; while p < x { p *= 2 }; return p }
    func ko(_ teams: Int) -> [(String, String)] {
        var k = 0; var p = pow2(Swift.max(2, teams)); while p > 1 { p /= 2; k += 1 }
        let names = ["النهائي", "نصف النهائي", "ربع النهائي", "دور الـ16", "دور الـ32", "دور الـ64"]
        return (0..<k).map { r in let left = k - 1 - r; return ("K\(left)", left == 0 && k >= 2 ? "النهائي والمركز الثالث" : names[Swift.min(left, 5)]) }
    }
    let m = Swift.max(n, 2)
    if format == 0 || m < 3 { return (0..<(m % 2 == 0 ? m - 1 : m)).map { ("L\($0)", "الجولة \($0 + 1)") } }
    if format == 1 { return ko(m) }
    let g = m <= 5 ? 1 : (m + 3) / 4
    let size = (m + g - 1) / g
    let gr = size % 2 == 0 ? size - 1 : size
    return (0..<gr).map { ("G\($0)", "المجموعات، الجولة \($0 + 1)") } + ko(g == 1 ? 2 : 2 * g)
}

private let DAY_MS = 86_400_000.0
private let RIYADH_MS = 3 * 3_600_000.0

/// أقرب وقت داخل ساعات اللعب (مثل السيرفر)
private func alignTo(_ t: Double, _ from: Int, _ to: Int, _ slot: Int) -> Double {
    let off = (t + RIYADH_MS).truncatingRemainder(dividingBy: DAY_MS)
    let m = Int(off / 60_000)
    let start = t - off
    if m < from * 60 { return start + Double(from) * 3_600_000 }
    if m > to * 60 - slot { return start + DAY_MS + Double(from) * 3_600_000 }
    return t
}

/// مواعيد الجولات: التلقائي، ومواعيد المنظّم تغلبه، والجولات اللي بعدها ما تصير قبلها
private func roundTimes(_ keys: [String], _ start: Double, _ from: Int, _ to: Int, _ slot: Int, _ fixed: [String: Double]) -> [Double] {
    var out: [Double] = []
    var t = alignTo(start, from, to, slot)
    for (i, k) in keys.enumerated() {
        let v = fixed[k] ?? (i > 0 && t <= out[i - 1] ? alignTo(out[i - 1] + Double(slot) * 60_000, from, to, slot) : t)
        out.append(v)
        t = alignTo(v + Double(slot) * 60_000, from, to, slot)
    }
    return out
}

struct TourCreateScreen: View {
    let open: Bool
    let onBack: () -> Void
    let onCreated: (String) -> Void
    @ObservedObject private var hub = Hub.shared
    @State private var name = ""
    @State private var kind = "baloot"
    @State private var teams = true
    @State private var format = 1
    @State private var bestOf = 0
    @State private var finalBestOf = 0
    @State private var timer = 0
    @State private var complex = false
    @State private var spanish = false
    @State private var manualProjects = false
    @State private var qaid = false
    @State private var sawa = true
    @State private var autoLast = true
    @State private var voice = false
    @State private var chat = false
    @State private var timed = false
    @State private var startAt: Double = 0
    @State private var closeAt: Double = 0
    // البطولة العامة: فورية (التسجيل لعدد ساعات وبعدها تبدأ) أو موعد محدد (بداية التسجيل ونهايته ومواعيد الجولات)
    @State private var rapid = true
    @State private var hoursText = "1"
    @State private var openAt: Double = 0
    @State private var dayFrom = 20
    @State private var dayTo = 24
    @State private var slot = 2
    @State private var postpone = true
    @State private var play = true
    @State private var draw = false
    /// البطولة الفورية للفرق: الشركاء بالقرعة، أو كل لاعب يختار شريكه
    @State private var pickPartners = true
    @State private var maxN = 32
    // الفورية: تبدأ أول ما يكتمل العدد، بدون مواعيد
    @State private var seats = 4
    @State private var invited: [String] = []
    @State private var roundAt: [String: Double] = [:]
    @State private var opts: [String: Int] = [:]
    @State private var pick: RoundEdit?
    @State private var hourPick = 0
    @State private var busy = false
    @ObservedObject private var tours = Tours.shared
    private var quota: Tours.Quota? { open ? nil : tours.quota }
    private let slots = [30, 45, 60, 90, 120]
    private let slotNames = ["٣٠د", "٤٥د", "ساعة", "ساعة ونص", "ساعتين"]

    private var teamSize: Int { Tours.teamKinds.contains(kind) && (teams || !Tours.soloKinds.contains(kind)) ? 2 : 1 }
    private var me: String { Auth.auth().currentUser?.uid ?? "" }
    private var all: [String] { (play ? [me] : []) + invited }
    /// البطولة الفردية فورية دايماً
    private var now0: Bool { !open }
    private var count: Int { open ? maxN : now0 ? seats : all.count / teamSize }
    private var minStart: Double { roundHalf(nowMs() + 600_000) }

    var body: some View {
        let timers = kind == "chess" ? [5, 10, 15, 30] : [0, 10, 15, 20, 30, 45, 60]
        let gopts = gameOptsFor(kind, spanish: spanish, opts, teams: teamSize == 2)
        let gameName = Tours.kinds.first { $0.0 == kind }?.1 ?? ""
        Screen {
            TopBar(open ? "بطولة عامة" : "إنشاء بطولة فورية", onBack: onBack)
            if let quota { Note(quota.note) }
            CreateCard(title: "🏆 اسم البطولة") { Field(label: "اسم البطولة", text: $name) }
            if !open {
                CreateCard(title: "⚡ البداية") {
                    Note("أول ما يكتمل العدد الكل يدخل غرفة الانتظار، وتبدأ بعد ٣ دقايق، والمباريات ورا بعض بدون مواعيد. بعد ٥ دقايق إذا ما اكتمل تختار: روبوتات، أو قرعة، أو تلغيها. وبعد ١٥ دقيقة تنلغي لحالها.")
                }
            }

            CreateCard(title: "🎴 اللعبة") {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
                    ForEach(Tours.kinds, id: \.0) { k, n in
                        let on = kind == k
                        Button { if !on { kind = k; timer = 0; opts = [:] } } label: {
                            VStack(spacing: 4) {
                                GameThumb(kind: k, size: 40)
                                Text(tr(n)).font(.system(size: fs(12), weight: .bold)).foregroundColor(on ? Palette.goldSoft : Palette.text).lineLimit(1).minimumScaleFactor(0.8)
                            }
                            .padding(.vertical, 8).frame(maxWidth: .infinity)
                            .background(on ? Palette.green700 : Palette.green900).clipShape(RoundedRectangle(cornerRadius: 14))
                            .overlay(RoundedRectangle(cornerRadius: 14).stroke(on ? Palette.gold : .clear, lineWidth: 2))
                        }
                        .buttonStyle(.plain)
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(Text(trSpoken(on ? "\(n)، محددة" : n))).accessibilityAddTraits(.isButton)
                    }
                }
                if Tours.teamKinds.contains(kind) && Tours.soloKinds.contains(kind) {
                    Segmented(label: "طريقة اللعب", choices: ["فرق ٢ ضد ٢", "فردي"], value: teamSize == 2 ? 0 : 1, isOwner: true) { teams = $0 == 0 }
                }
                if kind == "trix" || kind == "jackaroo" { SwitchRow(label: "كمبلكس", isOn: complex) { complex = $0 } }
                if kind == "scopa" { SwitchRow(label: "سكوبا إسبانية", isOn: spanish) { spanish = $0; opts["target"] = nil; opts["doubles"] = nil } }
            }

            if !gopts.isEmpty {
                CreateCard(title: "🎯 خيارات \(gameName)") {
                    ForEach(gopts, id: \.key) { o in
                        let v = Swift.min(o.max, Swift.max(o.min, opts[o.key] ?? o.def))
                        if let ch = o.choices {
                            Segmented(label: o.label, choices: ch, value: v, isOwner: true) { opts[o.key] = $0 }
                        } else if o.toggle {
                            SwitchRow(label: o.label, isOn: v == 1) { opts[o.key] = $0 ? 1 : 0 }
                        } else {
                            NumberStepper(label: o.label, value: v, min: o.min, max: o.max, step: o.step,
                                          text: o.key == "minBank" && v == 0 ? "بدون" : v.formatted()) { nv in
                                opts[o.key] = nv
                                if kind == "farkle" && o.key == "target" && (opts["entry"] ?? 500) > nv { opts["entry"] = nv }
                            }
                        }
                    }
                }
            }

            CreateCard(title: "📋 النظام") {
                Segmented(label: "", choices: ["دوري", "خروج المغلوب", "مجموعات"], value: format, isOwner: true) { if !(now0 && $0 == 0 && seats == 16) { format = $0; roundAt = [:] } }
                if now0 && seats == 16 { Note("الدوري لـ٤ أو ٨ بس.") }
                Segmented(label: "كل مباراة", choices: ["صكة وحدة", "أفضل ٢ من ٣"], value: bestOf, isOwner: true) { bestOf = $0; if $0 == 1 { finalBestOf = 1 } }
                if format != 0 { Segmented(label: "النهائي", choices: ["صكة وحدة", "أفضل ٢ من ٣"], value: finalBestOf, isOwner: true) { finalBestOf = $0 } }
                Segmented(label: kind == "chess" ? "ساعة كل لاعب" : "مؤقت الدور", choices: timers.map { $0 == 0 ? "بدون" : (kind == "chess" ? "\($0)د" : $0 == 60 ? "دقيقة" : "\($0)ث") }, value: timers.firstIndex(of: timer) ?? 0, isOwner: true) { timer = timers[$0] }
                if kind == "baloot" {
                    Note("خيارات المشتركين: تتفعل بس إذا كل المشاركين مشتركين في الباقة.")
                    SwitchRow(label: "المشاريع يدوي", isOn: manualProjects) { manualProjects = $0 }
                    SwitchRow(label: "القيد والقطع", isOn: qaid) { qaid = $0 }
                    SwitchRow(label: "سوا", isOn: sawa) { sawa = $0 }
                    SwitchRow(label: "آخر أكلة تلقائي", isOn: autoLast) { autoLast = $0 }
                }
            }

            CreateCard(title: "🎙️ المحادثة بين اللاعبين") {
                SwitchRow(label: "الصوت", isOn: voice, onChange: { voice = $0 }, description: voice ? "اللاعبين يسمعون بعض، والمتفرجين يسمعونهم." : "اللاعبين بدون صوت.")
                SwitchRow(label: "الكتابة", isOn: chat, onChange: { chat = $0 }, description: chat ? "اللاعبين يكتبون، والمتفرجين يقرون." : "اللاعبين بدون كتابة.")
                Note("المتفرجين لهم صوت خاص بينهم دايم، واللاعبين ما يسمعونهم.")
            }

            if open { CreateCard(title: "🗓️ طريقة البداية") {
                Segmented(label: "طريقة البداية", choices: ["فورية", "موعد محدد"], value: rapid ? 0 : 1, isOwner: true) { rapid = $0 == 0 }
                if rapid {
                    Field(label: "التسجيل ينتهي بعد كم ساعة؟", text: Binding(get: { hoursText }, set: { hoursText = String($0.filter { $0.isNumber || $0 == "." }.prefix(4)) }), ltr: true)
                    if let h = Double(hoursText), h >= 0.25, h <= 72 {
                        Note("التسجيل يفتح الحين وينتهي \(Tours.whenText(nowMs() + h * 3_600_000)). أول ما ينتهي يوصل إشعار للكل، والمباراة تبدأ بعد ٥ دقايق، وقبلها بـ٣ دقايق كل لاعب يدخل غرفة الانتظار تلقائياً. بعدها كل مباراة تنفتح أول ما يخلص طرفينها.")
                    } else { Note("اكتب عدد الساعات من ربع ساعة (0.25) إلى ٧٢.") }
                } else {
                    PickRow(label: "بداية التسجيل", value: Tours.whenText(max(openAt, nowMs()))) { pick = RoundEdit(id: "@open", title: "بداية التسجيل", at: max(openAt, nowMs())) }
                    PickRow(label: "نهاية التسجيل", value: Tours.whenText(closeAt)) { pick = RoundEdit(id: "@close", title: "نهاية التسجيل", at: closeAt) }
                }
            } }
            if !now0 && !(open && rapid) { CreateCard(title: open ? "📋 مواعيد الجولات (بتوقيت السعودية)" : "🗓️ المواعيد (بتوقيت السعودية)") {
                if open {
                    Note("أول جولة تبدأ بعد نهاية التسجيل بساعة. اضغط أي جولة تغيّر يومها ووقتها.")
                } else {
                    SwitchRow(label: "موعد محدد للبداية", isOn: timed) { timed = $0 }
                    if timed { PickRow(label: "البداية", value: Tours.whenText(startAt)) { pick = RoundEdit(id: "@start", title: "البداية", at: startAt) } }
                    else { Note("بدون موعد تبدأ أول ما يوافق الكل.") }
                }
                if !open { HStack(spacing: 8) {
                    PickRow(label: "اللعب من", value: hourShort(dayFrom)) { hourPick = 1 }
                    PickRow(label: "إلى", value: hourShort(dayTo)) { hourPick = 2 }
                } }
                if hourPick != 0 && !open {
                    let range = hourPick == 1 ? Array(0...23) : Array(1...24)
                    let cur = hourPick == 1 ? dayFrom : dayTo
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 6), spacing: 6) {
                        ForEach(range, id: \.self) { h in
                            SmallButton(hourShort(h), primary: h == cur, label: hourText(h), compact: true) {
                                if hourPick == 1 { dayFrom = h; if dayTo <= h { dayTo = h + 1 } } else { dayTo = h; if dayFrom >= h { dayFrom = h - 1 } }
                                hourPick = 0
                            }
                        }
                    }
                }
                if !open { Segmented(label: "المسافة بين الجولات", choices: slotNames, value: slot, isOwner: true) { slot = $0 } }
                let rounds = expectedRounds(format, count)
                let keys = rounds.map { $0.0 }
                let start = (timed || open) ? startAt : roundHalf(nowMs() + 2 * 3_600_000)
                let times = roundTimes(keys, start, dayFrom, dayTo, slots[slot], roundAt.filter { keys.contains($0.key) })
                Note(open ? "مواعيد الجولات على \(count) \(teamSize == 2 ? "فرق" : "لاعبين"). إذا سجّل أقل تنشال الجولات الأولى الزايدة." : "مواعيد الجولات \(timed ? "" : "(تقريبية لين يوافق الكل) ")على \(count) \(teamSize == 2 ? "فرق" : "لاعبين"). اضغط على أي جولة تغيّر يومها ووقتها.")
                ForEach(Array(rounds.enumerated()), id: \.offset) { i, r in
                    PickRow(label: r.1, value: Tours.whenText(times[i]), badge: roundAt[r.0] != nil ? "معدّل" : nil) { pick = RoundEdit(id: r.0, title: r.1, at: times[i]) }
                }
                if !roundAt.isEmpty { SmallButton("رجّع المواعيد التلقائية", compact: true) { roundAt = [:] } }
                SwitchRow(label: "السماح بالتأجيل", isOn: postpone, onChange: { postpone = $0 }, description: "مرة وحدة لكل فريق إذا وافق الثاني")
            } }

            if open {
                CreateCard(title: "👥 العدد الأقصى", badge: "\(maxN) \(teamSize == 2 ? "فريق" : "لاعب")") {
                    NumberStepper(label: "العدد الأقصى", value: maxN, min: 4, max: 64, step: 1) { maxN = $0 }
                    Note("من ٤ إلى ٦٤. يوصل إشعار لكل اللاعبين، واللي يسجل لحاله في ألعاب الفرق ينحط مع شريك بالقرعة.")
                }
            } else {
                CreateCard(title: "👥 المشاركين", badge: "\(count) \(teamSize == 2 ? "فرق" : "لاعبين")") {
                    if now0 {
                        Segmented(label: "المقاعد", choices: ["٤", "٨", "١٦"], value: [4, 8, 16].firstIndex(of: seats) ?? 0, isOwner: true) { seats = [4, 8, 16][$0]; if seats == 16 && format == 0 { format = 1 } }
                        if teamSize == 2 { Segmented(label: "الشركاء", choices: ["قرعة", "اختيار اللاعبين"], value: pickPartners ? 1 : 0, isOwner: true) { pickPartners = $0 == 1 } }
                        Note("\(seats) \(teamSize == 2 ? "فرق" : "لاعبين"). ادعُ لين \(seats * teamSize) لاعب.")
                    }
                    SwitchRow(label: "أشارك فيها", isOn: play) { play = $0 }
                    if teamSize == 2 && !now0 { SwitchRow(label: "الفرق بالقرعة", isOn: draw, onChange: { draw = $0 }, description: draw ? nil : "الفرق حسب ترتيب اختيارك: كل اثنين ورا بعض فريق") }
                    if hub.state.friends.isEmpty { Note("أضف أخوياك أول عشان تدعوهم.") }
                    ForEach(hub.state.friends) { f in
                        let on = invited.contains(f.uid)
                        let flip = { if invited.contains(f.uid) { invited.removeAll { $0 == f.uid } } else { invited.append(f.uid) } }
                        Button { flip() } label: {
                            HStack(spacing: 10) {
                                Avatar(uid: f.uid, name: f.username, size: 36)
                                Text(f.username).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text)
                                Spacer()
                                Image(systemName: on ? "checkmark.square.fill" : "square").font(.system(size: 22)).foregroundColor(Palette.gold)
                            }
                            .frame(minHeight: 52)
                        }
                        .buttonStyle(.plain)
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(f.username).accessibilityValue(Text(trSpoken(on ? "مختار" : "غير مختار")))
                        .accessibilityAddTraits(on ? [.isButton, .isSelected] : .isButton)
                        .accessibilityAction { flip(); Announcer.announce(invited.contains(f.uid) ? "مختار" : "غير مختار") }
                    }
                    if now0 { Note("المختارين: \(all.count) من \(seats * teamSize)" + (all.count > seats * teamSize ? "، أكثر من المقاعد" : "")) }
                    else { Note("\(teamSize == 2 ? "الفرق" : "اللاعبين"): \(count) (من ٤ إلى ١٦)" + (teamSize == 2 && all.count % 2 == 1 ? "، العدد لازم يكون زوجي" : "")) }
                    if teamSize == 2 && !draw && !now0 && all.count >= 2 {
                        let pairs = stride(from: 0, to: all.count - 1, by: 2).map { [all[$0], all[$0 + 1]] }
                        Note(pairs.enumerated().map { "الفريق \($0.offset + 1): \(nameOf($0.element[0])) و\(nameOf($0.element[1]))" }.joined(separator: " · "))
                    }
                }
            }
            MButton(open ? "إنشاء ونشر" : quota?.button("إنشاء وإرسال الدعوات") ?? "إنشاء وإرسال الدعوات", .primary, enabled: !busy && quota?.full != true && !name.trimmingCharacters(in: .whitespaces).isEmpty) { create() }
        }
        .sheet(item: $pick) { p in
            RoundTimeSheet(edit: p, note: p.id.hasPrefix("@") ? "بتوقيت السعودية." : "بتوقيت السعودية. الجولات اللي بعدها تمشي بعدها.") { at in
                pick = nil
                switch p.id {
                case "@open": openAt = max(at, roundHalf(nowMs())); if closeAt < openAt + 600_000 { closeAt = openAt + 600_000 }; if startAt < closeAt + 600_000 { startAt = closeAt + 600_000 }
                case "@close": closeAt = max(at, max(openAt, nowMs()) + 600_000); startAt = open ? closeAt + 3_600_000 : max(startAt, closeAt + 600_000)
                case "@start": startAt = max(at, open ? closeAt + 600_000 : minStart)
                default: roundAt[p.id] = max(at, minStart)
                }
            } onCancel: { pick = nil }
        }
        .onAppear {
            if startAt == 0 { startAt = roundHalf(nowMs() + (open ? 26 : 2) * 3_600_000); closeAt = roundHalf(nowMs() + 24 * 3_600_000); timed = open }
        }
        .task {
            if !open { await Tours.loadQuota() }
        }
    }

    private func nowMs() -> Double { Date().timeIntervalSince1970 * 1000 }
    private func nameOf(_ u: String) -> String { u == me ? "أنت" : hub.state.friends.first { $0.uid == u }?.username ?? "" }

    private func create() {
        busy = true
        let keys = Set(expectedRounds(format, count).map { $0.0 })
        var go: [String: Int] = [:]
        for o in gameOptsFor(kind, spanish: spanish, opts, teams: teamSize == 2) { go[o.key] = Swift.min(o.max, Swift.max(o.min, opts[o.key] ?? o.def)) }
        let spec: JSON = [
            "name": name.trimmingCharacters(in: .whitespaces), "kind": kind, "teamSize": teamSize, "complex": complex, "spanish": spanish,
            "format": ["league", "knockout", "groups"][format], "bestOf": bestOf == 1 ? 3 : 1, "finalBestOf": (finalBestOf == 1 || bestOf == 1) ? 3 : 1,
            "turnLimit": timer, "instant": now0, "seats": seats, "pro": ["manualProjects": manualProjects, "qaid": qaid, "sawa": sawa, "autoLast": autoLast],
            "startAt": (timed || open) ? startAt : 0, "dayFrom": dayFrom, "dayTo": dayTo, "slotMins": slots[slot], "postpone": postpone, "draw": draw, "pick": now0 && teamSize == 2 && pickPartners,
            "voice": voice, "chat": chat, "roundAt": roundAt.filter { keys.contains($0.key) }, "gameOpts": go,
        ]
        let pairs = stride(from: 0, to: max(all.count - 1, 0), by: 2).map { [all[$0], all[$0 + 1]] }
        Task { @MainActor in
            do {
                let r = open && rapid
                    ? try await Api.post("/tours/create-open", ["spec": spec, "max": maxN, "hours": Double(hoursText) ?? 0])
                    : open
                    ? try await Api.post("/tours/create-open", ["spec": spec, "max": maxN, "closeAt": closeAt, "openAt": openAt])
                    : try await Api.post("/tours/create", ["spec": spec, "invite": invited, "play": play, "teams": pairs])
                Tours.shared.bump += 1
                Announcer.announce(open ? "انشرت البطولة ووصل الإشعار للكل" : "انشأت البطولة ووصلت الدعوات")
                onCreated(r.str("id"))
                Tours.shared.afterJoin(r.str("id"), r)
            } catch { Announcer.announce(Tours.error(error)); if !open { await Tours.loadQuota() } }
            busy = false
        }
    }
}

/// جولة يغيّر المنظّم موعدها
struct RoundEdit: Identifiable { let id: String; let title: String; let at: Double }

/// اختيار يوم ووقت الجولة (بتوقيت السعودية)
private struct RoundTimeSheet: View {
    let edit: RoundEdit
    var note = "بتوقيت السعودية. يوصل إشعار للاعبين بالموعد الجديد."
    let onSave: (Double) -> Void
    let onCancel: () -> Void
    @State private var date = Date()
    var body: some View {
        Sheet(title: "موعد \(edit.title)", onBack: onCancel) {
            DatePicker(tr("اليوم والوقت"), selection: $date, in: Date()..., displayedComponents: [.date, .hourAndMinute])
                .datePickerStyle(.graphical)
                .environment(\.timeZone, TimeZone(identifier: "Asia/Riyadh") ?? .current)
                .tint(Palette.gold)
            Note(note)
            MButton("حفظ", .primary) { onSave((date.timeIntervalSince1970 * 1000).rounded()) }
        }
        .onAppear { date = Date(timeIntervalSince1970: edit.at / 1000) }
    }
}

/// الفورية: كم وافق من المقاعد، وبعد ٥ دقايق خيارات المنظّم
private struct InstantWait: View {
    let v: JSON
    let teamGame: Bool
    let busy: Bool
    let fill: (String, String) -> Void

    var body: some View {
        let sp = v.obj("spec") ?? [:]
        let seats = sp.int("seats", 4)
        let ok = v.objs("players").filter { $0.str("st") == "a" }.count / (teamGame ? 2 : 1)
        // الساعة من السيرفر (عشان فرق ساعة الجوال)
        let skew = v.num("now") - Date().timeIntervalSince1970 * 1000
        let unit = teamGame ? "فرق" : "لاعبين"
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let now = ctx.date.timeIntervalSince1970 * 1000 + skew
            let fillAt = v.num("created") + 5 * 60_000
            let cancelIn = Int(max(0, (v.num("inviteBy") - now) / 60_000)) + 1
            let minN = teamGame ? 2 : 4
            let ko = sp.str("format") == "knockout"
            VStack(alignment: .leading, spacing: 10) {
                BodyText("وافق \(ok) من \(seats) \(unit). تبدأ أول ما يكتمل العدد.")
                if !v.bool("isOwner") {
                    Note("إذا ما اكتمل العدد، المنظم يختار بعد ٥ دقايق. وتنلغي لحالها بعد \(cancelIn) دقيقة.")
                } else if now < fillAt {
                    let s = Int(max(0, (fillAt - now) / 1000))
                    Note("إذا ما اكتمل العدد، تطلع لك الخيارات بعد \(s / 60):\(String(format: "%02d", s % 60)).")
                } else {
                    SectionTitle("ما اكتمل العدد")
                    MButton("إضافة روبوتات", .primary, enabled: !busy && ok >= 1) { fill("bots", "انضافت الروبوتات، البطولة تبدأ") }
                    Note("الروبوتات تكمل المقاعد الفاضية. إذا فاز روبوت ما تنحسب كأس لأحد.")
                    MButton(ko ? "قرعة" : "ابدأ بالموجودين", enabled: !busy && ok >= minN) { fill(ko ? "draw" : "start", "البطولة تبدأ") }
                    Note(ko ? "ناس يتأهلون مباشرة بالقرعة والباقي يلعبون." : "تبدأ بالموافقين بس.")
                    if ok < minN { Note("تحتاج \(teamGame ? "فريقين" : "٤ لاعبين") على الأقل.") }
                    Note("تنلغي لحالها بعد \(cancelIn) دقيقة إذا ما اخترت.")
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}
