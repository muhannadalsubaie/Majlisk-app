import Security
import UIKit

/**
 * إعلانات VoiceOver (رجعنا لطريقة ما قبل ثنائي اللغة): كل إعلان جملة وحدة بدون تعليم لغة في العربي (والإنجليزي والفرنسي بلغتها)،
 * وVoiceOver يقرأ كل شي بصوته العربي. أحداث اللعب تُصفّ وتُقرأ بالترتيب، وردود الإيماءات تُقرأ فوراً.
 * والإضافة الوحيدة: اللي يوصل وأنت برا التطبيق ما يتجمع (ما يعيد لك كل اللي صار لما ترجع).
 */
enum Announcer {
    static var readerOn: Bool { UIAccessibility.isVoiceOverRunning }

    /**
     * طابورنا (مثل الأندرويد): VoiceOver يقطع الإعلان اللي يقرؤه لما يجيه إعلان جديد،
     * فنرسل كل إعلان بعد ما يخلص اللي قبله (VoiceOver يبلغنا لما يخلص).
     * لو انقطع (تنقلت بين العناصر) ما نعيده: حركتك أهم، واللي فاتك تسمعه بالإيماءات.
     */
    private static var queue: [String] = []
    private static var current: String?
    private static var busyUntil = Date.distantPast
    private static var observers: [NSObjectProtocol] = []
    private static var paused = false
    /// وقت تقريبي لقراءة النص (احتياط لو ما وصل بلاغ الانتهاء)
    private static func readTime(_ text: String) -> TimeInterval { 0.5 + Double(text.count) * 0.06 }

