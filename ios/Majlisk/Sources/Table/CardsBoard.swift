import SwiftUI

// ألعاب الورق الجديدة (طرنيب، تريكس، كنكان، شايب): الخادم يرسل لكل لاعب «وش يشوف» بس —
// أوراقه وأزرار حركاته المسموحة ونصوص قارئ الشاشة — والتطبيق يرسم ويرسل الحركة كما هي.

struct CardsCard: Hashable {
    let id: Int, r: String, s: String
    /// لونو: لون الورقة وقيمتها (R/Y/G/B/W و0-9، skip، rev، d2، wild، w4)
    var lonoC: String? = nil, lonoV: String? = nil
    init(_ o: JSON?) {
        id = o?.int("id") ?? 0; r = o?.str("r") ?? ""; s = o?.str("s") ?? ""
        if let l = o?.obj("lono") { lonoC = l.str("c"); lonoV = l.str("v") }
    }
    var red: Bool { s == "H" || s == "D" }
    var joker: Bool { r == "JK" }
    var symbol: String { ["S": "♠", "H": "♥", "D": "♦", "C": "♣"][s] ?? "" }
    var short: String { joker ? "★" : r }
}

struct CardsView {
    struct Seat { let seat: Int, name: String, count: Int, note: String, turn: Bool }
    struct Pile { let id: String, title: String, text: String, cards: [CardsCard], group: String }
    struct HandCard { let face: CardsCard, label: String, legal: Bool; var tip = "" }
    struct Button { let id: String, label: String, primary: Bool, needsSelection: Bool }

    let game: String
    let over: Bool
    var myTurn: Bool
    var prompt: String
    var status: String
    var scores: [(String, Int)]
    var seats: [Seat]
    let center: [(Int, CardsCard)]
    /// الأكلة اكتملت: تنعرض لحظة وتنشال
    let centerDone: Bool
    let piles: [Pile]
    let hand: [HandCard]
    let select: Bool
    var buttons: [Button]
    var readUp: String
    let readDown: String, readLeft: String, readRight: String
    /// أصوات آخر حركة من الخادم: رقمها يتغير مع كل حركة فيها صوت، وfxWin مقاعد الفائزين لما تخلص المباراة
    let fxN: Int?
    let fxKeys: [String]
    let fxWin: [Int]?
    let fxBy: Int?
    /// لوحة اللعبة على الطاولة (عقد التريكس، سحب وأرض الكنكان)
    let board: CardsBoardInfo?
    /// كشف جنب الأسماء (التريكس فرق: مين معه رقم ٢): يتعرض طول ما هو موجود
    let revealKey: String
    let reveal: [Int: [CardsCard]]
    /// نص الكشف لكل لاعب (لقارئ الشاشة)
    let revealText: [Int: String]
    /// الشطرنج: اللوحة وحركاتك المسموحة
    var chess: ChessView?
    /// البلياردو: الطاولة وآخر ضربة
    let pool: PoolView?

    init(_ c: JSON) {
        let u = c.obj("ui") ?? [:]
        let reads = u.obj("reads") ?? [:]
        game = c.str("game")
        over = c.bool("over")
        myTurn = u.bool("myTurn")
        prompt = u.str("prompt")
        status = u.str("status")
        let all = u.objs("scores").map { ($0.str("name"), $0.int("value")) }
        // ثلاث فرق: الخادم يرسل رقم لكل مقعد وعدد الفرق، نجمعها رقم واحد لكل فريق
        let k = u.int("teams")
        if k > 1, all.count > k, all.count % k == 0 {
            scores = (0..<k).map { t in
                let mates: [String] = all.enumerated().filter { $0.offset % k == t }.map { $0.element.0 }
                return (mates.joined(separator: " و"), all[t].1)
            }
        } else { scores = all }
        seats = u.objs("seats").map { Seat(seat: $0.int("seat"), name: $0.str("name"), count: $0.int("count"), note: $0.str("note"), turn: $0.bool("turn")) }
        center = u.objs("center").map { ($0.int("seat"), CardsCard($0.obj("card"))) }
        centerDone = u.bool("centerDone")
        piles = u.objs("piles").map { p in Pile(id: p.str("id"), title: p.str("title"), text: p.str("text"), cards: p.objs("cards").map { CardsCard($0) }, group: p.str("group")) }
        board = u.obj("board").map { CardsBoardInfo($0) }
        revealKey = u.obj("reveal")?.str("key") ?? ""
        reveal = Dictionary((u.obj("reveal")?.objs("items") ?? []).map { ($0.int("seat"), $0.objs("cards").map { CardsCard($0) }) }, uniquingKeysWith: { a, _ in a })
        revealText = Dictionary((u.obj("reveal")?.objs("items") ?? []).map { ($0.int("seat"), $0.str("text")) }, uniquingKeysWith: { a, _ in a })
        chess = u.obj("chess").map { ChessView($0) }
        pool = u.obj("pool").map { PoolView($0) }
        hand = u.objs("hand").map { HandCard(face: CardsCard($0), label: $0.str("label"), legal: $0.bool("legal"), tip: $0.str("tip")) }
        select = u.bool("select")
        buttons = u.objs("buttons").map { Button(id: $0.str("id"), label: $0.str("label"), primary: $0.bool("primary"), needsSelection: $0.bool("needsSelection")) }
        readUp = reads.str("up"); readDown = reads.str("down"); readLeft = reads.str("left"); readRight = reads.str("right")
        let fx = c.obj("fx")
        fxN = fx?.intOrNil("n")
        fxKeys = fx?.strs("keys") ?? []
        fxWin = fx?["win"] == nil ? nil : fx?.ints("win")
        fxBy = fx?.intOrNil("by")
    }
}

/// ورقة مرسومة: رقمها ونوعها (الأحمر للهاص والديمن)، والجوكر نجمة
struct CardsFace: View {
    let c: CardsCard
    let w: CGFloat, h: CGFloat
    var dim = false
    /// المحددة (الكونكان والشايب): خلفية ذهبية فاتحة وعلامة ✓، تبان واضحة بدون قارئ الشاشة
    var selected = false
    var body: some View {
        if let lc = c.lonoC, let lv = c.lonoV {
            LonoCardView(color: lonoColorOf(lc), value: lonoValueOf(lv), highlighted: selected, disabled: dim, width: w).accessibilityHidden(true)
        } else { plain }
    }
    private var plain: some View {
        // نفس أوراق البلوت (والمشترك يختار شكلها ولون حافتها من المظهر)، والجوكر ورقة بنفس الطقم
        CardFace(card: Card(suit: c.joker ? "" : c.s, rank: c.r))
            .frame(width: w, height: h)
            // الخلفية العادية تتمدد لآخر الشاشة لو لمست الورقة شريط الميكروفون (مقصوصة عن العين، بس مربع قارئ الشاشة يطول ويغطي الميكروفون)
            .background(Color.white, ignoresSafeAreaEdges: [])
            .clipShape(RoundedRectangle(cornerRadius: 6))
            .overlay(RoundedRectangle(cornerRadius: 6).stroke(Look.edge, lineWidth: Look.edgeOn ? 2 : 0.5))
            // غير المسموحة: تغميق خفيف
            .overlay { if dim { RoundedRectangle(cornerRadius: 6).fill(Color.black.opacity(0.4)) } }
            // المحددة (الكونكان والشايب): إطار وخلفية ذهبية وعلامة ✓، تبان واضحة بدون قارئ الشاشة
            .overlay {
                if selected {
                    RoundedRectangle(cornerRadius: 6).fill(Color(red: 0.96, green: 0.83, blue: 0.35).opacity(0.33))
                    RoundedRectangle(cornerRadius: 6).stroke(Color(red: 0.83, green: 0.69, blue: 0.22), lineWidth: 2)
                }
            }
            .overlay(alignment: .topTrailing) {
                if selected {
                    Text(verbatim: "✓").font(.system(size: w * 0.3, weight: .bold)).foregroundColor(Color(red: 0.11, green: 0.37, blue: 0.13))
                        .padding(.horizontal, 2).background(RoundedRectangle(cornerRadius: 4).fill(Color(red: 0.96, green: 0.89, blue: 0.63)))
                }
            }
            .accessibilityHidden(true)
    }
}

/// كشف مؤقت جنب الأسماء (التريكس فرق: مين معه رقم ٢): يتعبى ٥ ثواني ويتفضى
final class SeatReveal: ObservableObject {
    static let shared = SeatReveal()
    @Published var shown: [Int: [CardsCard]] = [:]
    @Published var text: [Int: String] = [:]
    private var key = ""
    /// يبقى ظاهر طول ما المفتاح نفسه (التريكس فرق: طول التركس)
    func show(_ key: String, _ items: [Int: [CardsCard]], _ text: [Int: String]) {
        guard key != self.key else { return }
        self.key = key
        shown = key.isEmpty ? [:] : items
        self.text = key.isEmpty ? [:] : text
    }
}

