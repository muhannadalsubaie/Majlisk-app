import SwiftUI
import FirebaseFirestore

struct CoinsBadge: View {
    let profile: Profile?
    var body: some View {
        let unlimited = profile?.unlimited == true
        let coins = profile?.coins
        Text(trSpoken(unlimited ? "🪙 ∞" : "🪙 \(coins.map(String.init) ?? "…")"))
            .font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.gold)
            .accessibilityLabel(spokenText(unlimited ? "رصيدك عملات لا محدودة، حساب المطوّر" : coins == nil ? "الرصيد غير متاح بعد" : "رصيدك \(coins!) عملة"))
    }
}

/// العملات تحت اسمك: الرصيد، والضغط يفتح «الحصول على عملات»
private struct CoinsPill: View {
    let profile: Profile?
    let action: () -> Void
    var body: some View {
        let unlimited = profile?.unlimited == true
        let coins = profile?.coins
        Button(action: action) {
            Text(trSpoken(unlimited ? "🪙 ∞" : "🪙 \(coins.map(String.init) ?? "…")  ＋"))
                .font(.system(size: fsT(13), weight: .heavy)).foregroundColor(Palette.goldSoft).lineLimit(1)
                .padding(.horizontal, 12).padding(.vertical, 4)
                .raised3d(Raised.dark, Raised.darkEdge, radius: 14, depth: 3)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText(unlimited ? "رصيدك عملات لا محدودة، حساب المطوّر" : coins == nil ? "الرصيد غير متاح بعد" : "رصيدك \(coins!) عملة، الحصول على عملات"))
    }
}

/// الجوال القصير: نصغّر الأزرار والمسافات شوي عشان كل شي يبان بدون تمرير
var shortScreen: Bool { UIScreen.main.bounds.height < 740 }

/// زر «اللعب السريع» الذهبي في الرئيسية
struct QuickButton: View {
    let action: () -> Void
    var body: some View { Big3D(text: "⚡ اللعب السريع", face: Raised.gold, edge: Raised.goldEdge, fg: Palette.onGold, size: 20, action: action) }
}

/// زر عريض بارز (إنشاء طاولة / انضمام)
private struct Big3D: View {
    let text: String
    let face: LinearGradient
    let edge: Color
    let fg: Color
    let size: CGFloat
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(trSpoken(text)).font(.system(size: fsT(size), weight: .heavy)).foregroundColor(fg).lineLimit(1).minimumScaleFactor(0.8)
                .frame(maxWidth: .infinity, minHeight: shortScreen ? 48 : 60)
                .raised3d(face, edge, radius: 22, depth: 7)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText(String(text.drop { !$0.isLetter })))
    }
}

/// مربع صغير بارز: أيقونة واسم، ورقم دائري فوقه (badge)
private struct Tile3D: View {
    let icon: String
    let label: String
    var badge = 0
    var spoken: String? = nil
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            VStack(spacing: 2) {
                Text(icon).font(.system(size: fsT(24)))
                Text(trSpoken(label)).font(.system(size: fsT(11), weight: .bold)).foregroundColor(Palette.text).lineLimit(1).minimumScaleFactor(0.7)
            }
            .frame(maxWidth: .infinity).padding(.vertical, 10)
            .raised3d(Raised.dark, Raised.darkEdge, radius: 18, depth: 5)
            .overlay(alignment: .topLeading) {
                if badge > 0 {
                    Text(badge > 99 ? "99+" : "\(badge)").font(.system(size: fsT(11), weight: .heavy)).foregroundColor(.white).lineLimit(1)
                        .padding(.horizontal, 5).frame(minWidth: 22, minHeight: 22)
                        .background(Capsule().fill(LinearGradient(colors: [Color(red: 0.357, green: 0.878, blue: 0.486), Color(red: 0.165, green: 0.612, blue: 0.282)], startPoint: .top, endPoint: .bottom)))
                        .overlay(Capsule().stroke(Palette.green900, lineWidth: 2))
                        .offset(x: -4, y: -6)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(spoken ?? label))
        .accessibilityAddTraits(.isButton)
    }
}

/// شريط الباقة الاحترافية
private struct ProBanner: View {
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack {
                Text(trSpoken("👑 الباقة الاحترافية")).font(.system(size: fsT(14), weight: .heavy)).foregroundColor(Palette.goldSoft)
                Spacer()
                Text(trSpoken("اشترك")).font(.system(size: fsT(13), weight: .heavy)).foregroundColor(Color(red: 0.165, green: 0.114, blue: 0.008))
                    .padding(.horizontal, 14).padding(.vertical, 5).raised3d(Raised.gold, Raised.goldEdge, radius: 10, depth: 3)
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold, lineWidth: 1))
            .raised3d(Raised.night, .black, radius: 18, depth: 5)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("الباقة الاحترافية، اشترك"))
        .accessibilityAddTraits(.isButton)
    }
}

