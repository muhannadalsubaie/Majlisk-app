import SwiftUI

/// «١ س و٢٠ د»
private func hm(_ ms: Double) -> String {
    let m = Int((max(ms, 0) + 59_999) / 60_000)
    return m >= 60 ? "\(m / 60) س\(m % 60 > 0 ? " و\(m % 60) د" : "")" : "\(m) د"
}

/// «٣ د ١٠ ث»
private func mmss(_ ms: Double) -> String {
    let s = Int((max(ms, 0) + 999) / 1000)
    return s >= 60 ? "\(s / 60) د \(s % 60) ث" : "\(s) ث"
}

/// طاولة مباراة البطولة قبل البداية: الطرفين بصورهم، ومين جاهز، والعد التنازلي.
/// لما يضغط الكل «جاهز» تبدأ على طول، واللي ما جهز خلال ٥ دقايق من الموعد ينحسب غايب
struct TourLobby: View {
    let v: TableView
    let uid: String
    @ObservedObject var conn: TableConnection
    var body: some View {
        if let t = v.tour {
            TimelineView(.periodic(from: .now, by: 1)) { ctx in
                let now = ctx.date.timeIntervalSince1970 * 1000
                VStack(spacing: 10) {
                    Text(tr("🏆 \(t.name)")).font(.system(size: fs(18), weight: .heavy)).foregroundColor(Palette.gold).multilineTextAlignment(.center)
                    Text(tr(t.label + (t.bestOf == 3 ? " · أفضل ٢ من ٣ (\(t.wins.first ?? 0) - \(t.wins.dropFirst().first ?? 0))" : "")))
                        .font(.system(size: fs(13))).foregroundColor(Palette.textDim).multilineTextAlignment(.center)
                    HStack(alignment: .center) {
                        side(t, 0)
                        Text(tr("ضد")).font(.system(size: fs(16), weight: .heavy)).foregroundColor(Palette.gold).frame(width: 44)
                        side(t, 1)
                    }
                    let waiting = t.early && t.wins.reduce(0, +) == 0 && !t.done
                    if t.cancelled { BodyText("المنظّم لغى البطولة.") }
                    else if t.done { BodyText("خلصت المباراة.") }
                    else if waiting { BodyText("موعد مباراتكم \(Tours.whenText(t.at)) (بعد \(hm(t.at - now))). تبون تبدون الحين؟ إذا ضغطتوا «جاهز» كلكم تبدأ على طول، وإذا أحد قال «لا» ترجع لموعدها.") }
                    else if let n = t.nextAt, t.instant, t.wins.reduce(0, +) == 0 {
                        Text(tr("تبدأ بعد \(mmss(n - now))")).font(.system(size: fs(22), weight: .heavy)).foregroundColor(Palette.gold).frame(maxWidth: .infinity)
                    }
                    else if let n = t.nextAt { BodyText("المباراة الجاية تبدأ بعد \(mmss(n - now))") }
                    else if now < t.at { Note("الموعد بعد \(mmss(t.at - now)). لما يجهز الكل تبدأ على طول.") }
                    else { Note("اللي ما يجهز خلال \(mmss(t.deadline - now)) ينحسب غايب.") }
                    if t.player && !t.done && t.nextAt == nil {
                        if t.ready.contains(uid) { MButton("✓ جاهز (إلغاء)", label: "أنت جاهز، اضغط لإلغاء الجاهزية") { conn.send("tourReady", ["on": false]) } }
                        else { MButton(waiting ? "جاهز، نبدأ الحين" : "جاهز", .primary) { conn.send("tourReady", ["on": true]) } }
                        if waiting {
                            if t.no.contains(uid) { Note("قلت «لا»: تنتظر الباقين يردون.") }
                            else { MButton("لا، في الموعد") { conn.send("tourReady", ["on": false, "no": true]) } }
                        }
                    }
                    if !t.player { Note("أنت تتفرج. اللاعبين ما يشوفون إلا عدد المتفرجين، وما يسمعون صوت المتفرجين.") }
                    Note("👁 المتفرجين: \(t.watchers). " + (t.voice && t.chat ? "اللاعبين يتكلمون ويكتبون بينهم، والمتفرجين يسمعونهم ويقرون."
                        : t.voice ? "اللاعبين يتكلمون بينهم، والمتفرجين يسمعونهم. ما فيه كتابة."
                        : t.chat ? "اللاعبين يكتبون بينهم، والمتفرجين يقرون. ما فيه صوت للاعبين."
                        : "المنظّم قفل الصوت والكتابة للاعبين."))
                }
            }
            // الفورية: نغمة مع بداية العد
            .task(id: "\(t.instant)-\(t.nextAt ?? 0)") { if t.instant && t.nextAt != nil && !t.done { Sounds.shared.notify() } }
        }
    }

    private func side(_ t: TourInfo, _ s: Int) -> some View {
        let seats = t.sideOf.indices.filter { t.sideOf[$0] == s }
        let name = { (i: Int) in v.seats.indices.contains(i) ? v.seats[i]?.username ?? "" : "" }
        let spoken = (t.sides.indices.contains(s) ? t.sides[s] : "") + "، " + seats.map { i in
            t.instant ? name(i) : "\(name(i)) \(t.ready.contains(t.seats.indices.contains(i) ? t.seats[i] : "") ? "جاهز" : "ما جهز")"
        }.joined(separator: "، ")
        return VStack(spacing: 6) {
            ForEach(seats, id: \.self) { i in
                let u = t.seats.indices.contains(i) ? t.seats[i] : ""
                Avatar(uid: u, name: name(i), size: 44)
                Text(name(i)).font(.system(size: fs(13), weight: .bold)).foregroundColor(Palette.text).lineLimit(1)
                if !t.instant {
                    Text(tr(t.ready.contains(u) ? "✓ جاهز" : "ما جهز")).font(.system(size: fs(12)))
                        .foregroundColor(t.ready.contains(u) ? Color(red: 0.18, green: 0.66, blue: 0.31) : Palette.textDim)
                }
            }
        }
        .padding(8).frame(maxWidth: .infinity)
        .background(Color(red: 0x12 / 255, green: 0x39 / 255, blue: 0x2C / 255)).clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold.opacity(0.3), lineWidth: 1))
        .accessibilityElement(children: .ignore).accessibilityLabel(spokenText(spoken))
    }
}
