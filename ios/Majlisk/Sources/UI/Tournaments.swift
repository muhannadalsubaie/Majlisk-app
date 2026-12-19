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
    var body: some View {
        Group {
            if creating != 0 { TourCreateScreen(open: creating == 2, onBack: { creating = 0 }) { id in creating = 0; openId = id } }
            else if let openId { TourPage(id: openId, onBack: { self.openId = nil }, openTable: openTable).id(openId) }
            else { ToursList(profile: profile, navigate: navigate, onOpen: { openId = $0 }, onCreate: { creating = $0 }) }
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
    let onOpen: (String) -> Void
    let onCreate: (Int) -> Void
    @ObservedObject private var tours = Tours.shared
    @State private var list: [JSON]?
    @State private var err: String?
    var body: some View {
        Screen {
            TopBar("البطولات", onBack: { navigate(.menu) }, tabRoot: true)
            if profile?.isPro == true { MButton("➕ إنشاء بطولة", .primary) { onCreate(1) } }
            else { Note("إنشاء البطولات للمشتركين في الباقة، والمشاركة والتفرج للكل.") }
            if profile?.dev == true { MButton("📣 بطولة عامة (للمطور)") { onCreate(2) } }
            if let err { Note(err) }
            if let list {
                if list.isEmpty { Note("ما فيه بطولات الحين.") }
                ForEach(Array(list.enumerated()), id: \.offset) { _, t in TourRow(t: t) { onOpen(t.str("id")) } }
            } else if err == nil { Note("جارٍ التحميل…") }
        }
        .task(id: tours.bump) {
            while !Task.isCancelled {
                do { list = try await Tours.list(); err = nil } catch { if list == nil { err = Tours.error(error) } }
                try? await Task.sleep(nanoseconds: 30_000_000_000)
            }
        }
    }
}

private struct TourRow: View {
    let t: JSON
    let onClick: () -> Void
    var body: some View {
        let phase = t.str("phase"), live = t.int("live"), mine = t.bool("mine"), friend = t.bool("friend")
        let unit = t.int("teamSize") == 2 ? "فريق" : "لاعب"
        var sub = ["\(t.str("game"))، \(Tours.formatName(t.str("format")))، \(t.int("teams")) \(unit)", phase == "invite" ? "تنتظر البداية" : phaseText(phase, false)]
        if live > 0 { sub.append(live == 1 ? "مباراة مباشرة" : "\(live) مباريات مباشرة") }
        if phase == "done" && !t.str("champ").isEmpty { sub.append("البطل \(t.str("champ"))") }
        else if t.num("next") > 0 { sub.append("المباراة الجاية \(Tours.whenText(t.num("next")))") }
        let spoken = ([t.str("name")] + (mine ? ["أنت فيها"] : []) + (friend && !mine ? ["فيها أخوياك"] : []) + sub).joined(separator: "، ")
        return Button(action: onClick) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 8) {
                    Text("🏆").font(.system(size: 22))
                    Text(t.str("name")).font(.system(size: fs(17), weight: .heavy)).foregroundColor(Palette.text).lineLimit(1)
                    Spacer()
                    if live > 0 { Pill(text: "● مباشر", color: liveRed) }
                    else { Pill(text: phase == "invite" ? "تنتظر" : phaseText(phase, false), color: phase == "done" ? Palette.textDim : Palette.gold) }
                }
                Text(tr(sub.joined(separator: " · "))).font(.system(size: fs(13))).foregroundColor(Palette.textDim).multilineTextAlignment(.leading)
                if mine || friend {
                    HStack(spacing: 6) {
                        if mine { Pill(text: "أنت فيها", color: Palette.gold) }
                        if friend { Pill(text: "فيها أخوياك", color: winGreen) }
                    }
                }
            }
            .padding(14).frame(maxWidth: .infinity, alignment: .leading)
            .background(cardBg).clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(mine ? Palette.gold : Palette.gold.opacity(0.18), lineWidth: mine ? 1.5 : 1))
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(spoken))
        .accessibilityAddTraits(.isButton)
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
                try? await Task.sleep(nanoseconds: 20_000_000_000)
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
            do { try await Tours.act(path, id, extra); if let done { Announcer.announce(done) }; reload += 1 }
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
        if v.num("inviteBy") > 0 { Note("آخر وقت للموافقة \(Tours.whenText(v.num("inviteBy"))). البطولة تبدأ أول ما يوافق الكل.") }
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
        BodyText("التسجيل مفتوح لين \(Tours.whenText(open.num("closeAt"))).")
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
            let kx = (x.str("stage") != "G" && x.str("stage") != "L") ? 1 : 0, ky = (y.str("stage") != "G" && y.str("stage") != "L") ? 1 : 0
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
        let champ = entrants[v.str("champId")], second = entrants[v.str("secondId")]
        let names = (champ?.names.isEmpty == false) ? champ!.names.joined(separator: " و") : v.str("champ")
        VStack(spacing: 8) {
            Text("🏆").font(.system(size: 44))
            Text(tr("البطل")).font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.gold)
            HStack(spacing: 8) { ForEach(Array((champ?.uids ?? []).enumerated()), id: \.offset) { i, u in Avatar(uid: u, name: champ!.names.indices.contains(i) ? champ!.names[i] : "", size: 54) } }
            Text(names).font(.system(size: fs(19), weight: .heavy)).foregroundColor(Palette.text).multilineTextAlignment(.center)
            if let second { Text(tr("🥈 المركز الثاني: \(second.names.joined(separator: " و"))")).font(.system(size: fs(13))).foregroundColor(Palette.textDim) }
        }
        .padding(16).frame(maxWidth: .infinity)
        .background(Palette.gold.opacity(0.14)).clipShape(RoundedRectangle(cornerRadius: 20))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Palette.gold, lineWidth: 2))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("بطل \(v.str("name")): \(names)" + (second.map { "، والمركز الثاني \($0.names.joined(separator: " و"))" } ?? "")))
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
    @State private var timed = false
    @State private var startAt: Double = 0
    @State private var closeAt: Double = 0
    @State private var dayFrom = 20
    @State private var dayTo = 24
    @State private var slot = 3
    @State private var postpone = true
    @State private var play = true
    @State private var draw = false
    @State private var maxN = 32
    @State private var invited: [String] = []
    @State private var busy = false
    @State private var quota: String?
    private let slots = [20, 30, 45, 60, 90, 120]

    private var teamSize: Int { Tours.teamKinds.contains(kind) && (teams || !Tours.soloKinds.contains(kind)) ? 2 : 1 }
    private var me: String { Auth.auth().currentUser?.uid ?? "" }
    private var all: [String] { (play ? [me] : []) + invited }

    var body: some View {
        let timers = kind == "chess" ? [5, 10, 15, 30] : [0, 10, 15, 20, 30]
        Screen {
            TopBar(open ? "بطولة عامة" : "إنشاء بطولة", onBack: onBack)
            if let quota { Note(quota) }
            Field(label: "اسم البطولة", text: $name)
            SectionTitle("اللعبة")
            ForEach(0..<4, id: \.self) { r in
                HStack(spacing: 6) {
                    ForEach(Array(Tours.kinds.dropFirst(r * 3).prefix(3)), id: \.0) { k, n in
                        SmallButton(n, primary: kind == k, label: kind == k ? "\(n)، محددة" : n, compact: true) { kind = k; timer = 0 }.frame(maxWidth: .infinity)
                    }
                }
            }
            if Tours.teamKinds.contains(kind) && Tours.soloKinds.contains(kind) {
                Segmented(label: "اللعب", choices: ["فرق", "فردي"], value: teamSize == 2 ? 0 : 1, isOwner: true) { teams = $0 == 0 }
            }
            if kind == "trix" || kind == "jackaroo" { SwitchRow(label: "كمبلكس", isOn: complex) { complex = $0 } }
            if kind == "scopa" { SwitchRow(label: "سكوبا إسبانية", isOn: spanish) { spanish = $0 } }
            Segmented(label: "النظام", choices: ["دوري", "خروج المغلوب", "مجموعات"], value: format, isOwner: true) { format = $0 }
            Segmented(label: "المباراة", choices: ["وحدة", "أفضل ٢ من ٣"], value: bestOf, isOwner: true) { bestOf = $0; if $0 == 1 { finalBestOf = 1 } }
            if format != 0 { Segmented(label: "النهائي", choices: ["وحدة", "أفضل ٢ من ٣"], value: finalBestOf, isOwner: true) { finalBestOf = $0 } }
            Segmented(label: kind == "chess" ? "ساعة كل لاعب (دقايق)" : "مؤقت الدور (ثواني)", choices: timers.map { $0 == 0 ? "بدون" : "\($0)" }, value: timers.firstIndex(of: timer) ?? 0, isOwner: true) { timer = timers[$0] }
            if kind == "baloot" {
                SectionTitle("خيارات المشتركين")
                Note("تتفعل بس إذا كل المشاركين مشتركين في الباقة.")
                SwitchRow(label: "المشاريع يدوي", isOn: manualProjects) { manualProjects = $0 }
                SwitchRow(label: "القيد والقطع", isOn: qaid) { qaid = $0 }
                SwitchRow(label: "سوا", isOn: sawa) { sawa = $0 }
                SwitchRow(label: "آخر أكلة تلقائي", isOn: autoLast) { autoLast = $0 }
            }
            SectionTitle("المواعيد (بتوقيت السعودية)")
            if open {
                TimeStepper(label: "قفل التسجيل", value: closeAt) { closeAt = max($0, roundHalf(nowMs() + 600_000)) }
                TimeStepper(label: "البداية", value: startAt) { startAt = max($0, closeAt + 600_000) }
            } else {
                SwitchRow(label: "موعد محدد للبداية", isOn: timed, onChange: { timed = $0 }, description: timed ? nil : "بدونه تبدأ أول ما يوافق الكل")
                if timed { TimeStepper(label: "البداية", value: startAt) { startAt = max($0, roundHalf(nowMs() + 600_000)) } }
            }
            Stepper2(text: "اللعب من: \(hourText(dayFrom))", less: "اللعب من أبكر", more: "اللعب من أخر",
                     onLess: { if dayFrom > 0 { dayFrom -= 1 } }, onMore: { if dayFrom < 23 { dayFrom += 1; if dayTo <= dayFrom { dayTo = dayFrom + 1 } } })
            Stepper2(text: "إلى: \(hourText(dayTo))", less: "إلى أبكر", more: "إلى أخر",
                     onLess: { if dayTo > 1 { dayTo -= 1; if dayFrom >= dayTo { dayFrom = dayTo - 1 } } }, onMore: { if dayTo < 24 { dayTo += 1 } })
            Segmented(label: "وقت كل مباراة (دقايق)", choices: slots.map { "\($0)" }, value: slot, isOwner: true) { slot = $0 }
            SwitchRow(label: "السماح بالتأجيل", isOn: postpone, onChange: { postpone = $0 }, description: "تأجيل وحدة لكل فريق في البطولة إذا وافق الفريق الثاني")
            if open {
                SectionTitle("العدد الأقصى")
                Stepper2(text: "\(maxN) \(teamSize == 2 ? "فريق" : "لاعب")", less: "أقل", more: "أكثر",
                         onLess: { maxN = max(4, maxN - 1) }, onMore: { maxN = min(64, maxN + 1) })
                Note("من ٤ إلى ٦٤. يوصل إشعار لكل اللاعبين، واللي يسجل لحاله في ألعاب الفرق ينحط مع شريك بالقرعة.")
            } else {
                SectionTitle("المشاركين")
                SwitchRow(label: "أشارك فيها", isOn: play) { play = $0 }
                if teamSize == 2 { SwitchRow(label: "الفرق بالقرعة", isOn: draw, onChange: { draw = $0 }, description: draw ? nil : "الفرق حسب ترتيب اختيارك: كل اثنين ورا بعض فريق") }
                if hub.state.friends.isEmpty { Note("أضف أخوياك أول عشان تدعوهم.") }
                ForEach(hub.state.friends) { f in
                    SwitchRow(label: f.username, isOn: invited.contains(f.uid)) { on in if on { invited.append(f.uid) } else { invited.removeAll { $0 == f.uid } } }
                }
                Note("\(teamSize == 2 ? "الفرق" : "اللاعبين"): \(all.count / teamSize) (من ٤ إلى ١٦)" + (teamSize == 2 && all.count % 2 == 1 ? "، العدد لازم يكون زوجي" : ""))
                if teamSize == 2 && !draw && all.count >= 2 {
                    let pairs = stride(from: 0, to: all.count - 1, by: 2).map { [all[$0], all[$0 + 1]] }
                    ForEach(Array(pairs.enumerated()), id: \.offset) { i, p in Note("الفريق \(i + 1): \(nameOf(p[0])) و\(nameOf(p[1]))") }
                }
            }
            MButton(open ? "إنشاء ونشر" : "إنشاء وإرسال الدعوات", .primary, enabled: !busy && !name.trimmingCharacters(in: .whitespaces).isEmpty) { create() }
        }
        .onAppear {
            if startAt == 0 { startAt = roundHalf(nowMs() + (open ? 26 : 2) * 3_600_000); closeAt = roundHalf(nowMs() + 24 * 3_600_000); timed = open }
        }
        .task {
            guard !open, let q = try? await Tours.quota() else { return }
            quota = "باقي لك \(max(0, q.int("max") - q.int("made"))) من \(q.int("max")) بطولات هذا الشهر"
        }
    }

    private func nowMs() -> Double { Date().timeIntervalSince1970 * 1000 }
    private func nameOf(_ u: String) -> String { u == me ? "أنت" : hub.state.friends.first { $0.uid == u }?.username ?? "" }

    private func create() {
        busy = true
        let spec: JSON = [
            "name": name.trimmingCharacters(in: .whitespaces), "kind": kind, "teamSize": teamSize, "complex": complex, "spanish": spanish,
            "format": ["league", "knockout", "groups"][format], "bestOf": bestOf == 1 ? 3 : 1, "finalBestOf": (finalBestOf == 1 || bestOf == 1) ? 3 : 1,
            "turnLimit": timer, "pro": ["manualProjects": manualProjects, "qaid": qaid, "sawa": sawa, "autoLast": autoLast],
            "startAt": (timed || open) ? startAt : 0, "dayFrom": dayFrom, "dayTo": dayTo, "slotMins": slots[slot], "postpone": postpone, "draw": draw,
        ]
        let pairs = stride(from: 0, to: max(all.count - 1, 0), by: 2).map { [all[$0], all[$0 + 1]] }
        Task { @MainActor in
            do {
                let r = open
                    ? try await Api.post("/tours/create-open", ["spec": spec, "max": maxN, "closeAt": closeAt])
                    : try await Api.post("/tours/create", ["spec": spec, "invite": invited, "play": play, "teams": pairs])
                Tours.shared.bump += 1
                Announcer.announce(open ? "انشرت البطولة ووصل الإشعار للكل" : "انشأت البطولة ووصلت الدعوات")
                onCreated(r.str("id"))
            } catch { Announcer.announce(Tours.error(error)) }
            busy = false
        }
    }
}

/// جولة يغيّر المنظّم موعدها
struct RoundEdit: Identifiable { let id: String; let title: String; let at: Double }

/// اختيار يوم ووقت الجولة (بتوقيت السعودية)
private struct RoundTimeSheet: View {
    let edit: RoundEdit
    let onSave: (Double) -> Void
    let onCancel: () -> Void
    @State private var date = Date()
    var body: some View {
        Sheet(title: "موعد \(edit.title)", onBack: onCancel) {
            DatePicker(tr("اليوم والوقت"), selection: $date, in: Date()..., displayedComponents: [.date, .hourAndMinute])
                .datePickerStyle(.graphical)
                .environment(\.timeZone, TimeZone(identifier: "Asia/Riyadh") ?? .current)
                .tint(Palette.gold)
            Note("بتوقيت السعودية. يوصل إشعار للاعبين بالموعد الجديد.")
            MButton("حفظ", .primary) { onSave((date.timeIntervalSince1970 * 1000).rounded()) }
        }
        .onAppear { date = Date(timeIntervalSince1970: edit.at / 1000) }
    }
}
