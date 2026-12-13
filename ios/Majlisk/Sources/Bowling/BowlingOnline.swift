import Foundation

/// لاعب في غرفة البولينج، ومقعده من الأربعة (slot)
struct BowlingRoomPlayer: Equatable { let name: String; let ball: String; let online: Bool; var slot: Int = 0 }
/// دعوة بانتظار الرد: لمقعد (يلعب) أو للتفرج
struct BowlingSeatInvite: Equatable, Identifiable { let slot: Int; let name: String; let watch: Bool; var id: String { "\(slot)-\(name)" } }
/// صديق تقدر تدعوه (من الخادم التجريبي)
struct BowlingFriend: Equatable, Identifiable { let uid: String; let name: String; let online: Bool; var id: String { uid } }
/// غرفة الانتظار (قبل ما يبدأ صاحب الغرفة). players مرتبين بمقاعدهم
struct BowlingLobby: Equatable {
    let code: String; let players: [BowlingRoomPlayer]; let host: Int; let you: Int; let theme: String
    var invites: [BowlingSeatInvite] = []; var watchers: [String] = []; var watching = false
}
/// المباراة بدأت: الأسماء والكور بترتيب المقاعد، ومقعدك
struct BowlingStart: Equatable { let names: [String]; let balls: [String]; let theme: String; let you: Int }

/// غرفة البولينج أونلاين (الخادم التجريبي بس): اتصال WebSocket بغرفة بكود.
/// السيرفر يرتب الأدوار وينقل رسائل الرمية لكل اللاعبين بالترتيب، وكل جوال يعيد نفس الرمية بنفس الفيزياء.
final class BowlingOnline: ObservableObject {
    let code: String
    private let ball: String
    /// دخل يتفرج (من دعوة تفرج)
    let watch: Bool
    @Published var lobby: BowlingLobby?
    @Published var error: String?
    @Published var connected = false
    /// لاعب انقطع/رجع
    @Published var notice: (text: String, id: Int)?
    @Published var start: BowlingStart?

    private var task: URLSessionWebSocketTask?
    private var inbox: [String] = []
    private var outbox: [String] = []
    private var lastSeq = 0
    private var closed = false
    private var retries = 0
    private var noticeCount = 0

    init(code: String, ball: String, watch: Bool = false) { self.code = code.uppercased(); self.ball = ball; self.watch = watch }

    func connect() {
        guard !closed else { return }
        Task { @MainActor in
            guard let token = try? await Api.token() else { self.error = "سجّل دخولك أول"; return }
            guard !self.closed else { return }  // طلع من الغرفة وإحنا ننتظر التوكن
            let t = token.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? token
            let base = Server.stagingAPI.replacingOccurrences(of: "https://", with: "wss://")
            guard let url = URL(string: "\(base)/bowling/ws?code=\(self.code)&token=\(t)") else { return }
            let ws = URLSession.shared.webSocketTask(with: url)
            self.task = ws
            ws.resume()
            self.raw(Self.json(["t": "hello", "ball": self.ball, "since": self.lastSeq, "watch": self.watch ? 1 : 0]), on: ws)
            for m in self.outbox { self.raw(m, on: ws) }
            self.outbox.removeAll()
            self.receive(ws)
        }
    }

    private func raw(_ s: String, on ws: URLSessionWebSocketTask) {
        ws.send(.string(s)) { _ in }
    }

    private func receive(_ ws: URLSessionWebSocketTask) {
        ws.receive { [weak self] r in
            DispatchQueue.main.async {
                guard let self, ws === self.task, !self.closed else { return }
                switch r {
                case .success(let m):
                    if !self.connected {
                        self.connected = true; self.retries = 0
                        for m in self.outbox { self.raw(m, on: ws) }
                        self.outbox.removeAll()
                    }
                    if case .string(let s) = m { self.handle(s) }
                    self.receive(ws)
                case .failure:
                    self.dropped(ws)
                }
            }
        }
    }

    private func handle(_ text: String) {
        guard let d = text.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? JSON else { return }
        switch o.str("t") {
        case "lobby":
            let players = o.objs("players").enumerated().map { i, p in
                BowlingRoomPlayer(name: p.str("name"), ball: p.str("ball"), online: p.int("on", 1) == 1, slot: p.int("slot", i))
            }
            let invites = o.objs("invites").map { BowlingSeatInvite(slot: $0.int("slot", -1), name: $0.str("name"), watch: $0.int("watch") == 1) }
            lobby = BowlingLobby(code: o.str("code", code), players: players, host: o.int("host"), you: o.int("you", -1), theme: o.str("theme", "dark"),
                                 invites: invites, watchers: o.strs("watchers"), watching: o.int("watching") == 1)
        case "start":
            let q = o.int("q")
            if q > lastSeq { lastSeq = q }
            if start == nil { start = BowlingStart(names: o.strs("names"), balls: o.strs("balls"), theme: o.str("theme", "dark"), you: o.int("you")) }
        case "error":
            error = Self.errorText(o.str("e"))
        case "conn":
            // مرقّمة مثل رسائل الرمية: لا نعيد الإشعار بعد إعادة الاتصال
            let q = o.int("q")
            if q != 0 && q <= lastSeq { return }
            if q > lastSeq { lastSeq = q }
            noticeCount += 1
            let name = o.str("name")
            notice = (o.int("on") == 1 ? "\(name) رجع" : "\(name) انقطع اتصاله", noticeCount)
        default:
            // رسائل الرمية: بالترتيب وبلا تكرار
            let q = o.int("q")
            if q != 0 && q <= lastSeq { return }
            if q > lastSeq { lastSeq = q }
            inbox.append(text)
        }
    }

