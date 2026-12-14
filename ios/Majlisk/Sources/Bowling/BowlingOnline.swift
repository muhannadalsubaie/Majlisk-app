import Foundation

/// المباراة بدأت: الأسماء والكور بترتيب المقاعد، والروبوتات، ومقعدك (-1 = تتفرج)
struct BowlingStart: Equatable { let names: [String]; let balls: [String]; let bots: [Bool]; let theme: String; let you: Int }

/// مباراة البولينج في طاولة (الخادم التجريبي بس): اتصال WebSocket بغرفة المباراة (tableId + room).
/// المقاعد والدعوات والمشاهدين والصوت كلها في الطاولة؛ هنا الرميات بس.
/// السيرفر يرتب الأدوار وينقل رسائل الرمية لكل الأجهزة بالترتيب، وكل جوال يعيد نفس الرمية بنفس الفيزياء.
final class BowlingOnline: ObservableObject {
    let tableId: String
    let room: String
    @Published var error: String?
    @Published var connected = false
    /// المالك أوقف المباراة (أو ما بقى أحد)
    @Published var aborted = false
    /// لاعب انقطع/رجع
    @Published var notice: (text: String, id: Int)?
    @Published var start: BowlingStart?

    private var task: URLSessionWebSocketTask?
    private var inbox: [String] = []
    private var myUid = ""
    private var outbox: [String] = []
    private var lastSeq = 0
    private var closed = false
    /// انقفل الاتصال نهائياً (طلعت، أو المباراة انتهت/انوقفت، أو ما تقدر تدخلها): فتحها من جديد يسوي اتصال جديد
    var finished: Bool { closed || aborted || error != nil }
    private var retries = 0
    private var noticeCount = 0

    init(tableId: String, room: String) { self.tableId = tableId; self.room = room }

    func connect() {
        guard !closed else { return }
        Task { @MainActor in
            guard let token = try? await Api.token() else { self.error = "سجّل دخولك أول"; return }
            guard !self.closed else { return }  // طلع من المباراة وإحنا ننتظر التوكن
            let enc = { (s: String) in s.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? s }
            let base = Server.stagingAPI.replacingOccurrences(of: "https://", with: "wss://")
            guard let url = URL(string: "\(base)/bowling/ws?table=\(enc(self.tableId))&room=\(enc(self.room))&token=\(enc(token))") else { return }
            let ws = URLSession.shared.webSocketTask(with: url)
            self.task = ws
            ws.resume()
            self.raw(Self.json(["t": "hello", "since": self.lastSeq]), on: ws)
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

    /// مرقّمة: بالترتيب وبلا تكرار (بعد إعادة الاتصال يرسل السيرفر اللي فاتنا بس)
    private func fresh(_ o: JSON) -> Bool {
        let q = o.int("q")
        if q != 0 && q <= lastSeq { return false }
        if q > lastSeq { lastSeq = q }
        return true
    }

    private func handle(_ text: String) {
        guard let d = text.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? JSON else { return }
        switch o.str("t") {
        case "start":
            let q = o.int("q")
            if q > lastSeq { lastSeq = q }
            // حسابك (السيرفر يقوله): تعرف منه إن جوالك هو اللي يرمي عن الروبوتات حتى لو تتفرج
            if !o.str("uid").isEmpty { myUid = o.str("uid") }
            let names = o.strs("names")
            let bots = o.arr("bots").map { ($0 as? NSNumber)?.intValue == 1 }
            if start == nil {
                start = BowlingStart(names: names, balls: o.strs("balls"),
                                     bots: names.indices.map { $0 < bots.count ? bots[$0] : false },
                                     theme: o.str("theme", "dark"), you: o.int("you", -1))
            }
        case "error":
            error = Self.errorText(o.str("e"))
        case "over":
            let q = o.int("q")
            if q > lastSeq { lastSeq = q }
            if o.int("aborted") == 1 { aborted = true }
        case "conn":
            guard fresh(o) else { return }
            noticeCount += 1
            let name = o.str("name")
            notice = (o.int("on") == 1 ? "\(name) رجع" : "\(name) انقطع اتصاله", noticeCount)
        default:
            // رسائل الرمية (والجوال اللي يرمي عن الروبوت)
            guard fresh(o) else { return }
            // الجهاز اللي يرمي عن الروبوتات هو جوالك (لاعب أو متفرج والروبوتات لحالها)
            if o.str("t") == "driver", !myUid.isEmpty, o.str("u") == myUid { inbox.append("{\"me\":1," + text.dropFirst()); return }
            inbox.append(text)
        }
    }

    private func dropped(_ ws: URLSessionWebSocketTask) {
        task = nil
        connected = false
        if let http = ws.response as? HTTPURLResponse {
            if http.statusCode == 403 { error = "المباراة لأعضاء الطاولة بس"; closed = true }
            if http.statusCode == 404 { error = "المباراة انتهت"; closed = true }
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
        case "full": return "المتفرجين مكتملين"
        default: return "صار خطأ في الاتصال"
        }
    }
}
