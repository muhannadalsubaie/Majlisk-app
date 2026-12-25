import SwiftUI

/// شاشة «حدّث التطبيق»: ما تطلع إلا إذا المطور شغّلها. إجبارية (زر تحديث بس)، أو اختيارية (ومعها «ذكرني لاحقاً»)
final class AppUpdate: ObservableObject {
    struct Due: Equatable { let id: Int64; let must: Bool; let text: String; let url: String }
    static let shared = AppUpdate()
    static let release = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
    @Published var due: Due?

    func refresh() {
        Task {
            // ما وصل رد: يبقى اللي على الشاشة مثل ما هو
            guard let o = try? await Api.get("/me/update?p=ios&v=\(Self.release)") else { return }
            let d = o.obj("update").map { u in
                Due(id: (u["id"] as? NSNumber)?.int64Value ?? 0, must: u.str("mode") == "must", text: u.str("text"), url: u.str("url"))
            }
            let sp = UserDefaults.standard
            // «ذكرني لاحقاً»: يرجع بعد يوم، أو على طول لو المطور أرسل تنبيه جديد
            let waiting = d.map { !$0.must && sp.string(forKey: "updLaterId") == String($0.id) && Date().timeIntervalSince1970 - sp.double(forKey: "updLaterAt") < 24 * 3600 } ?? false
            await MainActor.run { let next = waiting ? nil : d; if self.due != next { self.due = next } }
        }
    }

    func later() {
        if let d = due, d.id > 0 {
            UserDefaults.standard.set(String(d.id), forKey: "updLaterId")
            UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: "updLaterAt")
        }
        due = nil
    }
}

struct UpdateScreen: View {
    let d: AppUpdate.Due
    var body: some View {
        Screen {
            HStack { Spacer(); Logo(size: 100); Spacer() }
            Title("تحديث جديد")
            BodyText(d.text)
            MButton("تحديث", .primary) { if let u = URL(string: d.url) { UIApplication.shared.open(u) } }
            if !d.must { MButton("ذكرني لاحقاً") { AppUpdate.shared.later() } }
        }
        .onAppear {
            // المؤشر ينتقل للشاشة الجديدة، وبعدها ينقرأ النص
            UIAccessibility.post(notification: .screenChanged, argument: nil)
            DispatchQueue.main.asyncAfter(deadline: .now() + 1) { Announcer.announce(tr(d.text)) }
        }
    }
}

/// لوحة المطور: وش يشتغل من تنبيهات التحديث. كلها مطفية لين يحفظها هو
struct UpdatePanel: View {
    @State private var bar = false
    @State private var box = false
    @State private var oldText = "فيه تحديث جديد. حدّث التطبيق من المتجر."
    @State private var mode = 0
    @State private var on = 0
    @State private var min = ""
    @State private var text = "يجب تحديث التطبيق للمتابعة."
    @State private var msg = ""
    @State private var ready = false
    @State private var sure = false

    private func filled(_ s: String) -> Bool { !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    private var canSave: Bool { ready && (!(bar || box) || filled(oldText)) && (mode == 0 || (filled(min) && filled(text))) }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Note("كلها مطفية لين تشغلها وتضغط حفظ. نسخة جوالك: \(AppUpdate.release)")
            old
            screen
            MButton("حفظ", .primary, enabled: canSave) { if mode == 2 { sure = true } else { save() } }
            if !msg.isEmpty { Text(trSpoken(msg)).font(.system(size: fs(13))).foregroundColor(Palette.goldSoft) }
        }
        .task { await load() }
        .alert(tr("شاشة إجبارية"), isPresented: $sure) {
            Button(tr("شغّلها"), role: .destructive) { save() }
            Button(tr("إلغاء"), role: .cancel) {}
        } message: {
            Text(trSpoken("كل من نسخته أقدم من \(min) ما يقدر يستخدم التطبيق لين يحدّث. تأكد إن النسخة \(min) نزلت في المتجر."))
        }
    }

    @ViewBuilder private var old: some View {
        SectionTitle("النسخ القديمة (2.0.10 وأقدم)")
        SwitchRow(label: "شريط كل ما فتحوا التطبيق", isOn: bar, onChange: { bar = $0 })
        SwitchRow(label: "نافذة أول ما يدخلون طاولة، مرة في اليوم", isOn: box, onChange: { box = $0 })
        if bar || box { Field(label: "نص الشريط والنافذة", text: $oldText) }
    }

    @ViewBuilder private var screen: some View {
        SectionTitle("شاشة التحديث (من 2.0.11 وطالع)")
        Segmented(label: "شاشة التحديث", choices: ["مطفية", "اختيارية", "إجبارية"], value: mode, isOwner: true) { m in
            mode = m
            // النص الجاهز يناسب النوع (لو ما غيّره المطور)
            if m == 1 && text == "يجب تحديث التطبيق للمتابعة." { text = "فيه تحديث جديد. حدّث التطبيق من المتجر." } else if m == 2 && text == "فيه تحديث جديد. حدّث التطبيق من المتجر." { text = "يجب تحديث التطبيق للمتابعة." }
        }
        if mode != 0 {
            Note(mode == 2 ? "إجبارية: فيها زر «تحديث» بس، وما يقدر يتخطاها." : "اختيارية: فيها «تحديث» و«ذكرني لاحقاً»، وترجع له بعد يوم.")
            Segmented(label: "تطلع في", choices: ["الكل", "الآيفون", "الأندرويد"], value: on, isOwner: true) { on = $0 }
            Field(label: "تطلع لكل نسخة أقدم من", text: Binding(get: { min }, set: { min = String($0.filter { $0.isNumber || $0 == "." }.prefix(12)) }), ltr: true)
            Field(label: "نص الشاشة", text: $text)
            MButton("معاينة عندي بس") {
                AppUpdate.shared.due = .init(id: 0, must: false, text: text, url: "https://apps.apple.com/app/id6828045074")
            }
        }
    }

    private func load() async {
        guard !ready else { return }
        guard let o = try? await Api.get("/admin/update") else { msg = "ما قدرنا نجيب الحالة الحالية. اقفل القسم وافتحه مرة ثانية."; return }
        let u = o.obj("update") ?? [:]
        let b = u.str("bar"), x = u.str("box")
        bar = !b.isEmpty; box = !x.isEmpty
        if bar || box { oldText = b.isEmpty ? x : b }
        if let s = u.obj("screen") {
            mode = s.str("mode") == "must" ? 2 : 1
            on = s.str("on") == "ios" ? 1 : s.str("on") == "android" ? 2 : 0
            min = s.str("min"); text = s.str("text")
        }
        ready = true
    }

    private func save() {
        var body: JSON = [:]
        if bar { body["bar"] = oldText }
        if box { body["box"] = oldText }
        if mode != 0 { body["screen"] = ["mode": mode == 2 ? "must" : "later", "on": ["all", "ios", "android"][on], "min": min, "text": text] }
        let off = !bar && !box && mode == 0
        Task { @MainActor in
            do {
                _ = try await Api.post("/admin/update", body)
                msg = off ? "انحفظ: كل التنبيهات مطفية" : "انحفظ واشتغل"
            } catch let e as ApiError {
                msg = e.code == "not-in-store" ? "ما انحفظ: هالنسخة ما نزلت في متجر آبل للحين، فما بيلقون تحديث"
                    : e.code == "bad-request" ? "ما انحفظ: اكتب رقم النسخة مثل 2.0.12، والنص" : "ما انحفظ، جرّب مرة ثانية"
            } catch { msg = "ما انحفظ، جرّب مرة ثانية" }
            Announcer.announce(msg)
        }
    }
}
