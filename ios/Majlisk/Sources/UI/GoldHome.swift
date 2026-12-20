import SwiftUI

/// اللعبة اللي اختارها من الواجهة الذهبية: شاشة إنشاء الطاولة تفتح عليها مباشرة
enum PendingGame { static var game: String? }

/// طاولة مجسمة صغيرة (حافة خشب، ولباد أخضر، وورقتين)
private struct MiniTable: View {
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 34)
                .fill(LinearGradient(colors: [Color(red: 0.63, green: 0.42, blue: 0.2), Color(red: 0.29, green: 0.18, blue: 0.07)], startPoint: .top, endPoint: .bottom))
                .overlay(
                    RoundedRectangle(cornerRadius: 26)
                        .fill(RadialGradient(colors: [Color(red: 0.18, green: 0.65, blue: 0.48), Color(red: 0.06, green: 0.29, blue: 0.22)], center: .center, startRadius: 0, endRadius: 140))
                        .padding(9)
                )
                .overlay(
                    ZStack {
                        RoundedRectangle(cornerRadius: 5).fill(Color(white: 0.98)).frame(width: 30, height: 42).rotationEffect(.degrees(-10)).offset(x: -12)
                        RoundedRectangle(cornerRadius: 5).fill(Color(white: 0.98)).frame(width: 30, height: 42).rotationEffect(.degrees(8)).offset(x: 12)
                    }
                    .shadow(color: .black.opacity(0.4), radius: 3, y: 3)
                )
                .frame(width: 250, height: 130)
                .rotation3DEffect(.degrees(48), axis: (x: 1, y: 0, z: 0), perspective: 0.6)
                .shadow(color: .black.opacity(0.6), radius: 14, y: 16)
        }
        .accessibilityHidden(true)
    }
}

private struct GameCard: View {
    let name: String
    let icon: String
    let featured: Bool
    /// ألعاب الورق: نفس مروحة الأوراق اللي في القائمة العادية (مصغّرة)
    var fan: [(String, String)]? = nil
    /// البلوت والدومينو والجاكارو واللودو: نفس صورة الطاولة اللي في القائمة العادية (مصغّرة)
    var image: String? = nil
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading) {
                if let fan { CardFan(cards: fan, scale: 0.42).frame(width: 64, height: 46).glassIcon() }
                else if let image, let path = Bundle.main.path(forResource: image, ofType: "png", inDirectory: "Media"), let img = UIImage(contentsOfFile: path) {
                    Image(uiImage: img).resizable().scaledToFit().frame(height: 46).glassIcon().accessibilityHidden(true)
                }
                else { Text(trSpoken(icon)).font(.system(size: fsT(28))).glassIcon() }
                Spacer()
                Text(trSpoken(name)).font(.system(size: fsT(18), weight: .heavy)).foregroundColor(Pro.cream)
            }
            .frame(maxWidth: .infinity, minHeight: 104, alignment: .leading).padding(14)
            .background(LinearGradient(colors: featured && UiTheme.cur.glassy ? [Color.white.opacity(0.22), Color.white.opacity(0.08)] : featured ? [Color(red: 0.12, green: 0.48, blue: 0.35), Color(red: 0.07, green: 0.28, blue: 0.21)] : (UiTheme.glass ? [UiTheme.card2, UiTheme.card] : [UiTheme.cur.gameA, UiTheme.cur.gameB]), startPoint: .topLeading, endPoint: .bottomTrailing))
            .clipShape(RoundedRectangle(cornerRadius: 20))
            .overlay(RoundedRectangle(cornerRadius: 20).stroke(Pro.goldLight.opacity(0.22), lineWidth: 1))
            .shadow(color: .black.opacity(0.5), radius: 10, y: 8)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText("طاولة \(name)"))
    }
}

/// «متصل واحد» / «5 متصلين»
func onlineFriendsText(_ n: Int) -> String { n == 1 ? "متصل واحد" : "\(n) متصلين" }

private struct NavItem: View {
    let icon: String
    let label: String
    var active = false
    /// رقم على التبويب (أصدقائك المتصلين)، وينقرأ مع اسمه: «الأصدقاء، 5 متصلين»
    var badge = 0
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            VStack(spacing: 3) {
                Text(trSpoken(icon)).font(.system(size: fsT(20))).glassIcon().padding(.horizontal, 10)
                    .overlay(alignment: .topTrailing) {
                        if badge > 0 {
                            Text(badge > 99 ? "99+" : "\(badge)").font(.system(size: fsT(10), weight: .heavy)).foregroundColor(.white).lineLimit(1)
                                .padding(.horizontal, 4).frame(minWidth: 18, minHeight: 18)
                                .background(Capsule().fill(Color(red: 0.184, green: 0.659, blue: 0.31)))
                                .overlay(Capsule().stroke(UiTheme.cur.card, lineWidth: 1.5))
                                .offset(x: 4, y: -4)
                        }
                    }
                Text(trSpoken(label)).font(.system(size: fsT(10), weight: .bold)).lineLimit(1).minimumScaleFactor(0.8).foregroundColor(active ? Pro.goldLight : Pro.dim)
            }
            .frame(maxWidth: .infinity, minHeight: 56)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText(badge > 0 ? "\(label)، \(onlineFriendsText(badge))" : label))
        .accessibilityAddTraits(active ? [.isSelected] : [])
    }
}

