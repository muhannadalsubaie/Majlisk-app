import SwiftUI

/// تنبيه في صفحة التنبيهات (يبقى ٢٤ ساعة في السيرفر)
struct NoteItem: Identifiable, Equatable {
    let id: String; let at: Double; let kind: String; let text: String; let tourId: String; let live: Bool; let pub: Bool
}

/// التنبيهات: الجرس في الرئيسية (عليه عدد الجديد) وصفحتها.
/// الجديد ينحسب لين تفتح الصفحة. دعوة البطولة فيها انضم/رفض بس وهي لسا مفتوحة لك
@MainActor
final class Notes: ObservableObject {
    static let shared = Notes()
    @Published var list: [NoteItem] = []
    @Published var unread = 0
    @Published var open = false
    /// دعوة بطولة وصلت الحين: تطلع فوق أي شاشة (حتى الطاولة)
    @Published var invite: TourNotice?

    func refresh() {
        Task {
            guard let r = try? await Api.get("/me/notes") else { return }
            list = r.objs("notes").map { o in
                NoteItem(id: o.str("id"), at: (o["at"] as? NSNumber)?.doubleValue ?? 0, kind: o.str("kind"), text: o.str("text"),
                         tourId: o.str("tourId"), live: o.bool("live"), pub: o.bool("pub"))
            }
            if !open { unread = r.int("unread") }
        }
    }
    /// فتحت الصفحة: الرقم يختفي
    func seen() {
        unread = 0
        Task { _ = try? await Api.post("/me/notes/seen") }
    }
    /// وصل تنبيه جديد (من السيرفر مباشرة)
    func arrived() { if !open { unread += 1 }; refresh() }

    /// يرد على دعوة البطولة (من النافذة أو صفحة التنبيهات)
    func answer(_ id: String, ok: Bool) async {
        do {
            let r = try await Tours.act("respond", id, ["ok": ok])
            Announcer.announceNow(ok ? "انضميت للبطولة" : "رفضت الدعوة")
            if ok { Tours.shared.afterJoin(id, r) }
        }
        catch { Announcer.announceNow(Tours.error(error)) }
        refresh()
    }
}

/// الجرس تحت «المتصدرين»: عليه عدد التنبيهات الجديدة
struct NotesBell: View {
    @ObservedObject private var notes = Notes.shared
    var body: some View {
        Button { notes.open = true } label: {
            Text("🔔").font(.system(size: 22))
                .frame(width: 46, height: 46)
                .background(Circle().fill(UiTheme.card))
                .overlay(Circle().stroke(Color.white.opacity(0.2), lineWidth: 1))
                .overlay(alignment: .topLeading) {
                    if notes.unread > 0 {
                        Text(notes.unread > 99 ? "99+" : "\(notes.unread)").font(.system(size: 12, weight: .heavy)).foregroundColor(.white)
                            .padding(.horizontal, 6).padding(.vertical, 1)
                            .background(Capsule().fill(Color(red: 0.83, green: 0.18, blue: 0.18)))
                            .offset(x: -4, y: -4)
                    }
                }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText(notes.unread > 0 ? "التنبيهات، \(notes.unread) جديدة" : "التنبيهات"))
        .onAppear { notes.refresh() }
    }
}

private func noteIcon(_ kind: String) -> String {
    switch kind {
    case "invite": return "📨"; case "match": return "⚔️"; case "result": return "📊"; case "qualify": return "✅"
    case "champ": return "🏆"; case "dev": return "📢"; case "table": return "👋"; default: return "🔔"
    }
}

/// «قبل دقيقتين · ٩:٣٠ م»
private func agoText(_ at: Double) -> String {
    let m = max(0, Int((Date().timeIntervalSince1970 * 1000 - at) / 60_000))
    let ago: String
    switch m {
    case 0: ago = "الحين"
    case 1: ago = "قبل دقيقة"
    case 2: ago = "قبل دقيقتين"
    case 3..<60: ago = "قبل \(m) دقيقة"
    case 60..<120: ago = "قبل ساعة"
    case 120..<180: ago = "قبل ساعتين"
    default: ago = "قبل \(m / 60) ساعات"
    }
    let f = DateFormatter(); f.locale = Locale(identifier: "ar"); f.timeZone = TimeZone(identifier: "Asia/Riyadh"); f.dateFormat = "h:mm a"
    return "\(ago) · \(f.string(from: Date(timeIntervalSince1970: at / 1000)))"
}

/// صفحة التنبيهات
struct NotesView: View {
    @ObservedObject private var notes = Notes.shared
    let onClose: () -> Void
    var body: some View {
        Screen {
            TopBar("التنبيهات", onBack: onClose)
            if notes.list.isEmpty { Note("ما فيه تنبيهات. التنبيهات تنمسح بعد ٢٤ ساعة") }
            ForEach(notes.list) { n in NoteRow(n: n, onClose: onClose) }
        }
        .onAppear { notes.seen(); notes.refresh() }
    }
}

private struct NoteRow: View {
    let n: NoteItem
    let onClose: () -> Void
    @State private var busy = false
    private var live: Bool { n.kind == "invite" && n.live }
    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Text(noteIcon(n.kind)).font(.system(size: 22)).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 6) {
                Text(trSpoken(n.text)).font(.system(size: fs(15))).foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                // دعوة لسا مفتوحة: انضم/رفض من هنا. البطولة العامة: صفحتها (التسجيل منها)
                if live {
                    HStack(spacing: 8) {
                        if n.pub { MButton("صفحة البطولة", .primary, fill: false) { Tours.shared.openId = n.tourId; onClose() } }
                        else {
                            MButton("انضم", .primary, fill: false, enabled: !busy) { busy = true; Task { await Notes.shared.answer(n.tourId, ok: true); busy = false } }
                            MButton("رفض", fill: false, enabled: !busy) { busy = true; Task { await Notes.shared.answer(n.tourId, ok: false); busy = false } }
                        }
                    }
                }
                Text(agoText(n.at)).font(.system(size: fs(12))).foregroundColor(Palette.textDim).accessibilityHidden(true)
            }
        }
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 14).fill(UiTheme.card))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.white.opacity(0.13), lineWidth: 1))
        .contentShape(Rectangle())
        .onTapGesture { if !n.tourId.isEmpty && !(live && !n.pub) { Tours.shared.openId = n.tourId; onClose() } }
        .accessibilityElement(children: live ? .contain : .combine)
        .accessibilityLabel(live ? Text("") : spokenText("\(n.text)، \(agoText(n.at))"))
    }
}

/// دعوة بطولة وصلتك: فوق أي شاشة (حتى لو أنت في طاولة)
struct TourInviteSheet: View {
    let n: TourNotice
    let onClose: () -> Void
    var body: some View {
        Sheet(title: "📨 دعوة لبطولة") {
            BodyText(n.text)
            MButton("انضم", .primary) { onClose(); Task { await Notes.shared.answer(n.id, ok: true) } }
            MButton("رفض") { onClose(); Task { await Notes.shared.answer(n.id, ok: false) } }
            MButton("بعدين") { onClose() }
        }
    }
}