    private func dropped(_ ws: URLSessionWebSocketTask) {
        task = nil
        connected = false
        // رفض السيرفر (حساب مو مسموح أو غرفة ما لها وجود): ما نعيد
        if let http = ws.response as? HTTPURLResponse {
            if http.statusCode == 403 { error = "البولينج أونلاين للحسابات التجريبية بس"; closed = true }
            if http.statusCode == 404 { error = "ما لقينا غرفة بهالكود"; closed = true }
        }
        if ws.closeCode.rawValue == 4000 { closed = true }
        guard !closed else { return }
        retries += 1
        DispatchQueue.main.asyncAfter(deadline: .now() + Double(min(retries, 5))) { [weak self] in self?.connect() }
    }

    func send(_ json: String) {
        if let ws = task, connected { raw(json, on: ws) } else { outbox.append(json) }
    }

    /// رسائل الرمية الواصلة (تنقرى كل إطار)
    func poll() -> String? { inbox.isEmpty ? nil : inbox.removeFirst() }

    func startGame(theme: String) { send(Self.json(["t": "start", "theme": theme])) }
    /// صاحب الغرفة يلغي دعوة مقعد
    func uninvite(slot: Int) { send(Self.json(["t": "uninvite", "slot": slot])) }

    func close() {
        closed = true
        if let ws = task {
            raw(Self.json(["t": "leave"]), on: ws)
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { ws.cancel(with: .normalClosure, reason: nil) }
        }
        task = nil
    }

    static func json(_ o: JSON) -> String {
        (try? JSONSerialization.data(withJSONObject: o)).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
    }

    private static func errorText(_ e: String) -> String {
        switch e {
        case "full": return "الغرفة مليانة"
        case "over": return "المباراة في هالغرفة خلصت"
        case "started": return "المباراة بدأت في هالغرفة"
        case "not-found": return "ما لقينا غرفة بهالكود"
        case "need-two": return "لازم لاعبين على الأقل"
        default: return "صار خطأ في الاتصال"
        }
    }

    /// طلب للخادم التجريبي (البولينج كله هناك)
    private static func staging(_ path: String, _ body: JSON = [:]) async throws -> JSON {
        var req = URLRequest(url: URL(string: Server.stagingAPI + path)!)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("Bearer \(try await Api.token())", forHTTPHeaderField: "Authorization")
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, res) = try await URLSession.shared.data(for: req)
        let o = (try? JSONSerialization.jsonObject(with: data)) as? JSON ?? [:]
        guard (res as? HTTPURLResponse)?.statusCode == 200 else { throw ApiError(code: o.str("error", "http")) }
        return o
    }

    /// ينشئ غرفة جديدة في الخادم التجريبي ويرجع كودها
    static func create() async throws -> String {
        guard let code = try await staging("/bowling/create")["code"] as? String else { throw ApiError(code: "http") }
        return code
    }

    /// أصدقاؤك (المتصلين أول)
    static func friends() async throws -> [BowlingFriend] {
        try await staging("/friends/list").objs("friends")
            .map { BowlingFriend(uid: $0.str("uid"), name: $0.str("username"), online: $0.bool("online")) }
            .sorted { $0.online && !$1.online }
    }

    /// دعوة صديق يلعب في مقعد، أو يتفرج (seat = -1)
    static func invite(code: String, uid: String, seat: Int, watch: Bool) async throws {
        _ = try await staging("/bowling/invite", ["code": code, "uid": uid, "seat": seat, "watch": watch])
    }

    /// نص الخطأ للاعب (من رد الخادم)
    static func errorOf(_ e: Error) -> String {
        switch (e as? ApiError)?.code {
        case "not-friends": return "لازم تكونون أصدقاء عشان تدعوه"
        case "offline": return "صديقك غير متصل وما عنده إشعارات"
        case "invite-wait": return "أرسلت له دعوة قبل شوي. تقدر ترسل له ثانية بعد ١٠ دقائق"
        case "seat-taken": return "هالمقعد محجوز"
        case "started": return "المباراة بدأت"
        case "staging": return "البولينج للحسابات التجريبية بس"
        case "already-in-room": return "صديقك موجود في الغرفة"
        case "not-found": return "الغرفة انتهت"
        default: return "ما قدرنا نرسل الدعوة، تأكد من النت وجرب مرة ثانية"
        }
    }
}
