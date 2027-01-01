import SwiftUI
import FirebaseAuth

enum Route { case splash, auth, menu, createTable, joinTable, table, friends, settings, shop, profile, pro, gift, look, more, tours }

struct AppRoot: View {
    @StateObject private var session = Session.shared
    @StateObject private var hub = Hub.shared
    @ObservedObject private var push = Push.shared
    @ObservedObject private var announce = Announce.shared
    @ObservedObject private var players = Players.shared
    @ObservedObject private var appUpdate = AppUpdate.shared
    @ObservedObject private var notes = Notes.shared
    @ObservedObject private var tours = Tours.shared
    @State private var route: Route = .splash
    @State private var tableId: String?
    @State private var busyInvite = false
    /// نافذة عرض الباقة الاحترافية
    @State private var offer = false
    /// بدون نت: طاولة محلية مع روبوتات. وأنت فيها ما تبان متصل عند أخوياك (لين تطلع منها)
    @ObservedObject private var net = Net.shared
    /// رجع النت وأنت برا الطاولة المحلية: «جارٍ التحميل» نص ثانية
    @State private var reloading = false
    private var inLocal: Bool { route == .table && LocalTable.isLocal(tableId) }

    private var signedIn: Bool { session.uid != nil && !(session.profile?.username ?? "").isEmpty }
    /// أي حساب مسجّل بلا اسم مستخدم يجب أن يختار اسماً قبل أي شاشة أخرى
    private var needsUsername: Bool { session.uid != nil && session.profile?.loaded == true && (session.profile?.username ?? "").isEmpty && route != .splash }
    /// وافق على الشروط في هالجلسة (لين يوصل التحديث من قاعدة البيانات)
    @State private var termsOkUid: String?
    /// الشروط والأحكام وسياسة الخصوصية: لازم يوافق على النسخة الحالية قبل ما يكمل
    private var needsTerms: Bool {
        // (قبل اختيار اسم المستخدم للحساب الجديد، وما يقدر يتجاوزها: لا يوافق، لا يدخل)
        session.uid != nil && session.profile?.loaded == true && (session.profile?.terms ?? 0) < termsVersion
            && termsOkUid != session.uid && route != .splash
    }
    /// ملف اللاعب ما وصل بعد: ننتظره (عشان ما يدخل أي شاشة قبل ما نعرف هل وافق على الشروط)
    private var profileLoading: Bool { session.uid != nil && session.profile?.loaded != true && route != .splash && route != .auth }
    /// ما يطلع فوقها شي (دعوات، عروض، فتح طاولة) لين يخلص اسم المستخدم والموافقة
    private var gated: Bool { needsTerms || needsUsername || profileLoading || update != nil }
    /// شاشة التحديث (لو المطور شغّلها): ما تقطع عليه وهو في طاولة، تطلع أول ما يطلع منها
    private var update: AppUpdate.Due? { session.uid != nil && route != .table && route != .splash ? appUpdate.due : nil }
    private var pendingInvite: TableInvite? { hub.state.invites.first { $0.until > Date() && !(route == .table && tableId == $0.tableId) } }

    // نافذة «تحديث جديد» ملغية (التحديث يوصل من المتجر)

