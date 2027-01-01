import UIKit
import SwiftUI
import FirebaseCore
import FirebaseMessaging
import GoogleSignIn

@main
class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        FirebaseApp.configure()
        Push.shared.configure()
        Sounds.shared.preload()
        // نغمة الفتح ما تنعزف هنا: الآيفون يشغّل التطبيق أحياناً في الخلفية (وقت الشحن، إشعار، تحميل مسبق)
        // بدون ما يفتحه أحد، فكانت تطلع والتطبيق مقفل. تنعزف أول مرة تظهر الشاشة فعلاً (sceneDidBecomeActive)
        return true
    }

    /// رمز Apple للإشعارات: نسلّمه لـ Firebase بنفسنا (بدل الربط التلقائي)، ونرسل رمز الجهاز للخادم
    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Messaging.messaging().apnsToken = deviceToken
        Push.shared.refreshToken()
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        print("push register failed: \(error)")
    }

    func application(_ application: UIApplication, configurationForConnecting connectingSceneSession: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let config = UISceneConfiguration(name: "Default Configuration", sessionRole: connectingSceneSession.role)
        config.delegateClass = SceneDelegate.self
        return config
    }
}

/// إيماءات القراءة السريعة: مع VoiceOver، السحب بثلاث أصابع يصل للتطبيق كطلب تمرير (accessibilityScroll)
/// حين لا يكون في الشاشة ما يُمرَّر في ذلك الاتجاه. النافذة آخر من يستلمه، فنحوّله لحدث تقرؤه الطاولة.
/// اتجاه الحدث = اتجاه حركة الأصابع: left = من اليمين لليسار، right = من اليسار لليمين، up = من تحت لفوق.
final class MajliskWindow: UIWindow {
    override func accessibilityScroll(_ direction: UIAccessibilityScrollDirection) -> Bool {
        let dir: SwipeDir
        switch direction {
        case .left: dir = .left
        case .right: dir = .right
        case .up: dir = .up
        case .down: dir = .down
        default: return false
        }
        // فيه قائمة أو نافذة مفتوحة فوق الطاولة (القائمة، اللاعبون، الأصدقاء...): إيماءات اللعبة واقفة
        if rootViewController?.presentedViewController != nil { return false }
        return Gestures.shared.fire(dir)
    }

    /// إيماءة الرجوع (حرف Z بإصبعين) وصلت للنافذة وما تعامل معها أحد: تضغط زر «رجوع» الظاهر.
    /// لو فيه نافذة مفتوحة فوق (ورقة سفلية…) نخلي النظام يقفلها مثل العادة
    override func accessibilityPerformEscape() -> Bool {
        if rootViewController?.presentedViewController != nil { return super.accessibilityPerformEscape() }
        return BackGesture.perform() || super.accessibilityPerformEscape()
    }
}

class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let window = MajliskWindow(windowScene: windowScene)
        // اتجاه الشاشة من لغة التطبيق (مو لغة الجهاز): العربي من اليمين، والإنجليزي والفرنسي من اليسار
        let root = SchemeRoot { LangRoot { RootOrDemo() } }
        let host = UIHostingController(rootView: root)
        host.view.backgroundColor = UIColor(Palette.green900)
        // الآيباد: نفس تصميم الآيفون مكبّر يملأ الشاشة (بدل ما تتمدد الصفحات بالعرض وتصغر الطاولة والأوراق)
        window.rootViewController = UIDevice.current.userInterfaceIdiom == .pad ? PadZoomController(host) : host
        window.makeKeyAndVisible()
        self.window = window
    }

    func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
        for ctx in URLContexts { _ = GIDSignIn.sharedInstance.handle(ctx.url) }
    }

    /// أول ظهور فعلي للتطبيق قدام المستخدم: نغمة الفتح مرة وحدة
    func sceneDidBecomeActive(_ scene: UIScene) {
        // (ما نشيك applicationState: وقت هالنداء أول مرة يكون لسا inactive فكانت النغمة ما تنعزف أبداً)
        Sounds.shared.appOpen()
    }

    func sceneDidEnterBackground(_ scene: UIScene) { Sounds.shared.endOpening() }

    func sceneWillEnterForeground(_ scene: UIScene) {
        NotificationCenter.default.post(name: .appForeground, object: nil)
    }
}

