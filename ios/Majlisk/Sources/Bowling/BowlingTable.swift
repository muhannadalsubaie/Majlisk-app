import SwiftUI

private let tGold = Color(red: 1.0, green: 0.78, blue: 0.40)
private let tGoldDeep = Color(red: 0.79, green: 0.64, blue: 0.15)
private let tInk = Color(red: 0.055, green: 0.043, blue: 0.035)
private let tCard = Color(red: 0.082, green: 0.067, blue: 0.063).opacity(0.9)
private let tCream = Color(red: 0.957, green: 0.937, blue: 0.886)
private let tDim = Color(red: 0.725, green: 0.682, blue: 0.596)

private struct SeatPick: Identifiable { let seat: Int; var id: Int { seat } }
private let ORDINALS = ["الأول", "الثاني", "الثالث", "الرابع"]
private func ordinal(_ i: Int) -> String { "اللاعب \(i < ORDINALS.count ? ORDINALS[i] : "\(i + 1)")" }

/// طاولة البولينج (الخادم التجريبي): نفس نظام الطاولات (المقاعد، الدعوات، المشاهدين، الروبوت، الرقم السري، الصوت)
/// بشكل البولينج الحالي. أول ما يبدأ المالك المباراة تنفتح لكل من في الطاولة.
struct BowlingTablePanel: View {
    let v: TableView
    let uid: String
    @ObservedObject var conn: TableConnection
    @State private var addFor: SeatPick?
    @State private var changeFor: SeatPick?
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
                // نفس ترتيب مقاعد الألعاب الثانية (بدون فرق): اللاعب الأول للرابع، وأزرار المالك جنب كل لاعب
                section("اللاعبون")
                ForEach(0..<min(4, v.seats.count), id: \.self) { seat in seatRow(seat) }
                Text("المتفرجين: " + (v.spectators.isEmpty ? "لا أحد" : v.spectators.map(\.username).joined(separator: "، ")))
                    .font(.system(size: 14)).foregroundColor(tDim)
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
        .sheet(item: $addFor) { p in addSheet(p.seat) }
        .sheet(item: $changeFor) { p in changeSheet(p.seat) }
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
        let p = v.seat(seat)
        let name = ordinal(seat)
        let ball = p == nil ? nil : BowlingLooks.balls.first { $0.id == (v.bowlingBalls.indices.contains(seat) ? v.bowlingBalls[seat] : "") }
        let tags = p.map { p in [v.seatUid(seat) == v.ownerUid ? "صاحب الطاولة" : nil, v.mySeat == seat ? "أنت" : nil,
                                 p.isBot ? "روبوت" : nil, p.away ? "منقطع" : nil].compactMap { $0 } } ?? []
        let spoken = p.map { "\(name): \($0.username)\(tags.map { "، \($0)" }.joined())\(ball.map { "، كورته \($0.name)" } ?? "")" } ?? "\(name): فارغ"
        HStack(spacing: 8) {
            HStack(spacing: 10) {
                if let b = ball, let img = mediaImage(b.image) { Image(uiImage: img).resizable().scaledToFit().frame(width: 36, height: 36) }
                else if let p { Text(p.isBot ? "🤖" : "🎳").font(.system(size: 26)) }
                else { Color.clear.frame(width: 36, height: 36) }
                VStack(alignment: .leading, spacing: 1) {
                    Text(name).font(.system(size: 13, weight: .bold)).foregroundColor(tGold)
                    Text(p?.username ?? "فارغ").font(.system(size: 17, weight: .bold)).foregroundColor(p == nil || p!.away ? tDim : tCream).lineLimit(1)
                    if !tags.isEmpty { Text(tags.joined(separator: " · ")).font(.system(size: 12)).foregroundColor(tDim).lineLimit(1) }
                }
                Spacer(minLength: 0)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spoken)
            if owner && !live {
                if p == nil {
                    small("دعوة صديق", "دعوة صديق مكان \(name)") { inviteFor = SeatPick(seat: seat) }
                    small("إضافة لاعب", "إضافة لاعب مكان \(name)") { addFor = SeatPick(seat: seat) }
                } else {
                    small("تغيير", "تغيير \(name)") { changeFor = SeatPick(seat: seat) }
                }
            }
        }
        .padding(.horizontal, 12).padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 60, alignment: .leading)
        .background(tCard).clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(tGoldDeep.opacity(0.3), lineWidth: 1))
    }

    private func small(_ text: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text).font(.system(size: 14, weight: .bold)).foregroundColor(tGold).lineLimit(1).fixedSize()
                .padding(.horizontal, 12).padding(.vertical, 8)
                .overlay(Capsule().stroke(tGold, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    /// كل الموجودين اللي ينحطون في مكان: الجالسين في أماكن ثانية والمتفرجين
    private func candidates(_ seat: Int) -> [(uid: String, label: String)] {
        let seated = (0..<min(4, v.seats.count)).filter { $0 != seat && v.seat($0)?.isBot == false }
            .map { (uid: v.seatUid($0), label: "\(v.seat($0)!.username) — \(ordinal($0))") }
        let watchers = v.spectators.map { (uid: $0.uid, label: "\($0.username)\($0.uid == uid ? " (أنت)" : "") — متفرج") }
        return (seated + watchers).filter { !$0.uid.isEmpty }
    }

    private func addSheet(_ seat: Int) -> some View {
        Sheet(title: "إضافة لاعب: \(ordinal(seat))", onBack: { addFor = nil }) {
            let list = candidates(seat)
            ForEach(list, id: \.uid) { c in MButton(c.label) { conn.send("replace", ["seat": seat, "uid": c.uid]); addFor = nil } }
            if list.isEmpty { BodyText("لا يوجد أحد آخر في الطاولة.") }
            MButton("إضافة روبوت (1 🪙)", .primary, label: "إضافة روبوت، عملة واحدة") { conn.send("addBot", ["seat": seat]); addFor = nil }
        }
    }

    private func changeSheet(_ seat: Int) -> some View {
        let p = v.seat(seat)
        return Sheet(title: "\(ordinal(seat)): \(p?.username ?? "فارغ")", onBack: { changeFor = nil }) {
            let list = candidates(seat)
            ForEach(list, id: \.uid) { c in MButton(c.label) { conn.send("replace", ["seat": seat, "uid": c.uid]); changeFor = nil } }
            if p?.isBot != true {
                MButton("روبوت مكانه (1 🪙)", .primary, label: "روبوت مكانه، عملة واحدة") { conn.send("replace", ["seat": seat, "uid": "bot"]); changeFor = nil }
            }
            MButton(p?.isBot == true ? "إزالة الروبوت" : seat == v.mySeat ? "أخلِ مكاني وأصير متفرج" : "إخلاء المكان (يصير متفرج)", .danger) {
                conn.send("vacate", ["seat": seat]); changeFor = nil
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

/// أصدقاؤك (المتصلين أول): دعوة للطاولة يلعب مكان لاعب
private struct BowlingInviteSheet: View {
    let tableId: String
    let seat: Int
    let close: () -> Void
    @State private var friends: [Friend]?
    @State private var busy = ""
    @State private var msg: String?

    var body: some View {
        Sheet(title: "دعوة صديق: \(ordinal(seat))", onBack: close) {
            if friends == nil { BodyText("جاري التحميل…") }
            else if friends!.isEmpty { BodyText("ما عندك أصدقاء في الخادم التجريبي. أضفهم من شاشة الأصدقاء.") }
            if let msg { Text(msg).foregroundColor(Color(red: 1, green: 0.54, blue: 0.5)) }
            ForEach(friends ?? []) { f in
                ItemRow {
                    Text("\(f.username)، \(f.online ? "متصل" : "غير متصل")").foregroundColor(Palette.text)
                    Spacer()
                    SmallButton("دعوة", enabled: busy != f.uid, label: "دعوة \(f.username) يلعب مكان \(ordinal(seat))") { invite(f) }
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
                try await Social.inviteFriend(tableId: tableId, uid: f.uid, seat: seat)
                Announcer.announce("انرسلت الدعوة لـ \(f.username)")
                close()
            } catch { msg = Social.error(error) }
            busy = ""
        }
    }
}
