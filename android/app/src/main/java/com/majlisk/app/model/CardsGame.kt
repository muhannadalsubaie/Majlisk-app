package com.majlisk.app.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * ألعاب الورق الجديدة (طرنيب، تريكس، كنكان، شايب): الخادم يرسل لكل لاعب «وش يشوف» بس —
 * أوراقه وأزرار حركاته المسموحة ونصوص قارئ الشاشة — والتطبيق يرسم ويرسل الحركة كما هي.
 */
/** lono: لون ورقة لونو وقيمتها (التطبيق يرسمها بتصميم لونو بدل ورق البلوت) */
data class LonoFace(val c: String, val v: String)

data class CardFace(val id: Int, val r: String, val s: String, val lono: LonoFace? = null) {
    val red: Boolean get() = s == "H" || s == "D"
    val joker: Boolean get() = r == "JK"
    val symbol: String get() = when (s) { "S" -> "♠"; "H" -> "♥"; "D" -> "♦"; "C" -> "♣"; else -> "" }
    /** الرقم على الورقة: A K Q J والأرقام، والجوكر نجمة */
    val short: String get() = if (joker) "★" else r
}

data class CardsSeat(val seat: Int, val name: String, val count: Int, val note: String, val turn: Boolean)
data class CardsPile(val id: String, val title: String, val text: String, val cards: List<CardFace>, val group: String = "")
data class CardsHandCard(val face: CardFace, val label: String, val legal: Boolean, val tip: String = "")
data class CardsButton(val id: String, val label: String, val primary: Boolean, val needsSelection: Boolean)

/** أصوات آخر حركة من الخادم: رقمها يتغير مع كل حركة فيها صوت. win = مقاعد الفائزين لما تخلص المباراة */
data class CardsFx(val n: Int, val keys: List<String>, val win: List<Int>?, val by: Int?)

/** لوحة اللعبة على الطاولة (عقد التريكس، سحب وأرض الكنكان) */
data class CardsBoardStep(val label: String, val state: String)
data class CardsMark(val card: CardFace, val by: String?, val doubled: Boolean = false, val dblBy: String = "")
data class CardsRowInfo(val id: String, val title: String, val text: String, val cards: List<CardFace>, val low: String?, val high: String?, val lowMine: Boolean, val highMine: Boolean)
data class CardsHeap(val count: Int, val can: Boolean, val text: String, val card: CardFace?)
data class CardsProgress(val value: Int, val need: Int, val text: String)
/** الشايب: أوراق اللي تسحب منه (مقلوبة) */
data class CardsDraw(val seat: Int, val name: String, val count: Int)
/** لونو: اللون المطلوب والاتجاه والعقوبة */
data class LonoBoard(val color: String, val dir: Int, val penalty: Int)
/** 99 الحركة: المجموع والاتجاه */
data class N99Total(val value: Int, val dir: Int, val lives: Int)
/** فاركل: نرد اللي عليه الدور */
data class FarkleDice(
    val seat: Int, val name: String, val values: List<Int>, val held: List<Boolean>, val scoring: List<Boolean>, val kept: List<Int>,
    val turnPts: Int, val sel: Int, val can: Boolean, val farkle: Boolean, val hot: Boolean, val rolls: Int, val labels: List<String>,
)
/** سكوبا: المأكول لكل جهة */
data class ScopaTaken(val name: String, val count: Int, val scopas: Int, val text: String)
data class CardsBoardInfo(
    val title: String, val sub: String, val tone: String,
    val steps: List<CardsBoardStep>, val counter: String, val marks: List<CardsMark>, val rows: List<CardsRowInfo>,
    val stock: CardsHeap?, val discard: CardsHeap?, val progress: CardsProgress?, val read: String,
    val draw: CardsDraw? = null,
    val lono: LonoBoard? = null,
    val total: N99Total? = null,
    val dice: FarkleDice? = null,
    val ground: List<CardFace> = emptyList(),
    val groundSel: Set<Int> = emptySet(),
    val taken: List<ScopaTaken> = emptyList(),
    val lastCapSeat: Int? = null,
    val lastCapScopa: Boolean = false,
    val lastCapCards: List<CardFace> = emptyList(),
    val lastCapKey: String = "",
)

