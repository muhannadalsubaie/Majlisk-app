import SwiftUI

// الدومينو والجاكارو واللودو على طاولة مجلسك (نفس فكرة النسخة السابقة):
// الحالة والحركات المسموحة ونصوصها من الخادم، والتطبيق يرسم اللوحة ويعرض الأزرار ويرسل الحركة.
// لـ VoiceOver: كل قطعة/ورقة/خيار زر بنص واضح، ولمس اللوحة في نص الشاشة ما يقرأ شي (القراءة بالإيماءات)، وحركات الجميع يعلنها الخادم.
// الإيماءات: سحب بثلاث أصابع، ولكل لعبة اتجاهاتها (تحت عند كل لوحة).

/// حجم لوحة اللودو والجاكارو: يتكيّف مع طول شاشة الجوال (من الصغير مثل SE للكبير)،
/// فتكفي الطاولة كلها صفحة وحدة بلا تمرير
private func boardSide(_ full: CGFloat) -> CGFloat {
    min(full, max(170, logicalScreen.height - 550))
}
/// لوحة اللودو أكبر (شلنا النرد الكبير اللي تحتها): تاخذ عرض الشاشة لو فيه مكان بالطول
func ludoSide(readerRoom: Bool = false) -> CGFloat {
    // نفس المقاس دايماً (مع VoiceOver وبدونه): مكان أزرار الأحجار آخر الشاشة محجوز من الفراغ اللي تحت اللوحة
    let h = logicalScreen.height
    return min(440, max(180, h - 440))
}
/// قطع الدومينو على الطاولة: أصغر شوي في الجوالات القصيرة
private var dominoUnit: CGFloat { logicalScreen.height < 740 ? 15 : 18 }

/// في الآيفون فوق/تحت يوصلان من VoiceOver مقلوبين في ألعاب اللوحة (الدومينو والجاكارو واللودو)
/// مقارنة بالبلوت، فنعدّلهما هنا لتطابق الاتجاهات المكتوبة (من فوق لتحت، ومن تحت لفوق)
private func flipVertical(_ d: SwipeDir) -> SwipeDir {
    switch d { case .up: return .down; case .down: return .up; default: return d }
}

private func seatNames(_ v: TableView) -> [String] { (0..<4).map { v.seat($0)?.username ?? "المقعد \($0 + 1)" } }

/// مربع نقاط (مثل البلوت)
private struct ScoreTile: View {
    let label: String, value: String, mine: Bool
    var body: some View {
        VStack(spacing: 2) {
            Text(trSpoken(label)).font(.system(size: fsT(14))).foregroundColor(Palette.textDim).multilineTextAlignment(.center)
            Text(trSpoken(value)).font(.system(size: fsT(26), weight: .bold)).foregroundColor(Palette.gold)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 8)
        .background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(mine ? Palette.gold : Palette.green700, lineWidth: 1))
    }
}

/// سطر لاعب: إطار ذهبي على من عليه الدور، ونقطة بلونه
private struct PlayerLine: View {
    let text: String, turn: Bool
    var color: Color? = nil
    var spoken: String? = nil
    /// نرد صغير بآخر رمية (لودو)
    var roll: Int? = nil
    /// الصورة الشخصية: (uid، الاسم)
    var avatar: (String?, String)? = nil
    var body: some View {
        HStack(spacing: 8) {
            if let color { Circle().fill(color).frame(width: 12, height: 12) }
            if let avatar { Avatar(uid: avatar.0, name: avatar.1, size: 30) }
            Text(trSpoken(text)).font(.system(size: fsT(15), weight: turn ? .bold : .regular)).foregroundColor(Palette.text)
            Spacer(minLength: 0)
            if let roll { DiceView(value: roll, color: color ?? Palette.gold, size: 26) }
        }
        .padding(.horizontal, 10).padding(.vertical, 6)
        .background(Color.clear).clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.clear, lineWidth: 1))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText(spoken ?? text))
    }
}

/// صف يلتف (للقطع والأوراق)
private struct Wrap<Item: Identifiable, Cell: View>: View {
    let items: [Item]
    let spacing: CGFloat
    @ViewBuilder let cell: (Item) -> Cell
    var body: some View {
        if #available(iOS 16.0, *) {
            WrapLayout(spacing: spacing) { ForEach(items) { cell($0) } }
        } else {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 60), spacing: spacing)], spacing: spacing) { ForEach(items) { cell($0) } }
        }
    }
}

@available(iOS 16.0, *)
struct WrapLayout: Layout {
    var spacing: CGFloat
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? 360
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > width { x = 0; y += rowH + spacing; rowH = 0 }
            x += s.width + spacing; rowH = max(rowH, s.height)
        }
        return CGSize(width: width, height: y + rowH)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        // نوزّع كل سطر في المنتصف
        var rows: [[(Subviews.Element, CGSize)]] = [[]]
        var x: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > bounds.width { rows.append([]); x = 0 }
            rows[rows.count - 1].append((v, s)); x += s.width + spacing
        }
        var y = bounds.minY
        for row in rows {
            let w = row.reduce(0) { $0 + $1.1.width } + spacing * CGFloat(max(row.count - 1, 0))
            let h = row.map(\.1.height).max() ?? 0
            // من اليمين لليسار
            var cx = bounds.maxX - (bounds.width - w) / 2
            for (v, s) in row {
                cx -= s.width
                v.place(at: CGPoint(x: cx, y: y + (h - s.height) / 2), proposal: ProposedViewSize(s))
                cx -= spacing
            }
            y += h + spacing
        }
    }
}

// ═════════════ الدومينو ═════════════

private let PIPS: [Int: [(CGFloat, CGFloat)]] = [
    0: [], 1: [(0.5, 0.5)], 2: [(0.25, 0.25), (0.75, 0.75)], 3: [(0.25, 0.25), (0.5, 0.5), (0.75, 0.75)],
    4: [(0.25, 0.25), (0.75, 0.25), (0.25, 0.75), (0.75, 0.75)],
    5: [(0.25, 0.25), (0.75, 0.25), (0.5, 0.5), (0.25, 0.75), (0.75, 0.75)],
    6: [(0.25, 0.2), (0.75, 0.2), (0.25, 0.5), (0.75, 0.5), (0.25, 0.8), (0.75, 0.8)],
]

/// قطعة دومينو للعين: عمودية (a فوق) أو أفقية (a يمين)
private struct DominoTileView: View {
    let t: Tile
    let vertical: Bool
    var unit: CGFloat = 22
    var dim = false
    var body: some View {
        let w = vertical ? unit : unit * 2, h = vertical ? unit * 2 : unit
        // المشترك يختار لون القطع
        let look = Look.tile
        Canvas { ctx, size in
            let r = min(size.width, size.height) * 0.18
            let rect = Path(roundedRect: CGRect(origin: .zero, size: size), cornerRadius: r)
            ctx.fill(rect, with: .color(dim ? look[0].opacity(0.6) : look[0]))
            ctx.stroke(rect, with: .color(look[2]), lineWidth: 1)
            var line = Path()
            if vertical { line.move(to: CGPoint(x: size.width * 0.12, y: size.height / 2)); line.addLine(to: CGPoint(x: size.width * 0.88, y: size.height / 2)) }
            else { line.move(to: CGPoint(x: size.width / 2, y: size.height * 0.12)); line.addLine(to: CGPoint(x: size.width / 2, y: size.height * 0.88)) }
            ctx.stroke(line, with: .color(look[1].opacity(0.8)), lineWidth: 1.5)
            let half = vertical ? CGSize(width: size.width, height: size.height / 2) : CGSize(width: size.width / 2, height: size.height)
            let pr = min(half.width, half.height) * 0.1
            func pips(_ n: Int, _ o: CGPoint) {
                for (x, y) in PIPS[n] ?? [] {
                    let c = CGPoint(x: o.x + x * half.width, y: o.y + y * half.height)
                    ctx.fill(Path(ellipseIn: CGRect(x: c.x - pr, y: c.y - pr, width: pr * 2, height: pr * 2)), with: .color(look[1]))
                }
            }
            if vertical { pips(t.a, .zero); pips(t.b, CGPoint(x: 0, y: half.height)) }
            else { pips(t.a, CGPoint(x: half.width, y: 0)); pips(t.b, .zero) }
        }
        .frame(width: w, height: h)
        .accessibilityHidden(true)
    }
}

/// نعرض القطعة بحيث يلاصق رقمها المطابق جارتها في الخط (نفس النسخة السابقة)
private func orient(_ p: PlacedTile) -> Tile {
    if p.side == "first" { return p.tile }
    let inner = p.tile.a == p.outer ? p.tile.b : p.tile.a
    return p.side == "right" ? Tile(a: inner, b: p.outer) : Tile(a: p.outer, b: inner)
}

private struct LineItem: Identifiable { let id: Int; let p: PlacedTile }

/// لاعب على طاولة الدومينو: صورته واسمه وكم قطعة معه، بإطار ذهبي لما يكون دوره
private struct DominoSeatTag: View {
    let name: String, uid: String?, count: Int, partner: Bool, turn: Bool
    var body: some View {
        VStack(spacing: 2) {
            Avatar(uid: uid, name: name, size: 32)
            Text(trSpoken(name)).font(.system(size: fsT(12), weight: turn ? .bold : .regular)).lineLimit(1).minimumScaleFactor(0.7)
            Text(trSpoken("\(count) قطع")).font(.system(size: fsT(11))).foregroundColor(Palette.textDim)
        }
        .padding(4)
        .background(Color.clear).clipShape(RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.clear, lineWidth: 1))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(name)\(lvlSay(uid: uid))\(partner ? "، شريكك" : "")، \(count) قطع\(turn ? "، عليه الدور" : "")"))
    }
}

/**
 * خط اللعب على شكل حرف U: يبدأ من فوق على اليسار وينزل، يمشي على الأسفل، ويطلع يمين لين فوق.
 * أول الخط (الطرف اليسار) فوق على اليسار، وآخره (الطرف اليمين) فوق على اليمين.
 * كل ما كثرت القطع تصغر عشان تكفي الطاولة كلها بلا صفوف.
 */
/// قطعة بمكانها على الطاولة (من فوق يسار) وكيف تنرسم
private struct DominoSpot { let rect: CGRect; let vertical: Bool; let tile: Tile }

/// خط اللعب يبدأ من الوسط: أول قطعة بالطول في منتصف الطاولة، والسلسلة تمشي يمين ويسار بخط عرضي.
/// اليمين لما يوصل حافة الطاولة يطلع لفوق ثم يرجع يسار، واليسار ينزل لتحت ثم يرجع يمين.
/// الدبل ينحط بالعرض عكس اتجاه الخط. يرجع nil لو ما كفت الطاولة بهالحجم (فنصغّر القطع).
private func dominoSpiral(_ line: [PlacedTile], _ W: CGFloat, _ H: CGFloat, _ u: CGFloat) -> [DominoSpot]? {
    if line.isEmpty { return [] }
    let f = line.firstIndex { $0.side == "first" } ?? 0
    let S = u, L = 2 * u, g: CGFloat = 2, m = u * 0.5
    let cx = W / 2, cy = H / 2
    let first = orient(line[f])
    // أول قطعة: الدبل بالطول، وغير الدبل بالعرض (الأفقية تنرسم a يمين و b يسار)
    let firstDbl = first.a == first.b
    let c0 = firstDbl ? CGRect(x: cx - S / 2, y: cy - L / 2, width: S, height: L) : CGRect(x: cx - L / 2, y: cy - S / 2, width: L, height: S)
    var out = [DominoSpot(rect: c0, vertical: firstDbl, tile: firstDbl ? Tile(a: first.a, b: first.b) : Tile(a: first.b, b: first.a))]
    func fits(_ r: CGRect) -> Bool { r.minX >= m && r.minY >= m && r.maxX <= W - m && r.maxY <= H - m }
    func run(_ tiles: [PlacedTile], _ side: Int) -> Bool {
        let turns: [(Int, Int)] = side > 0 ? [(1, 0), (0, -1), (-1, 0)] : [(-1, 0), (0, 1), (1, 0)]
        var ti = 0, d = turns[0], last = c0, c = cy
        for p in tiles {
            let t = orient(p)
            // الرقم الداخلي يلاصق القطعة اللي قبله (جهة الوسط)
            let inner = side > 0 ? t.a : t.b, outer = side > 0 ? t.b : t.a
            let dbl = t.a == t.b
            var r: CGRect
            if d.1 == 0 {
                let w = dbl ? S : L, h = dbl ? L : S
                r = CGRect(x: d.0 > 0 ? last.maxX + g : last.minX - g - w, y: c - h / 2, width: w, height: h)
            } else {
                let w = dbl ? L : S, h = dbl ? S : L
                r = CGRect(x: c - w / 2, y: d.1 > 0 ? last.maxY + g : last.minY - g - h, width: w, height: h)
            }
            if !fits(r) {
                // وصل الحافة: يلف (قطعة عمودية على آخر الخط)
                if ti + 1 >= turns.count { return false }
                switch d {
                case (1, 0): r = CGRect(x: last.maxX - S, y: last.minY - g - L, width: S, height: L)
                case (0, -1): r = CGRect(x: last.minX - g - L, y: last.minY, width: L, height: S)
                case (-1, 0): r = CGRect(x: last.minX, y: last.maxY + g, width: S, height: L)
                default: r = CGRect(x: last.maxX + g, y: last.maxY - S, width: L, height: S)
                }
                if !fits(r) { return false }
                ti += 1; d = turns[ti]
                c = d.1 != 0 ? r.minX + S / 2 : r.minY + S / 2
            }
            // الرسم: الأفقية a يمين و b يسار، العمودية a فوق و b تحت
            let tile: Tile = d.0 > 0 ? Tile(a: outer, b: inner) : d.0 < 0 ? Tile(a: inner, b: outer)
                : d.1 < 0 ? Tile(a: outer, b: inner) : Tile(a: inner, b: outer)
            out.append(DominoSpot(rect: r, vertical: r.height > r.width, tile: tile))
            last = r
        }
        return true
    }
    if !run(Array(line[(f + 1)...]), 1) { return nil }
    if !run(Array(line[..<f].reversed()), -1) { return nil }
    return out
}

