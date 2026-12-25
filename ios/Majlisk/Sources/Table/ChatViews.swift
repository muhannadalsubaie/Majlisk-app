import SwiftUI

/// زر الدردشة الكتابية (فوق الميكروفون): عليه عدد الرسائل غير المقروءة
struct ChatButton: View {
    @ObservedObject var conn: TableConnection
    /// علامة بس بدون كتابة (بلوت «أوراق كبيرة»: فوق في الزاوية)
    var icon = false
    let open: () -> Void
    var body: some View {
        if icon {
            Button(action: open) { TableIcon.face("ellipsis.bubble.fill") }
                .buttonStyle(RaisedStyle(base: Palette.green700, fg: Palette.goldSoft, border: Palette.gold))
                .overlay(alignment: .topTrailing) {
                    if conn.unread > 0 {
                        Text(verbatim: conn.unread > 9 ? "9+" : "\(conn.unread)").font(.system(size: 11, weight: .bold)).foregroundColor(.white)
                            .padding(.horizontal, 5).frame(minWidth: 18, minHeight: 18)
                            .background(Color(red: 0.78, green: 0.16, blue: 0.16), in: Capsule())
                            .offset(x: 6, y: -6).allowsHitTesting(false)
                    }
                }
                .accessibilityLabel(spokenText(label))
        } else { pill }
    }
    private var label: String { conn.unread > 0 ? "الدردشة، \(conn.unread) رسائل جديدة" : "الدردشة" }
    private var pill: some View {
        Button(action: open) {
            Text(trSpoken(conn.unread > 0 ? "💬 الدردشة (\(conn.unread))" : "💬 الدردشة"))
                // زي الأندرويد: على قد الكلام (كان maxWidth يمدّه لين ٢٠٠)، وخط عادي مو عريض
                .font(.system(size: fsT(13)))
                .lineLimit(1)
                .padding(.horizontal, 12).padding(.vertical, 6)
                .frame(minHeight: 40)
                .fixedSize()
                .foregroundColor(Palette.green900)
                .background(Palette.gold)
                .clipShape(RoundedRectangle(cornerRadius: 20))
        }
        .accessibilityLabel(spokenText(label))
    }
}

/// علامات أعلى الطاولة (الدردشة والميكروفون بدون كتابة): كلها بمقاس واحد
enum TableIcon {
    static func face(_ name: String) -> some View {
        Image(systemName: name).font(.system(size: 19, weight: .semibold)).frame(width: 44, height: 42).contentShape(Rectangle())
    }
}

/// آخر رسالة وصلت: تظهر ٥ ثوانٍ في الزاوية (VoiceOver يقرؤها من الإعلان، فلا نكررها هنا)
struct ChatToast: View {
    @ObservedObject var conn: TableConnection
    @State private var shown: TableToast?
    /// آخر إشعار ظهر (على مستوى التطبيق، حتى ما يتكرر لو انبنت الشاشة من جديد)
    private static var lastSeq = 0
    var body: some View {
        Group {
            if let m = shown {
                Text(m.text)
                    .font(.system(size: fsT(13)))
                    .lineLimit(3)
                    .foregroundColor(Palette.text)
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .frame(maxWidth: 170, alignment: .leading)
                    .background(Color.black.opacity(0.8))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold, lineWidth: 1))
                    .padding(12)
                    .accessibilityHidden(true)
            }
        }
        .onAppear { show(conn.toast) }
        .onChange(of: conn.toast) { show($0) }
    }

    /// كل إشعار يظهر مرة وحدة ٥ ثوانٍ، ولو رجعت الشاشة (مثل بعد قفل الدردشة) ما يرجع القديم
    private func show(_ t: TableToast?) {
        guard let t else { shown = nil; return }
        guard t.seq > Self.lastSeq else { return }
        Self.lastSeq = t.seq
        shown = t
        DispatchQueue.main.asyncAfter(deadline: .now() + 5) { if shown == t { shown = nil } }
    }
}