    // الجسم مقسوم على جزئين: المترجم ما يقدر يفحص سلسلة طويلة وحدة في وقت معقول
    private var base: some View {
        // المشترك: كل صفحات التطبيق بالشكل الذهبي (تتلون من جديد لما يتغير اشتراكه)
        content.id(session.profile?.isPro == true)
            .onChange(of: session.uid) { uid in if uid == nil && route != .splash { route = .auth } }
            .onChange(of: signedIn) { on in if on && !inLocal { hub.start(); Store.recover(); Push.shared.register(); Features.shared.refresh(); openPushTable() } else { hub.stop(); if !on { hub.clearLock() } } }
            // دخلت طاولة بدون نت: ما تبان متصل. طلعت منها: نتصل على طول
            .onChange(of: inLocal) { l in if l { hub.stop() } else if signedIn { hub.start(); Features.shared.refresh() } }
            // رجع النت وأنت برا الطاولة المحلية: «جارٍ التحميل» نص ثانية، وبعدها نتصل فتبان لأخوياك
            .onChange(of: net.online) { on in
                guard on, signedIn, !inLocal else { return }
                reloading = true
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                    hub.stop(); hub.start(); Features.shared.refresh(); Store.recover()
                    reloading = false
                }
            }
            // الخادم التجريبي: شريط صغير فوق طول ما أنت فيه
            .overlay(alignment: .top) { StagingBadge() }
            // إعلان الرقم القياسي فوق أي شاشة
            .overlay(alignment: .top) { RecordNotice() }
            // انقفلت الطاولة ورجع للرئيسية: ليش (في الطاولة لها مكانها)
            .overlay(alignment: .top) { if route != .table { NoticeBanner().padding(.top, 96).allowsHitTesting(false) } }
            // الملف الشخصي للاعب ولوحة المتصدرين: فوق أي شاشة
            .fullScreenCover(item: $players.open) { t in PlayerProfileView(target: t) { players.open = nil } }
            .background(Color.clear.fullScreenCover(isPresented: $players.board) { LeaderboardView { players.board = false } })
            // التنبيهات (من الجرس) ودعوة البطولة: فوق أي شاشة، حتى الطاولة
            .background(Color.clear.fullScreenCover(isPresented: $notes.open) { NotesView { notes.open = false } })
            .background(Color.clear.sheet(item: Binding(get: { gated ? nil : notes.invite }, set: { notes.invite = $0 })) { n in TourInviteSheet(n: n) { notes.invite = nil } })
            // البطولة الفورية: اختيار الشريك وطلب الشراكة (فوق أي شاشة)
            .background(Color.clear.sheet(item: Binding(get: { gated ? nil : tours.pickFor }, set: { tours.pickFor = $0 })) { p in PickPartnerSheet(target: p) { tours.pickFor = nil } })
            .background(Color.clear.sheet(item: Binding(get: { gated ? nil : tours.partnerReq }, set: { tours.partnerReq = $0 })) { r in PartnerRequestSheet(req: r) { tours.partnerReq = nil } })
            .onChange(of: route) { _ in players.tableId = route == .table && !inLocal ? tableId : nil }
            .onChange(of: tableId) { _ in players.tableId = route == .table && !inLocal ? tableId : nil }
            // فتحت التطبيق أو رجعت له: هالجهاز ياخذ الحساب والجهاز الثاني يتقفل
            .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
                UIApplication.shared.isIdleTimerDisabled = true
                if signedIn { hub.takeOver() }
            }
            .onAppear {
                // الشاشة ما تنطفي أبداً طول ما التطبيق مفتوح قدامك
                UIApplication.shared.isIdleTimerDisabled = true
                if signedIn && !inLocal { hub.start(); Store.recover(); Push.shared.register(); Features.shared.refresh() }
            }
            // ضغطت على إشعار دعوة: نقبلها وندخلك الطاولة مباشرة
            .onChange(of: push.pendingTable) { _ in openPushTable() }
            // خلص الموافقة واسم المستخدم: الدعوة المعلّقة من الإشعار تنفتح الحين
            .onChange(of: gated) { g in if !g { openPushTable() } }
            // إعلان المطور: يطلع فوق أي شاشة مرة وحدة، وما فيه إلا زر إغلاق
            .alert(tr("📢 إعلان"), isPresented: Binding(get: { announce.current != nil }, set: { if !$0 { announce.seen() } })) {
                Button(tr("حسناً"), role: .cancel) { announce.seen() }
            } message: {
                Text(trSpoken(announce.current?.text ?? ""))
            }
            // نافذة عرض الباقة: أول ما يفتح التطبيق على القائمة، لغير المشتركين، ومرة كل يومين بالكثير
            .onChange(of: route) { _ in maybeOffer() }
            .onChange(of: session.profile?.loaded) { l in maybeOffer(); if l == true { I18n.shared.sync() } }
            .overlay {
                if offer && update == nil {
                    ProOfferView(onSubscribe: { offer = false; route = .pro }, onDismiss: { offer = false })
                }
            }
            // بطولة عامة جديدة (من المطور)، وفتح صفحة بطولة من دعوة
            .onChange(of: tours.openId) { id in if id != nil, !gated, route != .table { route = .tours } }
    }

    var body: some View {
        base
            // البطولة الفورية: خلصت مباراتك، بعد ٤ ثواني تنتقل لصفحة البطولة تتفرج (لو انفتحت مباراتك الجاية تنتقل لها)
            .onChange(of: tours.watchGo) { id in
                guard let id else { return }
                let from = route == .table ? tableId : nil
                Task { @MainActor in
                    try? await Task.sleep(nanoseconds: 4_000_000_000)
                    tours.watchGo = nil
                    if gated || (route == .table && tableId != from) { return }
                    if route == .table { Prefs.lastTable = nil }
                    tours.openId = id
                    route = .tours
                }
            }
            // غرفة انتظار البطولة الفورية: يدخلها على طول
            .onChange(of: tours.room) { id in
                guard let id, signedIn, !session.needsVerify, !gated else { return }
                tours.room = nil
                if route == .table && tableId == id { return }
                tours.leaveHere()
                open(id)
            }
            // خلصت مباراتك: بعد ٤ ثواني ترجع لغرفة الانتظار (لو ما انتقلت لمباراة ثانية)
            .onChange(of: tours.roomLater) { id in
                guard let id else { return }
                if !tours.roomFrom.isEmpty && !(route == .table && tableId == tours.roomFrom) { tours.roomLater = nil; return }
                let from = route == .table ? tableId : nil
                Task { @MainActor in
                    try? await Task.sleep(nanoseconds: 4_000_000_000)
                    // انفتحت مباراته الجاية في هالوقت: ينتقل لها مباشرة بدل غرفة الانتظار
                    guard tours.roomLater == id else { return }
                    tours.roomLater = nil
                    if gated || (route == .table && tableId != from) { return }
                    tours.room = id
                }
            }
            // مباراة البطولة انفتحت: ينتقل لمقعده على طول بدون دعوة (من أي شاشة، حتى من طاولة ثانية)
            .onChange(of: tours.seat) { id in
                guard let id, signedIn, !session.needsVerify, !gated else { return }
                tours.seat = nil
                if route == .table && tableId == id { return }
                // ما يرجع لغرفة الانتظار: ينتقل من طاولته على طول لمباراته الجاية
                tours.roomLater = nil
                let onTable = route == .table
                Task { @MainActor in
                    // القبول والاتصال بالطاولة الجديدة مع بعض، وهو لسا يشوف نتيجته (٤ ثواني من نهاية مباراته)
                    async let accept: Void? = try? Social.respondInvite(id, accept: true)
                    let pre = TablePrewarm.start(id, uid: session.uid ?? "")
                    let minAt = onTable && Date().timeIntervalSince(tours.doneAt) < 4 ? tours.doneAt.addingTimeInterval(4) : Date.distantPast
                    let limit = Date().addingTimeInterval(5)
                    while pre.view == nil && Date() < limit { try? await Task.sleep(nanoseconds: 50_000_000) }
                    let left = minAt.timeIntervalSinceNow
                    if left > 0 { try? await Task.sleep(nanoseconds: UInt64(left * 1_000_000_000)) }
                    _ = await accept
                    tours.leaveHere()
                    hub.dropInvite(id)
                    open(id)
                }
            }
            .sheet(item: Binding(get: { gated ? nil : tours.openNotice }, set: { tours.openNotice = $0 })) { n in
                Sheet(title: "🏆 بطولة جديدة") {
                    BodyText(n.text)
                    MButton("صفحة البطولة", .primary) { tours.openNotice = nil; tours.openId = n.id; if route != .table { route = .tours } }
                    MButton("بعدين") { tours.openNotice = nil }
                }
            }
            .onChange(of: push.switchTable) { id in if let id, !gated { push.switchTable = nil; open(id) } }
            .sheet(isPresented: Binding(get: { pendingInvite != nil && !gated && !session.needsVerify && session.uid != nil }, set: { if !$0, let i = pendingInvite { answer(i, accept: false) } })) {
                if let invite = pendingInvite {
                    Sheet(title: "دعوة لطاولة") {
                        // نوع اللعبة: «فلان دعاك لطاولة بلوت»
                        BodyText(invite.game.isEmpty ? "\(invite.fromName) يدعوك للعب معه في طاولته." : "\(invite.fromName) دعاك لطاولة \(invite.game)")
                        MButton("قبول", .primary, enabled: !busyInvite) { answer(invite, accept: true) }
                        MButton("رفض", enabled: !busyInvite) { answer(invite, accept: false) }
                    }
                }
            }
    }

    @ViewBuilder private var content: some View {
        // أول مرة (ما سجّل دخول قبل) لازم نت
        if session.uid == nil && !net.online && route != .splash {
            Screen {
                HStack { Spacer(); Logo(size: 100); Spacer() }
                Title("تحتاج إنترنت أول مرة")
                BodyText("سجّل دخولك مرة وحدة وأنت متصل، وبعدها تقدر تلعب مع الروبوتات بدون نت.")
            }
        } else if reloading {
            Screen {
                HStack { Spacer(); Logo(size: 100); Spacer() }
                BodyText("جارٍ التحميل…")
            }
        // الحساب مفتوح في جهاز ثاني: هالجهاز مقفول (بدون تسجيل خروج) لين ترجع تفتحه هنا
        } else if session.uid != nil && hub.locked {
            Screen {
                Title("حسابك مفتوح في جهاز ثاني")
                BodyText("فتحت حسابك من جهاز ثاني، فتقفل هنا. حسابك ما تسجّل خروجه.")
                MButton("استخدم حسابي هنا", .primary) { hub.takeOver() }
                Note("أي جهاز تفتح فيه التطبيق ياخذ الحساب على طول، والجهاز الثاني يتقفل.")
            }
        } else if session.uid != nil && session.needsVerify && route != .splash {
            VerifyEmailScreen()
        } else if profileLoading {
            Screen {
                HStack { Spacer(); Logo(size: 100); Spacer() }
                BodyText("جارٍ التحميل…")
                MButton("تسجيل الخروج") { Session.shared.signOut() }
            }
        } else if let u = update {
            UpdateScreen(d: u)
        } else if needsTerms {
            TermsScreen { termsOkUid = session.uid }
        } else if needsUsername {
            ChooseUsernameScreen()
        } else if session.profile?.isPro == true, goldTabs.contains(route) {
            // المشترك: علامات التبويب ثابتة تحت، وكل تبويب يفتح فوقها (ما يفتح صفحة مستقلة)
            GoldTabs(current: route, navigate: { route = $0 }) {
                switch route {
                case .menu: GoldMenuScreen(profile: session.profile, openTable: open) { route = $0 }
                case .joinTable: JoinTableScreen(navigate: { route = $0 }, openTable: open)
                case .friends: FriendsScreen(hub: hub.state, navigate: { route = $0 }, openTable: open)
                case .more: MoreScreen { route = $0 }
                case .tours: ToursScreen(profile: session.profile, navigate: { route = $0 }, openTable: open)
                // صفحات «المزيد»: الرجوع لـ«المزيد»
                case .settings: SettingsScreen(embedded: false) { route = .more }
                case .profile: ProfileScreen(profile: session.profile) { route = .more }
                case .pro: ProScreen(profile: session.profile, onBack: { route = .more }, onGift: { route = .gift }, onLook: { route = .look })
                default: LookScreen { route = .more }
                }
            }
        } else {
            switch route {
            case .splash: SplashScreen(done: afterSplash)
            case .auth: AuthScreen { route = .menu }
            // المشترك في الباقة الاحترافية: يفتح على الواجهة الذهبية على طول
            case .menu:
                if session.profile?.isPro == true { GoldMenuScreen(profile: session.profile, openTable: open) { route = $0 } }
                else { MainMenuScreen(profile: session.profile, openTable: open) { route = $0 } }
            case .createTable: CreateTableScreen(profile: session.profile, navigate: { route = $0 }, openTable: open)
            case .joinTable: JoinTableScreen(navigate: { route = $0 }, openTable: open)
            case .friends: FriendsScreen(hub: hub.state, navigate: { route = $0 }, openTable: open)
            case .settings: SettingsScreen(embedded: false) { route = .menu }
            case .shop: ShopScreen(profile: session.profile) { route = $0 }
            case .profile: ProfileScreen(profile: session.profile) { route = .menu }
            case .pro: ProScreen(profile: session.profile, onBack: { route = .menu }, onGift: { route = .gift }, onLook: { route = .look })
            // تخصيص الشكل: للمشترك (غيره يروح لشاشة الباقة)
            case .look:
                if session.profile?.isPro == true { LookScreen { route = .menu } }
                else { ProScreen(profile: session.profile, onBack: { route = .menu }, onGift: { route = .gift }) }
            case .gift: GiftScreen { route = .pro }
            case .more: MoreScreen { route = $0 }
            case .tours: ToursScreen(profile: session.profile, navigate: { route = $0 }, openTable: open)
            case .table:
                if let tableId { TableScreen(tableId: tableId, uid: session.uid ?? "") { Prefs.lastTable = nil; route = .menu }.id(tableId) }
                else { Color.clear.onAppear { route = .menu } }
            }
        }
    }

    private func open(_ id: String) { tableId = id; route = .table }

    private func maybeOffer() {
        guard route == .menu, !gated, let p = session.profile, p.loaded, p.proAccess, !p.isPro, !p.unlimited, pendingInvite == nil,
              Date().timeIntervalSince1970 - Prefs.offerShownAt > 2 * 24 * 60 * 60 else { return }
        Prefs.offerShownAt = Date().timeIntervalSince1970
        offer = true
    }

    /// بعد البداية: لو أُغلق التطبيق وأنت في طاولة قبل أقل من ٣ دقائق نرجعك لها
    private func afterSplash() {
        guard session.uid != nil else { route = .auth; return }
        guard let last = Prefs.lastTable, Date().timeIntervalSince1970 - Prefs.lastTableAt < 180 else { route = .menu; return }
        // طاولة بدون نت وانقفل التطبيق: اللعبة تبدأ من جديد (نفس اللعبة)
        if LocalTable.isLocal(last) { if net.online { route = .menu } else { open(last) }; return }
        guard net.online else { route = .menu; return }
        Task { @MainActor in
            let member = (try? await Api.get("/tables/\(last)/member"))?.bool("member") ?? false
            if member { open(last) } else { route = .menu }
        }
    }

    /// دعوة من إشعار: نقبلها ونفتح الطاولة (ولو انتهت الدعوة وأنت أصلاً في الطاولة ندخلك)
    private func openPushTable() {
        guard let id = push.pendingTable, signedIn, !session.needsVerify, !gated else { return }
        push.pendingTable = nil
        Task { @MainActor in
            do {
                try await Social.respondInvite(id, accept: true)
                hub.dropInvite(id)
                open(id)
            } catch {
                // انتهت الدعوة (أكثر من ١٠ دقائق): لو أنت أصلاً في الطاولة ندخلك، وإلا يفتح التطبيق بس بدون أي رسالة
                let member = (try? await Api.get("/tables/\(id)/member"))?.bool("member") ?? false
                if member { open(id) } else if (error as? ApiError)?.code != "no-invite" { Announcer.announce(Social.error(error)) }
            }
        }
    }

    private func answer(_ invite: TableInvite, accept: Bool) {
        busyInvite = true
        Task { @MainActor in
            do {
                try await Social.respondInvite(invite.tableId, accept: accept)
                hub.dropInvite(invite.tableId)
                if accept { open(invite.tableId) }
            } catch {
                hub.dropInvite(invite.tableId)
                Announcer.announce(Social.error(error))
            }
            busyInvite = false
        }
    }
}