private struct DominoSnake: View {
    let line: [PlacedTile]
    var body: some View {
        GeometryReader { geo in
            let W = geo.size.width, H = geo.size.height
            // أكبر حجم يكفي كل القطع، وتصغر بس لما تكثر
            let fit: (CGFloat, [DominoSpot]) = {
                var u: CGFloat = 32 * Look.tileScale
                while u > 7 {
                    if let s = dominoSpiral(line, W, H, u) { return (u, s) }
                    u -= 0.5
                }
                return (u, dominoSpiral(line, W, H, u) ?? [])
            }()
            ZStack(alignment: .topLeading) {
                ForEach(Array(fit.1.enumerated()), id: \.offset) { _, s in
                    DominoTileView(t: s.tile, vertical: s.vertical, unit: fit.0).position(x: s.rect.midX, y: s.rect.midY)
                }
            }
            .frame(width: W, height: H)
        }
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// نص الدور في الدومينو: "دورك" أو "دور فلان"
private func dominoTurnText(_ v: TableView, _ d: DominoView) -> String {
    if d.phase == "chooseStarter" {
        if d.chooser == v.mySeat { return "دورك: اختر من يبدأ، أنت أو شريكك" }
        let names = seatNames(v)
        return "\(names[min(d.chooser ?? 0, 3)]) يختار من يبدأ"
    }
    if d.phase == "matchOver" { return "انتهت المباراة" }
    if d.phase != "playing" { return "انتهت الصكة، الصكة التالية بعد لحظات" }
    if d.turn == v.mySeat { return "دورك" }
    let names = seatNames(v)
    return "دور \(d.turn < names.count ? names[d.turn] : "")"
}

/// جلا (تمرير): لما ما عندك قطعة تصلح
private func dominoJala(_ conn: TableConnection, _ d: DominoView) {
    if !d.myTurn { Announcer.announceNow("ليس دورك") }
    else if d.canPass { conn.send(["type": "domino", "action": ["type": "pass"]]) }
    else if d.canDraw { Announcer.announceNow("ما تقدر تجلي، اسحب من البنك") }
    else { Announcer.announceNow("ما تقدر تجلي، عندك قطعة تصلح") }
}

/// إيماءة الجلا (من فوق لتحت): لو فيه بنك (اللعب الفردي) تسحب لك قطعة، وإلا (الفرق) تجلي
private func dominoDrawOrJala(_ conn: TableConnection, _ d: DominoView) {
    if d.myTurn && d.canDraw { conn.send(["type": "domino", "action": ["type": "draw"]]) }
    else { dominoJala(conn, d) }
}

/// أعلى طاولة الدومينو: النقاط، اللاعبون، وخط اللعب.
/// سحب بثلاث أصابع: من اليمين لليسار = الطرفان، من تحت لفوق = الدور عند مين، من اليسار لليمين = سجل الجولات، من فوق لتحت = سحب من البنك (الفردي) أو جلا (الفرق)
struct DominoBoard: View {
    let v: TableView
    let d: DominoView
    let conn: TableConnection
    let isOwner: Bool
    let openLog: () -> Void

    var body: some View {
        let names = seatNames(v)
        let mySeat = v.mySeat
        VStack(spacing: 8) {
            // النتيجة: شريط صغير «فريقك 10 — الخصم 0» (أو نقاط كل لاعب في الفردي)
            HStack {
                ForEach(Array(d.scores.enumerated()), id: \.offset) { side, n in
                    let mine = side == d.mySide
                    Text(trSpoken("\(mine && d.players == 4 ? "فريقك" : (side < d.sideNames.count ? d.sideNames[side] : "")) \(n)"))
                        .font(.system(size: fsT(15), weight: .bold)).foregroundColor(mine ? Palette.gold : Palette.text).lineLimit(1)
                        .frame(maxWidth: .infinity)
                }
            }
            .frame(height: 36)
            .background(Color(red: 0.09, green: 0.24, blue: 0.17)).clipShape(Capsule())
            .overlay(Capsule().stroke(Color(red: 0.17, green: 0.35, blue: 0.27), lineWidth: 1))
            .accessibilityElement(children: .ignore).accessibilityLabel(spokenText(d.scoreText))
            // الطاولة تملأ باقي الشاشة، واللاعبين على حوافها: اللي قدامك فوق، والباقين يمين ويسار، وأنت تحت
            let me = mySeat ?? 0
            let others = (1..<max(d.players, 2)).map { (me + $0) % d.players }
            let top: Int? = d.players == 4 ? others[1] : d.players == 2 ? others[0] : nil
            let right: Int? = d.players >= 3 ? others[0] : nil
            let left: Int? = d.players == 4 ? others[2] : d.players == 3 ? others[1] : nil
            ZStack {
                // المفرش
                // (المشترك يختار لون المفرش وحافته)
                RoundedRectangle(cornerRadius: 16).fill(RadialGradient(colors: Array(Look.dFelt.prefix(2)), center: .center, startRadius: 0, endRadius: 260))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(Palette.gold.opacity(0.4), lineWidth: 1))
                    .padding(5)
                    .background(RoundedRectangle(cornerRadius: 20).fill(LinearGradient(colors: Look.dRim, startPoint: .top, endPoint: .bottom)))
                    .padding(.vertical, 20).padding(.horizontal, 8)
                // القطع: داخل المفرش بعيد عن صور اللاعبين
                DominoSnake(line: d.line)
                    .padding(.vertical, 70).padding(.horizontal, 44)
                    .accessibilityHidden(true)
                if d.line.isEmpty && d.phase == "playing" { Text(trSpoken("الطاولة فارغة")).foregroundColor(Palette.textDim) }
                VStack {
                    if let top { seatChip(top, names: names, mySeat: mySeat) }
                    Spacer(minLength: 0)
                    seatChip(mySeat ?? 0, names: names, mySeat: mySeat)
                }
                HStack {
                    if let left { seatChip(left, names: names, mySeat: mySeat).frame(width: 64) }
                    Spacer(minLength: 0)
                    if let right { seatChip(right, names: names, mySeat: mySeat).frame(width: 64) }
                }
            }
            .environment(\.layoutDirection, .leftToRight)
            .frame(minHeight: 230, maxHeight: .infinity)
            // نهاية الصكة أو المباراة: نافذة فوق الطاولة (ما تغيّر طول الشاشة)
            .overlay {
                if d.phase != "playing" {
                    VStack(spacing: 10) {
                        Text(trSpoken(dominoTurnText(v, d))).font(.system(size: fsT(17), weight: .bold)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
                        if d.phase == "matchOver" && isOwner { NewMatchButton(label: "مباراة جديدة", v: v, conn: conn) }
                    }
                    .padding(.horizontal, 16).padding(.vertical, 12)
                .frame(maxWidth: 300)
                .background(RoundedRectangle(cornerRadius: 18).fill(Color(red: 0.04, green: 0.10, blue: 0.08).opacity(0.93)))
                .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold, lineWidth: 1.5))
                .padding(.horizontal, 66)
                }
            }
            // الطرفين: سطر محجوز دائماً (قبل أول قطعة يبقى فاضي) فالشاشة ما تتحرك
            Text(d.ends.map { e in trSpoken("يمين \(e.right) — يسار \(e.left)\(d.boneyard > 0 ? " — في البنك \(d.boneyard)" : "")") } ?? AttributedString(" "))
                .foregroundColor(Palette.goldSoft).lineLimit(1).frame(maxWidth: .infinity).accessibilityHidden(true)
        }
        .onAppear { Gestures.shared.set("domino") { read($0) } }
        .onDisappear { Gestures.shared.clear("domino") }
    }

    /// لاعب على حافة الطاولة: صورته بإطار (ذهبي أعرض لما يكون دوره)، وتحته الاسم وكم قطعة
    @ViewBuilder private func seatChip(_ seat: Int, names: [String], mySeat: Int?) -> some View {
        let me = mySeat ?? 0
        let partner = mySeat != nil && d.players == 4 && seat == (me + 2) % 4
        let turn = d.turn == seat && d.phase == "playing"
        let n = seat == mySeat ? "أنت" : (seat < names.count ? names[seat] : "")
        let count = seat < d.handCounts.count ? d.handCounts[seat] : 0
        VStack(spacing: 2) {
            Avatar(uid: v.seatUid(seat), name: n, size: 32)
                .padding(3)
                .background(Circle().fill(Color(red: 0.09, green: 0.24, blue: 0.17)))
                .overlay(Circle().stroke(Palette.gold.opacity(turn ? 1 : 0.7), lineWidth: turn ? 3 : 2))
            HStack(spacing: 3) {
                Text(trSpoken("\(n) · \(count)")).font(.system(size: fsT(11), weight: .bold)).foregroundColor(turn ? Palette.gold : Palette.text).lineLimit(1)
                    .padding(.horizontal, 6).padding(.vertical, 1)
                    .background(Color(red: 0.06, green: 0.16, blue: 0.12).opacity(0.8)).clipShape(RoundedRectangle(cornerRadius: 8))
                TurnClock(v: v, seat: seat, turn: turn)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("\(n)\(lvlSay(v, seat))\(partner ? "، شريكك" : "")، \(count) قطع\(turn ? "، عليه الدور" : "")"))
    }

    private func read(_ raw: SwipeDir) -> Bool {
        let dir = flipVertical(raw)
        // آخر حالة وصلت وقت الإيماءة نفسها
        let cur = conn.view?.domino ?? d
        let view = conn.view ?? v
        switch dir {
        case .left: Announcer.announceCut(cur.endsText)
        case .up: Announcer.announceCut(dominoTurnText(view, cur))
        case .right: openLog()
        case .down: dominoDrawOrJala(conn, cur)
        }
        return true
    }
}

/// قطعة في مكانها من اليد: الهوية رقم المكان (مو القطعة)، فالمؤشر يبقى في نفس المكان بعد ما تلعب
private struct DominoSlot: Identifiable {
    let id: Int
    let h: DominoHandTile
}

/// قطعك في أسفل الشاشة، وتحتها لوحة الأزرار: جلا (وسحب من البنك إن وجد)
struct DominoHand: View {
    let v: TableView
    let d: DominoView
    let conn: TableConnection
    @State private var chooseSide: DominoHandTile?
    @State private var lockAsk = false
    /// كل قطعة عنصر مربوط بمكانها في اليد (مو بالقطعة نفسها) مثل البلوت: لما تلعب قطعة يبقى مكانها
    /// (وتصير فيه القطعة اللي بعدها) فمؤشر VoiceOver ما يقفز
    @AccessibilityFocusState private var slotFocus: Int?
    @State private var playedPos: Int?

    private func act(_ a: JSON) { conn.send(["type": "domino", "action": a]) }
    private func callLock(_ double: Bool) {
        lockAsk = false; Sounds.shared.dominoLockKind(double); Sounds.shared.markLocal("lock"); act(["type": "lock", "double": double])
    }
    /// لعبت (أو سحبت/جليت): إعلان لعبك واللي بعدك يقطع قراءة المؤشر على طول
    private func played(_ i: Int?) {
        guard UIAccessibility.isVoiceOverRunning else { return }
        Announcer.interruptNextEvents()
        if let i { playedPos = i }
    }

    var body: some View {
        if v.mySeat != nil {
            // إلى ٧ قطع (وهي الأغلب) تكبر في صف واحد يملأ نفس مكان الصفين
            let base = 24 * Look.tileScale
            let unit: CGFloat = d.hand.count > 7 ? base : max(base, min(38 * Look.tileScale, (UIScreen.main.bounds.width - 32) / 7 - 17, base * 2 + 6))
            VStack(spacing: 8) {
                Text(trSpoken("قطعك")).font(.system(size: fsT(1))).foregroundColor(.clear).accessibilityAddTraits(.isHeader)
                // مكان القطع ثابت لسطرين: لما تقل قطعك ما تتحرك الشاشة، ولو زادت بالسحب تنزل داخله بالتمرير
                ScrollView(.vertical) {
                Wrap(items: d.hand.enumerated().map { DominoSlot(id: $0.offset, h: $0.element) }, spacing: 8) { slot in
                    let h = slot.h
                    Button {
                        if !d.myTurn { Announcer.announceNow("ليس دورك") }
                        else if !h.legal { Sounds.shared.illegal() } // نفس صوت البلوت للورقة اللي ما تنلعب، بدون كلام
                        else if h.askSide { lockAsk = false; playedPos = slot.id; chooseSide = h }
                        else { played(slot.id); act(["type": "play", "tile": h.tile.json]) }
                    } label: {
                        DominoTileView(t: h.tile, vertical: true, unit: unit, dim: d.myTurn && !h.legal)
                            .padding(4)
                            .overlay(RoundedRectangle(cornerRadius: 8).stroke(h.legal ? Palette.gold : .clear, lineWidth: 2))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(spokenText(h.label))
                    .accessibilityFocused($slotFocus, equals: slot.id)
                }
                .frame(minHeight: 2 * (base * 2 + 12) + 8)
                }
                .frame(height: 2 * (base * 2 + 12) + 8)
                .accessibilityElement(children: .contain)
                // تحت حجارك: مكان محجوز دائماً للأزرار (من يبدأ، أو السحب والجلا): تطلع وتختفي والشاشة ما تتحرك
                ButtonsBar {
                    if let h = chooseSide, let e = d.ends {
                        // على اليمين (يطابق \(e.right)) تصير الجهتين \(e.left)، وعلى اليسار تصير \(e.right)
                        BarChoices("القطعة تصلح على الطرفين: وش تبي تصير الجهتين؟", [
                            ("الجهتين \(e.left)", { chooseSide = nil; played(nil); act(["type": "play", "tile": h.tile.json, "side": "right"]) }),
                            ("الجهتين \(e.right)", { chooseSide = nil; played(nil); act(["type": "play", "tile": h.tile.json, "side": "left"]) }),
                        ])
                    } else if lockAsk {
                        BarChoices("قفلة: عادي أو دبل؟", [("قفلة عادي", { callLock(false) }), ("قفلة دبل", { callLock(true) })])
                    }
                    // فاز فريقك بالصكة: تختار من يبدأ (أنت أو شريكك)
                    else if !d.starterOptions.isEmpty {
                        HStack(spacing: 8) {
                            ForEach(Array(d.starterOptions.enumerated()), id: \.offset) { _, o in
                                RowButton(o.text, primary: true) { act(["type": "starter", "starter": o.seat]) }
                            }
                        }
                    } else if d.phase == "playing" {
                        HStack(spacing: 8) {
                            // زر «قفلة» ثابت طول اللعب: تعلنها في دورك قبل ما تلعب الحجر اللي يسدّ (عادي أو دبل)، وما تنلغي
                            RowButton(d.myLockCall == "double" ? "قفلة دبل معلنة" : d.myLockCall == "normal" ? "قفلة معلنة" : "قفلة") {
                                if d.myLockCall != nil { Announcer.announceNow("أعلنت القفلة، العب حجرك") }
                                else if d.canLock { Sounds.shared.dominoLock(); chooseSide = nil; lockAsk = true }
                                else if !d.myTurn { Announcer.announceNow("القفلة بس في دورك") }
                                else { Announcer.announceNow(d.lockText.isEmpty ? "ما تقدر تعلن قفلة الحين" : d.lockText) }
                            }
                            // «سحب» و«جلا» ثابتين طول الصكة (ما يطلعون ويختفون مع الدور فيقفز مؤشر VoiceOver):
                            // الضغط في غير وقتها يقول ليش. «سحب» ثابت حتى لو خلص البنك (عشان ما تتحرك الأزرار)
                            RowButton("سحب من البنك", primary: true) {
                                if d.boneyard <= 0 && !d.canDraw { Announcer.announceNow("البنك فاضي") }
                                else if !d.myTurn { Announcer.announceNow("ليس دورك") }
                                else if d.canDraw { played(nil); act(["type": "draw"]) }
                                else { Announcer.announceNow("ما تحتاج تسحب، عندك قطعة تصلح") }
                            }
                            RowButton("جلا", primary: true) { if d.myTurn && d.canPass { played(nil) }; dominoJala(conn, d) }
                        }
                    }
                }
            }
            // لعبت آخر قطعة في الصف (مكانها اختفى): المؤشر للمكان اللي قبله
            .onChange(of: d.hand.count) { n in
                guard let p = playedPos else { return }
                playedPos = nil
                if p >= n && n > 0 && UIAccessibility.isVoiceOverRunning {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { slotFocus = n - 1 }
                }
            }
            // راح الدور: الاختيار المفتوح تحت ينقفل
            .onChange(of: "\(d.myTurn)|\(d.phase)") { _ in chooseSide = nil; lockAsk = false }
        }
    }
}

/// سجل الدومينو: حركات كل جولة بالترتيب، تتنقل بين الجولات (يبدأ من الجولة الحالية)
struct DominoLogView: View {
    let d: DominoView
    let close: () -> Void
    @State private var page: Int