/// طاولة بيضاوية مائلة (خشب وقماش أخضر) والشعار عليها
private struct FeltLogo: View {
    var body: some View {
        GeometryReader { g in
            // ما يكفي للطاولة: الشعار لحاله
            let small = g.size.height < 110
            let w = min(g.size.width, 340, max(60, (g.size.height - 40) * 1.6))
            let h = w * 0.5
            let rim: CGFloat = 14
            ZStack {
                ZStack {
                    Ellipse().fill(Color.black.opacity(0.45)).frame(width: w * 0.92, height: h).offset(y: 34).blur(radius: 6)
                    // جنب الطاولة (الخشب)
                    Ellipse().fill(Color(red: 0.239, green: 0.145, blue: 0.051)).frame(width: w, height: h).offset(y: 26)
                    Rectangle().fill(Color(red: 0.239, green: 0.145, blue: 0.051)).frame(width: w, height: 26).offset(y: 13)
                    // سطح الخشب، والخط الذهبي، والقماش
                    Ellipse().fill(LinearGradient(colors: [Color(red: 0.604, green: 0.416, blue: 0.188), Color(red: 0.42, green: 0.271, blue: 0.125)], startPoint: .top, endPoint: .bottom)).frame(width: w, height: h)
                    Ellipse().fill(Color(red: 0.788, green: 0.604, blue: 0.271)).frame(width: w - 2 * rim + 4, height: h - rim * 1.1 + 4)
                    Ellipse().fill(RadialGradient(colors: [Color(red: 0.212, green: 0.627, blue: 0.439), Color(red: 0.09, green: 0.376, blue: 0.263), Color(red: 0.059, green: 0.267, blue: 0.188)], center: .center, startRadius: 0, endRadius: w * 0.5))
                        .frame(width: w - 2 * rim, height: h - rim * 1.1)
                }
                .offset(y: 10).opacity(small ? 0 : 1)
                Logo(size: small ? min(84, g.size.height) : 110 * w / 340).offset(y: small ? 0 : -12)
            }
            .frame(width: g.size.width, height: g.size.height)
        }
        .frame(minHeight: 40)
    }
}

struct MainMenuScreen: View {
    let profile: Profile?
    var openTable: (String) -> Void = { _ in }
    let navigate: (Route) -> Void
    @State private var getCoins = false
    @ObservedObject private var features = Features.shared
    @ObservedObject private var net = Net.shared
    @ObservedObject private var hub = Hub.shared
    var body: some View {
        Screen(scroll: false) {
            // فوق: صورتك واسمك وتحتهم العملات، وعلى الطرف الثاني عدد المتصلين في التطبيق كله
            HStack(spacing: 10) {
                Avatar(uid: Session.shared.uid, name: profile?.username ?? "", size: 52).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 4) {
                    Text(trSpoken((profile?.username).flatMap { $0.isEmpty ? nil : $0 } ?? "مجلسك"))
                        .font(.system(size: fsT(16), weight: .heavy)).foregroundColor(Palette.text).lineLimit(1)
                        .accessibilityAddTraits(.isHeader)
                    CoinsPill(profile: profile) { if net.online { getCoins = true } else { Announcer.announce(NEEDS_NET) } }
                }
                Spacer(minLength: 6)
                if net.online { VStack(spacing: 6) { OnlinePill(openTable: openTable); LeadersButton().padding(.top, 6); NotesBell() } }
            }
            if net.online { HomeChampions() }
            // طاولة خشب وقماش أخضر والشعار عليها (شكل بس)
            FeltLogo().frame(maxHeight: .infinity).accessibilityHidden(true)
            if features.quick { QuickButton { PendingGame.quick = true; navigate(.createTable) } }
            Big3D(text: "➕ إنشاء طاولة", face: Raised.gold, edge: Raised.goldEdge, fg: Palette.onGold, size: 20) { navigate(.createTable) }
            Big3D(text: "🎴 انضمام إلى طاولة", face: Raised.green, edge: Raised.greenEdge, fg: Palette.text, size: 18) { navigate(.joinTable) }.needsNet(!net.online, "انضمام إلى طاولة")
            Big3D(text: "🏆 البطولات", face: Raised.green, edge: Raised.greenEdge, fg: Palette.text, size: 18) { navigate(.tours) }.needsNet(!net.online, "البطولات")
            HStack(spacing: 10) {
                let n = hub.friendsOnline ?? 0
                Tile3D(icon: "👥", label: "الأصدقاء", badge: n, spoken: n > 0 ? "الأصدقاء، \(onlineFriendsText(n))" : "الأصدقاء") { navigate(.friends) }.needsNet(!net.online, "الأصدقاء")
                Tile3D(icon: "🪙", label: "عملات", spoken: "الحصول على عملات") { getCoins = true }.needsNet(!net.online, "الحصول على عملات")
                Tile3D(icon: "👤", label: "حسابي") { navigate(.profile) }
                Tile3D(icon: "⚙️", label: "الإعدادات") { navigate(.settings) }
            }
            // الباقة الاحترافية لغير المشترك (اللي تظهر له)
            if net.online && profile?.proAccess == true && profile?.isPro != true { ProBanner { navigate(.pro) } }
        }
        .sheet(isPresented: $getCoins) {
            Sheet(title: "الحصول على عملات", onBack: { getCoins = false }) {
                MButton("شراء عملات", .primary) { getCoins = false; navigate(.shop) }
                MButton("مشاهدة إعلان (+2 🪙)", .primary, label: "مشاهدة إعلان للحصول على عملتين") {
                    getCoins = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { Ads.watch() }
                }
            }
        }
    }
}

