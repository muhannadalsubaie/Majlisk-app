import Foundation
import SwiftUI

/// الخادم الأساسي (مع الناس) أو الخادم التجريبي السري (للتجارب).
/// زر التحويل يطلع بس للحسابات اللي يسمح لها الخادم (/me/features ← staging).
/// في التجريبي: نفس الحساب، بس طاولاتك وحالة اتصالك وأصدقاؤك فيه منفصلة تماماً، وما يشوفها أحد في الأساسي
/// (تطلع عندهم «غير متصل»). العملات ما تنخصم ولا تنضاف، والإشعارات مطفية، والشراء مقفل.
enum Server {
    static let mainAPI = "https://majlisk-api.majlisk.workers.dev/api"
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