/// لاعب حول الطاولة: صورته (ومؤقت الدور حولها)، واسمه، وكم ورقة معه، وملاحظته
/// الكنكان: مربعات اللاعبين فوق الطاولة. فردي: كل لاعب بمربعه (اسمه، أوراقه، نازل، نقاطه) جنب بعض، وتصغر كل ما زادوا.
/// فرق: كل شريكين بمربعيهم داخل مربع كبير للفريق، وتحتهم نقاط الفريق. اللي عليه الدور: إطار ذهبي و⏱
private struct KonkanPlayers: View {
    let v: TableView
    let c: CardsView
    private var teams: Bool { v.optTeams && c.seats.count == 4 && c.scores.count == 2 }
    private var big: Bool { c.seats.count <= 4 }
    private var boxFill: Color { Color(red: 0.09, green: 0.24, blue: 0.17) }

    @ViewBuilder private func box(_ s: CardsView.Seat, score: Int?) -> some View {
        let me = s.seat == v.mySeat
        let target = v.seatUid(s.seat)
        let human = !me && !target.isEmpty && !target.hasPrefix("bot-") && v.seat(s.seat)?.isBot != true
        let name = me ? "أنت" : s.name
        let nameSize: CGFloat = big ? 14 : c.seats.count <= 5 ? 13 : 11
        VStack(spacing: 2) {
            HStack(spacing: 3) {
                Text(trSpoken(s.turn ? "⏱ \(name)" : name)).font(.system(size: fsT(nameSize), weight: .bold))
                    .foregroundColor(s.turn ? Palette.gold : Palette.text).lineLimit(1).minimumScaleFactor(0.7)
                // المستوى جنب الاسم (مربع صغير، ما يحرك شي)
                if !me, !lvlSay(v, s.seat).isEmpty, let lv = v.levels[s.seat] {
                    Text(trSpoken(LEVEL_NAMES[safe: lv] ?? "")).font(.system(size: 9, weight: .bold)).foregroundColor(ProLooks.hex(0xF5D77A)).lineLimit(1).fixedSize()
                        .padding(.horizontal, 3).background(RoundedRectangle(cornerRadius: 6).fill(ProLooks.hex(0x140A0A).opacity(0.9)))
                        .overlay(RoundedRectangle(cornerRadius: 6).stroke(ProLooks.hex(0xD4AF37).opacity(0.55), lineWidth: 1))
                }
            }
            Text(verbatim: "🂠 \(s.count)" + (s.note.isEmpty ? "" : " · " + tr(s.note))).font(.system(size: fsT(big ? 12 : 10)))
                .foregroundColor(Palette.textDim).lineLimit(1).minimumScaleFactor(0.7)
            if let score { Text(verbatim: "\(score)").font(.system(size: fsT(big ? 18 : 15), weight: .bold)).foregroundColor(Palette.gold) }
        }
        .frame(maxWidth: .infinity).padding(.vertical, 5).padding(.horizontal, 4)
        .background(RoundedRectangle(cornerRadius: 12).fill(boxFill))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(s.turn ? Palette.gold : .clear, lineWidth: 2))
        .contentShape(Rectangle())
        .onTapGesture { if human { PlayerMenu.shared.open = target } }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(name)\(lvlSay(v, s.seat))، \(s.count) \(s.count == 1 ? "ورقة" : "أوراق")\(s.note.isEmpty ? "" : "، \(s.note)")\(score.map { "، النقاط \($0)" } ?? "")\(s.turn ? "، عليه الدور" : "")"))
        .accessibilityAction(named: Text(trSpoken("إبلاغ عن اللاعب"))) { if human { PlayerMenu.shared.open = target } }
    }

    var body: some View {
        HStack(spacing: teams ? 8 : 5) {
            if teams {
                ForEach(0..<2, id: \.self) { t in
                    let pair = c.seats.enumerated().filter { $0.offset % 2 == t }.map { $0.element }
                    let turn = pair.contains { $0.turn }
                    VStack(spacing: 4) {
                        HStack(spacing: 5) { ForEach(pair, id: \.seat) { box($0, score: nil) } }
                        Text(verbatim: "\(c.scores[t].1)").font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.gold)
                            .accessibilityLabel(spokenText("\(c.scores[t].0) \(c.scores[t].1)"))
                    }
                    .padding(6)
                    .frame(maxWidth: .infinity)
                    .background(RoundedRectangle(cornerRadius: 16).fill(Color(red: 0.07, green: 0.19, blue: 0.12)))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(turn ? Palette.gold : Color(red: 0.17, green: 0.35, blue: 0.25), lineWidth: turn ? 2 : 1))
                }
            } else {
                ForEach(Array(c.seats.enumerated()), id: \.element.seat) { i, s in box(s, score: i < c.scores.count ? c.scores[i].1 : nil) }
            }
        }
    }
}

private struct CardsSeatTag: View {
    let v: TableView
    let s: CardsView.Seat
    /// صف التركس (الأربعة جنب بعض فوق الطاولة): أصغر شوي
    var small = false
    @ObservedObject var reveal = SeatReveal.shared
    var body: some View {
        let me = s.seat == v.mySeat
        let target = v.seatUid(s.seat)
        let human = !me && !target.isEmpty && !target.hasPrefix("bot-") && v.seat(s.seat)?.isBot != true
        VStack(spacing: 1) {
            TurnAvatar(v: v, seat: s.seat, turn: s.turn, uid: v.seatUid(s.seat), name: s.name, size: small ? 34 : 44)
            Text(trSpoken(me ? "أنت" : s.name)).font(.system(size: fsT(small ? 11 : 12), weight: .bold)).foregroundColor(Palette.text).lineLimit(1)
            Text(verbatim: "🂠 \(s.count)").font(.system(size: fsT(small ? 10 : 11))).foregroundColor(Palette.textDim)
            if !small || !s.note.isEmpty {
                Text(trSpoken(s.note.isEmpty ? " " : s.note)).font(.system(size: fsT(small ? 10 : 11))).foregroundColor(Palette.goldSoft).lineLimit(1)
            }
            // التريكس فرق: أوراق رقم ٢ اللي معه مكشوفة جنب بعض طول التركس (قارئ الشاشة يقراها مع اسمه)
            if let cards = reveal.shown[s.seat], !cards.isEmpty {
                // على قد عرض اسم اللاعب: ورقتين بحجم واضح، وأكثر تصغر شوي
                // (صف التركس الصغير: أصغر عشان ما ياخذ من مكان صفوف الطاولة)
                let w: CGFloat = cards.count <= 2 ? (small ? 22 : 32) : cards.count == 3 ? (small ? 18 : 23) : (small ? 14 : 17)
                HStack(spacing: 2) { ForEach(cards, id: \.id) { CardsFace(c: $0, w: w, h: w * 1.45) } }
                    .accessibilityHidden(true)
            }
        }
        .frame(width: small ? 68 : 76)
        // الضغط على اسم اللاعب: خياراته (صداقة، إبلاغ…)
        .contentShape(Rectangle())
        .onTapGesture { if human { PlayerMenu.shared.open = target } }
        .accessibilityAction(named: Text(trSpoken("إبلاغ عن اللاعب"))) { if human { PlayerMenu.shared.open = target } }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(me ? "أنت" : s.name)\(lvlSay(v, s.seat))، \(s.count) \(s.count == 1 ? "ورقة" : "أوراق")\(s.note.isEmpty ? "" : "، \(s.note)")\(reveal.text[s.seat].map { $0.isEmpty ? "" : "، معه \($0)" } ?? "")\(s.turn ? "، عليه الدور" : "")"))
    }
}

private struct CardsSlot: Identifiable { let id: Int; let h: CardsView.HandCard }