    private static func listen() {
        guard observers.isEmpty else { return }
        let c = NotificationCenter.default
        observers.append(c.addObserver(forName: UIAccessibility.announcementDidFinishNotification, object: nil, queue: .main) { n in
            let text = n.userInfo?[UIAccessibility.announcementStringValueUserInfoKey] as? String
            guard let cur = current, text == cur else { return }
            // خلص أو انقطع (VoiceOver قرأ شي ثاني فوقه، مثل انتقالك بين أوراقك): ما نعيده، ونكمل اللي بعده
            current = nil
            busyUntil = .distantPast
            pump()
        })
        // طلعت من التطبيق: ينمسح الطابور وما يتجمع شي، ولما ترجع تبدأ القراءة من لحظة رجوعك
        observers.append(c.addObserver(forName: UIApplication.willResignActiveNotification, object: nil, queue: .main) { _ in
            paused = true; queue.removeAll(); current = nil
        })
        observers.append(c.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main) { _ in
            paused = false; queue.removeAll(); current = nil
        })
    }

    /// urgent: رد إيماءة سويتها أو زر ضغطته، وورقة اللي بعدك لو وصلت بعد لعبك على طول (ما يقطعه شي)
    private static func post(_ text: String, queued: Bool, urgent: Bool = false) {
        current = text
        busyUntil = Date().addingTimeInterval(readTime(text))
        var attrs: [NSAttributedString.Key: Any] = [.accessibilitySpeechQueueAnnouncement: queued]
        // iOS 17 وأحدث: أولوية آبل الرسمية فوق طابورنا. العاجل (رد شي ضغطته أو إيماءة سويتها) ما يقطعه شي،
        // وإعلانات اللعب عادية: تنقطع أول ما تتنقل بين العناصر
        if #available(iOS 17.0, *) {
            attrs[.accessibilitySpeechAnnouncementPriority] = urgent ? UIAccessibilityPriority.high : UIAccessibilityPriority.default
        }
        // الإنجليزي والفرنسي: كل قطعة بلغتها (العربي يبقى بدون تعليم مثل قبل)
        let s = spokenAttributed(text, attrs)
        UIAccessibility.post(notification: .announcement, argument: s)
        // احتياط: لو ما وصل بلاغ الانتهاء نكمل بعد الوقت التقريبي
        let mine = text
        DispatchQueue.main.asyncAfter(deadline: .now() + readTime(text) + 0.6) {
            if current == mine { current = nil; pump() }
        }
    }

    private static func pump() {
        listen()
        guard current == nil, Date() >= busyUntil, !queue.isEmpty else { return }
        // بدون علامة طابور VoiceOver: طابورنا ينتظر اللي قبله يخلص أصلاً، وعلامة VoiceOver كانت تحبس الإعلان
        // لين يجي اللي بعده (مثل أوراق الأكلة الأخيرة التلقائية: ما تنقرأ إلا مع بداية الجولة الجاية)
        post(queue.removeFirst(), queued: false)
    }

    /// يُقرأ بعد ما يخلص اللي قبله (ما يقطعه)
    static func announce(_ text0: String) {
        guard !text0.isEmpty else { return }
        let text = tr(text0)
        DispatchQueue.main.async {
            guard !paused, UIApplication.shared.applicationState == .active else { return }
            queue.append(text)
            pump()
        }
    }

    /// ننقل مؤشر VoiceOver بعد حركتك: إعلان حركتك القادم يقطع قراءة العنصر المنقول إليه
    private static var interruptUntil = Date.distantPast

    /// بعد ما تلعب وينتقل المؤشر لـ«أوراقك»: أول إعلان يجي بعدها (ورقة اللاعب اللي بعدك) يقطع القراءة على طول،
    /// حتى لو تأخر اللاعب (كانت المهلة ٣ ثواني بس فيروح الإعلان بالطابور ورا قراءة المؤشر)
    static func interruptNextEvents() { interruptUntil = Date().addingTimeInterval(30); playedAt = Date() }
    /// وقت ما لعبت: ورقة اللي بعدك لو وصلت خلال ثانيتين تكون عاجلة (المؤشر ينتقل لحاله بهالوقت فما يقطعها)،
    /// وبعدها عادية (لو تنقلت أنت بين أوراقك تنقطع وما ترجع)
    private static var playedAt = Date.distantPast
    private static var cutUrgent: Bool { Date().timeIntervalSince(playedAt) < 2 }

    /// قائمة الطاولة مفتوحة (الإعدادات، الأصدقاء…): إعلانات اللعب تسكت لين ترجع لصفحة اللعبة،
    /// وأول ما تنفتح يروح اللي كان ينتظر منها في الطابور
    static var gameMuted = false {
        didSet { if gameMuted { DispatchQueue.main.async { queue.removeAll() } } }
    }

    /// إعلان من اللعب نفسه (دورك، الوقت…): ما يُقرأ والقائمة مفتوحة
    static func announceGame(_ text: String) { if !gameMuted { announce(text) } }

    /// إعلانات اللعب: تنتظر بعضها، إلا بعد نقل المؤشر بحركتك فتقطع قراءة العنصر الجديد
    static func announceEvent(_ text: String, urgent: Bool = false) {
        DispatchQueue.main.async {
            guard !gameMuted else { return }
            if Date() < interruptUntil { interruptUntil = .distantPast; cutIn(tr(text)) } else { announce(text) }
        }
    }

    /**
     * أحداث حركة وحدة. القصيرة تنقرأ جملة وحدة (بدون فواصل بينها)، والطويلة (مثل «سوا» وأوراق الكل)
     * كل حدث لحاله بالطابور: لو انقطعت القراءة (تنقلت بين العناصر) ما ينعاد، ويكمل اللي بعده
     */
    static func announceEvents(_ events0: [String]) {
        let events = events0.filter { !$0.isEmpty }
        guard !events.isEmpty else { return }
        let joined = events.joined(separator: "، ")
        let parts = events.count > 1 && joined.count > 140 ? events.map { tr($0) } : [tr(joined)]
        DispatchQueue.main.async {
            guard !paused, !gameMuted, UIApplication.shared.applicationState == .active else { return }
            listen()
            if Date() < interruptUntil {
                interruptUntil = .distantPast
                queue = Array(parts.dropFirst())
                // يقطع قراءة المؤشر: عاجل لو وصل بعد لعبك على طول، وإلا عادي (تنقلك بين أوراقك يقطعه وما يرجع)
                post(parts[0], queued: false, urgent: cutUrgent)
            } else {
                queue.append(contentsOf: parts)
                pump()
            }
        }
    }

    /// يُقرأ الآن (ردّ إيماءة أو زر قراءة سريعة): يقطع القديم، واللي ينتظر في الطابور قديم فينمسح
    static func announceNow(_ text0: String) {
        guard !text0.isEmpty else { return }
        let text = tr(text0)
        DispatchQueue.main.async {
            guard !paused else { return }
            listen()
            queue.removeAll()
            post(text, queued: false, urgent: true)
        }
    }

    /// حدث لعب يقطع اللي ينقرأ الحين (بعد حركتك): عاجل لو وصل بعد لعبك على طول، وإلا عادي
    private static func cutIn(_ text: String) {
        guard !paused else { return }
        listen()
        queue.removeAll()
        post(text, queued: false, urgent: cutUrgent)
    }

    /// القراءة بالسحب: نفس «يُقرأ الآن»
    static func announceCut(_ text0: String) { announceNow(text0) }
}

enum SwipeDir { case left, right, up, down }

/// إيماءات القراءة السريعة: شاشة الطاولة تسجّل ما تقرؤه لكل اتجاه
final class Gestures {
    static let shared = Gestures()
    var handler: ((SwipeDir) -> Bool)?
    /// صاحب المعالج الحالي (اللعبة المعروضة): لما تختفي لوحتها ينمسح، فما تنقرأ لعبة سابقة أبداً
    private var owner: String?
    func fire(_ dir: SwipeDir) -> Bool { handler?(dir) ?? false }
    func set(_ id: String, _ h: @escaping (SwipeDir) -> Bool) { owner = id; handler = h }
    func clear(_ id: String) { if owner == id { owner = nil; handler = nil } }
    /// شاشة فوق الطاولة : تاخذ الإيماءات، ولما تقفل ترجع إيماءات الطاولة اللي تحتها
    private var saved: (String?, ((SwipeDir) -> Bool)?)?
    func push(_ id: String, _ h: @escaping (SwipeDir) -> Bool) {
        if owner != id { saved = (owner, handler) }
        owner = id; handler = h
    }
    func pop(_ id: String) {
        guard owner == id else { return }
        owner = saved?.0; handler = saved?.1; saved = nil
    }
}

