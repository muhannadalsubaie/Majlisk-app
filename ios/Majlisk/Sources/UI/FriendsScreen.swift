import SwiftUI

/// الأصدقاء: القائمة مع حالة الاتصال، والطلبات الواردة، والمحظورون، وزر إضافة صديق في الأعلى
struct FriendsScreen: View {
    let hub: HubState
    let navigate: (Route) -> Void
    let openTable: (String) -> Void
    @ObservedObject private var hubLive = Hub.shared
    @State private var tab = 0
    @State private var friends: [Friend]?
    @State private var bans: [Friend]?
    @State private var sent: [Friend]?
    @State private var adding = false
    @State private var newName = ""
    @State private var toRemove: Friend?
    @State private var showBan: String?
    @State private var profileOf: Friend?
    @State private var joining = false
    @State private var refreshKey = 0
    /// نتيجة محاولة الدخول لطاولة الصديق: تنقرأ، وتنكتب بالأحمر فوق «دخول طاولته» في ملفه (للمبصر)
    @State private var joinMsg = ""

    /// نتيجة ضغطتك تُقرأ فقط، بلا سطر مكتوب فوق الشاشة
    private func say(_ t: String) { Announcer.announce(t) }
    private func sayJoin(_ t: String) { joinMsg = t; Announcer.announce(t) }
    private func refresh() { refreshKey += 1 }

    /// حالة الصديق: غير متصل، أو متصل في الرئيسية، أو متصل في طاولة (واسم اللعبة، ومقفلة إن كانت)
    private func status(_ f: Friend) -> String {
        if !f.online { return "غير متصل" }
        if f.tableId == nil { return "متصل، في الرئيسية" }
        if inTour(f) { return "متصل، \(f.tour == "watch" ? "يتفرج على بطولة" : "في بطولة") \(f.tableGame)" }
        return ["متصل، في طاولة", f.tableGame, f.tablePrivate ? "مقفلة" : ""].filter { !$0.isEmpty }.joined(separator: " ")
    }

    private func inTour(_ f: Friend) -> Bool { f.online && f.tableId != nil && !f.tour.isEmpty }
    /// الضغط يفتح ملفه، والضغط المطوّل يدخلك طاولته. في بطولة بالعكس: الضغط يدخلك متفرج، والمطوّل يفتح ملفه
    private func press(_ f: Friend, long: Bool = false) {
        if inTour(f) != long { joinFriend(f) } else { Players.shared.show(f.uid, f.username) }
    }

    /// الدخول لطاولة الصديق (ضغط مطوّل على اسمه، أو من ملفه)
    private func joinFriend(_ f: Friend) {
        joinMsg = ""
        if joining { return }
        // ما هو في طاولة: الضغط المطوّل لا يسوي شي (بلا تلميحات). طاولته خاصة: طلب انضمام
        guard f.online, let id = f.tableId else { return }
        if f.tablePrivate { requestJoin(f, id); return }
        joining = true
        Task { @MainActor in
            do { try await Tables.join(id); profileOf = nil; openTable(id) } catch { sayJoin(Tables.error(error, "تعذّر الانضمام")) }
            joining = false
        }
    }

    /// طاولته خاصة: يوصل له تنبيه «فلان يريد الانضمام»، وننتظر رده (موافق = ندخل على طول)
    private func requestJoin(_ f: Friend, _ id: String) {
        if joining { return }
        joining = true
        Task { @MainActor in
            defer { joining = false }
            do {
                var (st, mins) = try await Tables.requestJoin(id)
                if st == "pending" { sayJoin("أُرسل طلب الانضمام لمالك الطاولة، ننتظر موافقته") }
                // ننتظر رده طول مدة الطلب (5 دقائق): قبول = ندخل على طول
                var n = 0
                while st == "pending" && n < 155 {
                    try? await Task.sleep(nanoseconds: 2_000_000_000)
                    if let r = try? await Tables.joinRequestStatus(id) { (st, mins) = r }
                    n += 1
                }
                switch st {
                case "accepted": try await Tables.join(id); profileOf = nil; openTable(id)
                case "rejected": sayJoin("رفض مالك الطاولة طلب الانضمام، تقدر تدخل بدعوة منه أو تحاول بعد \(minutesText(mins))")
                case "waiting": sayJoin("أرسلت نفس الطلب لهالطاولة قبل، ننتظر رد مالكها")
                default: sayJoin("انتهى طلب الانضمام بدون رد من مالك الطاولة")
                }
            } catch {
                let t = Tables.error(error, "تعذّر إرسال طلب الانضمام")
                if Tables.roundWait(error) { joinMsg = t } else { sayJoin(t) }
            }
        }
    }

