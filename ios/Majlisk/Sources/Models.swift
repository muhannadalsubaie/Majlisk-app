import Foundation

/// أسماء الأوراق كما في الخادم (shared/baloot/cards.ts)
let SUITS = ["S", "H", "C", "D"]
let SUIT_NAMES = ["S": "سبيت", "H": "هاص", "C": "شريا", "D": "ديمن"]
let SUIT_SYMBOLS = ["S": "♠", "H": "♥", "C": "♣", "D": "♦"]
let RANK_NAMES = ["A": "أكة", "K": "شايب", "Q": "بنت", "J": "ولد", "10": "10", "9": "9", "8": "8", "7": "7"]
private let RANK_ORDER = ["A", "K", "Q", "J", "10", "9", "8", "7"]

struct Card: Hashable {
    let suit: String
    let rank: String
    var label: String { "\(RANK_NAMES[rank] ?? rank) \(SUIT_NAMES[suit] ?? suit)" }
    var image: String { "\(suit)\(rank)" }
    var json: JSON { ["suit": suit, "rank": rank] }
    init(suit: String, rank: String) { self.suit = suit; self.rank = rank }
    init?(_ o: JSON?) {
        guard let o, let s = o["suit"] as? String, let r = o["rank"] as? String else { return nil }
        suit = s; rank = r
    }
}

/// ترتيب اليد: حسب اللون ثم الرتبة
/// ترتيب يدك من اليمين لليسار: هاص، شريا، ديمن، سبيت (اللي ما معك منه يُتخطّى)،
/// وفي كل لون الأكبر يمين ثم الأصغر. الأوراق تُرسم من اليسار لليمين، فنرجعها مقلوبة.
private let HAND_SUITS_LTR = ["S", "D", "C", "H"]
func sortHand(_ hand: [Card]) -> [Card] {
    hand.sorted { a, b in
        let sa = HAND_SUITS_LTR.firstIndex(of: a.suit) ?? 0, sb = HAND_SUITS_LTR.firstIndex(of: b.suit) ?? 0
        if sa != sb { return sa < sb }
        return (RANK_ORDER.firstIndex(of: a.rank) ?? 0) > (RANK_ORDER.firstIndex(of: b.rank) ?? 0)
    }
}

/// مزايدة: نحتفظ بالكائن كما أرسله الخادم لنعيده كما هو
struct Bid: Identifiable {
    let type: String
    let suit: String?
    let raw: JSON
    var id: String { label }
    var label: String {
        switch type {
        case "pass": return "بس"
        case "sun": return "صن"
        case "ashkal": return "أشكل"
        case "secondHokm": return "حكم ثاني"
        case "qablak": return "قبلك"
        case "confirmHokm": return "تأكيد الحكم"
        case "double": return "دبل"
        case "hokm": return "حكم \(SUIT_NAMES[suit ?? ""] ?? "") \(SUIT_SYMBOLS[suit ?? ""] ?? "")"
        default: return type
        }
    }
}

func teamOf(_ seat: Int) -> Int { seat % 2 }

