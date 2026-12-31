package com.majlisk.app.model

import org.json.JSONArray
import org.json.JSONObject

/** حالة الطاولة كما يرسلها الخادم لكل شخص (shared/table.ts → viewFor) */
data class SeatInfo(val username: String, val isBot: Boolean, val away: Boolean)

data class Person(val uid: String, val username: String)
data class VoiceMember(val uid: String, val username: String, val sessionId: String, val muted: Boolean, val mic: Boolean, val blocked: Boolean)

/** قائمة المحادثة الصوتية (من الحالة كاملة، أو من رسالة «voice» الخفيفة) */
fun parseVoice(a: org.json.JSONArray?): List<VoiceMember> = a.objects().map {
    VoiceMember(it.optString("uid"), it.optString("username"), it.optString("sessionId"), it.optBoolean("muted"), it.optBoolean("mic"), it.optBoolean("blocked"))
}
data class PlayedCard(val seat: Int, val card: Card)
data class Contract(val mode: String, val trump: String?, val buyer: Int, val qabaTo: Int, val qablak: Boolean = false)
data class Doubling(
    val level: Int, val gahwa: Boolean, val locked: Boolean,
    /** مين يقرر الدبل الحين: لاعب واحد، أو فريق (إلا اللي قال بس)، وما فيه أحد وقت اختيار مقفل/مفتوح */
    val awaitingSeat: Int? = null, val awaitingTeam: Int? = null, val passed: List<Int> = emptyList(), val lockPending: Int? = null,
    /** أول من دبّل (الثري والقهوة من المشتري، والفور من المدبّل) */
    val doubler: Int? = null,
) {
    val deciders: List<Int> get() = when {
        lockPending != null -> emptyList()
        awaitingSeat != null -> listOf(awaitingSeat)
        awaitingTeam != null -> listOf(awaitingTeam, awaitingTeam + 2).filter { it !in passed }
        else -> emptyList()
    }
    /** اسم الخيار: دبل، ثري، فور، قهوة */
    val label: String get() = listOf("دبل", "دبل", "ثري", "فور", "قهوة")[level.coerceIn(1, 4)]
}
data class Declared(val seat: Int, val kinds: List<String>, val cards: List<String>?, val cancelled: Boolean, val faces: List<Card> = emptyList())
data class LastHand(val points: List<Int>, val kaboot: Int?)

data class GameActions(
    val bids: List<Bid>,
    val doubleLabel: String?,
    val canPassDouble: Boolean,
    val chooseLock: Boolean,
    val legal: List<Card>,
    /** سوا: دورك تبدأ الأكلة وكل أوراقك مضمونة تاكل */
    val canSawa: Boolean = false,
    /** «ورق»: الزر يطلع، وwaraqDecision = دورك تختار بس أو ورق (بعد الشراء) */
    val canWaraq: Boolean = false,
    val waraqDecision: Boolean = false,
    /** إعلان المشروع (يدوي): دورك في اللفة الأولى ومعك مشروع ما أعلنته */
    val canProject: Boolean = false,
    /** القيد والقطع: أنواع المشروع اللي تقدر تعلنها، وفرش أوراق مشروعك، واللي تقدر تسجّل عليهم */
    val declareKinds: List<String> = emptyList(),
    val canShowProject: Boolean = false,
    /** إعلان بلوت يدوي (مع إعلان المشاريع يدوي): قبل ما تلعب الورقة الثانية */
    val canBaloot: Boolean = false,
    val qaidTargets: List<Int> = emptyList(),
)

/** القيد الحر: لاعب يسجّل على لاعب. الأكلات والأوراق الباقية تجي للمسجّل بس */
data class QaidPick(val seat: Int, val target: Int, val deadline: Long, val tricks: List<List<PlayedCard>>?, val hands: List<List<Card>>?, val totalMs: Long = 15_000L)
/** القيد الحر: نتيجة التسجيلة قدام الكل */
data class QaidShown(val correct: Boolean, val by: Int, val target: Int, val kind: String, val card: Card?)