/// الواجهة الذهبية: الشاشة الرئيسية للمشترك في الباقة الاحترافية (تفتح على طول أول ما يفتح التطبيق)
struct GoldMenuScreen: View {
    @ObservedObject private var net = Net.shared
    let profile: Profile?
    let openTable: (String) -> Void
    let navigate: (Route) -> Void
    @State private var getCoins = false
    @ObservedObject private var theme = UiTheme.shared
    @ObservedObject private var bowlingFeatures = Features.shared

    private func play(_ game: String?) { PendingGame.game = game; navigate(.createTable) }

    var body: some View {
        ZStack {
            GoldBackdrop().ignoresSafeArea()
            ScrollView {
                VStack(spacing: 16) {
                    // الرأس: صورتك بإطار ذهبي، واسمك، وعضو ذهبي، والرصيد
                    HStack(spacing: 12) {
                        // شكل بس (الملف الشخصي من «حسابي» تحت)
                        Avatar(uid: Session.shared.uid, name: profile?.username ?? "", size: 50)
                            .padding(3)
                            .overlay(Circle().stroke(AngularGradient(colors: [Pro.goldLight, Pro.goldDark, Pro.goldLight, Pro.gold, Pro.goldLight], center: .center), lineWidth: 3))
                            .accessibilityHidden(true)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(trSpoken(profile?.username ?? "")).font(.system(size: fsT(18), weight: .heavy)).foregroundColor(Pro.cream).lineLimit(1).accessibilityAddTraits(.isHeader)
                            Text(trSpoken("👑 عضو ذهبي")).font(.system(size: fsT(12), weight: .bold)).foregroundColor(Pro.goldLight)
                        }
                        Spacer()
                        VStack(spacing: 6) {
                        Button { if net.online { getCoins = true } else { Announcer.announce(NEEDS_NET) } } label: {
                            Text(trSpoken(profile?.unlimited == true ? "🪙 ∞" : "🪙 \(profile?.coins.map(String.init) ?? "…")"))
                                .font(.system(size: fsT(15), weight: .heavy)).foregroundColor(Pro.cream)
                                .padding(.horizontal, 14).padding(.vertical, 8)
                                .background(LinearGradient(colors: [UiTheme.card2, UiTheme.card], startPoint: .top, endPoint: .bottom))
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel(spokenText("رصيدك \(profile?.coins.map(String.init) ?? "") عملة، الحصول على عملات"))
                        // المتصدرين: تحت العملات
                        if net.online { LeadersButton().padding(.top, 6); NotesBell() }
                        }
                    }
                    // المتصلون (مباشر): الضغط يوديك للطاولات
                    Group {
                        if net.online { OnlineLine(openTable: openTable) { navigate(.joinTable) } }
                        else { Text(tr(NEEDS_NET)).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Palette.textDim) }
                    }
                        .frame(maxWidth: .infinity, alignment: .leading).padding(14)
                        .background(UiTheme.card).clipShape(RoundedRectangle(cornerRadius: 16))
                        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Pro.goldLight.opacity(0.18), lineWidth: 1))
                    // أبطال الشهر الماضي (أول ٣ أيام من الشهر)
                    if net.online { HomeChampions() }
                    // الألعاب
                    HStack {
                        Text(trSpoken("الألعاب")).font(.system(size: fsT(17), weight: .heavy)).foregroundColor(Pro.cream).padding(.vertical, 8).accessibilityAddTraits(.isHeader)
                        Spacer()
                        // «انضمام إلى طاولة» انشال: تبويب «الطاولات» تحت يكفي
                    }
                    HStack(spacing: 14) {
                        GameCard(name: "بلوت", icon: "🃏", featured: false, image: "baloot_table") { play("baloot") }
                        GameCard(name: "دومينو", icon: "🁫", featured: false, image: "domino_table") { play("domino") }
                    }
                    HStack(spacing: 14) {
                        GameCard(name: "جاكارو", icon: "🎯", featured: false, image: "jackaroo_table") { play("jackaroo") }
                        GameCard(name: "لودو", icon: "🎲", featured: false, image: "ludo_table") { play("ludo") }
                    }
                    // ألعاب الورق الجديدة
                    HStack(spacing: 14) {
                        GameCard(name: "طرنيب", icon: "♠️", featured: false, fan: CARD_FANS["tarneeb"]) { play("tarneeb") }
                        GameCard(name: "تريكس", icon: "♥️", featured: false, fan: CARD_FANS["trix"]) { play("trix") }
                    }
                    HStack(spacing: 14) {
                        GameCard(name: "كنكان", icon: "♦️", featured: false, fan: CARD_FANS["konkan"]) { play("konkan") }
                        GameCard(name: "شايب", icon: "👴", featured: false, fan: CARD_FANS["shayeb"]) { play("shayeb") }
                    }
                    // ألعاب الخادم التجريبي (البولينج والشطرنج): بس وأنت متصل فيه بحساب مسموح
                    let tiles = STAGING_CARD_GAMES.filter { bowlingFeatures.stagingGames.contains($0) }
                    ForEach(Array(stride(from: 0, to: tiles.count, by: 2)), id: \.self) { i in
                        HStack(spacing: 14) {
                            ForEach(tiles[i..<min(i + 2, tiles.count)], id: \.self) { g in
                                switch g {
                                case "chess": GameCard(name: "شطرنج", icon: "♞", featured: false) { play("chess") }
                                case "farkle": GameCard(name: "فاركل", icon: "🎲", featured: false) { play("farkle") }
                                case "lono": GameCard(name: "لونو", icon: "🎴", featured: false) { play("lono") }
                                default: GameCard(name: GAME_NAMES[g] ?? "", icon: "🃏", featured: false, fan: CARD_FANS[g]) { play(g) }
                                }
                            }
                            if tiles.count - i < 2 { Color.clear.frame(maxWidth: .infinity, minHeight: 104).accessibilityHidden(true) }
                        }
                    }
                }
                .padding(.horizontal, 18).padding(.vertical, 12)
            }
            .modifier(BounceOnlyWhenScrolls())
        }
        .foregroundColor(Pro.cream)
        .environment(\.layoutDirection, I18n.direction)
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