/// شاشة البداية: ننتظر Firebase يتذكر الحساب ثم نذهب للقائمة أو الدخول
struct SplashScreen: View {
    let done: () -> Void
    var body: some View {
        ZStack {
            Palette.green900.ignoresSafeArea()
            VStack(spacing: 16) {
                Logo(size: 160)
                ProgressView().tint(Palette.gold).accessibilityLabel(spokenText("جارٍ التحميل"))
            }
        }
        .task { try? await Task.sleep(nanoseconds: 300_000_000); done() }
    }
}

/// حقل اسم المستخدم مع فحص فوري للصيغة والتوفر (القرار النهائي في الخادم)
struct UsernameField: View {
    @Binding var name: String
    @State private var hint = ""
    @State private var ok = false
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Field(label: "اسم المستخدم", text: $name)
            if !hint.isEmpty { Text(trSpoken(hint)).font(.system(size: fs(15))).foregroundColor(ok ? Palette.online : Palette.textDim) }
        }
        .task(id: name) {
            ok = false
            if name.trimmingCharacters(in: .whitespaces).isEmpty { hint = ""; return }
            if let invalid = Usernames.validate(name) { hint = Usernames.errors[invalid] ?? ""; announceHint(); return }
            hint = "جارٍ التحقق…"
            try? await Task.sleep(nanoseconds: 450_000_000)
            if Task.isCancelled { return }
            if let r = try? await Api.postPublic("/username/available", ["username": name]) {
                if r.bool("available") { hint = "✓ الاسم متاح"; ok = true } else { hint = Usernames.errors[r.str("error", "taken")] ?? Usernames.errors["taken"]! }
                announceHint()
            }
        }
    }
    private func announceHint() { Announcer.announce(hint) }
}