/// لوحة ألعاب الورق الجديدة: نفس الشكل للأربع، والخادم يحدد المحتوى.
/// كل جزء له مكان محجوز (الحالة، النقاط، اللاعبين، الأرض، الأزرار، الأوراق) فالشاشة ما تتحرك.
struct CardsBoard: View {
    let v: TableView
    let c: CardsView
    @ObservedObject var conn: TableConnection
    let isOwner: Bool
    /// الكنكان: الأوراق المحددة
    @State private var selected: Set<Int> = []
    @AccessibilityFocusState private var slotFocus: Int?
    @State private var playedPos: Int?
    @Environment(\.layoutDirection) private var layoutDir
    /// مكان اليد ثابت طول اللعبة: أكثر عدد سطور وصلت له، وحجم الورقة (يصغر بس لو احتاج، وما يرجع يكبر)
    @State private var keptRows = 1
    @State private var slotW: CGFloat = HAND_SLOTS[0]
    @State private var handWidth: CGFloat = 0
    /// سحبت ورقة (الكونكان والشايب): قارئ الشاشة يقول وش الورقة اللي جتك (الخادم يقول للكل «سحب ورقة» بس)
    @State private var drawAt: Date?
    @State private var drawFromPile = false
    @State private var prevIds: Set<Int> = []
    /// الأكلة المكتملة: تبقى لحظة (تشوف آخر ورقة) وتنشال مع صوت الأخذ، بدل ما تنتظر أول ورقة في الأكلة الجاية
    @State private var doneHidden = false
    private var doneKey: String { c.centerDone ? c.center.map { "\($0.0):\($0.1.id)" }.joined(separator: ",") : "" }

    private func send(_ a: JSON) {
        if UIAccessibility.isVoiceOverRunning { Announcer.interruptNextEvents() }
        conn.send(["type": "cards", "action": a])
    }
    /// مجموعة أوراق من نفس النوع (أو نفس الرقم في الشايب)
    private struct HandGroup: Identifiable { let id: Int; var slots: [CardsSlot] }
    private var handGroups: [HandGroup] {
        var out: [HandGroup] = []
        let key = { (h: CardsView.HandCard) in c.game == "shayeb" ? h.face.r : (h.face.lonoC ?? h.face.s) }
        for (i, h) in c.hand.enumerated() {
            if let last = out.last?.slots.last, key(last.h) == key(h) { out[out.count - 1].slots.append(CardsSlot(id: i, h: h)) }
            else { out.append(HandGroup(id: i, slots: [CardsSlot(id: i, h: h)])) }
        }
        return out
    }
    /// سطور اليد بعرض الشاشة وحجم الورقة الحالي (بدون تراكب، والمجموعة ما تنقسم إلا لو أطول من سطر)
    private func packRows(avail: CGFloat) -> [[HandGroup]] {
        let groups = handGroups
        return packHand(groups, sizes: groups.map { $0.slots.count }, avail: avail, slot: slotW) { g, r in
            HandGroup(id: g.slots[r.lowerBound].id, slots: Array(g.slots[r]))
        }
    }
    /// يحدّث حجم الورقة وعدد السطور المحجوزة (يكبر المكان بس، وما يصغر لين تنتهي اللعبة)
    private func planHand() {
        guard handWidth > 0 else { return }
        let sizes = handGroups.map { $0.slots.count }
        // الكونكان: ورقة زيادة لما تسحب، فنحجز مكانها من البداية
        let planned = c.hand.count + (c.game == "konkan" ? 1 : 0)
        // أكبر حجم يخلي اليد في سطرين (عشان ما تنزل تحت الشاشة وتنقص)، ولو ما صار ففي ٣ أسطر
        let smaller = HAND_SLOTS.filter { $0 <= slotW }
        // الكنكان: صفين بس دايماً (لو كثرت الأوراق تصغر)، ومكانها محجوز صفين من أول اللعبة فما يتحرك شي
        let konkan = c.game == "konkan"
        let fit = smaller.first { handRowsCount(sizes, planned: planned, avail: handWidth, slot: $0) <= 2 }
            ?? (konkan ? nil : smaller.first { handRowsCount(sizes, planned: planned, avail: handWidth, slot: $0) <= 3 }) ?? HAND_SLOTS[HAND_SLOTS.count - 1]
        if fit < slotW { slotW = fit }
        keptRows = max(keptRows, konkan ? 2 : 1, handRowsCount(sizes, planned: planned, avail: handWidth, slot: slotW))
    }
    private func tapCard(_ slot: CardsSlot) {
        let h = slot.h, sel = selected.contains(h.face.id)
        if c.select { if sel { selected.remove(h.face.id) } else { selected.insert(h.face.id) }; Announcer.announceNow(sel ? "شلت التحديد" : "محددة") }
        else if !c.myTurn { Announcer.announceNow("ليس دورك") }
        else if !h.legal { Sounds.shared.illegal() }
        else { if UIAccessibility.isVoiceOverRunning { playedPos = slot.id }
            // لونو و99 وسكوبا: صوت الورقة يجي من الخادم حسب نوعها
            if !["lono", "n99", "scopa"].contains(c.game) { Sounds.shared.cardsFx([(c.board?.rows ?? []).isEmpty ? "c-card" : "c-row"], won: nil); Sounds.shared.markLocal("cards") }
            send(["op": "card", "id": h.face.id]) }
    }