struct CreateTableScreen: View {
    let profile: Profile?
    let navigate: (Route) -> Void
    let openTable: (String) -> Void
    // أولاً تختار اللعبة، ثم إعدادات الطاولة
    // من الواجهة الذهبية: اللعبة مختارة على طول
    @ObservedObject private var features = Features.shared
    // جاي من الواجهة الذهبية (المشترك): الرجوع يرجعه لها، مو لقائمة «اختر اللعبة»
    @State private var fromHome = PendingGame.game != nil
    @State private var picked: String? = { defer { PendingGame.game = nil }; return PendingGame.game }()
    /// اللعب السريع: تختار اللعبة وتدخل على طول
    @State private var quick: Bool = { defer { PendingGame.quick = false }; return PendingGame.quick }()
    private func pick(_ k: String) {
        guard quick else { picked = k; variant = "classic"; return }
        guard !busy else { return }
        // بدون نت: على طول مع الروبوتات، بدون انتظار
        if !net.online { openTable(LocalTable.quickId(k)); return }
        busy = true; error = ""
        Task { @MainActor in
            do { openTable(try await Tables.quick(k)) }
            catch { self.error = Tables.error(error, "تعذّر الدخول، حاول مرة أخرى"); Announcer.announce(self.error) }
            busy = false
        }
    }
    private func backFromSetup() { if fromHome { navigate(.menu) } else { picked = nil } }
    @State private var variant = "classic"
    @State private var isPrivate = false
    @State private var pinned = false
    @State private var password = ""
    @State private var tableName = ""
    @State private var busy = false
    @State private var error = ""
    @ObservedObject private var net = Net.shared

    var body: some View {
        if let game = picked, !net.online {
            // بدون نت: طاولة محلية مع روبوتات (مجانية: بدون عملات ولا نقاط)
            Screen {
                TopBar("طاولة \(gameTitle(game, variant))", onBack: { backFromSetup() })
                BodyText("ما فيه إنترنت: تلعب مع الروبوتات، والطاولة مجانية (بدون عملات ولا نقاط).")
                MButton("إنشاء الطاولة", .primary) { openTable(LocalTable.id(game, variant)) }
            }
        } else if let game = picked {
            Screen {
                TopBar("طاولة \(gameTitle(game, variant))", onBack: { backFromSetup() })
                // النسخة (عادي/كمبلكس، فردي/فرق) وهدف الدومينو تنختار من صفحة المقاعد داخل الطاولة، فما تطلع هنا
                // اسم الطاولة: للمشترك (عامة أو خاصة أو بكلمة مرور)، يظهر للناس بدل اسمك
                if profile?.isPro == true {
                    Field(label: "👑 اسم الطاولة (اختياري)", text: $tableName)
                        .onChange(of: tableName) { v in if v.count > 24 { tableName = String(v.prefix(24)) } }
                }
                SwitchRow(label: "طاولة خاصة", isOn: isPrivate, onChange: { isPrivate = $0 })
                // الطاولة الثابتة بكلمة مرور: للمشترك في الباقة الاحترافية (ما تتقفل لو فضيت)
                if profile?.isPro == true {
                    SwitchRow(label: "👑 طاولة ثابتة بكلمة مرور", isOn: pinned, onChange: { pinned = $0 })
                    if pinned { Field(label: "كلمة المرور (٦ أرقام)", text: $password, digits: 6) }
                }
                if !error.isEmpty { Text(trSpoken(error)).foregroundColor(Palette.goldSoft) }
                MButton(priced("إنشاء الطاولة", 2), .primary, enabled: !busy && (!pinned || password.count == 6)) {
                    busy = true; error = ""
                    Task { @MainActor in
                        do {
                            let pass = pinned && profile?.isPro == true ? String(password.trimmingCharacters(in: .whitespaces).prefix(20)) : nil
                            let name = tableName.trimmingCharacters(in: .whitespaces)
                            let id = try await Tables.create(isPrivate: isPrivate, kind: game, variant: variant, password: pass, title: profile?.isPro == true && !name.isEmpty ? name : nil)
                            Announcer.announce("تم إنشاء الطاولة")
                            openTable(id)
                        } catch {
                            self.error = Tables.error(error, "تعذّر إنشاء الطاولة، حاول مرة أخرى")
                            Announcer.announce(self.error)
                        }
                        busy = false
                    }
                }
            }
            // إيماءة الرجوع (VoiceOver: حرف Z بإصبعين): من إعدادات اللعبة لقائمة الألعاب
            .accessibilityAction(.escape) { backFromSetup() }
        } else {
            Screen {
                TopBar(quick ? "⚡ اللعب السريع" : "اختر اللعبة", onBack: { navigate(.menu) })
                if quick {
                    let offText = "بدون نت: اختر اللعبة وتبدأ على طول مع الروبوتات"
                    Note(net.online ? priced("اختر اللعبة وتدخل على طول", 1) : offText).accessibilityLabel(spokenText(net.online ? pricedSpoken("اختر اللعبة وتدخل على طول") : offText))
                    // مكانها محجوز: الخطأ ما يحرك الألعاب
                    Text(error.isEmpty ? AttributedString(busy ? tr("جارٍ الدخول…") : " ") : trSpoken(error)).font(.system(size: fsT(15), weight: .bold)).foregroundColor(Palette.goldSoft)
                        .frame(maxWidth: .infinity, alignment: .leading).accessibilityHidden(true)
                } else { Spacer().frame(height: 28) }
                GameTile(name: "بلوت", image: "baloot_table") { pick("baloot") }
                GameTile(name: "دومينو", image: "domino_table") { pick("domino") }
                GameTile(name: "جاكارو", image: "jackaroo_table") { pick("jackaroo") }
                GameTile(name: "لودو", image: "ludo_table") { pick("ludo") }
                // ألعاب الورق: نفس بطاقات الألعاب، وبدل الصورة مروحة أوراق
                CardsGameTile(name: "طرنيب", cards: CARD_FANS["tarneeb"]!) { pick("tarneeb") }
                CardsGameTile(name: "تريكس", cards: CARD_FANS["trix"]!) { pick("trix") }
                CardsGameTile(name: "كنكان", cards: CARD_FANS["konkan"]!) { pick("konkan") }
                CardsGameTile(name: "شايب\u{200F}", cards: CARD_FANS["shayeb"]!) { pick("shayeb") }
                // ألعاب الخادم التجريبي (الجديدة): بس وأنت متصل فيه بحساب مسموح
                if features.shownGames.contains("chess") { CardsGameTile(name: "شطرنج", cards: [("♜", ""), ("♚", ""), ("♞", "")]) { pick("chess") } }
                if features.shownGames.contains("pool") { CardsGameTile(name: "بلياردو", cards: [("🎱", "")]) { pick("pool") } }
                if features.shownGames.contains("lono") { CardsGameTile(name: "لونو", cards: CARD_FANS["lono"]!) { pick("lono") } }
                if features.shownGames.contains("n99") { CardsGameTile(name: "99", cards: CARD_FANS["n99"]!) { pick("n99") } }
                if features.shownGames.contains("farkle") { CardsGameTile(name: "فاركل", cards: [("⚅", ""), ("⚀", ""), ("⚄", "")]) { pick("farkle") } }
                if features.shownGames.contains("scopa") { CardsGameTile(name: "سكوبا", cards: CARD_FANS["scopa"]!) { pick("scopa") } }
            }
            .onAppear { features.refresh() }
            // ومن قائمة الألعاب للقائمة الرئيسية
            .accessibilityAction(.escape) { navigate(.menu) }
        }
    }
}

