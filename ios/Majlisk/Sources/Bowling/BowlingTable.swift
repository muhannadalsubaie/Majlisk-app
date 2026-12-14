import SwiftUI

private let tGold = Color(red: 1.0, green: 0.78, blue: 0.40)
private let tGoldDeep = Color(red: 0.79, green: 0.64, blue: 0.15)
private let tInk = Color(red: 0.055, green: 0.043, blue: 0.035)
private let tCard = Color(red: 0.082, green: 0.067, blue: 0.063).opacity(0.9)
private let tCream = Color(red: 0.957, green: 0.937, blue: 0.886)
private let tDim = Color(red: 0.725, green: 0.682, blue: 0.596)

private struct SeatPick: Identifiable { let seat: Int; var id: Int { seat } }

/// طاولة البولينج (الخادم التجريبي): نفس نظام الطاولات (المقاعد، الدعوات، المشاهدين، الروبوت، الرقم السري، الصوت)
/// بشكل البولينج الحالي. أول ما يبدأ المالك المباراة تنفتح لكل من في الطاولة.
struct BowlingTablePanel: View {
    let v: TableView
    let uid: String
    @ObservedObject var conn: TableConnection
    @State private var seatMenu: SeatPick?
    @State private var inviteFor: SeatPick?

    private var owner: Bool { v.ownerUid == uid }
    private var live: Bool { if let b = v.bowling { return !b.over && !b.room.isEmpty }; return false }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    Text("بولينج 🎳").font(.system(size: 26, weight: .heavy)).foregroundColor(tGold).accessibilityAddTraits(.isHeader)
                    Text("تجريبي").font(.system(size: 11, weight: .bold)).foregroundColor(tInk)
                        .padding(.horizontal, 6).padding(.vertical, 2).background(tGold).clipShape(RoundedRectangle(cornerRadius: 6))
                }
                if live, let b = v.bowling {
                    Text("المباراة شغالة").font(.system(size: 16, weight: .bold)).foregroundColor(tCream)
                    pill(v.mySeat != nil ? "ارجع للمباراة" : "تفرّج على المباراة") { BowlingMatchNav.shared.open(table: v.id, room: b.room) }
                }
                if let b = v.bowling, !b.totals.isEmpty {
                    section(b.over ? "نتيجة المباراة \(b.no)" : "النتيجة الحين")
                    let order = b.names.indices.sorted { (b.totals.indices.contains($0) ? b.totals[$0] : 0) > (b.totals.indices.contains($1) ? b.totals[$1] : 0) }
                    ForEach(Array(order.enumerated()), id: \.offset) { i, k in
                        HStack {
                            Text("\(i + 1). \(b.names[k])").font(.system(size: 16)).foregroundColor(tCream)
                            Spacer()
                            Text("\(b.totals.indices.contains(k) ? b.totals[k] : 0)").font(.system(size: 16, weight: .bold)).foregroundColor(tGold)
                        }.accessibilityElement(children: .combine)
                    }
                }
                section("المقاعد")
                ForEach(0..<min(4, v.seats.count), id: \.self) { seat in seatRow(seat) }
                Text("المتفرجين: " + (v.spectators.isEmpty ? "لا أحد" : v.spectators.map(\.username).joined(separator: "، ")))
                    .font(.system(size: 14)).foregroundColor(tDim)
                if owner { pill("ادعُ صديق يتفرج") { inviteFor = SeatPick(seat: -1) } }
                if !live { startArea }
            }
            .padding(16)
        }
        .background(LinearGradient(colors: [Color(red: 0.106, green: 0.078, blue: 0.047), tInk], startPoint: .top, endPoint: .bottom))
        .clipShape(RoundedRectangle(cornerRadius: 20))
        .frame(maxHeight: .infinity)
        .onAppear { conn.send("bowlingBall", ["ball": BowlingLooks.ball]) }
        // بدأت المباراة: تنفتح على طول (مرة وحدة لكل مباراة)
        .onAppear { openIfLive() }
        .onChange(of: v.bowling?.room ?? "") { _ in openIfLive() }
        .onChange(of: live) { _ in openIfLive() }
        .sheet(item: $seatMenu) { p in seatSheet(p.seat) }
        .sheet(item: $inviteFor) { p in BowlingInviteSheet(tableId: v.id, seat: p.seat) { inviteFor = nil } }
    }

    private func openIfLive() {
        guard live, let b = v.bowling, !bowlingOpened.contains(b.room) else { return }
        BowlingMatchNav.shared.open(table: v.id, room: b.room)
    }

    @ViewBuilder private var startArea: some View {
        let seated = v.seats.prefix(4).filter { $0 != nil }.count
        if owner && seated >= 2 {
            Text("القاعة: \(BowlingLooks.halls.first { $0.id == BowlingLooks.hall }?.name ?? "") (من «المظهر»)").font(.system(size: 13)).foregroundColor(tDim)
            pill("ابدأ المباراة") { conn.send("start", ["theme": BowlingLooks.hall]) }
        } else if owner {
            Text("لازم لاعبين على الأقل (صديق أو روبوت) عشان تبدأ.").font(.system(size: 14)).foregroundColor(tDim)
        } else {
            Text("انتظر صاحب الطاولة يبدأ المباراة.").font(.system(size: 14)).foregroundColor(tDim)
        }
    }

    @ViewBuilder private func seatRow(_ seat: Int) -> some View {
        let canEdit = owner && !live
        if let p = v.seat(seat) {
            let ball = BowlingLooks.balls.first { $0.id == (v.bowlingBalls.indices.contains(seat) ? v.bowlingBalls[seat] : "") }
            let tags = [v.seatUid(seat) == v.ownerUid ? "صاحب الطاولة" : nil, v.mySeat == seat ? "أنت" : nil,
                        p.isBot ? "روبوت" : nil, p.away ? "منقطع" : nil].compactMap { $0 }
            row("المقعد \(seat + 1): \(p.username)\(tags.map { "، \($0)" }.joined())\(ball.map { "، كورته \($0.name)" } ?? "")",
                action: canEdit ? { seatMenu = SeatPick(seat: seat) } : nil) {
                if let b = ball, let img = mediaImage(b.image) { Image(uiImage: img).resizable().scaledToFit().frame(width: 36, height: 36) }
                else { Text(p.isBot ? "🤖" : "🎳").font(.system(size: 26)) }
                Text(p.username).font(.system(size: 17, weight: .bold)).foregroundColor(p.away ? tDim : tCream)
                Spacer()
                if !tags.isEmpty { Text(tags.joined(separator: " · ")).font(.system(size: 13)).foregroundColor(tGold) }
            }
        } else {
            row(canEdit ? "المقعد \(seat + 1) فاضي، لدعوة صديق أو إضافة روبوت" : "المقعد \(seat + 1) فاضي",
                action: canEdit ? { seatMenu = SeatPick(seat: seat) } : nil) {
                Text("＋").font(.system(size: 24)).foregroundColor(tGold)
                Text(canEdit ? "مقعد فاضي — ادعُ صديق أو روبوت" : "مقعد فاضي").font(.system(size: 16)).foregroundColor(tDim)
                Spacer()
            }
        }
    }

    private func row<C: View>(_ spoken: String, action: (() -> Void)?, @ViewBuilder content: () -> C) -> some View {
        let r = HStack(spacing: 10) { content() }
            .padding(12).frame(maxWidth: .infinity, minHeight: 60, alignment: .leading)
            .background(tCard).clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(tGoldDeep.opacity(0.3), lineWidth: 1))
            .contentShape(Rectangle())
            .onTapGesture { action?() }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spoken)
        return r.accessibilityAddTraits(action != nil ? .isButton : [])
    }

    private func seatSheet(_ seat: Int) -> some View {
        Sheet(title: "المقعد \(seat + 1)", onBack: { seatMenu = nil }) {
            if v.seat(seat) == nil {
                MButton("ادعُ صديق", .primary) { seatMenu = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { inviteFor = SeatPick(seat: seat) } }
                MButton("أضف روبوت") { seatMenu = nil; conn.send("addBot", ["seat": seat]) }
            } else if v.seatUid(seat) != uid {
                MButton(v.seat(seat)!.isBot ? "شيل الروبوت" : "خلّه يتفرج") { seatMenu = nil; conn.send("vacate", ["seat": seat]) }
            } else {
                BodyText("هذا مقعدك.")
            }
        }
    }

    private func section(_ t: String) -> some View {
        Text(t).font(.system(size: 16, weight: .bold)).foregroundColor(tCream).accessibilityAddTraits(.isHeader)
    }

    private func pill(_ text: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text).font(.system(size: 17, weight: .heavy)).foregroundColor(tInk)
                .frame(maxWidth: .infinity).padding(.vertical, 12)
                .background(LinearGradient(colors: [Color(red: 1, green: 0.886, blue: 0.627), tGold, tGoldDeep], startPoint: .top, endPoint: .bottom))
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
    }
}