    init(d: DominoView, close: @escaping () -> Void) {
        self.d = d; self.close = close
        _page = State(initialValue: max(d.log.count - 1, 0))
    }

    var body: some View {
        let entry = page < d.log.count ? d.log[page] : nil
        let current = page == d.log.count - 1
        Sheet(title: entry.map { "سجل الجولة \($0.hand)\(current ? " (الحالية)" : "")" } ?? "السجل", onBack: close) {
            let lines = entry?.lines ?? []
            if lines.isEmpty { Note(entry == nil ? "ما فيه حركات بعد." : "ما انلعبت حجار في هذه الجولة بعد.") }
            ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                Text(trSpoken(line)).font(.system(size: fsT(16))).foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
            }
            HStack(spacing: 8) {
                if page > 0 { MButton("الجولة السابقة") { page -= 1 } }
                if page < d.log.count - 1 { MButton("الجولة التالية") { page += 1 } }
            }
        }
    }
}

// ═════════════ الجاكارو ═════════════

private let JK_COLORS: [Color] = [Color(red: 0.83, green: 0.69, blue: 0.22), Color(red: 0.75, green: 0.22, blue: 0.17), Color(red: 0.18, green: 0.53, blue: 0.87), Color(red: 0.15, green: 0.68, blue: 0.38)]
private let JK_COLOR_NAMES = ["الذهبي", "الأحمر", "الأزرق", "الأخضر"]

/// ورقة جاكارو في مكانها من اليد: الهوية رقم المكان (مو الورقة)
private struct JackarooSlot: Identifiable {
    let id: Int
    let h: JackarooHandCard
}

/// ارتفاع بطاقة اللاعب حول لوحة الجاكارو (الصورة والاسم وعدد أحجار الأمان)
private let JK_TAG: CGFloat = 82

/// ورقة الجاكارو بصورتها الحقيقية (وجهها وإطارها من المظهر)
private extension JackarooCard { var face: Card { Card(suit: suit, rank: rank) } }

struct JackarooBoard: View {
    let v: TableView
    let j: JackarooView
    let conn: TableConnection
    let isOwner: Bool
    @State private var picked: JackarooHandCard?
    /// كل ورقة عنصر مربوط بمكانها (مثل البلوت): تلعب ورقة فيبقى المؤشر مكانه وما يقفز
    @AccessibilityFocusState private var slotFocus: Int?
    @State private var playedPos: Int?
    private func played(_ i: Int?) {
        guard UIAccessibility.isVoiceOverRunning else { return }
        Announcer.interruptNextEvents()
        if let i { playedPos = i }
    }
    /// قفلت أزرار السبعة: المؤشر يرجع لأوراقك
    private func focusHand() {
        let p = playedPos ?? 0
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { let n = (conn.view?.jackaroo ?? j).hand.count; if n > 0 { slotFocus = min(p, n - 1) } }
    }
    /// أماكن الأحجار: تفتح بسحبة من فوق لتحت
    @State private var posOpen = false
    /// قائمة أرقام السبعة فوق أوراقك: القارئ يمشي عليها بس، والأوراق ترجع له لما تتسكر
    @State private var sevenOpen = false

    private func act(_ a: JSON) { conn.send(["type": "jackaroo", "action": a]) }

    /// كل المقاسات من مساحة الشاشة بس (مو من حالة اللعب)، فما يتحرك شي وقت اللعب
    private struct Sizes {
        let w: CGFloat, burn: CGFloat, card: CGFloat, hand: CGFloat, area: CGFloat, head: CGFloat, boardW: CGFloat, boardH: CGFloat, top: CGFloat, left: CGFloat
        init(_ size: CGSize, seated: Bool) {
            w = size.width
            let h = size.height, full = size.width - 6
            burn = h < 600 ? 26 : 36
            card = min(84, max(58, (h - full - JK_TAG - burn - ButtonsBar<EmptyView>.height - 18) / 1.45))
            hand = seated ? card * 1.45 + 12 : 0
            area = max(200, h - hand - (seated ? burn + ButtonsBar<EmptyView>.height : 26))
            // اللي مقابلك في سطر واحد فوق اللوحة، وباقي الطول كله للوحة: عرض الشاشة كامل، وتطول لو فيه مكان
            head = 34
            boardH = max(160, min(size.width * 1.18, area - head))
            boardW = min(size.width, boardH)
            top = head + max(0, (area - head - boardH) / 2)
            left = (size.width - boardW) / 2
        }
    }