private let STATUS = ["waiting": "في الانتظار", "playing": "قيد اللعب", "finished": "في الانتظار"]

struct JoinTableScreen: View {
    let navigate: (Route) -> Void
    let openTable: (String) -> Void
    /// صور المتجر والفحص: طاولات ثابتة
    var demo: [TableRow]? = nil
    var demoGame: String? = nil
    @State private var rows: [TableRow]?
    @State private var busy = ""
    @State private var reg: ListenerRegistration?
    /// اللعبة المختارة من الشريط (nil = الكل)
    @State private var picked: String?
    /// ضغطة مطولة على طاولة: قائمة الموجودين فيها
    @State private var showing: TableRow?
    /// الضغطة المطولة ما تنحسب ضغطة انضمام بعد ما ترفع إصبعك
    @State private var longPressed: String?
    /// طاولة ثابتة بكلمة مرور: نطلب الكلمة قبل الدخول
    @State private var asking: TableRow?
    @State private var pass = ""
    @State private var passError = ""
    /// طاولة خاصة ضغطتها: نافذة فيها «طلب الانضمام»، وحالة الطلب مكتوبة تحت
    @State private var requesting: TableRow?
    @State private var requestStatus = ""

    /// يرسل طلب الانضمام لمالك الطاولة الخاصة وينتظر رده (قبول = تدخل على طول)، والحالة تنكتب في النافذة
    private func sendJoinRequest(_ r: TableRow) {
        guard busy != r.id else { return }
        busy = r.id
        requestStatus = "جارٍ إرسال الطلب…"
        Task { @MainActor in
            do { try await askPrivateJoin(r.id, onStatus: { requestStatus = $0 }) { id in requesting = nil; openTable(id) } }
            catch { let t = Tables.error(error, "تعذّر إرسال طلب الانضمام"); requestStatus = t; Announcer.announce(t) }
            busy = ""
        }
    }