struct SeatInfo: Equatable { let username: String; let isBot: Bool; let away: Bool }
struct Person: Equatable { let uid: String; let username: String }
struct VoiceMember: Equatable {
    let uid: String; let username: String; let sessionId: String; let muted: Bool; let mic: Bool; let blocked: Bool
    /// قائمة المحادثة الصوتية (من الحالة كاملة، أو من رسالة «voice» الخفيفة)
    static func list(_ a: [JSON]) -> [VoiceMember] {
        a.map { VoiceMember(uid: $0.str("uid"), username: $0.str("username"), sessionId: $0.str("sessionId"), muted: $0.bool("muted"), mic: $0.bool("mic"), blocked: $0.bool("blocked")) }
    }
}
struct PlayedCard: Equatable { let seat: Int; let card: Card }
struct Contract: Equatable { let mode: String; let trump: String?; let buyer: Int; let qabaTo: Int; var qablak = false }
struct Doubling: Equatable {
    let level: Int; let gahwa: Bool; let locked: Bool
    /** مين يقرر الدبل الحين: لاعب واحد، أو فريق (إلا اللي قال بس)، وما فيه أحد وقت اختيار مقفل/مفتوح */
    var awaitingSeat: Int? = nil, awaitingTeam: Int? = nil, passed: [Int] = [], lockPending: Int? = nil
    /// أول من دبّل (الثري والقهوة من المشتري، والفور من المدبّل)
    var doubler: Int? = nil
    var deciders: [Int] {
        if lockPending != nil { return [] }
        if let s = awaitingSeat { return [s] }
        guard let t = awaitingTeam else { return [] }
        return [t, t + 2].filter { !passed.contains($0) }
    }
    /** اسم الخيار: دبل، ثري، فور، قهوة */
    var label: String { ["دبل", "دبل", "ثري", "فور", "قهوة"][min(max(level, 1), 4)] }
}
struct Declared: Equatable { let seat: Int; let kinds: [String]; let cards: [String]?; let cancelled: Bool; var faces: [Card] = [] }
struct LastHand: Equatable { let points: [Int]; let kaboot: Int? }

struct GameActions {
    let bids: [Bid]
    let doubleLabel: String?
    let canPassDouble: Bool
    let chooseLock: Bool
    var legal: [Card]
    /// سوا: دورك تبدأ الأكلة وكل أوراقك مضمونة تاكل
    var canSawa = false
    /// «ورق»: الزر يطلع، وwaraqDecision = دورك تختار بس أو ورق (بعد الشراء)
    var canWaraq = false
    var waraqDecision = false
    /// إعلان المشروع (يدوي): دورك في اللفة الأولى ومعك مشروع ما أعلنته
    var canProject = false
    /// القيد والقطع: أنواع المشروع اللي تقدر تعلنها، وفرش أوراق مشروعك، واللي تقدر تسجّل عليهم
    var declareKinds: [String] = []
    var canShowProject = false
    /// إعلان بلوت يدوي (مع إعلان المشاريع يدوي): قبل ما تلعب الورقة الثانية
    var canBaloot = false
    var qaidTargets: [Int] = []
}

/// القيد الحر: لاعب يسجّل على لاعب. الأكلات والأوراق الباقية تجي للمسجّل بس
struct QaidPick { let seat: Int; let target: Int; let deadline: Date; let tricks: [[PlayedCard]]?; let hands: [[Card]]?; var total: Double = 15 }
/// القيد الحر: نتيجة التسجيلة قدام الكل
struct QaidShown { let correct: Bool; let by: Int; let target: Int; let kind: String; let card: Card? }

/// شاشة النقاط بين الجولتين: نقاط كل فريق ومشاريعه وأبناط أكلاته والمجموع
struct RoundResult: Equatable {
    struct Project: Equatable { let name: String; let abnat: Int }
    let points: [Int]; let projects: [[Project]]; let cards: [Int]; let total: [Int]
}

