import SwiftUI

/// ألوان التصميم المؤقت (الأخضر الغامق والذهبي، مثل التطبيق الحالي).
/// كل ألوان التطبيق وخطوطه من هنا فقط، فتغيير التصميم لاحقاً يكون في هذا الملف.
enum Palette {
    /// الشكل الذهبي (المشترك في الباقة الاحترافية): كل صفحات التطبيق تتلون ليلي وذهبي
    static var goldMode = false
    private static func c(_ r: Int, _ g: Int, _ b: Int) -> Color { Color(red: Double(r) / 255, green: Double(g) / 255, blue: Double(b) / 255) }
    static var green900: Color { goldMode ? c(0x0B, 0x0F, 0x14) : c(0x0D, 0x2B, 0x20) }
    static var green800: Color { goldMode ? c(0x17, 0x20, 0x2A) : c(0x13, 0x3A, 0x2B) }
    static var green700: Color { goldMode ? c(0x26, 0x32, 0x3F) : c(0x1B, 0x4D, 0x39) }
    static var gold: Color { goldMode ? c(0xD9, 0xB4, 0x5A) : c(0xD4, 0xAF, 0x37) }
    static var goldSoft: Color { goldMode ? c(0xF1, 0xDD, 0xA0) : c(0xE8, 0xCF, 0x7A) }
    static var text: Color { goldMode ? c(0xF4, 0xEF, 0xE2) : c(0xF3, 0xEF, 0xE2) }
    static let textDim = Color(red: 0xB9 / 255, green: 0xC4 / 255, blue: 0xBD / 255)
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
    func makeBody(configuration: Configuration) -> some View {
        let pressed = configuration.isPressed
        configuration.label
            .foregroundColor(fg)
            .background(base)
            .overlay(LinearGradient(colors: [.white.opacity(0.22), .clear, .black.opacity(0.18)], startPoint: .top, endPoint: .bottom).allowsHitTesting(false))
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(border ?? .clear, lineWidth: 1))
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
            fg: kind == .primary ? Palette.green900 : kind == .danger ? .white : Palette.text,
            border: kind == .secondary ? Palette.gold : nil))
        .opacity(enabled ? 1 : 0.5)
        .disabled(!enabled)
        .accessibilityLabel(spokenText(label ?? title))
    }
}

/// زر صغير: الرجوع، والمزايدة، وأزرار الصفوف (مع مساحة لمس كافية)
struct SmallButton: View {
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
                .font(.system(size: fs(compact ? 12 : 15), weight: .bold))
                .lineLimit(1)
                .fixedSize(horizontal: compact, vertical: false)
                .frame(minWidth: compact ? 0 : 64, minHeight: compact ? 36 : 42)
                .padding(.horizontal, compact ? 7 : 12)
        }
        .buttonStyle(RaisedStyle(base: primary ? Palette.gold : Palette.green700, fg: primary ? Palette.green900 : Palette.text, border: primary ? nil : Palette.gold))
        .opacity(enabled ? 1 : 0.5)
        .disabled(!enabled)
        .accessibilityLabel(spokenText(label ?? title))
    }
}

/// شاشة كاملة قابلة للتمرير بخلفية التطبيق
struct Screen<Content: View>: View {
    var scroll = true
    /// المحتوى يملأ طول الشاشة على الأقل، فيقدر Spacer يدفع ما بعده لأسفلها
    var fill = false
    /// الشاشة ما تتمرر (الطاولة مع VoiceOver): فسحب الأصابع الثلاث يوصل دائماً لإيماءات اللعبة بدل ما يمرر الشاشة
    var lockScroll = false
    @ViewBuilder let content: () -> Content
    var body: some View {
        ZStack {
            // خلفية بعمق: أفتح قليلاً في الوسط وأغمق عند الأطراف
            RadialGradient(colors: [Palette.green800, Palette.green900], center: .center, startRadius: 0, endRadius: 600).ignoresSafeArea()
            if fill {
                GeometryReader { geo in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 14) { content() }.padding(16)
                            .frame(minHeight: geo.size.height, alignment: .top)
                    }
                    .scrollDisabled(lockScroll)
                    // ما ترتد ولا تنسحب لو المحتوى قد الشاشة (كانت الطاولة تتحرك كأنها صفحتين)
                    .modifier(BounceOnlyWhenScrolls())
                }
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
        HStack(spacing: 8) {
            Title(title).frame(maxWidth: .infinity, alignment: .leading)
            actions()
            if let onBack { TopBarBack(tabRoot: tabRoot, action: onBack) }
        }
    }
}

/// زر «رجوع» أعلى الصفحة: يختفي في صفحات التبويب داخل الواجهة الذهبية
private struct TopBarBack: View {
    let tabRoot: Bool
    let action: () -> Void
    @Environment(\.inGoldTabs) private var inGoldTabs
    @State private var id = UUID()
    var body: some View {
        if !(tabRoot && inGoldTabs) {
            SmallButton("رجوع", action: action)
                // إيماءة الرجوع في VoiceOver (حرف Z بإصبعين) تضغط هالزر، من أي مكان في الشاشة
                .onAppear { BackGesture.push(id, action) }
                .onDisappear { BackGesture.remove(id) }
        }
    }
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
    @ViewBuilder let content: () -> Content
    var body: some View {
        ZStack {
            Palette.green800.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(trSpoken(title)).font(.system(size: fs(21), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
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