data class CardsView(
    val game: String,
    val over: Boolean,
    val myTurn: Boolean,
    val prompt: String,
    val status: String,
    val scores: List<Pair<String, Int>>,
    val seats: List<CardsSeat>,
    val center: List<Pair<Int, CardFace>>,
    /** الأكلة اكتملت: تنعرض لحظة وتنشال */
    val centerDone: Boolean,
    val piles: List<CardsPile>,
    val hand: List<CardsHandCard>,
    val select: Boolean,
    val buttons: List<CardsButton>,
    val readUp: String,
    val readDown: String,
    val readLeft: String,
    val readRight: String,
    val fx: CardsFx?,
    val board: CardsBoardInfo?,
    /** كشف جنب الأسماء (التريكس فرق: مين معه رقم ٢): يتعرض طول ما هو موجود */
    val revealKey: String = "",
    val reveal: Map<Int, List<CardFace>> = emptyMap(),
    /** نص الكشف لكل لاعب (لقارئ الشاشة) */
    val revealText: Map<Int, String> = emptyMap(),
    /** الشطرنج: اللوحة وحركاتك المسموحة */
    val chess: ChessView? = null,
    /** البلياردو: الطاولة وآخر ضربة */
    val pool: PoolView? = null,
) {
    companion object {
        private fun face(o: JSONObject?) = CardFace(o?.optInt("id") ?: 0, o?.optString("r").orEmpty(), o?.optString("s").orEmpty(),
            o?.optJSONObject("lono")?.let { LonoFace(it.optString("c"), it.optString("v")) })
        private fun ints(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optInt(it) }
        private fun bools(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optBoolean(it) }
        private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
        private fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

        fun parse(c: JSONObject): CardsView {
            val u = c.optJSONObject("ui") ?: JSONObject()
            val reads = u.optJSONObject("reads") ?: JSONObject()
            return CardsView(
                game = c.optString("game"),
                over = c.optBoolean("over"),
                myTurn = u.optBoolean("myTurn"),
                prompt = u.optString("prompt"),
                status = u.optString("status"),
                scores = u.optJSONArray("scores").objs().map { it.optString("name") to it.optInt("value") }.let { all ->
                    // ثلاث فرق: الخادم يرسل رقم لكل مقعد وعدد الفرق، نجمعها رقم واحد لكل فريق
                    val k = u.optInt("teams")
                    if (k > 1 && all.size > k && all.size % k == 0) (0 until k).map { t -> all.filterIndexed { i, _ -> i % k == t }.joinToString(" و") { it.first } to all[t].second } else all
                },
                seats = u.optJSONArray("seats").objs().map { CardsSeat(it.optInt("seat"), it.optString("name"), it.optInt("count"), it.optString("note"), it.optBoolean("turn")) },
                center = u.optJSONArray("center").objs().map { it.optInt("seat") to face(it.optJSONObject("card")) },
                centerDone = u.optBoolean("centerDone"),
                piles = u.optJSONArray("piles").objs().map { p -> CardsPile(p.optString("id"), p.optString("title"), p.optString("text"), p.optJSONArray("cards").objs().map { face(it) }, p.optString("group")) },
                board = u.optJSONObject("board")?.let { b ->
                    fun heap(o: JSONObject?) = o?.let { CardsHeap(it.optInt("count"), it.optBoolean("can"), it.optString("text"), it.optJSONObject("card")?.let { c -> face(c) }) }
                    CardsBoardInfo(
                        title = b.optString("title"), sub = b.optString("sub"), tone = b.optString("tone"),
                        steps = b.optJSONArray("steps").objs().map { CardsBoardStep(it.optString("label"), it.optString("state")) },
                        counter = b.optString("counter"),
                        marks = b.optJSONArray("marks").objs().map { CardsMark(face(it.optJSONObject("card")), if (it.isNull("by")) null else it.optString("by"), it.optBoolean("doubled"), it.optString("dblBy")) },
                        rows = b.optJSONArray("rows").objs().map { r ->
                            CardsRowInfo(r.optString("id"), r.optString("title"), r.optString("text"), r.optJSONArray("cards").objs().map { face(it) },
                                if (r.isNull("low")) null else r.optString("low"), if (r.isNull("high")) null else r.optString("high"), r.optBoolean("lowMine"), r.optBoolean("highMine"))
                        },
                        stock = heap(b.optJSONObject("stock")), discard = heap(b.optJSONObject("discard")),
                        progress = b.optJSONObject("progress")?.let { CardsProgress(it.optInt("value"), it.optInt("need"), it.optString("text")) },
                        read = b.optString("read"),
                        draw = b.optJSONObject("draw")?.let { CardsDraw(it.optInt("seat"), it.optString("name"), it.optInt("count")) },
                        lono = b.optJSONObject("lono")?.let { LonoBoard(it.optString("color"), it.optInt("dir", 1), it.optInt("penalty")) },
                        total = b.optJSONObject("total")?.let { N99Total(it.optInt("value"), it.optInt("dir", 1), it.optInt("lives")) },
                        dice = b.optJSONObject("dice")?.let { d ->
                            FarkleDice(d.optInt("seat"), d.optString("name"), ints(d.optJSONArray("values")), bools(d.optJSONArray("held")), bools(d.optJSONArray("scoring")),
                                ints(d.optJSONArray("kept")), d.optInt("turnPts"), d.optInt("sel"), d.optBoolean("can"), d.optBoolean("farkle"), d.optBoolean("hot"),
                                d.optInt("rolls"), strs(d.optJSONArray("labels")))
                        },
                        ground = b.optJSONArray("ground").objs().map { face(it) },
                        groundSel = ints(b.optJSONArray("groundSel")).toSet(),
                        taken = b.optJSONArray("taken").objs().map { ScopaTaken(it.optString("name"), it.optInt("count"), it.optInt("scopas"), it.optString("text")) },
                        lastCapSeat = b.optJSONObject("lastCap")?.optInt("seat"),
                        lastCapScopa = b.optJSONObject("lastCap")?.optBoolean("scopa") == true,
                        lastCapCards = b.optJSONObject("lastCap")?.optJSONArray("cards").objs().map { face(it) },
                        lastCapKey = b.optJSONObject("lastCap")?.optString("key").orEmpty(),
                    )
                },
                revealKey = u.optJSONObject("reveal")?.optString("key").orEmpty(),
                reveal = u.optJSONObject("reveal")?.optJSONArray("items").objs().associate { it.optInt("seat") to it.optJSONArray("cards").objs().map { c -> face(c) } },
                revealText = u.optJSONObject("reveal")?.optJSONArray("items").objs().associate { it.optInt("seat") to it.optString("text") },
                hand = u.optJSONArray("hand").objs().map { CardsHandCard(face(it), it.optString("label"), it.optBoolean("legal"), it.optString("tip")) },
                select = u.optBoolean("select"),
                buttons = u.optJSONArray("buttons").objs().map { CardsButton(it.optString("id"), it.optString("label"), it.optBoolean("primary"), it.optBoolean("needsSelection")) },
                readUp = reads.optString("up"),
                readDown = reads.optString("down"),
                readLeft = reads.optString("left"),
                readRight = reads.optString("right"),
                chess = u.optJSONObject("chess")?.let { ch ->
                    val b = ch.optJSONArray("board")
                    ChessView(
                        board = (0 until 64).map { i -> if (b == null || b.isNull(i)) null else b.optString(i).ifEmpty { null } },
                        color = if (ch.isNull("color") || !ch.has("color")) null else ch.optInt("color"),
                        moves = ch.optJSONArray("moves").objs().map { ChessMoveOpt(it.optInt("from"), it.optInt("to"), it.optString("promo").ifEmpty { null }, it.optString("id")) },
                        lastFrom = ch.optJSONObject("last")?.optInt("from"),
                        lastTo = ch.optJSONObject("last")?.optInt("to"),
                        check = if (ch.isNull("check") || !ch.has("check")) null else ch.optInt("check"),
                        side = ch.optInt("side"),
                        taken = ch.optJSONArray("taken").let { t -> (0..1).map { k -> t?.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty() } },
                    )
                },
                pool = u.optJSONObject("pool")?.let { PoolView.parse(it) },
                fx = c.optJSONObject("fx")?.let { f ->
                    CardsFx(
                        f.optInt("n"),
                        f.optJSONArray("keys")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                        f.optJSONArray("win")?.let { a -> (0 until a.length()).map { a.optInt(it) } },
                        if (f.has("by")) f.optInt("by") else null,
                    )
                },
            )
        }
    }
}

