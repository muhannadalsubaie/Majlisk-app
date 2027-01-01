import SwiftUI

/// إحصائية لعبة في الشهر
struct GameStat { let p, w, l, d, best, cur: Int }
/// ميدالية في السجل: v ١ برونزية، ٢ فضية، ٣ ذهبية، ٤ بطل الشهر
struct MedalRec: Identifiable { let id = UUID(); let month, kind: String; let v, n: Int }
struct PlayerInfo {
    let uid, username: String
    let me: Bool
    let bio, month: String
    let stats: [(String, GameStat)]
    let medals: [MedalRec]
    let friend, banned, sent: Bool
    var trophies: [TrophyRec] = []
    /// الجنس (لصاحب الملف بس): f أنثى، m ذكر، فاضي ما حدد
    var gender = ""
}
/// كأس البطولة (البطل) أو ميدالية المركز الثاني
/// t: cup البطل (الكأس والذهبية)، silver الثاني، bronze الثالث، second سجل قديم (الثاني بذهبية)
struct TrophyRec { let t: String; let name, kind: String; let at: Double; let teams: Int; let partner: String }
struct BoardEntry: Identifiable {
    var id: String { uid }; let uid, username: String; let best: Int; var cups = 0, silver = 0, bronze = 0
    /// كؤوس وميداليات البطولات في نفس اللعبة: «🏆2 🥈1 🥉3»
    var trophyLine: String? {
        let a = [cups > 0 ? "🏆\(cups)" : nil, silver > 0 ? "🥈\(silver)" : nil, bronze > 0 ? "🥉\(bronze)" : nil].compactMap { $0 }
        return a.isEmpty ? nil : a.joined(separator: " ")
    }
    var trophySay: String {
        let a = [cups > 0 ? "\(cups) كأس" : nil, silver > 0 ? "\(silver) فضية" : nil, bronze > 0 ? "\(bronze) برونزية" : nil].compactMap { $0 }
        return a.isEmpty ? "" : "، بطولات: " + a.joined(separator: "، ")
    }
}
struct Champion: Identifiable { var id: String { kind }; let kind, uid, username: String; let best: Int }
struct PlayerTarget: Identifiable, Equatable { let id = UUID(); let uid: String?; let username: String? }

let MEDAL_ICONS = ["", "🥉", "🥈", "🥇", "👑"]
let MEDAL_LABELS = ["", "برونزية", "فضية", "ذهبية", "بطل الشهر"]
private let MONTHS = ["يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"]
private let GAME_ORDER = ["baloot", "domino", "jackaroo", "ludo", "tarneeb", "trix", "konkan", "shayeb", "chess", "lono", "n99", "farkle", "scopa", "pool"]
func monthLabel(_ m: String) -> String {
    let i = (Int(m.dropFirst(5).prefix(2)) ?? 1) - 1
    return "\(MONTHS.indices.contains(i) ? MONTHS[i] : "") \(m.prefix(4))"
}
func medalOf(_ best: Int) -> Int { [3, 5, 10].filter { best >= $0 }.count }
func gameName(_ kind: String) -> String { GAME_NAMES[kind] ?? kind }

/// الملف الشخصي للاعب ولوحة المتصدرين: يفتحون فوق أي شاشة
final class Players: ObservableObject {
    static let shared = Players()
    @Published var open: PlayerTarget?
    @Published var board = false
    /// إعلان رقم قياسي: يطلع فوق الشاشة شوي
    @Published var notice: String?
    /// ميداليات الشهر للاعبين الطاولة الحالية في لعبتها
    @Published var tableMedals: [String: Int] = [:]
    /// مستوى لاعبين الطاولة في لعبتها (uid ← ٠ مبتدئ … ٥ نابغة): شارة صغيرة تحت صورته (البلوت له بطاقته)
    @Published var tableLevels: [String: Int] = [:]
    /// الطاولة اللي أنت فيها (لزر «دعوة للطاولة»)
    var tableId: String?
    /// اللعب السريع: ما فيه دعوات
    var noInvite = false

