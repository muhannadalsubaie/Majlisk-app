import SwiftUI

private enum Page: Equatable {
    case main, players, invite, friends, settings, stop, changeGame, password, viewers, rename
    case replace(Int), member(String), confirm(ban: Bool, uid: String), report(String), devBan(String)
}

/// صفحة تنفتح عليها القائمة مباشرة (من إجراءات قارئ الشاشة على زر القائمة، أو الضغط على اسم لاعب)
enum TableMenuStart: Identifiable, Hashable { case main, players, invite, friends, member(String), settings, changeGame, stop, viewers, password; var id: Self { self } }

/// الضغط على اسم لاعب في الطاولة: تنفتح خياراته (صداقة، إبلاغ، وللمالك الطرد والكتم)
final class PlayerMenu: ObservableObject {
    static let shared = PlayerMenu()
    @Published var open: String?
}

/// أسباب البلاغ (نفس ترتيب الخادم shared/report.ts). القيد الخاطئ للبلوت بس
private let REPORT_REASONS: [(String, String)] = [("insult", "قذف أو شتم"), ("falseQaid", "قيد خاطئ متعمد"), ("other", "أخرى")]

/// قائمة الطاولة: اللاعبون، دعوة صديق، مشاهدة إعلان، المحادثة الصوتية، الإعدادات، مغادرة
struct TableMenu: View {
    let v: TableView
    let uid: String
    @ObservedObject var conn: TableConnection
    let onLeave: () -> Void
    let onClose: () -> Void
    var start: TableMenuStart = .main
    /// إعداد المؤقت (المالك المشترك والمباراة شغالة)
    var onTimer: (() -> Void)? = nil
    @ObservedObject private var voice = Voice.shared
    @ObservedObject private var hub = Hub.shared
    @ObservedObject private var mutes = Mutes.shared
    @State private var page: Page = .main
    @State private var newPass = ""
    @State private var newTitle = ""
    @State private var sureDelete = false
    @State private var picked: Set<String> = []
    @State private var friendState: [String: String] = [:]
    @State private var reportReason: String?
    @State private var reportNote = ""

    private var view: TableView { conn.view ?? v }
    private var isOwner: Bool { view.ownerUid == uid }
    /// المطوّر: يقدر يحظر أي لاعب من قائمته (دردشة، صوت، قيد)
    private var isDev: Bool { Session.shared.profile?.dev == true || Session.shared.profile?.unlimited == true }

    /// بجانب اسم كل لاعب (غير الروبوت): في المحادثة الصوتية أو خارجها
    private func voiceTag(_ u: String) -> String {
        u.isEmpty ? "" : view.voice.contains(where: { $0.uid == u }) ? "، في المحادثة الصوتية" : "، خارج المحادثة الصوتية"
    }

    private func seatLabel(_ i: Int) -> String {
        guard let s = view.seat(i) else { return "مقعد فارغ" }
        // قائمة اللاعبين: الاسم (ومعه حالة المحادثة الصوتية)؛ الروبوت يتوضح، واللي انقطع اتصاله
        return s.username + (s.isBot ? "، روبوت" : "") + (s.away ? "، انقطع اتصاله" : "")
    }
    private func nameOf(_ u: String) -> String? {
        if let i = view.seatUids.firstIndex(of: u), let s = view.seat(i) { return s.username }
        return view.spectators.first { $0.uid == u }?.username
    }
    /// قارئ الشاشة على اسم اللاعب في قائمة اللاعبين: كل خياراته بالإجراءات (حسب صلاحيتك) بدون ما تفتح صفحته
    @ViewBuilder private func memberActions(_ u: String) -> some View {
        if let name = nameOf(u) {
            let seat = view.seatUids.firstIndex(of: u) ?? -1
            let blocked = view.voiceBlocked.contains(u)
            Button(tr("الملف الشخصي")) { onClose(); DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { Players.shared.show(u, name) } }
            if canMute(u) { Button(tr(muteLabel(u))) { toggleMute(u) } }
            Button(tr("إضافة صديق")) {
                Task { @MainActor in
                    do { let became = try await Social.requestFriend(name); Announcer.announce(became ? "أصبح \(name) صديقك" : "أُرسل طلب صداقة إلى \(name)") }
                    catch { Announcer.announce(Social.error(error)) }
                }
            }
            if isOwner {
                Button(tr("تعيينه مالكاً للطاولة")) { conn.send("setOwner", ["uid": u]); onClose() }
                Button(tr(blocked ? "إلغاء الكتم في المحادثة الصوتية" : "كتم في المحادثة الصوتية")) { conn.send("voiceBlock", ["uid": u, "blocked": !blocked]) }
                Button(tr("طرد من الطاولة")) { page = .confirm(ban: false, uid: u) }
                Button(tr("حظر من الطاولة")) { page = .confirm(ban: true, uid: u) }
                if seat >= 0 && view.seat(seat)?.away == true { Button(tr("روبوت مكانه الآن")) { conn.send("botNow", ["seat": seat]) } }
                if seat >= 0 { Button(tr("استبداله بمشاهد")) { page = .replace(seat) } }
            }
            Button(tr("إبلاغ عن اللاعب")) { reportReason = nil; reportNote = ""; page = .report(u) }
        }
    }