/// نافذة الدردشة: الرسائل، وخانة الكتابة وزر الإرسال
struct ChatSheet: View {
    @ObservedObject var conn: TableConnection
    let close: () -> Void
    @State private var text = ""
    @AccessibilityFocusState private var inputFocus: Bool
    var body: some View {
        Sheet(title: "الدردشة", onBack: close) {
          // أول ما تنفتح: تنزل لآخر الرسائل، ومؤشر VoiceOver يروح لخانة الكتابة (بعد أحدث رسالة على طول)
          ScrollViewReader { proxy in
            VStack(alignment: .leading, spacing: 12) {
            if conn.chat.isEmpty { Note("ما فيه رسائل بعد.") }
            ForEach(conn.chat) { m in
                HStack {
                    if m.mine { Spacer(minLength: 40) }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(trSpoken(m.mine ? "أنت" : m.name)).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft)
                        Text(trSpoken(m.text)).font(.system(size: fsT(15))).foregroundColor(Palette.text)
                    }
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .background(m.mine ? Color(red: 0.23, green: 0.37, blue: 0.18) : Palette.green700)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(spokenText("\(m.mine ? "أنت" : m.name): \(m.text)"))
                    // الضغط على رسالة لاعب ثاني: تنقفل الدردشة وتنفتح خياراته (صداقة، إبلاغ…)
                    .modifier(ChatPersonTap(m: m, before: close))
                    if !m.mine { Spacer(minLength: 40) }
                }
            }
            // زر الإرسال في الكيبورد يرسل على طول
            TextField(tr("اكتب رسالة…"), text: $text)
                .submitLabel(.send)
                .onSubmit { if !text.trimmingCharacters(in: .whitespaces).isEmpty { conn.sendChat(text); text = "" } }
                .onChange(of: text) { t in if t.count > 200 { text = String(t.prefix(200)) } }
                .font(.system(size: fsT(15))).foregroundColor(Palette.text)
                .padding(.horizontal, 14).frame(minHeight: 46)
                .background(Palette.green800)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.green700, lineWidth: 1))
                .accessibilityLabel(spokenText("اكتب رسالة"))
                .accessibilityFocused($inputFocus)
                .id("chat-input")
            // تنبيه (مثل حظر المطوّر من الدردشة) يطلع هنا بعد، لأن النافذة تغطي الطاولة
            NoticeBanner()
            MButton("إرسال", .primary, enabled: !text.trimmingCharacters(in: .whitespaces).isEmpty) {
                conn.sendChat(text); text = ""
            }
            Color.clear.frame(height: 1).id("chat-bottom")
            }
            .onAppear {
                // تفتح على أسفل الصفحة على طول (نعيدها بعد ما تكمل حركة الفتح، لأن المقاس يتغير)
                proxy.scrollTo("chat-bottom", anchor: .bottom)
                for d in [0.15, 0.4] {
                    DispatchQueue.main.asyncAfter(deadline: .now() + d) { proxy.scrollTo("chat-bottom", anchor: .bottom) }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    if UIAccessibility.isVoiceOverRunning { inputFocus = true }
                }
            }
            // رسالة جديدة وهي مفتوحة: تنزل لها
            .onChange(of: conn.chat.count) { _ in withAnimation { proxy.scrollTo("chat-bottom", anchor: .bottom) } }
          }
        }
    }
}