    func show(_ uid: String?, _ username: String? = nil) {
        if let uid, uid.hasPrefix("bot-") { return }
        present(PlayerTarget(uid: uid, username: username), tries: 15)
    }
    private weak var host: UIViewController?
    /// الشاشة الأساسية ما تقدر تفتح شي وفوقها نافذة (الأصدقاء، اللاعبون…): كان الملف ينتظر لين ترجع.
    /// فلو فيه نافذة مفتوحة نفتحه فوقها على طول
    private func present(_ t: PlayerTarget, tries: Int) {
        guard let top = topViewController(), top.presentingViewController != nil else { open = t; return }
        if let host, host === top { return }
        // نافذة تتقفل الحين، أو قائمة صغيرة: ننتظرها لحظة
        if top.isBeingDismissed || top.isBeingPresented || top is UIAlertController || String(describing: type(of: top)).contains("ContextMenu") {
            if tries > 0 { DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { self.present(t, tries: tries - 1) } } else { open = t }
            return
        }
        let close: () -> Void = { [weak self] in self?.host?.dismiss(animated: true) }
        let vc = UIHostingController(rootView: SchemeRoot { LangRoot { PlayerProfileView(target: t, onClose: close) } })
        vc.modalPresentationStyle = .fullScreen
        vc.view.backgroundColor = UIColor(Palette.green900)
        host = vc
        top.present(vc, animated: true)
    }
    func medalLabel(_ uid: String?) -> String? {
        guard let uid, let m = tableMedals[uid], (1...3).contains(m) else { return nil }
        return "ميدالية \(MEDAL_LABELS[m])"
    }

    static func load(_ uid: String?, _ username: String?) async throws -> PlayerInfo {
        var body: JSON = [:]
        if let uid { body["uid"] = uid }
        if let username { body["username"] = username }
        let r = try await Api.post("/profile/view", body)
        let st = r.obj("stats") ?? [:]
        let stats = st.compactMap { (k, v) -> (String, GameStat)? in
            guard let o = v as? JSON else { return nil }
            return (k, GameStat(p: o.int("p"), w: o.int("w"), l: o.int("l"), d: o.int("d"), best: o.int("best"), cur: o.int("cur")))
        }.sorted { $0.1.p > $1.1.p }
        let medals = r.objs("medals").map { MedalRec(month: $0.str("m"), kind: $0.str("k"), v: $0.int("v"), n: $0.int("n")) }
        return PlayerInfo(uid: r.str("uid"), username: r.str("username"), me: r.bool("self"), bio: r.str("bio"), month: r.str("month"),
                          stats: stats, medals: medals, friend: r.bool("friend"), banned: r.bool("banned"), sent: r.bool("sent"),
                          trophies: r.objs("trophies").map { TrophyRec(t: $0.str("t"), name: $0.str("name"), kind: $0.str("kind"), at: ($0["at"] as? NSNumber)?.doubleValue ?? 0, teams: $0.int("teams"), partner: $0.str("partner")) },
                          gender: r.str("gender"))
    }

    nonisolated(unsafe) static var demoBoard = false
    static func loadBoard() async throws -> (month: String, lists: [(String, [BoardEntry])], champions: (String, [Champion])?) {
        // وضع العرض (صور المتجر): بيانات ثابتة
        let r: JSON
        if demoBoard, let u = Bundle.main.url(forResource: "board", withExtension: "json", subdirectory: "Media/demo"), let d = try? Data(contentsOf: u),
           let j = (try? JSONSerialization.jsonObject(with: d)) as? JSON { r = j } else { r = try await Api.post("/board") }
        let b = r.obj("board") ?? [:]
        let lists = b.compactMap { (k, v) -> (String, [BoardEntry])? in
            let l = ((v as? [Any]) ?? []).compactMap { $0 as? JSON }.map { BoardEntry(uid: $0.str("uid"), username: $0.str("username"), best: $0.int("best"), cups: $0.int("cups"), silver: $0.int("silver"), bronze: $0.int("bronze")) }
            return l.isEmpty ? nil : (k, l)
        }.sorted { (GAME_ORDER.firstIndex(of: $0.0) ?? 99) < (GAME_ORDER.firstIndex(of: $1.0) ?? 99) }
        let ch = r.obj("champions").map { c in
            (c.str("month"), c.objs("list").map { Champion(kind: $0.str("kind"), uid: $0.str("uid"), username: $0.str("username"), best: $0.int("best")) })
        }
        return (r.str("month"), lists, ch)
    }

