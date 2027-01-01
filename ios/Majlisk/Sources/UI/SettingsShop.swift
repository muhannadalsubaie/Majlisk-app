import SwiftUI

/// الإعدادات: تُفتح من القائمة الرئيسية كشاشة، أو من قائمة الطاولة (embedded) دون مغادرة الطاولة.
/// مقسمة أقسام تنفتح وتنقفل. الخروج وحذف الحساب في «حسابي».
struct SettingsScreen: View {
    let embedded: Bool
    var startOpen: String? = nil
    let onBack: () -> Void
    @State private var muted = Prefs.muted
    @ObservedObject private var i18nNames = I18n.shared
    @ObservedObject private var uiTheme = UiTheme.shared
    @ObservedObject private var look = Look.shared
    @State private var annText = ""
    @State private var annMsg = ""
    @ObservedObject private var chatSettings = ChatSettings.shared
    @ObservedObject private var mutes = Mutes.shared
    @ObservedObject private var bots = BotSettings.shared
    @State private var support = false
    @State private var guideOpen = false
    @State private var open: String?
    @State private var privacy = false
    @ObservedObject private var session = Session.shared
    @ObservedObject private var features = Features.shared
    @ObservedObject private var server = ServerState.shared

    var body: some View {
        content.onAppear { if open == nil, let startOpen { open = startOpen } }
    }

    @ViewBuilder private var content: some View {
        if support { SupportScreen(dev: session.profile?.dev == true || session.profile?.support == true || session.profile?.unlimited == true) { support = false } } else {
            settings
        }
    }

    /// قسم واحد مفتوح بالمرة (الضغط على المفتوح يقفله)
    private func toggle(_ k: String) { open = open == k ? nil : k }