struct GameView {
    let phase: String
    let scores: [Int]
    let turn: Int
    /// الموزّع: البداية (أول من يلعب) عند اللاعب اللي بعده
    let dealer: Int
    let qaba: Card?
    let bidRound: Int
    let contract: Contract?
    let doubling: Doubling
    var trick: [PlayedCard]
    let lastTrick: [PlayedCard]?
    let trickNo: Int
    /// كم أكلة لكل فريق في الصكة الحالية
    var tricksWon: [Int] = [0, 0]
    let lastHand: LastHand?
    let outcomeStatus: String
    let outcomeWinner: Int?
    var handCounts: [Int]
    var myHand: [Card]
    /// أوراقك الثمان كاملة (حتى اللي لعبتها) — تجي بس لما تقدر تفرش مشروعك
    var myInitial: [Card] = []
    let balootSeat: Int?
    /// الأكلة اللي انعلن فيها البلوت (القراءة تذكره بس خلالها)
    var balootTrick: Int? = nil
    let projectsWinningTeam: Int?
    let declared: [Declared]
    var actions: GameActions
    let hokmBidKey: String?
    /// من اشترى الحكم الثاني (قبل وبعد ما يحدد اللون)
    let secondHokmSeat: Int?
    /// مهلة ما بعد التوزيع: الدور ما بدأ بعد (ما ينعلن «دور فلان» لين تخلص)
    var dealing = false
    /// شراء ما تأكد بعد: (المقعد، hokm/sun/ashkal/secondHokm)
    var pendingBuy: (seat: Int, kind: String)? = nil
    /// «سوا»: أوراق الكل الباقية مكشوفة (كل لاعب قدامه أوراقه) لين تنحسب الصكة
    var sawaHands: [[Card]]? = nil
    /// القيد: أنواع المشاريع اللي أعلنها اللاعبين (صوت المشروع يشتغل أول ما ينعلن)
    var kindDeclared: [(seat: Int, kind: String)] = []
    /// القيد: نتيجة آخر تسجيلة (صحيحة؟) — nil لو ما فيه
    var qaidCorrect: Bool? = nil
    /// القيد الحر: مين يسجّل الحين، وبطاقة نتيجة التسجيلة
    var qaidPick: QaidPick? = nil
    var qaidShown: QaidShown? = nil
    var roundResult: RoundResult? = nil

    var myTurn: Bool {
        !actions.bids.isEmpty || actions.doubleLabel != nil || actions.canPassDouble || actions.chooseLock || !actions.legal.isEmpty || actions.waraqDecision
    }
}

struct HandRecord {
    let match: Int
    let projects: [Int]?
    let teams: [String]
    let contract: String
    let level: Int
    let gahwa: Bool
    let buyer: String
    let buyerTeam: Int
    let abnat: [Int]
    let points: [Int]
    let buyerFailed: Bool
    let kaboot: Int?
    /// القيد والقطع: التسجيلة في هالصكة (مين سجّل، على مين، نوعها، وصحيحة أو غلط)
    var qaid: (by: String, target: String, kind: String, correct: Bool)? = nil
}