struct AuthScreen: View {
    let done: () -> Void
    @State private var signup = false
    @State private var name = ""
    @State private var email = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error = ""

    private func run(_ block: @escaping () async throws -> Void) {
        busy = true; error = ""
        Task { @MainActor in
            do { try await block() } catch { self.error = authMessage(error); Announcer.announce(self.error) }
            busy = false
        }
    }

    var body: some View {
        Screen {
            // تغيير اللغة قبل تسجيل الدخول
            HStack { Spacer(); LanguageButton() }
            HStack { Spacer(); Logo(size: 120); Spacer() }
            Title(signup ? "حساب جديد" : "تسجيل الدخول")
            if signup { UsernameField(name: $name) }
            Field(label: "البريد الإلكتروني", text: $email, email: true, ltr: true)
            Field(label: "كلمة المرور", text: $password, secure: true, ltr: true)
            if !error.isEmpty { Text(trSpoken(error)).foregroundColor(Palette.goldSoft) }
            MButton(signup ? "إنشاء الحساب (+30 🪙)" : "دخول", .primary, enabled: !busy) {
                run {
                    let mail = email.trimmingCharacters(in: .whitespaces)
                    if signup {
                        try await AuthService.signUp(username: name, email: mail, password: password)
                        Announcer.announce("أهلاً \(name.trimmingCharacters(in: .whitespaces))، حصلت على 30 عملة ترحيبية وشهر مجاني من الباقة الذهبية")
                    } else {
                        try await AuthService.signIn(email: mail, password: password)
                        Announcer.announce("تم تسجيل الدخول")
                    }
                    done()
                }
            }
            MButton("الدخول بحساب Apple", enabled: !busy) { run { try await AuthService.apple(); Announcer.announce("تم تسجيل الدخول"); done() } }
            MButton("الدخول بحساب Google", enabled: !busy) { run { try await AuthService.google(); Announcer.announce("تم تسجيل الدخول"); done() } }
            MButton(signup ? "عندي حساب — تسجيل الدخول" : "ما عندي حساب — حساب جديد", enabled: !busy) { signup.toggle(); error = "" }
            if !signup {
                MButton("نسيت كلمة المرور", enabled: !busy) {
                    run {
                        try await AuthService.resetPassword(email.trimmingCharacters(in: .whitespaces))
                        error = "أرسلنا رابط استعادة كلمة المرور إلى بريدك"
                        Announcer.announce(error)
                    }
                }
            }
            // آخر شي، نص صغير بلا مربع
            Link(tr("سياسة الخصوصية"), destination: URL(string: Api.site + "/privacy.html")!)
                .font(.system(size: fs(12))).foregroundColor(Palette.textDim)
                .frame(maxWidth: .infinity)
        }
    }
}

