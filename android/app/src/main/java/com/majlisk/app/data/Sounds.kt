package com.majlisk.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import com.majlisk.app.MajliskApp
import android.os.Handler
import android.os.Looper
import kotlin.random.Random

/**
 * مؤثرات اللعبة (حزم Kenney، رخصة CC0) — نفس أصوات التطبيق الحالي وتوقيتها.
 * تحترم "كتم عام لجميع الأصوات"، ومعتدلة حتى لا تغطي قارئ الشاشة.
 */
object Sounds {
    /** الوقت بين طقطقة كل خطوة يمشيها الحجر (نفس مهلة الخادم: الدور ما ينتقل لين يوصل الحجر) */
    const val STEP_GAP = 0.22
    /** أصوات اللعبة العادية، ونسخة منها على قناة المكالمات (وقت المحادثة الصوتية) */
    private lateinit var gamePool: SoundPool
    private lateinit var callPool: SoundPool
    private val gameIds = HashMap<String, Int>()
    private val callIds = HashMap<String, Int>()
    /** وقت المحادثة الصوتية: أصوات اللعبة على قناة المكالمات، بنفس مستوى أصوات اللاعبين،
     *  وإلغاء الصدى في الجوال يلغيها من الميكروفون فما يسمعها الباقين منك */
    @Volatile private var inCall = false
    private val pool get() = if (inCall) callPool else gamePool
    private val ids get() = if (inCall) callIds else gameIds
    fun callMode(on: Boolean) { inCall = on }
    private val main = Handler(Looper.getMainLooper())
    private val recent = HashMap<String, Long>()

    private val FILES = listOf(
        "card1", "card2", "card3", "card4", "slam",
        "shove1", "shove2", "shove3", "shove4", "shuffle", "fan", "chips1", "chips2", "collide",
        "knock1", "cup1", "trick-collect", "chips3", "chips4", "chips5", "chips6",
        "collide2", "collide3", "collide4", "lay1", "lay2", "handle1", "match-win", "match-lose", "kaboot", "bid",
        "app-open", "table-join", "table-leave", "proj-sira", "proj-fifty", "bid-sun", "voice-join", "voice-leave",
        "voice-pass", "voice-wala", "voice-sun", "voice-hokm", "voice-hokm2", "voice-ashkal",
        "voice-double", "voice-three", "voice-four", "voice-gahwa", "voice-locked", "voice-open", "voice-turn", "voice-qablak", "proj-hundred", "proj-400",
        "voice-confirm", "voice-hokm2-S", "voice-hokm2-H", "voice-hokm2-C", "voice-hokm2-D", "mic-on", "mic-off",
        "domino-shuffle", "domino-tile", "dice", "step1", "step2", "marble1", "marble2", "deal", "capture", "jackaroo-card", "voice-first", "voice-second", "voice-paper", "voice-sawa", "voice-ekka", "domino-end", "proj-baloot", "trump-cut", "hand-end",
        "illegal", "voice-invite", "invite-in", "notify", "join-request", "chat-msg", "jk-home", "ludo-home", "jk-back", "jk-swap", "proj-reveal",
        // تغيير اللعبة، وجلّة الدومينو، والتسجيلة صحيحة وغلط
        "game-change", "owner-change", "domino-pass", "qaid-right", "qaid-wrong", "domino-last", "domino-draw", "domino-lock", "domino-lock-normal", "domino-lock-double", "domino-ghashim",
        // ألعاب الورق الجديدة: الأصوات اللي اختارها صاحب التطبيق
        "c-shuffle", "c-deal", "c-card", "c-collect", "c-round", "c-win", "c-lose", "c-bid", "c-pass", "c-cut", "c-kaboot", "c-contract", "c-row", "c-draw", "c-take", "c-meld", "c-layoff", "c-open", "c-hand", "c-pair", "c-shayeb", "c-trump", "c-undo", "c-trix-king", "c-trix-queen", "c-trix-jack", "c-trix-finish", "c-konkan-3", "c-konkan-2", "c-konkan-1",
        // لونو و99 وفاركل وسكوبا والشطرنج (اختارها صاحب التطبيق)
        "lono-play", "lono-draw", "lono-skip", "lono-reverse", "lono-penalty", "lono-d2", "lono-d4", "lono-wild", "lono-call", "lono-caught", "lono-challenge",
        "n99-play", "n99-danger", "n99-king", "n99-pass", "n99-minus", "n99-bust", "n99-out", "n99-reverse", "n99-st-hit", "n99-st-lose", "n99-st-pass",
        "fk-roll", "fk-select", "fk-bank", "fk-farkle", "fk-hot", "fk-combo", "fk-entry", "fk-final",
        "sc-deal", "sc-scopa", "sc-play", "sc-capture", "sc-settebello", "sc-score",
        "ch-check", "ch-time", "ch-move", "ch-capture", "ch-mate", "ch-castle", "ch-promote", "new-win", "new-lose",
        // البلياردو (تسجيلات CC0 من freesound، ونغمات التصويب)
        "pl-cue", "pl-ball", "pl-rail", "pl-pocket", "pl-rack", "pl-center", "pl-off", "pl-wrong", "pl-foul", "pl-tick",
    ) + (1..17).map { "pl-row$it" } + (1..13).flatMap { listOf("steps-$it", "marbles-$it") }
    private val loaded = HashSet<Int>()
    private var openPending = false