/** شاشة النقاط بين الجولتين: نقاط كل فريق ومشاريعه وأبناط أكلاته والمجموع */
data class RoundResult(val points: List<Int>, val projects: List<List<Pair<String, Int>>>, val cards: List<Int>, val total: List<Int>)

data class GameView(
    val phase: String,
    val scores: List<Int>,
    val turn: Int,
    /** الموزّع: البداية (أول من يلعب) عند اللاعب اللي بعده */
    val dealer: Int,
    val qaba: Card?,
    val bidRound: Int,
    val contract: Contract?,
    val doubling: Doubling,
    val trick: List<PlayedCard>,
    val lastTrick: List<PlayedCard>?,
    val trickNo: Int,
    /** كم أكلة لكل فريق في الصكة الحالية */
    val tricksWon: List<Int> = listOf(0, 0),
    val lastHand: LastHand?,
    val outcomeStatus: String,
    val outcomeWinner: Int?,
    val handCounts: List<Int>,
    val myHand: List<Card>,
    /** أوراقك الثمان كاملة (حتى اللي لعبتها) — تجي بس لما تقدر تفرش مشروعك */
    val myInitial: List<Card> = emptyList(),
    val balootSeat: Int?,
    /** الأكلة اللي انعلن فيها البلوت (القراءة تذكره بس خلالها) */
    val balootTrick: Int? = null,
    val projectsWinningTeam: Int?,
    val declared: List<Declared>,
    /** القيد: أنواع المشاريع اللي أعلنها اللاعبين (صوت المشروع يشتغل أول ما ينعلن) */
    val kindDeclared: List<Pair<Int, String>> = emptyList(),
    /** القيد: نتيجة آخر تسجيلة (صحيحة؟) — null لو ما فيه */
    val qaidCorrect: Boolean? = null,
    /** القيد الحر: مين يسجّل الحين، وبطاقة نتيجة التسجيلة */
    val qaidPick: QaidPick? = null,
    val qaidShown: QaidShown? = null,
    val roundResult: RoundResult? = null,
    val actions: GameActions,
    val hokmBidKey: String?,
    /** من اشترى الحكم الثاني (قبل وبعد ما يحدد اللون) */
    val secondHokmSeat: Int? = null,
    /** مهلة ما بعد التوزيع: الدور ما بدأ بعد (ما ينعلن «دور فلان» لين تخلص) */
    val dealing: Boolean = false,
    /** شراء ما تأكد بعد: المقعد ونوعه (hokm/sun/ashkal/secondHokm) */
    val pendingBuy: Pair<Int, String>? = null,
    /** «سوا»: أوراق الكل الباقية مكشوفة (كل لاعب قدامه أوراقه) لين تنحسب الصكة */
    val sawaHands: List<List<Card>>? = null,
) {
    val myTurn: Boolean
        get() = actions.bids.isNotEmpty() || actions.doubleLabel != null || actions.canPassDouble || actions.chooseLock || actions.legal.isNotEmpty() || actions.waraqDecision
}

data class HandRecord(
    val match: Int,
    val projects: List<Int>?,
    val teams: List<String>,
    val contract: String,
    val level: Int,
    val gahwa: Boolean,
    val buyer: String,
    val buyerTeam: Int,
    val abnat: List<Int>,
    val points: List<Int>,
    val buyerFailed: Boolean,
    val kaboot: Int?,
    /** القيد والقطع: التسجيلة في هالصكة (مين سجّل، على مين، نوعها، وصحيحة أو غلط) */
    val qaid: QaidRecord? = null,
)

data class QaidRecord(val by: String, val target: String, val kind: String, val correct: Boolean)

