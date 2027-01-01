import SwiftUI

/// ألوان التصميم المؤقت (الأخضر الغامق والذهبي، مثل التطبيق الحالي).
/// كل ألوان التطبيق وخطوطه من هنا فقط، فتغيير التصميم لاحقاً يكون في هذا الملف.
enum Palette {
    /// الشكل الذهبي (المشترك في الباقة الاحترافية): كل صفحات التطبيق تتلون ليلي وذهبي
    static var goldMode = false
    private static func c(_ r: Int, _ g: Int, _ b: Int) -> Color { Color(red: Double(r) / 255, green: Double(g) / 255, blue: Double(b) / 255) }
    // الواجهة الذهبية: ألوانها من لون الواجهة اللي اختاره المشترك (UiTheme)
    static var green900: Color { goldMode ? UiTheme.cur.deep : c(0x0D, 0x2B, 0x20) }
    static var green800: Color { goldMode ? UiTheme.cur.panel : c(0x13, 0x3A, 0x2B) }
    static var green700: Color { goldMode ? UiTheme.cur.line : c(0x1B, 0x4D, 0x39) }
    static var gold: Color { goldMode ? UiTheme.cur.mid : c(0xD4, 0xAF, 0x37) }
    static var goldSoft: Color { goldMode ? UiTheme.cur.light : c(0xE8, 0xCF, 0x7A) }
    /// تدرّج مربعات الألعاب الذهبية: فوق وتحت
    static var tileTop: Color { goldMode ? mix(UiTheme.cur.light, UiTheme.cur.mid, 0.55) : Color(red: 0.886, green: 0.769, blue: 0.369) }
    static var tileBottom: Color { goldMode ? mix(UiTheme.cur.mid, UiTheme.cur.dark, 0.45) : Color(red: 0.682, green: 0.557, blue: 0.176) }
    static var text: Color { goldMode ? UiTheme.cur.text ?? c(0xF4, 0xEF, 0xE2) : c(0xF3, 0xEF, 0xE2) }
    static var textDim: Color { goldMode ? UiTheme.cur.dim ?? Color(red: 0xB9 / 255, green: 0xC4 / 255, blue: 0xBD / 255) : Color(red: 0xB9 / 255, green: 0xC4 / 255, blue: 0xBD / 255) }
    /// الواجهة فاتحة (ثيم فاتح)
    static var bright: Bool { goldMode && UiTheme.cur.text != nil }
    /// الكتابة فوق الذهبي (الأزرار البارزة): غامقة، وفي الثيم الفاتح لون كتابة الثيم
    static var onGold: Color { bright ? UiTheme.cur.ink : green900 }
    static let danger = Color(red: 0xC0 / 255, green: 0x39 / 255, blue: 0x2B / 255)
    static let online = Color(red: 0x7F / 255, green: 0xD4 / 255, blue: 0x8F / 255)
}

enum ButtonKind { case primary, secondary, danger }

/// زر بارز ثلاثي الأبعاد: تدرّج لوني من الأعلى للأسفل وظل تحته، وينضغط للداخل عند اللمس.
/// كل أزرار التطبيق تستخدمه، فتغيير شكلها يكون هنا فقط.
struct RaisedStyle: ButtonStyle {
    let base: Color
    let fg: Color
    var border: Color?
    var radius: CGFloat = 14
    func makeBody(configuration: Configuration) -> some View {
        let pressed = configuration.isPressed
        configuration.label
            .foregroundColor(fg)
            .background(base)
            .overlay(LinearGradient(colors: [.white.opacity(0.22), .clear, .black.opacity(0.18)], startPoint: .top, endPoint: .bottom).allowsHitTesting(false))
            .clipShape(RoundedRectangle(cornerRadius: radius))
            .overlay(RoundedRectangle(cornerRadius: radius).stroke(border ?? .clear, lineWidth: 1))
            .shadow(color: .black.opacity(0.5), radius: pressed ? 1 : 5, y: pressed ? 1 : 4)
            .scaleEffect(pressed ? 0.96 : 1)
            .offset(y: pressed ? 2 : 0)
            .animation(.easeOut(duration: 0.1), value: pressed)
    }
}

/// زر التطبيق: كبير وسهل اللمس، ونصه هو ما يُقرأ
struct MButton: View {
    let title: String
    var kind: ButtonKind = .secondary
    var fill = true
    var enabled = true
    var label: String? = nil
    let action: () -> Void

    init(_ title: String, _ kind: ButtonKind = .secondary, fill: Bool = true, enabled: Bool = true, label: String? = nil, action: @escaping () -> Void) {
        self.title = title; self.kind = kind; self.fill = fill; self.enabled = enabled; self.label = label; self.action = action
    }

