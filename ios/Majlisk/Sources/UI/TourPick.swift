import SwiftUI

/// «عندي شريك» يطلع المدعوين، و«ما عندي شريك» يدخلك غرفة الانتظار
struct PickPartnerSheet: View {
    let target: PickTarget
    let onClose: () -> Void
    @ObservedObject private var tours = Tours.shared
    @State private var list = false
    @State private var t: JSON?
    @State private var busy = false

    private func goRoom() {
        onClose()
        if let w = t?.strOrNil("waitRoom"), !w.isEmpty { Tours.shared.room = w }
    }

    var body: some View {
        Sheet(title: "اختر شريكك") { content }
            .onAppear { list = target.list }
            .task(id: tours.bump) { if let v = try? await Tours.get(target.id) { t = v } }
    }

    @ViewBuilder private var content: some View {
        if !list {
            MButton("عندي شريك", .primary) { list = true }
            MButton("ما عندي شريك") { goRoom() }
        } else if let v = t {
            let me = v.objs("players").first { $0.bool("me") }?.str("uid") ?? ""
            let pk = v.obj("pick")
            let inTeam = Set((pk?.objs("teams") ?? []).flatMap { $0.strs("uids") })
            let refused = Set(pk?.strs("refusedMe") ?? [])
            if pk == nil || !(pk?.bool("open") ?? false) {
                BodyText("انتهى وقت اختيار الشركاء.")
                MButton("غرفة الانتظار") { goRoom() }
            } else if inTeam.contains(me) {
                BodyText("عندك شريك.")
                MButton("غرفة الانتظار") { goRoom() }
            } else if let out = v.obj("partnerOut") {
                BodyText("أرسلت طلب لـ\(out.str("name"))، ننتظر رده.")
                MButton("إلغاء الطلب", enabled: !busy) {
                    busy = true
                    Task { _ = try? await Tours.act("pick-cancel", target.id); busy = false }
                }
                MButton("غرفة الانتظار", .primary) { goRoom() }
            } else {
                let people = v.objs("players").filter { p in
                    let u = p.str("uid"); return u != me && p.str("st") != "d" && !inTeam.contains(u) && !refused.contains(u)
                }
                if people.isEmpty { BodyText("ما فيه أحد متاح الحين.") }
                ForEach(people.indices, id: \.self) { i in
                    let p = people[i]
                    PickLine(uid: p.str("uid"), name: p.str("name"), sub: p.str("st") == "p" ? "ما رد على الدعوة" : "", button: "اختيار", enabled: !busy) {
                        busy = true
                        Task {
                            do {
                                let r = try await Tours.act("pick", target.id, ["to": p.str("uid")])
                                Announcer.announce(r.bool("team") ? "صرتوا فريق" : "وصل الطلب لـ\(p.str("name"))")
                                goRoom()
                            } catch { Announcer.announce(Tours.error(error)) }
                            busy = false
                        }
                    }
                }
                MButton("ما عندي شريك") { goRoom() }
            }
        } else {
            Note("جارٍ التحميل…")
        }
    }
}

/// طلب شراكة وصلك: الموافقة تدخلك البطولة وغرفة الانتظار
struct PartnerRequestSheet: View {
    let req: PartnerReq
    let onClose: () -> Void
    var body: some View {
        Sheet(title: "🤝 طلب شراكة") {
            BodyText(req.text)
            MButton("موافق", .primary) {
                onClose()
                Task {
                    do {
                        let r = try await Tours.act("pick-answer", req.id, ["from": req.from, "ok": true])
                        Announcer.announce("صرتوا فريق")
                        if let w = r.strOrNil("wait"), !w.isEmpty { Tours.shared.room = w }
                    } catch { Announcer.announce(Tours.error(error)) }
                }
            }
            MButton("رفض") {
                onClose()
                Task { do { _ = try await Tours.act("pick-answer", req.id, ["from": req.from, "ok": false]) } catch { Announcer.announce(Tours.error(error)) } }
            }
        }
    }
}

/// سطر لاعب: صورته واسمه وتحته حالته، وزر على الطرف (أو زرين)
struct PickLine: View {
    let uid: String
    let name: String
    var sub = ""
    var button: String? = nil
    var enabled = true
    var second: (String, () -> Void)? = nil
    var mic = ""
    var action: () -> Void = {}
    var body: some View {
        HStack(spacing: 10) {
            Avatar(uid: uid, name: name, size: 34)
            VStack(alignment: .leading, spacing: 2) {
                Text(name + mic).font(.system(size: fs(15), weight: .bold)).foregroundColor(Palette.text)
                if !sub.isEmpty { Text(trSpoken(sub)).font(.system(size: fs(12))).foregroundColor(Palette.textDim) }
            }
            Spacer(minLength: 0)
            if let button { MButton(button, fill: false, enabled: enabled, action: action) }
            if let second { MButton(second.0, fill: false, enabled: enabled, action: second.1) }
        }
        .padding(10)
        .background(RoundedRectangle(cornerRadius: 12).fill(UiTheme.card))
        .accessibilityElement(children: .contain)
    }
}
