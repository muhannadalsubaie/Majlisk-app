import UIKit
import Foundation
import Combine
import Network
import FirebaseFirestore
import FirebaseAuth
import FirebaseMessaging

/// tableId: الطاولة اللي فيها الصديق المتصل الآن (إن وُجدت)
struct Friend: Identifiable, Equatable { let uid: String; let username: String; var online = false; var tableId: String? = nil; var tablePrivate = false; var tableGame = ""
    /// في بطولة: in يلعب فيها، watch يتفرج عليها، فاضي = طاولة عادية
    var tour = ""; var id: String { uid } }
struct TableInvite: Equatable {
    let tableId: String; let code: String; let fromUid: String; let fromName: String; var game = ""
    /// دعوة تفرج
    var watch = false
    /// متى تنتهي الدعوة (بساعة الجوال)
    var until = Date.distantFuture
}
struct HubState: Equatable { var friends: [Friend] = []; var requests: [Friend] = []; var invites: [TableInvite] = [] }

private func friends(_ o: JSON, _ key: String) -> [Friend] { o.objs(key).map { Friend(uid: $0.str("uid"), username: $0.str("username"), online: $0.bool("online"),
                                                                                   tableId: $0.str("tableId").isEmpty ? nil : $0.str("tableId"), tablePrivate: $0.bool("tablePrivate"),
                                                                                   tableGame: $0.str("tableKind").isEmpty ? "" : (GAME_NAMES[$0.str("tableKind")] ?? "بلوت"), tour: $0.str("tableTour")) } }
/// مدة دعوة الطاولة (نفس الخادم)
private let INVITE_TIME: TimeInterval = 10 * 60
/// متى تنتهي: من وقت إرسالها. الخادم ما يرسل إلا الدعوة السارية، فلو طلع عمرها غلط (ساعة الجوال مقدمة أو مأخرة)
/// نحسب المدة من وقت وصولها
private func inviteUntil(_ at: Double) -> Date {
    let sent = Date(timeIntervalSince1970: at / 1000), age = Date().timeIntervalSince(sent)
    return (age >= 0 && age < INVITE_TIME ? sent : Date()).addingTimeInterval(INVITE_TIME)
}
private func invites(_ o: JSON) -> [TableInvite] {
    o.objs("invites").map { TableInvite(tableId: $0.str("tableId"), code: $0.str("code"), fromUid: $0.str("fromUid"), fromName: $0.str("fromName"), game: $0.str("game"), watch: $0.bool("watch"), until: inviteUntil(($0["at"] as? NSNumber)?.doubleValue ?? 0)) }
}

enum Social {
    static func listFriends() async throws -> HubState {
        let r = try await Api.post("/friends/list")
        return HubState(friends: friends(r, "friends"), requests: friends(r, "requests"), invites: invites(r))
    }
    /// true = أصبحتما صديقين مباشرة (كان قد أرسل لك طلباً)
    static func requestFriend(_ username: String) async throws -> Bool { try await Api.post("/friends/request", ["username": username]).bool("friends") }
    static func respondFriend(_ uid: String, accept: Bool) async throws { try await Api.post("/friends/respond", ["uid": uid, "accept": accept]) }
    static func removeFriend(_ uid: String) async throws { try await Api.post("/friends/remove", ["uid": uid]) }
    static func listBans() async throws -> [Friend] { friends(try await Api.post("/bans/list"), "bans") }
    /** طلبات الصداقة اللي أرسلتها وما انردت */
    static func listSent() async throws -> [Friend] { friends(try await Api.post("/friends/sent"), "sent") }
    static func cancelRequest(_ uid: String) async throws { try await Api.post("/friends/cancel", ["uid": uid]) }
    static func unban(_ uid: String) async throws { try await Api.post("/bans/remove", ["uid": uid]) }
    static func inviteFriend(tableId: String, uid: String, seat: Int?) async throws {
        var body: JSON = ["uid": uid]
        if let seat { body["seat"] = seat }
        try await Api.post("/tables/\(tableId)/inviteFriend", body)
    }
    static func respondInvite(_ tableId: String, accept: Bool) async throws { try await Api.post("/invites/respond", ["tableId": tableId, "accept": accept]) }

    private static let errors = [
        "user-not-found": "لا يوجد لاعب بهذا الاسم",
        "self": "هذا اسمك أنت",
        "already-friends": "أنتما صديقان بالفعل",
        "not-friends": "هذا اللاعب ليس في قائمة أصدقائك",
        "offline": "صديقك غير متصل وما فعّل إشعارات التطبيق",
        "no-invite": "انتهت صلاحية الدعوة",
        "invite-wait": "أرسلت له دعوة قبل شوي. تقدر ترسل له دعوة ثانية بعد ١٠ دقائق من الأولى",
        "invites-off": "هذا الحساب ما يستقبل دعوات",
        "requests-off": "هذا الحساب ما يستقبل طلبات صداقة",
        "not-enough-coins": "رصيدك من العملات لا يكفي",
        "not-owner": "الدعوة لمالك الطاولة فقط",
        "table-full": "الطاولة ممتلئة",
        "not-found": "الطاولة لم تعد موجودة",
        "no-username": "اختر اسم مستخدم أولاً",
        "request-blocked": "ما تقدر ترسل له طلب صداقة الحين، جرّب بكرة",
        "busy": "لحظة، جرّب مرة ثانية",
    ]
    static func error(_ e: Error) -> String { errors[(e as? ApiError)?.code ?? ""] ?? "حدث خطأ، حاول مرة أخرى" }
}

/// اتصال دائم بمركز اللاعب: يجعلك "متصلاً" لأصدقائك، ويستقبل طلبات الصداقة والدعوات فوراً
final class Hub: ObservableObject {
    static let shared = Hub()
    @Published private(set) var state = HubState()
    /// يزيد كلما اتصل صديق أو خرج: قائمة الأصدقاء تتحدث فوراً
    @Published private(set) var presence = 0
    /// عدد أصدقائك المتصلين الحين (nil = ما وصل بعد): يطلع رقم على تبويب الأصدقاء
    @Published private(set) var friendsOnline: Int?
    /// قائمة الأصدقاء انجابت (من شاشة الأصدقاء مثلاً): نحدّث الرقم منها
    func noteFriends(_ list: [Friend]) { DispatchQueue.main.async { self.friendsOnline = list.filter(\.online).count } }
    private var task: URLSessionWebSocketTask?
    private var loop: Task<Void, Never>?

    /// الحساب مفتوح في جهاز ثاني: هالجهاز «مقفول» (بدون تسجيل خروج). أي جهاز يفتح التطبيق ياخذ الحساب
    /// على طول والثاني يتقفل؛ لو رجعت فتحته هنا ينفتح ويتقفل الثاني.
    @Published private(set) var locked = false

    /// فتحت التطبيق (أو رجعت له): هالجهاز ياخذ الحساب، والجهاز الثاني يتقفل
    func takeOver() {
        guard let uid = Auth.auth().currentUser?.uid else { return }
        Task { @MainActor in
            guard (try? await Api.post("/profile/claim-device", ["device": Prefs.deviceId])) != nil else { return }
            Prefs.claimedUid = uid
            if self.locked { self.locked = false; self.start() }
        }
    }

    /// تسجيل خروج: ما يبقى القفل لحساب ثاني يدخل
    func clearLock() { DispatchQueue.main.async { self.locked = false } }

    /// جهاز ثاني أخذ الحساب: نقفل هالجهاز (نوقف الاتصال والمحادثة الصوتية) بدون تسجيل خروج
    @MainActor func lock() {
        guard !locked else { return }
        locked = true
        stop()
        Voice.shared.leave(quiet: true)
        Announcer.announce("حسابك انفتح في جهاز ثاني. افتح التطبيق هنا متى ما بغيت ترجع له")
    }

    func start() {
        guard loop == nil else { return }
        _ = foreground
        Online.shared.start()
        loop = Task { [weak self] in
            var retry = 0
            while !Task.isCancelled {
                guard let token = try? await Api.token() else { try? await Task.sleep(nanoseconds: 3_000_000_000); continue }
                // دخول جديد بهالحساب على هالجوال: يصير هو جوال الحساب (والجوال الثاني يتسجل خروجه) قبل ما نتصل
                if let uid = Auth.auth().currentUser?.uid, Prefs.claimedUid != uid {
                    if (try? await Api.post("/profile/claim-device", ["device": Prefs.deviceId])) != nil { Prefs.claimedUid = uid }
                    else { try? await Task.sleep(nanoseconds: 3_000_000_000); continue }
                } else if Auth.auth().currentUser != nil,
                          let r = try? await Api.post("/profile/device-status", ["device": Prefs.deviceId]), (r["current"] as? Bool) == false {
                    // رجع الاتصال (بعد انقطاع) وجهاز ثاني أخذ الحساب وقتها: نتقفل بدل ما نرجع ناخذه
                    await MainActor.run { self?.lock() }
                    break
                }
                let url = URL(string: Api.wsURL("/me/ws", token: token).absoluteString + "&counts=1&device=" + Prefs.deviceId + "&hw=i-" + Prefs.hwId)!
                let ws = URLSession.shared.webSocketTask(with: url)
                self?.task = ws
                ws.resume()
                // فتحت التطبيق (أو رجع الاتصال): إعلان المطور اللي فاتك
                Announce.shared.refresh()
                AppUpdate.shared.refresh()
                // نبضة كل 15 ثانية: بها يعرف الخادم أنك متصل (وإذا انقطعت تصير "غير متصل" لأصدقائك)
                let ping = Task { while !Task.isCancelled { try? await Task.sleep(nanoseconds: 15_000_000_000); try? await ws.send(.string("ping")) } }
                var heard = false
                while !Task.isCancelled {
                    guard let msg = try? await ws.receive() else { break }
                    retry = 0; heard = true
                    if case .string(let text) = msg { self?.handle(text) }
                }
                ping.cancel()
                if Task.isCancelled { break }
                // ما وصلنا ولا شي: يمكن العنوان محجوب، نشيك الثاني
                if !heard { await Server.recheck() }
                retry = min(retry + 1, 6)
                try? await Task.sleep(nanoseconds: UInt64(1_500_000_000 * retry))
            }
        }
    }