    @ViewBuilder private var settings: some View {
        Screen {
            TopBar("الإعدادات", onBack: onBack)
            FoldSection(icon: "🌐", title: "اللغة", open: open == "lang", onToggle: { toggle("lang") }) {
                HStack { LanguageButton(); Spacer() }
            }
            FoldSection(icon: "🔊", title: "الصوت", open: open == "sound", onToggle: { toggle("sound") }) {
                SwitchRow(label: "كتم عام لجميع الأصوات", isOn: muted, onChange: { muted = $0; Prefs.muted = $0 })
                // كل مجموعة أصوات لحالها: تشغيل وإيقاف، ومستوى صوتها (70% المستوى الأصلي، كل خطوة 5%)
                ForEach(SoundGroup.allCases) { SoundGroupRow(group: $0) }
            }
            FoldSection(icon: "🤖", title: "سرعة الروبوتات", open: open == "bots", onToggle: { toggle("bots") }) {
                ForEach(BotPace.allCases, id: \.self) { p in
                    SwitchRow(label: p.label, isOn: bots.pace == p, onChange: { if $0 { bots.set(p) } })
                }
            }
            FoldSection(icon: "💬", title: "الدردشة الكتابية", open: open == "chat", onToggle: { toggle("chat") }) {
                // اختيارك أنت فقط: ما يأثر على باقي اللاعبين
                ForEach(ChatMode.allCases, id: \.self) { m in
                    SwitchRow(label: m.label, isOn: chatSettings.mode == m, onChange: { if $0 { chatSettings.set(m) } })
                }
            }
            FoldSection(icon: "🔇", title: "المكتومين عندك", open: open == "mutes", onToggle: { toggle("mutes") }) {
                // الكتم الشخصي: ما تسمعهم ولا تشوف كتابتهم في أي طاولة، والباقين عادي
                Note(mutes.list.isEmpty ? "ما كتمت أحد. تكتم أي شخص من قائمته في الطاولة (اضغط اسمه)." : "ما تسمعهم ولا تشوف كتابتهم في أي طاولة، وهم ما يدرون.")
                ForEach(mutes.list.keys.sorted(), id: \.self) { u in
                    let n = mutes.list[u] ?? ""
                    HStack {
                        Text(n.isEmpty ? "لاعب" : n).foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                        SmallButton("إلغاء الكتم", label: "إلغاء كتم \(n.isEmpty ? "اللاعب" : n)") { Mutes.shared.set(u, name: n, on: false) }
                    }
                }
            }
            FoldSection(icon: "🏷️", title: "تسميات الأوراق", open: open == "names", onToggle: { toggle("names") }) {
                // أسماء الأوراق والأنواع في كل الألعاب (العرض وقارئ الشاشة)
                SwitchRow(label: "تسميات خليجية (أكة، شايب، بنت، ولد…)", isOn: i18nNames.cardNames == "gulf", onChange: { if $0 { I18n.shared.setCardNames("gulf") } })
                SwitchRow(label: "تسميات شامية (قص، كبة، ديناري، بستوني، سنك…)", isOn: i18nNames.cardNames == "levant", onChange: { if $0 { I18n.shared.setCardNames("levant") } })
            }
            // غير المشترك: مظهر التطبيق وشكل الورق من هنا (المشترك عنده صفحة «الشكل» كاملة)
            if session.profile?.isPro != true {
                FoldSection(icon: "🎨", title: "مظهر التطبيق", open: open == "theme", onToggle: { toggle("theme") }) {
                    ForEach(Array(UiTheme.freeNames.enumerated()), id: \.offset) { i, n in
                        SwitchRow(label: n, isOn: uiTheme.free == i, onChange: { if $0 { uiTheme.free = i } })
                    }
                }
                FoldSection(icon: "🃏", title: "شكل الورق", open: open == "rows", onToggle: { toggle("rows") }) {
                    Note("شكل أوراقك في البلوت")
                    ForEach(Array(Look.handRows.enumerated()), id: \.offset) { i, n in
                        SwitchRow(label: n, isOn: look.balootRows == i, onChange: { if $0 { look.balootRows = i } })
                    }
                }
            }
            // المطور بس: إعلان يوصل لكل مستخدمي التطبيق مرة وحدة
            if session.profile?.dev == true || session.profile?.unlimited == true {
                FoldSection(icon: "📢", title: "إعلان المطور", open: open == "ann", onToggle: { toggle("ann") }) {
                    TextEditor(text: $annText)
                        .frame(minHeight: 110).padding(8)
                        .scrollContentBackground(.hidden)
                        .background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 14))
                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.green700, lineWidth: 1))
                        .foregroundColor(Palette.text)
                        .accessibilityLabel(spokenText("نص الإعلان"))
                    Text(trSpoken("يوصل لكل اللي يفتحون التطبيق مرة وحدة (المتصلين الحين واللي يدخلون بعدين)، وما يقدرون يردون عليه.")).font(.system(size: fs(12))).foregroundColor(Palette.textDim)
                    MButton("إرسال للكل", .primary, enabled: !annText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) {
                        let t = String(annText.trimmingCharacters(in: .whitespacesAndNewlines).prefix(1000))
                        Task { let ok = await Announce.shared.send(t); await MainActor.run { annMsg = ok ? "انرسل الإعلان" : "ما انرسل، جرّب مرة ثانية"; if ok { annText = "" } } }
                    }
                    MButton("مسح الإعلان الحالي") {
                        Task { let ok = await Announce.shared.send(""); await MainActor.run { annMsg = ok ? "انمسح الإعلان، ما بيطلع لأحد بعد الحين" : "ما انمسح، جرّب مرة ثانية" } }
                    }
                    if !annMsg.isEmpty { Text(trSpoken(annMsg)).font(.system(size: fs(13))).foregroundColor(Palette.goldSoft) }
                }
            }
            // المطور بس: تنبيهات التحديث، كلها مطفية لين يشغلها
            if !embedded && (session.profile?.dev == true || session.profile?.unlimited == true) {
                FoldSection(icon: "🔄", title: "تنبيه التحديث", open: open == "upd", onToggle: { toggle("upd") }) { UpdatePanel() }
            }
            // خصوصية اللاعب: طاولتك العامة للأصدقاء فقط. محفوظة على حسابك
            FoldSection(icon: "🔒", title: "الخصوصية", open: open == "privacy", onToggle: { toggle("privacy") }) {
                SwitchRow(label: "خصوصية اللاعب", isOn: privacy, onChange: { on in
                    privacy = on
                    Task { do { privacy = (try await Api.post("/profile/privacy", ["on": on]))["on"] as? Bool ?? on } catch { privacy = !on } }
                })
                .task { if let r = try? await Api.post("/profile/privacy"), let on = r["on"] as? Bool { privacy = on } }
                Text(trSpoken("إذا شغلته: طاولتك العامة ما يدخلها إلا أصدقاؤك. الطاولة الخاصة تبقى بدعوة أو طلب انضمام."))
                    .font(.system(size: fs(13))).foregroundColor(Palette.textDim).frame(maxWidth: .infinity, alignment: .leading)
            }
            // الخادم التجريبي السري: بس للحسابات المسموحة، وما يتحول من داخل الطاولة
            if !embedded && (features.staging || server.staging) {
                FoldSection(icon: "🧪", title: "الخادم التجريبي", open: open == "staging", onToggle: { toggle("staging") }) {
                    SwitchRow(label: "الخادم التجريبي (سري)", isOn: server.staging, onChange: { Server.use(staging: $0) })
                    Text(trSpoken("في الخادم التجريبي طاولاتك وحالة اتصالك منفصلة تماماً: ما أحد في الخادم الأساسي يشوف طاولاتك ولا يعرف إنك متصل. العملات ما تتغير، والإشعارات والشراء مقفلة. أطفه عشان ترجع للناس."))
                        .font(.system(size: fs(13))).foregroundColor(Palette.textDim).frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            // دليل الاستخدام: داخل التطبيق، من الموقع (نحدّثه بدون تحديث التطبيق) أو نسخته اللي داخل التطبيق
            LinkSection(icon: "📖", title: "دليل الاستخدام") { guideOpen = true }
                .sheet(isPresented: $guideOpen) { HowToView(url: URL(string: Api.site + "/guide.html")!, title: "دليل الاستخدام") { guideOpen = false } }
            LinkSection(icon: "🛟", title: "المساعدة والدعم") { support = true }
            FoldSection(icon: "ℹ️", title: "عن التطبيق", open: open == "about", onToggle: { toggle("about") }) {
                SocialLinks()
                MButton("الشروط والأحكام") { UIApplication.shared.open(URL(string: Api.site + "/terms.html")!) }
                MButton("سياسة الخصوصية") { UIApplication.shared.open(URL(string: Api.site + "/privacy.html")!) }
                // رخصة صور الكروت (LGPL) تشترط ذكرها مع رابط المصدر والرخصة
                Text(trSpoken("صور الكروت: Vectorized Playing Cards لكريس أغيلار (Chris Aguilar)، رخصة LGPL-3.0. المؤثرات الصوتية: Kenney، رخصة CC0."))
                    .font(.system(size: fs(10))).foregroundColor(Palette.textDim)
                Link(tr("مصدر صور الكروت"), destination: URL(string: "https://github.com/richardschneider/cardsJS/tree/master/cards")!)
                    .font(.system(size: fs(10))).foregroundColor(Palette.textDim)
                Link(tr("رخصة صور الكروت"), destination: URL(string: "https://www.gnu.org/licenses/lgpl-3.0.html")!)
                    .font(.system(size: fs(10))).foregroundColor(Palette.textDim)
            }
        }
    }
}

