import SwiftUI

/// تحت اسمك في الشاشة الرئيسية: «المتصلون: ١٢» (يتحدث على طول)، والضغط يفتح قائمتهم
struct OnlineLine: View {
    let openTable: (String) -> Void
    /// (ما عاد يُستخدم: الضغط يفتح قائمة المتصلين)
    var openTables: () -> Void = {}
    @ObservedObject private var online = Online.shared
    @ObservedObject private var session = Session.shared
    @State private var open = false
    var body: some View {
        // عدد المتصلين مباشر من السيرفر (يتحدث خلال ثانية ونص)، والضغط يفتح قائمة أسمائهم كاملة
        Button { open = true } label: {
            Text(trSpoken(online.count.map { "🟢 المتصلون: \($0)" } ?? "🟢 المتصلون: …"))
                .font(.system(size: fs(14), weight: .bold)).foregroundColor(Palette.goldSoft)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText(online.count.map { "المتصلون الآن \($0)" } ?? "المتصلون، جارٍ التحميل"))
        .accessibilityHint(tr("يعرض أسماء المتصلين"))
        .sheet(isPresented: $open) { OnlineSheet(close: { open = false }, openTable: { id in open = false; openTable(id) }) }
    }
}

/// نفس OnlineLine بشكل حبّة بارزة (الرئيسية المجانية): نقطة خضراء والعدد، والضغط يفتح القائمة
struct OnlinePill: View {
    let openTable: (String) -> Void
    @ObservedObject private var online = Online.shared
    @State private var open = false
    var body: some View {
        Button { open = true } label: {
            HStack(spacing: 6) {
                Circle().fill(Color(red: 0.27, green: 0.878, blue: 0.416)).frame(width: 9, height: 9)
                    .shadow(color: Color(red: 0.27, green: 0.878, blue: 0.416), radius: 4)
                Text(trSpoken(online.count.map { "المتصلون \($0)" } ?? "المتصلون …"))
                    .font(.system(size: fsT(13), weight: .heavy)).foregroundColor(.white).lineLimit(1)
            }
            .padding(.horizontal, 12).padding(.vertical, 6)
            .raised3d(Raised.dark, Raised.darkEdge, radius: 18, depth: 4)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(online.count.map { "المتصلون الآن \($0)" } ?? "المتصلون، جارٍ التحميل"))
        .accessibilityHint(tr("يعرض أسماء المتصلين"))
        .accessibilityAddTraits(.isButton)
        .sheet(isPresented: $open) { OnlineSheet(close: { open = false }, openTable: { id in open = false; openTable(id) }) }
    }
}