    func refreshTableMedals(_ uids: [String], kind: String, local: Bool) async {
        if local || uids.isEmpty { await MainActor.run { tableMedals = [:] }; return }
        guard let r = try? await Api.post("/profile/medals", ["uids": uids, "kind": kind]) else { return }
        let m = (r.obj("medals") ?? [:]).compactMapValues { ($0 as? NSNumber)?.intValue }
        await MainActor.run { tableMedals = m }
    }
}

/// إعلان الرقم القياسي فوق الشاشة (يختفي بعد ٦ ثواني)
struct RecordNotice: View {
    @ObservedObject private var players = Players.shared
    var body: some View {
        if let text = players.notice {
            Text(trSpoken(text)).font(.system(size: fs(15), weight: .bold)).foregroundColor(Color(red: 0.1, green: 0.08, blue: 0.02))
                .multilineTextAlignment(.center).padding(14).frame(maxWidth: 420)
                .background(Palette.goldSoft).clipShape(RoundedRectangle(cornerRadius: 14)).padding(12)
                .onTapGesture { players.notice = nil }
                .task(id: text) { try? await Task.sleep(nanoseconds: 6_000_000_000); if players.notice == text { players.notice = nil } }
                .accessibilityHidden(true)
        }
    }
}

private struct StatCell: View {
    let value: String, label: String
    var body: some View {
        VStack(spacing: 2) {
            Text(value).font(.system(size: fs(19), weight: .heavy)).foregroundColor(Palette.text)
            Text(trSpoken(label)).font(.system(size: fs(12))).foregroundColor(Palette.textDim).multilineTextAlignment(.center)
        }.frame(maxWidth: .infinity).accessibilityElement(children: .combine)
    }
}