    /// ألعاب الأوراق الكثيرة: أوراق كبيرة متراكبة مثل البلوت (صف واحد، ولو زادت عن ٨ صفين)، ومكانها محجوز
    private var bigHand: Bool { BIG_HAND.contains(c.game) }
    private func bigCards(_ width: CGFloat) -> some View {
        let height = bigHandHeight(c.game, width)
        let rtl = layoutDir == .rightToLeft
        let spots = bigHandSpots(c.hand.count, width, height, ratio: c.game == "lono" ? 1 / LonoCards.ratio : 1.45, lift: c.select || ["konkan", "shayeb"].contains(c.game), rtl: rtl)
        var acts: [(String, () -> Void)] = []
        if let d = c.board?.draw { for k in 0..<d.count { acts.append((tr("اسحب كرت \(k + 1)"), { press("draw:\(k)", false) })) } }
        for b in shownButtons { acts.append((tr(b.label), { press(b.id, b.needsSelection) })) }
        return ZStack(alignment: .topLeading) {
            ForEach(0..<c.hand.count, id: \.self) { i in
                let h = c.hand[i], p = spots[i]
                let sel = selected.contains(h.face.id)
                let shape = RoundedRectangle(cornerRadius: p.w * 0.08)
                let tap = { tapCard(CardsSlot(id: i, h: h)) }
                CardsFace(c: h.face, w: p.w, h: p.h)
                    .overlay { if c.myTurn && !c.select && !h.legal { shape.fill(Color.black.opacity(0.45)) } }
                    .overlay { if sel { shape.fill(Color(red: 0.96, green: 0.83, blue: 0.35).opacity(0.33)) } }
                    .overlay { if sel || (h.legal && !c.select) { shape.strokeBorder(Palette.gold, lineWidth: 3) } }
                    .overlay(alignment: .bottom) { if !h.tip.isEmpty && c.myTurn { HandTip(tip: h.tip) } }
                    .shadow(color: .black.opacity(0.35), radius: 3, x: -1, y: 2)
                    .contentShape(Rectangle())
                    .onTapGesture(perform: tap)
                    .rotationEffect(.degrees(p.rot))
                    .offset(y: p.drop - (sel ? HAND_LIFT : 0))
                    .modifier(HandStrip(label: h.label + (sel ? "، محددة" : ""), width: p.seenW, height: p.seenH, priority: Double(c.hand.count - i), actions: acts, focus: $slotFocus, id: i, tap: tap))
                    .offset(x: p.x, y: p.top)
                    .zIndex(p.z)
            }
        }
        .frame(width: width, height: height, alignment: .topLeading)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .contain)
    }
    /// ورقة في يدك: مربوطة بمكانها (المؤشر ما يقفز بعد ما تلعب)
    @ViewBuilder private func handCard(_ slot: CardsSlot) -> some View {
        let h = slot.h
            let sel = selected.contains(h.face.id)
            let tap = { tapCard(slot) }
            Button(action: tap) {
                CardsFace(c: h.face, w: slotW - 4, h: slotW * 1.4 - 4, dim: c.myTurn && !c.select && !h.legal, selected: sel)
                    .overlay(alignment: .bottom) { if !h.tip.isEmpty && c.myTurn { HandTip(tip: h.tip) } }
                    .padding(2)
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(sel ? Palette.gold : (h.legal && !c.select ? Palette.gold.opacity(0.6) : .clear), lineWidth: sel ? 3 : 2))
            }
            .buttonStyle(.plain)
            .frame(width: slotW, height: slotW * 1.4)
            .contentShape(Rectangle())
            // عنصر واحد على قد الورقة بالضبط (مثل البلوت): اللي داخلها ما يكبّر مربع المؤشر
            .accessibilityElement(children: .ignore)
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { tap() }
            .accessibilityLabel(spokenText(h.label + (sel ? "، محددة" : "")))
            // الأزرار والسحب كإجراءات على الورقة (مثل الشراء في البلوت): الكفيف ما يحتاج يروح للأزرار
            .accessibilityActions {
                if let d = c.board?.draw { ForEach(0..<d.count, id: \.self) { k in Button(tr("اسحب كرت \(k + 1)")) { press("draw:\(k)", false) } } }
                ForEach(shownButtons, id: \.id) { b in Button(tr(b.label)) { press(b.id, b.needsSelection) } }
            }
            .accessibilityFocused($slotFocus, equals: slot.id)
    }
    /// («رجوع» ما يطلع: الورقة اللي اخترتها خلاص، تختار من اللي تحت)
    /// الأزرار الظاهرة: أوراق السحب في الشايب ترسم مقلوبة فوق بدل الأزرار
    private var shownButtons: [CardsView.Button] { c.buttons.filter { $0.id != "cancel" && !(c.board?.draw != nil && $0.id.hasPrefix("draw:")) } }
    private func press(_ id: String, _ needs: Bool) {
        if needs && selected.isEmpty { Announcer.announceNow("حدد أوراق أول"); return }
        if id.hasPrefix("draw:") { drawAt = Date(); drawFromPile = id == "draw:pile" }
        var a: JSON = ["op": "button", "id": id]
        if needs || id.hasPrefix("pile:") { a["cards"] = Array(selected); selected = [] }
        send(a)
    }
    private func read(_ raw: SwipeDir) -> Bool {
        let cur = conn.view?.cards ?? c
        // سحبتين لتحت ورا بعض (خلال ثانية): الإجراء الأهم (لونو: الكشف، فاركل: رمي النرد).
        // سحب الأصابع لتحت يوصل هنا .up (ويقرأ readDown مثل الأندرويد)
        let now = Date().timeIntervalSince1970
        // فاركل: سحبة لتحت ترمي، ومن اليمين لليسار تحدد كل النرد اللي يجيب نقاط
        if cur.game == "farkle" && raw == .up { quickAction(cur); return true }
        if cur.game == "farkle" && raw == .left { farklePickAll(cur); return true }
        // لونو: سحبتين من اليمين لليسار تعلن لونو، وسحبتين من اليسار لليمين تسحب ورقة
        if cur.game == "lono" && (raw == .left || raw == .right) {
            let d = raw == .left ? 1 : 2
            if QuickSwipe.side == d && now - QuickSwipe.sideAt < 1 {
                QuickSwipe.side = 0
                lonoSide(cur, call: raw == .left)
                return true
            }
            QuickSwipe.side = d; QuickSwipe.sideAt = now
        } else { QuickSwipe.side = 0 }
        if raw == .up && cur.game == "lono" && now - QuickSwipe.last < 1 {
            QuickSwipe.last = 0
            quickAction(cur)
            return true
        }
        QuickSwipe.last = raw == .up ? now : 0
        switch raw {
        case .up: Announcer.announceCut(cur.readDown)
        case .down: Announcer.announceCut(cur.readUp)
        case .left: Announcer.announceCut(cur.readLeft)
        case .right: Announcer.announceCut(cur.readRight)
        }
        return true
    }

    /// لونو بالسحب: إعلان لونو أو سحب ورقة، ولو مو متاح يقول السبب
    private func lonoSide(_ cur: CardsView, call: Bool) {
        let id = call ? "lono" : cur.buttons.contains { $0.id == "accept" } ? "accept" : "draw"
        if cur.buttons.contains(where: { $0.id == id }) { Announcer.interruptNextEvents(); press(id, false) }
        else if call { Announcer.announceNow("تعلن لونو لما تبقى معك ورقة وحدة") }
        else { Announcer.announceNow(cur.myTurn ? "ما تقدر تسحب الحين" : "ليس دورك") }
    }

    /// فاركل: يحدد كل النرد اللي يجيب نقاط (بعد ما ترمي في دورك)
    private func farklePickAll(_ cur: CardsView) {
        if cur.buttons.contains(where: { $0.id == "bank" }) { Announcer.interruptNextEvents(); press("all", false) }
        else if cur.buttons.contains(where: { $0.id == "roll" }) { Announcer.announceNow("ارمِ النرد أول") }
        else { Announcer.announceNow("ليس دورك") }
    }

    /// لونو: كشف اللي ما قال لونو. فاركل: رمي النرد. لو مو متاح يقول السبب
    private func quickAction(_ cur: CardsView) {
        let id = cur.game == "lono" ? "catch" : "roll"
        if cur.buttons.contains(where: { $0.id == id }) { Announcer.interruptNextEvents(); press(id, false) }
        else if cur.game == "lono" { Announcer.announceNow("ما فيه أحد تكشفه") }
        else { Announcer.announceNow(cur.buttons.isEmpty ? "ليس دورك" : "ما تقدر ترمي الحين") }
    }

    private func actionsRow(_ compact: Bool) -> some View {
        HStack(spacing: compact ? 4 : 6) {
            // أوراق السحب في الشايب ترسم مقلوبة فوق، ما تطلع أزرار
            // لونو: السحب باللمس على كومة السحب (وللكفيف إجراء على الورقة)، فما يطلع زر
            ForEach(shownButtons.filter { !(c.game == "lono" && ($0.id == "draw" || $0.id == "accept")) }, id: \.id) { b in
                // لونو، تغيير اللون واسحب 4: الزر كله بلون الورقة اللي تختاره
                if let k = (["color:R": LonoColor.red, "color:Y": .yellow, "color:G": .green, "color:B": .blue] as [String: LonoColor])[b.id] {
                    Button { press(b.id, b.needsSelection) } label: {
                        Text(trSpoken(b.label)).font(.system(size: fs(16), weight: .bold)).lineLimit(1).minimumScaleFactor(0.7)
                            .frame(minWidth: 56, minHeight: 42).padding(.horizontal, 10)
                    }
                    .buttonStyle(RaisedStyle(base: Color(red: Double(k.rgb >> 16 & 255) / 255, green: Double(k.rgb >> 8 & 255) / 255, blue: Double(k.rgb & 255) / 255),
                                             fg: k == .yellow ? Color(red: 0.1, green: 0.07, blue: 0) : .white, border: .white))
                    .accessibilityLabel(spokenText(b.label))
                } else { SmallButton(b.label, primary: b.primary, compact: compact) { press(b.id, b.needsSelection) } }
            }
            if c.over && isOwner { NewMatchButton(label: "لعبة جديدة", v: v, conn: conn, small: true) }
        }
    }

    var body: some View {
        VStack(spacing: 6) {
            // الحالة: سطر واحد ثابت (الشطرنج: حالته فوق جنب «القائمة»، فالرقعة تاخذ سطرها)
            if c.game != "chess" { Text(trSpoken(c.status.isEmpty ? " " : c.status)).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Palette.goldSoft)
                .lineLimit(1).minimumScaleFactor(0.7).frame(maxWidth: .infinity).accessibilityAddTraits(.isHeader) }
            // الكنكان: مربعات اللاعبين فوق (بدل صور اللاعبين حول الطاولة)، وفيها النقاط
            let wide = WIDE_GAMES.contains(c.game)
            if c.game == "konkan" { KonkanPlayers(v: v, c: c) } else if wide { NewGamePlayers(v: v, c: c) }
            // النقاط
            if c.game != "konkan" && !wide && c.game != "chess" { HStack(spacing: 6) {
                ForEach(Array(c.scores.enumerated()), id: \.offset) { _, s in
                    VStack(spacing: 0) {
                        Text(trSpoken(s.0)).font(.system(size: fsT(11))).foregroundColor(Palette.textDim).lineLimit(1)
                        Text(verbatim: "\(s.1)").font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.gold)
                    }
                    .frame(maxWidth: .infinity).padding(.vertical, 3)
                    .background(RoundedRectangle(cornerRadius: 10).fill(Color(red: 0.09, green: 0.24, blue: 0.17)))
                    .accessibilityElement(children: .ignore).accessibilityLabel(spokenText("\(s.0) \(s.1)"))
                }
            }
            .frame(minHeight: 34) }
            // الشطرنج: لوحته الخاصة بدل الطاولة واليد
            if c.game == "chess", let ch = c.chess {
                ChessBoardView(v: v, c: c, ch: ch, conn: conn, isOwner: isOwner)
            } else {
            // الطاولة مثل البلوت: اللاعبين حولها (اللي بعدك على جنب، واللي قدامك فوق) ووسطها الأرض
            let myIdx = c.seats.firstIndex { $0.seat == v.mySeat }
            let n = c.seats.count
            let others: [CardsView.Seat] = myIdx.map { m in (1..<max(n, 1)).map { c.seats[(m + $0) % n] } } ?? Array(c.seats.dropFirst())
            // 4 لاعبين أو أقل: واحد فوق واثنين على الجنبين. أكثر (الكنكان والشايب حتى 7): أول واحد وآخر واحد على الجنبين، والباقي صف فوق
            let many = others.count > 3
            let top: CardsView.Seat? = others.count == 1 ? others[0] : others.count == 3 ? others[1] : nil
            let side1: CardsView.Seat? = others.count >= 2 ? others[0] : nil
            let side2: CardsView.Seat? = many ? others.last : others.count == 2 ? others[1] : others.count == 3 ? others[2] : nil
            let topRow: [CardsView.Seat] = many ? Array(others[1..<(others.count - 1)]) : (top.map { [$0] } ?? [])
            let stack = c.piles.first { $0.id == "stack" }
            // فيه مجموعات تحت الطاولة (تنزيلات الكنكان): الطاولة أصغر عشان تبان كلها
            // الكنكان: مكان التنزيلات محجوز من أول اللعبة (والطاولة بحجمها الصغير)، فلما تزيد التنزيلات ما تنزل الطاولة ولا تتحرك
            let hasRows = c.game == "konkan" || c.piles.contains { $0.id != "stack" }
            // المشاهد ما عنده أوراق ولا أزرار: ما نحجز لها مكان
            let watcher = myIdx == nil
            // رأس اللوحة: اسم العقد بلونه، ووش تتجنب، وعقود المملكة
            if let b = c.board, !b.title.isEmpty || !b.sub.isEmpty || !b.steps.isEmpty { CardsBoardHeader(b: b) }
            // الشايب: أوراق اللي تسحب منه مقلوبة فوق الطاولة. مكانها محجوز طول اللعب (تطلع وتختفي مع دورك)
            // فالطاولة ما تطلع وتنزل
            if c.game == "shayeb" && !watcher && !c.over {
                ZStack {
                    ShayebDrawSlot().hidden()
                    if let d = c.board?.draw { ShayebDrawRow(d: d) { i in press("draw:\(i)", false) }.id("draw-\(d.seat)-\(d.count)") }
                }
            } else if let d = c.board?.draw { ShayebDrawRow(d: d) { i in press("draw:\(i)", false) }.id("draw-\(d.seat)-\(d.count)") }
            if wide {
                WideTable(v: v, c: c, center: c.centerDone && doneHidden ? [] : c.center) { press($0, false) }
            } else {
            CardsTableArea(v: v, c: c, top: top, topRow: topRow, side1: side1, side2: side2, stack: stack, hasRows: hasRows, watcher: watcher,
                           shownCenter: c.centerDone && doneHidden ? [] : c.center, press: press)
                // في نص المساحة الباقية: أوراقك والأزرار دايماً آخر الشاشة
                .frame(maxHeight: hasRows ? nil : .infinity)
            }
            // المجموعات: تنزيلات الكنكان (تنضغط للصق المحدد عليها). مكانها محجوز في الكنكان بس (وأي لعبة فيها مجموعات):
            // الألعاب الثانية ما تحجز مكان فاضي ياخذ من الطاولة
            if hasRows {
            ScrollView {
                VStack(spacing: 4) {
                    let shownPiles = c.piles.filter { $0.id != "stack" }
                    ForEach(Array(shownPiles.enumerated()), id: \.element.id) { k, p in
                        let canLay = c.select && c.myTurn && p.id.hasPrefix("meld:")
                        // الكنكان: تنزيلات كل لاعب تحت اسمه
                        if !p.group.isEmpty && (k == 0 || shownPiles[k - 1].group != p.group) {
                            Text(trSpoken(p.group)).font(.system(size: fsT(12), weight: .bold)).foregroundColor(Palette.gold).frame(maxWidth: .infinity, alignment: .leading).accessibilityHidden(true)
                        }
                        HStack(spacing: 3) {
                            if c.game == "konkan" {
                                // الكنكان: أوراق كبيرة متراكبة (يبان رقم ونوع كل ورقة والأخيرة كاملة)، واسم المشروع لقارئ الشاشة بس
                                let mw: CGFloat = SHORT_SCREEN ? 36 : 46, mh: CGFloat = SHORT_SCREEN ? 50 : 64, ms: CGFloat = SHORT_SCREEN ? 24 : 31
                                let n = CGFloat(p.cards.count)
                                let avail = UIScreen.main.bounds.width - 40
                                let step = n < 2 ? ms : min(ms, ((avail - mw) / (n - 1)).rounded(.down))
                                HStack(spacing: step - mw) {
                                    ForEach(Array(p.cards.enumerated()), id: \.offset) { _, f in CardsFace(c: f, w: mw, h: mh) }
                                }
                            } else {
                                Text(trSpoken(p.title)).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft).lineLimit(1).frame(width: 56, alignment: .leading)
                                // صف طويل: الأوراق فوق بعض شوي عشان يبان الصف كامل
                                HStack(spacing: p.cards.count > 8 ? -8 : 3) {
                                    ForEach(Array(p.cards.enumerated()), id: \.offset) { _, f in CardsFace(c: f, w: 24, h: 34) }
                                }
                            }
                            Spacer(minLength: 0)
                        }
                        .padding(4)
                        .background(RoundedRectangle(cornerRadius: 10).fill(Color.white.opacity(0.09)))
                        .contentShape(Rectangle())
                        .onTapGesture { if canLay { press("pile:\(p.id)", true) } }
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(spokenText("\(p.title)، \(p.text)\(canLay ? "، اضغط للصق الأوراق المحددة" : "")"))
                        .accessibilityAddTraits(canLay ? .isButton : [])
                    }
                }
            }
            // التنزيلات تتمرر داخل مكانها (ما تكبر وتدفع الطاولة): ارتفاع ثابت في الكنكان
            // الكنكان (مثل الأندرويد): التنزيلات تاخذ المكان الباقي في النص وتتمرر داخله، وكل شي غيرها ثابت
            .frame(minHeight: c.game == "konkan" ? 0 : 120, idealHeight: 150, maxHeight: .infinity)
            .layoutPriority(-1)
            }
            // الكنكان: شريط الفتح (مجموع تنزيلك من الـ51)
            // مكانه محجوز طول اللعب (يطلع ويختفي حسب حالتك) فما يدف الأزرار واليد
            if c.game == "konkan" && !watcher && !c.over {
                ZStack {
                    KonkanProgress(p: .init(value: 0, need: 1, text: " ")).hidden()
                    if let pr = c.board?.progress { KonkanProgress(p: pr) }
                }
            } else if let pr = c.board?.progress { KonkanProgress(p: pr) }
            // سطر «محدد»: للألعاب اللي فيها تحديد أوراق بس (الكنكان والشايب)
            if !watcher && ["konkan", "shayeb", "n99"].contains(c.game) { Text(trSpoken(c.select && !selected.isEmpty ? "محدد \(selected.count)" : " ")).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft).accessibilityHidden(true) }
            // أوراقك: كل ورقة مربوطة بمكانها في اليد (مثل البلوت) فالمؤشر ما يقفز بعد ما تلعب
            // اليد: الأوراق جنب بعض بدون تراكب (كل ورقة تنضغط بسهولة)، وكل مجموعة (نوع، أو رقم في الشايب) مع بعض.
            // لو ما كفّى السطر تنزل لسطر تحته. المكان ثابت طول اللعبة فالشاشة ما تطلع وتنزل
            // العرض من GeometryReader نفسه (عرض الشاشة)، مو من الأوراق: كان قبل ما يُعرف العرض يحط اليد كلها
            // في سطر واحد أعرض من الشاشة، فتتمدد الشاشة كلها لبرا (وتنقص من الجنبين)
            Group {
            if bigHand {
                if !(watcher && c.hand.isEmpty) {
                    GeometryReader { geo in bigCards(geo.size.width).onAppear { handWidth = geo.size.width }.onChange(of: geo.size.width) { w in handWidth = w } }
                        .frame(height: bigHandHeight(c.game, handWidth > 0 ? handWidth : 366))
                        .layoutPriority(1)
                }
            } else {
            GeometryReader { geo in
                let rows = packRows(avail: geo.size.width)
                // كل ورقة عنصر مربوط بمكانها في اليد كلها (مو بمجموعتها ولا سطرها)، واليد مجموعة وحدة مثل البلوت:
                // تلعب ورقة وتتغير المجموعات فيبقى المؤشر مكانه وما يقفز
                HandLayout(rows: rows.map { $0.map { $0.slots.map(\.id) } }, slot: slotW, rtl: layoutDir == .rightToLeft) {
                    ForEach(0..<c.hand.count, id: \.self) { i in
                        handCard(CardsSlot(id: i, h: c.hand[i]))
                            .environment(\.layoutDirection, layoutDir)
                            .accessibilitySortPriority(Double(c.hand.count - i))
                    }
                }
                .environment(\.layoutDirection, .leftToRight)
                .frame(width: geo.size.width, alignment: .top)
                .accessibilityElement(children: .contain)
                // لو طلعت صفوف أكثر من المحجوز (مجموعة طويلة ما تنقسم): نكبّر المكان على قدها
                // بدل ما ترسم الأوراق برا مكانها تحت عند الميكروفون والدردشة
                .onAppear { if rows.count > keptRows { keptRows = rows.count } }
                .onChange(of: rows.count) { n in if n > keptRows { keptRows = n } }
                .onAppear { handWidth = geo.size.width; planHand() }
                .onChange(of: geo.size.width) { w in handWidth = w; planHand() }
            }
            .frame(height: (watcher && c.hand.isEmpty) || c.game == "farkle" ? 0 : slotW * 1.4 * CGFloat(keptRows) + HAND_ROW_GAP * CGFloat(keptRows - 1))
            // الشاشة ما كفّت: الطاولة هي اللي تصغر (مو أوراقك)، فصفوف اليد تبان كاملة دايماً
            .layoutPriority(1)
            .onChange(of: c.hand.count) { _ in planHand() }
            .onChange(of: c.game) { _ in keptRows = 1; slotW = HAND_SLOTS[0]; planHand() }
            }
            }
            // الاسم يجي مع القيمة الجديدة نفسها: داخل onChange «c» ممكن تكون اليد القديمة (ما فيها الورقة الجديدة)،
            // فكان ما يلقى الورقة وما يقول شي
            .onChange(of: c.hand.map { HandEntry(id: $0.face.id, label: $0.label) }) { hand in
                let added = hand.filter { !prevIds.contains($0.id) }
                prevIds = Set(hand.map(\.id))
                if let t = drawAt, Date().timeIntervalSince(t) < 8, added.count == 1 {
                    drawAt = nil
                    Announcer.announceGame("\(drawFromPile ? "أخذت" : "سحبت") \(added[0].label)")
                }
            }
            .onAppear { prevIds = Set(c.hand.map { $0.face.id }) }
            // الأزرار تحت أوراقك: لوحة مكانها محجوز دايماً، وكلها في صف واحد
            // (لو ما كفّت تصغر، ولو ما كفّت بعد تتمرر جنب)
            if !watcher || (c.over && isOwner) {
                let compactButtons = shownButtons.count >= 5
                ButtonsBar {
                    ViewThatFits(in: .horizontal) {
                        actionsRow(compactButtons)
                        actionsRow(true)
                        ScrollView(.horizontal, showsIndicators: false) { actionsRow(true).padding(.horizontal, 2) }
                    }
                }
                .layoutPriority(1)
            }
            }
        }
        // المؤشر يبقى في مكانه. مكانه نفسه اختفى (لعبت آخر ورقة في اليد): للي قبله
        .onChange(of: c.hand.map { $0.face.id }) { ids in
            selected = selected.filter { ids.contains($0) }
            guard let p = playedPos else { return }
            playedPos = nil
            let n = ids.count
            if p >= n && n > 0 { DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { slotFocus = n - 1 } }
        }
        // أصوات الحركات ونغمة الدور: من الاتصال نفسه (CardsGameSounds)، فتشتغل والتطبيق في الخلفية
        .onChange(of: doneKey) { key in
            doneHidden = false
            guard !key.isEmpty else { return }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.85) { if doneKey == key { doneHidden = true } }
        }
        .onAppear { Gestures.shared.set("cards") { read($0) } }
        // كشف رقم ٢ (التريكس فرق): يطلع جنب الأسماء أول ما يجي المفتاح الجديد.
        // task(id:) تاخذ الحالة الجديدة نفسها (onChange كانت تقرأ الحالة القديمة فيتأخر الكشف لين التحديث اللي بعده)
        .task(id: c.revealKey) { let key = c.revealKey, items = c.reveal, text = c.revealText; await MainActor.run { SeatReveal.shared.show(key, items, text) } }
        .onDisappear { Gestures.shared.clear("cards") }
    }
}