extension Notification.Name {
    static let appForeground = Notification.Name("majlisk.foreground")
}

/// الآيباد: يعرض التطبيق بمقاس آيفون كبير (طوله 956 نقطة) مكبّراً ليملأ الشاشة.
/// الرسم بدقة الشاشة المكبّرة (فالخطوط والصور واضحة)، والحواف الآمنة والكيبورد محسوبة بنفس التكبير.
/// النوافذ المنبثقة (sheet) تطلع بشكل الآيباد العادي.
enum ScreenZoom {
    /// تكبير الآيباد (1 في الآيفون)
    static var scale: CGFloat = 1
    static func fit(_ size: CGSize) -> CGFloat { max(1, min(size.width / 440, size.height / 956)) }
}

/// مقاس الشاشة كما تشوفه الصفحات (في الآيباد: بعد التكبير)
var logicalScreen: CGSize {
    let b = UIScreen.main.bounds.size
    return CGSize(width: b.width / ScreenZoom.scale, height: b.height / ScreenZoom.scale)
}

final class PadZoomController: UIViewController {
    private let child: UIViewController
    init(_ child: UIViewController) {
        self.child = child
        ScreenZoom.scale = ScreenZoom.fit(UIScreen.main.bounds.size)
        super.init(nibName: nil, bundle: nil)
    }
    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = child.view.backgroundColor
        addChild(child)
        view.addSubview(child.view)
        child.didMove(toParent: self)
    }

    private var scale: CGFloat { ScreenZoom.fit(view.bounds.size) }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        let s = scale, b = view.bounds
        ScreenZoom.scale = s
        child.view.transform = .identity
        child.view.bounds = CGRect(x: 0, y: 0, width: b.width / s, height: b.height / s)
        child.view.center = CGPoint(x: b.midX, y: b.midY)
        child.view.transform = CGAffineTransform(scaleX: s, y: s)
        // الرسم بدقة أعلى بقدر التكبير: بدونها تطلع الخطوط مغبّشة
        let ds = (view.window?.screen.scale ?? UIScreen.main.scale) * s
        if child.traitCollection.displayScale != ds {
            setOverrideTraitCollection(UITraitCollection(displayScale: ds), forChild: child)
        }
        // الحواف الآمنة (الساعة فوق والمؤشر تحت) بنفس التكبير
        let want = view.safeAreaInsets, add = child.additionalSafeAreaInsets
        let natural = UIEdgeInsets(top: child.view.safeAreaInsets.top - add.top, left: child.view.safeAreaInsets.left - add.left,
                                   bottom: child.view.safeAreaInsets.bottom - add.bottom, right: child.view.safeAreaInsets.right - add.right)
        let need = UIEdgeInsets(top: max(0, want.top / s - natural.top), left: max(0, want.left / s - natural.left),
                                bottom: max(0, want.bottom / s - natural.bottom), right: max(0, want.right / s - natural.right))
        if need != add { child.additionalSafeAreaInsets = need }
    }

    override var childForStatusBarStyle: UIViewController? { child }
    override var childForStatusBarHidden: UIViewController? { child }
    override var childForHomeIndicatorAutoHidden: UIViewController? { child }
}

/// الشاشة الحالية (للإعلانات وتسجيل الدخول التي تحتاج من يعرضها)
func topViewController() -> UIViewController? {
    let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene
    var vc = scene?.windows.first(where: { $0.isKeyWindow })?.rootViewController
    while let presented = vc?.presentedViewController { vc = presented }
    return vc
}


/// الجذر: التطبيق، أو (في نسخة التطوير فقط) وضع العرض لصور المتجر:
/// -demo home|free|pro|look|<لعبة> [-demoColor N] [-demoBg N] [-demoFree]
struct RootOrDemo: View {
    var body: some View {
        #if DEBUG
        let a = ProcessInfo.processInfo.arguments
        if let i = a.firstIndex(where: { $0 == "-demo" || $0 == "-demoTable" }), i + 1 < a.count {
            DemoRoot(screen: a[i + 1], args: a)
        } else { AppRoot() }
        #else
        AppRoot()
        #endif
    }
}

