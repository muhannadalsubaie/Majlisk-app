import SwiftUI

/// غرفة انتظار البطولة الفورية: الفرق، واللي بدون شريك (تطلب منهم شراكة من هنا)، والمباراة الجاية.
/// الميكروفون للكل، والكتم الفردي من الضغط على الاسم
struct WaitRoom: View {
    let v: TableView
    let uid: String
    @ObservedObject private var tours = Tours.shared
    @State private var t: JSON?
    @State private var busy = false
    @State private var now = Date().timeIntervalSince1970 * 1000
    @State private var skew: Double = 0
    /// البطولة خلصت: الغرفة تبقى دقيقة وترجع للشاشة الرئيسية
    @State private var endsAt: Double?

    private var wid: String { v.wait?.id ?? "" }

    private func act(_ path: String, _ extra: JSON, _ done: String?) {
        busy = true
        Task {
            do {
                let r = try await Tours.act(path, wid, extra)
                if let m = r.bool("team") ? "صرتوا فريق" : done { Announcer.announce(m) }
            } catch { Announcer.announce(Tours.error(error)) }
            busy = false
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(trSpoken("غرفة الانتظار")).font(.system(size: fs(22), weight: .heavy)).foregroundColor(Palette.text)
                .frame(maxWidth: .infinity).multilineTextAlignment(.center).accessibilityAddTraits(.isHeader)
            if let tv = t { content(tv) } else { Note("جارٍ التحميل…") }
        }
        .task(id: "\(wid)-\(tours.bump)") {
            while !Task.isCancelled {
                if let x = try? await Tours.get(wid) {
                    t = x
                    if let n = x["now"] as? NSNumber { skew = n.doubleValue - Date().timeIntervalSince1970 * 1000 }
                }
                let slow = t?.obj("spec").map { !$0.bool("instant") } ?? false
                try? await Task.sleep(nanoseconds: slow ? 15_000_000_000 : 4_000_000_000)
            }
        }
        .onAppear { endsAt = v.wait?.left.map { Date().timeIntervalSince1970 * 1000 + $0 } }
        .onChange(of: v.wait?.left) { left in endsAt = left.map { Date().timeIntervalSince1970 * 1000 + $0 } }
        .onReceive(Timer.publish(every: 1, on: .main, in: .common).autoconnect()) { _ in now = Date().timeIntervalSince1970 * 1000 }
    }

    private func mic(_ u: String) -> String {
        if v.voice.contains(where: { $0.uid == u && $0.mic && !$0.muted }) { return " 🎙️" }
        if v.voice.contains(where: { $0.uid == u }) { return " 🔈" }
        return ""
    }

    private func ms(_ o: JSON, _ k: String) -> Double { (o[k] as? NSNumber)?.doubleValue ?? 0 }

    /// المواعيد البعيدة: الوقت بدل عدّ الثواني
    private func nextText(_ label: String, _ s: Int, _ at: Double) -> String {
        if s >= 3600 { return tr("⚡ \(label)، \(Tours.whenText(at))") }
        if s >= 60 { return tr("⚡ \(label) بعد \(s / 60):\(String(format: "%02d", s % 60))") }
        return tr(s > 0 ? "⚡ \(label) بعد \(s)" : "⚡ \(label) الحين")
    }

