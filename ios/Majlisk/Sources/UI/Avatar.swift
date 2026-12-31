import SwiftUI
import PhotosUI

/// الصور الشخصية: تُحمّل من الخادم مرة وتُحفظ في الذاكرة، وتتحدث لما يغيّرها صاحبها
final class Avatars: ObservableObject {
    static let shared = Avatars()
    private var cache: [String: UIImage?] = [:]
    /// رقم نسخة لكل صورة: يزيد لما تغيّر صورتك فتنعاد قراءتها
    @Published private(set) var versions: [String: Int] = [:]

    func bump(_ uid: String) { DispatchQueue.main.async { self.cache[uid] = nil; self.versions[uid, default: 0] += 1 } }

    /// على الخيط الرئيسي: الذاكرة (cache) تنقرى وتنكتب من مكان واحد (كانت تنقرى من خيط ثاني فيطيح التطبيق)
    @MainActor func load(_ uid: String) async -> UIImage? {
        if let hit = cache[uid] { return hit }
        guard let url = URL(string: "\(Api.base)/avatar/\(uid)?v=\(versions[uid] ?? 0)") else { return nil }
        var img: UIImage?
        if let (data, resp) = try? await URLSession.shared.data(from: url), (resp as? HTTPURLResponse)?.statusCode == 200 {
            img = UIImage(data: data)
        }
        cache[uid] = .some(img)
        return img
    }

    /// نجهّز الصورة للرفع: مربعة من الوسط، 192×192، JPEG
    static func prepare(_ data: Data) -> String? {
        guard let src = UIImage(data: data) else { return nil }
        let side = min(src.size.width, src.size.height)
        let out = CGSize(width: 192, height: 192)
        let r = UIGraphicsImageRenderer(size: out)
        let img = r.image { _ in
            let scale = 192 / side
            let w = src.size.width * scale, h = src.size.height * scale
            src.draw(in: CGRect(x: (192 - w) / 2, y: (192 - h) / 2, width: w, height: h))
        }
        return img.jpegData(compressionQuality: 0.85)?.base64EncodedString()
    }
}

/// أيقونة دائرية بالصورة الشخصية، وإن ما فيه صورة فأول حرف من الاسم. للعين فقط: الاسم جنبها يقرأه VoiceOver
struct Avatar: View {
    let uid: String?
    let name: String
    var size: CGFloat = 36
    /// إطار المشترك (لصفحة الاختيار، "" = بدون). nil = إطاره المحفوظ
    var frame: String? = nil
    @ObservedObject private var avatars = Avatars.shared
    @ObservedObject private var looks = ProLooks.shared
    @ObservedObject private var players = Players.shared
    @State private var img: UIImage?

    private var bot: Bool { (uid ?? "").isEmpty || uid!.hasPrefix("bot-") }

    private var shownFrame: String? {
        if let frame { return frame.isEmpty ? nil : frame }
        return bot ? nil : looks.of(uid)?.f
    }

    var body: some View {
        let f = shownFrame
        ZStack {
            Circle().fill(Palette.green700)
            if let img { Image(uiImage: img).resizable().scaledToFill() }
            else { Text(trSpoken(bot ? "🤖" : String(name.trimmingCharacters(in: .whitespaces).prefix(1)))).font(.system(size: size * 0.42, weight: .bold)).foregroundColor(Palette.gold) }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().stroke(f == nil ? Palette.gold : .clear, lineWidth: 1.5))
        .background(ProFrame(f: f, size: size))
        .overlay(alignment: .top) { if f == "crown" { Text(verbatim: "👑").font(.system(size: max(10, size * 0.34))).offset(y: -size * 0.36) } }
        // ميدالية الشهر في لعبة الطاولة (داخل الطاولة بس): شارة صغيرة على طرف الصورة
        .overlay(alignment: .bottomTrailing) {
            if let uid, let m = players.tableMedals[uid], (1...3).contains(m) { Text(MEDAL_ICONS[m]).font(.system(size: max(11, size * 0.36))) }
        }
        // المستوى: شارة صغيرة على طرف الصورة من تحت (ما تاخذ مكان)
        .overlay(alignment: .bottom) {
            if let uid, size >= 28, let lv = players.tableLevels[uid] {
                Text(trSpoken(LEVEL_NAMES[safe: lv] ?? "")).font(.system(size: min(10, max(8, size * 0.2)), weight: .bold))
                    .foregroundColor(ProLooks.hex(0xF5D77A)).lineLimit(1).fixedSize()
                    .padding(.horizontal, 4)
                    .background(RoundedRectangle(cornerRadius: 7).fill(ProLooks.hex(0x140A0A).opacity(0.9)))
                    .overlay(RoundedRectangle(cornerRadius: 7).stroke(ProLooks.hex(0xD4AF37).opacity(0.55), lineWidth: 1))
                    .offset(y: size * 0.16)
            }
        }
        .accessibilityHidden(true)
        .task(id: "\(uid ?? "")|\(avatars.versions[uid ?? ""] ?? 0)") {
            img = bot ? nil : await avatars.load(uid!)
        }
    }
}

/// الملف الشخصي: صورتك الدائرية واسمك، وتغيير الصورة أو حذفها
struct ProfileScreen: View {
    let profile: Profile?
    let onBack: () -> Void
    @ObservedObject private var session = Session.shared
    @State private var pick: PhotosPickerItem?
    @State private var busy = false
    /// تغيير اسم المستخدم: متى يقدر يغيّر (0 = الحين، nil = ما وصل الرد بعد)
    @State private var nextAt: Double?
    @State private var renaming = false
    @State private var newName = ""
    @State private var renameError = ""
    @State private var confirmDelete = false