/// حالة الطاولة كما يرسلها الخادم لكل شخص (shared/table.ts → viewFor)
struct TableView {
    let id: String
    let ownerUid: String
    let isPrivate: Bool
    let mySeat: Int?
    let seats: [SeatInfo?]
    let seatUids: [String]
    let spectators: [Person]
    var voice: [VoiceMember]
    let voiceBlocked: [String]
    var game: GameView?
    let kind: String
    let variant: String
    /// لعبة غير البلوت بدأت (الدومينو أو الجاكارو أو اللودو)
    let otherGame: Bool
    let history: [HandRecord]
    var domino: DominoView?
    var jackaroo: JackarooView?
    let ludo: LudoView?
    /// ألعاب الورق الجديدة (طرنيب، تريكس، كنكان، شايب)
    var cards: CardsView?
    /// طاولة مباراة بطولة: بدون دردشة ولا صوت، وزر «جاهز»، والمتفرجين عدد بس
    var tour: TourInfo?
    /// غرفة انتظار البطولة الفورية
    var wait: WaitInfo?
    /// اللعب السريع
    var quick: QuickInfo?
    /// كم لاعب يقدر يبدأ اللعبة
    let startCounts: [Int]
    /// مؤقت الدور: الثواني المختارة (٠ = بدون)، واللي عليه الوقت، ومتى يخلص وقته (بساعة الجوال)
    var clockLimit = 0
    var clockSeat: Int?
    var clockDeadline: Date?
    /// ساعة الشطرنج: الدقايق المختارة (٠ = بدون)، والباقي لكل لون [الأبيض، الأسود] لحظة وصول الحالة (chessAt)، ومين ساعته تمشي
    var chessMins = 0
    var chessLeft: [Double] = []
    var chessSide: Int?
    var chessAt = Date()
    /// خيارات اللعبة من صفحة المقاعد: فرق، كمبلكس، هدف الدومينو
    let optTeams: Bool, optComplex: Bool, optTarget: Int
    /// التريكس فرق: كشف أوراق ٢
    let optTwos: Bool
    /// الشطرنج: مستوى الروبوت (1 سهل، 2 متوسط، 3 صعب)
    let optLevel: Int
    /// خيارات الألعاب الجديدة: أدوات يرسمها التطبيق كما هي
    struct OptControl { let key: String, label: String, kind: String, choices: [String], value: Int, min: Int, max: Int, step: Int; var at = "" }
    var optControls: [OptControl] = []
    /// اسم مالك الطاولة
    let ownerName: String
    /// اسم الطاولة (للمشترك)
    var tableName = ""
    /// خيارات مباراة البلوت (الباقة الاحترافية): إعلان المشاريع يدوي، والقيد والقطع
    var manualProjects = false
    var qaid = false
    var freeQaid = false
    var pickProject = false
    /// القيد الحر: مؤقت التسجيل بالثواني
    var qaidSecs = 15
    /// زر سوا مسموح في هالمباراة
    var sawaOn = true
    /// كل اللاعبين مشتركين: المالك يقدر يغير المؤقت أثناء اللعب
    var allPro = false
    /// طاولة ثابتة بكلمة مرور (المالك يغيّرها من القائمة)
    var pinned = false
    /// أنت صاحب الطاولة الثابتة الأصلي، ومين من أصدقائك يقدر يشوفها
    var pinnedOwner = false
    var pinnedViewers: [String] = []
    /// البلوت: الملصقات على صور اللاعبين (المقعد ← الملصق) وآخر نار (رقمها ومقعدها)
    var stickers: [Int: String] = [:]
    /// البلوت: مستوى كل لاعب (المقعد ← ٠ مبتدئ … ٥ نابغة)
    var levels: [Int: Int] = [:]
    var slamNo: Int?
    var slamSeat: Int?
    /// عنوان الطاولة: اسم اللعبة (والدومينو بهدفه)
    var title: String { gameTitle(kind, variant) }

    var hasGame: Bool { game != nil || otherGame }
    var playing: Bool {
        (game != nil && game!.phase != "matchOver") || (domino != nil && domino!.phase != "matchOver") || jackaroo?.phase == "playing" || (ludo != nil && ludo!.phase != "over") || (cards != nil && !cards!.over)
    }
    func seat(_ i: Int) -> SeatInfo? { i < seats.count ? seats[i] : nil }
    func seatUid(_ i: Int) -> String { i < seatUids.count ? seatUids[i] : "" }