    var body: some View {
        Button(action: action) {
            Text(trSpoken(title))
                .font(.system(size: fs(18), weight: .bold))
                .multilineTextAlignment(.center)
                .frame(maxWidth: fill ? .infinity : nil, minHeight: 50)
                .padding(.horizontal, 14)
        }
        .buttonStyle(RaisedStyle(
            base: kind == .primary ? Palette.gold : kind == .danger ? Palette.danger : Palette.green700,
            fg: kind == .primary ? Palette.onGold : kind == .danger ? .white : Palette.text,
            border: kind == .secondary ? Palette.gold : nil))
        .opacity(enabled ? 1 : 0.5)
        .disabled(!enabled)
        .accessibilityLabel(spokenText(label ?? title))
    }
}

/// أزرار لوحة البلوت «أوراق كبيرة»: عريضة تتقاسم عرض اللوحة
private struct BarButtonKey: EnvironmentKey { static let defaultValue = false }
extension EnvironmentValues { var barButton: Bool { get { self[BarButtonKey.self] } set { self[BarButtonKey.self] = newValue } } }

/// زر صغير: الرجوع، والمزايدة، وأزرار الصفوف (مع مساحة لمس كافية)
struct SmallButton: View {
    @Environment(\.barButton) private var bar
    let title: String
    var primary = false
    var enabled = true
    var label: String? = nil
    var compact = false
    let action: () -> Void
    init(_ title: String, primary: Bool = false, enabled: Bool = true, label: String? = nil, compact: Bool = false, action: @escaping () -> Void) {
        self.title = title; self.primary = primary; self.enabled = enabled; self.label = label; self.compact = compact; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Text(trSpoken(title))
                .font(.system(size: fs(compact ? 12 : bar ? 17 : 15), weight: .bold))
                .lineLimit(1).minimumScaleFactor(bar ? 0.6 : 1)
                .fixedSize(horizontal: compact, vertical: false)
                .frame(minWidth: compact ? 0 : 64, maxWidth: bar ? .infinity : nil, minHeight: compact ? 36 : bar ? 48 : 42)
                .padding(.horizontal, compact ? 7 : 12)
        }
        .buttonStyle(RaisedStyle(base: primary ? Palette.gold : Palette.green700, fg: primary ? Palette.onGold : Palette.text, border: primary ? nil : Palette.gold))
        .opacity(enabled ? 1 : 0.5)
        .disabled(!enabled)
        .accessibilityLabel(spokenText(label ?? title))
    }
}

/// زر في صف أزرار: يتقاسم العرض مع جيرانه، سطر واحد (يصغر الخط لو طال) وطول ثابت، فالصف ما يطول ويدف اللي تحته
struct RowButton: View {
    let title: String
    var primary = false
    let action: () -> Void
    init(_ title: String, primary: Bool = false, action: @escaping () -> Void) {
        self.title = title; self.primary = primary; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Text(trSpoken(title)).font(.system(size: fs(14), weight: .bold)).lineLimit(1).minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity, minHeight: 42).padding(.horizontal, 4)
        }
        .buttonStyle(RaisedStyle(base: primary ? Palette.gold : Palette.green700, fg: primary ? Palette.onGold : Palette.text, border: primary ? nil : Palette.gold))
        .accessibilityLabel(spokenText(title))
    }
}

/// حدود المحتوى، وتنزل تحت بقد extra
private struct DownRect: Shape {
    let extra: CGFloat
    func path(in r: CGRect) -> Path { Path(CGRect(x: r.minX, y: r.minY, width: r.width, height: r.height + extra)) }
}