/// يظهر لأي حساب بلا اسم مستخدم (مثل أول دخول بحساب Google) قبل الوصول للقائمة
/// خطوة التحقق من البريد: رابط يصل للإيميل، ثم نكمل تلقائياً أول ما يُضغط
struct VerifyEmailScreen: View {
    @State private var busy = false
    @State private var error = ""
    @State private var sentAt = Date()
    private var email: String { Auth.auth().currentUser?.email ?? "" }
    var body: some View {
        Screen {
            HStack { Spacer(); Logo(size: 100); Spacer() }
            Title("تحقق من بريدك")
            BodyText("أرسلنا رابط تحقق إلى \(email). افتح الإيميل واضغط الرابط، ثم ارجع للتطبيق. إذا ما لقيته شوف مجلد الرسائل غير المرغوب فيها.")
            if !error.isEmpty { Text(trSpoken(error)).foregroundColor(Palette.goldSoft) }
            MButton("تحققت", .primary, enabled: !busy) {
                busy = true; error = ""
                Task { @MainActor in
                    if await AuthService.checkVerified() { done() }
                    else { error = "ما تم التحقق بعد. اضغط الرابط اللي في الإيميل ثم حاول مرة ثانية."; Announcer.announce(error) }
                    busy = false
                }
            }
            MButton("إعادة إرسال الرابط", enabled: !busy) {
                if Date().timeIntervalSince(sentAt) < 60 { error = "انتظر دقيقة قبل إعادة الإرسال."; Announcer.announce(error); return }
                busy = true; error = ""
                Task { @MainActor in
                    await AuthService.sendVerification()
                    sentAt = Date()
                    Announcer.announce("أرسلنا الرابط مرة ثانية إلى \(email)")
                    busy = false
                }
            }
            MButton("تسجيل الخروج", enabled: !busy) { Session.shared.signOut() }
        }
        // نفحص كل بضع ثوانٍ: أول ما يضغط الرابط ويرجع للتطبيق يكمل بدون ما يضغط شي
        .task {
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 4_000_000_000)
                if await AuthService.checkVerified() { done(); break }
            }
        }
    }

    private func done() {
        Announcer.announce("تم التحقق من بريدك")
        Session.shared.markVerified()
    }
}

