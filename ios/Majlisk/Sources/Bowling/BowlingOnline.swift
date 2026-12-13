import Foundation

/// لاعب في غرفة البولينج
struct BowlingRoomPlayer: Equatable { let name: String; let ball: String; let online: Bool }
/// غرفة الانتظار (قبل ما يبدأ صاحب الغرفة)
struct BowlingLobby: Equatable { let code: String; let players: [BowlingRoomPlayer]; let host: Int; let you: Int; let theme: String }
/// المباراة بدأت: الأسماء والكور بترتيب المقاعد، ومقعدك
struct BowlingStart: Equatable { let names: [String]; let balls: [String]; let theme: String; let you: Int }

/// غرفة البولينج أونلاين (الخادم التجريبي بس): اتصال WebSocket بغرفة بكود.
/// السيرفر يرتب الأدوار وينقل رسائل الرمية لكل اللاعبين بالترتيب، وكل جوال يعيد نفس الرمية بنفس الفيزياء.
final class BowlingOnline: ObservableObject {
    let code: String
    private let ball: String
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

    init(code: String, ball: String) { self.code = code.uppercased(); self.ball = ball }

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
            self.raw(Self.json(["t": "hello", "ball": self.ball, "since": self.lastSeq]), on: ws)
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
            let players = o.objs("players").map { BowlingRoomPlayer(name: $0.str("name"), ball: $0.str("ball"), online: $0.int("on", 1) == 1) }
            lobby = BowlingLobby(code: o.str("code", code), players: players, host: o.int("host"), you: o.int("you"), theme: o.str("theme", "dark"))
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
        case "full": return "الغرفة مليانة (4 لاعبين)"
        case "started": return "المباراة بدأت في هالغرفة"
        case "not-found": return "ما لقينا غرفة بهالكود"
        case "need-two": return "لازم لاعبين على الأقل"
        default: return "صار خطأ في الاتصال"
        }
    }

    /// ينشئ غرفة جديدة في الخادم التجريبي ويرجع كودها
    static func create() async throws -> String {
        var req = URLRequest(url: URL(string: Server.stagingAPI + "/bowling/create")!)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("Bearer \(try await Api.token())", forHTTPHeaderField: "Authorization")
        req.httpBody = Data("{}".utf8)
        let (data, res) = try await URLSession.shared.data(for: req)
        let o = (try? JSONSerialization.jsonObject(with: data)) as? JSON ?? [:]
        guard (res as? HTTPURLResponse)?.statusCode == 200, let code = o["code"] as? String else { throw ApiError(code: o.str("error", "http")) }
        return code
    }
}