data class TableView(
    val id: String,
    val ownerUid: String,
    val isPrivate: Boolean,
    val mySeat: Int?,
    val seats: List<SeatInfo?>,
    val seatUids: List<String>,
    val spectators: List<Person>,
    val voice: List<VoiceMember>,
    val voiceBlocked: List<String>,
    val game: GameView?,
    val kind: String,
    val variant: String,
    /** لعبة غير البلوت بدأت (الدومينو أو الجاكارو أو اللودو) */
    val otherGame: Boolean,
    val history: List<HandRecord>,
    val domino: DominoView? = null,
    val jackaroo: JackarooView? = null,
    val ludo: LudoView? = null,
    /** ألعاب الورق الجديدة (طرنيب، تريكس، كنكان، شايب) */
    val cards: CardsView? = null,
    /** كم لاعب يقدر يبدأ اللعبة */
    val startCounts: List<Int> = listOf(4),
    /** مؤقت الدور: الثواني المختارة (٠ = بدون)، واللي عليه الوقت، ومتى يخلص وقته (بساعة الجوال) */
    val clockLimit: Int = 0,
    val clockSeat: Int? = null,
    val clockDeadline: Long? = null,
    /** ساعة الشطرنج: الدقايق المختارة (٠ = بدون)، والباقي لكل لون [الأبيض، الأسود] لحظة وصول الحالة (chessAt)، ومين ساعته تمشي */
    val chessMins: Int = 0,
    val chessLeft: List<Long> = emptyList(),
    val chessSide: Int? = null,
    val chessAt: Long = 0,
    /** خيارات اللعبة من صفحة المقاعد: فرق، كمبلكس، هدف الدومينو */
    val optTeams: Boolean = true,
    val optComplex: Boolean = false,
    /** التريكس فرق: كشف أوراق ٢ */
    val optTwos: Boolean = true,
    val optTarget: Int = 100,
    /** الشطرنج: مستوى الروبوت (1 سهل، 2 متوسط، 3 صعب) */
    val optLevel: Int = 2,
    /** خيارات الألعاب الجديدة: أدوات يرسمها التطبيق كما هي */
    val optControls: List<OptControl> = emptyList(),
    /** اسم مالك الطاولة */
    val ownerName: String = "",
    /** اسم الطاولة (للمشترك) */
    val title: String = "",
    /** خيارات مباراة البلوت (الباقة الاحترافية): إعلان المشاريع يدوي، والقيد والقطع */
    val manualProjects: Boolean = false,
    val qaid: Boolean = false,
    val freeQaid: Boolean = false,
    val pickProject: Boolean = false,
    /** القيد الحر: مؤقت التسجيل بالثواني */
    val qaidSecs: Int = 15,
    /** زر سوا مسموح في هالمباراة */
    val sawaOn: Boolean = true,
    /** كل اللاعبين مشتركين: المالك يقدر يغير المؤقت أثناء اللعب */
    val allPro: Boolean = false,
    /** طاولة ثابتة بكلمة مرور (المالك يغيّرها من القائمة) */
    val pinned: Boolean = false,
    /** أنت صاحب الطاولة الثابتة الأصلي، ومين من أصدقائك يقدر يشوفها */
    val pinnedOwner: Boolean = false,
    val pinnedViewers: List<String> = emptyList(),
    /** البلوت: الملصقات على صور اللاعبين (المقعد ← الملصق) وآخر نار (رقمها ومقعدها) */
    val stickers: Map<Int, String> = emptyMap(),
    val slamNo: Int? = null,
    val slamSeat: Int? = null,
    /** البلوت: مستوى كل لاعب (المقعد ← ٠ مبتدئ … ٥ نابغة) */
    val levels: Map<Int, Int> = emptyMap(),
    /** طاولة مباراة بطولة: بدون دردشة ولا صوت، وزر «جاهز»، والمتفرجين عدد بس */
    val tour: TourInfo? = null,
    /** غرفة انتظار البطولة الفورية: رقم البطولة واسمها */
    val wait: WaitInfo? = null,
    /** اللعب السريع */
    val quick: QuickInfo? = null,
) {
    val hasGame: Boolean get() = game != null || otherGame
    val playing: Boolean get() = (game != null && game.phase != "matchOver") ||
        (domino != null && domino.phase != "matchOver") || jackaroo?.phase == "playing" || (ludo != null && ludo.phase != "over") ||
        (cards != null && !cards.over)

    companion object {
        fun parse(o: JSONObject): TableView = TableView(
            id = o.optString("id"),
            ownerUid = o.optString("ownerUid"),
            isPrivate = o.optBoolean("isPrivate"),
            mySeat = o.optIntOrNull("mySeat"),
            seats = o.optJSONArray("seats").mapIndexed { a, i ->
                a.optJSONObject(i)?.let { SeatInfo(it.optString("username"), it.optBoolean("isBot"), it.optBoolean("away")) }
            },
            seatUids = o.optJSONArray("seatUids").mapIndexed { a, i -> a.optString(i, "") },
            tour = o.optJSONObject("tour")?.let { TourInfo.parse(it) },
            wait = o.optJSONObject("wait")?.let { WaitInfo(it.optString("id"), it.optString("name"), if (it.has("left")) it.optLong("left") else null) },
            quick = o.optJSONObject("quick")?.let { QuickInfo.parse(it) },
            spectators = o.optJSONArray("spectators").objects().map { Person(it.optString("uid"), it.optString("username")) },
            voice = parseVoice(o.optJSONArray("voice")),
            voiceBlocked = o.optJSONArray("voiceBlocked").mapIndexed { a, i -> a.optString(i) },
            game = o.optJSONObject("game")?.let(::parseGame),
            kind = o.optString("kind", "baloot"),
            variant = o.optString("variant", "classic"),
            otherGame = listOf("domino", "jackaroo", "ludo", "cards").any { o.optJSONObject(it) != null },
            history = o.optJSONArray("history").objects().map(::parseRecord),
            domino = o.optJSONObject("domino")?.let { DominoView.parse(it, o.optJSONObject("ui") ?: JSONObject(), o.optJSONArray("dominoLog")) },
            jackaroo = o.optJSONObject("jackaroo")?.let { JackarooView.parse(it, o.optJSONObject("ui") ?: JSONObject(), o.optIntOrNull("mySeat")) },
            startCounts = o.optJSONArray("startCounts")?.ints()?.takeIf { it.isNotEmpty() } ?: listOf(4),
            clockLimit = o.optJSONObject("clock")?.optInt("limit", 0) ?: 0,
            clockSeat = o.optJSONObject("clock")?.optIntOrNull("seat"),
            // الباقي من لحظة وصول الحالة (ما نعتمد على ساعة الخادم)
            clockDeadline = o.optJSONObject("clock")?.takeIf { !it.isNull("remainingMs") && it.has("remainingMs") }?.let { System.currentTimeMillis() + it.optLong("remainingMs") },
            chessMins = o.optJSONObject("chessClock")?.optInt("mins", 0) ?: 0,
            chessLeft = o.optJSONObject("chessClock")?.optJSONArray("left")?.let { a -> List(a.length()) { a.optLong(it) } } ?: emptyList(),
            chessSide = o.optJSONObject("chessClock")?.optIntOrNull("side"),
            chessAt = System.currentTimeMillis(),
            optTeams = o.optJSONObject("options")?.optBoolean("teams", true) ?: true,
            optComplex = o.optJSONObject("options")?.optBoolean("complex") == true,
            optTwos = o.optJSONObject("options")?.optBoolean("twos", true) ?: true,
            optTarget = o.optJSONObject("options")?.optInt("target", 100) ?: 100,
            optLevel = o.optJSONObject("options")?.optInt("level", 2) ?: 2,
            optControls = o.optJSONArray("optControls").objects().map { c ->
                OptControl(c.optString("key"), c.optString("label"), c.optString("kind"),
                    c.optJSONArray("choices")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    c.optInt("value"), c.optInt("min"), c.optInt("max"), c.optInt("step", 1), c.optString("at"))
            },
            ownerName = o.optString("ownerName"),
            title = o.optString("title"),
            manualProjects = o.optBoolean("manualProjects"),
            qaid = o.optBoolean("qaid"),
            freeQaid = o.optBoolean("freeQaid"),
            pickProject = o.optBoolean("pickProject"),
            qaidSecs = o.optInt("qaidSecs", 15),
            sawaOn = o.optBoolean("sawaOn", true),
            allPro = o.optBoolean("allPro"),
            pinned = o.optBoolean("pinned"),
            pinnedOwner = o.optBoolean("pinnedOwner"),
            pinnedViewers = o.optJSONArray("pinnedViewers")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
            stickers = o.optJSONArray("stickers")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optInt("seat") to it.optString("id") } } ?: emptyMap(),
            slamNo = o.optJSONObject("slam")?.optInt("n"),
            slamSeat = o.optJSONObject("slam")?.optInt("seat"),
            levels = o.optJSONArray("levels")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.optInt("seat") to it.optInt("lvl") } } ?: emptyMap(),
            ludo = o.optJSONObject("ludo")?.let { LudoView.parse(it, o.optJSONObject("ui") ?: JSONObject(), o.optJSONArray("ludoLog")) },
            cards = o.optJSONObject("cards")?.let { CardsView.parse(it) },
        )

        private fun parseGame(g: JSONObject): GameView {
            val a = g.optJSONObject("actions") ?: JSONObject()
            val outcome = g.optJSONObject("outcome") ?: JSONObject()
            val d = g.optJSONObject("doubling") ?: JSONObject()
            val hokmBid = g.optJSONObject("hokmBid")
            return GameView(
                phase = g.optString("phase"),
                scores = g.optJSONArray("scores").ints(),
                turn = g.optInt("turn"),
                dealer = g.optInt("dealer"),
                qaba = Card.from(g.optJSONObject("qaba")),
                bidRound = g.optInt("bidRound", 1),
                contract = g.optJSONObject("contract")?.let {
                    Contract(it.optString("mode"), it.optStringOrNull("trump"), it.optInt("buyer"), it.optInt("qabaTo"), it.optBoolean("qablak"))
                },
                doubling = Doubling(d.optInt("level", 1), d.optBoolean("gahwa"), d.optBoolean("locked"), d.optIntOrNull("awaitingSeat"), d.optIntOrNull("awaitingTeam"), d.optJSONArray("passed").ints(), d.optIntOrNull("lockPending"), d.optIntOrNull("doubler")),
                trick = played(g.optJSONArray("trick")),
                lastTrick = g.optJSONObject("lastTrick")?.let { played(it.optJSONArray("cards")) },
                trickNo = g.optInt("trickNo"),
                tricksWon = g.optJSONArray("tricksWon")?.let { a -> List(a.length()) { a.optInt(it) } } ?: listOf(0, 0),
                lastHand = g.optJSONObject("lastHand")?.let { LastHand(it.optJSONArray("points").ints(), it.optIntOrNull("kaboot")) },
                outcomeStatus = outcome.optString("status", "ongoing"),
                outcomeWinner = outcome.optIntOrNull("winner"),
                handCounts = g.optJSONArray("handCounts").ints(),
                myHand = g.optJSONArray("myHand").objects().mapNotNull { Card.from(it) },
                myInitial = g.optJSONArray("myInitial").objects().mapNotNull { Card.from(it) },
                balootSeat = g.optIntOrNull("balootSeat"),
                balootTrick = g.optIntOrNull("balootTrick"),
                projectsWinningTeam = g.optJSONObject("projects")?.optIntOrNull("winningTeam"),
                kindDeclared = g.optJSONArray("kindDeclared").objects().map { it.optInt("seat") to it.optString("kind") },
                qaidCorrect = g.optJSONObject("qaidResult")?.optBoolean("correct"),
                qaidPick = g.optJSONObject("qaidPick")?.let { p ->
                    QaidPick(p.optInt("seat"), p.optInt("target"), System.currentTimeMillis() + p.optLong("remainingMs"),
                        p.optJSONArray("tricks")?.let { a -> (0 until a.length()).map { played(a.optJSONArray(it)) } },
                        p.optJSONArray("hands")?.let { a -> (0 until a.length()).map { i -> a.optJSONArray(i).objects().mapNotNull { Card.from(it) } } }, p.optLong("totalMs", 15_000L))
                },
                roundResult = g.optJSONObject("roundResult")?.let { r ->
                    RoundResult(r.optJSONArray("points").ints(),
                        r.optJSONArray("projects")?.let { a -> (0 until a.length()).map { i -> a.optJSONArray(i).objects().map { it.optString("name") to it.optInt("abnat") } } }.orEmpty(),
                        r.optJSONArray("cards").ints(), r.optJSONArray("total").ints())
                },
                qaidShown = g.optJSONObject("qaidResult")?.takeIf { it.optBoolean("free") }?.let {
                    QaidShown(it.optBoolean("correct"), it.optInt("by"), it.optInt("target"), it.optString("kind"), Card.from(it.optJSONObject("card")))
                },
                declared = g.optJSONArray("declared").objects().map {
                    Declared(
                        it.optInt("seat"),
                        it.optJSONArray("kinds").mapIndexed { x, i -> x.optString(i) },
                        it.optJSONArray("cards")?.let { c -> c.mapIndexed { x, i -> x.optString(i) } },
                        it.optBoolean("cancelled"),
                        it.optJSONArray("faces").objects().mapNotNull { c -> Card.from(c) },
                    )
                },
                actions = GameActions(
                    bids = a.optJSONArray("bids").objects().map { Bid(it.optString("type"), it.optStringOrNull("suit"), it) },
                    doubleLabel = a.optJSONObject("double")?.optString("label"),
                    canPassDouble = a.optBoolean("canPassDouble"),
                    chooseLock = a.optBoolean("chooseLock"),
                    legal = a.optJSONArray("legal").objects().mapNotNull { Card.from(it) },
                    canSawa = a.optBoolean("canSawa"),
                    canWaraq = a.optBoolean("canWaraq"),
                    waraqDecision = a.optBoolean("waraqDecision"),
                    canProject = a.optBoolean("canProject"),
                    declareKinds = a.optJSONArray("declareKinds")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList(),
                    canShowProject = a.optBoolean("canShowProject"),
                    canBaloot = a.optBoolean("canBaloot"),
                    qaidTargets = a.optJSONArray("qaidTargets")?.let { arr -> (0 until arr.length()).map { arr.optInt(it) } } ?: emptyList(),
                ),
                hokmBidKey = hokmBid?.let { "${it.optInt("seat")}${it.optString("suit")}" },
                secondHokmSeat = g.optIntOrNull("secondHokmSeat"),
                dealing = g.optBoolean("dealing"),
                pendingBuy = g.optJSONObject("pendingBuy")?.let { it.optInt("seat") to (if (it.optBoolean("qablak")) "qablak" else it.optString("kind")) },
                sawaHands = g.optJSONObject("sawaReveal")?.optJSONArray("hands")?.let { hs ->
                    (0 until hs.length()).map { i -> hs.optJSONArray(i).objects().mapNotNull { Card.from(it) } }
                },
            )
        }

        private fun played(arr: JSONArray?) = arr.objects().mapNotNull { p -> Card.from(p.optJSONObject("card"))?.let { PlayedCard(p.optInt("seat"), it) } }

        private fun parseRecord(r: JSONObject) = HandRecord(
            match = r.optInt("match", 1),
            projects = r.optJSONArray("projects")?.ints(),
            teams = r.optJSONArray("teams").mapIndexed { a, i -> a.optString(i) },
            contract = r.optString("contract"),
            level = r.optInt("level", 1),
            gahwa = r.optBoolean("gahwa"),
            buyer = r.optString("buyer"),
            buyerTeam = r.optInt("buyerTeam"),
            abnat = r.optJSONArray("abnat").ints(),
            points = r.optJSONArray("points").ints(),
            buyerFailed = r.optBoolean("buyerFailed"),
            kaboot = r.optIntOrNull("kaboot"),
            qaid = r.optJSONObject("qaid")?.let { QaidRecord(it.optString("by"), it.optString("target"), it.optString("kind"), it.optBoolean("correct")) },
        )
    }
}

