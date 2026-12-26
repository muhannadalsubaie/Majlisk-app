package com.majlisk.app.model

import org.json.JSONObject

// الدومينو والجاكارو واللودو: حالة اللعبة من الخادم، ومعها "ui" (الحركات المسموحة ونصوصها
// وقراءات اللوحة) محسوبة في الخادم لهذا اللاعب، فالتطبيق يرسم ويعرض الأزرار ويرسل الحركة كما هي.

// ───── الدومينو ─────

data class Tile(val a: Int, val b: Int) {
    fun json(): JSONObject = JSONObject().put("a", a).put("b", b)
    val isDouble get() = a == b
}

/** قطعة على الطاولة: الوجه الخارجي (الطرف الجديد) وأين وُضعت */
data class PlacedTile(val tile: Tile, val seat: Int, val outer: Int, val side: String)

data class DominoHandTile(val tile: Tile, val label: String, val legal: Boolean, val askSide: Boolean)

data class DominoView(
    val phase: String,
    val turn: Int,
    val players: Int,
    val target: Int,
    val scores: List<Int>,
    val line: List<PlacedTile>,
    val handCounts: List<Int>,
    val boneyard: Int,
    /** بصمة آخر حركة (للأصوات) */
    val moveSig: String,
    /** نوع آخر حركة: play / draw / pass */
    val lastKind: String?,
    // من ui
    val myTurn: Boolean,
    val canDraw: Boolean,
    val canPass: Boolean,
    val hand: List<DominoHandTile>,
    val ends: Pair<Int, Int>?,
    val endsText: String,
    val lineText: String,
    val scoreText: String,
    val sideNames: List<String>,
    val mySide: Int,
    val prompt: String,
    /** سجل كل جولة (صكة): رقمها وحركاتها بالترتيب */
    val log: List<Pair<Int, List<String>>> = emptyList(),
    /** من يختار البادئ (بعد فوز فريقه بالصكة) */
    val chooser: Int? = null,
    /** خياراتك لمن يبدأ (أنت أو شريكك) لو الاختيار لك */
    val starterOptions: List<Pair<Int, String>> = emptyList(),
    /** صاحب آخر حركة (-1 لو ما فيه) */
    val lastSeat: Int = -1,
    /** زر «قفلة»: تقدر تعلنها الحين، وهل أعلنتها (normal / double)، ونص القفلة القائمة */
    val canLock: Boolean = false,
    val myLockCall: String? = null,
    val lockText: String = "",
    /** قفلة معلنة الحين (أي لاعب): مقعده ونوعها — للصوت عند كل اللاعبين */
    val lockCallSeat: Int = -1,
    val lockCallDouble: Boolean = false,
    /** نوع نهاية آخر صكة (domino / blocked / lock / lockWrong / ghashim) */
    val handKind: String = "",
) {
    companion object {
        fun parse(s: JSONObject, ui: JSONObject, log: org.json.JSONArray? = null): DominoView {
            val rules = s.optJSONObject("rules") ?: JSONObject()
            val tile = { o: JSONObject? -> Tile(o?.optInt("a") ?: 0, o?.optInt("b") ?: 0) }
            return DominoView(
                phase = s.optString("phase"),
                turn = s.optInt("turn"),
                players = rules.optInt("players", 4),
                target = rules.optInt("target", 100),
                scores = s.optJSONArray("scores").ints(),
                line = s.optJSONArray("line").objects().map { PlacedTile(tile(it.optJSONObject("tile")), it.optInt("seat"), it.optInt("outer"), it.optString("side")) },
                handCounts = s.optJSONArray("hands").mapIndexed { a, i -> a.optJSONArray(i)?.length() ?: 0 },
                boneyard = s.optJSONArray("boneyard")?.length() ?: 0,
                // عدد البنك داخل البصمة: كل سحبة تتغير فيها (لو سحب نفس اللاعب مرتين ورا بعض يطلع الصوت كل مرة)
                moveSig = "${s.opt("lastMove")}|${s.optString("phase")}|${s.optInt("handNo")}|${s.optJSONArray("boneyard")?.length() ?: 0}",
                lastKind = s.optJSONObject("lastMove")?.optString("kind"),
                lastSeat = s.optJSONObject("lastMove")?.optInt("seat", -1) ?: -1,
                canLock = ui.optBoolean("canLock"),
                myLockCall = ui.optString("myLockCall").takeIf { it.isNotEmpty() && it != "null" },
                lockText = ui.optString("lockText"),
                lockCallSeat = s.optJSONObject("lockCall")?.optInt("seat", -1) ?: -1,
                lockCallDouble = s.optJSONObject("lockCall")?.optBoolean("double") == true,
                handKind = s.optJSONObject("lastHand")?.optString("kind").orEmpty(),
                myTurn = ui.optBoolean("myTurn"),
                canDraw = ui.optBoolean("canDraw"),
                canPass = ui.optBoolean("canPass"),
                hand = ui.optJSONArray("hand").objects().map {
                    DominoHandTile(tile(it.optJSONObject("tile")), it.optString("label"), it.optBoolean("legal"), it.optBoolean("askSide"))
                },
                ends = ui.optJSONObject("ends")?.let { it.optInt("left") to it.optInt("right") },
                endsText = ui.optString("endsText"),
                lineText = ui.optString("lineText"),
                scoreText = ui.optString("scoreText"),
                sideNames = ui.optJSONArray("sideNames").mapIndexed { a, i -> a.optString(i) },
                mySide = ui.optInt("mySide", -1),
                prompt = ui.optString("prompt"),
                log = log.objects().map { e -> e.optInt("hand") to e.optJSONArray("lines").mapIndexed { a, i -> a.optString(i) } },
                chooser = s.optIntOrNull("chooser"),
                starterOptions = ui.optJSONArray("starterOptions").objects().map { it.optInt("seat") to it.optString("text") },
            )
        }
    }
}