    @ViewBuilder private func content(_ tv: JSON) -> some View {
        let nowS = now + skew
        let names = Dictionary(tv.objs("entrants").map { ($0.str("id"), $0.str("name")) }, uniquingKeysWith: { a, _ in a })
        let next = tv.objs("matches")
            .filter { ["wait", "open"].contains($0.str("st")) && !(names[$0.str("ea")] ?? "").isEmpty && !(names[$0.str("eb")] ?? "").isEmpty }
            .min { ms($0, "at") < ms($1, "at") }
        if let endsAt {
            let champ = names[tv.str("champId")] ?? ""
            VStack(spacing: 4) {
                Text(trSpoken(champ.isEmpty ? "🏆 انتهت البطولة" : "🏆 البطل \(champ)")).font(.system(size: fs(17), weight: .heavy))
                Text(trSpoken("ترجع للشاشة الرئيسية بعد \(max(0, Int((endsAt - now) / 1000)))")).font(.system(size: fs(15), weight: .bold))
            }
            .foregroundColor(.black).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(12)
            .background(RoundedRectangle(cornerRadius: 14).fill(Color(red: 0xE8 / 255, green: 0xA3 / 255, blue: 0x17 / 255)))
            .accessibilityElement(children: .combine)
        } else if let next {
            let s = max(0, Int((ms(next, "at") - nowS) / 1000))
            VStack(spacing: 4) {
                Text(nextText(next.str("label"), s, ms(next, "at"))).font(.system(size: fs(17), weight: .heavy))
                Text("\(names[next.str("ea")] ?? "") ضد \(names[next.str("eb")] ?? "")").font(.system(size: fs(15), weight: .bold))
            }
            .foregroundColor(.black).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(12)
            .background(RoundedRectangle(cornerRadius: 14).fill(Color(red: 0xE8 / 255, green: 0xA3 / 255, blue: 0x17 / 255)))
            .accessibilityElement(children: .combine)
        }
        let pk = tv.obj("pick")
        let teams: [([String], [String])] = pk.map { $0.objs("teams").map { ($0.strs("uids"), $0.strs("names")) } }
            ?? tv.objs("entrants").filter { !$0.strs("uids").isEmpty }.map { ($0.strs("uids"), $0.strs("names")) }
        let spec = tv.obj("spec")
        if !teams.isEmpty {
            SectionTitle(spec?.int("teamSize") == 2 ? ((spec?.int("seats") ?? 0) > 0 ? "الفرق (\(teams.count) من \(spec?.int("seats") ?? 0))" : "الفرق (\(teams.count))") : "المشاركين")
            ForEach(teams.indices, id: \.self) { i in
                let (us, ns) = teams[i]
                PickLine(uid: us.first { !$0.hasPrefix("bot:") } ?? "", name: ns.joined(separator: " و"),
                         sub: us.map { mic($0).trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }.joined(separator: "، "))
            }
        }
        if let pk { pickPart(tv, pk, nowS) } else {
            // بالقرعة: اللي وافقوا لين تبدأ
            let ok = tv.objs("players").filter { $0.str("st") == "a" }
            if teams.isEmpty && !ok.isEmpty {
                SectionTitle("وافقوا (\(ok.count))")
                ForEach(ok.indices, id: \.self) { i in
                    PickLine(uid: ok[i].str("uid"), name: ok[i].str("name"), mic: mic(ok[i].str("uid")))
                        .onTapGesture { PlayerMenu.shared.open = ok[i].str("uid") }
                }
            }
        }
    }

    @ViewBuilder private func pickPart(_ tv: JSON, _ pk: JSON, _ nowS: Double) -> some View {
        let open = pk.bool("open")
        let singles = pk.objs("singles")
        let iAmSingle = singles.contains { $0.str("uid") == uid }
        let out = tv.obj("partnerOut")?.str("uid")
        let incoming = Set(tv.objs("partnerIn").map { $0.str("uid") })
        let refused = Set(pk.strs("refusedMe"))
        if !singles.isEmpty {
            SectionTitle("بدون شريك")
            ForEach(singles.indices, id: \.self) { i in
                let p = singles[i]
                let u = p.str("uid"), n = p.str("name"), o = p.str("out")
                let sub = u == uid && out != nil ? "أرسلت طلب لـ\(o)" : (!o.isEmpty ? "أرسل طلب لـ\(o)" : "")
                if !open || u == uid || !iAmSingle {
                    PickLine(uid: u, name: n, sub: sub, button: u == uid && out != nil && open ? "إلغاء" : nil, enabled: !busy, mic: mic(u)) { act("pick-cancel", [:], "ألغيت الطلب") }
                } else if incoming.contains(u) {
                    PickLine(uid: u, name: n, sub: "طلبك شريك 👋", button: "موافق", enabled: !busy,
                             second: ("رفض", { act("pick-answer", ["from": u, "ok": false], "رفضت") }), mic: mic(u)) {
                        act("pick-answer", ["from": u, "ok": true], "صرتوا فريق")
                    }
                } else if u == out {
                    PickLine(uid: u, name: n, sub: "بانتظار رده", button: "إلغاء", enabled: !busy, mic: mic(u)) { act("pick-cancel", [:], "ألغيت الطلب") }
                } else if out != nil || refused.contains(u) {
                    PickLine(uid: u, name: n, sub: refused.contains(u) ? "رفض طلبك" : sub, mic: mic(u))
                } else {
                    PickLine(uid: u, name: n, sub: sub, button: "طلب شراكة", enabled: !busy, mic: mic(u)) { act("pick", ["to": u], "وصل الطلب لـ\(n)") }
                }
            }
        }
        if open {
            let waiting = pk.objs("waiting").map { $0.str("name") }
            let s = max(0, Int((ms(pk, "fillAt") - nowS) / 1000))
            Note("\(waiting.isEmpty ? "" : "ما ردوا: \(waiting.joined(separator: "، ")) · ")القرعة بعد \(s / 60):\(String(format: "%02d", s % 60))")
        }
    }
}