/// الطاولة: اللاعبين حولها ووسطها حسب اللعبة — الأكلة (وفوقها الأوراق الخطرة وعداد العقد)، أو صفوف التركس بعرض الشاشة،
/// أو السحب والأرض (الكنكان)، أو كومة الأزواج (الشايب)
private struct CardsTableArea: View {
    let v: TableView
    let c: CardsView
    let top: CardsView.Seat?, topRow: [CardsView.Seat], side1: CardsView.Seat?, side2: CardsView.Seat?
    let stack: CardsView.Pile?
    let hasRows: Bool, watcher: Bool
    let shownCenter: [(Int, CardsCard)]
    let press: (String, Bool) -> Void

    /// صف التركس: أنت أول، وبعدك اللاعبين بترتيب اللعب
    private var trixSeats: [CardsView.Seat] {
        guard let i = c.seats.firstIndex(where: { $0.seat == v.mySeat }) else { return c.seats }
        return (0..<c.seats.count).map { c.seats[(i + $0) % c.seats.count] }
    }

    // لون الطاولة وحافتها: من «تخصيص الشكل» لكل لعبة (المشترك)
    private var felt: Color { Look.cardsFelt(c.game) }
    private var rim: Color { Look.cardsRim(c.game) }
    /// التركس في الجوال القصير: اللي قدامك بحجم أصغر، عشان الأزرار تحت ما تنزل عن الشاشة
    private var shortTrix: Bool { SHORT_SCREEN && c.game == "trix" }