    init(_ o: JSON) {
        id = o.str("id")
        ownerUid = o.str("ownerUid")
        isPrivate = o.bool("isPrivate")
        mySeat = o.intOrNil("mySeat")
        seats = o.arr("seats").map { ($0 as? JSON).map { SeatInfo(username: $0.str("username"), isBot: $0.bool("isBot"), away: $0.bool("away")) } }
        seatUids = o.strs("seatUids")
        spectators = o.objs("spectators").map { Person(uid: $0.str("uid"), username: $0.str("username")) }
        voice = VoiceMember.list(o.objs("voice"))
        voiceBlocked = o.strs("voiceBlocked")
        game = o.obj("game").map(TableView.parseGame)
        kind = o.str("kind", "baloot")
        variant = o.str("variant", "classic")
        otherGame = ["domino", "jackaroo", "ludo", "cards"].contains { o.obj($0) != nil }
        tour = o.obj("tour").map(TourInfo.init)
        wait = o.obj("wait").map { WaitInfo(id: $0.str("id"), name: $0.str("name"), left: ($0["left"] as? NSNumber)?.doubleValue) }
        quick = o.obj("quick").map(QuickInfo.init)
        history = o.objs("history").map(TableView.parseRecord)
        let ui = o.obj("ui") ?? [:]
        domino = o.obj("domino").map { DominoView($0, ui, log: o.objs("dominoLog")) }
        jackaroo = o.obj("jackaroo").map { JackarooView($0, ui, mySeat: o.intOrNil("mySeat")) }
        let counts = o.ints("startCounts"); startCounts = counts.isEmpty ? [4] : counts
        let clock = o.obj("clock") ?? [:]
        clockLimit = clock.int("limit")
        clockSeat = clock.intOrNil("seat")
        // الباقي من لحظة وصول الحالة (ما نعتمد على ساعة الخادم)
        clockDeadline = (clock["remainingMs"] as? NSNumber).map { Date().addingTimeInterval($0.doubleValue / 1000) }
        let cc = o.obj("chessClock") ?? [:]
        chessMins = cc.int("mins")
        chessLeft = (cc["left"] as? [NSNumber])?.map { $0.doubleValue / 1000 } ?? []
        chessSide = cc.intOrNil("side")
        chessAt = Date()
        let opts = o.obj("options") ?? [:]
        optTeams = opts.bool("teams"); optComplex = opts.bool("complex"); optTarget = opts.int("target", 100); optLevel = opts.int("level", 2)
        optTwos = (opts["twos"] as? NSNumber)?.boolValue ?? true
        optControls = o.objs("optControls").map { OptControl(key: $0.str("key"), label: $0.str("label"), kind: $0.str("kind"), choices: $0.strs("choices"),
                                                              value: $0.int("value"), min: $0.int("min"), max: $0.int("max"), step: $0.int("step", 1), at: $0.str("at")) }
        ownerName = o.str("ownerName")
        tableName = o.str("title")
        manualProjects = o.bool("manualProjects")
        qaid = o.bool("qaid")
        freeQaid = o.bool("freeQaid")
        pickProject = o.bool("pickProject")
        qaidSecs = o.int("qaidSecs", 15)
        sawaOn = (o["sawaOn"] as? Bool) ?? true
        allPro = o.bool("allPro")
        pinned = o.bool("pinned")
        pinnedOwner = o.bool("pinnedOwner")
        pinnedViewers = o.strs("pinnedViewers")
        for st in o.objs("stickers") { stickers[st.int("seat")] = st.str("id") }
        for l in o.objs("levels") { levels[l.int("seat")] = l.int("lvl") }
        if let sl = o.obj("slam") { slamNo = sl.int("n"); slamSeat = sl.int("seat") }
        ludo = o.obj("ludo").map { LudoView($0, ui, log: o.strs("ludoLog")) }
        cards = o.obj("cards").map { CardsView($0) }
    }

    private static func played(_ a: [JSON]) -> [PlayedCard] {
        a.compactMap { p in Card(p.obj("card")).map { PlayedCard(seat: p.int("seat"), card: $0) } }
    }