    var body: some View {
        GeometryReader { geo in
            let z = Sizes(geo.size, seated: v.mySeat != nil)
            VStack(spacing: 0) {
                boardArea(z).frame(width: z.w, height: z.area, alignment: .topLeading)
                    .environment(\.layoutDirection, .leftToRight).zIndex(1)
                    .accessibilityElement(children: .contain)
                if v.mySeat != nil {
                    burnLine(z).frame(width: z.w, height: z.burn)
                    hand(z).frame(width: z.w, height: z.hand, alignment: .top)
                        .accessibilityElement(children: .contain)
                    // تحت أوراقك: لوحة الأزرار (أحجار السبعة، أو اختيار الحركة) مكانها محجوز دايماً
                    ButtonsBar(wide: false) { barContent }.zIndex(2)
                }
            }
        }
        .padding(.horizontal, -16)
        // لعبت آخر ورقة في الصف (مكانها اختفى): المؤشر للمكان اللي قبله
        .onChange(of: j.hand.count) { n in
            guard let p = playedPos else { return }
            playedPos = nil
            if p >= n && n > 0 && UIAccessibility.isVoiceOverRunning {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { slotFocus = n - 1 }
            }
        }
        .onAppear {
            // للصور: أول ورقة مختارة
            if v.id == "demo-keys" { picked = j.hand.first }
            Gestures.shared.set("jackaroo") { read($0) }
        }
        .onDisappear { Gestures.shared.clear("jackaroo") }
        .sheet(isPresented: $posOpen) {
            let cur = conn.view?.jackaroo ?? j
            let me = (conn.view ?? v).mySeat
            Sheet(title: "أماكن الأحجار", onBack: { posOpen = false }) {
                ForEach(Array(jackarooPositions(cur, mySeat: me).enumerated()), id: \.offset) { _, p in
                    HStack(spacing: 8) {
                        Circle().fill(p.color < JK_COLORS.count ? JK_COLORS[p.color] : Palette.gold).frame(width: 12, height: 12)
                        Text(trSpoken("\(p.title)، \(p.color < JK_COLOR_NAMES.count ? JK_COLOR_NAMES[p.color] : "")")).bold().foregroundColor(Palette.goldSoft)
                    }
                    .accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
                    ForEach(Array(p.lines.enumerated()), id: \.offset) { _, line in
                        Text(trSpoken(line)).font(.system(size: fsT(16))).foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
        }
        // تغيرت اللعبة (راح الدور أو انلعبت): الاختيار المفتوح ينقفل
        .onChange(of: "\(j.moveSig)|\(j.myTurn)") { _ in picked = nil }
        // حركات كثيرة (تبديل الولد مع أي حجر): قائمة، وغيرها يطلع تحت في لوحة الأزرار
        .sheet(item: Binding(get: { (picked?.moves.count ?? 0) > barMoves ? picked : nil }, set: { picked = $0 })) { h in
            Sheet(title: "\(h.card.spoken(v.optComplex)): اختر الحركة", onBack: { picked = nil }) {
                ForEach(h.moves) { m in MButton(m.text, .primary) { play(h, m) } }
            }
        }
    }

    /// اللوحة واللاعبين حولها. الجهات على الشاشة: ٠ أنت تحت، ١ يسار، ٢ فوق (شريكك)، ٣ يمين
    @ViewBuilder private func boardArea(_ z: Sizes) -> some View {
        // لو اللوحة أضيق من الشاشة (جوال قصير) اللاعبين يطلعون برا عنها وما يغطونها
        let side: CGFloat = max(38, z.left - 20), edge: CGFloat = z.w - side
        ZStack(alignment: .topLeading) {
            Color.clear
            // اللوحة: للعين فقط، لمسها ما يقرأ شي (أماكن الأحجار بالإيماءات)
            ZStack {
                Canvas { ctx, size in drawJackaroo(ctx, size, j, v.mySeat ?? 0) }
                center(z.boardW * 0.12)
            }
            .frame(width: z.boardW, height: z.boardH).offset(x: z.left, y: z.top).accessibilityHidden(true)
            tag(2, x: z.w / 2, y: z.top - z.head, compact: true)
            tag(1, x: side, y: z.top - 30)
            tag(3, x: edge, y: z.top - 30)
            tag(0, x: edge, y: min(z.top + z.boardH - JK_TAG + 20, z.area - JK_TAG))
            // نافذة الفوز فوق اللوحة (ما تغيّر طول الشاشة)
            if j.phase == "over" { wonCard.frame(width: z.w, height: z.boardH).offset(y: z.top) }
        }
    }

    /// أوراق اللفة الحالية في وسط الطاولة (تنمسح مع كل لفة جديدة)
    private func center(_ w: CGFloat) -> some View {
        let cards = j.centerCards
        return ZStack {
            ForEach(Array(cards.enumerated()), id: \.offset) { i, c in
                let t = CGFloat(i) - CGFloat(cards.count - 1) / 2
                TableCard(card: c.face, width: w, height: w * 1.45, corner: 4).rotationEffect(.degrees(Double(t) * 9)).offset(x: t * w * 0.36)
            }
        }
    }

    private var wonCard: some View {
        let names = seatNames(v)
        let w = j.winnerTeam ?? 0
        let wonText = !j.teams ? (j.winner != nil && j.winner == v.mySeat ? "🎉 فزت!" : "فاز \(names[j.winner ?? 0])")
            : v.mySeat == nil ? "فاز فريق \(names[w]) و\(names[w + 2])" : w == (v.mySeat ?? 0) % 2 ? "🎉 فاز فريقك!" : "فاز الفريق الآخر"
        return VStack(spacing: 10) {
            Text(trSpoken(wonText)).font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
            if isOwner { NewMatchButton(label: "لعبة جديدة", v: v, conn: conn) }
        }
        .padding(.horizontal, 16).padding(.vertical, 12)
        .frame(maxWidth: 300)
        .background(RoundedRectangle(cornerRadius: 18).fill(Color(red: 0.04, green: 0.10, blue: 0.08).opacity(0.93)))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold, lineWidth: 1.5))
    }

    /// أكثر عدد حركات تطلع في لوحة الأزرار
    private let barMoves = 6
    private func play(_ h: JackarooHandCard, _ m: JackarooMove) {
        picked = nil; played(nil); act(["type": "play", "card": h.card.json, "move": m.move])
    }

    @ViewBuilder private var barContent: some View {
        if let k = j.seven {
            JackarooSeven(j: j, k: k, open: v.id == "demo-seven", listOpen: { sevenOpen = $0 }) { m, done in
                act(["type": "play", "card": JackarooCard(rank: "7", suit: j.pile.last?.suit ?? "").json, "move": m])
                if done { focusHand() }
            }
        } else if let h = picked, h.moves.count <= barMoves {
            JackarooMoves(title: h.ask(v.optComplex), moves: h.moves) { play(h, $0) }
        } else { Color.clear }
    }

    /// سطر محجوز دائماً فوق أوراقك: «احرق ورقة» نص يطلع لما تكون الورقة اللي تختارها بتنحرق
    /// (أحد لعب عليك ١٠، أو ما عندك لعب) ويختفي بعدها. ومعه وش المطلوب للسبعة واختيار الحركة
    private func burnLine(_ z: Sizes) -> some View {
        let ask: String? = j.seven.map { $0.moved != nil ? "اختر الحجر اللي يمشي \($0.left)" : "اختر الحجر" } ?? picked?.ask(v.optComplex)
        return ZStack {
            Text(trSpoken("أوراقك\(j.burning ? "، اختر ورقة لحرقها" : "")")).font(.system(size: fsT(1))).foregroundColor(.clear).accessibilityAddTraits(.isHeader)
            if !j.burning, let ask {
                Text(trSpoken(ask)).font(.system(size: 15, weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.7).accessibilityHidden(true)
            }
            if j.burning {
                Text(trSpoken("🔥 احرق ورقة")).font(.system(size: z.burn > 32 ? 19 : 14, weight: .bold)).foregroundColor(.white).lineLimit(1)
                    .padding(.horizontal, 24).frame(height: z.burn - 4)
                    .background(LinearGradient(colors: [Color(red: 0.91, green: 0.26, blue: 0.18), Color(red: 0.66, green: 0.11, blue: 0.06)], startPoint: .top, endPoint: .bottom), in: Capsule())
                    .overlay(Capsule().strokeBorder(Color(red: 1, green: 0.85, blue: 0.42), lineWidth: 2))
                    .accessibilityHidden(true)
            }
        }
    }

    /// أوراقك: مكانها محجوز (حتى لما تخلص آخر اللفة) فاللوحة فوقها ما تكبر وتصغر
    private func hand(_ z: Sizes) -> some View {
        let n = j.hand.count
        let step: CGFloat = n > 1 ? min(z.card + 5, (z.w - 20 - z.card) / CGFloat(n - 1)) : 0
        let slots = j.hand.enumerated().map { JackarooSlot(id: $0.offset, h: $0.element) }
        return HStack(alignment: .top, spacing: step - z.card) {
            ForEach(slots) { slot in
                // الورقة الأولى يمين بالعربي، ولو تراكبت يبان رقم كل ورقة (زاويتها اليسار)
                let rtl = I18n.shared.rtl
                let t = (CGFloat(slot.id) - CGFloat(n - 1) / 2) * (rtl ? -1 : 1)
                let last = slot.id == (rtl ? 0 : n - 1)
                handCard(slot, z.card).rotationEffect(.degrees(Double(t) * 2.5)).padding(.top, 2 + abs(t) * 2.5)
                    .environment(\.layoutDirection, .leftToRight)
                    .modifier(HandStrip(label: slot.h.card.spoken(v.optComplex), width: last ? z.card : min(step, z.card), height: z.card * 1.45 + 6, priority: Double(n - slot.id), covered: sevenOpen, focus: $slotFocus, id: slot.id, tap: { tapCard(slot) }))
                    .environment(\.layoutDirection, .leftToRight)
                    .zIndex(Double(t))
            }
        }
    }

    private func tapCard(_ slot: JackarooSlot) {
        let h = slot.h
        picked = nil
        if !j.myTurn { Announcer.announceNow("ليس دورك") }
        else if j.seven != nil { Sounds.shared.illegal() } // السبعة على الأرض: كمّلها أول
        else if j.burning { played(slot.id); act(["type": "burn", "card": h.card.json]) }
        else if h.moves.isEmpty { Sounds.shared.illegal() } // صوت «ما تنلعب» بس، بدون كلام (مثل البلوت)
        // (حركة وحدة وتاكل حجرك: تطلع لك تحت أول، ما تنلعب على طول)
        else if h.moves.count == 1, !h.moves[0].eatsOwn { played(slot.id); act(["type": "play", "card": h.card.json, "move": h.moves[0].move]) }
        // السبعة تنزل على الأرض عند الكل (بلا تراجع)، وبعدها تختار الأحجار
        else if h.card.rank == "7" { playedPos = slot.id; act(["type": "play", "card": h.card.json, "move": ["kind": "open"] as JSON]) }
        else { playedPos = slot.id; picked = h }
    }

    private func handCard(_ slot: JackarooSlot, _ w: CGFloat) -> some View {
        let h = slot.h
        let on = h.usable || j.burning
        return Button { tapCard(slot) } label: {
            TableCard(card: h.card.face, width: w, height: w * 1.45, corner: 7)
                .overlay { if j.myTurn && !on { RoundedRectangle(cornerRadius: 7).fill(Color.black.opacity(0.4)) } }
                .overlay { if on { RoundedRectangle(cornerRadius: 7).strokeBorder(Palette.gold, lineWidth: 3) } }
        }
        .buttonStyle(.plain)
    }

    /// لاعب حول اللوحة: صورته بلونه (والمؤقت فوقها وقت دوره)، واسمه، وكم حجر دخّل منطقة الأمان. مقاسه ثابت
    @ViewBuilder private func tag(_ k: Int, x: CGFloat, y: CGFloat, compact: Bool = false) -> some View {
        let o = ((v.mySeat ?? 0) + k) % 4
        if j.active.contains(o) {
            let who = o == v.mySeat ? "أنت" : seatNames(v)[o]
            let turn = j.turn == o && j.phase == "playing"
            let w: CGFloat = compact ? 150 : 76
            Group {
                if compact { HStack(spacing: 5) { face(o, turn, 26); nameTag(who, o, turn); safeText(o) }.frame(height: 34) }
                else { VStack(spacing: 1) { face(o, turn, 36); nameTag(who, o, turn); safeText(o) }.frame(height: JK_TAG, alignment: .top) }
            }
            .frame(width: w)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spokenText("\(who)\(lvlSay(v, o))، \(JK_COLOR_NAMES[o].dropFirst(2))، \(j.safeOf(o)) من 4\(turn ? "، عليه الدور" : "")"))
            .offset(x: x - w / 2, y: y)
        }
    }

    private func face(_ o: Int, _ turn: Bool, _ s: CGFloat) -> some View {
        TurnAvatar(v: v, seat: o, turn: turn, uid: v.seatUid(o), name: v.seat(o)?.username ?? "", size: s)
            .background(Circle().fill(turn ? Palette.gold.opacity(0.35) : Color.black.opacity(0.4)))
            .overlay(Circle().strokeBorder(turn ? Color.clear : JK_COLORS[o], lineWidth: 2.5))
    }

    private func nameTag(_ who: String, _ o: Int, _ turn: Bool) -> some View {
        Text(trSpoken(who)).font(.system(size: 12, weight: .bold)).foregroundColor(turn ? Color(red: 0.1, green: 0.07, blue: 0.02) : .white)
            .lineLimit(1).minimumScaleFactor(0.7)
            .padding(.horizontal, 8).padding(.vertical, 1)
            .background(turn ? Palette.gold : Color.black.opacity(0.8), in: Capsule())
            .overlay(Capsule().strokeBorder(turn ? Palette.gold : JK_COLORS[o], lineWidth: 1.5))
    }

    private func safeText(_ o: Int) -> some View {
        Text(verbatim: "\(j.safeOf(o))/4").font(.system(size: 14, weight: .heavy)).foregroundColor(JK_COLORS[o]).shadow(color: .black, radius: 2, y: 1)
    }

    /// سحب بثلاث أصابع: من اليمين لليسار = أحجار الخصم، من اليسار لليمين = أحجارك،
    /// من تحت لفوق = الدور عند مين، من فوق لتحت = قائمة أماكن الأحجار (أحجارك أولاً ثم كل لاعب)
    private func read(_ raw: SwipeDir) -> Bool {
        let dir = flipVertical(raw)
        let cur = conn.view?.jackaroo ?? j
        switch dir {
        case .left: Announcer.announceCut(cur.oppText.isEmpty ? cur.boardText : cur.oppText)
        case .right: Announcer.announceCut(cur.mineText)
        case .up: Announcer.announceCut(jackarooTurnText(conn.view ?? v, cur))
        case .down: posOpen = true
        }
        return true
    }
}

/// الدور عند مين في الجاكارو
func jackarooTurnText(_ v: TableView, _ j: JackarooView) -> String {
    let names = seatNames(v)
    if j.phase == "over" {
        let w = j.winnerTeam ?? 0
        if let me = v.mySeat { return w == me % 2 ? "انتهت اللعبة، فاز فريقك" : "انتهت اللعبة، فاز الفريق الآخر" }
        return "انتهت اللعبة، فاز فريق \(names[w]) و\(names[w + 2])"
    }
    if j.turn == v.mySeat { return j.burning ? "دورك، ما عندك لعب صالح، احرق ورقة" : "دورك" }
    return "الدور عند \(j.turn < names.count ? names[j.turn] : "")"
}

/// "أحجار فلان: 1 في البيت، 2 على المسار، باقي له…" → العنوان وسطر لكل حجر
/// (الفاصل بين الأحجار فاصلة بعدها رقم الحجر، لأن وصف المكان نفسه فيه فواصل)
private func splitMarbles(_ text: String) -> (title: String, lines: [String]) {
    guard let colon = text.range(of: ": ") else { return (text, []) }
    let title = String(text[..<colon.lowerBound])
    let body = String(text[colon.upperBound...])
    var lines: [String] = [], cur = ""
    let chars = Array(body)
    var i = 0
    while i < chars.count {
        if chars[i] == "،", i + 2 < chars.count, chars[i + 1] == " ", chars[i + 2].isNumber, !cur.isEmpty {
            lines.append("حجر \(cur)"); cur = ""; i += 2; continue
        }
        cur.append(chars[i]); i += 1
    }
    if !cur.isEmpty { lines.append("حجر \(cur)") }
    return (title, lines)
}

/// أماكن الأحجار: أحجارك أولاً (أو أحجار شريكك لو تلعب بها)، ثم باقي اللاعبين بترتيب اللعب
func jackarooPositions(_ j: JackarooView, mySeat: Int?) -> [(title: String, color: Int, lines: [String])] {
    let all = j.boardText.components(separatedBy: ". ")
    var out: [(title: String, color: Int, lines: [String])] = []
    let start = mySeat ?? 0
    if let me = mySeat {
        let m = splitMarbles(j.mineText)
        // تلعب بأحجار شريكك بعد ما خلصت أحجارك
        out.append((m.title, m.title.hasPrefix("أحجارك") || !j.teams ? me : (me + 2) % 4, m.lines))
    }
    for k in 0..<4 {
        let seat = (start + k) % 4
        guard seat != mySeat, let idx = j.active.firstIndex(of: seat), idx < all.count else { continue }
        let p = splitMarbles(all[idx])
        out.append((p.title, seat, p.lines))
    }
    return out
}

/// مفتاح الشكل: true = الجديد. لو ما عجبك، false يرجّع الشكل القديم كما كان بالضبط
/// (اللودو: أحجار مسطحة تنقل لمكانها مباشرة)
let LUDO_3D = true

/// لوحة الجاكارو الثمانية: لكل لاعب ١٩ خانة على جهته، وخانة البداية عليها حلقة بلونه.
/// أماكن خانات جهة اللاعب اللي تحت (الوحدة = المسافة بين خانتين، والمركز صفر)، وباقي الجهات بالتدوير
private let JK_HOLES: [(CGFloat, CGFloat)] = [
    (-1, 10.5), (-2, 10.5), (-2, 9.5), (-2, 8.5), (-2, 7.5), (-2, 6.5), (-2, 5.5),
    (-2.75, 4.8), (-3.45, 4.12), (-4.12, 3.45), (-4.8, 2.75),
    (-5.5, 2), (-6.5, 2), (-7.5, 2), (-8.5, 2), (-9.5, 2), (-10.5, 2), (-10.5, 1), (-10.5, 0),
]
/// مكان رقم الخانة بالنسبة لها
private func jkNum(_ i: Int) -> (CGFloat, CGFloat) {
    switch i {
    case 0: return (0, 0.86)
    case 1...6: return (-0.92, 0)
    case 7...10: return (0.62, -0.58)
    case 11: return (-0.15, 0.86) // بعيد شوي عن الخانة اللي قبلها
    case 12...16: return (0, 0.86)
    default: return (-0.86, 0)
    }
}
private let JK_LANE: [(CGFloat, CGFloat)] = [(-1, 9.9), (-1, 6.3), (-0.45, 5.65), (0.45, 5.65), (1, 6.3), (1, 9.9)]
private let JK_YARD: [(CGFloat, CGFloat)] = [(-5.35, 7.15), (-4.4, 8), (-5.35, 8.85), (-6.3, 8)]

/// تدوير ربع لفة مع عقارب الساعة على الشاشة، k مرات
private func jkRot(_ x: CGFloat, _ y: CGFloat, _ k: Int) -> (CGFloat, CGFloat) {
    var a = x, b = y
    for _ in 0..<(((k % 4) + 4) % 4) { (a, b) = (-b, a) }
    return (a, b)
}

private func drawJackaroo(_ ctx: GraphicsContext, _ size: CGSize, _ j: JackarooView, _ bottom: Int) {
    // لوحة غير الحجم المعتاد (١٩ خانة لكل لاعب): الرسم الدائري القديم
    guard j.segment == JK_HOLES.count else { drawJackarooRound(ctx, size, j, bottom); return }
    // اللوحة أطول من عرضها لو الشاشة تسمح: المسافات بالطول أوسع، والخانات والأحجار دوائر دايماً
    let u = size.width / 24.7, uy = size.height / 24.7
    let mid = CGPoint(x: size.width / 2, y: size.height / 2)
    func at(_ p: (CGFloat, CGFloat), _ k: Int = 0) -> CGPoint { let (x, y) = jkRot(p.0, p.1, k); return CGPoint(x: mid.x + x * u, y: mid.y + y * uy) }
    func rk(_ seat: Int) -> Int { (seat - bottom + 4) % 4 }
    func dot(_ p: CGPoint, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: p.x - r, y: p.y - r, width: r * 2, height: r * 2)) }
    // ألوان اللوحة (من المظهر): وجهها، وإطارها، وعمق الخانات، والخطوط والأرقام
    let c = Look.jk
    let line = c[6]
    func diag(_ a: Color, _ b: Color) -> GraphicsContext.Shading { .linearGradient(Gradient(colors: [a, b]), startPoint: .zero, endPoint: CGPoint(x: size.width, y: size.height)) }
    func octagon(_ r: CGFloat) -> Path {
        var path = Path()
        let rr = r / CGFloat(cos(Double.pi / 8))
        for i in 0..<8 {
            let a = (22.5 + 45 * Double(i)) * Double.pi / 180
            let q = CGPoint(x: mid.x + rr * u * CGFloat(cos(a)), y: mid.y + rr * uy * CGFloat(sin(a)))
            if i == 0 { path.move(to: q) } else { path.addLine(to: q) }
        }
        path.closeSubpath()
        return path
    }
    ctx.fill(octagon(12.35), with: diag(c[2], c[3]))
    ctx.stroke(octagon(12.18), with: .color(.black.opacity(0.33)), lineWidth: u * 0.08)
    let face = octagon(12.02)
    ctx.fill(face, with: diag(c[0], c[1]))
    // عروق الخشب
    var grain = ctx
    grain.clip(to: face)
    for i in 0..<26 {
        let y = CGFloat(i) * size.height / 25, W = size.width
        let d1 = CGFloat((i * 37) % 13 - 6) * u * 0.07, d2 = CGFloat((i * 23) % 15 - 7) * u * 0.07, d3 = CGFloat((i * 11) % 9 - 4) * u * 0.07
        var g = Path()
        g.move(to: CGPoint(x: 0, y: y))
        g.addCurve(to: CGPoint(x: W, y: y + d3), control1: CGPoint(x: W * 0.3, y: y + d1), control2: CGPoint(x: W * 0.6, y: y - d2))
        grain.stroke(g, with: .color(line.opacity(0.12)), lineWidth: u * (0.07 + CGFloat(i % 3) * 0.04))
    }
    ctx.stroke(face, with: .color(.black.opacity(0.53)), lineWidth: u * 0.12)
    // خانة محفورة: ظل غامق من فوق، وقاعها أفتح تحت، وحافة تلمع من تحت
    func drawHole(_ p: CGPoint) {
        let r = 0.45 * u
        ctx.fill(dot(CGPoint(x: p.x, y: p.y + u * 0.07), r * 1.08), with: .color(.white.opacity(0.38)))
        ctx.fill(dot(p, r), with: .linearGradient(Gradient(colors: [c[4], c[5]]), startPoint: CGPoint(x: p.x, y: p.y - r), endPoint: CGPoint(x: p.x, y: p.y + r)))
        ctx.fill(dot(p, r), with: .radialGradient(Gradient(stops: [.init(color: .clear, location: 0), .init(color: .clear, location: 0.62), .init(color: .black.opacity(0.7), location: 1)]),
                                                  center: CGPoint(x: p.x, y: p.y + r * 0.22), startRadius: 0, endRadius: r * 1.22))
    }
    func marble(_ color: Color, _ p: CGPoint) {
        let r = 0.56 * u, q = CGPoint(x: p.x, y: p.y - u * 0.06)
        ctx.fill(Path(ellipseIn: CGRect(x: p.x - r, y: p.y + r * 0.25, width: r * 2, height: r * 1.05)), with: .color(.black.opacity(0.47)))
        ctx.fill(dot(q, r), with: .radialGradient(Gradient(stops: [.init(color: .white, location: 0), .init(color: color, location: 0.3), .init(color: .black, location: 1)]),
                                                  center: CGPoint(x: q.x - r * 0.3, y: q.y - r * 0.4), startRadius: 0, endRadius: r * 1.75))
    }
    // جهة كل لاعب: الخانات وأرقامها (رقم ثابت للجميع، نفس الرقم في الإعلانات)، والبيت ومنطقة الأمان
    for seat in 0...3 {
        let k = rk(seat)
        let active = j.active.contains(seat)
        for (i, h) in JK_HOLES.enumerated() {
            let p = at(h, k)
            // القاعدة (خانة النزول): الخانة الثانية من جهة اللاعب، بعد مدخل منطقة الأمان
            if i == 1 && active {
                ctx.stroke(dot(p, 0.62 * u), with: .color(.black.opacity(0.6)), lineWidth: u * 0.3)
                ctx.stroke(dot(p, 0.62 * u), with: .color(JK_COLORS[seat]), lineWidth: u * 0.18)
            }
            drawHole(p)
            let d = jkNum(i)
            ctx.draw(Text(trSpoken("\(seat * j.segment + i == 0 ? j.segment * 4 : seat * j.segment + i)")).font(.system(size: u * (i == 0 || i > 16 ? 0.58 : 0.64), weight: .bold)).foregroundColor(line), at: at((h.0 + d.0, h.1 + d.1), k))
        }
        if !active { continue }
        var lane = Path()
        for (i, q) in JK_LANE.enumerated() { if i == 0 { lane.move(to: at(q, k)) } else { lane.addLine(to: at(q, k)) } }
        ctx.stroke(lane, with: .color(.black.opacity(0.6)), style: StrokeStyle(lineWidth: u * 0.36, lineCap: .round, lineJoin: .round))
        ctx.stroke(lane, with: .color(JK_COLORS[seat]), style: StrokeStyle(lineWidth: u * 0.22, lineCap: .round, lineJoin: .round))
        for i in 0..<4 { drawHole(at((0, 9.5 - CGFloat(i)), k)); drawHole(at(JK_YARD[i], k)) }
    }
    // الوسط: حلقة ذهبية وسهم لجهة صاحب الدور
    let gold = Color(red: 0.89, green: 0.75, blue: 0.38)
    if j.phase == "playing" {
        let k = rk(j.turn)
        var arrow = Path()
        arrow.move(to: at((-1.4, 3), k)); arrow.addLine(to: at((1.4, 3), k)); arrow.addLine(to: at((0, 4.8), k)); arrow.closeSubpath()
        ctx.fill(arrow, with: .color(gold))
    }
    ctx.fill(dot(mid, 3.4 * u), with: .color(c[1]))
    ctx.stroke(dot(mid, 3.4 * u), with: .color(gold), lineWidth: u * 0.24)
    ctx.stroke(dot(mid, 2.9 * u), with: .color(line.opacity(0.5)), style: StrokeStyle(lineWidth: u * 0.07, dash: [u * 0.4, u * 0.33]))
    // الأحجار
    for o in j.active where o < j.marbles.count {
        for (i, m) in j.marbles[o].enumerated() {
            switch m.zone {
            case "track": marble(JK_COLORS[o], at(JK_HOLES[m.pos % j.segment], rk(m.pos / j.segment)))
            case "safe": marble(JK_COLORS[o], at((0, 9.5 - CGFloat(min(max(m.pos, 0), 3))), rk(o)))
            default: marble(JK_COLORS[o], at(JK_YARD[i % 4], rk(o)))
            }
        }
    }
}