    var body: some View {
        Screen {
            TopBar("الطاولات النشطة", onBack: { navigate(.menu) }, tabRoot: true)
            if rows == nil { BodyText("جارٍ التحميل…") }
            else {
                let shown = rows!.filter { picked == nil || $0.kind == picked }.count
                GameFilter(rows: rows!, picked: picked) { picked = $0 }
                HStack {
                    Text(trSpoken(picked.map { GAME_NAMES[$0] ?? $0 } ?? "كل الألعاب")).font(.system(size: fsT(17), weight: .bold)).foregroundColor(Palette.text).accessibilityAddTraits(.isHeader)
                    Spacer()
                    if shown > 0 { Text(trSpoken(openTablesText(shown))).font(.system(size: fsT(13))).foregroundColor(Palette.textDim) }
                }
                if shown == 0 {
                    Text(trSpoken(openTablesText(0))).font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.textDim)
                        .frame(maxWidth: .infinity).padding(.vertical, 72)
                }
            }
            ForEach((rows ?? []).filter { picked == nil || $0.kind == picked }) { r in
                let game = gameTitle(r.kind, r.variant)
                // الخاصة والمقفلة بكلمة مرور: اسم اللعبة وصاحبها وحالتها بس (بدون عدد ولا أسماء الموجودين)
                let closed = r.isPrivate || r.locked
                let priv = r.isPrivate && !r.locked
                let tag = r.locked ? "مقفلة بكلمة مرور" : "خاصة"
                let spoken = r.isTour ? "\(r.label)، \(game)\(r.tourVs.isEmpty ? "" : "، \(r.tourVs)")، \(STATUS[r.status] ?? "")، اضغط للتفرج"
                    : closed ? "\(r.label)، \(game)، \(tag)، \(STATUS[r.status] ?? "")\(priv ? "، اضغط لطلب الانضمام" : "")"
                    : "\(r.label)، \(game)، عدد الموجودين \(r.people)، \(STATUS[r.status] ?? "")\(r.quick ? "، اضغط للتفرج" : freeSeatsText(r))"
TableRowCard(r: r, game: game, closed: closed, tag: tag, spoken: spoken, enabled: busy != r.id || priv) {
                    if longPressed == r.id { longPressed = nil; return }
                    if r.locked { pass = ""; passError = ""; asking = r; return }
                    // الخاصة: تنفتح نافذة فيها «طلب الانضمام»
                    if priv { if busy != r.id { requestStatus = "" }; requesting = r; return }
                    busy = r.id
                    Task { @MainActor in
                        do { try await Tables.join(r.id); openTable(r.id) } catch { Announcer.announce(Tables.error(error, "تعذّر الانضمام")) }
                        busy = ""
                    }
                }
                // قارئ الشاشة: «طلب الانضمام» إجراء على الطاولة الخاصة (يرسل على طول)
                .accessibilityAction(named: tr("طلب الانضمام")) { if priv { sendJoinRequest(r) } }
                .simultaneousGesture(LongPressGesture(minimumDuration: 0.5).onEnded { _ in if !closed && !r.isTour { longPressed = r.id; showing = r } })
                .accessibilityAction(named: tr("عرض الموجودين")) { if !closed && !r.isTour { showing = r } }
            }
        }
        .onChange(of: showing?.id) { id in if id == nil { longPressed = nil } }
        .sheet(item: $requesting) { r in
            Sheet(title: r.label, onBack: { requesting = nil }) {
                BodyText("\(gameTitle(r.kind, r.variant))، طاولة خاصة. ترسل طلب انضمام لمالكها، ولو وافق تدخل على طول.")
                // حالة الطلب للمبصر (أُرسل، رفض، انتهى…): فوق الزر، ومكانها محجوز (سطرين) فما يتحرك الزر لما تطلع
                Text(requestStatus.isEmpty ? AttributedString(" ") : trSpoken(requestStatus)).font(.system(size: fsT(15), weight: .bold))
                    .foregroundColor(busy == r.id ? Palette.goldSoft : Color(red: 1, green: 0.42, blue: 0.42))
                    .lineLimit(2, reservesSpace: true)
                    .frame(maxWidth: .infinity, alignment: .leading).accessibilityHidden(true)
                MButton(busy == r.id ? "بانتظار موافقة المالك…" : "طلب الانضمام", .primary, enabled: busy != r.id) { sendJoinRequest(r) }
            }
        }
        .sheet(item: $asking) { r in
            Sheet(title: "كلمة مرور \(r.label)", onBack: { asking = nil }) {
                Field(label: "كلمة المرور (٦ أرقام)", text: $pass, digits: 6)
                if !passError.isEmpty { Text(trSpoken(passError)).foregroundColor(Palette.goldSoft) }
                MButton("دخول", .primary, enabled: !pass.trimmingCharacters(in: .whitespaces).isEmpty && busy.isEmpty) {
                    busy = r.id
                    Task { @MainActor in
                        do { try await Tables.join(r.id, password: pass.trimmingCharacters(in: .whitespaces)); asking = nil; openTable(r.id) }
                        catch { passError = Tables.error(error, "تعذّر الانضمام"); Announcer.announce(passError) }
                        busy = ""
                    }
                }
            }
        }
        .alert(item: $showing) { r in
            Alert(title: Text(trSpoken("الموجودين في \(r.label)")), message: Text(trSpoken(r.membersText)), dismissButton: .default(Text(trSpoken("تم"))))
        }
        // كل الطاولات تطلع، والخاصة مكتوب عليها «خاصة» (بدون عدد ولا أسماء الموجودين)
        .onAppear { if let demo { rows = demo; picked = demoGame; return }; reg = Tables.listen { list in DispatchQueue.main.async { update(list) } } }
        .onDisappear { reg?.remove(); reg = nil }
    }

    /// ترتيب ثابت (والجديدة تظهر فوق)، ولا نحدّث القائمة إلا إذا تغيّر ما يُقرأ، حتى لا يعيد VoiceOver قراءة الطاولة المحددة
    private func update(_ list: [TableRow]) {
        let pos = Dictionary(uniqueKeysWithValues: (rows ?? []).enumerated().map { ($1.id, $0) })
        let sorted = list.enumerated().sorted { a, b in
            // اللي تنتظر لاعبين أول، وبعدها اللي تلعب
            (a.element.status == "playing" ? 1 : 0, pos[a.element.id] ?? -1, a.offset) < (b.element.status == "playing" ? 1 : 0, pos[b.element.id] ?? -1, b.offset)
        }.map(\.element)
        let sig = { (l: [TableRow]) in l.map { "\($0.id)|\($0.label)|\($0.isPrivate)|\($0.people)|\($0.players)|\($0.seats)|\($0.status)|\($0.membersText)" } }
        if rows == nil || sig(sorted) != sig(rows!) { rows = sorted }
    }
}

/// «12 طاولة مفتوحة»
private func openTablesText(_ n: Int) -> String {
    switch n {
    case 0: return "لا يوجد طاولات"
    case 1: return "طاولة مفتوحة واحدة"
    case 2: return "طاولتان مفتوحتان"
    default: return (3...10).contains(n % 100) ? "\(n) طاولات مفتوحة" : "\(n) طاولة مفتوحة"
    }
}

/// شريط الألعاب فوق القائمة: كل لعبة وعدد طاولاتها المفتوحة، والضغطة تعرض طاولاتها بس
private struct GameFilter: View {
    let rows: [TableRow]
    let picked: String?
    let onPick: (String?) -> Void
    @ObservedObject private var features = Features.shared
    /// الترتيب (الأكثر طاولات أول) ينحسب مرة وحدة لما تفتح الصفحة: الألعاب ما تتحرك من مكانها والأعداد تتغير
    @State private var first: [String: Int]

    init(rows: [TableRow], picked: String?, onPick: @escaping (String?) -> Void) {
        self.rows = rows; self.picked = picked; self.onPick = onPick
        _first = State(initialValue: Self.counts(rows))
    }
    private static func counts(_ r: [TableRow]) -> [String: Int] { Dictionary(r.map { ($0.kind, 1) }, uniquingKeysWith: +) }