    var body: some View {
        Screen {
            TopBar(title: "الأصدقاء", onBack: { navigate(.menu) }, tabRoot: true) {
                SmallButton("إضافة صديق") { adding = true }
            }
            // التبويبات: سطر واحد (يصغر الخط لو ما كفّى)، والمختار ذهبي
            HStack(spacing: 6) {
                ForEach(Array([
                    "الأصدقاء\(friends.map { " (\($0.count))" } ?? "")",
                    "طلبات الصداقة\(hub.requests.isEmpty ? "" : " \(hub.requests.count)")",
                    "الطلبات المرسلة",
                    "المحظورون",
                ].enumerated()), id: \.offset) { i, label in
                    let on = tab == i
                    Button { tab = i } label: {
                        Text(trSpoken(label)).font(.system(size: fs(13), weight: .bold)).lineLimit(1).minimumScaleFactor(0.55)
                            .frame(maxWidth: .infinity, minHeight: 40).padding(.horizontal, 3)
                    }
                    .buttonStyle(RaisedStyle(base: on ? Palette.gold : Palette.green700, fg: on ? Palette.green900 : Palette.text, border: on ? nil : Palette.gold))
                    .accessibilityLabel(spokenText(label))
                    .accessibilityAddTraits(on ? [.isSelected, .isButton] : .isButton)
                }
            }
            switch tab {
            case 0:
                if friends == nil { BodyText("جارٍ التحميل…") }
                else if friends!.isEmpty { Note("لا يوجد أصدقاء بعد.") }
                ForEach((friends ?? []).sorted { $0.online && !$1.online }) { f in
                    ItemRow {
                        Avatar(uid: f.uid, name: f.username, size: 40)
                        Text(trSpoken("\(f.online ? "🟢" : "⚪") \(f.username)، \(status(f))")).foregroundColor(ProLooks.shared.nameColor(f.uid) ?? Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .contentShape(Rectangle())
                    .onTapGesture { press(f) }
                    .onLongPressGesture { press(f, long: true) }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(spokenText("\(f.username)، \(status(f))"))
                    .accessibilityAddTraits(.isButton)
                    .accessibilityHint(inTour(f) ? tr("الدخول متفرج") : "")
                    .accessibilityAction { press(f) }
                    .accessibilityAction(named: tr(inTour(f) ? "فتح ملفه" : "دخول طاولته")) { press(f, long: true) }
                }
            case 1:
                if hub.requests.isEmpty { Note("لا توجد طلبات صداقة.") }
                ForEach(hub.requests) { r in
                    ItemRow {
                        Text(trSpoken(r.username)).frame(maxWidth: .infinity, alignment: .leading)
                        SmallButton("قبول", label: "قبول طلب \(r.username)") {
                            Task { @MainActor in
                                do { try await Social.respondFriend(r.uid, accept: true); say("أصبحت أنت و\(r.username) أصدقاء"); refresh() } catch { say(Social.error(error)) }
                            }
                        }
                        SmallButton("رفض", label: "رفض طلب \(r.username)") {
                            Task { @MainActor in
                                do { try await Social.respondFriend(r.uid, accept: false); say("رُفض طلب \(r.username)") } catch { say(Social.error(error)) }
                            }
                        }
                    }
                }
            case 2:
                if sent == nil { BodyText("جارٍ التحميل…") }
                else if sent!.isEmpty { Note("ما فيه طلبات مرسلة تنتظر الرد.") }
                ForEach(sent ?? []) { r in
                    ItemRow {
                        Avatar(uid: r.uid, name: r.username, size: 40)
                        Text(trSpoken(r.username)).frame(maxWidth: .infinity, alignment: .leading)
                        SmallButton("إلغاء الطلب", label: "إلغاء طلب الصداقة المرسل إلى \(r.username)") {
                            Task { @MainActor in
                                do { try await Social.cancelRequest(r.uid); sent?.removeAll { $0.uid == r.uid }; say("أُلغي طلب الصداقة المرسل إلى \(r.username)") }
                                catch { say(Social.error(error)) }
                            }
                        }
                    }
                }
            default:
                if bans == nil { BodyText("جارٍ التحميل…") }
                else if bans!.isEmpty { Note("لا يوجد محظورون.") }
                ForEach(bans ?? []) { b in
                    ItemRow {
                        Text(trSpoken(b.username)).frame(maxWidth: .infinity, alignment: .leading)
                        SmallButton("رفع الحظر", label: "رفع الحظر عن \(b.username)") {
                            Task { @MainActor in
                                do { try await Social.unban(b.uid); bans?.removeAll { $0.uid == b.uid }; Announcer.announce("رُفع الحظر عن \(b.username)") }
                                catch { Announcer.announce(Social.error(error)) }
                            }
                        }
                    }
                }
            }
        }
        // تحديث القائمة فوراً لما يتصل صديق أو يخرج (إشعار من المركز)، وعند أي تغيير، وكل 10 ثوانٍ احتياطاً
        .task(id: "\(hub.friends.count)-\(refreshKey)-\(hubLive.presence)") {
            while !Task.isCancelled {
                if let s = try? await Social.listFriends() { friends = s.friends; Hub.shared.noteFriends(s.friends) } else if friends == nil { friends = [] }
                try? await Task.sleep(nanoseconds: 10_000_000_000)
            }
        }
        .task(id: "\(tab)-\(refreshKey)") {
            if tab == 2 { sent = (try? await Social.listSent()) ?? sent ?? [] }
            if tab == 3 { bans = (try? await Social.listBans()) ?? [] }
        }
        .sheet(isPresented: $adding) {
            Sheet(title: "إضافة صديق", onBack: { adding = false }) {
                Field(label: "اسم المستخدم", text: $newName)
                MButton("إرسال طلب صداقة", .primary, enabled: !newName.trimmingCharacters(in: .whitespaces).isEmpty) {
                    let name = newName.trimmingCharacters(in: .whitespaces)
                    Task { @MainActor in
                        do {
                            let became = try await Social.requestFriend(name)
                            say(became ? "أصبحت أنت و\(name) أصدقاء" : "أُرسل طلب الصداقة إلى \(name)")
                            adding = false; newName = ""; refresh()
                        } catch { say(Social.error(error)) }
                    }
                }
            }
        }
        .onChange(of: profileOf?.id) { _ in joinMsg = "" }
        .sheet(item: $profileOf) { f in
            Sheet(title: f.username, onBack: { profileOf = nil }) {
                BodyText(status(f))
                // سبب ما قدر يدخل (خصوصية اللاعب، مقفلة، ممنوع…) بالأحمر فوق الزر
                if !joinMsg.isEmpty && f.online && f.tableId != nil {
                    Text(trSpoken(joinMsg)).font(.system(size: fs(15), weight: .bold)).foregroundColor(Color(red: 1, green: 0.42, blue: 0.42))
                        .frame(maxWidth: .infinity, alignment: .leading).accessibilityHidden(true)
                }
                if f.online && f.tableId != nil {
                    MButton(f.tablePrivate ? "طلب انضمام" : "دخول طاولته", .primary, enabled: !joining) { joinFriend(f) }
                }
                MButton("حذف من الأصدقاء", .danger) {
                    profileOf = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { toRemove = f }
                }
                // المطوّر: حظر الحساب والجهاز (دردشة، صوت، قيد) مؤقت أو دائم
                if Session.shared.profile?.dev == true || Session.shared.profile?.unlimited == true {
                    if showBan == f.uid { BanBox(name: f.username, key: "uid", value: f.uid) }
                    else { MButton("⛔ حظر المطوّر", .danger) { showBan = f.uid } }
                }
            }
        }
        .confirm("حذف صديق", isPresented: Binding(get: { toRemove != nil }, set: { if !$0 { toRemove = nil } }),
                 message: "هل تريد حذف \(toRemove?.username ?? "") من أصدقائك؟", confirm: "حذف", destructive: true) {
            if let f = toRemove { Task { @MainActor in try? await Social.removeFriend(f.uid); refresh() } }
        }
    }
}

/// «دقيقة» / «دقيقتين» / «3 دقائق» / «11 دقيقة»
func minutesText(_ m: Int) -> String {
    if m <= 1 { return "دقيقة" }
    if m == 2 { return "دقيقتين" }
    return m <= 10 ? "\(m) دقائق" : "\(m) دقيقة"
}