#if DEBUG
/// فحص قارئ الشاشة: يكتب العناصر بنفس الترتيب اللي يعطيه التطبيق لـVoiceOver (من شجرة الوصول نفسها، مو من أماكن الرسم)
enum AXOrder {
    /// نفس السؤال اللي يسأله VoiceOver لما تلمس الشاشة: وش العنصر في هالنقطة؟ (للتطوير بس)
    private static func axHit(_ w: UIWindow, _ p: CGPoint) -> NSObject? {
        typealias F = @convention(c) (AnyObject, Selector, CGPoint, UIEvent?) -> AnyObject?
        for n in ["_accessibilityHitTest:withEvent:", "accessibilityHitTest:withEvent:"] {
            let sel = NSSelectorFromString(n)
            var v: UIView? = w.hitTest(p, with: nil) ?? w
            while let x = v {
                if x.responds(to: sel), let m = x.method(for: sel) {
                    let r = unsafeBitCast(m, to: F.self)(x, sel, x.convert(p, from: w), nil) as? NSObject
                    if let r, r.isAccessibilityElement { return r }
                }
                v = x.superview
            }
        }
        return nil
    }
    static func dump(to path: String) {
        var out: [String] = []
        var frames: [(CGRect, String)] = []
        func walk(_ o: NSObject, _ depth: Int) {
            if depth > 60 || o.accessibilityElementsHidden { return }
            if o.isAccessibilityElement {
                let f = o.accessibilityFrame
                frames.append((f, (o.accessibilityLabel ?? "").replacingOccurrences(of: "\n", with: " ")))
                out.append("\(f.minX),\(f.minY),\(f.width),\(f.height)|\((o.accessibilityLabel ?? "").replacingOccurrences(of: "\n", with: " "))")
                return
            }
            if let list = o.accessibilityElements, !list.isEmpty { for e in list { if let e = e as? NSObject { walk(e, depth + 1) } }; return }
            let n = o.accessibilityElementCount()
            if n != NSNotFound && n > 0 { for i in 0..<n { if let e = o.accessibilityElement(at: i) as? NSObject { walk(e, depth + 1) } }; return }
            if let v = o as? UIView { for s in v.subviews where !s.isHidden { walk(s, depth + 1) } }
        }
        for s in UIApplication.shared.connectedScenes { for w in (s as? UIWindowScene)?.windows ?? [] where w.isKeyWindow { walk(w, 0) } }
        // لمسة VoiceOver: العنصر اللي يرجع لطرفي كل زر تحت (يسار ويمين) ووسطه، لازم يكون هو نفسه
        for s in UIApplication.shared.connectedScenes { for w in (s as? UIWindowScene)?.windows ?? [] where w.isKeyWindow {
            for (f, l) in frames where f.width > 0 && f.minY >= 0 && f.maxY <= w.bounds.height && f.minX >= -1 && f.maxX <= w.bounds.width + 1 {
                for (n, p) in [("L", CGPoint(x: f.minX + max(2, f.width / 8), y: f.midY)), ("C", CGPoint(x: f.midX, y: f.midY)), ("R", CGPoint(x: f.maxX - max(2, f.width / 8), y: f.midY))] {
                    let hit = axHit(w, p)
                    let g = hit?.accessibilityFrame ?? .zero
                    out.append("HIT|\(n)|\(f.minX),\(f.minY),\(f.width),\(f.height)|\(g.minX),\(g.minY),\(g.width),\(g.height)|\(l)|\((hit?.accessibilityLabel ?? "nil").replacingOccurrences(of: "\n", with: " "))")
                }
            }
        } }
        try? out.joined(separator: "\n").write(toFile: path, atomically: true, encoding: .utf8)
    }
}

/// شاشة حقيقية من التطبيق بملف لاعب ثابت وحالة لعب محفوظة (Media/demo) بدل الخادم — لصور المتجر فقط
/// فحص: الملف الشخصي ينفتح فوق نافذة مفتوحة (الأصدقاء) بدون رجوع
private struct DemoProfileOver: View {
    @State private var sheet = false
    var body: some View {
        Screen { Title("الطاولة") }
            .sheet(isPresented: $sheet) { Sheet(title: "الأصدقاء") { BodyText("نافذة مفتوحة") } }
            .onAppear {
                sheet = true
                DispatchQueue.main.asyncAfter(deadline: .now() + 2) { Players.shared.show("u2", "سالم") }
            }
    }
}
struct DemoRoot: View {
    let screen: String
    @ObservedObject private var session = Session.shared

