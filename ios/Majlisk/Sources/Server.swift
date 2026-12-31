import Foundation
import SwiftUI

/// الخادم الأساسي (مع الناس) أو الخادم التجريبي السري (للتجارب).
/// زر التحويل يطلع بس للحسابات اللي يسمح لها الخادم (/me/features ← staging).
/// في التجريبي: نفس الحساب، بس طاولاتك وحالة اتصالك وأصدقاؤك فيه منفصلة تماماً، وما يشوفها أحد في الأساسي
/// (تطلع عندهم «غير متصل»). العملات ما تنخصم ولا تنضاف، والإشعارات مطفية، والشراء مقفل.
enum Server {
    /// عنوانين لنفس الخادم: دومين مجلسك أول، والعنوان القديم احتياط (workers.dev محجوب في بعض الدول)
    static let hosts = ["https://majlisk.app/api", "https://majlisk-api.majlisk.workers.dev/api"]
    private final class Pick: @unchecked Sendable { let lock = NSLock(); var alt = false
        var value: Bool { lock.lock(); defer { lock.unlock() }; return alt }
        func flip(from was: Bool) { lock.lock(); if alt == was { alt.toggle() }; lock.unlock() } }
    private static let pick = Pick()
    static var mainAPI: String { hosts[pick.value ? 1 : 0] }

    /// يوصل للعنوان؟ أي رد من الخادم (حتى «مو موجود») يعني يوصل. ما يقرا من القاعدة
    static func reach(_ host: String) async -> Bool {
        let req = URLRequest(url: URL(string: host + "/ping")!, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 6)
        do { _ = try await URLSession.shared.data(for: req); return true } catch { return false }
    }

    /// العنوان اللي فشل ما يوصل: نجرب الثاني ونتحول له لو وصل. يرجع true لو صار العنوان الحالي غير اللي فشل
    static func failover(from failed: String) async -> Bool {
        if failed != mainAPI { return true }
        let was = pick.value
        guard await reach(hosts[was ? 0 : 1]) else { return false }
        pick.flip(from: was)
        return true
    }

    /// اتصال مباشر انقطع قبل ما يوصله شي: لو العنوان الحالي ما يوصل والثاني يوصل، المحاولة الجاية تروح للثاني
    static func recheck() async {
        guard !staging else { return }
        let cur = mainAPI
        if await !reach(cur) { _ = await failover(from: cur) }
    }
    static let stagingAPI = "https://majlisk-api-staging.majlisk.workers.dev/api"
    private static let key = "server.staging"

    static var staging: Bool { UserDefaults.standard.bool(forKey: key) }

    /// التحويل: نقفل كل الاتصالات (المركز، المتصلين، الصوت) ونفتحها على الخادم الثاني
    @MainActor static func use(staging on: Bool) {
        guard on != staging else { return }
        UserDefaults.standard.set(on, forKey: key)
        ServerState.shared.staging = on
        Voice.shared.leave(quiet: true)
        Prefs.lastTable = nil
        Hub.shared.stop()
        Hub.shared.start()
        Features.shared.refresh()
        Announcer.announce(on ? "تحولت للخادم التجريبي. ما أحد في الخادم الأساسي يشوفك" : "رجعت للخادم الأساسي")
    }
}

/// للواجهة: الشريط اللي يبين إنك في التجريبي، وزر التحويل في الإعدادات
final class ServerState: ObservableObject {
    static let shared = ServerState()
    @Published var staging = Server.staging
}

/// شريط صغير فوق الشاشة طول ما أنت في الخادم التجريبي (ما ينلمس، وقارئ الشاشة يعرفه من إعلان التحويل والإعدادات)
struct StagingBadge: View {
    @ObservedObject private var server = ServerState.shared
    var body: some View {
        if server.staging {
            Text(tr("🧪 الخادم التجريبي"))
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(.black)
                .padding(.horizontal, 10).padding(.vertical, 3)
                .background(Color.orange.opacity(0.9))
                .clipShape(Capsule())
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }
}