// ───── الجاكارو ─────

/** zone: home / track / safe — pos: موضع على المسار أو خانة الأمان */
data class Marble(val zone: String, val pos: Int)

data class JackarooCard(val rank: String, val suit: String) {
    fun json(): JSONObject = JSONObject().put("rank", rank).put("suit", suit)
    val red get() = suit == "H" || suit == "D"
    /** اسمها لقارئ الشاشة بدون شرح: الرقم أو الاسم بس (شايب، ولد، 7)، وفي الكمبلكس مع نوعها (ولد هاص) لأن اللون يغيّر حركتها */
    fun spoken(complex: Boolean) = (RANK_NAMES[rank] ?: rank) + if (complex) " ${SUIT_NAMES[suit].orEmpty()}" else ""
    val symbol get() = when (suit) { "S" -> "♠"; "H" -> "♥"; "D" -> "♦"; else -> "♣" }
}

data class JackarooMove(val move: JSONObject, val text: String) {
    /** ترجّع حجر من أحجارك للبيت (نص الخادم يقولها في آخره) */
    val eatsOwn get() = text.endsWith("للبيت")
}
data class JackarooHandCard(val card: JackarooCard, val label: String, val usable: Boolean, val moves: List<JackarooMove>)

/**
 * السبعة على الأرض: moved = null لسا ما مشى شي (options كل حركاتها)،
 * وبعدها moved = الحجر اللي مشى (صاحبه ورقمه)، وleft الباقي، وoptions اللي تكمل
 */
data class SevenRest(val left: Int, val moved: Pair<Int, Int>?, val options: List<JackarooMove>) {
    /** مشى الأول الحين (قبل رد الخادم): مين يقدر يكمل. null = ما بقى عليك شي */
    fun after(move: JSONObject?): SevenRest? {
        val a = move?.optJSONObject("marble")
        if (moved != null || a == null || move.optString("kind") != "forward" || move.optInt("steps") >= 7) return null
        val rest = 7 - move.optInt("steps")
        val id = { x: JSONObject? -> (x?.optInt("owner") ?: -1) to (x?.optInt("index") ?: -1) }
        val next = options.mapNotNull { m ->
            val p = m.move.optJSONArray("parts").objects()
            if (p.size != 2 || id(p[0].optJSONObject("marble")) != id(a) || p[1].optInt("steps") != rest) null
            else JackarooMove(JSONObject().put("kind", "forward").put("marble", p[1].optJSONObject("marble")).put("steps", rest), m.text.split("، و").getOrElse(1) { "" })
        }
        return if (next.size < 2) null else SevenRest(rest, id(a), next)
    }
}