/** الشطرنج: حركة مسموحة (من، إلى، ترقية، ومعرّفها اللي ينرسل) */
data class ChessMoveOpt(val from: Int, val to: Int, val promo: String?, val id: String)

/** الشطرنج: ٦٤ مربع (الصف ٠ = الصف 1 جهة الأبيض)، والقطعة «wK» = ملك أبيض. color: لونك (null مشاهد) */
data class ChessView(
    val board: List<String?>,
    val color: Int?,
    val moves: List<ChessMoveOpt>,
    val lastFrom: Int?,
    val lastTo: Int?,
    val check: Int?,
    val side: Int,
    val taken: List<List<String>>,
) {
    /** التبييت: الملك ينتقل مربعين */
    fun isCastle(m: ChessMoveOpt) = board[m.from]?.endsWith("K") == true && kotlin.math.abs(m.to - m.from) == 2
    /** الأخذ بالتجاوز: الجندي يغيّر عموده لمربع فاضي */
    private fun isPassant(m: ChessMoveOpt) = board[m.from]?.endsWith("P") == true && m.from % 8 != m.to % 8 && board[m.to] == null
    fun isCapture(m: ChessMoveOpt) = board[m.to] != null || isPassant(m)

    /** اللوحة بعد حركتك (نفس play في الخادم) */
    fun after(m: ChessMoveOpt): ChessView {
        val b = board.toMutableList()
        val p = b[m.from] ?: return this
        if (isPassant(m)) b[m.from / 8 * 8 + m.to % 8] = null
        b[m.to] = if (m.promo != null) "${p[0]}${m.promo}" else p
        b[m.from] = null
        if (isCastle(m)) { val (from, to) = castleRook(m.from, m.to); b[to] = b[from]; b[from] = null }
        // القطع المأخوذة: الناقص من كل لون عن البداية
        val lost = listOf('w', 'b').map { col -> START.flatMap { (t, n) -> List((n - b.count { it == "$col$t" }).coerceAtLeast(0)) { t } } }
        return copy(board = b, moves = emptyList(), lastFrom = m.from, lastTo = m.to, check = null, side = 1 - side, taken = lost)
    }

    companion object {
        private val START = listOf("Q" to 1, "R" to 2, "B" to 2, "N" to 2, "P" to 8)
        val VALUE = mapOf("P" to 1, "N" to 3, "B" to 3, "R" to 5, "Q" to 9)
        /** قلعة التبييت: من وين لوين */
        fun castleRook(from: Int, to: Int) = if (to > from) to + 1 to to - 1 else to - 2 to to + 1
    }
}