/// شاشة كاملة قابلة للتمرير بخلفية التطبيق
struct Screen<Content: View>: View {
    var scroll = true
    /// المحتوى يملأ طول الشاشة على الأقل، فيقدر Spacer يدفع ما بعده لأسفلها
    var fill = false
    /// الشاشة ما تتمرر (الطاولة مع VoiceOver): فسحب الأصابع الثلاث يوصل دائماً لإيماءات اللعبة بدل ما يمرر الشاشة
    var lockScroll = false
    /// الطاولة: تغيّرت اللعبة، نرجع نقيس من جديد
    var fitKey = ""
    /// الهامش تحت المحتوى (صفر = لوحة الأزرار تلصق آخر الشاشة)
    var bottomPad: CGFloat = 16
    /// كم يقدر المحتوى ينزل تحت حد الأمان بدون ما ينقص (طاولة البلياردو تنزل لآخر الشاشة)
    var bleed: CGFloat = 0
    /// الجوال القصير (وآيفون الصغير): لو المحتوى أطول من الشاشة نصغّره كله على قدها، بدل ما تنزل أوراقك تحت الميكروفون
    @State private var fits: [String: CGFloat] = [:]
    /// كل طول شاشة له قياسه: لو صغرت لحظة (الكيبورد) ورجعت، يرجع المقاس الأصلي على طول
    private func sizeKey(_ h: CGFloat) -> String { "\(fitKey)|\(Int(h))" }
    /// خلفية الطاولة المختارة من «المظهر» بدل خلفية التطبيق
    var backdrop: [Color]? = nil
    @ViewBuilder let content: () -> Content
    /// تغيّر لون الواجهة: الصفحة تتلون على طول
    @ObservedObject private var theme = UiTheme.shared
    /// يصغر بس (ما يرجع يكبر وأنت تلعب فتتحرك الشاشة). ١٦ نقطة: الهامش اللي تحت المحتوى
    private func shrink(_ content: CGFloat, _ screen: CGFloat) {
        let key = sizeKey(screen), fit = fits[key] ?? 1
        guard screen > 300, content * fit > screen + 16 else { return }
        let s = max(0.75, (screen + 14) / content)
        if s < fit { fits[key] = s }
    }
    var body: some View {
        ZStack {
            // خلفية بعمق: أفتح قليلاً في الوسط وأغمق عند الأطراف
            if let backdrop { RadialGradient(colors: backdrop, center: UnitPoint(x: 0.5, y: 0.45), startRadius: 0, endRadius: 700).ignoresSafeArea() }
            else if Palette.goldMode { GoldBackdrop().ignoresSafeArea() }
            else { RadialGradient(colors: [Palette.green800, Palette.green900], center: .center, startRadius: 0, endRadius: 600).ignoresSafeArea() }
            if fill {
                GeometryReader { geo in
                    if lockScroll {
                        // الطاولة: مقاس ثابت على قد الشاشة بالضبط، ما تنسحب لا فوق ولا تحت
                        let h = geo.size.height
                        let fit = fits[sizeKey(h)] ?? 1
                        VStack(alignment: .leading, spacing: 14) { content() }.padding([.horizontal, .top], 16).padding(.bottom, bottomPad)
                            .background(GeometryReader { g in
                                Color.clear
                                    .onAppear { shrink(g.size.height, h) }
                                    .onChange(of: g.size.height) { shrink($0, h) }
                                    .id(sizeKey(h))
                            })
                            .frame(width: geo.size.width / fit, height: h / fit, alignment: .top)
                            .scaleEffect(fit, anchor: .top)
                            .frame(width: geo.size.width, height: h, alignment: .top)
                            .clipShape(DownRect(extra: bleed))
                    } else {
                        ScrollView {
                            VStack(alignment: .leading, spacing: 14) { content() }.padding(16)
                                .frame(minHeight: geo.size.height, alignment: .top)
                        }
                        // ما ترتد ولا تنسحب لو المحتوى قد الشاشة (كانت الطاولة تتحرك كأنها صفحتين)
                        .modifier(BounceOnlyWhenScrolls())
                    }
                }
                // الكيبورد (كتابة البلاغ مثلاً) يطلع فوق الطاولة، وما يصغّرها
                .ignoresSafeArea(lockScroll ? .keyboard : [], edges: .bottom)
            } else if scroll {
                ScrollView { VStack(alignment: .leading, spacing: 14) { content() }.padding(16) }
            } else {
                VStack(alignment: .leading, spacing: 14) { content() }.padding(16)
            }
        }
        .foregroundColor(Palette.text)
    }
}

/// عنوان الشاشة: يقرؤه VoiceOver كعنوان
struct Title: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(trSpoken(text)).font(.system(size: fs(26), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
    }
}

struct SectionTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(trSpoken(text)).font(.system(size: fs(21), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
    }
}

struct Note: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(trSpoken(text)).font(.system(size: fs(14))).foregroundColor(Palette.textDim).fixedSize(horizontal: false, vertical: true) }
}

struct BodyText: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View { Text(trSpoken(text)).font(.system(size: fs(18))).foregroundColor(Palette.text).fixedSize(horizontal: false, vertical: true) }
}

/// شريط أعلى الشاشة: العنوان، وزر الرجوع
struct TopBar<Actions: View>: View {
    let title: String
    var onBack: (() -> Void)?
    /// صفحة تبويب (الرئيسية، الأصدقاء، الطاولات، الشكل، الباقة، حسابي، الإعدادات): في الواجهة الذهبية التبويب تحت يكفي، بدون «رجوع»
    var tabRoot = false
    @ViewBuilder var actions: () -> Actions
    var body: some View {
        // سهم الرجوع في البداية (اليمين في العربي)، والعنوان في النص
        HStack(spacing: 8) {
            if let onBack { TopBarBack(tabRoot: tabRoot, action: onBack) }
            Title(title).multilineTextAlignment(.center).frame(maxWidth: .infinity, alignment: .center)
            actions()
            // مكان بقد السهم على الجهة الثانية: العنوان يبقى في نص الصفحة
            if onBack != nil { TopBarBackSpace(tabRoot: tabRoot) }
        }
    }
}