    private func handle(_ text: String) {
        guard text != "pong", let data = text.data(using: .utf8), let msg = (try? JSONSerialization.jsonObject(with: data)) as? JSON else { return }
        switch msg.str("type") {
        case "state":
            let s = HubState(friends: friends(msg, "friends"), requests: friends(msg, "requests"), invites: invites(msg))
            DispatchQueue.main.async {
                self.state = s
                // خلص وقت الدعوة وهي قدامك: تختفي
                for i in s.invites { DispatchQueue.main.asyncAfter(deadline: .now() + max(0, i.until.timeIntervalSinceNow) + 0.2) { [weak self] in self?.dropExpired() } }
            }
        case "presence": DispatchQueue.main.async { self.presence += 1 }
        // رقم الأصدقاء المتصلين: الخادم يرسله جاهز أول ما نتصل، وكل ما اتصل صديق أو طلع أو تغيّرت قائمة الأصدقاء
        case "friendsOnline": let n = msg.int("n", 0); DispatchQueue.main.async { self.friendsOnline = n }
        // الحساب انفتح من جهاز ثاني: نقفل هالجهاز (بدون تسجيل خروج)
        case "loggedOut":
            Task { @MainActor in
                // نتأكد من الخادم إن جهاز ثاني فعلاً أخذ الحساب (ما نتقفل بالغلط)
                guard let r = try? await Api.post("/profile/device-status", ["device": Prefs.deviceId]),
                      (r["current"] as? Bool) == false else { return }
                self.lock()
            }
        case "notice": Sounds.shared.notify(); Announcer.announce(msg.str("text")); Task { @MainActor in Tours.shared.bump += 1 }
        // البطولات: تحديث، ودعوة لبطولة
        case "tour": Task { @MainActor in Tours.shared.bump += 1 }
        case "tourWatch":
            let id = msg.str("id"), tb = msg.str("table"), fromTable = msg.str("from")
            Task { @MainActor in Tours.shared.bump += 1; Tours.shared.doneAt = Date(); if tb.isEmpty { Tours.shared.watchGo = id } else { Tours.shared.tableTour[tb] = id; Tours.shared.roomFrom = fromTable; Tours.shared.roomLater = tb } }
        // طلب شراكة في البطولة الفورية: نافذة فوق أي شاشة (موافق / رفض)
        case "tourPartner":
            Sounds.shared.inviteIn()
            let game = msg.str("game")
            let t = "\(msg.str("fromName")) يبغاك شريكه في «\(msg.str("name"))»\(game.isEmpty ? "" : " (\(game))")"
            Announcer.announce(t)
            let id = msg.str("id"), from = msg.str("from")
            Task { @MainActor in Tours.shared.bump += 1; Tours.shared.partnerReq = PartnerReq(id: id, from: from, text: t) }
        // رفض الشراكة: ترجع لك قائمة المتاحين
        case "tourPartnerNo":
            Sounds.shared.notify()
            Announcer.announce("\(msg.str("name")) رفض الشراكة")
            let id = msg.str("id")
            Task { @MainActor in Tours.shared.bump += 1; Tours.shared.pickFor = PickTarget(id: id, list: true) }
        // مباراة البطولة انفتحت: ينتقل لمقعده على طول (حتى لو كان في طاولة ثانية)
        case "tourSeat":
            let tableId = msg.str("tableId"), tourId = msg.str("id"), text = msg.str("text"), early = msg.bool("early")
            Task { @MainActor in
                // البداية بدري اختيارية: ما تسحبه من طاولة ثانية (توصله الدعوة، وينتقل في الموعد)
                if early && Tours.shared.elsewhere { Tours.shared.bump += 1; return }
                Sounds.shared.notify()
                Announcer.announce(text)
                Tours.shared.bump += 1; Tours.shared.tableTour[tableId] = tourId; Tours.shared.seat = tableId
            }
        // مباراتك قربت: ينسحب من أي مكان لغرفة الانتظار (إلا لو في نص مباراة بطولة)
        case "tourCall":
            let room = msg.str("table"), tourId = msg.str("id"), text = msg.str("text")
            Task { @MainActor in
                Tours.shared.bump += 1
                if room.isEmpty || Tours.shared.inMatch { return }
                Sounds.shared.notify()
                Announcer.announce(text)
                Tours.shared.tableTour[room] = tourId; Tours.shared.room = room
            }
        case "tourInvite":
            Sounds.shared.inviteIn()
            // نافذة فوق أي شاشة (انضم، رفض، بعدين)، وتنحفظ في التنبيهات
            let game = msg.str("game")
            let t = "\(msg.str("from")) دعاك لبطولة «\(msg.str("name"))»\(game.isEmpty ? "" : " (\(game))")"
            Announcer.announce(t)
            let id = msg.str("id")
            Task { @MainActor in Tours.shared.bump += 1; Notes.shared.invite = TourNotice(id: id, text: t) }
        // تنبيه جديد في صفحة التنبيهات: الجرس يزيد
        case "note": Task { @MainActor in Notes.shared.arrived() }
        // رقم قياسي جديد في الشهر: يطلع فوق الشاشة شوي ويقراه VoiceOver
        case "record": Sounds.shared.notify(); Players.shared.notice = msg.str("text"); Announcer.announce(msg.str("text"))
        case "invite":
            Sounds.shared.inviteIn()
            let inv = msg.obj("invite"), g = inv?.str("game") ?? ""
            let from = inv?.str("fromName") ?? ""
            Announcer.announce(g.isEmpty ? "\(from) يدعوك لطاولته" : "\(from) دعاك لطاولة \(g)")
        default: break
        }
    }

    func stop() {
        Online.shared.stop()
        loop?.cancel(); loop = nil
        task?.cancel(with: .goingAway, reason: nil); task = nil
        DispatchQueue.main.async { self.state = HubState(); self.friendsOnline = nil }
    }

    /// رجعت للتطبيق: نشيل الدعوات المنتهية قبل ما تبان الشاشة
    private lazy var foreground: NSObjectProtocol = NotificationCenter.default.addObserver(forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main) { [weak self] _ in self?.dropExpired() }

    /// الدعوات اللي خلص وقتها تختفي (رجعت للتطبيق بعد مدة، أو خلص وقتها وهي قدامك)
    func dropExpired() {
        let now = Date()
        if state.invites.contains(where: { $0.until <= now }) { state.invites.removeAll { $0.until <= now } }
    }

    /// أزل دعوة من القائمة محلياً بعد الرد عليها
    func dropInvite(_ tableId: String) { state.invites.removeAll { $0.tableId == tableId } }
}

/// لاعب متصل في التطبيق (me = أنت)، وطاولته لو هو جالس على طاولة: اللعبة، وخاصة أو عامة
struct OnlinePlayer: Identifiable, Equatable {
    let uid: String; let username: String; let me: Bool
    var tableId: String? = nil; var tablePrivate = false; var tableGame = ""
    var id: String { uid }
}

/// المتصلون في التطبيق كله: العدد يوصل من الخادم على طول مع كل دخول وطلوع، وقائمة الأسماء تنطلب لما تفتحها
final class Online: ObservableObject {
    static let shared = Online()
    @Published private(set) var count: Int?
    @Published private(set) var list: [OnlinePlayer]?
    private var task: URLSessionWebSocketTask?
    private var loop: Task<Void, Never>?
    /// قائمة المتصلين مفتوحة: الخادم يرسل اللي دخل واللي طلع بس (والقائمة ما تنعاد كاملة)
    private var watching = false
    #if DEBUG
    /// وضع العرض (نسخة التطوير فقط): عدد متصلين ثابت
    func demoCount(_ n: Int) { count = n }
    #endif