    /// طاولات ثابتة لصور قائمة الطاولات
    static let demoTables: [TableRow] = {
        let names = ["أبو فهد", "سالم", "ريم", "نواف", "خالد", "ماجد"]
        var out: [TableRow] = []
        for (k, n) in [("baloot", 6), ("jackaroo", 4), ("tarneeb", 3), ("ludo", 2), ("chess", 2), ("pool", 1)] {
            for i in 0..<n {
                var r = TableRow(id: "\(k)\(i)", ownerName: names[i], isPrivate: i == 2, players: i < 3 ? 2 + i % 2 : 4, people: 4 + i % 3, status: i < 3 ? "waiting" : "playing", kind: k, variant: "classic")
                r.seats = k == "chess" || k == "pool" ? 2 : 4
                out.append(r)
            }
        }
        return out.filter { $0.status == "waiting" } + out.filter { $0.status == "playing" }
    }()

    init(screen: String, args: [String]) {
        self.screen = screen
        if let i = args.firstIndex(of: "-axOrder"), i + 1 < args.count {
            let path = args[i + 1]
            for t in [4.0, 6.0, 8.0] { DispatchQueue.main.asyncAfter(deadline: .now() + t) { AXOrder.dump(to: path) } }
        }
        func int(_ k: String) -> Int { args.firstIndex(of: k).flatMap { $0 + 1 < args.count ? Int(args[$0 + 1]) : nil } ?? 0 }
        let free = args.contains("-demoFree")
        Session.shared.demoProfile(Profile(username: "أبو فهد", coins: 1250, loaded: true,
                                           proUntil: free ? 0 : (Date().timeIntervalSince1970 + 300 * 86400) * 1000, terms: 99))
        Online.shared.demoCount(1284)
        Features.shared.demoGames()
        UiTheme.shared.color = int("-demoColor"); UiTheme.shared.background = int("-demoBg")
        // أشكال الطاولات وتنويع المظهر لصور النشر
        let shape = int("-demoShape"), look = int("-demoLook")
        Look.shared.balootShape = shape == 0 ? 1 : shape; Look.shared.trixShape = shape
        // شكل المشترك للصور: إطار ذهبي ولون أزرق
        Players.demoBoard = true
        ProLooks.shared.map = ["u1": ProLookData(f: "gold", c: 3), "u2": ProLookData(f: "silver", c: 2), "u3": ProLookData(f: "crown", c: 5)]
        for g in Look.wideLook { Look.shared.gameShape[g] = shape }
        Look.shared.balootFelt = look % Look.felts.count; Look.shared.balootRim = look % Look.rims.count
        Look.shared.dominoFelt = look % Look.felts.count; Look.shared.dominoRim = (look + 1) % Look.rims.count
        Look.shared.dominoTile = look % Look.tiles.count; Look.shared.jkBoard = look % Look.jkBoards.count
        Look.shared.ludoDice = look % Look.dice.count; Look.shared.farkleDice = (look + 1) % Look.dice.count
        for (i, g) in Look.cardGames.enumerated() {
            Look.shared.gameFelt[g] = (look + i) % Look.felts.count
            Look.shared.gameRim[g] = (look + i) % Look.rims.count
        }
        for (i, g) in Look.bgGames.enumerated() { Look.shared.gameBg[g] = (look + i) % Look.bgs.count }
        // look-pool-N وz-pool-N: شكل البلياردو رقم N (الطاولة والعصا)
        if screen.contains("-pool-"), let n = Int(screen.suffix(1)) { Look.shared.poolTableI = n; Look.shared.poolCueI = n; Look.shared.poolShapeI = n % 4 }
        // z-projectpick: نافذة «افرش مشروعك» مفتوحة
        if screen.hasPrefix("z-projectpick") { DispatchQueue.main.asyncAfter(deadline: .now() + 2) { ProjectPick.shared.open = true } }
        // صفحة البطولات: بيانات ثابتة، والأوقات في الملف بالساعات من الآن
        if screen.hasPrefix("tours-"), let u = Bundle.main.url(forResource: "tours", withExtension: "json", subdirectory: "Media/demo"),
           let d = try? Data(contentsOf: u), let o = (try? JSONSerialization.jsonObject(with: d)) as? JSON {
            func fix(_ x: JSON) -> JSON {
                var x = x
                for k in ["next", "myNext", "startAt", "endedAt", "at", "openAt", "closeAt"] where x[k] != nil { x[k] = NSNumber(value: Date().timeIntervalSince1970 * 1000 + x.num(k) * 3_600_000) }
                if let p = x.obj("open") { x["open"] = fix(p) }
                if x["rounds"] != nil { x["rounds"] = x.objs("rounds").map(fix) }
                return x
            }
            Tours.demo = o.objs("tours").map(fix)
        }
        Look.pro = !free
        Palette.goldMode = !free
    }