/// زر «رجوع» أعلى الصفحة: يختفي في صفحات التبويب داخل الواجهة الذهبية
struct TopBarBack: View {
    let tabRoot: Bool
    let action: () -> Void
    @Environment(\.inGoldTabs) private var inGoldTabs
    @State private var id = UUID()
    var body: some View {
        if !(tabRoot && inGoldTabs) {
            // سهم بس، يأشر لجهة البداية (لليمين في العربي)، ويُقرأ «رجوع»
            Button(action: action) {
                Image(systemName: "arrow.backward").font(.system(size: 18, weight: .bold)).foregroundColor(Palette.text)
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(RaisedStyle(base: Palette.green700, fg: Palette.text, border: Palette.gold, radius: 22))
            .accessibilityLabel(spokenText("رجوع"))
                // إيماءة الرجوع في VoiceOver (حرف Z بإصبعين) تضغط هالزر، من أي مكان في الشاشة
                .onAppear { BackGesture.push(id, action) }
                .onDisappear { BackGesture.remove(id) }
        }
    }
}

/// مكان فاضي بقد سهم الرجوع (لما يطلع السهم)، على الجهة الثانية من العنوان
private struct TopBarBackSpace: View {
    let tabRoot: Bool
    @Environment(\.inGoldTabs) private var inGoldTabs
    var body: some View { if !(tabRoot && inGoldTabs) { Color.clear.frame(width: 44, height: 44).accessibilityHidden(true) } }
}

/// إيماءة الرجوع (VoiceOver: حرف Z بإصبعين): زر «رجوع» الظاهر الحين (آخر شاشة ظهرت).
/// النافذة (MajliskWindow) توصلها لما ما يكون فيه عنصر ثاني تعامل معها
enum BackGesture {
    private static var stack: [(id: UUID, action: () -> Void)] = []
    static func push(_ id: UUID, _ action: @escaping () -> Void) { remove(id); stack.append((id, action)) }
    static func remove(_ id: UUID) { stack.removeAll { $0.id == id } }
    static func perform() -> Bool {
        guard let top = stack.last else { return false }
        top.action()
        return true
    }
}

extension TopBar where Actions == EmptyView {
    init(_ title: String, onBack: (() -> Void)? = nil, tabRoot: Bool = false) { self.title = title; self.onBack = onBack; self.tabRoot = tabRoot; self.actions = { EmptyView() } }
}

/// الشاشة معروضة داخل تبويبات الواجهة الذهبية (شريط التبويب تحت)
private struct InGoldTabsKey: EnvironmentKey { static let defaultValue = false }
extension EnvironmentValues {
    var inGoldTabs: Bool { get { self[InGoldTabsKey.self] } set { self[InGoldTabsKey.self] = newValue } }
}

/// مفتاح تشغيل/إيقاف بعنوان ووصف: الصف كله عنصر واحد لـ VoiceOver
struct SwitchRow: View {
    let label: String
    let isOn: Bool
    let onChange: (Bool) -> Void
    var description: String? = nil
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Toggle(isOn: Binding(get: { isOn }, set: onChange)) {
                Text(trSpoken(label)).font(.system(size: fs(18))).foregroundColor(Palette.text)
            }
            .tint(Palette.gold)
        }
        .padding(.horizontal, 16).padding(.vertical, 12)
        .frame(minHeight: 56)
        .background(Palette.green800)
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(isOn ? Palette.gold : Palette.green700, lineWidth: 1))
        .accessibilityElement(children: .combine)
        .accessibilityValue(Text(trSpoken(isOn ? "مفعّل" : "غير مفعّل")))
    }
}

/// صف بعنصر ونص وأزرار
struct ItemRow<Content: View>: View {
    @ViewBuilder let content: () -> Content
    var body: some View {
        HStack(spacing: 8) { content() }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
            .background(Palette.green800)
            .clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

/// نافذة منبثقة بعنوان: VoiceOver يبقى داخلها حتى تُغلق
struct Sheet<Content: View>: View {
    let title: String
    /// سهم الرجوع فوق في البداية (اليمين في العربي)
    var onBack: (() -> Void)? = nil
    @ViewBuilder let content: () -> Content
    var body: some View {
        ZStack {
            Palette.green800.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    // العنوان في النص، والسهم (لو فيه) في البداية ومكان بقده على الجهة الثانية
                    HStack(spacing: 8) {
                        if let onBack { TopBarBack(tabRoot: false, action: onBack) }
                        Text(trSpoken(title)).font(.system(size: fs(21), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
                            .multilineTextAlignment(.center).frame(maxWidth: .infinity, alignment: .center)
                        if onBack != nil { Color.clear.frame(width: 44, height: 44).accessibilityHidden(true) }
                    }
                    content()
                }.padding(16)
            }
        }
        .foregroundColor(Palette.text)
        .environment(\.layoutDirection, I18n.direction)
        .accessibilityAddTraits(.isModal)
    }
}

/// حقل نص بعنوان
struct Field: View {
    let label: String
    @Binding var text: String
    var secure = false
    var email = false
    var ltr = false
    /// لوحة أرقام بس (كلمة مرور الطاولة: ٦ أرقام)
    var digits: Int? = nil
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(trSpoken(label)).foregroundColor(Palette.textDim).accessibilityHidden(true)
            Group {
                if secure { SecureField("", text: $text) } else { TextField("", text: $text) }
            }
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .keyboardType(digits != nil ? .numberPad : email ? .emailAddress : .default)
            .onChange(of: text) { v in
                guard let n = digits else { return }
                let clean = String(v.filter(\.isNumber).prefix(n))
                if clean != v { text = clean }
            }
            .textContentType(secure ? .password : email ? .emailAddress : .username)
            .environment(\.layoutDirection, ltr ? .leftToRight : I18n.direction)
            .padding(12)
            .background(Palette.green800)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.green700, lineWidth: 1))
            .foregroundColor(Palette.text)
            .accessibilityLabel(spokenText(label))
        }
    }
}