// ───── مساعدات JSON ─────
fun JSONObject.optIntOrNull(key: String): Int? = if (has(key) && !isNull(key)) optInt(key) else null
fun JSONObject.optStringOrNull(key: String): String? = if (has(key) && !isNull(key)) optString(key) else null
fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else (0 until length()).map { optInt(it) }
fun <T> JSONArray?.mapIndexed(f: (JSONArray, Int) -> T): List<T> = if (this == null) emptyList() else (0 until length()).map { f(this, it) }

/** أداة خيار في صفحة المقاعد (الألعاب الجديدة): choice اختيار، number رقم، toggle مفتاح */
data class OptControl(val key: String, val label: String, val kind: String, val choices: List<String>, val value: Int, val min: Int, val max: Int, val step: Int, val at: String = "")

/** طاولة مباراة البطولة (من الخادم) */
/** left: البطولة خلصت، وباقي هالوقت (بالملي ثانية) وترجع للشاشة الرئيسية */
data class WaitInfo(val id: String, val name: String, val left: Long? = null)

/** اللعب السريع: wait ينتظر لاعبين، play يلعبون، over خلصت (العب مرة ثانية). endsAt: نهاية العداد بساعة الجوال */
data class QuickInfo(val phase: String, val size: Int, val missing: Int, val humans: Int, val yes: List<String>, val mine: Boolean, val endsAt: Long?) {
    companion object {
        fun parse(o: JSONObject) = QuickInfo(
            o.optString("phase"), o.optInt("size", 4), o.optInt("missing"), o.optInt("humans"),
            o.optJSONArray("yes").mapIndexed { a, i -> a.optString(i) }, o.optBoolean("mine"),
            if (o.has("left")) System.currentTimeMillis() + o.optLong("left") else null)
    }
}

