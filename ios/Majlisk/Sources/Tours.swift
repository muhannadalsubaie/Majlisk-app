import Foundation

struct TourNotice: Identifiable, Equatable { let id: String; let text: String }
/// نافذة اختيار الشريك (list: تبدأ على قائمة المتاحين)
struct PickTarget: Identifiable, Equatable { let id: String; let list: Bool }
struct PartnerReq: Identifiable, Equatable { let id: String; let from: String; let text: String }

/// البطولات (السيرفر التجريبي بس لين تنعتمد)
@MainActor
final class Tours: ObservableObject {
    static let shared = Tours()
    /// يزيد كل ما وصل تحديث لبطولة: الصفحة المفتوحة تتحدث على طول
    @Published var bump = 0
    /// بطولة عامة جديدة (من المطور): تطلع فوق الشاشة مرة
    @Published var openNotice: TourNotice?
    /// فتح صفحة بطولة من أي مكان (دعوة أو إشعار)
    @Published var openId: String?
    /// طاولة مباراتك في البطولة انفتحت: التطبيق ينقلك لمقعدك على طول
    @Published var seat: String?
    /// الفورية: خلصت مباراتك، تنتقل لصفحة البطولة (تتفرج)
    @Published var watchGo: String?
    /// الفورية: خلصت مباراتك، ترجع لغرفة الانتظار بعد شوي
    @Published var roomLater: String?
    /// البطولة العامة: طاولة المباراة اللي خلصت. ينتقل بس لو هو لسا فيها (ما نسحبه من طاولة ثانية)
    var roomFrom = ""
    /// الطاولة المفتوحة الحين
    weak var here: TableConnection?
    /// جالس الحين يلعب في طاولة عادية (مو طاولة بطولة ولا غرفة انتظار)
    var elsewhere: Bool { guard let v = here?.view else { return false }; return v.tour == nil && v.wait == nil }
    /// يلعب الحين مباراة بطولة ما خلصت
    var inMatch: Bool { guard let t = here?.view?.tour else { return false }; return t.player && !t.done }
    /// البطولة سحبته: يطلع من طاولته العادية ومكانه يفضى على طول
    func leaveHere() { if elsewhere { here?.send("leave") } }
    /// طاولة ← بطولتها (من أحداث البطولة): لو انقفلت قبل ما توصل حالتها نعرف وين نرجعه. فاضي = للرئيسية
    var tableTour: [String: String] = [:]
    /// انقفلت طاولة بطولة: غرفة الانتظار لو البطولة الفورية شغالة، وإلا nil (للرئيسية)
    func roomOf(_ tour: String) async -> String? {
        guard !tour.isEmpty, let r = try? await Api.post("/tours/room", ["id": tour]), let id = r.strOrNil("table"), !id.isEmpty else { return nil }
        tableTour[id] = ""
        return id
    }
    /// غرفة انتظار البطولة: التطبيق يدخلها على طول
    @Published var room: String?
    /// اختيار الشركاء: نافذة «عندي شريك / ما عندي شريك»
    @Published var pickFor: PickTarget?
    /// طلب شراكة وصلك: نافذة موافق / رفض
    @Published var partnerReq: PartnerReq?

    /// بعد القبول (أو الإنشاء وأنت مشارك): اختيار الشريك، أو غرفة الانتظار على طول
    func afterJoin(_ id: String, _ r: JSON) {
        if r.bool("pick") { pickFor = PickTarget(id: id, list: false) }
        else if !r.str("wait").isEmpty { room = r.str("wait") }
    }

    nonisolated static let kinds: [(String, String)] = [
        ("baloot", "بلوت"), ("tarneeb", "طرنيب"), ("trix", "تركس"), ("domino", "دومينو"), ("jackaroo", "جاكارو"),
        ("ludo", "لودو"), ("chess", "شطرنج"), ("lono", "لونو"), ("n99", "٩٩ مجلسك"), ("farkle", "فاركل"), ("scopa", "سكوبا"),
    ]
    nonisolated static let teamKinds: Set<String> = ["baloot", "tarneeb", "trix", "domino", "jackaroo", "ludo", "lono", "n99", "farkle", "scopa"]
    nonisolated static let soloKinds: Set<String> = ["domino", "jackaroo", "ludo", "chess", "lono", "n99", "farkle", "scopa"]

