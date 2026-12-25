import SwiftUI

/// اللعب السريع: اللوحة قبل البداية (العداد، والمقاعد، وابدأ الآن مع البوتات) وبعد النهاية (العب مرة ثانية)
struct QuickWait: View {
    let v: TableView
    let q: QuickInfo
    let uid: String
    @ObservedObject var conn: TableConnection
    let exit: () -> Void

    var body: some View {
        VStack(spacing: shortScreen ? 9 : 14) {
            TimelineView(.periodic(from: .now, by: 0.5)) { ctx in ring(max(0, q.endsAt.map { $0.timeIntervalSince(ctx.date) } ?? 0)) }
                .frame(height: shortScreen ? 100 : 140)
            VStack(spacing: 4) {
                Text(trSpoken(quickCount(q))).font(.system(size: fsT(20), weight: .heavy)).foregroundColor(Palette.text)
                Text(trSpoken("إذا خلص الوقت تكمّل الروبوتات")).font(.system(size: fsT(14))).foregroundColor(Palette.textDim)
            }
            .multilineTextAlignment(.center).frame(maxWidth: .infinity)
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                ForEach(0..<q.size, id: \.self) { seat($0) }
            }
            if v.mySeat != nil {
                MButton(q.mine ? "✓ وافقت، ننتظر الباقين" : "🤖 ابدأ الآن مع البوتات", .primary, enabled: !q.mine, label: q.mine ? "وافقت، ننتظر الباقين" : "ابدأ الآن مع البوتات") { conn.send("quickYes") }
            }
            // مكانه محجوز دايم فما يتحرك زر الخروج
            Text(q.humans > 1 ? trSpoken("وافق \(q.yes.count) من \(q.humans)") : AttributedString(" ")).font(.system(size: fsT(14))).foregroundColor(Palette.textDim)
                .frame(maxWidth: .infinity).accessibilityHidden(q.humans < 2)
            MButton("خروج", .danger, action: exit)
        }
        // قارئ الشاشة: ينطق الباقي عند 30 و10 بس
        .task(id: q.endsAt) {
            guard let end = q.endsAt else { return }
            for s in [30.0, 10.0] {
                let wait = end.timeIntervalSinceNow - s
                if wait <= 0 { continue }
                try? await Task.sleep(nanoseconds: UInt64(wait * 1_000_000_000))
                if Task.isCancelled { return }
                if Announcer.readerOn { Announcer.announce("باقي \(Int(s)) ثانية") }
            }
        }
    }

    private func ring(_ left: Double) -> some View {
        let n = Int(left.rounded(.up))
        return ZStack {
            Circle().stroke(Palette.text.opacity(0.15), lineWidth: 11)
            Circle().trim(from: 0, to: min(1, left / 60)).stroke(Palette.gold, style: StrokeStyle(lineWidth: 11, lineCap: .round)).rotationEffect(.degrees(-90))
            VStack(spacing: 0) {
                Text("\(n)").font(.system(size: shortScreen ? 32 : 46, weight: .heavy)).monospacedDigit().foregroundColor(Palette.goldSoft)
                Text(trSpoken("ثانية")).font(.system(size: 14)).foregroundColor(Palette.textDim)
            }
        }
        .frame(width: shortScreen ? 90 : 128, height: shortScreen ? 90 : 128).padding(5).frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore).accessibilityLabel(spokenText("باقي \(n) ثانية"))
    }

    @ViewBuilder private func seat(_ i: Int) -> some View {
        let shape = RoundedRectangle(cornerRadius: 16)
        if let s = v.seat(i) {
            let name = i == v.mySeat ? "\(s.username) (أنت)" : s.username
            VStack(spacing: 5) {
                Avatar(uid: v.seatUid(i), name: s.username, size: shortScreen ? 28 : 42)
                Text(trSpoken(name)).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Palette.text).lineLimit(1).minimumScaleFactor(0.6)
            }
            .padding(shortScreen ? 5 : 8).frame(maxWidth: .infinity, minHeight: shortScreen ? 66 : 88)
            .background(shape.fill(Palette.green800)).overlay(shape.stroke(Palette.gold.opacity(0.45), lineWidth: 1))
            .accessibilityElement(children: .ignore).accessibilityLabel(spokenText(name))
        } else {
            VStack(spacing: 5) {
                Text("+").font(.system(size: 28)).frame(height: shortScreen ? 28 : 42)
                Text(trSpoken("ننتظر لاعب…")).font(.system(size: fsT(14), weight: .bold)).lineLimit(1).minimumScaleFactor(0.6)
            }
            .foregroundColor(Palette.textDim.opacity(0.8)).padding(shortScreen ? 5 : 8).frame(maxWidth: .infinity, minHeight: shortScreen ? 66 : 88)
            .overlay(shape.stroke(Palette.gold.opacity(0.4), style: StrokeStyle(lineWidth: 1, dash: [5, 4])))
            .accessibilityHidden(true)
        }
    }
}

/// «دخل 3، باقي لاعب واحد»
private func quickCount(_ q: QuickInfo) -> String {
    q.missing == 0 ? "اكتمل العدد" : q.missing == 1 ? "دخل \(q.humans)، باقي لاعب واحد" : q.missing == 2 ? "دخل \(q.humans)، باقي لاعبين" : "دخل \(q.humans)، باقي \(q.missing) لاعبين"
}

/// خلصت اللعبة: «العب مرة ثانية» أو «خروج» (لوحة عائمة تحت، ما تحرك الشاشة)
struct QuickOver: View {
    let q: QuickInfo
    @ObservedObject var conn: TableConnection
    let exit: () -> Void
    var body: some View {
        VStack(spacing: 8) {
            // سطر بمكان ثابت: كم واحد وافق، والباقي على البداية
            TimelineView(.periodic(from: .now, by: 0.5)) { ctx in
                let left = q.endsAt.map { Int(max(0, $0.timeIntervalSince(ctx.date)).rounded(.up)) }
                Text(left == nil ? trSpoken("خلصت اللعبة") : trSpoken("وافق \(q.yes.count) من \(q.humans)، تبدأ بعد \(left!) ثانية"))
                    .font(.system(size: fsT(15), weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.6)
            }
            HStack(spacing: 10) {
                MButton(q.mine ? "✓ وافقت" : priced("العب مرة ثانية", 1), .primary, enabled: !q.mine, label: q.mine ? "وافقت، ننتظر الباقين" : pricedSpoken("العب مرة ثانية")) { conn.send("quickYes") }
                MButton("خروج", .danger, action: exit).frame(maxWidth: 110)
            }
        }
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 18).fill(Color(red: 0.043, green: 0.102, blue: 0.078).opacity(0.96)))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold, lineWidth: 1.5))
        .padding(.horizontal, 14)
        .accessibilityElement(children: .contain)
    }
}