    private static func parseGame(_ g: JSON) -> GameView {
        let a = g.obj("actions") ?? [:]
        let outcome = g.obj("outcome") ?? [:]
        let d = g.obj("doubling") ?? [:]
        let hokmBid = g.obj("hokmBid")
        return GameView(
            phase: g.str("phase"),
            scores: g.ints("scores"),
            turn: g.int("turn"),
            dealer: g.int("dealer"),
            qaba: Card(g.obj("qaba")),
            bidRound: g.int("bidRound", 1),
            contract: g.obj("contract").map { Contract(mode: $0.str("mode"), trump: $0.strOrNil("trump"), buyer: $0.int("buyer"), qabaTo: $0.int("qabaTo"), qablak: $0.bool("qablak")) },
            doubling: Doubling(level: d.int("level", 1), gahwa: d.bool("gahwa"), locked: d.bool("locked"), awaitingSeat: d.intOrNil("awaitingSeat"), awaitingTeam: d.intOrNil("awaitingTeam"), passed: d.ints("passed"), lockPending: d.intOrNil("lockPending"), doubler: d.intOrNil("doubler")),
            trick: played(g.objs("trick")),
            lastTrick: g.obj("lastTrick").map { played($0.objs("cards")) },
            trickNo: g.int("trickNo"),
            tricksWon: g.ints("tricksWon"),
            lastHand: g.obj("lastHand").map { LastHand(points: $0.ints("points"), kaboot: $0.intOrNil("kaboot")) },
            outcomeStatus: outcome.str("status", "ongoing"),
            outcomeWinner: outcome.intOrNil("winner"),
            handCounts: g.ints("handCounts"),
            myHand: g.objs("myHand").compactMap { Card($0) },
            myInitial: g.objs("myInitial").compactMap { Card($0) },
            balootSeat: g.intOrNil("balootSeat"),
            balootTrick: g.intOrNil("balootTrick"),
            projectsWinningTeam: g.obj("projects")?.intOrNil("winningTeam"),
            declared: g.objs("declared").map {
                Declared(seat: $0.int("seat"), kinds: $0.strs("kinds"), cards: $0["cards"] == nil || $0["cards"] is NSNull ? nil : $0.strs("cards"), cancelled: $0.bool("cancelled"), faces: $0.objs("faces").compactMap { Card($0) })
            },
            actions: GameActions(
                bids: a.objs("bids").map { Bid(type: $0.str("type"), suit: $0.strOrNil("suit"), raw: $0) },
                doubleLabel: a.obj("double")?.str("label"),
                canPassDouble: a.bool("canPassDouble"),
                chooseLock: a.bool("chooseLock"),
                legal: a.objs("legal").compactMap { Card($0) },
                canSawa: a.bool("canSawa"),
                canWaraq: a.bool("canWaraq"),
                waraqDecision: a.bool("waraqDecision"),
                canProject: a.bool("canProject"),
                declareKinds: a.arr("declareKinds").compactMap { $0 as? String },
                canShowProject: a.bool("canShowProject"),
                canBaloot: a.bool("canBaloot"),
                qaidTargets: a.arr("qaidTargets").compactMap { ($0 as? NSNumber)?.intValue }
            ),
            hokmBidKey: hokmBid.map { "\($0.int("seat"))\($0.str("suit"))" },
            secondHokmSeat: g.intOrNil("secondHokmSeat"),
            dealing: g.bool("dealing"),
            pendingBuy: g.obj("pendingBuy").map { (seat: $0.int("seat"), kind: $0.bool("qablak") ? "qablak" : $0.str("kind")) },
            sawaHands: g.obj("sawaReveal").map { r in r.arr("hands").map { (($0 as? [Any]) ?? []).compactMap { ($0 as? JSON).flatMap { Card($0) } } } },
            kindDeclared: g.objs("kindDeclared").map { (seat: $0.int("seat"), kind: $0.str("kind")) },
            qaidCorrect: g.obj("qaidResult").map { $0.bool("correct") },
            qaidPick: g.obj("qaidPick").map(parsePick),
            qaidShown: g.obj("qaidResult").flatMap { $0.bool("free") ? QaidShown(correct: $0.bool("correct"), by: $0.int("by"), target: $0.int("target"), kind: $0.str("kind"), card: Card($0.obj("card"))) : nil },
            roundResult: g.obj("roundResult").map { r in RoundResult(points: r.ints("points"), projects: (r["projects"] as? [[JSON]] ?? []).map { $0.map { .init(name: $0.str("name"), abnat: $0.int("abnat")) } }, cards: r.ints("cards"), total: r.ints("total")) }
        )
    }

    private static func parsePick(_ p: JSON) -> QaidPick {
        let tricks = (p["tricks"] as? [[JSON]])?.map { t in t.compactMap { c in Card(c.obj("card")).map { PlayedCard(seat: c.int("seat"), card: $0) } } }
        let hands = (p["hands"] as? [[JSON]])?.map { h in h.compactMap { Card($0) } }
        return QaidPick(seat: p.int("seat"), target: p.int("target"), deadline: Date().addingTimeInterval(Double(p.int("remainingMs")) / 1000), tricks: tricks, hands: hands, total: Double(p.int("totalMs", 15000)) / 1000)
    }