/// الرسم الدائري القديم (للوحة بعدد خانات مختلف)
private func drawJackarooRound(_ ctx: GraphicsContext, _ size: CGSize, _ j: JackarooView, _ bottom: Int) {
    let k = min(size.width, size.height) / 320
    let L = j.segment * 4
    let c: CGFloat = 160, R: CGFloat = 130
    func start(_ o: Int) -> Int { o * j.segment + 1 }
    let base = start(bottom)
    func at(_ pos: CGFloat, _ r: CGFloat = R) -> CGPoint {
        let a = Double.pi / 2 + 2 * Double.pi * Double(pos - CGFloat(base)) / Double(L)
        return CGPoint(x: (c + r * CGFloat(cos(a))) * k, y: (c + r * CGFloat(sin(a))) * k)
    }
    func dot(_ p: CGPoint, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: p.x - r, y: p.y - r, width: r * 2, height: r * 2)) }
    ctx.fill(dot(CGPoint(x: c * k, y: c * k), (R + 30) * k), with: .color(Color(red: 0.04, green: 0.14, blue: 0.11)))
    ctx.stroke(dot(CGPoint(x: c * k, y: c * k), (R + 30) * k), with: .color(Palette.gold.opacity(0.2)), lineWidth: 1)
    for p in 0..<L {
        let owner = (0...3).first { start($0) == p && j.active.contains($0) }
        ctx.fill(dot(at(CGFloat(p)), (owner != nil ? 6 : 3.5) * k), with: .color(owner.map { JK_COLORS[$0] } ?? Color.white.opacity(0.2)))
        // رقم الخانة (ثابت للجميع، نفس الرقم اللي ينقال في الإعلان) داخل الدائرة جنب كل نقطة
        ctx.draw(Text(trSpoken("\(p == 0 ? L : p)")).font(.system(size: 6.5 * k, weight: .semibold)).foregroundColor(Color.white.opacity(0.75)), at: at(CGFloat(p), R - 12))
    }
    for o in j.active {
        for s in 0..<4 { ctx.stroke(dot(at(CGFloat(start(o) - 1), R - 16 - CGFloat(s) * 14), 5 * k), with: .color(JK_COLORS[o]), lineWidth: 1.5 * k) }
        let row = o < j.marbles.count ? j.marbles[o] : []
        for (i, m) in row.enumerated() {
            let p: CGPoint
            switch m.zone {
            case "track": p = at(CGFloat(m.pos))
            case "safe": p = at(CGFloat(start(o) - 1), R - 16 - CGFloat(m.pos) * 14)
            default: p = at(CGFloat(start(o)) + 3 + CGFloat(i) * 1.6, R + 18)
            }
            ctx.fill(dot(p, 7 * k), with: .color(JK_COLORS[o].opacity(m.zone == "home" ? 0.55 : 1)))
            ctx.stroke(dot(p, 7 * k), with: .color(Color.black.opacity(0.67)), lineWidth: 1.5 * k)
        }
    }
}

// ═════════════ لودو ═════════════

// ترتيب الألوان مع ترتيب اللعب: أحمر ← أزرق ← أصفر ← أخضر (الفرق: أحمر+أصفر ضد أزرق+أخضر)
private let LUDO_COLORS: [Color] = [Color(red: 0.85, green: 0.27, blue: 0.23), Color(red: 0.18, green: 0.5, blue: 0.85), Color(red: 0.9, green: 0.71, blue: 0.13), Color(red: 0.18, green: 0.65, blue: 0.38)]
private let LUDO_COLOR_NAMES = ["الأحمر", "الأزرق", "الأصفر", "الأخضر"]

struct LudoBoard: View {
    let v: TableView
    let l: LudoView
    let conn: TableConnection
    let isOwner: Bool
    /// آخر رمية لكل لاعب (نرد صغير جنب اسمه)، نتذكرها من الحالات اللي توصل
    @State private var rolls: [Int: Int] = [:]
    @State private var rollTicks: [Int: Int] = [:]
    @State private var prevPhase: String?
    @State private var prevRollSeq = 0
    @State private var prevTurn: Int?
    @State private var prevLast: String?
    /// السجل: يفتح بسحبة إصبعين من فوق لتحت (بدون زر)
    @State private var logOpen = false
    /// قارئ الشاشة شغّال: يبقى كل شي زي ما هو (الإيماءة وأزرار الاختيار)
    @Environment(\.accessibilityVoiceOverEnabled) private var reader
    /// الرقم اللي اختاره (لما يكون عنده أكثر من رقم، مثل ستة وثلاثة): الحجر اللي يلمسه يمشي فيه
    @State private var pickedDie: Int?
    /// حركة الأحجار: الحجر يقفز خانة خانة لين يوصل (نفس توقيت نقرات الخطوات)، والمأكول يطير لبيته
    @State private var hops: [String: LudoHop] = [:]
    /// آخر حركة حرّكناها على الشاشة، والمرحلة اللي قبلها (عشان نعرف هل الرمية والحركة جو مع بعض)
    @State private var seenSig: String?
    @State private var seenPhase: String?

    private func act(_ a: JSON) { conn.send(["type": "ludo", "action": a]) }

    /// حالة جديدة من السيرفر: لو فيها حركة حجر جديدة نحسب طريقه من الحركة نفسها (من وين لوين).
    /// كل القيم من k (الحالة الجديدة) — فالحركة على الشاشة دايماً هي نفس حركة السيرفر ونفس عدد نقرات الصوت.
    private func animate(_ k: LudoAnimKey) {
        let wasPhase = seenPhase
        seenPhase = k.phase
        guard k.lastSig != seenSig else { return }
        seenSig = k.lastSig
        guard LUDO_3D, k.index >= 0 else { return }
        let now = Date().timeIntervalSince1970
        hops = hops.filter { $0.value.end > now }
        // رمى وتحرك بنفس اللحظة: الحجر يبدأ بعد صوت النرد (نفس توقيت نقرات الخطوات)
        let delay = wasPhase != "move" ? 0.6 : 0
        let o = k.owner, i = k.index
        let h = k.from == -1
            ? LudoHop(path: [ludoCell(o, i, -1), ludoCell(o, i, k.to)], startAt: now + delay, step: Sounds.stepGap)
            : LudoHop(path: (k.from...max(k.from, k.to)).map { ludoCell(o, i, $0) }, startAt: now + delay, step: Sounds.stepGap)
        hops["\(o)-\(i)"] = h
        // المأكول: يبقى مكانه لين يوصله اللي أكله، وبعدها يطير لبيته
        for c in k.captured where c.count == 2 {
            hops["\(c[0])-\(c[1])"] = LudoHop(path: [ludoCell(o, i, k.to), ludoCell(c[0], c[1], -1)], startAt: h.end, step: 0.52)
        }
    }

    /// وصلت الحركة والطريق لسا ما انحسب (إطار واحد): نرسم الحجر في مكانه القديم بدل ما يطلع في مكان الوصول ويرجع
    private var shownLudo: LudoView {
        guard LUDO_3D, seenSig != nil, l.lastSig != seenSig, l.lastIndex >= 0, l.lastOwner < l.tokens.count, l.lastIndex < l.tokens[l.lastOwner].count else { return l }
        var t = l.tokens
        t[l.lastOwner][l.lastIndex] = l.lastFrom
        return l.withTokens(t)
    }

    /// النرد اللي يطلع جنب اللاعب: آخر رمية من السيرفر مباشرة (تتحدث على طول لكل اللاعبين)، وإلا آخر رمية محفوظة له
    private func shownRoll(_ o: Int) -> Int? {
        if l.rollSeq > 0, l.rolledSeat == o, let r = l.rolledValue { return r }
        return rolls[o]
    }

    /// لمس حجر على اللوحة: يتحرك بالرقم المختار (أو أول رقم يقدر يمشيه)
    private func tapBoard(_ at: CGPoint, _ size: CGSize) {
        guard l.myTurn, l.phase == "move", !l.options.isEmpty else { return }
        let U = min(size.width, size.height) / 15
        let movable = Set(l.options.map(\.token))
        let hits = ludoTokenPoints(size, l, v.mySeat ?? 0)
            .filter { $0.owner == l.movableOwner && movable.contains($0.index) }
            .map { (t: $0, d: hypot($0.point.x - at.x, $0.point.y - at.y)) }
            .filter { $0.d < U * 0.9 }
            .sorted { $0.d < $1.d }
        guard let hit = hits.first?.t else { return }
        let opts = l.options.filter { $0.token == hit.index }
        let o = opts.first { $0.die == pickedDie } ?? opts.first!
        pickedDie = nil
        act(["type": "move", "token": o.token, "die": o.die])
    }

    /// زاوية لون اللاعب بعد تدوير اللوحة: (فوق؟، يسار؟)
    private func corner(_ o: Int, _ mySeat: Int?) -> (top: Bool, left: Bool) {
        let turns = (3 - (mySeat ?? 0) + 4) % 4
        var p: (CGFloat, CGFloat) = (YARDS[o].0 + 2.5, YARDS[o].1 + 2.5)
        for _ in 0..<turns { p = (p.1, 14 - p.0) }
        return (p.0 < 7, p.1 < 7)
    }