private struct GameStatCard: View {
    let kind: String, s: GameStat
    var body: some View {
        let medal = medalOf(s.best)
        let pct = s.w + s.l > 0 ? "\((s.w * 100 + (s.w + s.l) / 2) / (s.w + s.l))٪" : "-"
        VStack(spacing: 8) {
            HStack {
                Text(trSpoken(gameName(kind))).font(.system(size: fs(17), weight: .bold)).foregroundColor(Palette.text).accessibilityAddTraits(.isHeader)
                Spacer()
                if medal > 0 { Text(MEDAL_ICONS[medal]).font(.system(size: 20)).accessibilityLabel(tr("ميدالية \(MEDAL_LABELS[medal])")) }
            }
            HStack { StatCell(value: "\(s.p)", label: "مباراة"); StatCell(value: "\(s.w)", label: "فوز"); StatCell(value: "\(s.l)", label: "خسارة") }
            HStack { StatCell(value: pct, label: "نسبة الفوز"); StatCell(value: "\(s.best)", label: "أطول فوز متتالي"); StatCell(value: "\(s.cur)", label: "متتالي الحين") }
            if s.d > 0 { HStack { StatCell(value: "\(s.d)", label: "تعادل") } }
        }
        .padding(12).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

struct PlayerProfileView: View {
    let target: PlayerTarget
    let onClose: () -> Void
    /// صفحة «حسابي» (بعنوانها)، وإعدادات ملفك في النقاط الثلاث
    var page = false
    var selfItems: (() -> AnyView)? = nil
    /// صورتك واسم المستخدم: فوق في صفحة «تعديل الملف الشخصي»
    var selfEdit: (() -> AnyView)? = nil
    @State private var info: PlayerInfo?
    @State private var failed = false
    @State private var reload = 0
    @State private var tab = 0
    @State private var editBio = false
    @State private var bioText = ""
    @State private var bioErr = ""
    @State private var gender = ""
    @State private var report = false
    @State private var reportText = ""
    @State private var confirmRemove = false
    @State private var devBan = false
    @ObservedObject private var session = Session.shared

    private var isDev: Bool { session.profile?.dev == true || session.profile?.unlimited == true }

    private func act(_ done: String, _ f: @escaping () async throws -> Void) {
        Task {
            do { try await f(); Announcer.announce(done); reload += 1 } catch { Announcer.announce(Social.error(error)) }
        }
    }

    @ViewBuilder private func menu(_ p: PlayerInfo) -> some View {
        Menu {
            if let tid = Players.shared.tableId, p.friend, !Players.shared.noInvite {
                Button(tr("دعوة للطاولة")) { act("انرسلت الدعوة لـ\(p.username)") { try await Social.inviteFriend(tableId: tid, uid: p.uid, seat: nil) } }
            }
            if p.friend { Button(tr("إلغاء الصداقة")) { confirmRemove = true } }
            else if p.sent { Button(tr("إلغاء طلب الصداقة")) { act("انلغى الطلب") { try await Social.cancelRequest(p.uid) } } }
            else { Button(tr("إضافة صديق")) { act("انرسل طلب الصداقة") { _ = try await Social.requestFriend(p.username) } } }
            if p.banned { Button(tr("إلغاء الحظر")) { act("انلغى الحظر") { try await Social.unban(p.uid) } } }
            else { Button(tr("حظر")) { act("انحظر \(p.username) من طاولاتك") { _ = try await Api.post("/bans/add", ["uid": p.uid]) } } }
            Button(tr("بلاغ"), role: .destructive) { reportText = ""; report = true }
            if isDev { Button(tr("⛔ حظر المطوّر")) { devBan = true } }
        } label: {
            Text("⋮").font(.system(size: 28, weight: .bold)).foregroundColor(Palette.gold).frame(width: 48, height: 48)
        }
        .accessibilityLabel(tr("المزيد من الخيارات"))
    }

    var body: some View {
        Screen {
            HStack {
                TopBarBack(tabRoot: false, action: onClose)
                Spacer()
                if page { Text(trSpoken("حسابي")).font(.system(size: 24, weight: .heavy)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader); Spacer() }
                if let selfItems, info == nil || info?.me == true {
                    Menu {
                        if let p = info { Button(tr("✏️ تعديل الملف الشخصي")) { bioText = p.bio; bioErr = ""; gender = p.gender; editBio = true } }
                        selfItems()
                    } label: {
                        Text("⋮").font(.system(size: 28, weight: .bold)).foregroundColor(Palette.gold).frame(width: 48, height: 48)
                    }
                    .accessibilityLabel(tr("إعدادات الملف الشخصي"))
                } else if let p = info {
                    if p.me { SmallButton("✏️ تعديل", label: "تعديل الملف الشخصي") { bioText = p.bio; bioErr = ""; gender = p.gender; editBio = true } }
                    else { menu(p) }
                }
            }
            if let p = info { content(p) }
            else { Note(failed ? "تعذّر فتح الملف، حاول مرة ثانية" : "جارٍ التحميل…") }
        }
        .task(id: reload) {
            do { info = try await Players.load(target.uid, target.username); failed = false } catch { failed = true }
        }
        .sheet(isPresented: $editBio) {
            // الجنس: يحدد أسماء الروبوتات اللي تضيفها
            Sheet(title: "تعديل الملف الشخصي", onBack: { editBio = false }) {
                if let selfEdit { selfEdit() }
                Segmented(label: "الجنس", choices: ["ذكر", "أنثى"], value: gender == "f" ? 1 : gender == "m" ? 0 : -1, isOwner: true) { i in
                    let g = i == 1 ? "f" : "m"
                    gender = g
                    Task {
                        do { try await Api.post("/profile/gender", ["gender": g]); Announcer.announce("انحفظ"); reload += 1 }
                        catch { Announcer.announce("تعذّر الحفظ، حاول مرة ثانية") }
                    }
                }
                Note("يحدد أسماء الروبوتات اللي تضيفها في طاولتك. ما يطلع لأحد في ملفك.")
                Field(label: "اكتب نبذة عنك (150 حرف)", text: $bioText)
                    .onChange(of: bioText) { v in if v.count > 150 { bioText = String(v.prefix(150)) } }
                Note("\(bioText.count) من 150")
                if !bioErr.isEmpty { Text(trSpoken(bioErr)).foregroundColor(Palette.goldSoft) }
                MButton("حفظ النبذة", .primary) {
                    Task {
                        do { try await Api.post("/profile/bio", ["bio": bioText.trimmingCharacters(in: .whitespacesAndNewlines)]); editBio = false; Announcer.announce("انحفظت النبذة"); reload += 1 }
                        catch { bioErr = (error as? ApiError)?.code == "bad-word" ? "النبذة فيها كلمة غير مسموحة" : "تعذّر الحفظ، حاول مرة ثانية"; Announcer.announce(bioErr) }
                    }
                }
            }
        }
        .sheet(isPresented: $report) {
            Sheet(title: "بلاغ على \(info?.username ?? "")", onBack: { report = false }) {
                Field(label: "وش صار؟", text: $reportText)
                MButton("إرسال البلاغ", .primary, enabled: !reportText.trimmingCharacters(in: .whitespaces).isEmpty) {
                    guard let p = info else { return }
                    Task {
                        do { try await Api.post("/support/create", ["kind": "complaint", "text": reportText.trimmingCharacters(in: .whitespacesAndNewlines), "target": p.uid]); report = false; Announcer.announce("وصل بلاغك، وراح يوصلك الرد في المساعدة والدعم") }
                        catch { Announcer.announce((error as? ApiError)?.code == "too-many-tickets" ? "عندك رسائل كثيرة مفتوحة، انتظر الرد عليها" : "تعذّر الإرسال، حاول مرة ثانية") }
                    }
                }
            }
        }
        .alert(tr("إلغاء الصداقة"), isPresented: $confirmRemove) {
            Button(tr("إلغاء الصداقة"), role: .destructive) { if let p = info { act("انشال \(p.username) من أصدقائك") { try await Social.removeFriend(p.uid) } } }
            Button(tr("رجوع"), role: .cancel) {}
        } message: { Text(tr("تبغى تشيل \(info?.username ?? "") من أصدقائك؟")) }
    }

    @ViewBuilder private func content(_ p: PlayerInfo) -> some View {
        Avatar(uid: p.uid, name: p.username, size: 96)
            .padding(3).overlay(Circle().stroke(Palette.gold, lineWidth: 3)).frame(maxWidth: .infinity)
        let monthMedals = p.medals.filter { $0.month == p.month && (1...3).contains($0.v) }.sorted { $0.v > $1.v }
        let medalsText = monthMedals.map { "ميدالية \(MEDAL_LABELS[$0.v]) في \(gameName($0.kind))" }.joined(separator: "، ")
        HStack(spacing: 4) {
            Text(p.username).font(.system(size: fs(22), weight: .heavy)).foregroundColor(ProLooks.shared.nameColor(p.uid) ?? Palette.text)
            if !monthMedals.isEmpty { Text(monthMedals.map { MEDAL_ICONS[$0.v] }.joined()).font(.system(size: 15)) }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore).accessibilityAddTraits(.isHeader)
        .accessibilityLabel(medalsText.isEmpty ? p.username : tr("\(p.username)، \(medalsText)"))
        if devBan && isDev && !p.me { BanBox(name: p.username, key: "uid", value: p.uid) }
        if !p.bio.isEmpty { Text(p.bio).font(.system(size: fs(14))).foregroundColor(Palette.textDim).multilineTextAlignment(.center).frame(maxWidth: .infinity) }
        else if p.me { Note("ما كتبت نبذة عنك، اضغط تعديل").frame(maxWidth: .infinity) }
        HStack(spacing: 0) {
            ForEach(Array(["إحصائيات الشهر", "الميداليات", "الكؤوس"].enumerated()), id: \.offset) { i, label in
                Button { tab = i } label: {
                    VStack(spacing: 6) {
                        Text(trSpoken(label)).font(.system(size: fs(15), weight: .bold)).foregroundColor(tab == i ? Palette.gold : Palette.textDim)
                        Rectangle().fill(tab == i ? Palette.gold : Color.clear).frame(height: 3)
                    }.frame(maxWidth: .infinity).padding(.vertical, 8)
                }
                .accessibilityAddTraits(tab == i ? [.isButton, .isSelected] : .isButton)
            }
        }
        if tab == 0 {
            Text(trSpoken(monthLabel(p.month))).font(.system(size: fs(13))).foregroundColor(Palette.textDim).frame(maxWidth: .infinity)
            if p.stats.isEmpty { Note("ما لعب مباريات أونلاين هذا الشهر") }
            ForEach(p.stats, id: \.0) { item in GameStatCard(kind: item.0, s: item.1) }
        } else if tab == 2 {
            if p.trophies.isEmpty { Note("ما عنده كؤوس للحين") }
            ForEach(Array(p.trophies.enumerated()), id: \.offset) { _, t in
                let f: DateFormatter = { let f = DateFormatter(); f.locale = I18n.dateLocale; f.timeZone = TimeZone(identifier: "Asia/Riyadh"); f.dateFormat = "d MMMM yyyy"; return f }()
                let sub = [gameName(t.kind)] + (t.partner.isEmpty ? [] : ["مع \(t.partner)"]) + ["\(t.teams) \(t.partner.isEmpty ? "لاعب" : "فريق")", f.string(from: Date(timeIntervalSince1970: t.at / 1000))]
                VStack(alignment: .leading, spacing: 4) {
                    Text(trSpoken(trophyTitle(t))).font(.system(size: fs(16), weight: .bold)).foregroundColor(trophyColor(t.t))
                    Text(trSpoken(sub.joined(separator: "، "))).font(.system(size: fs(13))).foregroundColor(Palette.textDim)
                }
                .padding(12).frame(maxWidth: .infinity, alignment: .leading).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 12))
                .accessibilityElement(children: .combine)
            }
        } else {
            if p.medals.isEmpty { Note("ما عنده ميداليات للحين") }
            ForEach(p.medals) { m in
                HStack {
                    Text(trSpoken("\(monthLabel(m.month))، \(gameName(m.kind))")).font(.system(size: fs(15))).foregroundColor(Palette.text)
                    Spacer()
                    Text(trSpoken("\(MEDAL_ICONS[m.v]) \(MEDAL_LABELS[m.v])\(m.v == 4 && m.n > 0 ? " (\(m.n))" : "")")).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.goldSoft)
                }
                .padding(12).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 12))
                .accessibilityElement(children: .combine)
            }
        }
    }
}