    var body: some View {
        VStack(spacing: 6) {
            if let rows = c.board?.rows, !rows.isEmpty {
                // التركس: اللاعبين الأربعة (وأنت معهم) في صف واحد فوق بحجم أصغر، والطاولة كلها بعرض الشاشة لصفوف الأنواع الأربعة
                HStack(spacing: 0) {
                    ForEach(trixSeats, id: \.seat) { s in CardsSeatTag(v: v, s: s, small: true).frame(maxWidth: .infinity) }
                }
                // الصفوف الأربعة كاملة دايماً: ما تنضغط (كانت تنقص من تحت لما تضيق الشاشة)
                TrixRows(rows: rows)
                    .frame(maxWidth: .infinity)
                    .fixedSize(horizontal: false, vertical: true)
                    .background(Look.trixShape(oval: false).fill(felt))
                    .overlay(Look.trixShape(oval: false).stroke(rim, lineWidth: 3))
            } else {
                if c.game == "konkan" {
                    // الكنكان: اللاعبين في المربعات فوق، والسحب والأرض بعرض الشاشة تحتها على طول
                    middle.padding(.horizontal, 30)
                } else {
                HStack(spacing: 0) {
                    ForEach(topRow, id: \.seat) { s in CardsSeatTag(v: v, s: s, small: shortTrix).frame(maxWidth: .infinity) }
                }
                .frame(minHeight: hasRows ? 0 : shortTrix ? 70 : 92)
                HStack(spacing: 6) {
                    ZStack { if let side1 { CardsSeatTag(v: v, s: side1) } }.frame(width: 76)
                    middle
                    ZStack { if let side2 { CardsSeatTag(v: v, s: side2) } }.frame(width: 76)
                }
                }
            }
            // المشاهد: أول لاعب تحت الطاولة
            if watcher && c.game != "konkan" && (c.board?.rows ?? []).isEmpty, let first = c.seats.first { CardsSeatTag(v: v, s: first) }
        }
        .padding(.vertical, 6)
        .background(RoundedRectangle(cornerRadius: 24).fill(RadialGradient(colors: [Color(red: 0.11, green: 0.30, blue: 0.22).opacity(0.4), .clear], center: .center, startRadius: 0, endRadius: 260)))
    }

    /// مكان ورقة كل لاعب في الأكلة (مثل البلوت): أنت تحت، اللي قدامك فوق، والجنبين على الجنبين، مع ميلان خفيف
    private var trickPlaces: (Int) -> (Alignment, Double) {
        let myIdx = c.seats.firstIndex { $0.seat == v.mySeat }
        let n = c.seats.count
        let others: [CardsView.Seat] = myIdx.map { m in (1..<max(n, 1)).map { c.seats[(m + $0) % n] } } ?? Array(c.seats.dropFirst())
        let bottom = myIdx != nil ? v.mySeat : c.seats.first?.seat
        let top = others.count == 1 ? others[0].seat : others.count == 3 ? others[1].seat : nil
        let side1 = others.count >= 2 ? others[0].seat : nil
        let side2 = others.count == 2 ? others[1].seat : others.count == 3 ? others[2].seat : nil
        return { seat in
            if seat == bottom { return (.bottom, -2) }
            if seat == top { return (.top, 3) }
            // الجنب الأول على يمين الشاشة (اتجاه عربي) مثل مكان صاحبه
            if seat == side1 { return (.leading, -5) }
            if seat == side2 { return (.trailing, 5) }
            return (.center, 0)
        }
    }