/// التبويبات اللي تبقى علاماتها ثابتة تحت عند المشترك
let goldTabs: Set<Route> = [.menu, .friends, .joinTable, .tours, .more, .look, .pro, .profile, .settings]

/// الصفحات اللي تفتح من «المزيد» (تبويب «المزيد» يبقى محدد فيها)
let morePages: Set<Route> = [.more, .look, .pro, .profile, .settings]

/// الواجهة الذهبية: الصفحة فوق، وعلامات التبويب ثابتة تحت في كل التبويبات
struct GoldTabs<Content: View>: View {
    @ObservedObject private var net = Net.shared
    @ObservedObject private var hub = Hub.shared
    @ObservedObject private var theme = UiTheme.shared
    let current: Route
    let navigate: (Route) -> Void
    @ViewBuilder let content: () -> Content
    var body: some View {
        VStack(spacing: 0) {
            content().frame(maxHeight: .infinity).environment(\.inGoldTabs, true)
            HStack(spacing: 0) {
                NavItem(icon: "🏠", label: "الرئيسية", active: current == .menu) { navigate(.menu) }
                NavItem(icon: "👥", label: "الأصدقاء", active: current == .friends, badge: hub.friendsOnline ?? 0) { navigate(.friends) }.needsNet(!net.online, "الأصدقاء")
                NavItem(icon: "🎴", label: "الطاولات", active: current == .joinTable) { navigate(.joinTable) }.needsNet(!net.online, "الطاولات")
                // البطولات: على السيرفر التجريبي بس لين تنعتمد
                if Server.staging { NavItem(icon: "🏆", label: "البطولات", active: current == .tours) { navigate(.tours) }.needsNet(!net.online, "البطولات") }
                NavItem(icon: "☰", label: "المزيد", active: morePages.contains(current)) { navigate(.more) }
            }
            .padding(.top, 4)
            .background(
                LinearGradient(colors: [UiTheme.cur.card2, UiTheme.cur.card], startPoint: .top, endPoint: .bottom)
                    .clipShape(RoundedRectangle(cornerRadius: 22))
                    .ignoresSafeArea(edges: .bottom)
            )
            .environment(\.layoutDirection, I18n.direction)
            .accessibilityElement(children: .contain)
        }
        .background(Pro.deep.ignoresSafeArea())
    }
}


/// «المزيد»: حسابي، والباقة، والشكل، والإعدادات
struct MoreScreen: View {
    @ObservedObject private var net = Net.shared
    let navigate: (Route) -> Void
    var body: some View {
        Screen {
            TopBar("المزيد", onBack: { navigate(.menu) }, tabRoot: true)
            MoreRow(icon: "👤", label: "حسابي") { navigate(.profile) }
            MoreRow(icon: "👑", label: "الباقة") { navigate(.pro) }.needsNet(!net.online, "الباقة")
            MoreRow(icon: "🎨", label: "المظهر") { navigate(.look) }
            MoreRow(icon: "⚙️", label: "الإعدادات") { navigate(.settings) }
        }
    }
}

private struct MoreRow: View {
    let icon: String
    let label: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Text(icon).font(.system(size: fs(22)))
                Text(trSpoken(label)).font(.system(size: fs(16), weight: .bold)).foregroundColor(Color(red: 0xF4 / 255, green: 0xEF / 255, blue: 0xE2 / 255))
                    .frame(maxWidth: .infinity, alignment: .leading)
                Text(I18n.direction == .rightToLeft ? "‹" : "›").font(.system(size: fs(22), weight: .bold)).foregroundColor(Pro.goldLight)
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 58)
            .background(UiTheme.card)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Pro.goldLight.opacity(0.18), lineWidth: 1))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(label))
        .accessibilityAddTraits(.isButton)
    }
}