/// «المتصلون» بشكل زر المتصدرين (الرئيسية الذهبية): نقطة خضراء والعدد، والضغط يفتح القائمة
struct OnlineButton: View {
    let openTable: (String) -> Void
    @ObservedObject private var online = Online.shared
    @State private var open = false
    var body: some View {
        Button { open = true } label: {
            HStack(spacing: 8) {
                Circle().fill(Color(red: 0.27, green: 0.878, blue: 0.416)).frame(width: 10, height: 10)
                Text(trSpoken(online.count.map { "المتصلون: \($0)" } ?? "المتصلون: …"))
                    .font(.system(size: fs(16), weight: .heavy)).foregroundColor(Palette.text).lineLimit(1)
            }
            .padding(.horizontal, 16).padding(.vertical, 9).background(UiTheme.card).clipShape(Capsule())
            .overlay(Capsule().stroke(Palette.gold.opacity(0.4), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(online.count.map { "المتصلون الآن \($0)" } ?? "المتصلون، جارٍ التحميل"))
        .accessibilityHint(tr("يعرض أسماء المتصلين"))
        .accessibilityAddTraits(.isButton)
        .sheet(isPresented: $open) { OnlineSheet(close: { open = false }, openTable: { id in open = false; openTable(id) }) }
    }
}

/// وين اللاعب: «بلوت، طاولة عامة» أو «في الرئيسية»
private func placeText(_ p: OnlinePlayer) -> String {
    guard p.tableId != nil else { return "في الرئيسية" }
    return [p.tableGame, p.tablePrivate ? "طاولة خاصة" : "طاولة عامة"].filter { !$0.isEmpty }.joined(separator: "، ")
}

/// كل المتصلين: صورة واسم ووين هو (اللعبة، وعامة أو خاصة)، وجنبه «إضافة صديق».
/// الضغط يفتح ملفه، والضغط المطوّل يدخلك طاولته (العامة على طول، والخاصة بطلب انضمام)
private struct OnlineSheet: View {
    let close: () -> Void
    let openTable: (String) -> Void
    @ObservedObject private var online = Online.shared
    @ObservedObject private var hub = Hub.shared
    @State private var player: OnlinePlayer?
    /// الملف الشخصي (القائمة نفسها نافذة، فيفتح منها هي)
    @State private var profile: PlayerTarget?
    @State private var sent: Set<String> = []
    @State private var joining = false

    private func say(_ t: String) { Announcer.announce(t) }

    /// الدخول لطاولته (نفس قائمة الأصدقاء): العامة على طول، والخاصة طلب انضمام وننتظر رد صاحبها
    private func enter(_ p: OnlinePlayer) {
        guard !joining, !p.me, let id = p.tableId else { return }
        joining = true
        Task { @MainActor in
            defer { joining = false }
            do {
                if p.tablePrivate {
                    try await askPrivateJoin(id) { player = nil; openTable($0) }
                } else {
                    try await Tables.join(id); player = nil; openTable(id)
                }
            } catch { if !Tables.roundWait(error) { say(Tables.error(error, p.tablePrivate ? "تعذّر إرسال طلب الانضمام" : "تعذّر الانضمام")) } }
        }
    }

    private func addFriend(_ p: OnlinePlayer) {
        Task { @MainActor in
            do {
                let became = try await Social.requestFriend(p.username)
                sent.insert(p.uid)
                say(became ? "أصبحت أنت و\(p.username) أصدقاء" : "أُرسل طلب الصداقة إلى \(p.username)")
            } catch { say(Social.error(error)) }
        }
    }

    private func acceptFriend(_ p: OnlinePlayer) {
        Task { @MainActor in
            do { try await Social.respondFriend(p.uid, accept: true); say("أصبحت أنت و\(p.username) أصدقاء") } catch { say(Social.error(error)) }
        }
    }

    private func isFriend(_ p: OnlinePlayer) -> Bool { hub.state.friends.contains { $0.uid == p.uid } }
    private func asked(_ p: OnlinePlayer) -> Bool { hub.state.requests.contains { $0.uid == p.uid } }

    var body: some View {
        Sheet(title: online.count.map { "المتصلون الآن (\($0))" } ?? "المتصلون الآن", onBack: { close() }) {
            if let list = online.list {
                if list.isEmpty { BodyText("ما فيه أحد متصل الحين") }
                ForEach(list) { p in row(p) }
            } else { BodyText("جارٍ التحميل…") }
        }
        // القائمة تنجاب مرة وحدة لما تفتحها، وبعدها يوصل من الخادم اللي دخل (ينضاف تحت) واللي طلع (يختفي) بس، فما تضيع مكانك
        .onAppear { online.watch(true); online.requestList() }
        .onDisappear { online.watch(false) }
        // السحب لتحت: تنجاب كاملة من جديد (مع طاولة كل واحد)
        .refreshable { await online.loadList(); say("تحدّثت القائمة") }
        .sheet(item: $player) { p in card(p) }
        .fullScreenCover(item: $profile) { t in PlayerProfileView(target: t) { profile = nil } }
    }

    @ViewBuilder private func row(_ p: OnlinePlayer) -> some View {
        let friend = isFriend(p), req = asked(p)
        let relation: String? = p.me ? "أنت" : friend ? "صديقك" : sent.contains(p.uid) ? "أُرسل طلب الصداقة" : nil
        ItemRow {
            Avatar(uid: p.uid, name: p.username, size: 38)
            VStack(alignment: .leading, spacing: 2) {
                Text(trSpoken(p.me ? "\(p.username) (أنت)" : p.username)).font(.system(size: fs(16), weight: .bold)).foregroundColor(Palette.text)
                Text(trSpoken(placeText(p))).font(.system(size: fs(13))).foregroundColor(Palette.textDim)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture { profile = PlayerTarget(uid: p.uid, username: p.username) }
            .onLongPressGesture { enter(p) }
            if p.me { EmptyView() }
            else if friend { Text(trSpoken("صديقك")).font(.system(size: fs(13))).foregroundColor(Palette.goldSoft) }
            else if sent.contains(p.uid) { Text(trSpoken("أُرسل")).font(.system(size: fs(13))).foregroundColor(Palette.textDim) }
            else if req { MButton("قبول", .primary, fill: false) { acceptFriend(p) } }
            else { MButton("إضافة صديق", fill: false) { addFriend(p) } }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText([p.username, placeText(p), relation].compactMap { $0 }.joined(separator: "، ")))
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { profile = PlayerTarget(uid: p.uid, username: p.username) }
        .accessibilityActions {
            if !p.me && !friend && !sent.contains(p.uid) {
                Button(req ? "قبول طلب الصداقة" : "إضافة صديق") { req ? acceptFriend(p) : addFriend(p) }
            }
            if !p.me && p.tableId != nil {
                Button(p.tablePrivate ? "طلب انضمام لطاولته" : "دخول طاولته") { enter(p) }
            }
            // بديل السحب لتحت لقارئ الشاشة
            Button("تحديث القائمة") { Task { await online.loadList(); say("تحدّثت القائمة") } }
        }
    }

    /// ملف اللاعب: صورته واسمه ووين هو، والدخول لطاولته، وإضافته صديق
    @ViewBuilder private func card(_ p: OnlinePlayer) -> some View {
        let friend = isFriend(p), req = asked(p)
        Sheet(title: p.username, onBack: { player = nil }) {
            HStack { Spacer(); Avatar(uid: p.uid, name: p.username, size: 110); Spacer() }
            BodyText(p.me ? "هذا أنت" : "\(friend ? "صديقك، " : "")متصل، \(placeText(p))")
            if !p.me && p.tableId != nil {
                MButton(p.tablePrivate ? "طلب انضمام" : "دخول طاولته", .primary, enabled: !joining) { enter(p) }
            }
            if !p.me && !friend && !sent.contains(p.uid) {
                MButton(req ? "قبول طلب الصداقة" : "إضافة صديق") { req ? acceptFriend(p) : addFriend(p) }
            }
        }
    }
}

/// طلب انضمام لطاولة خاصة: يوصل لمالكها، وننتظر رده (قبول = ندخل على طول).
/// نفس الطريقة من قائمة المتصلين وقائمة الطاولات
@MainActor
func askPrivateJoin(_ id: String, onStatus: (String) -> Void = { _ in }, open: (String) -> Void) async throws {
    // كل رسالة تنقرأ، وتنكتب كمان للمبصر (onStatus)
    func say(_ t: String) { onStatus(t); Announcer.announce(t) }
    var (st, mins) = try await Tables.requestJoin(id)
    if st == "pending" { say("أُرسل طلب الانضمام لمالك الطاولة، ننتظر موافقته") }
    var n = 0
    while st == "pending" && n < 155 {
        try? await Task.sleep(nanoseconds: 2_000_000_000)
        if let r = try? await Tables.joinRequestStatus(id) { (st, mins) = r }
        n += 1
    }
    switch st {
    case "accepted": try await Tables.join(id); open(id)
    case "rejected": say("رفض مالك الطاولة طلب الانضمام، تقدر تدخل بدعوة منه أو تحاول بعد \(minutesText(mins))")
    case "waiting": say("أرسلت نفس الطلب لهالطاولة قبل، ننتظر رد مالكها")
    default: say("انتهى طلب الانضمام بدون رد من مالك الطاولة")
    }
}