/// إعدادات الجهاز (كتم الأصوات، نغمة الدور)
enum Prefs {
    static var muted: Bool {
        get { UserDefaults.standard.bool(forKey: "muted") }
        set { UserDefaults.standard.set(newValue, forKey: "muted") }
    }
    /// مجموعات الأصوات (الإعدادات): كل مجموعة تشتغل وتطفى لحالها، ولها مستواها (يبدأ من مستوى المؤثرات القديم)
    static func soundOn(_ g: SoundGroup) -> Bool { UserDefaults.standard.object(forKey: "snd_\(g.rawValue)_on") as? Bool ?? true }
    static func setSoundOn(_ g: SoundGroup, _ on: Bool) { UserDefaults.standard.set(on, forKey: "snd_\(g.rawValue)_on") }
    static func soundVolume(_ g: SoundGroup) -> Int { UserDefaults.standard.object(forKey: "snd_\(g.rawValue)_vol") as? Int ?? effectsVolume }
    static func setSoundVolume(_ g: SoundGroup, _ v: Int) { UserDefaults.standard.set(min(100, max(0, v)), forKey: "snd_\(g.rawValue)_vol") }
    /// مستوى صوت المؤثرات من 0 إلى 100 (70 = المستوى الأصلي، وفوقه مجال 30% للرفع)
    static var effectsVolume: Int {
        get { UserDefaults.standard.object(forKey: "effectsVolume") as? Int ?? 70 }
        set { UserDefaults.standard.set(min(100, max(0, newValue)), forKey: "effectsVolume") }
    }
    /// سرعة الروبوتات: slow / mid / fast
    static var botPace: String {
        get { UserDefaults.standard.string(forKey: "botPace") ?? "mid" }
        set { UserDefaults.standard.set(newValue, forKey: "botPace") }
    }
    /// الدردشة الكتابية: read / silent / off
    static var chatMode: String {
        get { UserDefaults.standard.string(forKey: "chatMode") ?? "read" }
        set { UserDefaults.standard.set(newValue, forKey: "chatMode") }
    }
    /// آخر طاولة كنت فيها ووقت آخر نبضة؛ لو أُغلق التطبيق ورجعت خلال دقيقة ترجع لها
    static var lastTable: String? {
        get { UserDefaults.standard.string(forKey: "lastTable") }
        set { UserDefaults.standard.set(newValue, forKey: "lastTable") }
    }
    static var lastTableAt: Double {
        get { UserDefaults.standard.double(forKey: "lastTableAt") }
        set { UserDefaults.standard.set(newValue, forKey: "lastTableAt") }
    }
    /// رقم هالجوال (ثابت): الحساب يكون مسجل في جوال واحد بس
    /** رقم الجهاز الثابت (محفوظ في Keychain فيبقى لو حذف التطبيق ونزّله): لحظر المطوّر على مستوى الجوال */
    static var hwId: String {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: "majlisk", kSecAttrAccount as String: "hw",
                                kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var out: CFTypeRef?
        if SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let d = out as? Data, let s = String(data: d, encoding: .utf8), !s.isEmpty { return s }
        let s = UUID().uuidString
        let add: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: "majlisk", kSecAttrAccount as String: "hw",
                                  kSecValueData as String: Data(s.utf8), kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlock]
        SecItemAdd(add as CFDictionary, nil)
        return s
    }
    static var deviceId: String {
        if let d = UserDefaults.standard.string(forKey: "deviceId") { return d }
        let d = UUID().uuidString
        UserDefaults.standard.set(d, forKey: "deviceId")
        return d
    }
    /// نافذة عرض الباقة الاحترافية: آخر مرة طلعت (ما ترجع قبل يومين)
    static var offerShownAt: Double {
        get { UserDefaults.standard.double(forKey: "offerShownAt") }
        set { UserDefaults.standard.set(newValue, forKey: "offerShownAt") }
    }
    /// هدية دُفعت وما تأكد تسليمها: اسم المستلم (يُكمل تسليمها عند الفتح التالي)
    static var pendingGiftTo: String? {
        get { UserDefaults.standard.string(forKey: "pendingGiftTo") }
        set { UserDefaults.standard.set(newValue, forKey: "pendingGiftTo") }
    }
    /// الحساب اللي سجّل هالجوال نفسه جواله عند الخادم (عشان ما نعيدها كل ما فتحت التطبيق)
    static var claimedUid: String? {
        get { UserDefaults.standard.string(forKey: "claimedUid") }
        set { UserDefaults.standard.set(newValue, forKey: "claimedUid") }
    }
}