struct Logo: View {
    let size: CGFloat
    var body: some View {
        if let img = UIImage(contentsOfFile: Bundle.main.path(forResource: "logo", ofType: "png", inDirectory: "Media") ?? "") {
            // زوايا دائرية وظل وإطار ذهبي خفيف (كالتطبيق الحالي)
            Image(uiImage: img).resizable().scaledToFit().frame(width: size, height: size)
                .clipShape(RoundedRectangle(cornerRadius: size * 0.22))
                .overlay(RoundedRectangle(cornerRadius: size * 0.22).stroke(Palette.gold.opacity(0.33), lineWidth: 1))
                .shadow(color: .black.opacity(0.5), radius: 12, y: 6)
                .accessibilityHidden(true)
        }
    }
}

extension View {
    /// تأكيد بخيارين بالعربي
    func confirm(_ title: String, isPresented: Binding<Bool>, message: String, confirm: String, destructive: Bool = false, action: @escaping () -> Void) -> some View {
        alert(title, isPresented: isPresented) {
            Button(confirm, role: destructive ? .destructive : nil, action: action)
            Button(tr("إلغاء"), role: .cancel) {}
        } message: { Text(trSpoken(message)) }
    }
}

/// الارتداد بس لو المحتوى أطول من الشاشة (iOS 16.4 وأحدث)
struct BounceOnlyWhenScrolls: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 16.4, *) { content.scrollBounceBehavior(.basedOnSize) } else { content }
    }
}

/// قسم ينفتح وينقفل (الإعدادات): عنوان بأيقونة وسهم، وتحته محتواه لما ينفتح
struct FoldSection<Content: View>: View {
    let icon: String
    let title: String
    let open: Bool
    let onToggle: () -> Void
    @ViewBuilder let content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button(action: { withAnimation(.easeInOut(duration: 0.2)) { onToggle() } }) {
                HStack(spacing: 14) {
                    Text(icon).font(.system(size: fs(22)))
                    Text(trSpoken(title)).font(.system(size: fs(16), weight: .bold)).foregroundColor(Palette.text)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Text(open ? "▴" : "▾").font(.system(size: fs(18))).foregroundColor(Palette.goldSoft)
                }
                .padding(.horizontal, 16).padding(.vertical, 12)
                .frame(maxWidth: .infinity, minHeight: 58)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText(title))
            .accessibilityValue(spokenText(open ? "مفتوح" : "مغلق"))
            .accessibilityAddTraits(.isButton)
            if open {
                VStack(alignment: .leading, spacing: 10) { content() }
                    .padding(.horizontal, 14).padding(.bottom, 14)
            }
        }
        .background(Palette.green800)
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Palette.gold.opacity(open ? 0.45 : 0.18), lineWidth: 1))
    }
}

/// صف يفتح صفحة (بدون محتوى ينفتح تحته) بنفس شكل الأقسام
struct LinkSection: View {
    let icon: String
    let title: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Text(icon).font(.system(size: fs(22)))
                Text(trSpoken(title)).font(.system(size: fs(16), weight: .bold)).foregroundColor(Palette.text)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Text(I18n.direction == .rightToLeft ? "‹" : "›").font(.system(size: fs(22), weight: .bold)).foregroundColor(Palette.goldSoft)
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 58)
            .background(Palette.green800)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Palette.gold.opacity(0.18), lineWidth: 1))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(title))
        .accessibilityAddTraits(.isButton)
    }
}


/// ألوان البروز الجاهزة: ذهبي (الزر الأساسي)، أخضر، وغامق (البطاقات والأزرار الثانوية)
enum Raised {
    static let gold = LinearGradient(colors: [Color(red: 0.953, green: 0.855, blue: 0.478), Color(red: 0.831, green: 0.686, blue: 0.216), Color(red: 0.69, green: 0.541, blue: 0.133)], startPoint: .top, endPoint: .bottom)
    static let goldEdge = Color(red: 0.478, green: 0.365, blue: 0.071)
    static let green = LinearGradient(colors: [Color(red: 0.184, green: 0.541, blue: 0.384), Color(red: 0.106, green: 0.302, blue: 0.224)], startPoint: .top, endPoint: .bottom)
    static let greenEdge = Color(red: 0.039, green: 0.149, blue: 0.098)
    static let dark = LinearGradient(colors: [Color(red: 0.114, green: 0.298, blue: 0.224), Color(red: 0.071, green: 0.2, blue: 0.153)], startPoint: .top, endPoint: .bottom)
    static let darkEdge = Color(red: 0.024, green: 0.09, blue: 0.063)
    static let night = LinearGradient(colors: [Color(red: 0.149, green: 0.196, blue: 0.247), Color(red: 0.043, green: 0.059, blue: 0.078)], startPoint: .top, endPoint: .bottom)
}