/** البلياردو: كورة ومكانها بالمتر، ونصوصها لقارئ الشاشة (الطريق، أقرب جيب، مكانها داخل المربع) */
data class PoolBall(val n: Int, val x: Float, val y: Float, val name: String, val mine: Boolean, val way: String, val near: String, val at: String)
data class PoolSound(val t: Float, val kind: String, val x: Float, val v: Float)
data class PoolView(
    val balls: List<PoolBall>,
    val info: List<String>,
    val me: Int?,
    val turn: Int,
    val no: Int,
    val practice: Boolean,
    val can: Boolean,
    /** البيضاء بيدك: kitchen ورا الخط، any أي مكان */
    val hand: String?,
    /** لازم تحدد جيب السوداء */
    val call: Boolean,
    val undo: Boolean,
    val pockets: List<String>,
    val all: String,
    val last: Shot?,
) {
    /** آخر ضربة: الكور قبلها، ومسار كل كورة (وقت، س، ص)، والأصوات، والوصف */
    class Shot(
        val seat: Int, val angle: Float, val power: Float, val dur: Float,
        val before: List<Triple<Int, Float, Float>>, val path: List<Pair<Int, FloatArray>>, val potted: List<Pair<Int, Int>>,
        val text: String, val sounds: List<PoolSound>,
        /** متى تأكد الفاول (ثواني من الضربة)، وبدونه لما توقف الكور */
        val foulAt: Float? = null,
    )
    companion object {
        private fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        private fun JSONArray?.strs(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
        private fun JSONObject.f(k: String) = optDouble(k, 0.0).toFloat()
        fun parse(p: JSONObject) = PoolView(
            balls = p.optJSONArray("balls").objs().map { PoolBall(it.optInt("n"), it.f("x"), it.f("y"), it.optString("name"), it.optBoolean("mine"), it.optString("way"), it.optString("near"), it.optString("at")) },
            info = p.optJSONArray("info").strs(),
            me = if (p.isNull("me")) null else p.optInt("me"),
            turn = p.optInt("turn"), no = p.optInt("no"), practice = p.optBoolean("practice"), can = p.optBoolean("can"),
            hand = if (p.isNull("hand")) null else p.optString("hand"), call = p.optBoolean("call"), undo = p.optBoolean("undo"),
            pockets = p.optJSONArray("pockets").strs(), all = p.optString("all"),
            last = p.optJSONObject("last")?.let { l ->
                Shot(l.optInt("seat"), l.f("angle"), l.f("power"), l.f("dur"),
                    l.optJSONArray("before").objs().map { Triple(it.optInt("n"), it.f("x"), it.f("y")) },
                    l.optJSONArray("path").objs().map { o -> val a = o.optJSONArray("pts"); o.optInt("n") to FloatArray(a?.length() ?: 0) { a!!.optDouble(it).toFloat() } }.filter { it.second.size >= 3 },
                    l.optJSONArray("potted").objs().map { it.optInt("n") to it.optInt("p") }, l.optString("text"),
                    l.optJSONArray("sounds").objs().map { PoolSound(it.f("t"), it.optString("k"), it.f("x"), it.f("v")) },
                    if (l.has("foulAt")) l.f("foulAt") else null)
            },
        )
    }
}