    private static func parseRecord(_ r: JSON) -> HandRecord {
        HandRecord(
            match: r.int("match", 1),
            projects: r["projects"] is [Any] ? r.ints("projects") : nil,
            teams: r.strs("teams"),
            contract: r.str("contract"),
            level: r.int("level", 1),
            gahwa: r.bool("gahwa"),
            buyer: r.str("buyer"),
            buyerTeam: r.int("buyerTeam"),
            abnat: r.ints("abnat"),
            points: r.ints("points"),
            buyerFailed: r.bool("buyerFailed"),
            kaboot: r.intOrNil("kaboot"),
            qaid: r.obj("qaid").map { (by: $0.str("by"), target: $0.str("target"), kind: $0.str("kind"), correct: $0.bool("correct")) }
        )
    }
}

extension Array {
    subscript(safe i: Int) -> Element? { indices.contains(i) ? self[i] : nil }
}

/// غرفة انتظار البطولة: رقم البطولة واسمها
/// left: البطولة خلصت، وباقي هالوقت (بالملي ثانية) وترجع للشاشة الرئيسية
struct WaitInfo: Equatable { let id: String; let name: String; var left: Double? = nil }

/// اللعب السريع: wait ينتظر لاعبين، play يلعبون، over خلصت (العب مرة ثانية)
struct QuickInfo: Equatable {
    let phase: String; let size, missing, humans: Int; let yes: [String]; let mine: Bool
    /// نهاية العداد بساعة الجوال
    let endsAt: Date?
    init(_ o: JSON) {
        phase = o.str("phase"); size = o.int("size", 4); missing = o.int("missing"); humans = o.int("humans")
        yes = o.strs("yes"); mine = o.bool("mine")
        endsAt = (o["left"] as? NSNumber).map { Date().addingTimeInterval($0.doubleValue / 1000) }
    }
}

/// طاولة مباراة البطولة (من الخادم)
struct TourInfo: Equatable {
    let id: String; let match: String; let name: String; let label: String; let sides: [String]
    let seats: [String]; let sideOf: [Int]; let ready: [String]; let at: Double; let deadline: Double
    let bestOf: Int; let wins: [Int]; let started: Bool; let done: Bool; let nextAt: Double?; let watchers: Int; let player: Bool
    /// المنظّم سمح للاعبين بالصوت / الكتابة (المتفرجين يسمعون ويقرون، ولهم صوت بينهم دايم)
    let voice: Bool; let chat: Bool
    /// انفتحت بدري: «تبدون الحين؟» واللي قالوا «لا، في الموعد»
    let early: Bool; let no: [String]
    /// خلصت والفايز ينتظر هنا المباراة الجاية (موعدها)
    let waitNext: Double?; let cancelled: Bool
    /// البطولة الفورية: تبدأ لحالها بعد العد
    let instant: Bool
    init(_ o: JSON) {
        id = o.str("id"); match = o.str("match"); name = o.str("name"); label = o.str("label"); sides = o.strs("sides")
        seats = o.strs("seats"); sideOf = o.ints("sideOf"); ready = o.strs("ready")
        at = (o["at"] as? NSNumber)?.doubleValue ?? 0; deadline = (o["deadline"] as? NSNumber)?.doubleValue ?? 0
        bestOf = o.int("bestOf", 1); wins = o.ints("wins"); started = o.bool("started"); done = o.bool("done")
        nextAt = (o["nextAt"] as? NSNumber)?.doubleValue; watchers = o.int("watchers"); player = o.bool("player")
        voice = o.bool("voice"); chat = o.bool("chat"); early = o.bool("early"); no = o.strs("no")
        waitNext = (o["waitNext"] as? NSNumber)?.doubleValue; cancelled = o.bool("cancelled"); instant = o.bool("instant")
    }
}