/// الدردشة تحت الطاولة: فوق مربع صغير بآخر الرسائل (ارتفاعه محدود، ما يوصل للأوراق، ويتمرر)،
/// وتحته خانة الكتابة وزر الإرسال جنب الميكروفون. تكتب وتضغط إرسال وتنرسل على طول
struct ChatBar<Mic: View>: View {
    @ObservedObject var conn: TableConnection
    @ViewBuilder let mic: () -> Mic
    @State private var text = ""
    private var canSend: Bool { !text.trimmingCharacters(in: .whitespaces).isEmpty }
    private func send() { guard canSend else { return }; conn.sendChat(text); text = "" }
    var body: some View {
        VStack(spacing: 6) {
            if !conn.chat.isEmpty {
                ScrollViewReader { proxy in
                    ScrollView {
                        VStack(alignment: .leading, spacing: 3) {
                            ForEach(conn.chat) { m in
                                (Text(trSpoken("\(m.mine ? "أنت" : m.name): ")).foregroundColor(Palette.goldSoft) + Text(trSpoken(m.text)).foregroundColor(Palette.text))
                                    .font(.system(size: fsT(13)))
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .modifier(ChatPersonTap(m: m))
                                    .id(m.id)
                            }
                        }
                        .padding(.horizontal, 10).padding(.vertical, 6)
                    }
                    // على قد الرسائل، وبحد أقصى ٩٦ (ما يوصل للأوراق، والباقي يتمرر)
                    .frame(height: min(96, CGFloat(conn.chat.count) * 20 + 12))
                    .background(Color.black.opacity(0.6))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.green700, lineWidth: 1))
                    .onAppear { if let l = conn.chat.last { proxy.scrollTo(l.id, anchor: .bottom) } }
                    .onChange(of: conn.chat.count) { _ in if let l = conn.chat.last { withAnimation { proxy.scrollTo(l.id, anchor: .bottom) } } }
                }
            }
            HStack(spacing: 8) {
                TextField(tr("اكتب رسالة…"), text: $text)
                    .submitLabel(.send)
                    .onSubmit(send)
                    .onChange(of: text) { t in if t.count > 200 { text = String(t.prefix(200)) } }
                    .font(.system(size: fsT(14)))
                    .foregroundColor(Palette.text)
                    .padding(.horizontal, 14).frame(minHeight: 44)
                    .background(Palette.green800)
                    .clipShape(RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(Palette.green700, lineWidth: 1))
                    .accessibilityLabel(spokenText("اكتب رسالة"))
                // زر الإرسال (مكان زر الدردشة)
                Button(action: send) {
                    Text(trSpoken("إرسال ➤"))
                        .font(.system(size: fsT(13), weight: .bold))
                        .padding(.horizontal, 14).frame(minHeight: 44)
                        .foregroundColor(Palette.green900)
                        .background(canSend ? Palette.gold : Palette.goldSoft.opacity(0.5))
                        .clipShape(RoundedRectangle(cornerRadius: 20))
                }
                .accessibilityLabel(spokenText("إرسال"))
                mic()
            }
        }
        // الرسائل ظاهرة دائماً: ما فيه «غير مقروءة»
        .onAppear { conn.chatOpen = true }
        .onDisappear { conn.chatOpen = false }
    }
}

/// رسالة لاعب ثاني في الدردشة: الضغط عليها يفتح خياراته (صداقة، إبلاغ…)، ونفسها إجراء لقارئ الشاشة
struct ChatPersonTap: ViewModifier {
    let m: ChatMessage
    var before: () -> Void = {}
    private var person: Bool { !m.mine && !m.uid.isEmpty && m.uid != "system" && !m.uid.hasPrefix("bot-") }
    private func open() {
        before()
        let u = m.uid
        // بعد ما تنقفل نافذة الدردشة (نافذة فوق نافذة ما تنفتح)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) { PlayerMenu.shared.open = u }
    }
    func body(content: Content) -> some View {
        if person {
            content.contentShape(Rectangle()).onTapGesture { open() }
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { open() }
                .accessibilityAction(named: Text(trSpoken("إبلاغ عن \(m.name)"))) { open() }
        } else { content }
    }
}

/// طاولة بدون نت: زر باهت ومكتوب تحته «يحتاج إنترنت» (الضغط يقولها بس)
struct NetPill: View {
    let label: String
    /// علامة بس بدون كتابة
    var icon: String? = nil
    var body: some View {
        if let icon {
            TableIcon.face(icon).foregroundColor(Palette.textDim)
                .background(Palette.green700).clipShape(RoundedRectangle(cornerRadius: 14))
                .modifier(NeedsNet(label: label))
        } else { pill.modifier(NeedsNet(label: label)) }
    }
    private var pill: some View {
        VStack(spacing: 1) {
            Text(trSpoken(label)).font(.system(size: fsT(13), weight: .bold)).foregroundColor(Palette.text).lineLimit(1)
            Text(tr(NEEDS_NET)).font(.system(size: fsT(10))).foregroundColor(Palette.textDim).lineLimit(1)
        }
        .padding(.horizontal, 12).padding(.vertical, 4)
        .frame(minHeight: 40)
        .background(Palette.green700)
        .clipShape(RoundedRectangle(cornerRadius: 20))
    }
}

private struct NeedsNet: ViewModifier {
    let label: String
    func body(content: Content) -> some View {
        content
        .opacity(0.45)
        .contentShape(Rectangle())
        .onTapGesture { Announcer.announce(NEEDS_NET) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr("\(label)، \(NEEDS_NET)"))
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { Announcer.announce(NEEDS_NET) }
    }
}