data class JackarooView(
    val phase: String,
    val turn: Int,
    val winnerTeam: Int?,
    val dealNo: Int,
    val segment: Int,
    val marbles: List<List<Marble>>,
    val handCounts: List<Int>,
    val moveSig: String,
    /** آخر حركة موجودة، وكم خطوة مشت (لصوت النقرات) */
    val hasMove: Boolean,
    val lastSteps: Int,
    /** كم حجر انأكل في آخر حركة (لصوت الأكل) */
    val captures: Int = 0,
    /** نوع آخر حركة (back = رجوع ٤، swap = تبديل)، وكم حجر دخل منطقة الأمان (للأصوات) */
    val lastKind: String = "",
    val enteredSafe: Int = 0,
    val myTurn: Boolean,
    val burning: Boolean,
    val hand: List<JackarooHandCard>,
    val boardText: String,
    val oppText: String = "",
    val mineText: String,
    val prompt: String,
    /** الأوراق الملعوبة في هذا التوزيع بالترتيب */
    val pile: List<JackarooCard> = emptyList(),
    /** المقاعد اللي تلعب (لاعبين أو ثلاثة أو أربعة) */
    val active: List<Int> = listOf(0, 1, 2, 3),
    /** فريقين (أربعة لاعبين)؛ غير كذا كل واحد لنفسه */
    val teams: Boolean = true,
    /** الفائز في اللعب الفردي */
    val winner: Int? = null,
    /** السبعة على الأرض وعليك تختار الأحجار */
    val seven: SevenRest? = null,
    /** آخر حركة حجر من السبعة (ما فيها ورقة جديدة) */
    val lastRest: Boolean = false,
) {
    /** أوراق اللفة الحالية في وسط الطاولة: تتجمع حتى عدد اللاعبين، ثم تنمسح وتبدأ اللفة التالية */
    val centerCards: List<JackarooCard> get() = if (pile.isEmpty()) emptyList() else pile.takeLast((pile.size - 1) % active.size.coerceAtLeast(1) + 1)

    /** عدد أحجار لاعب في منطقة الأمان */
    fun safeOf(o: Int) = marbles.getOrNull(o).orEmpty().count { it.zone == "safe" }

    /** عدد أحجار الفريق في منطقة الأمان */
    fun safeCount(team: Int) = listOf(team, team + 2).sumOf { o -> marbles.getOrNull(o).orEmpty().count { it.zone == "safe" } }

    companion object {
        fun parse(s: JSONObject, ui: JSONObject, mySeat: Int?): JackarooView {
            val rules = s.optJSONObject("rules") ?: JSONObject()
            val hands = s.optJSONArray("hands")
            val myCards = mySeat?.let { hands?.optJSONArray(it) }.let { a -> (0 until (a?.length() ?: 0)).map { i -> a!!.optJSONObject(i) } }
                .map { JackarooCard(it?.optString("rank").orEmpty(), it?.optString("suit").orEmpty()) }
            val uiHand = ui.optJSONArray("hand").objects()
            return JackarooView(
                phase = s.optString("phase"),
                turn = s.optInt("turn"),
                winnerTeam = s.optIntOrNull("winnerTeam"),
                active = s.optJSONArray("seats")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: listOf(0, 1, 2, 3),
                teams = s.optBoolean("teams", true) && (s.optJSONArray("seats")?.length() ?: 4) == 4,
                winner = s.optIntOrNull("winner"),
                dealNo = s.optInt("dealNo"),
                segment = rules.optInt("segment", 19),
                marbles = s.optJSONArray("marbles").mapIndexed { a, i ->
                    a.optJSONArray(i).objects().map { Marble(it.optString("zone"), it.optInt("pos")) }
                },
                handCounts = hands.mapIndexed { a, i -> a.optJSONArray(i)?.length() ?: 0 },
                moveSig = "${s.opt("lastMove")}|${s.optInt("dealNo")}|${s.optString("phase")}",
                hasMove = s.optJSONObject("lastMove") != null,
                captures = s.optJSONObject("lastMove")?.optJSONArray("captured")?.length() ?: 0,
                lastKind = s.optJSONObject("lastMove")?.optJSONObject("move")?.optString("kind").orEmpty(),
                enteredSafe = s.optJSONObject("lastMove")?.optJSONArray("enteredSafe")?.length() ?: 0,
                lastSteps = s.optJSONObject("lastMove")?.optJSONObject("move")?.let { m ->
                    when (m.optString("kind")) {
                        "forward", "back", "kingRun" -> m.optInt("steps")
                        "split" -> m.optJSONArray("parts").objects().sumOf { it.optInt("steps") }
                        "out", "swap" -> 1
                        else -> 0
                    }
                } ?: 0,
                myTurn = ui.optBoolean("myTurn"),
                burning = ui.optBoolean("burning"),
                hand = myCards.mapIndexed { i, c ->
                    val h = uiHand.getOrNull(i)
                    JackarooHandCard(
                        c, h?.optString("label").orEmpty(), h?.optBoolean("usable") == true,
                        h?.optJSONArray("moves").objects().map { JackarooMove(it.optJSONObject("move") ?: JSONObject(), it.optString("text")) },
                    )
                },
                boardText = ui.optString("boardText"),
                oppText = ui.optString("oppText"),
                mineText = ui.optString("mineText"),
                prompt = ui.optString("prompt"),
                seven = ui.optJSONObject("seven")?.let { k ->
                    SevenRest(k.optInt("left"), k.optJSONObject("moved")?.let { it.optInt("owner") to it.optInt("index") },
                        k.optJSONArray("options").objects().map { JackarooMove(it.optJSONObject("move") ?: JSONObject(), it.optString("text")) })
                },
                lastRest = s.optJSONObject("lastMove")?.optString("seven") == "rest",
                pile = s.optJSONArray("pile").objects().map { JackarooCard(it.optString("rank"), it.optString("suit")) },
            )
        }
    }
}