    /// أي حاضر حقيقي غيرك: تضغطه فتظهر خياراته
    private func canManage(_ u: String?) -> Bool { guard let u, !u.isEmpty else { return false }; return u != uid && !u.hasPrefix("bot-") }
    /// الكتم الشخصي (صوته وكتابته عندك بس، في كل الطاولات). البطولات: المتفرجين يكتمون بعض بس، واللاعبين ما يكتمون أحد
    private func canMute(_ u: String) -> Bool {
        guard canManage(u) else { return false }
        guard let t = view.tour else { return true }
        return !t.player && !t.seats.contains(u)
    }
    private func muteLabel(_ u: String) -> String { mutes.list[u] != nil ? "🔈 إلغاء كتمه عندي" : "🔇 كتمه عندي (صوته وكتابته)" }
    private func toggleMute(_ u: String) {
        let on = mutes.list[u] == nil
        let n = nameOf(u) ?? mutes.list[u] ?? ""
        Mutes.shared.set(u, name: n, on: on)
        if on { conn.dropChat(from: u) }
        Announcer.announce(on ? "كتمت \(n) عندك، ما تسمعه ولا تشوف كتابته" : "رجّعت \(n)، تسمعه وتشوف كتابته")
    }
    private func myMuteTag(_ u: String) -> String { !u.isEmpty && mutes.list[u] != nil ? "، مكتوم عندك" : "" }

    /// مستوى الصفحة: القائمة، ثم صفحاتها (اللاعبون…)، ثم لاعب، ثم إجراء عليه
    private func level(_ p: Page) -> Int {
        switch p {
        case .main: return 0
        case .players, .invite, .friends, .settings, .stop, .changeGame, .password, .viewers, .rename: return 1
        case .member, .replace: return 2
        case .confirm, .report, .devBan: return 3
        }
    }
    private var startPage: Page {
        switch start {
        case .main: return .main
        case .players: return .players
        case .invite: return .invite
        case .friends: return .friends
        case .member(let u): return .member(u)
        case .settings: return .settings
        case .changeGame: return .changeGame
        case .stop: return .stop
        case .viewers: return .viewers
        case .password: return .password
        }
    }
    /// الرجوع ما يطلع فوق الصفحة اللي انفتحت عليها القائمة: لو فتحتها من اسم لاعب، الرجوع (أو بعد إجراء) يقفلها
    /// ويرجعك للطاولة على طول، بدل ما يمر على قائمة اللاعبين ثم القائمة
    private func go(_ p: Page) {
        if level(p) < level(startPage) { onClose() } else { page = p }
    }

    var body: some View {
        pages.onAppear {
            switch start {
            case .main: break
            case .players: page = .players
            case .invite: page = .invite
            case .friends: page = .friends
            case .member(let u): page = .member(u)
            case .settings: page = .settings
            case .changeGame: page = .changeGame
            case .stop: page = .stop
            case .viewers: page = .viewers
            case .password: page = .password
            }
        }
    }