    var body: some View {
        // «حسابي» = ملفك الشخصي مثل ما يشوفه غيرك، وإعداداته في النقاط الثلاث فوق
        let wait = nextAt.map { $0 / 1000 - Date().timeIntervalSince1970 }.flatMap { $0 > 0 ? $0 : nil }
        PlayerProfileView(target: PlayerTarget(uid: session.uid, username: profile?.username), onClose: onBack, page: true, selfItems: {
            AnyView(Group {
                Button(tr("🚪 تسجيل الخروج")) { Session.shared.signOut() }
                Button(tr("⚠️ حذف الحساب"), role: .destructive) { confirmDelete = true }
            })
        }, selfEdit: { AnyView(editRows(wait)) })
        .confirm("حذف الحساب", isPresented: $confirmDelete,
                 message: "سيتم حذف حسابك نهائياً: اسم المستخدم، والعملات، وقائمة الأصدقاء، وبيانات الدخول. لا يمكن التراجع عن هذا الإجراء.",
                 confirm: "حذف نهائياً", destructive: true) {
            Announcer.announce("جارٍ حذف الحساب…")
            Task { @MainActor in
                do { try await Tables.deleteAccount(); Session.shared.signOut(); Announcer.announce("تم حذف حسابك نهائياً") }
                catch { Announcer.announce("تعذّر حذف الحساب الآن، حاول مرة أخرى") }
            }
        }
        .task(id: profile?.username ?? "") {
            if let r = try? await Api.post("/profile/rename", ["check": true]) { nextAt = (r["nextAt"] as? NSNumber)?.doubleValue ?? 0 }
        }
        .onChange(of: pick) { item in
            guard let item else { return }
            Task {
                busy = true
                defer { busy = false; pick = nil }
                guard let data = try? await item.loadTransferable(type: Data.self), let b64 = Avatars.prepare(data) else {
                    Announcer.announce("تعذّر فتح الصورة"); return
                }
                await send(["image": b64], ok: "تم تغيير صورتك", fail: "تعذّر رفع الصورة، حاول مرة أخرى")
            }
        }
    }

    /// صفحة «تعديل الملف الشخصي»: الصورة واسم المستخدم (وتحتهم الجنس والنبذة)
    private func editRows(_ wait: Double?) -> some View {
        VStack(spacing: 12) {
            Avatar(uid: session.uid, name: profile?.username ?? "", size: 84)
                .padding(3).overlay(Circle().stroke(Palette.gold, lineWidth: 2)).accessibilityHidden(true)
            HStack(spacing: 10) {
                PhotosPicker(selection: $pick, matching: .images) {
                    Text(trSpoken("📷 تغيير الصورة")).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text)
                        .frame(maxWidth: .infinity, minHeight: 48).background(Palette.green700).clipShape(RoundedRectangle(cornerRadius: 14))
                }
                .buttonStyle(.plain).disabled(busy).accessibilityLabel(spokenText("تغيير الصورة"))
                MButton("🗑️ حذف الصورة", enabled: !busy, label: "حذف الصورة") {
                    Task { await send(["remove": true], ok: "تم حذف صورتك", fail: "تعذّر حذف الصورة") }
                }
            }
            MButton("✏️ تغيير اسم المستخدم", enabled: nextAt != nil && wait == nil, label: "تغيير اسم المستخدم") { newName = ""; renameError = ""; renaming = true }
            Note(wait.map { "تقدر بعد \(Int($0 / 86400) + 1) يوم" } ?? "مرة كل ستة أشهر")
            if let uid = session.uid { ProLookSection(uid: uid, username: profile?.username ?? "") }
        }
        .sheet(isPresented: $renaming) {
            Sheet(title: "تغيير اسم المستخدم", onBack: { if !busy { renaming = false } }) {
                Text(trSpoken("اسمك الحالي: \(profile?.username ?? ""). بعد التغيير ما تقدر تغيّره مرة ثانية إلا بعد ستة أشهر، واسمك القديم يقدر ياخذه أي أحد."))
                    .foregroundColor(Palette.text)
                UsernameField(name: $newName)
                if !renameError.isEmpty { Text(trSpoken(renameError)).foregroundColor(Palette.goldSoft) }
                MButton("تأكيد التغيير", .primary, enabled: !busy) { Task { @MainActor in await rename() } }
            }
        }
    }

    private func rename() async {
        if let invalid = Usernames.validate(newName) { renameError = Usernames.errors[invalid] ?? ""; Announcer.announce(renameError); return }
        busy = true
        defer { busy = false }
        renameError = ""
        do {
            let r = try await Api.post("/profile/rename", ["username": newName])
            nextAt = (r["nextAt"] as? NSNumber)?.doubleValue ?? 0
            renaming = false
            Announcer.announce("تم تغيير اسمك إلى \(r.str("username", newName))")
        } catch {
            let code = (error as? ApiError)?.code ?? ""
            renameError = code == "too-soon" ? "ما تقدر تغيّر اسمك الحين، مرة كل ستة أشهر"
                : code == "same" ? "هذا اسمك الحالي"
                : Usernames.errors[code] ?? "حدث خطأ، حاول مرة أخرى"
            Announcer.announce(renameError)
        }
    }

    private func send(_ body: JSON, ok: String, fail: String) async {
        busy = true
        defer { busy = false }
        do {
            _ = try await Api.post("/profile/avatar", body)
            if let uid = session.uid { Avatars.shared.bump(uid) }
            Announcer.announce(ok)
        } catch { Announcer.announce(fail) }
    }
}