    var body: some View {
        let counts = Self.counts(rows)
        let all = ["baloot", "domino", "jackaroo", "ludo"] + BETA_GAMES + features.shownGames
        let list = all + counts.keys.filter { !all.contains($0) }.sorted()
        let games = list.enumerated().sorted { (-(first[$0.element] ?? 0), $0.offset) < (-(first[$1.element] ?? 0), $1.offset) }.map(\.element)
        ScrollViewReader { sv in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    GameChip(kind: nil, name: "الكل", count: rows.count, on: picked == nil) { onPick(nil) }
                    ForEach(games, id: \.self) { k in
                        GameChip(kind: k, name: GAME_NAMES[k] ?? k, count: counts[k] ?? 0, on: picked == k) { onPick(k) }.id(k)
                    }
                }
            }
            .onAppear { if let picked { sv.scrollTo(picked, anchor: .center) } }
        }
    }
}

private struct GameChip: View {
    let kind: String?
    let name: String
    let count: Int
    let on: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Group { if let kind { GameIcon(kind: kind, width: 56) } else { Text("🎮").font(.system(size: 26)) } }.frame(width: 56, height: 40)
                Text(trSpoken(name)).font(.system(size: fsT(13), weight: .bold)).foregroundColor(on ? Palette.goldSoft : Palette.text).lineLimit(1)
            }
            .padding(.horizontal, 8).padding(.vertical, 10)
            .frame(minWidth: 76, minHeight: 90)
            .background(RoundedRectangle(cornerRadius: 16).fill(LinearGradient(colors: [Palette.green700, Palette.green800], startPoint: .top, endPoint: .bottom)))
            .background(RoundedRectangle(cornerRadius: 16).fill(Palette.green800))
            .overlay(RoundedRectangle(cornerRadius: 16).fill(Palette.gold.opacity(on ? 0.14 : 0)).allowsHitTesting(false))
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Palette.gold.opacity(on ? 1 : 0.2), lineWidth: on ? 2 : 1))
            .padding(.top, 8).padding(.trailing, 4).padding(.leading, 2)
            // الرقم طالع فوق زاوية البطاقة
            .overlay(alignment: .topTrailing) {
                Text("\(count)").font(.system(size: fsT(12), weight: .heavy)).foregroundColor(Palette.onGold).lineLimit(1)
                    .padding(.horizontal, 6).padding(.vertical, 2).frame(minWidth: 24)
                    .background(Capsule().fill(Palette.gold))
            }
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(name)، \(openTablesText(count))"))
        .accessibilityAddTraits(on ? [.isButton, .isSelected] : .isButton)
        .accessibilityAction { action() }
    }
}

/// رسمة اللعبة بدون خلفية: صورة طاولتها، أو مروحة أوراقها، أو حصان الشطرنج والكرة والنرد
private struct GameIcon: View {
    let kind: String
    let width: CGFloat
    var body: some View {
        if let fan = CARD_FANS[kind] {
            CardFan(cards: fan, scale: width / 135).frame(width: width, height: width * 0.72)
        } else if kind == "pool" || kind == "farkle" {
            Text(kind == "pool" ? "🎱" : "🎲").font(.system(size: width * 0.46))
        } else if let path = Bundle.main.path(forResource: kind == "chess" ? "chess_wn" : "\(kind)_table", ofType: "png", inDirectory: "Media"), let img = UIImage(contentsOfFile: path) {
            Image(uiImage: img).resizable().scaledToFit().frame(width: width, height: width * 0.72)
        }
    }
}

/// «، باقي كرسي واحد» / «، باقي 2 كراسي» للطاولة اللي تنتظر (فاضي لو ما نعرف عدد الكراسي)
func freeSeatsText(_ r: TableRow) -> String {
    let free = r.seats - r.players
    guard r.seats > 0, r.status == "waiting", free > 0 else { return "" }
    return free == 1 ? "، باقي كرسي واحد" : "، باقي \(free) كراسي"
}

/// صورة اللعبة المصغّرة (نفس صور إنشاء الطاولة): صورة الطاولة، أو مروحة الأوراق
struct GameThumb: View {
    let kind: String
    var size: CGFloat = 64
    var body: some View {
        ZStack {
            LinearGradient(colors: [Palette.tileTop, Palette.gold, Palette.tileBottom], startPoint: .top, endPoint: .bottom)
            if ["chess", "pool", "farkle"].contains(kind) { GameIcon(kind: kind, width: size * 0.86) }
            else if let fan = CARD_FANS[kind] {
                CardFan(cards: fan, scale: size / 150).frame(width: size * 0.9, height: size * 0.7)
            } else if let path = Bundle.main.path(forResource: "\(["domino", "jackaroo", "ludo"].contains(kind) ? kind : "baloot")_table", ofType: "png", inDirectory: "Media"),
                      let img = UIImage(contentsOfFile: path) {
                Image(uiImage: img).resizable().scaledToFit().frame(width: size * 0.86, height: size * 0.86)
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size * 0.24))
        .modifier(ThumbDepth(radius: size * 0.24))
        .accessibilityHidden(true)
    }
}

/// بطاقة الطاولة: الذهبية مسطحة بإطار، والمجانية بارزة
private struct CardStyle: ViewModifier {
    func body(content: Content) -> some View {
        if Palette.goldMode {
            content.background(RoundedRectangle(cornerRadius: 18).fill(Palette.green800))
                .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold.opacity(0.18), lineWidth: 1))
        } else { content.raised3d(Raised.dark, Raised.darkEdge, radius: 18, depth: 6) }
    }
}