struct ChooseUsernameScreen: View {
    @State private var name = ""
    @State private var busy = false
    @State private var error = ""
    var body: some View {
        Screen {
            HStack { Spacer(); Logo(size: 100); Spacer() }
            Title("اختر اسم المستخدم")
            UsernameField(name: $name)
            if !error.isEmpty { Text(trSpoken(error)).foregroundColor(Palette.goldSoft) }
            MButton("تأكيد", .primary, enabled: !busy) {
                if let invalid = Usernames.validate(name) { error = Usernames.errors[invalid] ?? ""; Announcer.announce(error); return }
                busy = true; error = ""
                Task { @MainActor in
                    do {
                        try await Api.post("/profile/username", ["username": name])
                        Announcer.announce("تم حجز اسم المستخدم \(name)")
                    } catch {
                        self.error = Usernames.errors[(error as? ApiError)?.code ?? ""] ?? "حدث خطأ، حاول مرة أخرى"
                        Announcer.announce(self.error)
                    }
                    busy = false
                }
            }
            MButton("تسجيل الخروج", enabled: !busy) { Session.shared.signOut() }
        }
    }
}

/// نسخة الشروط والأحكام وسياسة الخصوصية الحالية: لو زادت، تطلع نافذة الموافقة للكل من جديد
let termsVersion = 1

