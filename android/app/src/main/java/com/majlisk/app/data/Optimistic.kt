package com.majlisk.app.data

import com.majlisk.app.model.Card
import com.majlisk.app.model.ChessView
import com.majlisk.app.model.JackarooCard
import com.majlisk.app.model.PlayedCard
import com.majlisk.app.model.TableView
import com.majlisk.app.model.Tile
import org.json.JSONObject

/**
 * اللعب الفوري: لما تلعب ورقة أو قطعة تطلع من يدك على طول (والبلوت تنحط في الأرض) مع صوتها،
 * بدون انتظار رد الخادم. الخادم يتأكد بعدها: لو قبلها توصل حالته وتكمّل، ولو رفضها ترجع الورقة ليدك.
 *
 * يرجع دالة تطبّق الحركة على أي حالة (null لو الحركة ما تنطبق عليها: انلعبت فعلاً أو ما عادت مسموحة).
 * null من البداية لو هالحركة ما لها لعب فوري (المزايدة، النرد، ...).
 */
object Optimistic {
    fun patch(view: TableView, msg: JSONObject): ((TableView) -> TableView?)? {
        val seat = view.mySeat ?: return null
        val action = msg.optJSONObject("action") ?: return null
        // الشطرنج: القطعة تمشي وقت الضغط
        if (msg.optString("type") == "cards") return chess(view, action)
        if (action.optString("type") != "play") return null
        return when (msg.optString("type")) {
            "action" -> {
                val c = action.optJSONObject("card") ?: return null
                val card = Card(c.optString("suit"), c.optString("rank"))
                val f = { v: TableView ->
                    val g = v.game
                    if (g == null || g.phase != "playing" || card !in g.myHand || card !in g.actions.legal || g.trick.size >= 4) null
                    else v.copy(game = g.copy(
                        myHand = g.myHand - card,
                        trick = g.trick + PlayedCard(seat, card),
                        handCounts = g.handCounts.mapIndexed { i, n -> if (i == seat) (n - 1).coerceAtLeast(0) else n },
                        actions = g.actions.copy(legal = emptyList(), canSawa = false),
                    ))
                }
                // صوتها يطلع من مقارنة الحالات (GameSoundTracker): الحالة الفورية فيها الورقة في الأرض
                f.takeIf { it(view) != null }
            }
            "domino" -> {
                val t = action.optJSONObject("tile") ?: return null
                val tile = Tile(t.optInt("a"), t.optInt("b"))
                val f = { v: TableView ->
                    val d = v.domino
                    if (d == null || !d.myTurn || d.hand.none { it.tile == tile && it.legal }) null
                    else v.copy(domino = d.copy(
                        hand = d.hand.filterNot { it.tile == tile },
                        handCounts = d.handCounts.mapIndexed { i, n -> if (i == seat) (n - 1).coerceAtLeast(0) else n },
                        myTurn = false, canDraw = false, canPass = false, prompt = "",
                    ))
                }
                f.takeIf { it(view) != null }?.also { Sounds.dominoTile(); Sounds.markLocal("domino") }
            }
            "jackaroo" -> {
                val c = action.optJSONObject("card") ?: return null
                val card = JackarooCard(c.optString("rank"), c.optString("suit"))
                val move = action.optJSONObject("move")
                val sevenDown = view.jackaroo?.seven != null
                val second = view.jackaroo?.seven?.moved != null
                val f = { v: TableView ->
                    val j = v.jackaroo
                    val i = j?.hand?.indexOfFirst { it.card == card && it.usable } ?: -1
                    val k = j?.seven
                    // حجر من السبعة اللي على الأرض: تبقى أزرار اللي يكمل، وإلا تتسكر على طول
                    if (sevenDown) { if (j == null || k == null || (k.moved != null) != second) null else v.copy(jackaroo = j.copy(seven = k.after(move), myTurn = false, prompt = "")) }
                    else if (j == null || !j.myTurn || i < 0) null
                    else v.copy(jackaroo = j.copy(
                        hand = j.hand.filterIndexed { k, _ -> k != i },
                        handCounts = j.handCounts.mapIndexed { k, n -> if (k == seat) (n - 1).coerceAtLeast(0) else n },
                        myTurn = false, prompt = "",
                        // السبعة نزلت: أزرار الأحجار تطلع على طول
                        seven = if (move?.optString("kind") == "open") com.majlisk.app.model.SevenRest(7, null, j.hand[i].moves) else null,
                        pile = j.pile + card,
                    ))
                }
                f.takeIf { it(view) != null }?.also { if (!sevenDown) Sounds.jackarooCard(); Sounds.markLocal("jackaroo") }
            }
            else -> null
        }
    }

    /** الحركة زرها «m:…»: ننفذها على اللوحة (مع التبييت والأخذ بالتجاوز والترقية)، والخادم يأكدها ويرسل الكش والساعة */
    private fun chess(view: TableView, action: JSONObject): ((TableView) -> TableView?)? {
        val id = action.optString("id")
        if (action.optString("op") != "button" || !id.startsWith("m:")) return null
        val f = { v: TableView ->
            val c = v.cards
            val ch = c?.chess
            val m = ch?.moves?.firstOrNull { it.id == id }
            val me = ch?.color
            if (c == null || ch == null || m == null || me == null || !c.myTurn) null
            else {
                val next = ch.after(m)
                val turn = c.scores.getOrNull(1 - me)?.first
                val status = if (turn == null) "" else "دور $turn"
                val now = System.currentTimeMillis()
                v.copy(
                    cards = c.copy(
                        myTurn = false, prompt = "", status = status, readUp = status, chess = next,
                        scores = c.scores.mapIndexed { i, s -> s.first to next.taken.getOrElse(1 - i) { emptyList() }.sumOf { ChessView.VALUE[it] ?: 0 } },
                        seats = c.seats.mapIndexed { i, s -> s.copy(turn = i == 1 - me) },
                        buttons = c.buttons.filter { it.id != "drawYes" && it.id != "drawNo" },
                    ),
                    // ساعتك توقف وساعة الخصم تمشي (والخادم يصححها لما يرد)
                    chessLeft = if (v.chessSide == me) v.chessLeft.mapIndexed { i, ms -> if (i == me) (ms - (now - v.chessAt)).coerceAtLeast(0) else ms } else v.chessLeft,
                    chessSide = if (v.chessSide == me) 1 - me else v.chessSide,
                    chessAt = if (v.chessSide == me) now else v.chessAt,
                )
            }
        }
        if (f(view) == null) return null
        val ch = view.cards?.chess ?: return null
        val m = ch.moves.first { it.id == id }
        // نفس صوت الخادم لهالحركة (ولما يوصل رده ما نعيده)
        Sounds.cardsFx(listOf(if (ch.isCastle(m)) "ch-castle" else if (m.promo != null) "ch-promote" else if (ch.isCapture(m)) "ch-capture" else "ch-move"), null)
        Sounds.markLocal("chess")
        return f
    }
}