    @ViewBuilder private var middle: some View {
        let b = c.board
        let heaps = b?.stock != nil || b?.discard != nil
        let marks = b?.marks ?? []
        // التركس: مكان الأوراق الخطرة والعداد محجوز في كل العقود (فيه عقود فيها أوراق خطرة وعقود لا)،
        // فالطاولة بنفس الحجم والأكلة بنفس المكان طول اللعبة، ما تكبر وتصغر مع تغيّر العقد
        let trix = c.game == "trix"
        let h: CGFloat = !marks.isEmpty || trix ? (SHORT_SCREEN ? 186 : 200) : hasRows ? (SHORT_SCREEN ? 84 : 112) : 160
        // التركس: شكل الطاولة من «تخصيص الشكل» (الزوايا بس، والمقاس نفسه)
        let ovalShape = trix ? Look.trixShape(oval: true) : AnyShape(RoundedRectangle(cornerRadius: 70))
        let oval = ZStack {
            ovalShape.fill(felt)
            ovalShape.stroke(rim, lineWidth: 3)
            if let stack {
                ForEach(Array(stack.cards.enumerated()), id: \.offset) { i, f in
                    CardsFace(c: f, w: 40, h: 58)
                        .rotationEffect(.degrees(Double((i * 37) % 30 - 15)))
                        .offset(x: CGFloat((i * 53) % 24 - 12), y: CGFloat((i * 29) % 16 - 8))
                }
            } else if heaps {
                if c.game == "lono", let b { let take4 = c.buttons.contains { $0.id == "accept" }; LonoCenter(b: b, take4: take4) { press(take4 ? "accept" : "draw", false) } }
                else { KonkanHeaps(stock: b?.stock, discard: b?.discard, onStock: { press("draw:stock", false) }, onDiscard: { press("draw:pile", false) }) }
            } else {
                // الأوراق الخطرة (شايب الهاص والبنات): صف صغير داخل الطاولة من فوق، بعيد عن إطارها
                if let b, !marks.isEmpty { CardsMarksRow(b: b, small: true).frame(maxHeight: .infinity, alignment: .top).padding(.top, 14) }
                // الأكلة مثل البلوت: ورقة كل لاعب جهته (أنت تحت، اللي قدامك فوق، والجنبين على الجنبين)
                let pos = trickPlaces
                let counter = b?.counter ?? ""
                ZStack {
                    ForEach(Array(shownCenter.enumerated()), id: \.offset) { _, p in
                        let place = pos(p.0)
                        CardsFace(c: p.1, w: 38, h: 55)
                            .rotationEffect(.degrees(place.1))
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: place.0)
                    }
                }
                .padding(.top, marks.isEmpty && !trix ? 8 : 62).padding(.bottom, counter.isEmpty && !trix ? 8 : 20).padding(.horizontal, 18)
                if !counter.isEmpty {
                    Text(trSpoken(counter)).font(.system(size: fsT(11), weight: .bold)).foregroundColor(boardTone(b?.tone ?? "")).lineLimit(1)
                        .frame(maxHeight: .infinity, alignment: .bottom).padding(.bottom, 4)
                }
            }
        }
        // أقل حجم يسع الأكلة مع مكان الأوراق الخطرة والعداد (كانت تنضغط لين تنقص الأوراق تحت)
        .frame(maxWidth: .infinity, minHeight: hasRows ? h : (trix || !marks.isEmpty ? 150 : 90), idealHeight: h, maxHeight: h)
        if heaps {
            oval
        } else {
            oval
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(stack.map { "\($0.title): \($0.text)" } ?? [c.readLeft, b?.read ?? ""].filter { !$0.isEmpty }.joined(separator: ". ")))
        }
    }
}

/// أصوات ألعاب الورق (الطرنيب والتركس والكنكان والشايب): مع كل حالة تصل من الخادم (لا من الشاشة)،
/// فتشتغل والتطبيق في الخلفية. كانت داخل الشاشة، والشاشة ما تتحدث وأنت برا التطبيق فتسكت الأصوات
final class CardsGameSounds {
    private var started = false
    private var heard: Int?
    private var wasTurn = false
    private var timeWarn: DispatchWorkItem?
    private var poolNo = 0
    private var poolTurn: String?

    func update(_ v: TableView) {
        guard let c = v.cards else { started = false; heard = nil; wasTurn = false; return }
        // البلياردو: أصوات الضربة مع حركتها، ووصفها والدور والفوز بعد ما توقف الكور
        if let p = c.pool {
            let shot = started && p.no > poolNo ? p.last : nil
            let stop = shot.map { poolWait($0, v.mySeat) } ?? 0
            // الفاول: صوت خطأ لحظة ما يتأكد (سقوط البيضاء أو لمس كورة غلط)، وغيره أول ما توقف الكور. والوصف والدور بعده
            let foul: Double? = shot.flatMap { s in
                guard s.text.contains("فاول") else { return nil }
                return s.foulAt.map { $0 + (s.seat == v.mySeat ? 0 : POOL_LEAD) } ?? stop
            }
            let wait = Swift.max(stop, foul.map { $0 + 0.35 } ?? 0)
            let after = { (t: Double, f: @escaping () -> Void) in Sounds.shared.after(t, f) }
            if let shot {
                Sounds.shared.poolShot(shot.sounds, delay: shot.seat == v.mySeat ? 0 : POOL_LEAD)
                if let foul { after(foul) { Sounds.shared.pool("foul") } }
                after(wait) { Announcer.announceEvent(shot.text) }
            }
            if started, let n = c.fxN, n != heard {
                let won: Bool? = c.fxWin.map { w in v.mySeat.flatMap { $0 >= 0 ? w.contains($0) : nil } ?? true } // المشاهد يسمع صوت الفوز
                after(wait) { Sounds.shared.cardsFx(c.fxKeys, won: won, game: "pool") }
            }
            let turn = c.myTurn && !p.practice ? "\(p.no)|\(c.prompt)" : nil
            if let turn, turn != poolTurn {
                after(wait + 0.35) { Sounds.shared.turn(soft: Announcer.readerOn); if UIAccessibility.isVoiceOverRunning { Announcer.announceGame(c.prompt) } }
            }
            poolTurn = turn; heard = c.fxN; poolNo = p.no; started = true
            return
        }
        // أصوات الحركات (توزيع، ورقة، أكلة، سحب، تنزيل…): مرة لكل حركة، وأول ما تفتح الطاولة ما نشغل القديم
        if !started { started = true; heard = c.fxN }
        else if let n = c.fxN, n != heard {
            heard = n
            let won: Bool? = c.fxWin.map { w in v.mySeat.flatMap { $0 >= 0 ? w.contains($0) : nil } ?? true } // المشاهد يسمع صوت الفوز
            // ورقتك: صوتها اشتغل وقت الضغط، فما نعيده لما يوصل رد الخادم
            var keys = c.fxKeys
            if let me = v.mySeat, c.fxBy == me, Sounds.shared.consumeLocal("cards"), let f = keys.first, f == "c-card" || f == "c-row" || f == "c-draw" { keys.removeFirst() }
            // الشطرنج: صوت حركتك اشتغل وقت الضغط، ويبقى صوت الكش أو الكش مات
            if c.game == "chess", let me = v.mySeat, c.fxBy == me, let f = keys.first, ["ch-move", "ch-capture", "ch-castle", "ch-promote"].contains(f), Sounds.shared.consumeLocal("chess") { keys.removeFirst() }
            // صوت لمقاعد معينة («اسم@ثواني#0,2»): يشتغل بس لو مقعدك منهم (٩٩ كلاسيك: كسب وخسارة نقطة)
            keys = keys.compactMap { k in
                guard let h = k.firstIndex(of: "#") else { return k }
                let seats = k[k.index(after: h)...].split(separator: ",").compactMap { Int($0) }
                guard let me = v.mySeat, seats.contains(me) else { return nil }
                return String(k[..<h])
            }
            Sounds.shared.cardsFx(keys, won: won, game: c.game)
        }
        // جاك الدور: نغمة الدور (مرة لما يبدأ دورك)، وVoiceOver يقول وش المطلوب
        if c.myTurn && !wasTurn {
            Sounds.shared.turn(soft: Announcer.readerOn)
            if !c.prompt.isEmpty && UIAccessibility.isVoiceOverRunning {
                let p = c.prompt
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { Announcer.announceGame(p) }
            }
        }
        wasTurn = c.myTurn
        // الشطرنج: باقي ١٠ ثواني على دورك = صوت «الوقت قرب يخلص»
        timeWarn?.cancel(); timeWarn = nil
        // (ساعة الشطرنج: ساعتك تمشي)
        if c.game == "chess", c.myTurn, let me = c.chess?.color, v.chessSide == me, v.chessLeft.count == 2 {
            let at = v.chessAt.addingTimeInterval(v.chessLeft[me]).timeIntervalSinceNow - 10
            if at > 0 { let w = DispatchWorkItem { Sounds.shared.cardsFx(["ch-time"], won: nil) }; timeWarn = w; Sounds.shared.after(at) { if !w.isCancelled { w.perform() } } }
        }
    }
}