    func start() {
        guard loop == nil else { return }
        loop = Task { [weak self] in
            var retry = 0
            while !Task.isCancelled {
                guard let token = try? await Api.token() else { try? await Task.sleep(nanoseconds: 3_000_000_000); continue }
                let ws = URLSession.shared.webSocketTask(with: Api.wsURL("/presence/ws", token: token))
                self?.task = ws
                ws.resume()
                if self?.watching == true { try? await ws.send(.string("{\"type\":\"watch\"}")) }
                let ping = Task { while !Task.isCancelled { try? await Task.sleep(nanoseconds: 15_000_000_000); try? await ws.send(.string("ping")) } }
                var heard = false
                while !Task.isCancelled {
                    guard let msg = try? await ws.receive() else { break }
                    retry = 0; heard = true
                    if case .string(let text) = msg { self?.handle(text) }
                }
                ping.cancel()
                if Task.isCancelled { break }
                // ما وصلنا ولا شي: يمكن العنوان محجوب، نشيك الثاني
                if !heard { await Server.recheck() }
                retry = min(retry + 1, 6)
                try? await Task.sleep(nanoseconds: UInt64(1_500_000_000 * retry))
            }
        }
    }

    private func handle(_ text: String) {
        guard text != "pong", let data = text.data(using: .utf8), let msg = (try? JSONSerialization.jsonObject(with: data)) as? JSON else { return }
        switch msg.str("type") {
        case "online":
            let n = msg.int("count")
            DispatchQueue.main.async { self.count = n }
        // اللي دخل ينضاف تحت في آخر القائمة، واللي طلع يختفي من مكانه، والباقي ما يتحركون
        case "onlineDelta":
            let gone = Set((msg["remove"] as? [String]) ?? [])
            let add = msg.objs("add").map { OnlinePlayer(uid: $0.str("uid"), username: $0.str("username"), me: false) }.filter { !$0.username.isEmpty }
            DispatchQueue.main.async {
                guard let cur = self.list else { return }
                let have = Set(cur.map(\.uid))
                // أنت ما تختفي من قائمتك
                self.list = cur.filter { $0.me || !gone.contains($0.uid) } + add.filter { !have.contains($0.uid) }
            }
        // إعلان المطور وصل الحين
        case "announce":
            let id = (msg["id"] as? NSNumber)?.int64Value ?? 0
            let t = msg.str("text")
            DispatchQueue.main.async { Announce.shared.offer(id, t) }
        // تنبيه عام جديد (البطولة العامة، إشعار المطور)
        case "note": Task { @MainActor in Notes.shared.arrived() }
        // بطولة عامة جديدة من المطور
        case "tourOpen":
            Sounds.shared.notify()
            let id = msg.str("id"), t = msg.str("text")
            Task { @MainActor in Tours.shared.bump += 1; Tours.shared.openNotice = TourNotice(id: id, text: t) }
        default: break
        }
    }

    /// قائمة المتصلين مع طاولة كل واحد (من الخادم)
    func requestList() {
        list = nil
        Task { @MainActor in await loadList() }
    }

    /// السحب لتحت: تنجاب القائمة من جديد كاملة (مع الطاولات)، والقديمة تبقى لين توصل الجديدة
    @MainActor func loadList() async {
        guard let r = try? await Api.post("/online/list") else { if list == nil { list = [] }; return }
        count = r.int("count")
        list = r.objs("players").map {
            OnlinePlayer(uid: $0.str("uid"), username: $0.str("username"), me: $0.bool("me"),
                         tableId: $0.strOrNil("tableId"), tablePrivate: $0.bool("tablePrivate"),
                         tableGame: $0["tableKind"] != nil ? gameTitle($0.str("tableKind"), $0.strOrNil("tableVariant")) : "")
        }
    }

    /// فتح القائمة وقفلها: وهي مفتوحة يوصل الفرق بس من الخادم
    func watch(_ on: Bool) {
        watching = on
        task?.send(.string(on ? "{\"type\":\"watch\"}" : "{\"type\":\"unwatch\"}")) { _ in }
    }

    func stop() {
        watching = false
        loop?.cancel(); loop = nil
        task?.cancel(with: .goingAway, reason: nil); task = nil
        DispatchQueue.main.async { self.count = nil; self.list = nil }
    }
}

let GAME_NAMES = ["baloot": "بلوت", "domino": "دومينو", "jackaroo": "جاكارو", "ludo": "لودو",
                  "tarneeb": "طرنيب", "trix": "تريكس", "konkan": "كنكان", "shayeb": "شايب\u{200F}", "chess": "شطرنج",
                  "lono": "لونو", "n99": "99", "farkle": "فاركل", "scopa": "سكوبا", "pool": "بلياردو"]
/// ألعاب الخادم التجريبي في التطبيق (الجديدة)
let STAGING_CARD_GAMES = ["chess", "lono", "n99", "farkle", "scopa", "pool"]
/// ألعاب الورق التجريبية: تطلع بس للي فتحها له الخادم (/me/features)
let BETA_GAMES = ["tarneeb", "trix", "konkan", "shayeb"]

/// المزايا المفتوحة لهالحساب من الخادم: الألعاب التجريبية (تطلع في إنشاء الطاولة وتغيير اللعبة)
/// إعلان المطور: رسالة توصل لكل مستخدمي التطبيق مرة وحدة (المتصل الحين، واللي يفتح التطبيق بعدين).
/// بدون رد ولا تفاعل: تنقرأ وتنقفل بس.
final class Announce: ObservableObject {
    static let shared = Announce()
    @Published private(set) var current: (id: Int64, text: String)?
    private var seenId: Int64 { Int64(UserDefaults.standard.string(forKey: "announceSeen") ?? "0") ?? 0 }
    func offer(_ id: Int64, _ text: String) {
        guard id > 0, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, id > seenId, current?.id != id else { return }
        current = (id, text)
        Sounds.shared.notify()
        if UIAccessibility.isVoiceOverRunning { Announcer.announce("إعلان: \(text)") }
    }
    func seen() {
        if let c = current { UserDefaults.standard.set(String(c.id), forKey: "announceSeen") }
        current = nil
    }
    func refresh() {
        Task {
            guard let o = try? await Api.get("/me/announce"), let a = o.obj("announce") else { return }
            let id = (a["id"] as? NSNumber)?.int64Value ?? 0
            let t = a.str("text")
            await MainActor.run { self.offer(id, t) }
        }
    }
    /// المطور بس (الخادم يرفض غيره). نص فاضي يمسح الإعلان
    func send(_ text: String) async -> Bool {
        guard let o = try? await Api.post("/admin/announce", ["text": text]) else { return false }
        return o.bool("ok")
    }
}

final class Features: ObservableObject {
    static let shared = Features()
    /// وضع العرض (صور المتجر): كل الألعاب ظاهرة
    func demoGames() { stagingGames = STAGING_CARD_GAMES }
    @Published private(set) var betaGames: [String] = []
    /// الخادم يعرف اللعب السريع (محفوظة آخر قيمة)
    @Published private(set) var quick = UserDefaults.standard.object(forKey: "quickCache") as? Bool ?? true { didSet { UserDefaults.standard.set(quick, forKey: "quickCache") } }
    /// مسموح لك بالخادم التجريبي السري؟ (يطلع زر التحويل في الإعدادات)
    @Published private(set) var staging = false
    /// ألعاب الخادم التجريبي (الجديدة): السيرفر يرسلها بس لما يكون التطبيق متصل فيه
    /// آخر قائمة وصلت (محفوظة): بدون نت تبقى الألعاب نفسها ظاهرة
    @Published private(set) var stagingGames: [String] = (UserDefaults.standard.stringArray(forKey: "stagingGamesCache") ?? []).filter { STAGING_CARD_GAMES.contains($0) } {
        didSet { UserDefaults.standard.set(stagingGames, forKey: "stagingGamesCache") }
    }
    /// اللي يطلع للاعب: بدون نت كل الألعاب (محركها داخل التطبيق)، حتى لو ما وصلت القائمة ولا مرة
    var shownGames: [String] { Net.shared.online ? stagingGames : STAGING_CARD_GAMES }
    /// رقم آخر طلب: طلب جديد يلغي إعادات المحاولة القديمة
    private var turn = 0
    /// إعادة المحاولة لو فشل الطلب (بالثواني)
    private static let retryAfter: [UInt64] = [3, 10, 30, 60]
    func refresh() {
        DispatchQueue.main.async { self.turn += 1; self.load(self.turn, 0) }
    }
    private func load(_ my: Int, _ tries: Int) {
        // بدون نت: نبقي آخر قائمة محفوظة (ولما يرجع النت ينطلب من جديد)
        guard Net.shared.online else { return }
        Task {
            let o: JSON
            do { o = try await Api.get("/me/features") } catch {
                // انشال حسابك من قائمة التجريبي وأنت فيه: نرجعك للأساسي
                if (error as? ApiError)?.code == "staging" {
                    await MainActor.run { self.stagingGames = []; self.staging = false; Server.use(staging: false) }
                    return
                }
                // خطأ عابر (نت ضعيف): الألعاب تبقى مثل ما هي، ونعيد المحاولة لحالنا
                guard tries < Self.retryAfter.count else { return }
                try? await Task.sleep(nanoseconds: Self.retryAfter[tries] * 1_000_000_000)
                await MainActor.run { if self.turn == my { self.load(my, tries + 1) } }
                return
            }
            guard await MainActor.run(body: { self.turn == my }) else { return }
            let list = o.strs("betaGames").filter { BETA_GAMES.contains($0) }
            let allowed = o["staging"] != nil
            let stg = o.strs("stagingGames").filter { STAGING_CARD_GAMES.contains($0) }
            await MainActor.run {
                self.betaGames = list
                self.quick = o.bool("quick")
                // الألعاب الجديدة: الخادم يرسلها للنسخة الجديدة بس (التجريبي، أو العام لما يتعرف على النسخة)
                self.stagingGames = stg
                self.staging = allowed
                if !allowed && Server.staging { Server.use(staging: false) }
            }
        }
    }
}