data class TourInfo(
    val id: String, val match: String, val name: String, val label: String, val sides: List<String>,
    val seats: List<String>, val sideOf: List<Int>, val ready: List<String>, val at: Long, val deadline: Long,
    val bestOf: Int, val wins: List<Int>, val started: Boolean, val done: Boolean, val nextAt: Long?, val watchers: Int, val player: Boolean,
    /** المنظّم سمح للاعبين بالصوت / الكتابة (المتفرجين يسمعون ويقرون، ولهم صوت بينهم دايم) */
    val voice: Boolean = false, val chat: Boolean = false,
    /** انفتحت بدري: «تبدون الحين؟» واللي قالوا «لا، في الموعد» */
    val early: Boolean = false, val no: List<String> = emptyList(),
    /** خلصت والفايز ينتظر هنا المباراة الجاية (موعدها) */
    val waitNext: Long? = null, val cancelled: Boolean = false,
    /** البطولة الفورية: تبدأ لحالها بعد العد */
    val instant: Boolean = false,
) {
    companion object {
        private fun strs(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
        private fun ints(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optInt(it) }
        fun parse(o: JSONObject) = TourInfo(
            o.optString("id"), o.optString("match"), o.optString("name"), o.optString("label"), strs(o.optJSONArray("sides")),
            strs(o.optJSONArray("seats")), ints(o.optJSONArray("sideOf")), strs(o.optJSONArray("ready")), o.optLong("at"), o.optLong("deadline"),
            o.optInt("bestOf", 1), ints(o.optJSONArray("wins")), o.optBoolean("started"), o.optBoolean("done"),
            if (o.isNull("nextAt")) null else o.optLong("nextAt"), o.optInt("watchers"), o.optBoolean("player"),
            o.optBoolean("voice"), o.optBoolean("chat"), o.optBoolean("early"), strs(o.optJSONArray("no")),
            if (o.isNull("waitNext") || !o.has("waitNext")) null else o.optLong("waitNext"), o.optBoolean("cancelled"), o.optBoolean("instant"),
        )
    }
}