/// عرض خانة الورقة في اليد (من الأكبر للأصغر): أكبر حجم يخلي اليد في صفين (ولو ما صار ففي ٣)
/// ألعاب أوراقها كبيرة ومتراكبة بعرض الشاشة (مثل البلوت)
private let BIG_HAND: Set<String> = ["lono", "konkan", "shayeb", "trix", "tarneeb"]
/// المحددة ترتفع شوي (مكان الرفع محجوز فوق الأوراق)
private let HAND_LIFT: CGFloat = 12

/// ارتفاع مكان الأوراق الكبيرة: ثابت مهما زادت الأوراق أو نقصت، فالطاولة ما تتحرك
private func bigHandHeight(_ game: String, _ width: CGFloat) -> CGFloat {
    let s = min(width / 366, 1.3)
    let h: CGFloat = game == "lono" ? (SHORT_SCREEN ? 166 : 206) : game == "konkan" ? (SHORT_SCREEN ? 146 : 190) : game == "trix" ? (SHORT_SCREEN ? 130 : 176) : (SHORT_SCREEN ? 156 : 200)
    return s * h
}

/// مكان ورقة: x وtop، وdrop وrot للرسم، وz مين فوق، وseen الجزء الظاهر منها
private struct HandSpot { let x, top, w, h, drop: CGFloat; let rot, z: Double; let seenW, seenH: CGFloat }

/// أماكن الأوراق: إلى ٨ صف واحد كبير، وأكثر صفين متراكبين. رقم كل ورقة (زاويتها اليسار) ظاهر دايماً
private func bigHandSpots(_ n: Int, _ width: CGFloat, _ height: CGFloat, ratio: CGFloat, lift: Bool, rtl: Bool) -> [HandSpot] {
    let s = min(width / 366, 1.3)
    let base: CGFloat = s * (n <= 8 ? 104 : n <= 16 ? 84 : 74)
    let room = height - (lift ? HAND_LIFT : 0)
    let two = n > 8
    let off: CGFloat = two ? min(0.98, max(0.6, room / base - ratio)) : 0
    let w = two ? min(base, room / (ratio + off)) : min(base, (room - 10) / ratio)
    let h = w * ratio
    let avail = width - (two ? 0 : 10)
    var out: [HandSpot] = []
    let counts: [Int] = two ? [(n + 1) / 2, n / 2] : [n]
    for (row, m) in counts.enumerated() {
        let step: CGFloat = m > 1 ? min((avail - w) / CGFloat(m - 1), w + 4) : 0
        let left = (width - w - step * CGFloat(m - 1)) / 2
        let top = two ? height - h - (row == 0 ? w * off : 0) : height - h - 10
        for i in 0..<m {
            let p = rtl ? m - 1 - i : i
            let t = CGFloat(p) - CGFloat(m - 1) / 2
            out.append(HandSpot(x: left + CGFloat(p) * step, top: top, w: w, h: h, drop: two ? 0 : t * t * 0.75, rot: two ? 0 : Double(t) * 1.3, z: Double(row * 100 + p),
                                seenW: p == m - 1 ? w : min(step, w), seenH: two && row == 0 ? w * off : h))
        }
    }
    return out
}

private let HAND_SLOTS: [CGFloat] = [54, 52, 50, 48, 46, 44, 42, 40, 38, 36, 34, 31]
private let HAND_CARD_GAP: CGFloat = 2
private let HAND_GROUP_GAP: CGFloat = 8
private let HAND_ROW_GAP: CGFloat = 4

/// مجموعات اليد في أسطر بدون تراكب: كل مجموعة جنب اللي قبلها بفاصل صغير، ولو ما دخلت كاملة
/// يتعبّى باقي السطر منها وتكمل في السطر الجاي (عشان تكبر الأوراق في صفين)
private func packHand<G>(_ groups: [G], sizes: [Int], avail: CGFloat, slot: CGFloat, split: (G, Range<Int>) -> G) -> [[G]] {
    guard avail > 0 else { return [] }
    func width(_ n: Int) -> CGFloat { slot * CGFloat(n) + HAND_CARD_GAP * CGFloat(max(n - 1, 0)) }
    let cap = max(1, Int((avail + HAND_CARD_GAP) / (slot + HAND_CARD_GAP)))
    var rows: [[G]] = []
    var used: CGFloat = 0
    for (g, n) in zip(groups, sizes) {
        var from = 0
        while from < n {
            let rest = n - from
            let inRow = !(rows.last?.isEmpty ?? true)
            let start = inRow ? used + HAND_GROUP_GAP : 0
            // كم ورقة تدخل في باقي السطر الحالي
            let room = inRow ? max(0, Int((avail - start + HAND_CARD_GAP) / (slot + HAND_CARD_GAP))) : 0
            if inRow && room >= rest {
                rows[rows.count - 1].append(split(g, from..<n)); used = start + width(rest); from = n
            } else if inRow && room >= 1 {
                // المجموعة ما دخلت كاملة: نعبّي باقي السطر منها والباقي يكمل في السطر الجاي (عشان الأوراق تكبر)
                rows[rows.count - 1].append(split(g, from..<(from + room))); used = start + width(room); from += room
            } else {
                let take = min(rest, cap)
                rows.append([split(g, from..<(from + take))]); used = width(take); from += take
            }
        }
    }
    return rows
}

/// أماكن أوراق اليد: السطور والمجموعات محسوبة جاهزة، والأوراق كلها أبناء مباشرين (عشان مؤشر قارئ الشاشة يثبت).
/// الاتجاه محسوب هنا، فالحاوية دايماً من اليسار لليمين
private struct HandLayout: Layout {
    let rows: [[[Int]]]
    let slot: CGFloat
    let rtl: Bool
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let n = CGFloat(rows.count)
        return CGSize(width: proposal.replacingUnspecifiedDimensions().width, height: max(0, slot * 1.4 * n + HAND_ROW_GAP * (n - 1)))
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let size = ProposedViewSize(width: slot, height: slot * 1.4)
        var y = bounds.minY
        for row in rows {
            let total = row.reduce(CGFloat(0)) { $0 + slot * CGFloat($1.count) + HAND_CARD_GAP * CGFloat(max($1.count - 1, 0)) } + HAND_GROUP_GAP * CGFloat(max(row.count - 1, 0))
            var x: CGFloat = 0
            for group in row {
                for i in group {
                    let left = bounds.midX - total / 2 + (rtl ? total - x - slot : x)
                    if i < subviews.count { subviews[i].place(at: CGPoint(x: left, y: y), proposal: size) }
                    x += slot + HAND_CARD_GAP
                }
                x += HAND_GROUP_GAP - HAND_CARD_GAP
            }
            y += slot * 1.4 + HAND_ROW_GAP
        }
    }
}

/// كم سطر تحتاج اليد (ومعها ورقة زيادة متوقعة لو planned أكبر من الموجود: أسوأ حالة مجموعة لحالها)
private func handRowsCount(_ sizes: [Int], planned: Int, avail: CGFloat, slot: CGFloat) -> Int {
    let extra = max(0, planned - sizes.reduce(0, +))
    let all = sizes + (extra > 0 ? [extra] : [])
    return max(1, packHand(all, sizes: all, avail: avail, slot: slot) { n, _ in n }.count)
}

/// ورقة في اليد (رقمها واسمها): تجي مع تغيير اليد عشان نعرف اسم الورقة الجديدة
private struct HandEntry: Equatable { let id: Int; let label: String }

/// وقت آخر سحبة لتحت (للسحبتين ورا بعض)
enum QuickSwipe { static var last: TimeInterval = 0; static var side = 0; static var sideAt: TimeInterval = 0 }
