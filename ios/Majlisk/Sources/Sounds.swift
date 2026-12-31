import AVFoundation
import UIKit

/// مؤثرات اللعبة (حزم Kenney، رخصة CC0) — نفس أصوات التطبيق الحالي وتوقيتها.
/// تحترم "كتم عام لجميع الأصوات"، ومعتدلة حتى لا تغطي قارئ الشاشة.
final class Sounds {
    /// الوقت بين طقطقة كل خطوة يمشيها الحجر (نفس مهلة الخادم: الدور ما ينتقل لين يوصل الحجر)
    static let stepGap = 0.22
    static let shared = Sounds()
    private var data: [String: Data] = [:]
    private var urls: [String: URL] = [:]
    private var playing: [AVAudioPlayer] = []
    private var recent: [String: Date] = [:]

    private let files: [String] = [
        "card1", "card2", "card3", "card4", "slam",
        "shove1", "shove2", "shove3", "shove4", "shuffle", "fan", "chips1", "chips2", "collide",
        "cup1", "trick-collect", "chips3", "chips4", "chips5", "chips6", "collide2", "collide3", "collide4",
        "lay1", "lay2", "handle1", "match-win", "match-lose", "kaboot", "bid",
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
    ] + (1...17).map { "pl-row\($0)" }

    func preload() {
        // يمتزج مع صوت VoiceOver والمحادثة دون أن يوقفهما
        try? AVAudioSession.sharedInstance().setCategory(.playback, options: [.mixWithOthers])
        for f in files {
            if let url = Bundle.main.url(forResource: f, withExtension: "mp3", subdirectory: "Media/sounds")
                ?? Bundle.main.url(forResource: f, withExtension: "mp3", subdirectory: "sounds"),
               let d = try? Data(contentsOf: url) { data[f] = d; urls[f] = url }
        }
    }

    /// كل ملفات الأصوات المحمّلة (لتحويلها مسبقاً في جهاز صوت المحادثة)
    func allFiles() -> [(String, URL)] { urls.map { ($0.key, $0.value) } }

    private func play(_ name: String, at: Double = 0, gain: Float = 0.8, vary: Bool = true, pan: Float = 0) {
        if Prefs.muted { return }
        // مجموعة الصوت (الإعدادات): مطفية = ما يطلع، وإلا بمستواها
        let group = SoundGroup.of(name)
        guard Prefs.soundOn(group) else { return }
        guard let d = data[name] else { return }
        // في الخلفية: نتأكد إن الصوت الصامت شغّال (لو قطعه تطبيق ثاني) عشان ما يوقف التطبيق وتنقطع الأصوات
        TableKeepAlive.shared.ensure()
        let run = { [weak self] in
            guard let self else { return }
            // مستوى المؤثرات من الإعدادات: الملفات مرفوعة ٣ ديسيبل، فـ70% = المستوى الأصلي و100% = أعلى بـ30%
            let g = min(1, gain * (vary ? Float.random(in: 0.9...1) : 1) * Float(Prefs.soundVolume(group)) / 100)
            // المحادثة الصوتية شغّالة: الصوت ينخلط في صوت المحادثة نفسه، فما ينخفض لما تفتح الميكروفون
            if let dev = VoiceAudioDevice.active, let url = self.urls[name] { dev.effects.play(name, url: url, gain: g); return }
            // في الخلفية ممكن تطبيق ثاني قطع صوتنا: نرجّع تفعيله قبل التشغيل
            if UIApplication.shared.applicationState != .active { try? AVAudioSession.sharedInstance().setActive(true, options: []) }
            guard let p = try? AVAudioPlayer(data: d) else { return }
            // بلا تغيير سرعة: AVAudioPlayer يمطّ الصوت مع الحفاظ على طبقته، فتتكرر ضربة الورقة وتتقطع.
            // التنويع بفرق بسيط في العلو فقط
            p.volume = g
            p.pan = pan
            p.prepareToPlay()
            p.play()
            self.playing.removeAll { !$0.isPlaying }
            self.playing.append(p)
        }
        if at <= 0 { DispatchQueue.main.async(execute: run) } else { after(at, run) }
    }