    var body: some View {
        switch screen {
        case "home": GoldTabs(current: .menu, navigate: { _ in }) { GoldMenuScreen(profile: session.profile, openTable: { _ in }) { _ in } }
        case "free": MainMenuScreen(profile: session.profile) { _ in }
        case "update-must": UpdateScreen(d: .init(id: 1, must: true, text: "يجب تحديث التطبيق للمتابعة.", url: ""))
        case "update-later": UpdateScreen(d: .init(id: 1, must: false, text: "فيه تحديث جديد. حدّث التطبيق من المتجر.", url: ""))
        case "update-panel": Screen { UpdatePanel() }
        case "pro": ProScreen(profile: session.profile, onBack: {}, onGift: {})
        case "look": GoldTabs(current: .look, navigate: { _ in }) { LookScreen {} }
        case "settings": GoldTabs(current: .settings, navigate: { _ in }) { SettingsScreen(embedded: false) {} }
        case "bots": GoldTabs(current: .settings, navigate: { _ in }) { SettingsScreen(embedded: false, startOpen: "bots") {} }
        case "profile-over": DemoProfileOver()
        case "shop": ShopScreen(profile: session.profile) { _ in }
        case "profile": GoldTabs(current: .profile, navigate: { _ in }) { ProfileScreen(profile: session.profile) {} }
        case "more": GoldTabs(current: .more, navigate: { _ in }) { MoreScreen { _ in } }
        case "tours-0", "tours-1", "tours-2", "tours-3":
            GoldTabs(current: .tours, navigate: { _ in }) { ToursScreen(profile: session.profile, navigate: { _ in }, openTable: { _ in }, tab: Int(screen.suffix(1)) ?? 0) }
        case "leaders": LeaderboardView {}
        case "tour-create": TourCreateScreen(open: true, onBack: {}, onCreated: { _ in })
        case "tours": GoldTabs(current: .tours, navigate: { _ in }) { ToursScreen(profile: session.profile, navigate: { _ in }, openTable: { _ in }) }
        case "create": CreateTableScreen(profile: session.profile, navigate: { _ in }, openTable: { _ in })
        case "join", "join-baloot", "join-empty":
            GoldTabs(current: .joinTable, navigate: { _ in }) {
                JoinTableScreen(navigate: { _ in }, openTable: { _ in }, demo: Self.demoTables, demoGame: screen == "join" ? nil : screen == "join-empty" ? "scopa" : "baloot")
            }
        case let s where s.hasPrefix("look-pool-"): GoldTabs(current: .look, navigate: { _ in }) { LookScreen(start: "pool") {} }
        case let s where s.hasPrefix("z-pool-") && Int(s.suffix(1)) != nil: TableScreen(tableId: "demo:z-pool", uid: "u1") {}
        case "look-baloot": GoldTabs(current: .look, navigate: { _ in }) { LookScreen(start: "baloot") {} }
        default: TableScreen(tableId: "demo:\(screen.hasSuffix("-big") ? String(screen.dropLast(4)) : screen)", uid: "u1") {}
        }
    }
}
#endif

/// الثيم الفاتح: الساعة والبطارية فوق غامقة عشان تبان، وغيره الشكل الغامق
struct SchemeRoot<Content: View>: View {
    @ObservedObject private var theme = UiTheme.shared
    @ViewBuilder let content: () -> Content
    var body: some View { content().preferredColorScheme(Palette.bright ? .light : .dark) }
}