    /// عند كل لون: صورة اللاعب الدائرية واسمه، وجنبها النرد بآخر رقم رماه (يتدحرج أول ما يرمي)
    @ViewBuilder private func label(_ o: Int, names: [String], mySeat: Int?, partner: Int) -> some View {
        let n = o < names.count ? names[o] : ""
        let turn = l.turn == o && l.phase != "over"
        let dice = myDice(o, mySeat: mySeat)
        // الفردي: مركزه لو خلّص (الأول، الثاني…)، والأخير ينكتب لما تخلص المباراة
        let place: Int? = l.teams ? nil : l.finishedOrder.firstIndex(of: o)
        let placeText = place.map { "، المركز \($0 < LUDO_PLACES.count ? LUDO_PLACES[$0] : "\($0 + 1)")" } ?? ""
        // الصورة على اليسار والنرد على يمينها (لكل اللاعبين)
        HStack(alignment: .top, spacing: 8) {
            VStack(spacing: 2) {
                // علامة الدور (الساعة والحلقة الذهبية) على الصورة أول ما يجي دوره، قبل ما يرمي. نفس المقاس
                TurnAvatar(v: v, seat: o, turn: turn, uid: v.seatUid(o), name: n, size: 50)
                    .overlay(Circle().stroke(turn ? Color.clear : LUDO_COLORS[o], lineWidth: 3))
                    // المركز فوق الصورة (ما ياخذ مكان ولا يحرك النرد): الأول ذهبي، والأخير أحمر
                    .overlay {
                        if let p = place {
                            let last = l.phase == "over" && p == l.finishedOrder.count - 1
                            VStack(spacing: 0) {
                                Text(verbatim: last ? "😞" : p == 0 ? "🏆" : "🏅").font(.system(size: fsT(16)))
                                Text(trSpoken(p < LUDO_PLACES.count ? LUDO_PLACES[p] : "\(p + 1)")).font(.system(size: fsT(12), weight: .heavy)).lineLimit(1).minimumScaleFactor(0.6)
                                    .foregroundColor(last ? Color(red: 1, green: 0.54, blue: 0.5) : p == 0 ? Palette.gold : Palette.goldSoft)
                            }
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .background(Circle().fill(Color.black.opacity(0.6)))
                        }
                    }
                HStack(spacing: 3) {
                    Text(trSpoken("\(n)\(o == mySeat ? " (أنت)" : l.teams && o == partner ? " (شريكك)" : "")"))
                        .font(.system(size: fsT(13), weight: turn ? .bold : .regular)).foregroundColor(Palette.text).lineLimit(1)
                        .padding(.horizontal, 6).padding(.vertical, 1)
                        .background(Color.black.opacity(0.4)).clipShape(RoundedRectangle(cornerRadius: 8))
                }
                Text(trSpoken("وصل \(l.home(o))/4")).font(.system(size: fsT(11))).foregroundColor(Palette.textDim)
            }
            dice
        }
        .accessibilityElement(children: .ignore)
        // وصف ثابت (ما يتغير مع كل رمية أو دور): لو تغيّر والمؤشر عليه، VoiceOver يعيد قراءته ويغطي
        // على إعلان اللاعب اللي بعدك. الرميات والدور تنسمع بالإعلانات والإيماءات
        .accessibilityLabel(spokenText("\(o == mySeat ? "أنت" : n)\(lvlSay(v, o))\(l.teams && o == partner ? "، شريكك" : "")، \(LUDO_COLOR_NAMES[o])، وصل \(l.home(o)) من 4\(placeText)"))
        // النرد نفسه زر الرمي: مع VoiceOver الضغط مرتين على اسمك يرمي النرد (ثابت دائماً، وفي غير وقته يقول ليش)
        .accessibilityAddTraits(o == mySeat ? .isButton : [])
        .accessibilityHint(tr(o == mySeat ? "اضغط مرتين لرمي النرد" : ""))
        .accessibilityAction {
            guard o == mySeat else { return }
            if l.canRoll { Announcer.interruptNextEvents(); act(["type": "roll"]) }
            else { Announcer.announceNow(l.myTurn ? "اختر الحجر أولاً" : "ليس دورك") }
        }
    }

    /// رميات هالدور (للي عليه الدور بس)
    private func turnPool(_ o: Int) -> [Int] { l.turn == o && l.phase != "over" ? l.pool : [] }