/// زر البطاقة: الأساسي ذهبي والثاني بإطار (والمجانية بارزة)
private struct ActionStyle: ViewModifier {
    let primary: Bool
    func body(content: Content) -> some View {
        if Palette.goldMode {
            content.background(RoundedRectangle(cornerRadius: 12).fill(primary ? Palette.gold : Color.clear))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold, lineWidth: primary ? 0 : 1))
        } else if primary {
            content.raised3d(Raised.gold, Raised.goldEdge, radius: 12, depth: 4)
        } else {
            content.overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold.opacity(0.5), lineWidth: 1))
                .raised3d(Raised.dark, Raised.darkEdge, radius: 12, depth: 4)
        }
    }
}

/// الذهبية: ظل بس، والمجانية: حافة بارزة تحت الصورة
private struct ThumbDepth: ViewModifier {
    let radius: CGFloat
    func body(content: Content) -> some View {
        if Palette.goldMode { content.shadow(color: .black.opacity(0.35), radius: 4, y: 2) }
        else { content.background(RoundedRectangle(cornerRadius: radius).fill(Raised.goldEdge).offset(y: 5).shadow(color: .black.opacity(0.35), radius: 4, y: 3)).padding(.bottom, 5) }
    }
}

/// طاولة في قائمة الطاولات النشطة: صورة اللعبة، والاسم، واللعبة والحالة والعدد، وزر حسب نوعها
struct TableRowCard: View {
    let r: TableRow
    let game: String
    let closed: Bool
    let tag: String
    let spoken: String
    let enabled: Bool
    let action: () -> Void
    var body: some View {
        let waiting = r.status != "playing"
        let label = r.watchOnly ? "تفرج" : r.locked ? "دخول" : r.isPrivate ? "طلب" : waiting ? "انضمام" : "دخول"
        let primary = !closed && waiting && !r.watchOnly
        let chip = waiting ? Color(red: 0.525, green: 0.89, blue: 0.604) : Color(red: 0.949, green: 0.714, blue: 0.353)
        Button(action: action) {
            HStack(spacing: 12) {
                GameThumb(kind: r.kind)
                VStack(alignment: .leading, spacing: 4) {
                    Text(trSpoken("\(r.locked ? "👑🔑 " : r.isPrivate ? "🔒 " : "")\(r.label)"))
                        .font(.system(size: fsT(15), weight: .heavy)).foregroundColor(Palette.text).lineLimit(1)
                    HStack(spacing: 6) {
                        Text(trSpoken(r.isTour && !r.tourVs.isEmpty ? "\(game) · \(r.tourVs)" : closed ? "\(game) · \(tag)" : game)).font(.system(size: fsT(12))).foregroundColor(Palette.textDim).lineLimit(1)
                        Text(trSpoken(STATUS[r.status] ?? "")).font(.system(size: fsT(11), weight: .bold)).foregroundColor(chip).lineLimit(1)
                            .padding(.horizontal, 8).padding(.vertical, 2).background(chip.opacity(0.16)).clipShape(Capsule())
                        if !closed && !r.isTour && !(waiting && r.seats > 0) { Text("👤 \(r.people)").font(.system(size: fsT(12))).foregroundColor(Palette.textDim).lineLimit(1) }
                    }
                    // الكراسي: المليانة خضراء، والفاضية محفورة (للطاولة العامة اللي تنتظر)
                    if !closed && !r.isTour && waiting && (1...8).contains(r.seats) {
                        HStack(spacing: 4) {
                            ForEach(0..<r.seats, id: \.self) { i in
                                if i < r.players {
                                    Circle().fill(RadialGradient(colors: [Color(red: 0.725, green: 0.961, blue: 0.776), Color(red: 0.271, green: 0.722, blue: 0.384)], center: UnitPoint(x: 0.35, y: 0.3), startRadius: 0, endRadius: 9))
                                        .frame(width: 15, height: 15)
                                } else {
                                    Circle().fill(Color.black.opacity(0.3)).overlay(Circle().stroke(Color.black.opacity(0.4), lineWidth: 1)).frame(width: 15, height: 15)
                                }
                            }
                        }
                        .padding(.top, 2)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Text(trSpoken(label)).font(.system(size: fsT(13), weight: .heavy)).lineLimit(1)
                    .foregroundColor(primary ? Palette.onGold : Palette.goldSoft)
                    .padding(.horizontal, 14).padding(.vertical, 8)
                    .modifier(ActionStyle(primary: primary))
            }
            .padding(10)
            .modifier(CardStyle())
            .contentShape(RoundedRectangle(cornerRadius: 18))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.6)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(spoken))
        .accessibilityAddTraits(.isButton)
    }
}

/// مربع لعبة عريض: اسمها على اليمين وصورتها على اليسار، ويُقرأ زراً واحداً باسم اللعبة
/// بطاقة لعبة ورق: نفس شكل بطاقات الألعاب، وبدل الصورة مروحة ثلاث أوراق
struct CardsGameTile: View {
    let name: String
    let cards: [(String, String)]
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack {
                Text(trSpoken(name)).font(.system(size: fsT(30), weight: .bold)).frame(maxWidth: .infinity, alignment: .leading)
                CardFan(cards: cards, scale: 0.9)
                .frame(width: 130, height: 110)
            }
            .padding(.horizontal, 20)
            .frame(maxWidth: .infinity, minHeight: 150)
        }
        .buttonStyle(RaisedStyle(base: Palette.gold, fg: Palette.onGold))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(name))
        .accessibilityAddTraits(.isButton)
    }
}