/// اسم اللعبة كما في الخادم (shared/games.ts → gameTitle)
func gameTitle(_ kind: String, _ variant: String?) -> String {
    let base = GAME_NAMES[kind] ?? "بلوت"
    if kind == "jackaroo" && variant == "complex" { return base + " كمبلكس" }
    if kind == "trix" { return base + (variant == "complex" || variant == "cteams" ? " كمبلكس" : "") + (variant == "teams" || variant == "cteams" ? " فرق" : "") }
    if kind == "ludo" && variant == "teams" { return base + " فرق" }
    if kind == "konkan" && variant == "teams" { return base + " فرق" }
    if kind == "lono" && variant == "teams" { return base + " فرق" }
    if kind == "n99" { return variant == "tricks" ? "99 المجلس" : variant == "move" ? "99 الحركة" : "99 كلاسيك" }
    if kind == "pool" && variant == "practice" { return base + " تدريب" }
    if kind == "scopa" && variant == "spanish" { return "سكوبا الإسبانية" }
    return base
}

/// السعر بالعملات على الزر: المشترك ما ينخصم منه شي، فما يطلع له ولا يقراه قارئ الشاشة
func priced(_ s: String, _ coins: Int) -> String { Look.pro ? s : "\(s) (\(coins) 🪙)" }
func pricedSpoken(_ s: String) -> String { Look.pro ? s : "\(s)، عملة واحدة" }

struct TableRow: Identifiable {
    let id, ownerName: String; let isPrivate: Bool; let players, people: Int; let status, kind, variant: String
    /// الموجودين: (الاسم، player|bot|spectator)
    var members: [(name: String, role: String)] = []
    /// نتيجة اللعب الجاري (فاضي إذا ما فيه لعب)
    var score: String = ""
    /// طاولة ثابتة بكلمة مرور (الباقة الاحترافية)
    var locked = false
    /// اسم الطاولة (للمشترك)، فاضي = بدون اسم
    var tableName = ""
    /// عدد كراسي الطاولة (0 = ما وصل من الخادم)
    var seats = 0
    /// طاولة بطولة (للتفرج بس): «البطولة · الدور» و«فلان ضد فلان»
    var tourTitle = ""
    var tourVs = ""
    var isTour: Bool { !tourTitle.isEmpty }
    /// لعب سريع: تتفرج عليها بس من القائمة
    var quick = false
    var watchOnly: Bool { isTour || quick }
    /// اللي يظهر للناس: اسم الطاولة لو له اسم، وإلا «طاولة فلان»
    var label: String { isTour ? tourTitle : quick ? "⚡ اللعب السريع" : tableName.isEmpty ? "طاولة \(ownerName)" : tableName }

    /// قائمة الموجودين مقروءة: اللاعبين ثم المشاهدين
    var membersText: String {
        if members.isEmpty { return "القائمة غير متوفرة الحين" }
        let players = members.filter { $0.role != "spectator" }.map { $0.role == "bot" ? "\($0.name) (روبوت)" : $0.name }
        let specs = members.filter { $0.role == "spectator" }.map(\.name)
        return [
            players.isEmpty ? "ما فيه لاعبين" : "اللاعبين: " + players.joined(separator: "، "),
            specs.isEmpty ? "ما فيه مشاهدين" : "المشاهدين: " + specs.joined(separator: "، "),
            // اللعب جاري: نتيجة الصكة
            status == "playing" && !score.isEmpty ? score : nil,
        ].compactMap { $0 }.joined(separator: "\n")
    }
}

enum Tables {
    static let errors = [
        "needs-update": "يجب تحديث التطبيق للانضمام",
        "not-enough-coins": "رصيدك من العملات لا يكفي",
        "no-username": "اختر اسم مستخدم أولاً",
        "table-full": "الطاولة ممتلئة",
        "banned": "مالك الطاولة حظرك من هذه الطاولة",
        "join-rejected": "رفض مالك الطاولة طلب انضمامك، تقدر تدخل بدعوة منه أو بعد نصف ساعة من طلبك",
        "banned-by-owner": "مالك هذه الطاولة حظرك، فلا يمكنك دخول طاولاته",
        "friends-only": "صاحب الطاولة مفعّل خصوصية اللاعب: طاولته للأصدقاء فقط",
        "kicked": "أُخرجت من هذه الطاولة، ويمكنك العودة إليها بعد ساعة من طردك، أو قبلها بدعوة من مالكها. يمكنك دخول أي طاولة أخرى الآن",
        "not-found": "الطاولة غير موجودة",
        "not-a-member": "لست عضواً في هذه الطاولة",
        "private": "هذه طاولة خاصة — تحتاج دعوة من مالكها",
        "tour-watch": "المشاهدة في هالبطولة للمدعوين بس",
        "tour-wait": "الجولة لم تبدأ، حاول بعد قليل",
        "not-owner": "هذا الإجراء لمالك الطاولة فقط",
        "wrong-password": "كلمة المرور غير صحيحة",
        "too-many-attempts": "محاولات كثيرة غلط، جرّب بعد ربع ساعة",
        "password-required": "هذه الطاولة بكلمة مرور",
        "bad-password": "كلمة المرور من 4 إلى 20 حرف",
        "pro-only": "هذي الميزة للمشتركين في الباقة الاحترافية",
        "bad-title-word": "اسم الطاولة فيه كلمة غير لائقة، اختر اسماً آخر",
        "bad-title": "اسم الطاولة من حرفين إلى ٢٤ حرف: حروف وأرقام ومسافات",
    ]
    /// صديقه في بطولة والجولة ما بدت: السيرفر يرسل التنبيه بنفسه (ينقرأ ويطلع فوق)، فما نقرأ الرسالة مرتين
    static func roundWait(_ e: Error) -> Bool { (e as? ApiError)?.code == "tour-wait" }
    static func error(_ e: Error, _ fallback: String) -> String { errors[(e as? ApiError)?.code ?? ""] ?? fallback }

    /// password = طاولة ثابتة بكلمة مرور (الباقة الاحترافية)
    static func create(isPrivate: Bool, kind: String, variant: String, password: String? = nil, title: String? = nil) async throws -> String {
        var b: JSON = ["isPrivate": isPrivate, "kind": kind, "variant": variant]
        if let password { b["password"] = password }
        if let title { b["title"] = title }
        return try await Api.post("/tables", b).str("id")
    }
    /// اللعب السريع: يدخلك طاولة تنتظر لاعبين، أو يفتح وحدة
    static func quick(_ kind: String) async throws -> String { try await Api.post("/tables/quick", ["kind": kind]).str("id") }
    static func join(_ id: String, password: String? = nil) async throws {
        if let password { try await Api.post("/tables/\(id)/join", ["password": password]) } else { try await Api.post("/tables/\(id)/join") }
    }
    /// طلب انضمام لطاولة خاصة (يوصل للمالك تنبيه)، وحالته: pending / accepted / ignored
    /// الحالة وكم دقيقة باقية (للمعلّق والمرفوض)
    static func requestJoin(_ id: String) async throws -> (String, Int) { let r = try await Api.post("/tables/\(id)/join-request"); return (r.str("status"), r.int("minutes")) }
    static func joinRequestStatus(_ id: String) async throws -> (String, Int) { let r = try await Api.post("/tables/\(id)/join-request/status"); return (r.str("status"), r.int("minutes")) }
    static func deleteAccount() async throws { try await Api.post("/me/delete") }