/// «تابعنا»: أيقونة كل حساب، وضغطة عليها تفتحه على طول (في تطبيقه لو موجود، وإلا المتصفح)
private struct SocialLinks: View {
    private let items = [
        ("إنستقرام", "social_instagram", "https://www.instagram.com/playmajlisak"),
        ("منصة إكس", "social_x", "https://x.com/playmajlisak"),
        ("تيليقرام", "social_telegram", "https://t.me/playmajlisak"),
        ("موقع مجلسك", "logo", "https://majlisk.app"),
    ]
    var body: some View {
        Text(trSpoken("تابعنا")).font(.system(size: fs(17), weight: .bold)).foregroundColor(Palette.gold)
            .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
        HStack(alignment: .top, spacing: 6) {
            ForEach(items, id: \.1) { name, icon, url in
                Button { UIApplication.shared.open(URL(string: url)!) } label: {
                    VStack(spacing: 6) {
                        if let img = UIImage(contentsOfFile: Bundle.main.path(forResource: icon, ofType: "png", inDirectory: "Media") ?? "") {
                            Image(uiImage: img).resizable().scaledToFit().frame(width: 52, height: 52).clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                        Text(trSpoken(name)).font(.system(size: fs(12))).foregroundColor(Palette.text).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity).padding(.vertical, 8).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(name))
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { UIApplication.shared.open(URL(string: url)!) }
            }
        }
    }
}

/// متجر العملات: الباقات بأسعار App Store، والشراء عبره
struct ShopScreen: View {
    let profile: Profile?
    let navigate: (Route) -> Void
    @State private var packs: [StorePack]?
    @State private var busy = ""
    /// نسخة TestFlight والشراء التجريبي مقفل: نوضح ليش ما يشتغل الشراء
    @State private var sandboxBlocked = false