/// الموافقة على الشروط والأحكام وسياسة الخصوصية: قبل أي شاشة ثانية (للجديد والموجود)
struct TermsScreen: View {
    let onAccepted: () -> Void
    @State private var agree = false
    @State private var busy = false
    @State private var error = ""
    var body: some View {
        Screen {
            HStack { Spacer(); Logo(size: 100); Spacer() }
            Title("الشروط والأحكام وسياسة الخصوصية")
            BodyText("أهلاً بك في مجلسك. قبل ما تكمل، اقرأ الشروط والأحكام وسياسة الخصوصية ووافق عليها.")
            MButton("📄 الشروط والأحكام") { UIApplication.shared.open(URL(string: Api.site + "/terms.html")!) }
            MButton("🔒 سياسة الخصوصية") { UIApplication.shared.open(URL(string: Api.site + "/privacy.html")!) }
            SwitchRow(label: "قرأت الشروط والأحكام وسياسة الخصوصية وأوافق عليها", isOn: agree, onChange: { agree = $0 })
            if !error.isEmpty { Text(trSpoken(error)).foregroundColor(Palette.goldSoft) }
            MButton("أوافق وأكمل", .primary, enabled: agree && !busy) {
                busy = true; error = ""
                Task { @MainActor in
                    do {
                        _ = try await Api.post("/profile/terms", ["version": termsVersion])
                        onAccepted()
                    } catch {
                        self.error = "تعذّر حفظ موافقتك، حاول مرة أخرى"
                        Announcer.announce(self.error)
                    }
                    busy = false
                }
            }
            MButton("تسجيل الخروج", enabled: !busy) { Session.shared.signOut() }
        }
    }
}