    private static func row(_ id: String, _ x: [String: Any]) -> TableRow {
        // طاولة بطولة: ما فيها طلب انضمام، الضغط عليها تفرج
        let tour = (x["tour"] as? String).flatMap { $0.data(using: .utf8) }.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
        let tourName = tour?["name"] as? String ?? "", tourLabel = tour?["label"] as? String ?? ""
        let sides = tour?["sides"] as? [String] ?? []
        return TableRow(
            id: id,
            ownerName: x["ownerName"] as? String ?? "",
            isPrivate: x["isPrivate"] as? Bool == true && tour == nil,
            players: (x["players"] as? NSNumber)?.intValue ?? 0,
            people: (x["people"] as? NSNumber)?.intValue ?? 0,
            status: x["status"] as? String ?? "",
            kind: x["kind"] as? String ?? "baloot",
            variant: x["variant"] as? String ?? "classic",
            members: ((x["members"] as? String).flatMap { $0.data(using: .utf8) }
                .flatMap { try? JSONSerialization.jsonObject(with: $0) as? [[String: Any]] } ?? [])
                .map { (name: $0["name"] as? String ?? "", role: $0["role"] as? String ?? "") },
            score: x["score"] as? String ?? "",
            // لعبة جديدة: مقفلة بس عن النسخ القديمة (gen = أقل جيل يدعمها)
            locked: x["locked"] as? Bool == true && !(1...(Int(Api.appGen) ?? 0)).contains((x["gen"] as? NSNumber)?.intValue ?? 0),
            tableName: x["title"] as? String ?? "",
            seats: (x["seats"] as? NSNumber)?.intValue ?? 0,
            tourTitle: tour == nil ? "" : "🏆 \(tourName)\(tourLabel.isEmpty ? "" : " · \(tourLabel)")",
            tourVs: sides.count == 2 ? "\(sides[0]) ضد \(sides[1])" : "",
            quick: x["quick"] as? Bool == true
        )
    }

    /// الطاولات النشطة (أحدث 50) — تتحدث مباشرة. والطاولات الثابتة (برقم سري) مخفية عن القائمة العامة:
    /// تطلع بس لصاحبها ولأصدقائه اللي اختارهم (من الخادم، تتحدث كل ٢٠ ثانية)
    static func listen(_ onRows: @escaping ([TableRow]) -> Void) -> ListenerRegistration {
        let box = TablesListener()
        // Firestore يعطي أول شي نسخة قديمة محفوظة في الجهاز (طاولات انتهت من زمان)، ثم الحقيقية من الخادم:
        // ما نعرض القائمة إلا بعد ما توصل النسخة الحقيقية، عشان ما تطلع طاولات وهمية وتختفي
        // طاولات البطولات ما تطلع هنا: مكانها «مباشر» في صفحة البطولات
        let emit = { DispatchQueue.main.async { if box.fresh { var seen = Set<String>(); onRows((box.fire.filter { !$0.locked } + box.hidden).filter { !$0.isTour && seen.insert($0.id).inserted }) } } }
        box.task = Task {
            var wasStaging = Server.staging
            while !Task.isCancelled {
                let staging = Server.staging
                // تحولت بين الخادمين: نمسح قائمة الخادم الثاني على طول
                if staging != wasStaging { wasStaging = staging; box.fire = staging ? [] : (box.mainRows ?? []); box.hidden = []; emit() }
                if staging {
                    // الخادم التجريبي: قائمته منه هو (مو من Firestore)، فما تنكشف لأحد
                    if let r = try? await Api.get("/tables/list") {
                        box.fire = r.objs("tables").map { row($0.str("id"), $0) }   // الأحدث أول (من الخادم)
                        box.hidden = []
                        DispatchQueue.main.async { box.fresh = true }
                        emit()
                    }
                    try? await Task.sleep(nanoseconds: 3_000_000_000)
                } else {
                    if let r = try? await Api.post("/tables/visible") {
                        box.hidden = r.objs("tables").map { row($0.str("id"), $0) }
                        emit()
                    }
                    // كل ٦ ثواني (الطاولات الجديدة تجي من هنا)، بس نتابع كل ٣ عشان التحويل للتجريبي يبان على طول
                    for _ in 0..<2 where !Task.isCancelled && !Server.staging { try? await Task.sleep(nanoseconds: 3_000_000_000) }
                }
            }
        }
        box.reg = Firestore.firestore().collection("tables").order(by: "updatedAt", descending: true).limit(to: 200).addSnapshotListener(includeMetadataChanges: true) { snap, err in
            if err == nil, let s = snap, s.metadata.isFromCache { return }
            let rows = snap?.documents.map { row($0.documentID, $0.data()) } ?? []
            box.mainRows = rows
            // في الخادم التجريبي ما نعرض طاولات الأساسي (بس نحفظها لما ترجع)
            if Server.staging { return }
            DispatchQueue.main.async { box.fresh = true }
            box.fire = rows
            emit()
        }
        return box
    }
}

/// مستمع قائمة الطاولات: Firestore للعامة + طلب دوري للطاولات الثابتة المخفية، وإيقافهم سوا
final class TablesListener: NSObject, ListenerRegistration {
    var reg: ListenerRegistration?
    var task: Task<Void, Never>?
    var fire: [TableRow] = []
    var hidden: [TableRow] = []
    var fresh = false
    /// آخر طاولات الخادم الأساسي (من Firestore): نرجعها على طول لما ترجع من التجريبي
    var mainRows: [TableRow]? = nil
    func remove() { reg?.remove(); task?.cancel() }
}

/// اتصال حي بالطاولة: يستقبل الحالة والإعلانات، ويعيد الاتصال تلقائياً عند الانقطاع
/// رسالة في دردشة الطاولة الكتابية
struct ChatMessage: Identifiable, Equatable { let id = UUID(); let uid: String; let name: String; let text: String; let mine: Bool }

/// إشعار لحظي في زاوية الطاولة (رسالة دردشة، أو انضمام ومغادرة): لكل واحد رقم حتى يظهر مرة وحدة بس
struct TableToast: Equatable {
    let seq: Int; let text: String
    private static var n = 0
    /// يُنادى من الخيط الرئيسي
    static func of(_ text: String) -> TableToast { n += 1; return TableToast(seq: n, text: text) }
}

/// حدث انضمام أو مغادرة (الطاولة أو المحادثة الصوتية)
func isPresenceEvent(_ e: String) -> Bool {
    e.hasPrefix("انضم ") || e.hasPrefix("غادر ") || (e.hasPrefix("خرج ") && e.contains("من الطاولة"))
        || e.hasSuffix("انضم للمحادثة الصوتية") || e.hasSuffix("غادر المحادثة الصوتية")
}

/// اختيار كل لاعب للدردشة الكتابية (له وحده، ويُحفظ لكل الطاولات):
/// read توصله ويقرأها VoiceOver، silent توصله بلا قراءة، off ما توصله ولا يرسل.
enum ChatMode: String, CaseIterable {
    case read, silent, off
    var label: String {
        switch self {
        case .read: return "توصلني ويقرأها قارئ الشاشة"
        case .silent: return "توصلني بدون قراءة (أرجع لها بنفسي)"
        case .off: return "غير مفعّلة (ما توصلني ولا أرسل)"
        }
    }
}

/// سرعة الروبوتات في كل الألعاب (أونلاين وبدون نت): المفتاح نفسه اللي يفهمه الخادم
enum BotPace: String, CaseIterable {
    case slow, mid, fast
    var label: String { self == .slow ? "بطيء" : self == .mid ? "متوسط" : "سريع" }
}
final class BotSettings: ObservableObject {
    static let shared = BotSettings()
    @Published private(set) var pace = BotPace(rawValue: Prefs.botPace) ?? .mid
    func set(_ p: BotPace) { Prefs.botPace = p.rawValue; pace = p }
}

final class ChatSettings: ObservableObject {
    static let shared = ChatSettings()
    @Published private(set) var mode = ChatMode(rawValue: Prefs.chatMode) ?? .read
    func set(_ m: ChatMode) { Prefs.chatMode = m.rawValue; mode = m }
}

struct JoinRequest: Identifiable, Equatable { let uid: String; let name: String; var id: String { uid } }

/// الطاولة الجاية في البطولة: نتصل فيها وأنت لسا على طاولتك (تشوف نتيجتك)، وأول ما توصل حالتها ننقلك لها،
/// فما تطلع شاشة «جارٍ التحميل» بين الطاولتين
/// (يُستعمل من الواجهة بس، على الخيط الرئيسي)
enum TablePrewarm {
    nonisolated(unsafe) private static var c: TableConnection?
    static func start(_ id: String, uid: String) -> TableConnection {
        if let c { if c.tableId == id { return c }; c.stop() }
        let n = TableConnection(id); n.myUid = uid; n.start(); c = n
        return n
    }
    static func take(_ id: String) -> TableConnection? {
        guard let x = c, x.tableId == id else { return nil }
        c = nil; return x
    }
}

final class TableConnection: ObservableObject {
    let tableId: String
    /// طاولة بدون نت: المحرك داخل الجوال مع روبوتات (ما فيه خادم ولا دردشة ولا صوت)
    var local: Bool { LocalTable.isLocal(tableId) }
    @Published private(set) var view: TableView?
    /// يزيد مع كل حالة جديدة من الخادم (لمقارنة الحالة السابقة بالجديدة)
    @Published private(set) var version = 0
    @Published private(set) var connected = false
    /** هل هذا الاتصال محسوب في إبقاء التطبيق شغّال بالخلفية (TableKeepAlive) */
    private var keepAliveOn = false
    @Published private(set) var closed = false
    private(set) var closedHome = false
    /// أخرجه المالك أو حظره: لا نعيد الاتصال
    @Published private(set) var kicked: String?
    /// للمالك: صديق يطلب الانضمام لطاولته الخاصة (موافق / تجاهل)
    @Published var joinRequest: JoinRequest?
    /// يُستدعى مع كل حالة تصل (حتى والتطبيق في الخلفية): لأصوات اللعب
    var onState: ((TableView) -> Void)?