    var body: some View {
        Screen {
            TopBar("شراء عملات", onBack: { navigate(.menu) })
                .task { if Store.isTestFlight { sandboxBlocked = !(((try? await Api.post("/purchases/config"))?.bool("sandbox")) ?? false) } }
            BodyText("رصيدك الحالي: \(profile?.unlimited == true ? "لا محدود" : profile?.coins.map(String.init) ?? "…") 🪙")
            if sandboxBlocked { BodyText("الشراء غير متاح حالياً في النسخة التجريبية (TestFlight)، ويتوفر من نسخة App Store") }
            if packs == nil { BodyText("جارٍ تحميل الباقات…") }
            ForEach(packs ?? []) { p in
                let base = p.coins - p.bonus
                let spoken = "\(base) عملة\(p.bonus > 0 ? " زائد \(p.bonus) هدية" : "")، بسعر \(p.price)"
                ItemRow {
                    VStack(alignment: .leading) {
                        Text(trSpoken("\(base) عملة")).bold()
                        if p.bonus > 0 { Text(trSpoken("+ \(p.bonus) هدية")).foregroundColor(Palette.goldSoft) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityHidden(true)
                    SmallButton(busy == p.id ? "جارٍ…" : p.price, primary: true, enabled: busy.isEmpty, label: "شراء \(spoken)") {
                        busy = p.id
                        Task { @MainActor in await Store.buy(p.id); busy = "" }
                    }
                }
            }
        }
        .task { packs = await Store.loadPacks() }
    }
}

/// مجموعة أصوات في الإعدادات: مفتاح تشغيل، وتحته شريط مستواها (لو مشغّلة)
private struct SoundGroupRow: View {
    let group: SoundGroup
    @State private var on: Bool
    @State private var level: Double
    init(group: SoundGroup) {
        self.group = group
        _on = State(initialValue: Prefs.soundOn(group))
        _level = State(initialValue: Double(Prefs.soundVolume(group)))
    }
    var body: some View {
        SwitchRow(label: group.label, isOn: on, onChange: { on = $0; Prefs.setSoundOn(group, $0); if $0 { Sounds.shared.preview(group) } })
        if on {
            Text(trSpoken("المستوى: \(Int(level))%")).font(.system(size: fs(14))).foregroundColor(Palette.textDim).accessibilityHidden(true)
            Slider(value: $level, in: 0...100, step: 5, onEditingChanged: { editing in
                if !editing { Prefs.setSoundVolume(group, Int(level)); Sounds.shared.preview(group) }
            })
            .tint(Palette.gold)
            .accessibilityLabel(spokenText("مستوى صوت \(group.label)"))
            .accessibilityValue("\(Int(level))%")
            .onChange(of: level) { v in Prefs.setSoundVolume(group, Int(v)) }
        }
    }
}