/// مروحة ثلاث أوراق (أيقونة ألعاب الورق): نفس أوراق اللعب (البلوت) بالضبط، وتتبع شكل الورق المختار من المظهر، والحجم يتغير بـ scale
struct CardFan: View {
    let cards: [(String, String)]
    var scale: CGFloat = 1
    var body: some View {
        ZStack {
            ForEach(Array(cards.enumerated()), id: \.offset) { i, c in
                CardFace(card: Card(suit: c.1, rank: c.0))
                    .frame(width: 52 * scale, height: 76 * scale)
                    .background(Color.white)
                    .clipShape(RoundedRectangle(cornerRadius: 6 * scale))
                    .overlay(RoundedRectangle(cornerRadius: 6 * scale).stroke(Look.edge, lineWidth: Look.edgeOn ? 2 * scale : 0.5))
                    .shadow(color: .black.opacity(0.35), radius: 3 * scale)
                    .rotationEffect(.degrees(Double(i - 1) * 14), anchor: UnitPoint(x: 0.5, y: 1.2))
                    .offset(x: CGFloat(i - 1) * 24 * scale, y: i == 1 ? -5 * scale : 0)
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
    }
}

/// أوراق مروحة كل لعبة ورق (نفسها في قائمة الألعاب العادية والذهبية)
let CARD_FANS: [String: [(String, String)]] = [
    "tarneeb": [("A", "S"), ("K", "H"), ("7", "D")],
    "trix": [("K", "H"), ("Q", "S"), ("J", "D")],
    "konkan": [("5", "C"), ("6", "C"), ("JK", "")],
    "shayeb": [("Q", "D"), ("Q", "C"), ("K", "H")],
    "lono": [("7", "H"), ("A", "D"), ("4", "S")],
    "n99": [("9", "C"), ("K", "S"), ("10", "H")],
    "scopa": [("7", "D"), ("A", "C"), ("K", "H")],
]

struct GameTile: View {
    let name: String
    let image: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack {
                Text(trSpoken(name)).font(.system(size: fsT(30), weight: .bold)).frame(maxWidth: .infinity, alignment: .leading)
                if let path = Bundle.main.path(forResource: image, ofType: "png", inDirectory: "Media"), let img = UIImage(contentsOfFile: path) {
                    Image(uiImage: img).resizable().scaledToFit().frame(height: 128)
                }
            }
            .padding(.horizontal, 20)
            .frame(maxWidth: .infinity, minHeight: 150)
        }
        .buttonStyle(RaisedStyle(base: Palette.gold, fg: Palette.onGold))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(name))
        .accessibilityAddTraits(.isButton)
    }
}

/// الشعار بتاج ذهبي فوقه وتحته «اشترك الآن»: يفتح الباقة الاحترافية
private struct CrownLogo: View {
    let isPro: Bool
    let open: () -> Void
    var body: some View {
        let label = isPro ? "باقتك الاحترافية" : "اشترك الآن"
        Button(action: open) {
            VStack(spacing: 10) {
                ZStack(alignment: .top) {
                    Logo(size: 160).padding(.top, 44)
                    Crown().frame(width: 104, height: 64)
                }
                Text(trSpoken(label)).font(.system(size: fsT(22), weight: .heavy)).foregroundColor(Palette.gold)
            }
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(isPro ? label : "\(label)، الباقة الاحترافية"))
        .accessibilityAddTraits(.isButton)
    }
}

/// تاج ذهبي مرسوم: خمس رؤوس عليها جواهر، وشريط بجوهرة حمراء في النص
private struct Crown: View {
    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height
            let gold = GraphicsContext.Shading.linearGradient(
                Gradient(colors: [Color(red: 1, green: 0.92, blue: 0.66), Color(red: 0.89, green: 0.73, blue: 0.23), Color(red: 0.61, green: 0.48, blue: 0.12)]),
                startPoint: .zero, endPoint: CGPoint(x: 0, y: h))
            let edge = Color(red: 0.35, green: 0.27, blue: 0.06)
            var body = Path()
            body.move(to: CGPoint(x: w * 0.08, y: h * 0.74))
            for (x, y) in [(0.03, 0.22), (0.28, 0.50), (0.5, 0.08), (0.72, 0.50), (0.97, 0.22), (0.92, 0.74)] { body.addLine(to: CGPoint(x: w * x, y: h * y)) }
            body.closeSubpath()
            ctx.fill(body, with: gold)
            ctx.stroke(body, with: .color(edge), lineWidth: 1)
            let band = Path(roundedRect: CGRect(x: w * 0.07, y: h * 0.72, width: w * 0.86, height: h * 0.25), cornerRadius: h * 0.06)
            ctx.fill(band, with: gold)
            ctx.stroke(band, with: .color(edge), lineWidth: 1)
            let g = ctx
            func dot(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat, _ c: Color, ring: Bool = false) {
                let p = Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2))
                g.fill(p, with: .color(c))
                if ring { g.stroke(p, with: .color(edge), lineWidth: 0.8) }
            }
            for (x, y) in [(0.03, 0.22), (0.5, 0.08), (0.97, 0.22)] { dot(w * x, h * y, w * 0.055, Color(red: 1, green: 0.96, blue: 0.8), ring: true) }
            dot(w * 0.5, h * 0.845, h * 0.08, Color(red: 0.75, green: 0.09, blue: 0.17))
            dot(w * 0.27, h * 0.845, h * 0.055, Color(red: 0.12, green: 0.44, blue: 0.75))
            dot(w * 0.73, h * 0.845, h * 0.055, Color(red: 0.12, green: 0.44, blue: 0.75))
        }
        .accessibilityHidden(true)
    }
}
