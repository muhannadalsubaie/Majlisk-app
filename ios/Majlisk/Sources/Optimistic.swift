import Foundation

/// اللعب الفوري: لما تلعب ورقة أو قطعة تطلع من يدك على طول (والبلوت تنحط في الأرض) مع صوتها،
/// بدون انتظار رد الخادم. الخادم يتأكد بعدها: لو قبلها توصل حالته وتكمّل، ولو رفضها ترجع الورقة ليدك.
///
/// يرجع دالة تطبّق الحركة على أي حالة (nil لو الحركة ما تنطبق عليها: انلعبت فعلاً أو ما عادت مسموحة).
/// nil من البداية لو هالحركة ما لها لعب فوري (المزايدة، النرد، ...).
enum Optimistic {
    typealias Patch = (TableView) -> TableView?

    static func patch(_ view: TableView, _ msg: JSON) -> Patch? {
        // الشطرنج: القطعة تمشي وقت الضغط
        if msg.str("type") == "cards" { return (msg["action"] as? JSON).flatMap { chess(view, $0) } }
        guard let seat = view.mySeat, let action = msg["action"] as? JSON, action.str("type") == "play" else { return nil }
        let minus = { (counts: [Int]) in counts.enumerated().map { $0.offset == seat ? max(0, $0.element - 1) : $0.element } }
        let f: Patch
        switch msg.str("type") {
        case "action":
            guard let c = action.obj("card") else { return nil }
            let card = Card(suit: c.str("suit"), rank: c.str("rank"))
            f = { v in
                guard var g = v.game, g.phase == "playing", g.myHand.contains(card), g.actions.legal.contains(card), g.trick.count < 4 else { return nil }
                var out = v
                g.myHand.removeAll { $0 == card }
                g.trick.append(PlayedCard(seat: seat, card: card))
                g.handCounts = minus(g.handCounts)
                g.actions.legal = []
                g.actions.canSawa = false
                out.game = g
                return out
            }
            // صوتها يطلع من مقارنة الحالات: الحالة الفورية فيها الورقة في الأرض
            return f(view) == nil ? nil : f
        case "domino":
            guard let t = action.obj("tile") else { return nil }
            let tile = Tile(t)
            f = { v in
                guard var d = v.domino, d.myTurn, d.hand.contains(where: { $0.tile == tile && $0.legal }) else { return nil }
                var out = v
                d.hand.removeAll { $0.tile == tile }
                d.handCounts = minus(d.handCounts)
                d.myTurn = false; d.canDraw = false; d.canPass = false; d.prompt = ""
                out.domino = d
                return out
            }
            guard f(view) != nil else { return nil }
            Sounds.shared.dominoTile(); Sounds.shared.markLocal("domino")
            return f
        case "jackaroo":
            guard let c = action.obj("card") else { return nil }
            let card = JackarooCard(rank: c.str("rank"), suit: c.str("suit"))
            let move = action.obj("move"), sevenDown = view.jackaroo?.seven != nil, second = view.jackaroo?.seven?.moved != nil
            f = { v in
                // حجر من السبعة اللي على الأرض: تبقى أزرار اللي يكمل، وإلا تتسكر على طول
                if sevenDown {
                    guard var j = v.jackaroo, let k = j.seven, (k.moved != nil) == second else { return nil }
                    j.seven = k.after(move); j.myTurn = false; j.prompt = ""
                    var out = v
                    out.jackaroo = j
                    return out
                }
                guard var j = v.jackaroo, j.myTurn, let i = j.hand.firstIndex(where: { $0.card == card && $0.usable }) else { return nil }
                var out = v
                // السبعة نزلت: أزرار الأحجار تطلع على طول
                j.seven = move?.str("kind") == "open" ? SevenRest(left: 7, moved: nil, options: j.hand[i].moves) : nil
                j.pile.append(card)
                j.hand.remove(at: i)
                j.handCounts = minus(j.handCounts)
                j.myTurn = false; j.prompt = ""
                out.jackaroo = j
                return out
            }
            guard f(view) != nil else { return nil }
            if !sevenDown { Sounds.shared.jackarooCard() }
            Sounds.shared.markLocal("jackaroo")
            return f
        default:
            return nil
        }
    }

    /// الحركة زرها «m:…»: ننفذها على اللوحة (مع التبييت والأخذ بالتجاوز والترقية)، والخادم يأكدها ويرسل الكش والساعة
    private static func chess(_ view: TableView, _ action: JSON) -> Patch? {
        let id = action.str("id")
        guard view.mySeat != nil, action.str("op") == "button", id.hasPrefix("m:") else { return nil }
        let f: Patch = { v in
            guard var c = v.cards, c.myTurn, let ch = c.chess, let me = ch.color, let m = ch.moves.first(where: { $0.id == id }) else { return nil }
            let next = ch.after(m)
            let status = c.scores[safe: 1 - me].map { "دور \($0.0)" } ?? ""
            c.myTurn = false; c.prompt = ""; c.status = status; c.readUp = status
            c.scores = c.scores.enumerated().map { i, s in (s.0, i < 2 ? next.taken[1 - i].reduce(0) { $0 + (ChessView.value[$1] ?? 0) } : s.1) }
            c.seats = c.seats.enumerated().map { i, s in CardsView.Seat(seat: s.seat, name: s.name, count: s.count, note: s.note, turn: i == 1 - me) }
            c.buttons = c.buttons.filter { $0.id != "drawYes" && $0.id != "drawNo" }
            c.chess = next
            var out = v
            out.cards = c
            // ساعتك توقف وساعة الخصم تمشي (والخادم يصححها لما يرد)
            if v.chessSide == me, v.chessLeft.count == 2 {
                let now = Date()
                out.chessLeft[me] = max(0, v.chessLeft[me] - now.timeIntervalSince(v.chessAt))
                out.chessSide = 1 - me
                out.chessAt = now
            }
            return out
        }
        guard f(view) != nil, let ch = view.cards?.chess, let m = ch.moves.first(where: { $0.id == id }) else { return nil }
        // نفس صوت الخادم لهالحركة (ولما يوصل رده ما نعيده)
        let sound = ch.isCastle(m) ? "ch-castle" : m.promo != nil ? "ch-promote" : ch.isCapture(m) ? "ch-capture" : "ch-move"
        Sounds.shared.cardsFx([sound], won: nil)
        Sounds.shared.markLocal("chess")
        return f
    }
}