    // ───── الدردشة الكتابية ─────
    /// مقعدك (لتمييز رسائلك وعدم قراءتها عليك)
    var myUid = ""
    /// نافذة الدردشة مفتوحة الآن (فلا نزيد عدد غير المقروء)
    var chatOpen = false { didSet { if chatOpen { unread = 0; toast = nil } } }
    @Published private(set) var chat: [ChatMessage] = []
    /// كتمته عندك: نشيل كتابته اللي قبل بعد
    func dropChat(from uid: String) { chat.removeAll { $0.uid == uid } }
    @Published private(set) var unread = 0
    /// آخر رسالة وصلت (تظهر لحظات في زاوية الشاشة)
    @Published private(set) var toast: TableToast?
    private var chatModeSub: Any?

    func sendChat(_ text: String) {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if !t.isEmpty && !local { send(["type": "chat", "text": String(t.prefix(200))]) }
    }

    /// آخر حركة وصلت لعصا البلياردو (الخصم يصوّب الحين)
    private(set) var cue: JSON?
    var onCue: ((JSON) -> Void)?
    /// عصاك وهي تتحرك: للي معك على الطاولة، ولو ضاعت وحدة ما يضر (بدون إعادة إرسال)
    func sendCue(_ s: String) { if !local, connected { ws?.send(.string(s)) { _ in } } }

    /// قدرات التطبيق وسرعة الروبوتات اللي اخترتها
    private func capsMessage(_ p: BotPace) -> String { "{\"type\":\"caps\",\"voice\":true,\"z\":true,\"lock\":true,\"pace\":\"\(p.rawValue)\"}" }
    private var botPaceSub: Any?
    private func chatPrefMessage() -> String { "{\"type\":\"chatPref\",\"off\":\(ChatSettings.shared.mode == .off)}" }

    private var ws: URLSessionWebSocketTask?
    private var stopped = false
    private var loop: Task<Void, Never>?
    private var wake: CheckedContinuation<Void, Never>?

    init(_ tableId: String) {
        self.tableId = tableId
        // غيّرت سرعة الروبوتات وأنت على الطاولة: تتطبق من الحركة الجاية
        botPaceSub = BotSettings.shared.$pace.dropFirst().sink { [weak self] p in
            guard let self, !self.stopped else { return }
            if self.local { self.localOut(LocalEngine.shared.message(self.capsMessage(p))) }
            else { self.ws?.send(.string(self.capsMessage(p))) { _ in } }
        }
        // تغيّر اختيارك للدردشة: نبلغ الخادم فوراً، وإن أطفأتها نمسح الرسائل
        chatModeSub = ChatSettings.shared.$mode.dropFirst().sink { [weak self] m in
            guard let self else { return }
            self.ws?.send(.string("{\"type\":\"chatPref\",\"off\":\(m == .off)}")) { _ in }
            if m == .off { DispatchQueue.main.async { self.chat = []; self.unread = 0; self.toast = nil } }
        }
    }

    func start() {
        guard loop == nil else { return }
        Task { @MainActor in if !self.stopped { Tours.shared.here = self } }
        #if DEBUG
        // وضع العرض (نسخة التطوير فقط، لصور المتجر): حالة لعب محفوظة بدل الاتصال بالخادم
        if tableId.hasPrefix("demo:") {
            let name = String(tableId.dropFirst(5))
            if let path = Bundle.main.path(forResource: name, ofType: "json", inDirectory: "Media/demo"),
               let data = FileManager.default.contents(atPath: path),
               let json = try? JSONSerialization.jsonObject(with: data) as? JSON {
                let first = TableView(json)
                view = first; version += 1; connected = true; onState?(first)
                // حالة ثانية بعد لحظة: نشوف الحركة نفسها (ضربة البلياردو)
                if let n = json.obj("demoNext") {
                    DispatchQueue.main.asyncAfter(deadline: .now() + Double(json.int("demoAfter")) / 1000) { [weak self] in
                        let next = TableView(n); self?.view = next; self?.version += 1; self?.onState?(next)
                    }
                }
            }
            return
        }
        #endif
        if local { startLocal(); return }
        pathMonitor.start(queue: .global(qos: .utility))
        if !keepAliveOn { keepAliveOn = true; TableKeepAlive.shared.table(true) }
        loop = Task { [weak self] in
            var retry = 0
            while let self, !self.stopped {
                if let token = try? await Api.token() {
                    let ws = URLSession.shared.webSocketTask(with: Api.wsURL("/tables/\(self.tableId)/ws", token: token))
                    self.ws = ws
                    ws.resume()
                    ws.send(.string(self.chatPrefMessage())) { _ in }
                    // z: حالة الطاولة توصل مضغوطة (أصغر بثلاث لأربع مرات، أسرع على النت الضعيف)
                    ws.send(.string(self.capsMessage(BotSettings.shared.pace))) { _ in }
                    // حركات انرسلت والاتصال ميت (ضاعت): نعيد إرسالها بالترتيب مع الاتصال الجديد.
                    // كل حركة لها رقم (mid): لو كانت وصلت الخادم قبل، يتجاهلها ويرد بالحالة بس (ما تنحسب مرتين)
                    await MainActor.run {
                        self.outbox.removeAll { Date().timeIntervalSince($0.at) > 20 }
                        for o in self.outbox { self.resent = true; ws.send(.string(o.text)) { _ in } }
                    }
                    // نبضة كل 3 ثوانٍ: الخادم يكتشف انقطاع نتك خلال ثوانٍ، ونحن نكتشف الاتصال الميت (ما يرد) فنعيده فوراً
                    self.lastHeard = Date(); self.lastData = Date(); self.syncAt = nil
                    let ping = Task { [weak self] in
                        while !Task.isCancelled {
                            let mine = self?.myTurn ?? false
                            try? await Task.sleep(nanoseconds: mine ? 2_000_000_000 : 3_000_000_000)
                            guard let self else { break }
                            let now = Date()
                            // ١٢ ثانية بلا أي رد = الاتصال ميت (كانت ٨: على النت الضعيف كانت تقطع وتعيد بلا داعي)
                            // والدور عندك: ٦ ثوانٍ تكفي، فترجع بسرعة وما يحس البقية بتعليق
                            if now.timeIntervalSince(self.lastHeard) > (self.myTurn ? 6 : 12) { ws.cancel(with: .goingAway, reason: nil); break }
                            // طلبنا الحالة وما وصلت خلال ٤ ثوانٍ: الطاولة ما توصلنا (الاتصال معلّق)، نعيده
                            if let s = self.syncAt, self.lastData < s, now.timeIntervalSince(s) > 4 { ws.cancel(with: .goingAway, reason: nil); break }
                            // الدور عندك وما وصلنا شي من الطاولة ٢٠ ثانية: نطلب الحالة (لا تبقى شاشتك على حالة قديمة).
                            // بس للي الدور عنده: طلب كل الجوالات كان يصحّي الطاولة كل ١٠ ثوانٍ فما تنام أبداً (يزيد المصروف)
                            if self.myTurn, now.timeIntervalSince(self.lastData) > 20, self.syncAt.map({ self.lastData >= $0 }) ?? true { self.resync(ws) }
                            try? await ws.send(.string("ping"))
                        }
                    }
                    defer { ping.cancel() }
                    while !self.stopped {
                        guard let msg = try? await ws.receive() else { break }
                        self.lastHeard = Date()
                        if case .string(let t) = msg, t == "pong" {} else { self.lastData = self.lastHeard }
                        if !self.connected { await MainActor.run { self.connected = true } }
                        retry = 0
                        switch msg {
                        case .string(let text): if text != "pong" { self.handle(text) }
                        // حالة مضغوطة (deflate-raw)
                        case .data(let d): if let text = inflateRaw(d) { self.handle(text) }
                        @unknown default: break
                        }
                    }
                    await MainActor.run { self.connected = false }
                }
                if self.stopped { break }
                retry = min(retry + 1, 6)
                // بعد عدة محاولات: هل الطاولة أُغلقت أو أُخرجنا منها؟ أم الشبكة فقط؟
                if retry >= 3, let member = try? await Api.get("/tables/\(self.tableId)/member"), !member.bool("member") {
                    // غبت أكثر من المهلة (مكالمة مثلاً) فطلعك الخادم من الطاولة: لو الطاولة موجودة نرجعك لها على طول،
                    // وما نقول «أُغلقت الطاولة» إلا لو فعلاً ما تقدر ترجع (انقفلت أو خاصة أو انحذفت)
                    if (try? await Tables.join(self.tableId)) != nil {
                        Announcer.announce("رجعت للطاولة")
                        retry = 0
                        continue
                    }
                    self.stopped = true
                    await self.closeNow()
                    break
                }
                // أول محاولة على طول، وبعدها تتباعد شوي (ثانية، ثنتين، ...)
                await self.sleep(seconds: retry - 1)
            }
        }
    }

