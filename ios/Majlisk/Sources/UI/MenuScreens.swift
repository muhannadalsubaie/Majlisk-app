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

struct MainMenuScreen: View {
    let profile: Profile?
    var openTable: (String) -> Void = { _ in }
    let navigate: (Route) -> Void
    @State private var getCoins = false
    var body: some View {
        Screen(scroll: false) {
            HStack(spacing: 10) {
                // صورتك الدائرية: شكل بس (الملف الشخصي من زره تحت)
                Avatar(uid: Session.shared.uid, name: profile?.username ?? "", size: 48).accessibilityHidden(true)
                VStack(alignment: .leading) {
                    Title("مجلسك")
                    if let name = profile?.username, !name.isEmpty { Note("أهلاً \(name)") }
                    // عدد المتصلين في التطبيق كله (مباشر)، والضغط يوديك للطاولات
                    OnlineLine(openTable: openTable) { navigate(.joinTable) }
                }
                Spacer()
                CoinsBadge(profile: profile)
            }
            // شعار التطبيق في المنتصف، والقائمة في أسفل الشاشة
            // الباقة الاحترافية: تاج ذهبي فوق الشعار وتحته «اشترك الآن» لغير المشترك بس (المشترك له واجهته الذهبية)، والضغط يفتح المزايا
            HStack {
                Spacer()
                if profile?.proAccess == true && profile?.isPro != true { CrownLogo(isPro: false) { navigate(.pro) } }
                else { Logo(size: 180) }
                Spacer()
            }.frame(maxHeight: .infinity)
            MButton("إنشاء طاولة", .primary) { navigate(.createTable) }
            MButton("انضمام إلى طاولة", .primary) { navigate(.joinTable) }
            MButton("الأصدقاء") { navigate(.friends) }
            MButton("الحصول على عملات 🪙") { getCoins = true }
            MButton("حسابي") { navigate(.profile) }
            MButton("الإعدادات") { navigate(.settings) }
        }
        .sheet(isPresented: $getCoins) {
            Sheet(title: "الحصول على عملات") {
                MButton("شراء عملات", .primary) { getCoins = false; navigate(.shop) }
                MButton("مشاهدة إعلان (+2 🪙)", .primary, label: "مشاهدة إعلان للحصول على عملتين") {
                    getCoins = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { Ads.watch() }
                }
                MButton("إلغاء") { getCoins = false }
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
    @State private var picked: String? = { defer { PendingGame.game = nil }; return PendingGame.game }()
    @State private var variant = "classic"
    @State private var isPrivate = false
    @State private var pinned = false
    @State private var password = ""
    @State private var tableName = ""
    @State private var busy = false
    @State private var error = ""

    var body: some View {
        if let game = picked {
            Screen {
                TopBar("طاولة \(gameTitle(game, variant))", onBack: { picked = nil })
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
                MButton("إنشاء الطاولة (2 🪙)", .primary, enabled: !busy && (!pinned || password.count == 6)) {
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
            .accessibilityAction(.escape) { picked = nil }
        } else {
            Screen {
                TopBar("اختر اللعبة", onBack: { navigate(.menu) })
                Spacer().frame(height: 28)
                GameTile(name: "بلوت", image: "baloot_table") { picked = "baloot"; variant = "classic" }
                GameTile(name: "دومينو", image: "domino_table") { picked = "domino"; variant = "classic" }
                GameTile(name: "جاكارو", image: "jackaroo_table") { picked = "jackaroo"; variant = "classic" }
                GameTile(name: "لودو", image: "ludo_table") { picked = "ludo"; variant = "classic" }
                // ألعاب الورق: نفس بطاقات الألعاب، وبدل الصورة مروحة أوراق
                CardsGameTile(name: "طرنيب", cards: CARD_FANS["tarneeb"]!) { picked = "tarneeb"; variant = "classic" }
                CardsGameTile(name: "تريكس", cards: CARD_FANS["trix"]!) { picked = "trix"; variant = "classic" }
                CardsGameTile(name: "كنكان", cards: CARD_FANS["konkan"]!) { picked = "konkan"; variant = "classic" }
                CardsGameTile(name: "شايب", cards: CARD_FANS["shayeb"]!) { picked = "shayeb"; variant = "classic" }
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
    @State private var rows: [TableRow]?
    @State private var busy = ""
    @State private var reg: ListenerRegistration?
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
            else if rows!.isEmpty { BodyText("لا توجد طاولات الآن — أنشئ طاولة جديدة.") }
            ForEach(rows ?? []) { r in
                let game = gameTitle(r.kind, r.variant)
                // الخاصة والمقفلة بكلمة مرور: اسم اللعبة وصاحبها وحالتها بس (بدون عدد ولا أسماء الموجودين)
                let closed = r.isPrivate || r.locked
                let priv = r.isPrivate && !r.locked
                let tag = r.locked ? "مقفلة بكلمة مرور" : "خاصة"
                let spoken = closed ? "\(r.label)، \(game)، \(tag)، \(STATUS[r.status] ?? "")\(priv ? "، اضغط لطلب الانضمام" : "")"
                    : "\(r.label)، \(game)، عدد الموجودين \(r.people)، \(STATUS[r.status] ?? "")"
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
                .simultaneousGesture(LongPressGesture(minimumDuration: 0.5).onEnded { _ in if !closed { longPressed = r.id; showing = r } })
                .accessibilityAction(named: tr("عرض الموجودين")) { if !closed { showing = r } }
            }
        }
        .onChange(of: showing?.id) { id in if id == nil { longPressed = nil } }
        .sheet(item: $requesting) { r in
            Sheet(title: r.label) {
                BodyText("\(gameTitle(r.kind, r.variant))، طاولة خاصة. ترسل طلب انضمام لمالكها، ولو وافق تدخل على طول.")
                MButton(busy == r.id ? "بانتظار موافقة المالك…" : "طلب الانضمام", .primary, enabled: busy != r.id) { sendJoinRequest(r) }
                // حالة الطلب للمبصر (أُرسل، رفض، انتهى…)
                if !requestStatus.isEmpty {
                    Text(trSpoken(requestStatus)).font(.system(size: fsT(15), weight: .bold))
                        .foregroundColor(busy == r.id ? Palette.goldSoft : Color(red: 1, green: 0.42, blue: 0.42))
                        .frame(maxWidth: .infinity, alignment: .leading).accessibilityHidden(true)
                }
                MButton("إغلاق") { requesting = nil }
            }
        }
        .sheet(item: $asking) { r in
            Sheet(title: "كلمة مرور \(r.label)") {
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
                MButton("إلغاء") { asking = nil }
            }
        }
        .alert(item: $showing) { r in
            Alert(title: Text(trSpoken("الموجودين في \(r.label)")), message: Text(trSpoken(r.membersText)), dismissButton: .default(Text(trSpoken("تم"))))
        }
        // كل الطاولات تطلع، والخاصة مكتوب عليها «خاصة» (بدون عدد ولا أسماء الموجودين)
        .onAppear { reg = Tables.listen { list in DispatchQueue.main.async { update(list) } } }
        .onDisappear { reg?.remove(); reg = nil }
    }

    /// ترتيب ثابت (والجديدة تظهر فوق)، ولا نحدّث القائمة إلا إذا تغيّر ما يُقرأ، حتى لا يعيد VoiceOver قراءة الطاولة المحددة
    private func update(_ list: [TableRow]) {
        let pos = Dictionary(uniqueKeysWithValues: (rows ?? []).enumerated().map { ($1.id, $0) })
        let sorted = list.enumerated().sorted { (pos[$0.element.id] ?? -1, $0.offset) < (pos[$1.element.id] ?? -1, $1.offset) }.map(\.element)
        let sig = { (l: [TableRow]) in l.map { "\($0.id)|\($0.label)|\($0.isPrivate)|\($0.people)|\($0.status)|\($0.membersText)" } }
        if rows == nil || sig(sorted) != sig(rows!) { rows = sorted }
    }
}

/// صورة اللعبة المصغّرة (نفس صور إنشاء الطاولة): صورة الطاولة، أو مروحة الأوراق
struct GameThumb: View {
    let kind: String
    var size: CGFloat = 64
    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red: 0.886, green: 0.769, blue: 0.369), Palette.gold, Color(red: 0.682, green: 0.557, blue: 0.176)], startPoint: .top, endPoint: .bottom)
            if let fan = CARD_FANS[kind] {
                CardFan(cards: fan, scale: size / 150).frame(width: size * 0.9, height: size * 0.7)
            } else if let path = Bundle.main.path(forResource: "\(["domino", "jackaroo", "ludo"].contains(kind) ? kind : "baloot")_table", ofType: "png", inDirectory: "Media"),
                      let img = UIImage(contentsOfFile: path) {
                Image(uiImage: img).resizable().scaledToFit().frame(width: size * 0.86, height: size * 0.86)
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size * 0.24))
        .shadow(color: .black.opacity(0.35), radius: 4, y: 2)
        .accessibilityHidden(true)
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
        let label = r.locked ? "دخول" : r.isPrivate ? "طلب" : waiting ? "انضمام" : "دخول"
        let primary = !closed && waiting
        let chip = waiting ? Color(red: 0.525, green: 0.89, blue: 0.604) : Color(red: 0.949, green: 0.714, blue: 0.353)
        Button(action: action) {
            HStack(spacing: 12) {
                GameThumb(kind: r.kind)
                VStack(alignment: .leading, spacing: 4) {
                    Text(trSpoken("\(r.locked ? "👑🔑 " : r.isPrivate ? "🔒 " : "")\(r.label)"))
                        .font(.system(size: fsT(15), weight: .heavy)).foregroundColor(Palette.text).lineLimit(1)
                    HStack(spacing: 6) {
                        Text(trSpoken(closed ? "\(game) · \(tag)" : game)).font(.system(size: fsT(12))).foregroundColor(Palette.textDim).lineLimit(1)
                        Text(trSpoken(STATUS[r.status] ?? "")).font(.system(size: fsT(11), weight: .bold)).foregroundColor(chip).lineLimit(1)
                            .padding(.horizontal, 8).padding(.vertical, 2).background(chip.opacity(0.16)).clipShape(Capsule())
                        if !closed { Text("👤 \(r.people)").font(.system(size: fsT(12))).foregroundColor(Palette.textDim).lineLimit(1) }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Text(trSpoken(label)).font(.system(size: fsT(13), weight: .heavy)).lineLimit(1)
                    .foregroundColor(primary ? Palette.green900 : Palette.goldSoft)
                    .padding(.horizontal, 14).padding(.vertical, 8)
                    .background(RoundedRectangle(cornerRadius: 12).fill(primary ? Palette.gold : Color.clear))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold, lineWidth: primary ? 0 : 1))
            }
            .padding(10)
            .background(RoundedRectangle(cornerRadius: 18).fill(Palette.green800))
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold.opacity(0.18), lineWidth: 1))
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
        .buttonStyle(RaisedStyle(base: Palette.gold, fg: Palette.green900))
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
                    .overlay(RoundedRectangle(cornerRadius: 6 * scale).stroke(Look.edge, lineWidth: Look.pro && Look.shared.cardEdge > 0 ? 2 * scale : 0.5))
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
        .buttonStyle(RaisedStyle(base: Palette.gold, fg: Palette.green900))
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