    /// رقم الطاولة اللي أنت فيها: يتغير لما تطلع
    private var tableNo = 0
    /// صوت من الطاولة بعد لحظة (سحب الأكلة، نهاية الجولة…)، وما يطلع لو طلعت منها قبله
    func after(_ s: Double, _ f: @escaping () -> Void) {
        let n = tableNo
        DispatchQueue.main.asyncAfter(deadline: .now() + s) { [weak self] in if self?.tableNo == n { f() } }
    }
    func leftTable() { tableNo += 1 }

    /// تجربة المستوى بعد تحريك الشريط في الإعدادات
    func preview() { play("card1", gain: 1, vary: false) }
    /// تجربة مستوى مجموعة بعد تحريك شريطها في الإعدادات
    func preview(_ g: SoundGroup) { play(g.sample, gain: 1, vary: false) }

    private func pick(_ names: String...) -> String { names.randomElement()! }

    /// صوت المزايدة يُشغَّل فوراً عند ضغطة صاحبه، ثم يصل التحديث من الخادم: لا نكرره
    private func once(_ kind: String) -> Bool {
        if let t = recent[kind], Date().timeIntervalSince(t) < 2.5 { return false }
        recent[kind] = Date()
        return true
    }

    /// التوزيع: ثماني أوراق متتالية بدون خلط (أول التوزيع وباقي الورق)
    func deal(newHand: Bool) { play("deal", gain: 1, vary: false) }

    /// أكل حجر خصم (اللودو والجاكارو): نفس الصوت للعبتين
    func capture(at: Double = 0) { play("capture", at: at, gain: 1, vary: false) }