    /// النرد على يمين الصورة: الكبير تضغطه وترمي، وتحته نرد صغير لكل رقم جاك في هالدور (اللي تلعبه يختفي).
    /// لك (بدون قارئ الشاشة) ولو عندك أكثر من رقم: تضغط النرد الصغير وتختار الرقم اللي تلعبه، ثم تلمس الحجر
    @ViewBuilder private func myDice(_ o: Int, mySeat: Int?) -> some View {
        let mine = o == mySeat && !reader
        let canTap = mine && l.canRoll
        let pool = turnPool(o)
        let selectable = mine && l.myTurn && l.phase == "move" && Set(pool).count > 1
        let usable = Set(l.options.map(\.die))
        let chosen = pickedDie.flatMap { usable.contains($0) ? $0 : nil } ?? l.options.first?.die
        VStack(spacing: 4) {
            DiceView(value: canTap && l.pool.isEmpty ? nil : shownRoll(o), color: LUDO_COLORS[o], size: canTap ? 46 : 40)
                .rotationEffect(.degrees(Double(l.rollSeq > 0 ? (l.rolledSeat == o ? l.rollSeq : 0) : (rollTicks[o] ?? 0)) * 360))
                .animation(.easeOut(duration: 0.45), value: l.rollSeq > 0 ? (l.rolledSeat == o ? l.rollSeq : 0) : (rollTicks[o] ?? 0))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(canTap ? Palette.gold : .clear, lineWidth: 3).padding(-3))
                .shadow(color: canTap ? Palette.gold.opacity(0.8) : .clear, radius: canTap ? 8 : 0)
                .onTapGesture { if canTap { act(["type": "roll"]) } }
                // النرد الكبير بمقاس ثابت (لما يجي دورك يكبر داخل نفس المكان)
                .frame(width: 56, height: 56)
            // النرد الصغير: مكانه محجوز دائماً (يطلع ويختفي والشاشة ما تتحرك)
            ZStack {
                HStack(spacing: 4) {
                    ForEach(Array(pool.enumerated()), id: \.offset) { _, d in
                        DiceView(value: d, color: LUDO_COLORS[o], size: selectable ? 26 : 20)
                            .padding(1)
                            .overlay(RoundedRectangle(cornerRadius: 6).stroke(selectable && chosen == d ? Palette.gold : .clear, lineWidth: 2.5))
                            .opacity(!selectable || usable.contains(d) ? 1 : 0.4)
                            .onTapGesture { if selectable && usable.contains(d) { pickedDie = d } }
                    }
                }
            }
            .frame(height: 32)
        }
    }

    /// نافذة فوق اللوحة: الفوز (ولعبة جديدة للمالك)، أو اختيار الحجر لقارئ الشاشة
    @ViewBuilder private func ludoPopup(names: [String], mySeat: Int?) -> some View {
        let shape = RoundedRectangle(cornerRadius: 18)
        if l.phase == "over" {
            let w = l.winner ?? 0
            let won = l.winner != nil && mySeat != nil && (l.teams ? l.winner == mySeat! % 2 : l.winner == mySeat)
            VStack(spacing: 10) {
                Text(trSpoken(won ? "🎉 فزت!" : l.teams ? "فاز فريق \(names[w]) و\(names[(w + 2) % 4])" : "فاز \(w < names.count ? names[w] : "")"))
                    .font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
                if isOwner { NewMatchButton(label: "لعبة جديدة", v: v, conn: conn) }
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .frame(maxWidth: 300)
            .background(shape.fill(Color(red: 0.04, green: 0.10, blue: 0.08).opacity(0.93)))
            .overlay(shape.stroke(Palette.gold, lineWidth: 1.5))
        }
    }

    @ViewBuilder private func cornerRow(top: Bool, names: [String], mySeat: Int?, partner: Int) -> some View {
        let here = l.seats.filter { corner($0, mySeat).top == top }
        if !here.isEmpty {
            HStack {
                if let o = here.first(where: { corner($0, mySeat).left }) { label(o, names: names, mySeat: mySeat, partner: partner) }
                Spacer(minLength: 4)
                if let o = here.first(where: { !corner($0, mySeat).left }) { label(o, names: names, mySeat: mySeat, partner: partner) }
            }
            .environment(\.layoutDirection, .leftToRight)
            .frame(maxWidth: 360)
            .frame(maxWidth: .infinity)
        }
    }

    /// رمية جديدة: نحدّث نرد صاحبها ونزيد عدّاده فيتدحرج
    private func noteRoll() {
        // السيرفر الجديد يرسل آخر رمية مع عدّادها: النرد الجديد يطلع على طول ويحل محل القديم
        if l.rollSeq > 0 {
            if l.rollSeq != prevRollSeq, let s = l.rolledSeat, let r = l.rolledValue {
                rolls[s] = r
                if prevRollSeq != 0 { rollTicks[s, default: 0] += 1 }
            }
            prevRollSeq = l.rollSeq
            prevPhase = l.phase; prevTurn = l.turn; prevLast = l.lastSig
            return
        }
        if l.phase == "move", let d = l.dice, prevPhase != "move" || prevTurn != l.turn {
            rolls[l.turn] = d; rollTicks[l.turn, default: 0] += 1
        } else if let s = l.lastSeat, let r = l.lastRoll, l.lastSig != prevLast, prevPhase != "move", prevPhase != nil {
            rolls[s] = r; rollTicks[s, default: 0] += 1
        } else if let s = l.lastSeat, let r = l.lastRoll, rolls[s] == nil { rolls[s] = r }
        prevPhase = l.phase; prevTurn = l.turn; prevLast = l.lastSig
    }

    var body: some View {
        let names = seatNames(v)
        let mySeat = v.mySeat
        let partner = mySeat == nil ? -1 : (mySeat! + 2) % 4
        VStack(spacing: 10) {
            // اسم كل لاعب عند زاوية لونه في اللوحة، وجنبه نرد بآخر رقم جاه
            cornerRow(top: true, names: names, mySeat: mySeat, partner: partner)
            // اللوحة: للعين فقط، لمسها ما يقرأ شي (أماكن الأحجار بالإيماءات)
            TimelineView(.animation(paused: hops.isEmpty)) { tl in
                Canvas { ctx, size in
                    // قبل ما تنحسب طريق الحجر: نرسمه في مكانه القديم (بدل ما يقفز للنهاية ويرجع = ذبذبة)
                    drawLudo(ctx, size, shownLudo, mySeat ?? 0, l.myTurn && l.phase == "move" ? l.options.map { (l.movableOwner, $0.token) } : [],
                             hops: hops, now: tl.date.timeIntervalSince1970)
                }
            }
            .onChange(of: l.animKey) { k in animate(k) }
            .onAppear { seenSig = l.lastSig; seenPhase = l.phase }
            // بعد ما توصل كل الأحجار: نوقف التحديث المستمر للرسم
            .task(id: hops.values.map(\.end).max() ?? 0) {
                guard let end = hops.values.map(\.end).max() else { return }
                let wait = end - Date().timeIntervalSince1970 + 0.05
                if wait > 0 { try? await Task.sleep(nanoseconds: UInt64(wait * 1_000_000_000)) }
                if Task.isCancelled { return }
                let now = Date().timeIntervalSince1970
                hops = hops.filter { $0.value.end > now }
            }
            .aspectRatio(1, contentMode: .fit).frame(maxWidth: ludoSide(readerRoom: v.mySeat != nil))
            // بدون قارئ الشاشة: تلمس الحجر اللي تبيه ويتحرك
            .overlay(GeometryReader { geo in
                Color.clear.contentShape(Rectangle())
                    .gesture(SpatialTapGesture().onEnded { e in if !reader { tapBoard(e.location, geo.size) } })
            })
            .frame(maxWidth: .infinity)
            .accessibilityHidden(true)
            // فوق اللوحة (نافذة منبثقة): الفوز، واختيارات قارئ الشاشة — ما تغيّر طول الشاشة ولا تحركها
            .overlay { ludoPopup(names: names, mySeat: mySeat) }
            cornerRow(top: false, names: names, mySeat: mySeat, partner: partner)
            // اختيارات VoiceOver عائمة فوق الميكروفون (في شاشة الطاولة): ما تاخذ مكان ولا تحرك الطاولة
        }
        .onAppear { Gestures.shared.set("ludo") { read($0) }; noteRoll() }
        .onDisappear { Gestures.shared.clear("ludo") }
        // task(id:) تاخذ الحالة الجديدة نفسها (onChange تقرأ اللي قبلها، فيتأخر النرد رمية)
        .task(id: l.moveSig) { noteRoll() }
        .sheet(isPresented: $logOpen) {
            let cur = conn.view?.ludo ?? l
            // قائمة فيها كل لاعب وأحجاره في أي خانة، تتنقل فيها
            Sheet(title: "أماكن الأحجار", onBack: { logOpen = false }) {
                ForEach(Array(cur.positions.enumerated()), id: \.offset) { _, p in
                    HStack(spacing: 8) {
                        Circle().fill(p.color < LUDO_COLORS.count ? LUDO_COLORS[p.color] : Palette.gold).frame(width: 12, height: 12)
                        Text(trSpoken("\(p.name)، \(p.color < LUDO_COLOR_NAMES.count ? LUDO_COLOR_NAMES[p.color] : "")")).bold().foregroundColor(Palette.goldSoft)
                    }
                    .accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
                    ForEach(Array(p.tokens.enumerated()), id: \.offset) { _, line in
                        Text(trSpoken(line)).font(.system(size: fsT(16))).foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
        }
    }

    /// سحب بثلاث أصابع: من فوق لتحت = أماكن الأحجار، من تحت لفوق = الدور عند مين،
    /// من اليمين لليسار = آخر رمية نرد، من اليسار لليمين = ترمي النرد مباشرة
    private func read(_ raw: SwipeDir) -> Bool {
        let dir = flipVertical(raw)
        let cur = conn.view?.ludo ?? l
        switch dir {
        case .down: logOpen = true
        case .up: Announcer.announceCut(cur.turnText)
        case .left: Announcer.announceCut(cur.diceText)
        case .right:
            if cur.canRoll { Announcer.interruptNextEvents(); act(["type": "roll"]) }
            else { Announcer.announceNow(cur.myTurn ? "اختر الحجر أولاً" : cur.turnText) }
        }
        return true
    }
}

/// النرد: نقاط للعين، والرقم يُعلن صوتياً
private struct DiceView: View {
    let value: Int?
    let color: Color
    var size: CGFloat = 54
    var body: some View {
        let spots: [Int: [Int]] = [1: [4], 2: [0, 8], 3: [0, 4, 8], 4: [0, 2, 6, 8], 5: [0, 2, 4, 6, 8], 6: [0, 2, 3, 5, 6, 8]]
        let look = Look.diceColors
        Canvas { ctx, size in
            let rect = Path(roundedRect: CGRect(origin: .zero, size: size).insetBy(dx: 1.5, dy: 1.5), cornerRadius: size.width * 0.19)
            ctx.fill(rect, with: .color(look[0]))
            ctx.stroke(rect, with: .color(color), lineWidth: max(1.5, size.width * 0.055))
            for i in value.flatMap({ spots[$0] }) ?? [] {
                let x = (CGFloat(i % 3) + 0.5) / 3 * size.width, y = (CGFloat(i / 3) + 0.5) / 3 * size.height
                let r = size.width * 0.08
                ctx.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)), with: .color(look[1]))
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

// رسم اللوحة (15×15) — نفس خانات النسخة السابقة
private typealias Cell = (CGFloat, CGFloat)
private let TRACK_CELLS: [Cell] = {
    var c: [Cell] = []
    for x in [1, 2, 3, 4, 5] { c.append((6, CGFloat(x))) }
    for x in [5, 4, 3, 2, 1, 0] { c.append((CGFloat(x), 6)) }
    c.append((0, 7))
    for x in [0, 1, 2, 3, 4, 5] { c.append((CGFloat(x), 8)) }
    for x in [9, 10, 11, 12, 13, 14] { c.append((6, CGFloat(x))) }
    c.append((7, 14))
    for x in [14, 13, 12, 11, 10, 9] { c.append((8, CGFloat(x))) }
    for x in [9, 10, 11, 12, 13, 14] { c.append((CGFloat(x), 8)) }
    c.append((14, 7))
    for x in [14, 13, 12, 11, 10, 9] { c.append((CGFloat(x), 6)) }
    for x in [5, 4, 3, 2, 1, 0] { c.append((8, CGFloat(x))) }
    c.append((7, 0)); c.append((6, 0))
    return c
}()
private let HOME_CELLS: [[Cell]] = [
    [1, 2, 3, 4, 5].map { (7, CGFloat($0)) },
    [1, 2, 3, 4, 5].map { (CGFloat($0), 7) },
    [13, 12, 11, 10, 9].map { (7, CGFloat($0)) },
    [13, 12, 11, 10, 9].map { (CGFloat($0), 7) },
]
private let YARDS: [Cell] = [(0, 0), (0, 9), (9, 9), (9, 0)]
// أحجار البيت الأربعة متقاربة في وسط البيت
private let YARD_SPOTS: [Cell] = [(2.5, 2.5), (2.5, 3.5), (3.5, 2.5), (3.5, 3.5)]
private let CENTER_SPOT: [Cell] = [(7, 6.25), (6.25, 7), (7, 7.75), (7.75, 7)]

/// خانة الحجر (قبل تدوير اللوحة) حسب تقدّمه: البيت، المسار، ممر المنزل، المنزل
private func ludoCell(_ o: Int, _ i: Int, _ p: Int) -> Cell {
    if p == -1 { return (YARDS[o].0 + YARD_SPOTS[i].0 - 0.5, YARDS[o].1 + YARD_SPOTS[i].1 - 0.5) }
    // في المنزل: كل حجر له مكانه الثابت بالترتيب على طرف مثلث لونه (ما تتكدس فوق بعض)
    if p == LudoView.FINISH {
        let c = CENTER_SPOT[o], dx = c.0 - 7, dy = c.1 - 7, len = max(0.01, hypot(dx, dy))
        let k = (CGFloat(i) - 1.5) * 0.42
        return (c.0 - dy / len * k, c.1 + dx / len * k)
    }
    // ممر المنزل 6 خانات: الخمس الملوّنة، والسادسة عند حافة الوسط
    if p > LudoView.LAST_TRACK && p - LudoView.LAST_TRACK - 1 < 5 { return HOME_CELLS[o][p - LudoView.LAST_TRACK - 1] }
    if p > LudoView.LAST_TRACK { return ((HOME_CELLS[o][4].0 + CENTER_SPOT[o].0) / 2, (HOME_CELLS[o][4].1 + CENTER_SPOT[o].1) / 2) }
    return TRACK_CELLS[LudoView.absPos(o, p)]
}

/// حجر يتحرك: الخانات اللي يمر عليها (أولها مكانه القديم)، ومتى يبدأ، ووقت كل قفزة
private struct LudoHop {
    let path: [Cell]
    let startAt: Double
    let step: Double
    var end: Double { startAt + Double(path.count - 1) * step }
}

/// مكان كل حجر على اللوحة (نفس حساب الرسم، مع إزاحة الأحجار المتكدسة)
private func ludoTokenPoints(_ size: CGSize, _ l: LudoView, _ bottom: Int) -> [(owner: Int, index: Int, point: CGPoint)] {
    let U = min(size.width, size.height) / 15
    let turns = (3 - bottom + 4) % 4
    func rot(_ cell: Cell) -> Cell { var p = cell; for _ in 0..<turns { p = (p.1, 14 - p.0) }; return p }
    func xy(_ cell: Cell) -> CGPoint { let (r, c) = rot(cell); return CGPoint(x: c * U + U / 2, y: r * U + U / 2) }
    var out: [(owner: Int, index: Int, point: CGPoint)] = []
    var seen: [String: Int] = [:]
    for o in l.seats {
        let row = o < l.tokens.count ? l.tokens[o] : []
        for (i, p) in row.enumerated() {
            let pt = xy(ludoCell(o, i, p))
            // البيت والمنزل: كل حجر له مكانه الثابت (ما يتكدس)
            if p == -1 || p == LudoView.FINISH { out.append((o, i, pt)); continue }
            let key = "\(Int(pt.x)),\(Int(pt.y))"
            let n = seen[key] ?? 0
            seen[key] = n + 1
            out.append((o, i, CGPoint(x: pt.x + CGFloat(n) * U * 0.18, y: pt.y - CGFloat(n) * U * 0.18)))
        }
    }
    return out
}

private func drawLudo(_ ctx: GraphicsContext, _ size: CGSize, _ l: LudoView, _ bottom: Int, _ movable: [(Int, Int)], hops: [String: LudoHop] = [:], now: Double = 0) {
    let U = min(size.width, size.height) / 15
    // ندير اللوحة حتى يكون بيت صاحب الجهاز أسفل اليسار
    let turns = (3 - bottom + 4) % 4
    func rot(_ cell: Cell) -> Cell { var p = cell; for _ in 0..<turns { p = (p.1, 14 - p.0) }; return p }
    func xy(_ cell: Cell) -> CGPoint { let (r, c) = rot(cell); return CGPoint(x: c * U + U / 2, y: r * U + U / 2) }
    func circle(_ p: CGPoint, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: p.x - r, y: p.y - r, width: r * 2, height: r * 2)) }
    let paper = Color(red: 0.97, green: 0.95, blue: 0.89)
    ctx.fill(Path(roundedRect: CGRect(origin: .zero, size: CGSize(width: 15 * U, height: 15 * U)), cornerRadius: U * 0.6), with: .color(Color(red: 0.04, green: 0.14, blue: 0.11)))
    for (o, y) in YARDS.enumerated() {
        let a = rot(y), b = rot((y.0 + 5, y.1 + 5))
        let x0 = min(a.1, b.1) * U, y0 = min(a.0, b.0) * U
        ctx.fill(Path(roundedRect: CGRect(x: x0 + 1, y: y0 + 1, width: 6 * U - 2, height: 6 * U - 2), cornerRadius: U * 0.45),
                 with: .color(LUDO_COLORS[o].opacity(l.seats.contains(o) ? 0.9 : 0.25)))
        // داخل البيت بنفس لون الجهة: تدرج من فاتح لغامق مع حفر غامقة لأماكن الحجار
        let on = l.seats.contains(o)
        let inner = Path(roundedRect: CGRect(x: x0 + U, y: y0 + U, width: 4 * U, height: 4 * U), cornerRadius: U * 0.35)
        ctx.fill(inner, with: .color(LUDO_COLORS[o].opacity(on ? 1 : 0.3)))
        ctx.fill(inner, with: .linearGradient(Gradient(colors: [Color.white.opacity(0.32), Color.clear, Color.black.opacity(0.32)]),
                                              startPoint: CGPoint(x: x0 + U, y: y0 + U), endPoint: CGPoint(x: x0 + 5 * U, y: y0 + 5 * U)))
        for (sr, sc) in YARD_SPOTS {
            let q = xy((y.0 + sr - 0.5, y.1 + sc - 0.5))
            ctx.fill(circle(q, U * 0.42), with: .color(Color.black.opacity(on ? 0.30 : 0.15)))
            ctx.stroke(circle(CGPoint(x: q.x, y: q.y - U * 0.05), U * 0.42), with: .color(Color.black.opacity(0.18)), lineWidth: U * 0.06)
            ctx.stroke(circle(q, U * 0.42), with: .color(Color.white.opacity(0.22)), lineWidth: U * 0.04)
        }
    }
    for (i, cell) in TRACK_CELLS.enumerated() {
        let p = xy(cell)
        let start = LudoView.STARTS.firstIndex(of: i)
        let r = CGRect(x: p.x - U / 2 + 0.5, y: p.y - U / 2 + 0.5, width: U - 1, height: U - 1)
        ctx.fill(Path(r), with: .color(start.map { LUDO_COLORS[$0] } ?? paper))
        ctx.stroke(Path(r), with: .color(Color(red: 0.05, green: 0.17, blue: 0.13).opacity(0.33)), lineWidth: 1)
        if LudoView.SAFE.contains(i) && start == nil { ctx.fill(starPath(p, U * 0.32), with: .color(Color(red: 0.05, green: 0.17, blue: 0.13).opacity(0.6))) }
        // رقم الخانة ثابت للجميع من 1 إلى 52 (نفس الأرقام اللي ينطقها الإعلان لكل اللاعبين)
        let num = i + 1
        ctx.draw(Text(trSpoken("\(num)")).font(.system(size: U * 0.42, weight: .semibold))
            .foregroundColor(start != nil ? .white : Color(red: 0.05, green: 0.17, blue: 0.13).opacity(0.8)), at: p)
    }
    for (o, cells) in HOME_CELLS.enumerated() {
        for cell in cells { let p = xy(cell); ctx.fill(Path(CGRect(x: p.x - U / 2 + 0.5, y: p.y - U / 2 + 0.5, width: U - 1, height: U - 1)), with: .color(LUDO_COLORS[o])) }
    }
    // الوسط: أربعة مثلثات، كل مثلث بلون صاحبه جهة ممره
    let c0 = xy((6, 6)), c2 = xy((8, 8))
    let L = min(c0.x, c2.x) - U / 2, T = min(c0.y, c2.y) - U / 2, R = L + 3 * U, B = T + 3 * U
    let M = CGPoint(x: (L + R) / 2, y: (T + B) / 2)
    for o in 0...3 {
        let e = xy(HOME_CELLS[o][4])
        let pts: [CGPoint] = e.x < L ? [CGPoint(x: L, y: T), CGPoint(x: L, y: B)] : e.x > R ? [CGPoint(x: R, y: T), CGPoint(x: R, y: B)]
            : e.y < T ? [CGPoint(x: L, y: T), CGPoint(x: R, y: T)] : [CGPoint(x: L, y: B), CGPoint(x: R, y: B)]
        var path = Path(); path.move(to: pts[0]); path.addLine(to: pts[1]); path.addLine(to: M); path.closeSubpath()
        ctx.fill(path, with: .color(LUDO_COLORS[o]))
    }
    // الأحجار (أكثر من حجر في خانة: تُزاح قليلاً). نرسم الواقفة أول، والمتحركة فوقها
    var seen: [String: Int] = [:]
    var flying: [(Int, CGPoint, CGFloat)] = []
    for o in l.seats {
        let row = o < l.tokens.count ? l.tokens[o] : []
        for (i, p) in row.enumerated() {
            if let hop = hops["\(o)-\(i)"], now < hop.end, hop.path.count > 1 {
                // بين خانتين: ينتقل بنعومة ويرتفع في نص القفزة
                let t = min(max((now - hop.startAt) / hop.step, 0), Double(hop.path.count - 1))
                let k = min(Int(t), hop.path.count - 2)
                let f = CGFloat(t - Double(k))
                // سرعة ثابتة بين الخانات (بدون وقفة عند كل خانة)، والقفزة فوق بس
                let e = hop.path.count == 2 ? f * f * (3 - 2 * f) : f
                let a = xy(hop.path[k]), b = xy(hop.path[k + 1])
                let lift = t <= 0 ? 0 : CGFloat(sin(Double.pi * Double(f))) * (hop.path.count == 2 && hop.step > 0.4 ? 1.6 : 1)
                flying.append((o, CGPoint(x: a.x + (b.x - a.x) * e, y: a.y + (b.y - a.y) * e), lift))
                continue
            }
            let pt = xy(ludoCell(o, i, p))
            let key = "\(Int(pt.x)),\(Int(pt.y))"
            // البيت والمنزل: كل حجر له مكانه الثابت (ما يتكدس)
            let n = p == -1 || p == LudoView.FINISH ? 0 : (seen[key] ?? 0)
            if p != -1 && p != LudoView.FINISH { seen[key] = n + 1 }
            let q = CGPoint(x: pt.x + CGFloat(n) * U * 0.18, y: pt.y - CGFloat(n) * U * 0.18)
            if movable.contains(where: { $0.0 == o && $0.1 == i }) { ctx.stroke(circle(q, U * 0.5), with: .color(Palette.gold), lineWidth: U * 0.14) }
            if LUDO_3D {
                drawPawn(ctx, LUDO_COLORS[o], q, p == LudoView.FINISH ? U * 0.25 : U * 0.36, 0, U)
                // الحجر داخل البيت: دائرة بيضاء صغيرة في وسطه للتمييز
                if p == -1 { ctx.fill(circle(CGPoint(x: q.x, y: q.y - U * 0.36 * 0.30), U * 0.11), with: .color(.white)) }
            } else {
                // الشكل القديم: دائرة مسطحة بإطار ونقطة بيضاء
                let r = p == LudoView.FINISH ? U * 0.23 : U * 0.36
                ctx.fill(circle(q, r), with: .color(LUDO_COLORS[o]))
                ctx.stroke(circle(q, r), with: .color(Color(red: 0.05, green: 0.17, blue: 0.13)), lineWidth: U * 0.09)
                if p != LudoView.FINISH { ctx.fill(circle(q, U * 0.14), with: .color(Color.white.opacity(0.67))) }
            }
        }
    }
    for (o, q, lift) in flying { drawPawn(ctx, LUDO_COLORS[o], q, U * 0.36, lift, U) }
}

/// حجر بشكل مجسّم: ظل على الأرض، قاعدة أغمق، ورأس كروي بلمعة.
/// lift (٠ إلى ١): وهو يقفز يرتفع ويكبر شوي، وظله يصغر ويخف
private func drawPawn(_ ctx: GraphicsContext, _ color: Color, _ q: CGPoint, _ r: CGFloat, _ lift: CGFloat, _ U: CGFloat) {
    let sh = 1 - min(max(lift, 0), 1.6) * 0.25
    ctx.fill(Path(ellipseIn: CGRect(x: q.x - r * 0.95 * sh, y: q.y + r * 0.2, width: r * 1.9 * sh, height: r * 0.75 * sh)), with: .color(.black.opacity(0.35 * sh)))
    let s = r * (1 + lift * 0.14)
    let c = CGPoint(x: q.x, y: q.y - lift * U * 0.42 - s * 0.12)
    // القاعدة
    let base = Path(ellipseIn: CGRect(x: c.x - s * 0.95, y: c.y + s * 0.05, width: s * 1.9, height: s * 0.9))
    ctx.fill(base, with: .color(color))
    ctx.fill(base, with: .linearGradient(Gradient(colors: [.clear, .black.opacity(0.55)]), startPoint: CGPoint(x: c.x, y: c.y), endPoint: CGPoint(x: c.x, y: c.y + s * 0.95)))
    // الرأس الكروي
    let hc = CGPoint(x: c.x, y: c.y - s * 0.18), hl = CGPoint(x: c.x - s * 0.3, y: c.y - s * 0.38)
    let head = Path(ellipseIn: CGRect(x: hc.x - s * 0.78, y: hc.y - s * 0.78, width: s * 1.56, height: s * 1.56))
    ctx.fill(head, with: .color(color))
    ctx.fill(head, with: .radialGradient(Gradient(colors: [.white.opacity(0.55), .clear]), center: hl, startRadius: 0, endRadius: s * 0.75))
    ctx.fill(head, with: .radialGradient(Gradient(colors: [.clear, .black.opacity(0.5)]), center: hl, startRadius: s * 0.45, endRadius: s * 1.4))
    ctx.stroke(head, with: .color(.black.opacity(0.33)), lineWidth: U * 0.035)
    // لمعة
    ctx.fill(Path(ellipseIn: CGRect(x: c.x - s * 0.45, y: c.y - s * 0.65, width: s * 0.34, height: s * 0.34)), with: .color(.white.opacity(0.75)))
}

private func starPath(_ c: CGPoint, _ r: CGFloat) -> Path {
    var p = Path()
    for k in 0..<10 {
        let rr = k % 2 == 0 ? r : r * 0.45
        let a = -Double.pi / 2 + Double(k) * Double.pi / 5
        let pt = CGPoint(x: c.x + rr * CGFloat(cos(a)), y: c.y + rr * CGFloat(sin(a)))
        if k == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
    }
    p.closeSubpath()
    return p
}

// ═════════════ الأصوات والإعلانات ═════════════

/// أصوات الدومينو والجاكارو واللودو ونص "دورك" (حتى والتطبيق في الخلفية)
final class OtherGameSounds {
    private var sig: String?
    private var wasMyTurn = false
    private var lastPrompt: String?
    private var phase: String?
    private var deal: Int?
    private var ludoLast: String?
    private var ludoTurn: Int?
    /// اللودو الفردي: كم واحد خلّص (عشان صوت الفوز لكل واحد يخلّص، والخسارة للأخير)
    private var ludoDone: Int?
    /// القفلة المعلنة الحين (مقعد ونوع): صوت عادي أو دبل لكل اللاعبين أول ما تنعلن
    private var lockSig: String?

    func update(_ v: TableView) {
        let d = v.domino, j = v.jackaroo, l = v.ludo
        guard let newSig = d?.moveSig ?? j?.moveSig ?? l?.moveSig else {
            sig = nil; wasMyTurn = false; lastPrompt = nil; phase = nil; deal = nil; ludoLast = nil; ludoTurn = nil; return
        }
        let first = sig == nil
        let changed = sig != newSig
        sig = newSig
        let s = Sounds.shared
        // الدومينو: أحد أعلن قفلة (عادي أو دبل) — الباقين يسمعون «قفلة» ثم نوعها، واللي ضغطها سمع صوته وقت الاختيار
        if let d {
            let ls: String? = d.lockCallSeat >= 0 ? "\(d.lockCallSeat)|\(d.lockCallDouble)" : nil
            if let ls, ls != lockSig, !first, !s.consumeLocal("lock") { s.dominoLockCall(d.lockCallDouble) }
            lockSig = ls
        }
        if changed {
            if let d {
                // الدومينو: صوت خلط القطع مع كل توزيع، وطقة القطعة لما تنلعب أو تنسحب
                if (first && d.line.isEmpty && d.phase == "playing") || (phase != nil && phase != "playing" && d.phase == "playing") { s.dominoShuffle() }
                else if !first && d.lastKind == "draw" { s.dominoDraw() }
                else if !first && d.lastKind == "play" {
                    // لعبت قطعتك (لعب فوري): صوتها طلع وقت الضغط
                    if !s.consumeLocal("domino") { s.dominoTile() }
                }
                else if !first && d.lastKind == "pass" { s.dominoPass() }
                // لاعب بقت معه قطعة وحدة: صوت التنبيه بعد طقة القطعة
                if !first && d.lastKind == "play" && d.phase == "playing" && d.lastSeat >= 0 && d.lastSeat < d.handCounts.count && d.handCounts[d.lastSeat] == 1 { s.dominoLast(at: 0.25) }
                // انتهت الصكة (أو المباراة): بعد طقة آخر قطعة
                // قفلة غشيم: صوتها الخاص بدل صوت نهاية الصكة
                if !first && phase == "playing" && (d.phase == "handOver" || d.phase == "matchOver") { if d.handKind == "ghashim" { s.dominoGhashim(at: 0.4) } else { s.dominoEnd(at: 0.5) } }
            } else if let j {
                // الجاكارو: توزيع الورق، وصوت الورقة، ونقرة لكل خطوة يمشيها الحجر
                if (first && !j.hasMove) || (!first && deal != nil && deal != j.dealNo) { s.deal(newHand: true) }
                if !first && j.hasMove {
                    // ورقتك (لعب فوري): صوتها طلع وقت الضغط
                    // (تكملة السبعة: ما فيها ورقة جديدة)
                    if !s.consumeLocal("jackaroo") && !j.lastRest { s.jackarooCard() }
                    let steps = j.lastSteps
                    // رجوع ٤ وتبديل حجرين: صوتهم الخاص بدل نقرات الخطوات
                    switch j.lastKind {
                    case "back": s.jackarooBack(at: 0.25)
                    case "swap": s.jackarooSwap(at: 0.25)
                    default: if steps > 0 { s.marbleSteps(steps, at: 0.25) }
                    }
                    let arrive = 0.25 + Double(min(max(steps, 1), 13)) * Sounds.stepGap
                    // أكل حجر: بعد ما يوصل الحجر
                    if j.captures > 0 { s.capture(at: arrive) }
                    // دخل حجر منطقة الأمان (المنزل)
                    if j.enteredSafe > 0 { s.jackarooHome(at: arrive + (j.captures > 0 ? 0.5 : 0)) }
                }
            } else if let l, !first {
                // لودو: صوت النرد مع كل رمية، ونقرة لكل خطوة يمشيها الحجر
                let newTurnRoll = l.phase == "move" && (phase != "move" || ludoTurn != l.turn)
                let moveChanged = l.lastSig != ludoLast && l.lastSig != "null"
                let rolledNow = newTurnRoll || (moveChanged && phase != "move")
                if rolledNow { s.dice() }
                if moveChanged && l.moved {
                    let at = rolledNow && !newTurnRoll ? 0.6 : 0
                    // النقرة مع نزول الحجر على كل خانة (مو مع بداية القفزة)
                    s.steps(l.lastSteps, at: at + Sounds.stepGap)
                    // أكل حجر: بعد ما يوصل الحجر
                    if l.captures > 0 { s.capture(at: at + Double(min(max(l.lastSteps, 1), 13)) * Sounds.stepGap) }
                    // وصل الحجر المنزل
                    if l.finished { s.ludoHome(at: at + Double(min(max(l.lastSteps, 1), 13)) * Sounds.stepGap) }
                }
            }
        }
        // نهاية المباراة: المشاهد يسمع صوت الفوز
        if changed && !first, v.mySeat == nil {
            let ended = (d.map { phase != "matchOver" && $0.phase == "matchOver" } ?? false) || (j.map { phase == "playing" && $0.phase == "over" } ?? false)
                || (l.map { phase != "over" && $0.phase == "over" } ?? false)
            if ended { s.after(1.4) { s.matchEnd(won: true) } }
        }
        // نهاية المباراة: صوت الفوز أو الخسارة (نفس البلوت) — للاعب الجالس
        if changed && !first, let me = v.mySeat {
            var won: Bool?
            if let d, phase != "matchOver", d.phase == "matchOver", d.mySide >= 0 { won = d.scores.firstIndex(of: d.scores.max() ?? 0) == d.mySide }
            else if let j, phase == "playing", j.phase == "over" { won = j.teams ? j.winnerTeam == me % 2 : j.winner == me }
            // الفرق: الفريق الفائز. الفردي: كل واحد يخلّص يسمع صوت الفوز، والأخير بس يسمع الخسارة
            else if let l, l.teams, phase != "over", l.phase == "over" { won = l.winner == me % 2 }
            else if let l, !l.teams, let done = ludoDone, l.finishedOrder.count > done, l.finishedOrder.dropFirst(done).contains(me) {
                won = !(l.phase == "over" && l.finishedOrder.last == me)
            }
            if let won { s.after(1.4) { s.matchEnd(won: won) } }
        }
        phase = d?.phase ?? j?.phase ?? l?.phase
        deal = j?.dealNo
        ludoLast = l?.lastSig
        ludoTurn = l?.turn
        ludoDone = l?.finishedOrder.count
        let myTurn = d?.myTurn ?? j?.myTurn ?? l?.myTurn ?? false
        let prompt = d?.prompt ?? j?.prompt ?? l?.prompt ?? ""
        if myTurn && !wasMyTurn { s.turn(soft: Announcer.readerOn) }
        // نص الدور (مع الطرفين في الدومينو، أو "اختر الحجر" في لودو): مرة لكل تغيّر
        if myTurn && !prompt.isEmpty && changed && (prompt != lastPrompt || !wasMyTurn) { Announcer.announceGame(prompt) }
        lastPrompt = myTurn ? prompt : nil
        wasMyTurn = myTurn
    }
}

/// قارئ الشاشة في اللودو: اختيار الحجر (والرقم) في النص بين اللاعبين اللي تحت، جنب نردك.
/// مقاسه ثابت ومحجوز دائماً وVoiceOver شغّال: ما يطول الصفحة ولا يصغّر اللوحة، والشاشة ما تتحرك.
/// عائمة فوق سطر الميكروفون (تحت اسمك وصورتك): ما لها طول في الصفحة، فالطاولة ما تتحرك
struct LudoFloatingChoices: View {
    let v: TableView
    let l: LudoView
    let conn: TableConnection
    @Environment(\.accessibilityVoiceOverEnabled) private var reader

    var body: some View {
        if reader && v.mySeat != nil && l.phase != "over" {
            LudoReaderChoices(l: l, conn: conn)
                .padding(.horizontal, 8).padding(.vertical, 4)
                .background(RoundedRectangle(cornerRadius: 14).fill(Color(red: 0.043, green: 0.102, blue: 0.078).opacity(0.93)))
                .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold, lineWidth: 1.5))
                .padding(.bottom, 6)
        }
    }
}