    /// الطاولة ما عاد موجودة. البطولة: غرفة الانتظار أو الرئيسية على طول، بدون شاشة «أُغلقت الطاولة»
    @MainActor private func closeNow() async {
        if let tour = view?.tour?.id ?? view?.wait?.id ?? Tours.shared.tableTour[tableId] {
            closedHome = true
            if let room = await Tours.shared.roomOf(tour), room != tableId { Tours.shared.room = room; return }
        }
        closed = true
    }

    private func sleep(seconds: Int) async {
        await withCheckedContinuation { (c: CheckedContinuation<Void, Never>) in
            wake = c
            DispatchQueue.main.asyncAfter(deadline: .now() + .seconds(seconds)) { [weak self] in self?.resumeWake() }
        }
    }

    private func resumeWake() { DispatchQueue.main.async { self.wake?.resume(); self.wake = nil } }

    // ───── الطاولة المحلية (بدون نت) ─────
    private var localTimer: DispatchWorkItem?

    private func startLocal() {
        guard !keepAliveOn else { return }
        // التطبيق في الخلفية: اللعب يكمل (نفس الطاولة العادية)
        keepAliveOn = true; TableKeepAlive.shared.table(true)
        let (kind, variant) = LocalTable.parse(tableId)
        Task { @MainActor [weak self] in
            guard let self else { return }
            let p = Session.shared.profile
            self.connected = true
            self.localOut(LocalEngine.shared.create(user: ["uid": self.myUid, "username": p?.username ?? "", "pro": p?.isPro == true, "pace": BotSettings.shared.pace.rawValue], kind: kind, variant: variant, quick: LocalTable.isQuick(self.tableId)))
        }
    }

    /// رسائل المحرك المحلي: نفس معالجة رسائل الخادم، ونجدول دور الروبوت أو المؤقت الجاي
    private func localOut(_ r: (msgs: [String], next: Int)) {
        guard !stopped else { return }
        r.msgs.forEach { handle($0) }
        localTimer?.cancel(); localTimer = nil
        guard r.next >= 0 else { return }
        let w = DispatchWorkItem { [weak self] in
            guard let self, !self.stopped else { return }
            self.localOut(LocalEngine.shared.tick())
        }
        localTimer = w
        DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(max(10, r.next)), execute: w)
    }

    /// العودة للتطبيق: نعيد الاتصال فوراً بدل انتظار المحاولة التالية
    func reconnectNow() {
        if local { if !stopped { localOut(LocalEngine.shared.tick()) }; return }; if !connected { resumeWake() } else if let ws { resync(ws) } }

    /// نطلب الحالة الحالية من الطاولة (ونتأكد إن الاتصال يوصل لها فعلاً)
    private func resync(_ ws: URLSessionWebSocketTask) {
        syncAt = Date()
        ws.send(.string("{\"type\":\"sync\"}")) { _ in }
    }

    /// الدور عندك الحين (في أي لعبة)
    private var myTurn: Bool {
        guard let v = view else { return false }
        return v.game?.myTurn == true || v.domino?.myTurn == true || v.jackaroo?.myTurn == true || v.ludo?.myTurn == true
    }

    private var lastHeard = Date()
    /// آخر رسالة حقيقية من الطاولة (غير رد النبضة)
    private var lastData = Date()
    /// متى طلبنا الحالة (nil = ما فيه طلب ينتظر)
    private var syncAt: Date?
    /// آخر شبكة (واي فاي / بيانات): نعيد الاتصال بس لما تتغيّر فعلاً
    private var pathSig: String?
    /// رجع النت (أو تغيّرت الشبكة): نعيد الاتصال فوراً، فيُعلن رجوعك للبقية على طول
    private lazy var pathMonitor: NWPathMonitor = {
        let m = NWPathMonitor()
        m.pathUpdateHandler = { [weak self] path in
            guard let self, path.status == .satisfied else { return }
            // بعض الجوالات يوصلها تنبيه «تغيّرت الشبكة» كل شوي وهي ما تغيّرت (المحادثة الصوتية، VPN...):
            // نتصرف بس لما تتغيّر الشبكة فعلاً (واي فاي ↔ بيانات)
            let sig = path.availableInterfaces.map { "\($0.type)" }.joined(separator: ",")
            DispatchQueue.main.async {
                let changed = self.pathSig != nil && self.pathSig != sig
                self.pathSig = sig
                guard changed else { return }
                // ما نقطع الاتصال على طول (كان يقطعه ويعيده كل ٣ ثوانٍ): نطلب الحالة، ولو ما ردت الطاولة خلال ثوانٍ نعيده
                if self.connected && Date().timeIntervalSince(self.lastHeard) > 3.5 { self.ws?.cancel(with: .goingAway, reason: nil) }
                self.reconnectNow()
            }
        }
        return m
    }()

    private func handle(_ text: String) {
        guard let data = text.data(using: .utf8), let msg = (try? JSONSerialization.jsonObject(with: data)) as? JSON else { return }
        switch msg.str("type") {
        case "state":
            if let v = msg.obj("view") { let parsed = TableView(v); DispatchQueue.main.async {
                // خادم قديم (ما يرد بـ ack): أي حالة تعتبر رد على الحركات
                if !self.serverAcks { self.outbox.removeAll() }
                self.serverView = parsed
                // حركتك الفورية لسا ما وصلت الخادم: تبقى ظاهرة على الحالة الجديدة (ما ترجع الورقة ليدك وتطلع ثاني)
                var shown = parsed
                if let f = self.optimistic { if let p = f(parsed) { shown = p } else { self.optimistic = nil; self.optimisticMid = nil } }
                self.view = shown; self.version += 1; self.onState?(shown)
                // المحادثة الصوتية تتابع المنضمين هنا (مو من الشاشة): والتطبيق في الخلفية الشاشة ما تتحدث، فما كنت تسمع من دخل جديد
                Voice.shared.sync(parsed.voice, table: self.tableId)
            } }
        case "voice":
            // المحادثة الصوتية من غرفتها المستقلة: نحدّث القائمة بس (بدون الطاولة كاملة)
            let list = VoiceMember.list(msg.objs("voice"))
            DispatchQueue.main.async {
                self.serverView?.voice = list
                guard var v = self.view else { return }
                v.voice = list
                self.view = v; self.version += 1; self.onState?(v)
                Voice.shared.sync(list, table: self.tableId)
            }
        case "events":
            // كل حدث إعلان مستقل حتى يقرأها قارئ الشاشة بالترتيب
            // أحداث الحركة الواحدة تُقرأ جملة واحدة، وتنتظر ما قبلها حتى يكتمل (لا تقطع بعضها)
            let events = msg.strs("events").filter { !$0.isEmpty }
            // المزايدة والدبل بأصوات منطوقة (حكم، صن، بس/ولا، دبل...)
            let voices = msg.strs("voices")
            if !voices.isEmpty { Sounds.shared.voices(voices) }
            // الانضمام ورجوع الاتصال بنغمة الانضمام، والمغادرة وانقطاع الاتصال بنغمة المغادرة
            if events.contains(where: { $0.hasPrefix("انضم ") || ($0.hasPrefix("دخل ") && !$0.hasSuffix("منطقة الأمان")) || $0.hasPrefix("عاد اتصال") }) { Sounds.shared.tableJoin() }
            else if events.contains(where: { $0.hasPrefix("غادر ") || $0.hasPrefix("انقطع اتصال") || ($0.hasPrefix("خرج ") && $0.contains("من الطاولة")) }) { Sounds.shared.tableLeave() }
            else if events.contains(where: { $0.hasSuffix("انضم للمحادثة الصوتية") }) { Sounds.shared.voiceJoin() }
            else if events.contains(where: { $0.hasSuffix("غادر المحادثة الصوتية") }) { Sounds.shared.voiceLeave() }
            // الانضمام والمغادرة (للطاولة وللمحادثة الصوتية): إشعار لحظي للمبصرين بس، لا ينكتب في الدردشة
            if let p = events.last(where: isPresenceEvent) {
                DispatchQueue.main.async { if !self.chatOpen { self.toast = .of(tr(p)) } }
            }
            // المزايدة والدبل: التعليق الصوتي يبيّن وش اشترى أو قال، فقارئ الشاشة ما يقرأ نصها
            // (يقول بس «دور فلان» مع تغيّر الدور)، ويبقى ما سواها مثل «ورقة الأرض لفلان»
            let spoken = voices.isEmpty ? events : events.filter { !isBidLine($0) }
            if !spoken.isEmpty { Announcer.announceEvents(spoken) }
        case "joinRequest":
            let r = JoinRequest(uid: msg.str("uid"), name: msg.str("name"))
            DispatchQueue.main.async {
                self.joinRequest = r
                Sounds.shared.joinRequest()
                // قارئ الشاشة يقرأ الطلب على طول
                Announcer.announceNow("\(r.name) طلب الانضمام")
            }
        case "cue":
            // عصا البلياردو عند غيرك وهي تتحرك
            DispatchQueue.main.async { self.cue = msg; self.onCue?(msg) }
        case "chat":
            let mode = ChatSettings.shared.mode
            guard mode != .off else { return }
            // كتمته عندك: ما تشوف كتابته
            if Mutes.shared.isMuted(msg.str("uid")) { return }
            let m = ChatMessage(uid: msg.str("uid"), name: msg.str("name"), text: msg.str("text"), mine: msg.str("uid") == myUid)
            // سطر من الطاولة نفسها (مثل الدعوات): ينكتب في الدردشة بس، لأن قارئ الشاشة قرأه من الإعلان
            if m.uid == "system" { DispatchQueue.main.async { self.chat = Array((self.chat + [m]).suffix(100)) }; return }
            DispatchQueue.main.async {
                self.chat = Array((self.chat + [m]).suffix(100))
                // صوت الدردشة حتى للمرسل: رجعت رسالتك من الخادم = انرسلت فعلاً
                Sounds.shared.chat()
                if !m.mine {
                    if !self.chatOpen { self.unread += 1 }
                    self.toast = .of(tr("\(m.name): \(m.text)"))
                }
            }
            if !m.mine && mode == .read { Announcer.announce("\(m.name): \(m.text)") }
        case "ack":
            // الخادم استلم الحركة ونفّذها (أو كانت منفّذة قبل)
            let mid = msg.str("mid")
            DispatchQueue.main.async {
                self.serverAcks = true
                self.outbox.removeAll { $0.mid == mid }
                // وصل التأكيد والحركة الفورية لسا معروضة = الخادم تجاهلها (مثلاً وقت مهلة الأكلة): نرجع لحالته
                if self.optimisticMid == mid, self.optimistic != nil { self.revertOptimistic() }
            }
        case "error":
            let mid = msg.str("mid")
            let text = msg.str("message")
            DispatchQueue.main.async {
                if !mid.isEmpty { self.outbox.removeAll { $0.mid == mid } } else if !self.serverAcks { self.outbox.removeAll() }
                // الحركة الفورية رُفضت: ترجع الورقة ليدك
                if self.optimistic != nil && (mid.isEmpty || mid == self.optimisticMid) { self.revertOptimistic() }
                if self.resent { self.resent = false } else { Announcer.announce(text) }
            }
        case "notice":
            let text = msg.str("message")
            DispatchQueue.main.async { TableNotice.shared.show(text) }
        case "tip":
            let text = msg.str("message")
            DispatchQueue.main.async { TableTip.shared.show(text) }
        case "kicked":
            stopped = true
            let banned = msg.bool("banned")
            DispatchQueue.main.async { self.kicked = banned ? "banned" : "kicked" }
            Announcer.announce(banned ? "حظرك مالك الطاولة" : "أخرجك مالك الطاولة")
        case "closed":
            stopped = true
            // غرفة انتظار البطولة أو طاولتها: يرجع للرئيسية على طول بدون شاشة «أُغلقت الطاولة»
            let home = msg.bool("home")
            Task { @MainActor in
                self.closedHome = home
                // طاولة مباراة بطولة: يرجع لغرفة الانتظار لو البطولة لسا شغالة، وإلا للرئيسية
                if home && self.view?.tour != nil { await self.closeNow() } else { self.closed = true }
            }
            if !home { Announcer.announce("أُغلقت الطاولة") }
            // رجع للرئيسية: يعرف ليش (بعد لحظة، عشان ما يقطعها قارئ الشاشة وهو يقرأ الشاشة الجديدة)
            let say = msg.str("say")
            if !say.isEmpty { DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) { TableNotice.shared.show(say) } }
        default: break
        }
    }

    /// الحركات اللي انرسلت ولسا ما أكدها الخادم (ack): تنعاد بالترتيب لو انقطع الاتصال (على الخيط الرئيسي)
    private var outbox: [(mid: String, text: String, at: Date)] = []
    /// الخادم الجديد يرد بـ ack على كل حركة (القديم ما يرد)
    private var serverAcks = false
    /// أعدنا إرسال حركة: لو كانت انلعبت قبل، خطأ الخادم («ليس دورك») ما ينقرأ
    private var resent = false
    /// آخر حالة من الخادم (بدون اللعب الفوري): نرجع لها لو رُفضت الحركة
    private var serverView: TableView?
    /// اللعب الفوري: الحركة اللي تنعرض قبل رد الخادم، ورقمها
    private var optimistic: Optimistic.Patch?
    private var optimisticMid: String?
    private var seq = 0

    private func revertOptimistic() {
        optimistic = nil; optimisticMid = nil
        Sounds.shared.clearLocal()
        if let v = serverView { view = v; version += 1; onState?(v) }
    }

    func send(_ msg: JSON) {
        guard msg["action"] != nil else {
            guard let data = try? JSONSerialization.data(withJSONObject: msg), let s = String(data: data, encoding: .utf8) else { return }
            if local { localOut(LocalEngine.shared.message(s)); return }
            guard connected, let ws else { Announcer.announce("جارٍ إعادة الاتصال بالطاولة…"); return }
            ws.send(.string(s)) { _ in }
            return
        }
        let at = Date()
        seq += 1
        let mid = "\(Int(at.timeIntervalSince1970 * 1000))-\(seq)"
        var m = msg
        m["mid"] = mid
        guard let data = try? JSONSerialization.data(withJSONObject: m), let s = String(data: data, encoding: .utf8) else { return }
        outbox.append((mid, s, at))
        resent = false
        // اللعب الفوري: الورقة تطلع من يدك على طول، والخادم يأكدها بعدين
        // (على المعروض الحين: فضغطتين ورا بعض على نفس الورقة ما تنلعب مرتين)
        if let base = view, let f = Optimistic.patch(base, m), let shown = f(base) {
            optimistic = f; optimisticMid = mid
            view = shown; version += 1; onState?(shown)
        }
        if local { localOut(LocalEngine.shared.message(s)); return }
        // ما فيه اتصال الحين: الحركة محفوظة وتنرسل أول ما يرجع
        guard connected, let ws else { Announcer.announce("جارٍ إعادة الاتصال بالطاولة…"); return }
        ws.send(.string(s)) { _ in }
        // ما وصل أي شي من الخادم خلال ٥ ثوانٍ: الاتصال ميت، نعيده (والحركة تنعاد معه)
        DispatchQueue.main.asyncAfter(deadline: .now() + 5) { [weak self] in
            guard let self, self.outbox.contains(where: { $0.mid == mid }), self.lastHeard < at else { return }
            self.ws?.cancel(with: .goingAway, reason: nil)
        }
    }

    func send(_ type: String, _ extra: JSON = [:]) { send(extra.merging(["type": type]) { a, _ in a }) }

    func stop() {
        Task { @MainActor in if Tours.shared.here === self { Tours.shared.here = nil } }
        if keepAliveOn { keepAliveOn = false; TableKeepAlive.shared.table(false) }
        stopped = true
        if local { localTimer?.cancel(); localTimer = nil; LocalEngine.shared.close(); return }
        pathMonitor.cancel()
        ws?.cancel(with: .goingAway, reason: nil)
        loop?.cancel()
        resumeWake()
    }
}