    /// نغمة فتح التطبيق (قانون بمقام الراست)
    /// ما تطلع إلا والتطبيق مفتوح قدامك، وتوقف لو طلعت منه. الصامت والهزاز ما يكتمونها (مثل باقي الأصوات)
    private var opening: AVAudioPlayer?
    private var opened = false
    private var frames: CADisplayLink?
    private var frameCount = 0
    /// الآيفون أحياناً يشغّل التطبيق ويبلغه إنه «انفتح» وهو مو ظاهر (كانت النغمة تطلع مع لوحة المفاتيح في تطبيق ثاني).
    /// فما نكتفي بكلامه: ننتظر الشاشة ترسم التطبيق فعلاً (١٥ رسمة، حول ربع ثانية)، والتطبيق اللي مو ظاهر ما ينرسم
    func appOpen() {
        guard !opened, frames == nil else { return }
        frameCount = 0
        let l = CADisplayLink(target: self, selector: #selector(openFrame))
        l.add(to: .main, forMode: .common)
        frames = l
    }
    @objc private func openFrame() {
        guard UIApplication.shared.applicationState == .active,
              UIApplication.shared.connectedScenes.contains(where: { $0.activationState == .foregroundActive }) else { frameCount = 0; return }
        frameCount += 1
        guard frameCount >= 15 else { return }
        frames?.invalidate(); frames = nil
        opened = true
        let group = SoundGroup.of("app-open")
        guard !Prefs.muted, Prefs.soundOn(group), VoiceAudioDevice.active == nil, let d = data["app-open"], let p = try? AVAudioPlayer(data: d) else { return }
        p.volume = min(1, 0.8 * Float(Prefs.soundVolume(group)) / 100)
        p.play()
        opening = p
    }
    /// طلعت من التطبيق: توقف وما تكمل بعدين
    func endOpening() { frames?.invalidate(); frames = nil; opening?.stop(); opening = nil }

    /// لاعب انضم للطاولة أو رجع اتصاله (هارب يطلع) / غادرها أو انقطع اتصاله (فقاعتان تنزلان)
    func tableJoin() { play("table-join", gain: 0.7, vary: false) }
    func tableLeave() { play("table-leave", gain: 0.7, vary: false) }

    /// كلمات المزايدة والدبل منطوقة بالترتيب (من الخادم): حكم، صن، بس، ولا، دبل، مقفل...
    func voices(_ keys: [String]) {
        for (i, k) in keys.enumerated() { play("voice-\(k)", at: Double(i) * 0.7, gain: 1, vary: false) }
    }

    /// أحد انضم للمحادثة الصوتية / غادرها
    /// الدومينو: خلط القطع عند التوزيع، وطقة القطعة على الطاولة
    func dominoShuffle() { play("domino-shuffle", gain: 1, vary: false) }
    /// لعب فوري: صوت حركتك اشتغل وقت الضغط، فما يتكرر لما توصل حالة الخادم (خلال ٤ ثوانٍ)
    private var local: [String: Date] = [:]
    private let localLock = NSLock()
    func markLocal(_ kind: String) { localLock.lock(); local[kind] = Date(); localLock.unlock() }
    func clearLocal() { localLock.lock(); local.removeAll(); localLock.unlock() }
    func consumeLocal(_ kind: String) -> Bool {
        localLock.lock(); defer { localLock.unlock() }
        guard let at = local.removeValue(forKey: kind) else { return false }
        return Date().timeIntervalSince(at) < 4
    }

    func dominoTile() { play("domino-tile", gain: 1) }
    /// الدومينو: لاعب جلا (ما عنده قطعة تصلح)
    /// الدومينو: ضغطت زر «قفلة» / اختيار عادي أو دبل (لكل اللاعبين) / قفلة غشيم
    func dominoLock() { play("domino-lock", gain: 1, vary: false) }
    func dominoLockKind(_ double: Bool) { play(double ? "domino-lock-double" : "domino-lock-normal", gain: 1, vary: false) }
    /// الدومينو: لاعب ثاني أعلن قفلة — الكل يسمع «قفلة» ثم نوعها (عادي أو دبل)
    func dominoLockCall(_ double: Bool) { play("domino-lock", gain: 1, vary: false); play(double ? "domino-lock-double" : "domino-lock-normal", at: 0.7, gain: 1, vary: false) }
    func dominoGhashim(at: Double = 0) { play("domino-ghashim", at: at, gain: 1, vary: false) }
    /// الدومينو: سحب حجر من البنك
    func dominoDraw() { play("domino-draw", gain: 1) }
    func dominoPass() { play("domino-pass", gain: 1, vary: false) }
    /// الدومينو: لاعب لعب القطعة اللي قبل الأخيرة (بقت معه قطعة وحدة)
    func dominoLast(at: Double = 0) { play("domino-last", at: at, gain: 1, vary: false) }
    /// تغيّرت اللعبة داخل الطاولة
    func gameChange() { play("game-change", gain: 0.9, vary: false) }
    /// انتقلت ملكية الطاولة لأحد ثاني
    func ownerChange() { play("owner-change", gain: 0.9, vary: false) }
    /// القيد: التسجيلة صحيحة أو غلط
    func qaid(_ correct: Bool) { play(correct ? "qaid-right" : "qaid-wrong", gain: 0.9, vary: false) }
    /// نهاية الصكة في الدومينو: هارب هادئ
    func dominoEnd(at: Double = 0) { play("domino-end", at: at, gain: 1, vary: false) }
    /// الجاكارو: صوت وضع الورقة
    func jackarooCard() { play("jackaroo-card", gain: 1) }
    /// لودو: رمي النرد
    func dice() { play("dice", gain: 0.9) }
    /// مشي الحجر في اللودو: نقرة لكل خطوة
    func steps(_ n: Int, at: Double = 0) {
        for i in 0..<min(max(n, 1), 13) { play(i % 2 == 0 ? "step1" : "step2", at: at + Double(i) * Sounds.stepGap, gain: 0.9) }
    }
    /// مشي حجر الجاكارو: نقرة خفيفة لكل خطوة (غير صوت اللودو)
    func marbleSteps(_ n: Int, at: Double = 0) {
        for i in 0..<min(max(n, 1), 13) { play(i % 2 == 0 ? "marble1" : "marble2", at: at + Double(i) * Sounds.stepGap, gain: 0.9) }
    }

    /// جرس خفيف لك أنت لما تفتح الميكروفون أو تسكّره
    func micToggle(_ open: Bool) { play(open ? "mic-on" : "mic-off", gain: 0.8, vary: false) }
    func voiceJoin() { play("voice-join", gain: 0.7, vary: false) }
    func voiceLeave() { play("voice-leave", gain: 0.7, vary: false) }

    /// ضغطت ورقة ما يصلح تلعبها
    func illegal() { play("illegal", gain: 0.9, vary: false) }
    /// وصلتك دعوة وأنت في التطبيق
    func inviteIn() { play("invite-in", gain: 1, vary: false) }
    /// إشعار عام (طلب صداقة، قبول، تنبيه)
    func notify() { play("notify", gain: 0.9, vary: false) }
    /// أحد طلب يدخل طاولتك
    func joinRequest() { play("join-request", gain: 1, vary: false) }
    /// وصلت رسالة دردشة
    func chat() { play("chat-msg", gain: 0.8, vary: false) }
    /// دخل حجر منطقة الأمان (الجاكارو) أو المنزل (اللودو)
    func jackarooHome(at: Double = 0) { play("jk-home", at: at, gain: 1, vary: false) }
    func ludoHome(at: Double = 0) { play("ludo-home", at: at, gain: 1, vary: false) }
    /// الجاكارو: رجع الحجر ٤ للخلف، أو تبدّل حجرين
    func jackarooBack(at: Double = 0) { play("jk-back", at: at, gain: 1, vary: false) }
    func jackarooSwap(at: Double = 0) { play("jk-swap", at: at, gain: 1, vary: false) }

    /// البلياردو: أصوات الضربة كاملة، كل صوت في وقته ومن مكانه على عرض الطاولة
    func poolShot(_ list: [PoolSound], delay: Double = 0) {
        for s in list { play("pl-\(s.kind)", at: s.t + delay, gain: Float(s.v), vary: s.kind == "ball", pan: Float(s.x * 2 - 1) * 0.9) }
    }
    func pool(_ name: String, pan: Double = 0) { play("pl-\(name)", gain: 0.8, vary: false, pan: Float(pan)) }
    /// نغمة الصف (1 فوق أعلى نغمة، 16 تحت) من جهة العمود
    func poolTone(_ row: Int, pan: Double) { play("pl-row\(min(17, max(1, row)))", gain: 0.7, vary: false, pan: Float(pan)) }

    /// أخذ الأكلة: الأوراق تنسحب لصاحبها
    /// ألعاب الورق الجديدة: الخادم يرسل أسماء الأصوات بالترتيب («اسم» أو «اسم@ثواني» للتأخير)،
    /// ولما تخلص المباراة صوت الفوز أو الخسارة حسب مقعدك
    func cardsFx(_ keys: [String], won: Bool?, game: String = "") {
        // الألعاب الجديدة لها صوت فوز وخسارة خاص
        let fresh = ["lono", "n99", "farkle", "scopa", "chess", "pool"].contains(game)
        var last = 0.0
        for k in keys {
            let parts = k.split(separator: "@", maxSplits: 1)
            let name = String(parts.first ?? "")
            let at = parts.count > 1 ? Double(parts[1]) ?? 0 : 0
            last = max(last, at)
            play(name, at: at, gain: 1, vary: name == "c-card")
        }
        // الشايب: اللي بقى معه الشايب يكفيه صوته، ما نزيد عليه صوت خسارة
        if won == true { play(fresh ? "new-win" : "c-win", at: last + 1.2, gain: 0.9, vary: false) }
        else if won == false && !keys.contains(where: { $0.hasPrefix("c-shayeb") }) { play(fresh ? "new-lose" : "c-lose", at: last + 1.2, gain: 0.9, vary: false) }
    }

    func collect() { play("trick-collect", gain: 1, vary: false) }

    func turn(soft: Bool) {
        guard !Prefs.muted, Prefs.soundOn(.speech) else { return }
        // مشغّل جديد كل مرة (المحادثة الصوتية تغيّر إعدادات الصوت فيتعطل المشغّل القديم)،
        // وبصوت واضح حتى مع VoiceOver (كان خافتاً معه فما ينسمع)
        DispatchQueue.main.async { [weak self] in
            // نغمة الدور (ملف voice-turn)
            guard let self else { return }
            if let dev = VoiceAudioDevice.active, let url = self.urls["voice-turn"] { dev.effects.play("voice-turn", url: url, gain: Float(Prefs.soundVolume(.speech)) / 100); return }
            guard let d = self.data["voice-turn"], let p = try? AVAudioPlayer(data: d) else { return }
            p.volume = min(1, Float(Prefs.soundVolume(.speech)) / 100)
            p.play()
            self.playing.removeAll { !$0.isPlaying }
            self.playing.append(p)
        }
    }

    func handEnd(_ result: String, kaboot: Bool) {
        if kaboot {
            // الكبوت: زجاج يتكسر
            play("kaboot", gain: 1, vary: false)
            return
        }
        // نهاية كل جولة: صوت هادئ (أجراس صغيرة)
        play("hand-end", gain: 0.9, vary: false)
    }

    func matchEnd(won: Bool) { play(won ? "match-win" : "match-lose", gain: 0.8, vary: false) }
    func card() { play(pick("card1", "card2", "card3", "card4"), gain: 1) }
    /// البلوت: ورقة انرمت بالنار (صفقة على الطاولة)
    func slam() { play("slam", gain: 1, vary: false) }
    /// ألعاب الورق الجديدة: صوت ورقتك وقت الضغط
    func cardsCard() { play("c-card", gain: 1) }
    /// القطع بالحكم: ضربة ورقة
    /// القطع بالحكم: ورقة ومعها رنة عملة
    func cut() { play("trump-cut", gain: 1, vary: false) }
    /// المشاريع: لكل مشروع صوته (أكبر مشروع في الإعلان)، أصوات ورق وفيش مسجّلة تكبر مع المشروع
    func project(_ kinds: [String]) {
        if kinds.contains("أربعمية") { play("proj-400", gain: 0.8, vary: false) }
        else if kinds.contains("مية") { play("proj-hundred", gain: 0.8, vary: false) }
        else if kinds.contains("خمسين") { play("proj-fifty", gain: 0.8, vary: false) }
        else { play("proj-sira", gain: 0.8, vary: false) }
    }
    /// اللفة الثانية: انكشفت أوراق المشروع (صوت واحد لكل المشاريع، اختاره صاحب التطبيق)
    func projectReveal() { play("proj-reveal", gain: 1, vary: false) }
    /// مشروع البلوت: تسجيلك «بلوت»
    func baloot() { play("proj-baloot", gain: 0.8, vary: false) }
    func hokm() { if once("hokm") { play("bid", gain: 0.8, vary: false) } }
    /// الصن صوته غير الحكم: نقرة خفيفة
    func sun() { if once("sun") { play("bid-sun", gain: 0.8, vary: false) } }
    func confirmHokm() { if once("confirm") { play("bid", gain: 0.7, vary: false) } }
    /// دبل/ثري/فور: الصوت يتكرر بعدد مستواه
    func double(_ level: Int) {
        guard once("double\(level)") else { return }
        for i in 0..<min(level, 4) { play("bid", at: Double(i) * 0.2, gain: 0.9, vary: false) }
    }
    func gahwa() {
        guard once("gahwa") else { return }
        for i in 0..<3 { play("bid", at: Double(i) * 0.2, gain: 0.9, vary: false) }
        play("cup1", at: 0.7, gain: 0.9)
    }
}

/// مجموعات الأصوات في الإعدادات: كل صوت ينتمي لوحدة منها (من اسم ملفه)
enum SoundGroup: String, CaseIterable, Identifiable {
    case table, game, speech, alerts
    var id: String { rawValue }
    var label: String {
        switch self {
        case .table: return "أصوات الطاولة والمحادثة الصوتية (دخول وخروج)"
        case .game: return "مؤثرات اللعب"
        case .speech: return "الأصوات المنطوقة (حكم، صن، دبل، دورك…)"
        case .alerts: return "التنبيهات والدردشة (المايك، الرسائل، الدعوات)"
        }
    }
    var sample: String {
        switch self { case .table: return "table-join"; case .game: return "card1"; case .speech: return "voice-hokm"; case .alerts: return "chat-msg" }
    }
    private static let tableSounds: Set<String> = ["table-join", "table-leave", "voice-join", "voice-leave"]
    private static let alertSounds: Set<String> = ["mic-on", "mic-off", "chat-msg", "join-request", "invite-in", "voice-invite", "notify"]
    static func of(_ name: String) -> SoundGroup {
        if tableSounds.contains(name) { return .table }
        if alertSounds.contains(name) { return .alerts }
        if name.hasPrefix("voice-") || name.hasPrefix("c-konkan-") { return .speech }
        return .game
    }
}