struct LudoReaderChoices: View {
    let l: LudoView
    let conn: TableConnection
    @State private var pickedDie: Int?
    @Environment(\.accessibilityVoiceOverEnabled) private var reader

    private func act(_ a: JSON) { conn.send(["type": "ludo", "action": a]) }

    var body: some View {
        if reader { choices }
    }

    private var choices: some View {
        let playing = l.myTurn && l.phase == "move"
        let dice = playing ? l.options.reduce(into: [Int]()) { if !$0.contains($1.die) { $0.append($1.die) } } : []
        let die = pickedDie.flatMap { dice.contains($0) ? $0 : nil } ?? dice.first
        // الأحجار الأربعة ثابتة طول اللعب (ما تطلع وتختفي مع الدور فيقفز مؤشر VoiceOver):
        // اللي يتحرك يقول وين بيروح، والباقي يقول ليش ما يتحرك
        let opts = playing ? l.options.filter { $0.die == die } : []
        return VStack(spacing: 4) {
            if l.phase != "over" {
                // أكثر من رقم (مثل ستة وستة وأربعة): تختار الرقم اللي تلعبه أول، وبعدين الحجر. مكانه محجوز دائماً
                HStack(spacing: 4) {
                    if dice.count > 1 {
                        ForEach(dice, id: \.self) { d in
                            SmallButton(die == d ? "✓\(d)" : "\(d)", primary: die == d, label: "بالـ\(d)\(die == d ? "، محدد" : "")", compact: true) { pickedDie = d }
                                .frame(width: 46)
                        }
                    }
                }.frame(height: 36)
                // الأحجار الأربعة جنب بعض في سطر واحد
                Group {
                    HStack(spacing: 6) {
                        ForEach(0..<4, id: \.self) { t in
                            let o = opts.first { $0.token == t }
                            SmallButton("\(t + 1)", primary: o != nil, label: o?.text ?? "حجر \(t + 1)", compact: true) {
                                if let o { pickedDie = nil; Announcer.interruptNextEvents(); act(["type": "move", "token": o.token, "die": o.die]) }
                                else if !l.myTurn { Announcer.announceNow("ليس دورك") }
                                else if l.canRoll { Announcer.announceNow("ارمِ النرد أولاً") }
                                else { Announcer.announceNow("هالحجر ما يتحرك") }
                            }
                            .frame(width: 56)
                        }
                    }
                }
            }
        }
        // سطرين بمكان ثابت فوق الميكروفون: الأرقام فوق، والأحجار تحتها
        .frame(height: 84, alignment: .top)
        .environment(\.layoutDirection, I18n.direction)
    }
}

/// مراكز اللودو الفردي
let LUDO_PLACES = ["الأول", "الثاني", "الثالث", "الرابع"]