    @ViewBuilder private var pages: some View {
        switch page {
        case .main:
            Sheet(title: "القائمة", onBack: onClose) {
                // طاولة بدون نت: اللي يحتاج نت باهت ومكتوب تحته «يحتاج إنترنت»
                if conn.local { Note("طاولة بدون نت: مع الروبوتات، ومجانية.") }
                else if view.quick != nil { Note("⚡ اللعب السريع: طاولة عامة بدون مالك ولا دعوات") }
                else if isOwner {
                    SwitchRow(label: "طاولة خاصة", isOn: view.isPrivate, onChange: { conn.send("setPrivate", ["isPrivate": $0]) })
                } else { Note(view.isPrivate ? "طاولة خاصة: الدخول بالدعوة فقط" : "طاولة عامة") }
                MButton("اللاعبون") { go(.players) }
                // كيفية اللعب: شرح اللعبة كامل داخل التطبيق (المحتوى من الموقع فيتحدث بدون تحديث التطبيق)
                if let url = howToURL(v.kind) { MButton("كيفية اللعب") { HowTo.shared.open = url } }
                if let onTimer { MButton("⏱ المؤقت") { onTimer() } }
                if isOwner { MButton("دعوة صديق") { go(.invite) }.needsNet(conn.local, "دعوة صديق") }
                if isOwner && !conn.local { MButton(view.tableName.isEmpty ? "اسم الطاولة" : "اسم الطاولة: \(view.tableName)") { newTitle = view.tableName; go(.rename) } }
                MButton("الأصدقاء") { go(.friends) }.needsNet(conn.local, "الأصدقاء")
                MButton("مشاهدة إعلان (+2 🪙)") { onClose(); DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { Ads.watch() } }.needsNet(conn.local, "مشاهدة إعلان")
                MButton(voice.joined ? "مغادرة المحادثة الصوتية" : "الانضمام للمحادثة الصوتية", enabled: !voice.busy) {
                    if voice.joined { Voice.shared.leave() } else { Voice.shared.join(view.id, uid: uid) }
                    onClose()
                }.needsNet(conn.local, "المحادثة الصوتية")
                MButton("الإعدادات") { go(.settings) }
                // الطاولة الثابتة: المالك يغيّر كلمة المرور
                // (لصاحبها الأصلي بس، مو اللي ورث الملكية وهو غايب)
                if view.pinnedOwner {
                    // الطاولة الثابتة مخفية عن القائمة: تختار من أصدقائك مين يشوفها
                    MButton("👁 من يمكنه رؤية الطاولة") { picked = Set(view.pinnedViewers); go(.viewers) }
                    MButton("🔒 تغيير كلمة المرور") { go(.password) }
                    // إلغاء الرقم السري: ترجع طاولة عامة عادية، ولو غادرها الكل تنحذف تلقائي
                    MButton("إلغاء الرقم السري") { conn.send("removePassword"); onClose() }
                    // حذف الطاولة: ضغطتين (الثانية تأكيد)
                    MButton(sureDelete ? "تأكيد حذف الطاولة" : "حذف الطاولة", .danger) { if sureDelete { conn.send("deleteTable"); onClose() } else { sureDelete = true } }
                }
                if isOwner { MButton("تغيير اللعبة") { go(.changeGame) } }
                if isOwner && (view.hasGame || view.seats.contains { $0 != nil }) { MButton("إيقاف اللعبة", .danger) { go(.stop) } }
                MButton("مغادرة الطاولة", .danger, action: onLeave)
            }
        case .password:
            // الطاولة الثابتة: المالك يغيّر كلمة المرور (٦ أرقام)
            Sheet(title: "كلمة مرور الطاولة", onBack: { go(.main) }) {
                Field(label: "كلمة المرور الجديدة (٦ أرقام)", text: $newPass, digits: 6)
                Note("اللي داخل الطاولة الحين يبقى، والجديد يدخل بكلمة المرور الجديدة.")
                MButton("حفظ", .primary, enabled: newPass.count == 6) { conn.send("setPassword", ["password": newPass]); newPass = ""; go(.main) }
            }
        case .rename:
            // اسم الطاولة: المالك يغيّره حتى والمباراة شغالة
            Sheet(title: "اسم الطاولة", onBack: { go(.main) }) {
                Field(label: "اسم الطاولة", text: $newTitle)
                    .onChange(of: newTitle) { t in if t.count > 24 { newTitle = String(t.prefix(24)) } }
                Note("يظهر في قائمة الطاولات وفوق الطاولة. تسمية الطاولة للمشتركين في الباقة الاحترافية.")
                let clean = newTitle.trimmingCharacters(in: .whitespaces)
                MButton("حفظ", .primary, enabled: clean.count >= 2 && clean != view.tableName) { conn.send("setTitle", ["title": clean]); go(.main) }
                if !view.tableName.isEmpty { MButton("شيل الاسم") { conn.send("setTitle", ["title": ""]); go(.main) } }
            }
        case .viewers:
            Sheet(title: "من يمكنه رؤية الطاولة", onBack: { go(.main) }) {
                Note("الطاولة مخفية عن قائمة الطاولات. تطلع بس لك وللأصدقاء اللي تختارهم هنا، ويدخلونها بالرقم السري.")
                if hub.state.friends.isEmpty { Note("ما عندك أصدقاء حالياً.") }
                ForEach(hub.state.friends) { f in
                    SwitchRow(label: f.username, isOn: picked.contains(f.uid), onChange: { on in if on { picked.insert(f.uid) } else { picked.remove(f.uid) } })
                }
                MButton("حفظ", .primary) { conn.send("setViewers", ["uids": Array(picked)]); go(.main) }
            }
        case .stop:
            Sheet(title: "إيقاف اللعبة", onBack: { go(.main) }) {
                BodyText("إيقاف نهائي: تُلغى المباراة وترجع النتيجة صفر صفر، ويصبح الجميع مشاهدين والمقاعد فارغة. بعدها تختار أنت من يلعب من صفحة اللاعبين.")
                MButton("إيقاف اللعبة", .danger) { conn.send("stop"); onClose() }
            }
        case .changeGame:
            // المالك يغيّر لعبة الطاولة: تنتهي اللعبة الحالية، ويبقى الكل في أماكنهم للعبة الجديدة
            Sheet(title: "تغيير اللعبة", onBack: { go(.main) }) {
                if !conn.local && !Look.pro { Note("تغيير اللعبة بعملتين 🪙") }
                // اسم اللعبة بس
                // والألعاب الجديدة (شطرنج، لونو، 99، فاركل، سكوبا) لما يعرضها الخادم: النسخة الجديدة بس
                ForEach((["baloot", "domino", "jackaroo", "ludo"] + BETA_GAMES + STAGING_CARD_GAMES.filter { conn.local || Features.shared.shownGames.contains($0) }).filter { $0 != view.kind }, id: \.self) { k in
                    // بلون الواجهة اللي اختاره (ليلي، بنفسجي…) مثل أزرار القائمة
                    MButton(k == "n99" ? "99" : gameTitle(k, "classic")) { conn.send("changeGame", ["kind": k]); onClose() }
                }
            }
        case .invite:
            InviteFriendsSheet(tableId: view.id, seat: nil, title: "دعوة صديق") { go(.main) }
        case .friends:
            // قائمة الأصدقاء كاملة (الأصدقاء، الطلبات، المحظورون) من داخل الطاولة
            // دخول طاولة صديق من هنا: تطلع من طاولتك وتنتقل لطاولته على طول
            FriendsScreen(hub: hub.state, navigate: { _ in go(.main) }, openTable: { id in
                if id == view.id { onClose(); return }
                conn.send("leave")
                onClose()
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { Push.shared.switchTable = id }
            })
        case .settings:
            SettingsScreen(embedded: true) { go(.main) }
        case .players:
            Sheet(title: "اللاعبون", onBack: { go(.main) }) {
                ForEach(0..<max(v.seats.count, 4), id: \.self) { i in
                    let u = view.seatUid(i)
                    let muted = !u.isEmpty && view.voiceBlocked.contains(u) ? "، مكتوم" : ""
                    // انقطع اتصاله: ما نكتب حالة المحادثة
                    let vt = view.seat(i).map { $0.isBot || $0.away ? "" : voiceTag(u) } ?? ""
                    ItemRow {
                        if canManage(u) { MButton(seatLabel(i) + vt + muted + myMuteTag(u)) { go(.member(u)) }.accessibilityActions { memberActions(u) } }
                        else { Text(trSpoken(seatLabel(i) + vt)).frame(maxWidth: .infinity, alignment: .leading) }
                        let s = view.seat(i)
                        // المالك يستبدل المقعد الفاضي أو الروبوت، أو نفسه (حتى أثناء اللعب: يصير مشاهد ويبقى المالك)
                        if isOwner && !canManage(u) && (s == nil || s!.isBot || i == view.mySeat) {
                            SmallButton("استبدال", label: i == view.mySeat ? "استبدال نفسك بمشاهد" : "استبدال \(s?.username ?? "المقعد الفارغ")") { go(.replace(i)) }
                        }
                    }
                }
                SectionTitle("المشاهدون")
                if view.spectators.isEmpty { Note("لا يوجد مشاهدون") }
                ForEach(view.spectators, id: \.uid) { s in
                    if canManage(s.uid) { MButton("\(s.username)\(voiceTag(s.uid))\(view.voiceBlocked.contains(s.uid) ? "، مكتوم" : "")\(myMuteTag(s.uid))") { go(.member(s.uid)) }.accessibilityActions { memberActions(s.uid) } }
                    else { BodyText("\(s.username)\(voiceTag(s.uid))") }
                }
            }
        case .member(let u):
            let name = nameOf(u)
            let seat = view.seatUids.firstIndex(of: u) ?? -1
            let blocked = view.voiceBlocked.contains(u)
            Sheet(title: name ?? "لم يعد على الطاولة", onBack: { go(.players) }) {
                if let name {
                    // الملف الشخصي: نقفل القائمة أول (ما تنفتح نافذة فوق نافذة)
                    MButton("👤 الملف الشخصي") { onClose(); DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { Players.shared.show(u, name) } }
                    switch friendState[u] ?? "" {
                    case "friend": Note("صديقك")
                    case "sent": Note("أُرسل طلب الصداقة")
                    case "none":
                        MButton("إضافة صديق", .primary) {
                            Task { @MainActor in
                                do {
                                    let became = try await Social.requestFriend(name)
                                    friendState[u] = "sent"
                                    Announcer.announce(became ? "أصبح \(name) صديقك" : "أُرسل طلب صداقة إلى \(name)")
                                } catch { Announcer.announce(Social.error(error)) }
                            }
                        }
                    default: EmptyView()
                    }
                    if canMute(u) { MButton(muteLabel(u)) { toggleMute(u) } }
                    if isOwner {
                        MButton("تعيينه مالكاً للطاولة") { conn.send("setOwner", ["uid": u]); onClose() }
                        MButton(blocked ? "إلغاء الكتم في المحادثة الصوتية" : "كتم في المحادثة الصوتية") {
                            conn.send("voiceBlock", ["uid": u, "blocked": !blocked]); go(.players)
                        }
                        MButton("طرد من الطاولة", .danger) { go(.confirm(ban: false, uid: u)) }
                        MButton("حظر من الطاولة", .danger) { go(.confirm(ban: true, uid: u)) }
                        if seat >= 0 && view.seat(seat)?.away == true {
                            MButton("روبوت مكانه الآن") { conn.send("botNow", ["seat": seat]); go(.players) }
                        }
                        if seat >= 0 { MButton("استبداله بمشاهد") { go(.replace(seat)) } }
                    }
                    // البلاغ: يوصل للدعم مع سجل الطاولة القريب
                    MButton("🚩 إبلاغ عن اللاعب", label: "إبلاغ عن \(name)") { reportReason = nil; reportNote = ""; go(.report(u)) }
                    // المطوّر: حظر الحساب والجهاز (دردشة، صوت، قيد) مؤقت أو دائم
                    if isDev { MButton("⛔ حظر المطوّر", .danger) { go(.devBan(u)) } }
                }
            }
            .task(id: u) {
                if friendState[u] == nil {
                    let isFriend = (try? await Social.listFriends().friends.contains { $0.uid == u }) ?? false
                    friendState[u] = isFriend ? "friend" : "none"
                }
            }
        case .confirm(let ban, let u):
            let name = nameOf(u) ?? "هذا الشخص"
            Sheet(title: ban ? "حظر \(name)؟" : "طرد \(name)؟", onBack: { go(.member(u)) }) {
                BodyText((ban ? "سيخرج من الطاولة، ولن يستطيع دخول هذه الطاولة ولا أي طاولة تملكها."
                    : "سيخرج من الطاولة. يستطيع دخول أي طاولة أخرى فوراً، والعودة لهذه الطاولة بعد ساعة، أو قبلها لو أرسلت له دعوة.")
                    + (view.playing && view.seatUids.contains(u) ? " يحل روبوت مكانه في اللعب." : ""))
                MButton(ban ? "حظر" : "طرد", .danger) { conn.send(ban ? "ban" : "kick", ["uid": u]); go(.players) }
            }
        case .devBan(let u):
            let name = nameOf(u) ?? "اللاعب"
            Sheet(title: "حظر \(name)", onBack: { go(.member(u)) }) {
                BanBox(name: name, key: "uid", value: u)
            }
        case .report(let u):
            let name = nameOf(u) ?? "اللاعب"
            Sheet(title: "إبلاغ عن \(name)", onBack: { go(.member(u)) }) {
                BodyText("اختر السبب. الخادم يتحقق من البلاغ من آخر ربع ساعة في الطاولة، ولو تحقق يوصل للدعم على طول. «أخرى» اكتب فيها وش صار.")
                ForEach(REPORT_REASONS.filter { $0.0 != "falseQaid" || view.kind == "baloot" }, id: \.0) { r in
                    if reportReason == r.0 { MButton("✓ \(r.1)", .primary, label: "\(r.1)، محدد") {} }
                    else { MButton(r.1) { reportReason = r.0 } }
                }
                Field(label: reportReason == "other" ? "وش صار؟" : "ملاحظة (اختياري)", text: $reportNote)
                MButton("إرسال البلاغ", .primary, enabled: reportReason != nil && (reportReason != "other" || reportNote.trimmingCharacters(in: .whitespaces).count >= 3)) {
                    conn.send("report", ["uid": u, "reason": reportReason ?? "other", "note": String(reportNote.trimmingCharacters(in: .whitespaces).prefix(300))])
                    onClose()
                }
            }
        case .replace(let seat):
            Sheet(title: "من يجلس مكان \(view.seat(seat)?.username ?? "المقعد الفارغ")؟", onBack: { go(.players) }) {
                ForEach(view.spectators, id: \.uid) { s in
                    MButton(s.username, .primary) { conn.send("replace", ["seat": seat, "uid": s.uid]); go(.players) }
                }
                // روبوت مكانه (حتى أثناء اللعب: ياخذ أوراق المقعد)
                if view.seat(seat)?.isBot != true {
                    MButton(priced("روبوت", 1), .primary, label: pricedSpoken("روبوت")) { conn.send("replace", ["seat": seat, "uid": "bot"]); go(.players) }
                }
                if view.spectators.isEmpty { Note("ما فيه مشاهدين. تقدر تحط روبوت، أو تدعو صديق وبعد ما يدخل يطلع هنا.") }
            }
        }
    }
}

/// رابط صفحة «كيفية اللعب» للعبة (الشطرنج على الخادم التجريبي بس)
func howToURL(_ kind: String?) -> URL? {
    guard let kind, ["baloot", "tarneeb", "trix", "konkan", "shayeb", "domino", "ludo", "jackaroo", "chess", "lono", "n99", "farkle", "scopa", "pool"].contains(kind) else { return nil }
    let site = Server.staging && ["chess", "lono", "n99", "farkle", "scopa", "pool"].contains(kind) ? Server.stagingAPI.replacingOccurrences(of: "/api", with: "") : Api.site
    return URL(string: "\(site)/howto/\(kind).html")
}