struct LeaderboardView: View {
    let onClose: () -> Void
    @State private var month = ""
    @State private var lists: [(String, [BoardEntry])]?
    @State private var champions: (String, [Champion])?
    @State private var failed = false
    @State private var profile: PlayerTarget?

    var body: some View {
        Screen {
            TopBar("المتصدرين", onBack: onClose)
            if let lists {
                Text(trSpoken("أطول فوز متتالي في \(monthLabel(month))")).font(.system(size: fs(13))).foregroundColor(Palette.textDim).frame(maxWidth: .infinity)
                if lists.isEmpty { Note("ما فيه متصدرين للحين هذا الشهر") }
                ForEach(lists, id: \.0) { item in
                    let kind = item.0, list = item.1
                    Text(trSpoken(gameName(kind))).font(.system(size: fs(18), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
                    ForEach(Array(list.enumerated()), id: \.element.id) { i, e in
                        let medal = medalOf(e.best)
                        Button { profile = PlayerTarget(uid: e.uid, username: e.username) } label: {
                            HStack(spacing: 10) {
                                Text("\(i + 1)").font(.system(size: fs(17), weight: .heavy)).foregroundColor(Palette.gold).frame(minWidth: 24)
                                Avatar(uid: e.uid, name: e.username, size: 34)
                                Text(e.username).font(.system(size: fs(16), weight: .bold)).foregroundColor(ProLooks.shared.nameColor(e.uid) ?? Palette.text)
                                Spacer()
                                if medal > 0 { Text(MEDAL_ICONS[medal]).font(.system(size: 18)) }
                                VStack(alignment: .trailing, spacing: 2) {
                                    Text(trSpoken("\(e.best) فوز متتالي")).font(.system(size: fs(14))).foregroundColor(Palette.goldSoft)
                                    if let t = e.trophyLine { Text(verbatim: t).font(.system(size: fs(13))).foregroundColor(Palette.text) }
                                }
                            }.padding(10).background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        .accessibilityElement(children: .ignore).accessibilityAddTraits(.isButton)
                        .accessibilityLabel(tr("\(i + 1)، \(e.username)، \(e.best) فوز متتالي\(medal > 0 ? "، ميدالية \(MEDAL_LABELS[medal])" : "")\(e.trophySay)"))
                    }
                }
            } else { Note(failed ? "تعذّر التحميل، حاول مرة ثانية" : "جارٍ التحميل…") }
        }
        .task {
            do { let r = try await Players.loadBoard(); month = r.month; champions = r.champions; lists = r.lists } catch { failed = true }
        }
        .fullScreenCover(item: $profile) { t in PlayerProfileView(target: t) { profile = nil } }
    }
}

/// بنر أبطال الشهر الماضي (أول ٣ أيام من الشهر): شريط صغير يعرض بطل وحدة كل ٣ ثواني ويلف
struct ChampionsBanner: View {
    let month: String
    let list: [Champion]
    var open: ((String) -> Void)? = nil
    @State private var i = 0
    private let tick = Timer.publish(every: 3, on: .main, in: .common).autoconnect()
    var body: some View {
        if !list.isEmpty {
            let c = list[i % list.count]
            let all = list.map { "بطل \(gameName($0.kind)): \($0.username)، \($0.best) فوز متتالي" }.joined(separator: "، ")
            Button { if let open { open(c.uid) } else { Players.shared.show(c.uid) } } label: {
                HStack(spacing: 10) {
                    Text(verbatim: "👑").font(.system(size: 20))
                    Text(trSpoken("أبطال \(monthLabel(month).components(separatedBy: " ").first ?? "")")).font(.system(size: 13, weight: .heavy)).foregroundColor(Palette.gold).lineLimit(1).fixedSize()
                    ZStack(alignment: .leading) {
                        Text(trSpoken("بطل \(gameName(c.kind)): \(c.username)، \(c.best) فوز متتالي")).font(.system(size: 15, weight: .bold)).foregroundColor(Palette.text).lineLimit(1)
                            .id(i % list.count)
                            .transition(.asymmetric(insertion: .move(edge: .bottom).combined(with: .opacity), removal: .move(edge: .top).combined(with: .opacity)))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading).clipped()
                }
                .padding(.horizontal, 14).frame(height: 56)
                .overlay(alignment: .bottom) {
                    HStack(spacing: 3) { ForEach(list.indices, id: \.self) { k in Circle().fill(Palette.gold.opacity(k == i % list.count ? 1 : 0.25)).frame(width: 4, height: 4) } }.padding(.bottom, 4)
                }
                .background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 16))
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(Palette.gold, lineWidth: 1))
            }
            .buttonStyle(.plain)
            // قارئ الشاشة: ما يتحرك معه، يقرأ كل الأبطال
            .accessibilityElement(children: .ignore).accessibilityAddTraits(.isButton)
            .accessibilityLabel(tr("أبطال \(monthLabel(month)): \(all)"))
            .onReceive(tick) { _ in withAnimation(.easeInOut(duration: 0.5)) { i = (i + 1) % list.count } }
        }
    }
}