/// أصدقاؤك (المتصلين أول): دعوة للطاولة في مقعد (يلعب) أو تتفرج (seat = -1)
private struct BowlingInviteSheet: View {
    let tableId: String
    let seat: Int
    let close: () -> Void
    @State private var friends: [Friend]?
    @State private var busy = ""
    @State private var msg: String?

    var body: some View {
        Sheet(title: seat < 0 ? "ادعُ صديق يتفرج" : "ادعُ صديق للمقعد \(seat + 1)", onBack: close) {
            if friends == nil { BodyText("جاري التحميل…") }
            else if friends!.isEmpty { BodyText("ما عندك أصدقاء في الخادم التجريبي. أضفهم من شاشة الأصدقاء.") }
            if let msg { Text(msg).foregroundColor(Color(red: 1, green: 0.54, blue: 0.5)) }
            ForEach(friends ?? []) { f in
                ItemRow {
                    Text("\(f.username)، \(f.online ? "متصل" : "غير متصل")").foregroundColor(Palette.text)
                    Spacer()
                    SmallButton("دعوة", enabled: busy != f.uid, label: "دعوة \(f.username)" + (seat < 0 ? " يتفرج" : " يلعب في المقعد \(seat + 1)")) { invite(f) }
                }
            }
        }
        .task {
            while !Task.isCancelled {
                if let r = try? await Social.listFriends() { friends = r.friends.sorted { $0.online && !$1.online } } else if friends == nil { friends = [] }
                try? await Task.sleep(nanoseconds: 10_000_000_000)
            }
        }
    }

    private func invite(_ f: Friend) {
        busy = f.uid; msg = nil
        Task { @MainActor in
            do {
                try await Social.inviteFriend(tableId: tableId, uid: f.uid, seat: seat < 0 ? nil : seat)
                Announcer.announce("انرسلت الدعوة لـ \(f.username)")
                close()
            } catch { msg = Social.error(error) }
            busy = ""
        }
    }
}