    /// وضع العرض (الصور): بطولات ثابتة بدل الخادم
    nonisolated(unsafe) static var demo: [JSON]?
    static func list() async throws -> [JSON] { if let demo { return demo }; return try await Api.post("/tours/public").objs("tours") }
    static func get(_ id: String) async throws -> JSON { try await Api.post("/tours/get", ["id": id]).obj("tour") ?? [:] }
    /// كم سوى هالشهر، والبطولة الجاية بكم (المجانية ثم بعملات لين الحد)
    struct Quota {
        let unlimited: Bool, free: Int, left: Int, price: Int, cap: Int
        var full: Bool { !unlimited && left <= 0 }
        /// الكلام اللي على الزر: السعر يطلع بعد ما تخلص المجانية (حتى للمشترك)
        func button(_ text: String) -> String { full ? "وصلت الحد: \(cap) بطولات هذا الشهر" : !unlimited && price > 0 ? "\(text)، \(price) عملة" : text }
        var note: String {
            unlimited ? "بطولاتك هذا الشهر بلا حد" : full ? "وصلت الحد: \(cap) بطولات هذا الشهر"
                : price > 0 ? "خلصت المجانية. باقي لك \(left) من \(cap) بطولات هذا الشهر، كل وحدة بـ\(price) عملة"
                : "باقي لك \(free) بطولات مجانية هذا الشهر"
        }
    }
    @Published var quota: Quota?
    static func loadQuota() async {
        guard let q = try? await Api.post("/tours/quota") else { return }
        let free = q["free"] == nil ? max(0, q.int("max") - q.int("made")) : q.int("free")
        shared.quota = Quota(unlimited: q.bool("unlimited"), free: free, left: q["left"] == nil ? free : q.int("left"), price: q.int("price"), cap: q["cap"] == nil ? 3 : q.int("cap"))
    }
    @discardableResult
    static func act(_ path: String, _ id: String, _ extra: JSON = [:]) async throws -> JSON {
        let r = try await Api.post("/tours/\(path)", extra.merging(["id": id]) { a, _ in a })
        shared.bump += 1
        return r
    }

    nonisolated static func error(_ e: Error) -> String {
        guard let err = e as? ApiError else { return "حدث خطأ، حاول مرة أخرى" }
        if !err.message.isEmpty { return err.message }
        // أخطاء البطولة ترجع بالعربي من السيرفر
        if err.code.unicodeScalars.contains(where: { (0x0600...0x06FF).contains($0.value) }) { return err.code }
        switch err.code {
        case "pro-only": return "إنشاء البطولات للمشتركين في الباقة"
        case "tour-quota": return "وصلت حد البطولات هذا الشهر"
        case "tour-price": return "السعر تغيّر، شوف الزر واضغطه مرة ثانية"
        case "not-enough-coins": return "رصيدك من العملات لا يكفي"
        case "busy": return "لحظة، حاول مرة ثانية"
        case "forbidden": return "هذا للمطور بس"
        case "network": return "تأكد من اتصالك بالإنترنت"
        case "no-username": return "اختر اسم مستخدم أول"
        case "not-found": return "البطولة ما عادت موجودة"
        default: return "حدث خطأ، حاول مرة أخرى"
        }
    }

    // ───── الأوقات بتوقيت السعودية ─────
    nonisolated private static func fmt(_ p: String) -> DateFormatter {
        let f = DateFormatter(); f.locale = I18n.dateLocale; f.timeZone = TimeZone(identifier: "Asia/Riyadh"); f.dateFormat = p; return f
    }
    nonisolated private static func dayKey(_ t: Double) -> String { fmt("yyyyMMdd").string(from: Date(timeIntervalSince1970: t / 1000)) }

    /// «اليوم ٩:٠٠ م» / «بكرة ١٠:٣٠ م» / «الخميس ٢٠ ديسمبر ٩:٠٠ م»
    nonisolated static func whenText(_ t: Double) -> String {
        guard t > 0 else { return "" }
        let now = Date().timeIntervalSince1970 * 1000
        let d = Date(timeIntervalSince1970: t / 1000)
        let time = fmt("h:mm a").string(from: d)
        let day: String
        switch dayKey(t) {
        case dayKey(now): day = "اليوم"
        case dayKey(now + 86_400_000): day = "بكرة"
        default: day = fmt("EEEE d MMMM").string(from: d)
        }
        return "\(day) \(time)"
    }

    /// «بعد ساعتين و١٠ دقايق»
    nonisolated static func leftText(_ ms: Double) -> String {
        if ms <= 0 { return "الحين" }
        let m = Int((ms + 59_999) / 60_000)
        let d = m / 1440, h = (m % 1440) / 60, mm = m % 60
        var parts: [String] = []
        if d > 0 { parts.append(d == 1 ? "يوم" : "\(d) أيام") }
        if h > 0 { parts.append(h == 1 ? "ساعة" : "\(h) ساعات") }
        if mm > 0 && d == 0 { parts.append(mm == 1 ? "دقيقة" : "\(mm) دقايق") }
        return "بعد " + parts.joined(separator: " و")
    }

    nonisolated static func formatName(_ f: String) -> String {
        switch f { case "league": return "دوري"; case "groups": return "مجموعات ثم خروج المغلوب"; default: return "خروج المغلوب" }
    }
}

extension Dictionary where Key == String, Value == Any {
    /// رقم كبير (وقت بالملي ثانية)
    func num(_ k: String) -> Double { (self[k] as? NSNumber)?.doubleValue ?? 0 }
}