    fun init(c: Context) {
        gamePool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
        callPool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
        val pool = gamePool
        val ids = gameIds
        // نغمة الفتح قد تُطلب قبل اكتمال تحميلها: تُشغَّل لحظة جاهزيتها
        pool.setOnLoadCompleteListener { p, id, status ->
            if (status != 0) return@setOnLoadCompleteListener
            loaded += id
            if (openPending && id == ids["app-open"]) { openPending = false; if (!mediaZero() && !Prefs.muted && Prefs.soundOn(SoundGroup.GAME)) { val g = 0.8f * level(SoundGroup.GAME); p.play(id, g, g, 1, 0, 1f) } }
        }
        for (name in FILES) {
            runCatching { c.assets.openFd("sounds/$name.mp3").use { ids[name] = pool.load(it, 1) } }
            runCatching { c.assets.openFd("sounds/$name.mp3").use { callIds[name] = callPool.load(it, 1) } }
        }
    }

    private val audio by lazy { MajliskApp.instance.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    /** صوت الوسائط صفر: ما نشغّل شي (الصوت ما ينسمع، بس تشغيل السماعة نفسه يطلع «تك») */
    private fun mediaZero() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    private fun play(name: String, at: Double = 0.0, gain: Float = 0.8f, rate: Float = 1f, vary: Boolean = true, pan: Float = 0f) {
        if (Prefs.muted) return
        // مجموعة الصوت (الإعدادات): مطفية = ما يطلع، وإلا بمستواها
        val group = SoundGroup.of(name)
        if (!Prefs.soundOn(group)) return
        val id = ids[name] ?: return
        val r = (rate * if (vary) 0.95f + Random.nextFloat() * 0.1f else 1f).coerceIn(0.5f, 2f)
        val g = (gain * level(group)).coerceIn(0f, 1f)
        // pan: من اليسار (-1) لليمين (1)
        val run = Runnable { if (inCall || !mediaZero()) pool.play(id, g * (1 - pan).coerceIn(0.12f, 1f), g * (1 + pan).coerceIn(0.12f, 1f), 1, 0, r) }
        if (at <= 0) run.run() else main.postDelayed(run, (at * 1000).toLong())
    }

    /** صوت من الطاولة بعد لحظة (سحب الأكلة، نهاية الجولة…) */
    fun after(ms: Long, f: () -> Unit) { main.postDelayed({ f() }, ms) }
    fun after(ms: Long, r: Runnable) { main.postDelayed(r, ms) }
    fun cancel(r: Runnable) = main.removeCallbacks(r)
    /** طلع من الطاولة: الأصوات المؤجلة منها ما تطلع له وهو برا */
    fun leftTable() = main.removeCallbacksAndMessages(null)

    /** مستوى المؤثرات من الإعدادات: الملفات مرفوعة ٣ ديسيبل، فـ70% = المستوى الأصلي و100% = أعلى منه بـ30% */
    private fun level(group: SoundGroup) = Prefs.soundVolume(group) / 100f

    /** تجربة المستوى بعد تحريك الشريط في الإعدادات */
    fun preview() = play("card1", gain = 1f, vary = false)
    /** تجربة مستوى مجموعة بعد تحريك شريطها في الإعدادات */
    fun preview(group: SoundGroup) = play(group.sample, gain = 1f, vary = false)

    private fun pick(vararg names: String) = names[Random.nextInt(names.size)]

    /** صوت المزايدة يُشغَّل فوراً عند ضغطة صاحبه، ثم يصل التحديث من الخادم: لا نكرره */
    private fun once(kind: String): Boolean {
        val now = System.currentTimeMillis()
        if (now - (recent[kind] ?: 0) < 2500) return false
        recent[kind] = now
        return true
    }

    /** التوزيع: ثماني أوراق متتالية بدون خلط (أول التوزيع وباقي الورق) */
    @Suppress("UNUSED_PARAMETER")
    fun deal(newHand: Boolean) = play("deal", gain = 1f, vary = false)

    /** أكل حجر خصم (اللودو والجاكارو): نفس الصوت للعبتين */
    fun capture(at: Double = 0.0) = play("capture", at = at, gain = 1f, vary = false)

    /** نغمة فتح التطبيق (قانون بمقام الراست) */
    // صوت الوسائط صفر: ما تشتغل (كان يطلع «تك» من تشغيل السماعة). الصامت والهزاز ما يكتمونها: صوت الوسائط هو اللي يحكم
    fun appOpen() {
        if (mediaZero()) return
        val id = ids["app-open"] ?: return
        if (id in loaded) play("app-open", vary = false) else openPending = true
    }

    /** لاعب انضم للطاولة أو رجع اتصاله (هارب يطلع) / غادرها أو انقطع اتصاله (فقاعتان تنزلان) */
    fun tableJoin() = play("table-join", gain = 0.7f, vary = false)
    fun tableLeave() = play("table-leave", gain = 0.7f, vary = false)

    /** كلمات المزايدة والدبل منطوقة بالترتيب (من الخادم): حكم، صن، بس، ولا، دبل، مقفل... */
    fun voices(keys: List<String>) {
        keys.forEachIndexed { i, k -> play("voice-$k", at = i * 0.7, gain = 1f, vary = false) }
    }

    /** الدومينو: خلط القطع عند التوزيع، وطقة القطعة على الطاولة */
    fun dominoShuffle() = play("domino-shuffle", gain = 1f, vary = false)
    /** لعب فوري: صوت حركتك اشتغل وقت الضغط، فما يتكرر لما توصل حالة الخادم (خلال ٤ ثوانٍ) */
    private val local = HashMap<String, Long>()
    fun markLocal(kind: String) { local[kind] = System.currentTimeMillis() }
    fun clearLocal() { local.clear() }
    fun consumeLocal(kind: String): Boolean {
        val at = local.remove(kind) ?: return false
        return System.currentTimeMillis() - at < 4_000
    }

    fun dominoTile() = play("domino-tile", gain = 1f)
    /** الدومينو: لاعب جلا (ما عنده قطعة تصلح) */
    /** الدومينو: ضغطت زر «قفلة» / اختيار عادي أو دبل (لكل اللاعبين) / قفلة غشيم */
    fun dominoLock() = play("domino-lock", gain = 1f, vary = false)
    fun dominoLockKind(double: Boolean) = play(if (double) "domino-lock-double" else "domino-lock-normal", gain = 1f, vary = false)
    /** الدومينو: لاعب ثاني أعلن قفلة — الكل يسمع «قفلة» ثم نوعها (عادي أو دبل) */
    fun dominoLockCall(double: Boolean) { play("domino-lock", gain = 1f, vary = false); play(if (double) "domino-lock-double" else "domino-lock-normal", at = 0.7, gain = 1f, vary = false) }
    fun dominoGhashim(at: Double = 0.0) = play("domino-ghashim", at = at, gain = 1f, vary = false)
    /** الدومينو: سحب حجر من البنك */
    fun dominoDraw() = play("domino-draw", gain = 1f)
    fun dominoPass() = play("domino-pass", gain = 1f, vary = false)
    /** الدومينو: لاعب لعب القطعة اللي قبل الأخيرة (بقت معه قطعة وحدة) */
    fun dominoLast(at: Double = 0.0) = play("domino-last", at = at, gain = 1f, vary = false)
    /** تغيّرت اللعبة داخل الطاولة */
    fun gameChange() = play("game-change", gain = 0.9f, vary = false)
    /** انتقلت ملكية الطاولة لأحد ثاني */
    fun ownerChange() = play("owner-change", gain = 0.9f, vary = false)
    /** القيد: التسجيلة صحيحة أو غلط */
    fun qaid(correct: Boolean) = play(if (correct) "qaid-right" else "qaid-wrong", gain = 0.9f, vary = false)
    /** نهاية الصكة في الدومينو: هارب هادئ */
    fun dominoEnd(at: Double = 0.0) = play("domino-end", at = at, gain = 1f, vary = false)
    /** الجاكارو: صوت وضع الورقة */
    fun jackarooCard() = play("jackaroo-card", gain = 1f)
    /** لودو: رمي النرد */
    fun dice() = play("dice", gain = 0.9f)

    /** مشي الحجر في اللودو: نقرة لكل خطوة */
    // النقرة الوحدة قصيرة جداً (٥٠ جزء من الألف من الثانية): تشغيلها نقرة نقرة كان يضيّع أغلبها في أندرويد
    // (تنسمع نقرة وحدة أو ولا شي). الحين كل عدد خطوات ملف واحد جاهز فيه النقرات كلها بنفس التوقيت
    fun steps(n: Int, at: Double = 0.0) = play("steps-${n.coerceIn(1, 13)}", at = at, gain = 0.9f, vary = false)
    /** مشي حجر الجاكارو: نقرة خفيفة لكل خطوة (غير صوت اللودو) */
    fun marbleSteps(n: Int, at: Double = 0.0) = play("marbles-${n.coerceIn(1, 13)}", at = at, gain = 0.9f, vary = false)

    /** جرس خفيف لك أنت لما تفتح الميكروفون أو تسكّره */
    fun micToggle(open: Boolean) = play(if (open) "mic-on" else "mic-off", gain = 0.8f, vary = false)

    /** أحد انضم للمحادثة الصوتية / غادرها */
    fun voiceJoin() = play("voice-join", gain = 0.7f, vary = false)
    fun voiceLeave() = play("voice-leave", gain = 0.7f, vary = false)

    /** ضغطت ورقة ما يصلح تلعبها */
    fun illegal() = play("illegal", gain = 0.9f, vary = false)
    /** وصلتك دعوة وأنت في التطبيق */
    fun inviteIn() = play("invite-in", gain = 1f, vary = false)
    /** إشعار عام (طلب صداقة، قبول، تنبيه) */
    fun notifyTone() = play("notify", gain = 0.9f, vary = false)
    /** أحد طلب يدخل طاولتك */
    fun joinRequest() = play("join-request", gain = 1f, vary = false)
    /** وصلت رسالة دردشة */
    fun chat() = play("chat-msg", gain = 0.8f, vary = false)
    /** دخل حجر منطقة الأمان (الجاكارو) أو المنزل (اللودو) */
    fun jackarooHome(at: Double = 0.0) = play("jk-home", at = at, gain = 1f, vary = false)
    fun ludoHome(at: Double = 0.0) = play("ludo-home", at = at, gain = 1f, vary = false)
    /** الجاكارو: رجع الحجر ٤ للخلف، أو تبدّل حجرين */
    fun jackarooBack(at: Double = 0.0) = play("jk-back", at = at, gain = 1f, vary = false)
    fun jackarooSwap(at: Double = 0.0) = play("jk-swap", at = at, gain = 1f, vary = false)

    /**
     * ألعاب الورق الجديدة: الخادم يرسل أسماء الأصوات بالترتيب («اسم» أو «اسم@ثواني» للتأخير)،
     * ولما تخلص المباراة صوت الفوز أو الخسارة حسب مقعدك
     */
    fun cardsFx(keys: List<String>, won: Boolean?, game: String = "") {
        val fresh = game in NEW_SOUND_GAMES
        var last = 0.0
        for (k in keys) {
            val name = k.substringBefore('@')
            val at = k.substringAfter('@', "").toDoubleOrNull() ?: 0.0
            last = maxOf(last, at)
            play(name, at = at, gain = 1f, vary = name == "c-card")
        }
        // الشايب: اللي بقى معه الشايب يكفيه صوته، ما نزيد عليه صوت خسارة
        if (won == true) play(if (fresh) "new-win" else "c-win", at = last + 1.2, gain = 0.9f, vary = false)
        else if (won == false && keys.none { it.startsWith("c-shayeb") }) play(if (fresh) "new-lose" else "c-lose", at = last + 1.2, gain = 0.9f, vary = false)
    }

    /** الألعاب الجديدة لها صوت فوز وخسارة خاص */
    private val NEW_SOUND_GAMES = setOf("lono", "n99", "farkle", "scopa", "chess", "pool")

    /** البلياردو: أصوات الضربة كاملة، كل صوت في وقته ومن مكانه على عرض الطاولة */
    fun poolShot(list: List<com.majlisk.app.model.PoolSound>, delayMs: Long) = list.forEach {
        play("pl-${it.kind}", at = it.t + delayMs / 1000.0, gain = it.v, vary = it.kind == "ball", pan = (it.x * 2 - 1) * 0.9f)
    }
    fun pool(name: String, pan: Float = 0f) = play("pl-$name", gain = 0.8f, vary = false, pan = pan)
    /** نغمة الصف (1 فوق أعلى نغمة، 16 تحت) من جهة العمود */
    fun poolTone(row: Int, pan: Float) = play("pl-row${row.coerceIn(1, 17)}", gain = 0.7f, vary = false, pan = pan)

    /** أخذ الأكلة: الأوراق تنسحب لصاحبها */
    fun collect() = play("trick-collect", gain = 1f, vary = false)

    fun turn(soft: Boolean) {
        // نغمة الدور (ملف voice-turn)
        play("voice-turn", gain = 1f, vary = false)
    }

    fun handEnd(result: String, kaboot: Boolean) {
        if (kaboot) {
            // الكبوت: زجاج يتكسر
            play("kaboot", gain = 1f, vary = false)
            return
        }
        // نهاية كل جولة: صوت هادئ (أجراس صغيرة)
        play("hand-end", gain = 0.9f, vary = false)
    }

    fun matchEnd(won: Boolean) = play(if (won) "match-win" else "match-lose", gain = 0.8f, vary = false)

    fun card() = play(pick("card1", "card2", "card3", "card4"), gain = 1f)
    /** البلوت: ورقة انرمت بالنار (صفقة على الطاولة) */
    fun slam() = play("slam", gain = 1f, vary = false)
    /** ألعاب الورق الجديدة: صوت ورقتك وقت الضغط */
    fun cardsCard() = play("c-card", gain = 1f)

    /** القطع بالحكم: ضربة ورقة */
    fun cut() = play("trump-cut", gain = 1f, vary = false) // ورقة ومعها رنة عملة

    /** المشاريع: لكل مشروع صوته (أكبر مشروع في الإعلان)، أصوات ورق وفيش مسجّلة تكبر مع المشروع */
    fun project(kinds: List<String>) = when {
        kinds.contains("أربعمية") -> play("proj-400", gain = 0.8f, vary = false)
        kinds.contains("مية") -> play("proj-hundred", gain = 0.8f, vary = false)
        kinds.contains("خمسين") -> play("proj-fifty", gain = 0.8f, vary = false)
        else -> play("proj-sira", gain = 0.8f, vary = false)
    }
    /** اللفة الثانية: انكشفت أوراق المشروع (صوت واحد لكل المشاريع، اختاره صاحب التطبيق) */
    fun projectReveal() = play("proj-reveal", gain = 1f, vary = false)
    /** مشروع البلوت: تسجيلك «بلوت» */
    fun baloot() = play("proj-baloot", gain = 0.8f, vary = false)

    fun hokm() { if (once("hokm")) play("bid", gain = 0.8f, vary = false) }
    /** الصن صوته غير الحكم: نقرة خفيفة */
    fun sun() { if (once("sun")) play("bid-sun", gain = 0.8f, vary = false) }
    fun confirmHokm() { if (once("confirm")) play("bid", gain = 0.7f, vary = false) }

    /** دبل/ثري/فور: الصوت يتكرر بعدد مستواه */
    fun double(level: Int) {
        if (!once("double$level")) return
        repeat(level.coerceAtMost(4)) { play("bid", at = it * 0.2, gain = 0.9f, vary = false) }
    }

    fun gahwa() {
        if (!once("gahwa")) return
        repeat(3) { play("bid", at = it * 0.2, gain = 0.9f, vary = false) }
        play("cup1", at = 0.7, gain = 0.9f)
    }
}

/** مجموعات الأصوات في الإعدادات: كل صوت ينتمي لوحدة منها (من اسم ملفه) */
enum class SoundGroup(val key: String, val label: String, val sample: String) {
    TABLE("table", "أصوات الطاولة والمحادثة الصوتية (دخول وخروج)", "table-join"),
    GAME("game", "مؤثرات اللعب", "card1"),
    SPEECH("speech", "الأصوات المنطوقة (حكم، صن، دبل، دورك…)", "voice-hokm"),
    ALERTS("alerts", "التنبيهات والدردشة (المايك، الرسائل، الدعوات)", "chat-msg");

    companion object {
        private val TABLE_SOUNDS = setOf("table-join", "table-leave", "voice-join", "voice-leave")
        private val ALERT_SOUNDS = setOf("mic-on", "mic-off", "chat-msg", "join-request", "invite-in", "voice-invite", "notify")
        fun of(name: String): SoundGroup = when {
            name in TABLE_SOUNDS -> TABLE
            name in ALERT_SOUNDS -> ALERTS
            name.startsWith("voice-") || name.startsWith("c-konkan-") -> SPEECH
            else -> GAME
        }
    }
}