/// زر/بطاقة بارزة (ثلاثية الأبعاد): حافة غامقة تحتها بعمق depth وظل، والوجه بتدرّج ولمعة خفيفة فوق
extension View {
    func raised3d(_ face: LinearGradient, _ edge: Color, radius: CGFloat, depth: CGFloat = 6) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius)
        return self
            .background(shape.fill(face))
            .overlay(shape.stroke(LinearGradient(colors: [.white.opacity(0.18), .clear], startPoint: .top, endPoint: .bottom), lineWidth: 1))
            .background(shape.fill(edge).offset(y: depth).shadow(color: .black.opacity(0.35), radius: 4, y: 3))
            .padding(.bottom, depth)
    }
}


/// خلط لونين (t = 0 الأول، 1 الثاني)
func mix(_ a: Color, _ b: Color, _ t: Double) -> Color {
    var r1: CGFloat = 0, g1: CGFloat = 0, b1: CGFloat = 0, a1: CGFloat = 0, r2: CGFloat = 0, g2: CGFloat = 0, b2: CGFloat = 0, a2: CGFloat = 0
    UIColor(a).getRed(&r1, green: &g1, blue: &b1, alpha: &a1)
    UIColor(b).getRed(&r2, green: &g2, blue: &b2, alpha: &a2)
    let k = CGFloat(t)
    return Color(red: Double(r1 + (r2 - r1) * k), green: Double(g1 + (g2 - g1) * k), blue: Double(b1 + (b2 - b1) * k), opacity: Double(a1 + (a2 - a1) * k))
}

private func hex(_ v: UInt32) -> Color { Color(red: Double((v >> 16) & 0xFF) / 255, green: Double((v >> 8) & 0xFF) / 255, blue: Double(v & 0xFF) / 255) }

/// لون الواجهة الذهبية (المشترك يختاره من «الشكل»): خلفية، وبطاقات، ولون مميز (ذهبي أو فضي).
/// الأول هو الأصلي (ليلي ذهبي)، وغير المشترك يشوف الأصلي دائماً
struct UiColors {
    let name: String
    /// الخلفية الغامقة، والتوهّج فوقها
    let deep, glow: Color
    /// البطاقات: الأساسي والأفتح
    let card, card2: Color
    /// اللون المميز: فاتح، وسط، غامق، والكتابة فوقه
    let light, mid, dark, ink: Color
    var panel: Color, line: Color, night: Color, night2: Color, gameA: Color, gameB: Color
    /// أسود زجاجي: البطاقات شفافة مثل الزجاج، والأيقونات رمادي فاتح
    var glassy = false
    /// ثيم فاتح: الكتابة غامقة (text) والخافتة (dim)
    var text: Color? = nil, dim: Color? = nil
    init(_ name: String, _ deep: UInt32, _ glow: UInt32, _ card: UInt32, _ card2: UInt32, _ light: UInt32, _ mid: UInt32, _ dark: UInt32, _ ink: UInt32,
         panel: UInt32? = nil, line: UInt32? = nil, night: UInt32? = nil, night2: UInt32? = nil, gameA: UInt32? = nil, gameB: UInt32? = nil, glassy: Bool = false, text: UInt32? = nil, dim: UInt32? = nil) {
        self.name = name
        self.glassy = glassy
        self.deep = hex(deep); self.glow = hex(glow); self.card = hex(card); self.card2 = hex(card2)
        self.light = hex(light); self.mid = hex(mid); self.dark = hex(dark); self.ink = hex(ink)
        self.panel = panel.map(hex) ?? mix(hex(card), hex(card2), 0.3)
        self.line = line.map(hex) ?? mix(hex(card2), .white, 0.04)
        self.night = night.map(hex) ?? mix(hex(deep), hex(card), 0.5)
        self.night2 = night2.map(hex) ?? mix(hex(card), hex(card2), 0.7)
        self.gameA = gameA.map(hex) ?? mix(hex(card2), .white, 0.06)
        self.gameB = gameB.map(hex) ?? mix(hex(card), hex(glow), 0.25)
        self.text = text.map(hex); self.dim = dim.map(hex)
    }
}