/// سطور المزايدة والدبل اللي يغطيها التعليق الصوتي
func isBidLine(_ e: String) -> Bool {
    let patterns = [".* اشترى .*", ".* (بس|ولا)$", ".*أكد الحكم.*", ".* قال قبلك$", ".* دبّل$", "^(مقفل|مفتوح)$", ".*: (مقفل|مفتوح)$"]
    return patterns.contains { e.range(of: $0, options: .regularExpression) != nil }
}

/// فك حالة الطاولة المضغوطة من الخادم (deflate-raw = zlib في نظام آبل)
func inflateRaw(_ data: Data) -> String? {
    guard let out = try? (data as NSData).decompressed(using: .zlib) else { return nil }
    return String(data: out as Data, encoding: .utf8)
}

/// رسالة خفيفة أسفل الطاولة تطلع ثانية ونص وتختفي (مثل: فلان لم يحدث التطبيق). VoiceOver يقراها على طول:
/// ننتظر لحظة لين تقفل القائمة، عشان نقل المؤشر ما يقطعها والقائمة ما تغطيها
final class TableTip: ObservableObject {
    static let shared = TableTip()
    @Published var text: String?
    private var token = 0
    func show(_ t: String) {
        guard !t.isEmpty else { return }
        token += 1; let mine = token
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
            guard self.token == mine else { return }
            self.text = t
            Announcer.announceNow(t)
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { if self.token == mine { self.text = nil } }
        }
    }
}

/// تنبيه يطلع على شاشة الطاولة لحظة (مثل حظر المطوّر: «أنت ممنوع من الدردشة الكتابية»)
final class TableNotice: ObservableObject {
    static let shared = TableNotice()
    @Published var text: String?
    private var token = 0
    func show(_ t: String) {
        guard !t.isEmpty else { return }
        token += 1; let mine = token
        text = t
        Announcer.announce(t)
        DispatchQueue.main.asyncAfter(deadline: .now() + 4) { if self.token == mine { self.text = nil } }
    }
}
