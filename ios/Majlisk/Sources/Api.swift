import Foundation
import FirebaseAuth

/// خطأ من الخادم: code هو رمز الخطأ (مثل not-enough-coins)
struct ApiError: Error { let code: String; var message: String = "" }

typealias JSON = [String: Any]

enum Api {
    /// الخادم الأساسي أو التجريبي السري (Server.swift)
    static var base: String { Server.staging ? Server.stagingAPI : Server.mainAPI }
    /// صفحات الموقع (الدليل، الشروط…) دايماً من الأساسي
    static var site: String { Server.mainAPI.replacingOccurrences(of: "/api", with: "") }

    static func token() async throws -> String {
        guard let user = Auth.auth().currentUser else { throw ApiError(code: "unauthenticated") }
        // لو تعلّق جلب المفتاح: ما ننتظر للأبد (الزر يقعد غير مفعّل بدون رسالة)
        // (مجموعة المهام تنتظر كل مهامها، فنستخدم continuation: أول واحد يوصل يكسب)
        final class Once: @unchecked Sendable { let lock = NSLock(); var done = false
            func take() -> Bool { lock.lock(); defer { lock.unlock() }; if done { return false }; done = true; return true } }
        let once = Once()
        return try await withCheckedThrowingContinuation { (c: CheckedContinuation<String, Error>) in
            user.getIDTokenForcingRefresh(false) { token, error in
                guard once.take() else { return }
                if let token { c.resume(returning: token) } else { c.resume(throwing: error ?? ApiError(code: "unauthenticated")) }
            }
            DispatchQueue.global().asyncAfter(deadline: .now() + 20) { if once.take() { c.resume(throwing: ApiError(code: "network")) } }
        }
    }

    /// طلب POST بتوكن المستخدم الحالي
    @discardableResult
    static func post(_ path: String, _ body: JSON = [:]) async throws -> JSON {
        try await send(path, body: body, token: try await token())
    }

    /// طلب بلا تسجيل دخول (مثل فحص توفر اسم المستخدم)
    @discardableResult
    static func postPublic(_ path: String, _ body: JSON = [:]) async throws -> JSON {
        try await send(path, body: body, token: nil)
    }

    static func get(_ path: String) async throws -> JSON {
        var req = URLRequest(url: URL(string: base + path)!)
        req.setValue("Bearer \(try await token())", forHTTPHeaderField: "Authorization")
        return try await execute(req)
    }

    /// ملف (صورة) بتوكن المستخدم: nil لو ما انجاب
    static func bytes(_ path: String) async -> Data? {
        guard var req = URL(string: base + path).map({ URLRequest(url: $0) }), let t = try? await token() else { return nil }
        req.setValue("Bearer \(t)", forHTTPHeaderField: "Authorization")
        guard let (data, res) = try? await URLSession.shared.data(for: req), (res as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return data
    }

    private static func send(_ path: String, body: JSON, token: String?) async throws -> JSON {
        var req = URLRequest(url: URL(string: base + path)!)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if let token { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        return try await execute(req)
    }

    /// نسخة التطبيق: الخادم العام يفتح الأشياء الجديدة (الألعاب الجديدة والبطولات) لهالنسخة وما بعدها بس
    static let appGen = "4"

    private static func execute(_ req0: URLRequest) async throws -> JSON {
        var req = req0
        req.setValue(appGen, forHTTPHeaderField: "X-App-Gen")
        let data: Data, res: URLResponse
        let host = Server.mainAPI
        do { (data, res) = try await URLSession.shared.data(for: req) } catch {
            // العنوان محجوب في بلد اللاعب (الطلب ما وصل الخادم): نتحول للعنوان الثاني ونعيد الطلب مرة
            let blocked: [URLError.Code] = [.cannotFindHost, .cannotConnectToHost, .dnsLookupFailed, .secureConnectionFailed, .serverCertificateUntrusted, .serverCertificateHasBadDate, .serverCertificateNotYetValid, .clientCertificateRejected]
            guard !Server.staging, let u = req.url?.absoluteString, u.hasPrefix(host), let code = (error as? URLError)?.code, blocked.contains(code),
                  await Server.failover(from: host), let again = URL(string: Server.mainAPI + u.dropFirst(host.count)) else { throw ApiError(code: "network") }
            req.url = again
            do { (data, res) = try await URLSession.shared.data(for: req) } catch { throw ApiError(code: "network") }
        }
        let json = (try? JSONSerialization.jsonObject(with: data)) as? JSON ?? [:]
        let status = (res as? HTTPURLResponse)?.statusCode ?? 0
        if !(200..<300).contains(status) { throw ApiError(code: json["error"] as? String ?? "http-\(status)", message: json["message"] as? String ?? "") }
        return json
    }

    static func wsURL(_ path: String, token: String) -> URL {
        let t = token.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? token
        return URL(string: base.replacingOccurrences(of: "https", with: "wss") + path + "?token=" + t + "&gen=" + appGen)!
    }
}

// ───── مساعدات JSON ─────
extension Dictionary where Key == String, Value == Any {
    func str(_ k: String, _ def: String = "") -> String { self[k] as? String ?? def }
    func strOrNil(_ k: String) -> String? { self[k] as? String }
    func int(_ k: String, _ def: Int = 0) -> Int { (self[k] as? NSNumber)?.intValue ?? def }
    func intOrNil(_ k: String) -> Int? { (self[k] as? NSNumber)?.intValue }
    func bool(_ k: String) -> Bool { (self[k] as? NSNumber)?.boolValue ?? false }
    func obj(_ k: String) -> JSON? { self[k] as? JSON }
    func arr(_ k: String) -> [Any] { self[k] as? [Any] ?? [] }
    func objs(_ k: String) -> [JSON] { arr(k).compactMap { $0 as? JSON } }
    func ints(_ k: String) -> [Int] { arr(k).map { ($0 as? NSNumber)?.intValue ?? 0 } }
    func strs(_ k: String) -> [String] { arr(k).map { $0 as? String ?? "" } }
}