final class UiTheme: ObservableObject {
    static let shared = UiTheme()
    static let colors: [UiColors] = [
        UiColors("ليلي ذهبي", 0x0B0F14, 0x1B2530, 0x141B22, 0x232D38, 0xF1DDA0, 0xD9B45A, 0x8A6A22, 0x2A1E05,
                 panel: 0x17202A, line: 0x26323F, night: 0x10161C, night2: 0x1F2A35, gameA: 0x2B3A4A, gameB: 0x18212B),
        UiColors("زمرّدي", 0x06231A, 0x0F4A37, 0x0E3327, 0x16503D, 0xA8EFC9, 0x3FCB8B, 0x1E7A52, 0x04261A),
        UiColors("كحلي ملكي", 0x070D1F, 0x16264D, 0x101A36, 0x1C2B55, 0xB9D4FF, 0x5B9BFF, 0x2A5BB0, 0x06122B),
        UiColors("عنّابي", 0x1F070C, 0x4A1220, 0x2E0C14, 0x4A1622, 0xF7B8C4, 0xE0607A, 0x8E2238, 0x2A0710),
        UiColors("بنفسجي ملكي", 0x140A24, 0x33195A, 0x1F1236, 0x2E1C4E, 0xDCC6FF, 0xA97BFF, 0x6338B8, 0x170A30),
        UiColors("صحراوي", 0x1C130B, 0x4A3420, 0x2B1E13, 0x3D2B1B, 0xF2C98A, 0xD08A45, 0x8A5222, 0x2A1405),
        UiColors("أسود فضي", 0x08090B, 0x23262B, 0x16181C, 0x24272D, 0xE8ECF1, 0xB4BCC8, 0x6B7380, 0x111418),
        UiColors("فيروزي", 0x04191C, 0x0E4248, 0x0B2C30, 0x124449, 0xA6F0EC, 0x35C9C1, 0x13827C, 0x03211F),
        UiColors("أسود زجاجي", 0x000000, 0x1C1C1F, 0x141416, 0x202124, 0xF2F3F5, 0xC9CDD3, 0x80868F, 0x0B0B0C,
                 panel: 0x17181A, line: 0x2B2D31, night: 0x0C0C0E, night2: 0x1D1E21, gameA: 0x26272B, gameB: 0x111113, glassy: true),
        // ثيمات فاتحة: الخلفية والبطاقات فاتحة والكتابة غامقة
        UiColors("لؤلؤي", 0xF3ECDF, 0xFBF7EF, 0xFFFFFF, 0xF6EFE2, 0x8A6420, 0xC9A24A, 0x9C7A2E, 0xFFFFFF,
                 panel: 0xFBF6EC, line: 0xE2D6BF, night: 0xEFE6D4, night2: 0xF7F0E3, gameA: 0xFFFFFF, gameB: 0xF1E7D3, text: 0x2B2418, dim: 0x7A6E5C),
        UiColors("سماوي", 0xE6F0F9, 0xF7FBFF, 0xFFFFFF, 0xEEF5FC, 0x1F5AA6, 0x3E82D6, 0x2A64B0, 0xFFFFFF,
                 panel: 0xF7FAFE, line: 0xCFE0EF, night: 0xE1ECF7, night2: 0xEEF4FB, gameA: 0xFFFFFF, gameB: 0xE3EEF9, text: 0x14263A, dim: 0x5E748A),
        UiColors("وردي رملي", 0xF8EAE4, 0xFFF8F5, 0xFFFDFB, 0xFBEFEA, 0x9A3F52, 0xC9687C, 0xA84C60, 0xFFFFFF,
                 panel: 0xFFF8F5, line: 0xEBD3C9, night: 0xF4E2DA, night2: 0xFAEEE9, gameA: 0xFFFDFB, gameB: 0xF5E4DD, text: 0x3A1F24, dim: 0x8A6B70),
        white,
    ]
    /// أبيض صافي: خلفية بيضاء وأزرار ذهبية (متاح لغير المشترك بعد)
    static let white = UiColors("أبيض", 0xF2F3F5, 0xFFFFFF, 0xFFFFFF, 0xF7F8FA, 0x9A7418, 0xD4AF37, 0xA8841E, 0xFFFFFF,
                 panel: 0xFFFFFF, line: 0xE3E5E9, night: 0xEEF0F3, night2: 0xF7F8FA, gameA: 0xFFFFFF, gameB: 0xF1F2F5, text: 0x1C1F24, dim: 0x6B7280)
    /// طاولات غير المشترك بالمظهر الأساسي: التصميم الجديد بألوان التطبيق الأساسية (أخضر غامق وذهبي)
    static let freeGreen = UiColors("أخضر", 0x0B241B, 0x1B4D39, 0x133A2B, 0x1B4D39, 0xE8CF7A, 0xD4AF37, 0x8A6A22, 0x2A1E05,
                 panel: 0x133A2B, line: 0x1B4D39, night: 0x0F3024, night2: 0x17432F)
    /// داخل الطاولة: غير المشترك يشوف نفس تصميم المشترك بس بألوان مظهره
    nonisolated(unsafe) static var inTable = false
    /// مظهر التطبيق لغير المشترك (من الإعدادات)
    static let freeNames = ["الأساسي", "أبيض", "ليلي ذهبي"]
    /// خلفيات الواجهة الذهبية (فوق أي لون)
    static let backgrounds = ["سادة", "نقشة السدو", "سماء نجوم", "زجاجي متوهّج"]