// ───── لودو ─────

data class LudoOption(val token: Int, val text: String, val die: Int = 0)

data class LudoView(
    val seats: List<Int>,
    val tokens: List<List<Int>>,
    val turn: Int,
    val phase: String,
    val dice: Int?,
    val lastRoll: Int?,
    /** من رمى آخر رمية */
    val lastSeat: Int?,
    /** آخر رمية من السيرفر (مين وكم) وعدّادها اللي يزيد مع كل رمية */
    val rolledSeat: Int? = null,
    val rolledValue: Int? = null,
    val rollSeq: Int = 0,
    val winner: Int?,
    /** الفردي: اللي خلّصوا أحجارهم بالترتيب (المراكز)، وآخر واحد ينضاف لما تخلص المباراة */
    val finishedOrder: List<Int> = emptyList(),
    val teams: Boolean,
    val moveSig: String,
    /** تحرك حجر في آخر حركة (للصوت) */
    val moved: Boolean,
    /** بصمة آخر حركة، وكم خطوة مشى الحجر */
    val lastSig: String,
    val lastSteps: Int,
    /** كم حجر انأكل في آخر حركة (لصوت الأكل) */
    val captures: Int = 0,
    /** آخر حركة وصّلت حجر المنزل (لصوت الدخول) */
    val finished: Boolean = false,
    /** آخر حركة من السيرفر: أي حجر، من وين لوين، ومين انأكل (الحركة على الشاشة والصوت كلهم منها) */
    val lastOwner: Int = -1, val lastIndex: Int = -1, val lastFrom: Int = -1, val lastTo: Int = -1,
    val lastCaptured: List<Pair<Int, Int>> = emptyList(),
    val myTurn: Boolean,
    val options: List<LudoOption>,
    val movableOwner: Int,
    val boardText: String,
    val mineText: String,
    val prompt: String,
    /** سجل الرميات والحركات بالترتيب */
    val log: List<String> = emptyList(),
    /** قائمة الأماكن: كل لاعب (اسمه ولونه) وأحجاره في أي خانة */
    val positions: List<Triple<String, Int, List<String>>> = emptyList(),
    val turnText: String = "",
    val diceText: String = "",
    val canRoll: Boolean = false,
    /** الأرقام المتجمعة بانتظار الحركة (الستة ومعها اللي بعدها) */
    val pool: List<Int> = emptyList(),
) {
    fun home(owner: Int) = tokens.getOrNull(owner).orEmpty().count { it == FINISH }

    companion object {
        /** المسار 0..50 (51 خانة)، ممر المنزل 51..55 (5 خانات)، المنزل 56 */
        const val FINISH = 56
        const val LAST_TRACK = 50
        val STARTS = listOf(0, 13, 26, 39)
        val SAFE = setOf(0, 8, 13, 21, 26, 34, 39, 47)
        fun absPos(owner: Int, p: Int) = (STARTS[owner] + p) % 52

        fun parse(s: JSONObject, ui: JSONObject, log: org.json.JSONArray? = null): LudoView {
            val last = s.optJSONObject("lastMove")
            return LudoView(
                seats = s.optJSONArray("seats").ints(),
                tokens = s.optJSONArray("tokens").mapIndexed { a, i -> a.optJSONArray(i).ints() },
                turn = s.optInt("turn"),
                phase = s.optString("phase"),
                dice = s.optIntOrNull("dice"),
                lastRoll = last?.optIntOrNull("roll"),
                lastSeat = last?.optIntOrNull("seat"),
                rolledSeat = s.optJSONObject("lastRolled")?.optIntOrNull("seat"),
                rolledValue = s.optJSONObject("lastRolled")?.optIntOrNull("roll"),
                rollSeq = s.optJSONObject("lastRolled")?.optInt("seq") ?: 0,
                winner = s.optIntOrNull("winner"),
                finishedOrder = s.optJSONArray("finishedOrder").ints(),
                teams = s.optJSONObject("rules")?.optBoolean("teams") == true,
                moveSig = "${s.opt("lastMove")}|${s.optInt("turn")}|${s.optString("phase")}|${s.opt("dice")}|${s.opt("pool")}|${s.optJSONObject("lastRolled")?.optInt("seq") ?: 0}",
                moved = last?.optJSONObject("token") != null,
                lastSig = "${s.opt("lastMove")}",
                captures = last?.optJSONArray("captured")?.length() ?: 0,
                lastOwner = last?.optJSONObject("token")?.optInt("owner", -1) ?: -1,
                lastIndex = last?.optJSONObject("token")?.optInt("index", -1) ?: -1,
                lastFrom = if (last == null || last.isNull("from")) -1 else last.optInt("from", -1),
                lastTo = if (last == null || last.isNull("to")) -1 else last.optInt("to", -1),
                lastCaptured = last?.optJSONArray("captured")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let { c -> c.optInt("owner") to c.optInt("index") } } } ?: emptyList(),
                finished = last?.optBoolean("finished") == true,
                lastSteps = last?.let { m ->
                    val from = m.optIntOrNull("from"); val to = m.optIntOrNull("to")
                    if (from == null || to == null) 0 else if (from == -1) 1 else to - from
                } ?: 0,
                myTurn = ui.optBoolean("myTurn"),
                options = ui.optJSONArray("options").objects().map { LudoOption(it.optInt("token"), it.optString("text"), it.optInt("die", s.optInt("dice"))) },
                movableOwner = ui.optInt("movableOwner", -1),
                boardText = ui.optString("boardText"),
                mineText = ui.optString("mineText"),
                prompt = ui.optString("prompt"),
                log = log.mapIndexed { a, i -> a.optString(i) },
                positions = ui.optJSONArray("positions").objects().map { Triple(it.optString("name"), it.optInt("color"), it.optJSONArray("tokens").mapIndexed { a, i -> a.optString(i) }) },
                turnText = ui.optString("turnText"),
                diceText = ui.optString("diceText"),
                canRoll = ui.optBoolean("canRoll"),
                pool = ui.optJSONArray("pool").ints(),
            )
        }
    }
}