/// زر «المتصدرين» تحت العملات في الرئيسية
struct LeadersButton: View {
    var body: some View {
        Button { Players.shared.board = true } label: {
            Text(trSpoken("🏆 المتصدرين")).font(.system(size: fs(16), weight: .heavy)).foregroundColor(Palette.text)
                .padding(.horizontal, 16).padding(.vertical, 9).background(Palette.green700).clipShape(Capsule())
                .overlay(Capsule().stroke(Palette.gold.opacity(0.4), lineWidth: 1))
        }
    }
}

/// بنر الأبطال في الرئيسية
struct HomeChampions: View {
    @State private var champ: (String, [Champion])?
    var body: some View {
        // ‏.task ما يشتغل على Group فاضي، فنحط Color.clear بدون طول عشان يجيب الأبطال
        ZStack { Color.clear.frame(height: 0); if let c = champ { ChampionsBanner(month: c.0, list: c.1) } }
            .task { champ = (try? await Players.loadBoard())?.champions }
    }
}

/// عنوان الكأس أو الميدالية في الملف الشخصي
func trophyTitle(_ t: TrophyRec) -> String {
    switch t.t {
    case "cup": return "🏆🥇 بطل \(t.name): الكأس والميدالية الذهبية"
    case "silver": return "🥈 المركز الثاني في \(t.name): الميدالية الفضية"
    case "bronze": return "🥉 المركز الثالث في \(t.name): الميدالية البرونزية"
    default: return "🥇 المركز الثاني في \(t.name)"
    }
}
func trophyColor(_ k: String) -> Color {
    switch k {
    case "cup": return Palette.gold
    case "silver": return Color(red: 0.84, green: 0.85, blue: 0.86)
    case "bronze": return Color(red: 0.85, green: 0.63, blue: 0.40)
    default: return Palette.goldSoft
    }
}