    @Published var color = UserDefaults.standard.integer(forKey: "look.uiColor") { didSet { UserDefaults.standard.set(color, forKey: "look.uiColor") } }
    @Published var background = UserDefaults.standard.integer(forKey: "look.uiBg") { didSet { UserDefaults.standard.set(background, forKey: "look.uiBg") } }
    /// غير المشترك: 0 الأساسي (الأخضر)، 1 أبيض، 2 ليلي ذهبي
    @Published var free = UserDefaults.standard.integer(forKey: "look.uiFree") {
        didSet { UserDefaults.standard.set(free, forKey: "look.uiFree"); Palette.goldMode = Look.pro || free > 0 || UiTheme.inTable }
    }

    /// اللون الحالي: اختيار المشترك، وغيره الأصلي
    static var cur: UiColors { Look.pro ? (colors.indices.contains(shared.color) ? colors[shared.color] : colors[0]) : shared.free == 1 ? white : (shared.free == 0 && inTable) ? freeGreen : colors[0] }
    static var bg: Int { Look.pro && backgrounds.indices.contains(shared.background) ? shared.background : 0 }
    /// البطاقات في الخلفية الزجاجية شفافة
    static var glass: Bool { bg == 3 || cur.glassy }
    static var card: Color { glass ? Color.white.opacity(0.08) : cur.card }
    static var card2: Color { glass ? Color.white.opacity(0.12) : cur.card2 }
}

/// خلفية الواجهة الذهبية: التوهّج فوق، والنقشة المختارة (السدو، النجوم، الزجاجي)
struct GoldBackdrop: View {
    var colors: UiColors? = nil
    var bg: Int? = nil
    var body: some View {
        let t = colors ?? UiTheme.cur
        let b = bg ?? UiTheme.bg
        Canvas { ctx, size in
            let rect = CGRect(origin: .zero, size: size)
            let m = max(size.width, size.height)
            ctx.fill(Path(rect), with: .radialGradient(Gradient(colors: [t.glow, t.deep]), center: CGPoint(x: size.width * 0.7, y: 0), startRadius: 0, endRadius: m * 0.9))
            switch b {
            case 1:
                // السدو: خطوط مائلة متقاطعة خفيفة بلون مميز
                var x = -size.height
                var p = Path()
                while x < size.width {
                    p.move(to: CGPoint(x: x, y: 0)); p.addLine(to: CGPoint(x: x + size.height, y: size.height))
                    p.move(to: CGPoint(x: x + size.height, y: 0)); p.addLine(to: CGPoint(x: x, y: size.height))
                    x += 22
                }
                ctx.stroke(p, with: .color(t.light.opacity(0.07)), lineWidth: 6)
            case 2:
                // نجوم ثابتة (نفس الأماكن كل مرة)
                var seed: UInt64 = 7
                func rnd() -> CGFloat { seed = seed &* 6364136223846793005 &+ 1442695040888963407; return CGFloat(seed >> 33) / CGFloat(UInt32.max >> 1) }
                for _ in 0..<90 {
                    let a = 0.25 + rnd() * 0.6, r = 0.6 + rnd() * 1.3
                    let c = CGPoint(x: rnd() * size.width, y: rnd() * size.height)
                    ctx.fill(Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)), with: .color(.white.opacity(Double(a))))
                }
            case 3:
                let c1 = CGPoint(x: size.width * 0.2, y: size.height * 0.2), r1 = size.width * 0.6
                ctx.fill(Path(ellipseIn: CGRect(x: c1.x - r1, y: c1.y - r1, width: r1 * 2, height: r1 * 2)), with: .radialGradient(Gradient(colors: [t.mid.opacity(0.35), .clear]), center: c1, startRadius: 0, endRadius: r1))
                let c2 = CGPoint(x: size.width * 0.9, y: size.height * 0.7), r2 = size.width * 0.7
                ctx.fill(Path(ellipseIn: CGRect(x: c2.x - r2, y: c2.y - r2, width: r2 * 2, height: r2 * 2)), with: .radialGradient(Gradient(colors: [t.dark.opacity(0.45), .clear]), center: c2, startRadius: 0, endRadius: r2))
            default: break
            }
        }
        .accessibilityHidden(true)
    }
}


/// أسود زجاجي: أيقونات التبويبات تحت تطلع رمادي فاتح. صور الألعاب والكروت تبقى بألوانها
struct GlassIcon: ViewModifier {
    func body(content: Content) -> some View {
        if UiTheme.cur.glassy { content.saturation(0).opacity(0.85) } else { content }
    }
}
extension View { func glassIcon() -> some View { modifier(GlassIcon()) } }
