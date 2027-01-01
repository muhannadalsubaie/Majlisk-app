import SwiftUI

/// كم تبقى الأكلة المكتملة ظاهرة قبل أن تذهب لصاحبها
let TRICK_HOLD: Double = 1.5

/// هوية الدور الحالي إن كان لك (nil إن لم يكن): تتغير مع كل دور جديد لك حتى لو جاك مرتين ورا بعض
/// (أكلت الأكلة فبدأت التالية، أو رجع لك الدور في المزايدة أو الدبل)، فينقال "دورك" كل مرة
func turnKey(_ g: GameView) -> String? {
    guard g.myTurn else { return nil }
    return "\(g.phase)|\(g.bidRound)|\(g.hokmBidKey ?? "")|\(g.contract?.buyer ?? -1)|\(g.doubling.level)|\(g.trickNo)|\(g.trick.count)"
}

struct TableScreen: View {
    let tableId: String
    let uid: String
    let exit: () -> Void
    @StateObject private var conn: TableConnection
    /// الصفحة اللي تنفتح عليها القائمة (من إجراءات قارئ الشاشة على زر القائمة)
    /// القائمة مفتوحة على أي صفحة (عنصر وحده بدل قيمتين: الإجراءات كانت تفتح القائمة الرئيسية بدل الصفحة المطلوبة)
    @State private var menuSheet: TableMenuStart?
    /// اللعبة الحالية في الطاولة: لما تتغير يشتغل صوت تغيير اللعبة
    @State private var lastKind: String?
    @State private var lastOwner: String?
    /// يتغير لما يتغير الجالسين أو اللعبة: نجيب ميداليات الشهر من جديد
    private var medalKey: String {
        guard let v = conn.view else { return "" }
        return v.kind + "|" + v.seatUids.joined(separator: ",") + "|" + v.seats.map { $0 == nil ? "-" : $0!.isBot ? "b" : "h" }.joined()
    }
    @State private var chatOpen = false
    @ObservedObject private var chatSettings = ChatSettings.shared
    /// شكل الدردشة (من الإعدادات): inline على الشاشة مباشرة، bubble فقاعة
    @State private var historyOpen = false
    @State private var timerOpen = false
    @State private var howTo: URL?
    @State private var dominoLogOpen = false
    @State private var confirmLeave = false
    @ObservedObject private var net = Net.shared
    @State private var netBack = false
    @State private var netAsked = false

    init(tableId: String, uid: String, exit: @escaping () -> Void) {
        self.tableId = tableId; self.uid = uid; self.exit = exit
        // غير المشترك: نفس تصميم طاولة المشترك بألوان مظهر تطبيقه بس
        UiTheme.inTable = true; Palette.goldMode = true
        // أصوات اللعب تُشغَّل من الاتصال نفسه، فتستمر والتطبيق في الخلفية ما دمت في الطاولة
        _conn = StateObject(wrappedValue: {
            // طاولة البطولة الجاية: الاتصال جاهز من قبل (TablePrewarm)، فتطلع على طول بدون شاشة تحميل
            let pre = TablePrewarm.take(tableId)
            let c = pre ?? TableConnection(tableId)
            c.myUid = uid
            let sounds = GameSoundTracker()
            let other = OtherGameSounds()
            let cards = CardsGameSounds()
            c.onState = { sounds.update($0); other.update($0); cards.update($0) }
            if let v = pre?.view { sounds.update(v); other.update(v); cards.update(v) }
            return c
        }())
    }

    var body: some View {
        // ورق الطاولة يتبع مظهر لعبتها (كل لعبة ورق لها وجه وإطار لحالها)
        let _ = (Look.current = conn.view?.kind ?? Look.current)
        Group {
            // طردك المالك: تطلع على طول للصفحة الرئيسية (ومن المحادثة الصوتية) بدون أي نافذة
            if conn.kicked != nil {
                Color.clear.onAppear { Voice.shared.leave(quiet: true); Prefs.lastTable = nil; exit() }
            } else if conn.closed && conn.closedHome {
                Color.clear.onAppear { Voice.shared.leave(quiet: true); Prefs.lastTable = nil; exit() }
            } else if conn.closed {
                Screen {
                    Title("أُغلقت الطاولة")
                    BodyText("لم يبق أحد على الطاولة، فأُغلقت تلقائياً.")
                    MButton("العودة للقائمة الرئيسية", .primary, action: exit)
                }
            } else if let v = conn.view {
                table(v)
            } else {
                Screen {
                    TopBar("الطاولة", onBack: exit)
                    ProgressView().tint(Palette.gold)
                    BodyText(conn.connected ? "جارٍ التحميل…" : "جارٍ الاتصال بالطاولة…")
                }
            }
        }
        .onAppear {
            // الشاشة لا تنطفئ ما دمت في الطاولة (انطفاؤها يقطع الاتصال والمحادثة الصوتية)
            UIApplication.shared.isIdleTimerDisabled = true
            conn.start()
            // نغمة الانضمام يسمعها المنضم نفسه أول ما يدخل الطاولة (الموجودون يسمعونها من إعلان الخادم)
            Sounds.shared.tableJoin()
            // الألعاب التجريبية لتغيير اللعبة من القائمة
            Features.shared.refresh()
            // المحادثة الصوتية ما تدخلها تلقائياً: اللي يبيها يضغط ضغطة مطولة على زر الميكروفون
        }
        .task {
            // نبضة كل ١٠ ثوانٍ: لو أُغلق التطبيق ورجعت خلال دقيقة يرجعك لنفس الطاولة
            while !Task.isCancelled {
                Prefs.lastTable = tableId
                Prefs.lastTableAt = Date().timeIntervalSince1970
                try? await Task.sleep(nanoseconds: 10_000_000_000)
            }
        }
        // لا نمسح آخر طاولة هنا: إغلاق التطبيق من مبدّل التطبيقات (والمحادثة الصوتية شغالة بالخلفية)
        // يهدم الشاشات فيستدعي onDisappear. نمسحها فقط عند الخروج من الطاولة بنفسك
        // الشاشة تبقى شغالة بعد ما تطلع من الطاولة (طول ما التطبيق مفتوح)
        .onDisappear {
            conn.stop(); Voice.shared.dispose(); Sounds.shared.leftTable(); Gestures.shared.handler = nil; Mutes.shared.setExempt([])
            UiTheme.inTable = false; Palette.goldMode = Look.pro || UiTheme.shared.free > 0
        }
        // البطولات: لاعبين المباراة ما يكتمون بعض (لو كاتم واحد منهم من قبل، يسمعه في المباراة)
        .onChange(of: conn.view?.tour?.seats ?? []) { _ in
            let t = conn.view?.tour
            Mutes.shared.setExempt(t?.player == true ? Set(t?.seats ?? []) : [])
        }
        // تغيّرت اللعبة داخل الطاولة (مو أول ما تدخل)
        .onChange(of: conn.view?.kind) { k in
            guard let k else { return }
            if let old = lastKind, old != k { Sounds.shared.gameChange() }
            lastKind = k
        }
        // ميداليات الشهر للاعبين الجالسين في لعبة الطاولة (تطلع على صورهم)
        .task(id: medalKey) {
            guard let v = conn.view else { return }
            let uids = v.seats.indices.compactMap { i -> String? in (v.seats[i].map { !$0.isBot } ?? false) && !v.seatUid(i).isEmpty ? v.seatUid(i) : nil }
            await Players.shared.refreshTableMedals(uids, kind: v.kind, local: LocalTable.isLocal(tableId))
        }
        .onDisappear { Players.shared.tableMedals = [:]; Players.shared.tableLevels = [:]; Players.shared.noInvite = false }
        // المستوى في باقي الألعاب: شارة تحت صورة كل لاعب (البلوت له بطاقته)
        .onChange(of: conn.version) { _ in
            let m = conn.view.map(tableLevelsMap) ?? [:]
            if Players.shared.tableLevels != m { Players.shared.tableLevels = m }
        }
        .task(id: conn.view?.quick != nil) { Players.shared.noInvite = conn.view?.quick != nil }
        // انتقلت ملكية الطاولة (مو أول ما تدخل)
        .onChange(of: conn.view?.ownerUid) { o in
            guard let o, !o.isEmpty else { return }
            if let old = lastOwner, old != o { Sounds.shared.ownerChange() }
            lastOwner = o
        }
        .onReceive(NotificationCenter.default.publisher(for: .appForeground)) { _ in conn.reconnectNow(); Voice.shared.onForeground() }
    }

    /// اسم اللعبة الأساسي بس (بدون فرق/كمبلكس)، واسم الطاولة بين قوسين لو المالك سمّاها، والمالك:
    /// «تريكس (سهرة الخميس) — المالك فلان». يتحدث أول ما يتغير المالك أو الاسم
    private func headline(_ v: TableView) -> String {
        if let w = v.wait { return "🏆 \(w.name)" }
        if let t = v.tour { return "🏆 \(t.name) — \(t.label) · 👁 \(t.watchers)" }
        if v.quick != nil { return "⚡ \(gameTitle(v.kind, nil)) — اللعب السريع" }
        return "\(gameTitle(v.kind, nil))\(v.tableName.isEmpty ? "" : " (\(v.tableName))")\(v.ownerName.isEmpty ? "" : " — المالك \(v.ownerName)")"
    }

    /// الطاولة مقفلة (بكلمة مرور) أو خاصة: وش ينقرأ، وفاضي لو مفتوحة
    private func lockText(_ v: TableView) -> String {
        if conn.local || v.wait != nil || v.tour != nil || v.quick != nil { return "" }
        return v.pinned ? "مقفلة بكلمة مرور" : v.isPrivate ? "طاولة خاصة" : ""
    }

    /// الدردشة والميكروفون علامات بس، فوق في الزاوية بمكان ثابت في كل الطاولات
    @ViewBuilder private func topIcons(_ v: TableView) -> some View {
        if conn.local {
            NetPill(label: "الدردشة", icon: "ellipsis.bubble.fill")
            NetPill(label: "المحادثة الصوتية", icon: "mic.fill")
        } else {
            if v.tour?.chat != false && chatSettings.mode != .off { ChatButton(conn: conn) { conn.chatOpen = true; chatOpen = true } }
            if v.tour == nil || v.tour?.player == false || v.tour?.voice == true { VoiceButton(tableId: v.id, uid: uid) }
        }
    }

    /// تحت الشاشة لوحة أزرار (فلونها يكمل لآخر الشاشة تحت خط الجهاز)
    private func hasBar(_ v: TableView) -> Bool {
        guard v.hasGame else { return false }
        if let c = v.cards { return c.chess != nil || (c.pool.map { $0.practice } ?? (v.mySeat != nil || (c.over && v.ownerUid == uid))) }
        return v.mySeat != nil && (v.game != nil || v.domino != nil)
    }

    @ViewBuilder private func table(_ v: TableView) -> some View {
        // ترتيب واحد لكل الألعاب: الدردشة والميكروفون علامات ثابتة فوق، واسم الطاولة والمالك سطر صغير فوق النقاط،
        // وتحت: أوراقك وبعدها لوحة الأزرار
        let chess = v.hasGame && v.cards?.chess != nil
        let bar = hasBar(v)
        // مع VoiceOver الشاشة ما تتمرر، فسحب الأصابع الثلاث (فوق/تحت) يوصل لإيماءات اللعبة دائماً
        Screen(fill: true, lockScroll: true, fitKey: "\(v.kind)|\(v.variant)|\(v.hasGame)", bottomPad: bar || v.game != nil ? 0 : v.hasGame ? 8 : 16, bleed: v.cards?.pool != nil && !bar ? PoolBoard.bleed : 0, backdrop: Look.bgColors(v.kind)) {
            HStack(spacing: 8) {
                // القائمة: علامة ثلاث نقاط بس (بمقاس علامة الدردشة والميكروفون)، فتاخذ مكان أقل وتكبر النتيجة
                Button { menuSheet = .main } label: { TableIcon.face("ellipsis", size: 36) }
                    .buttonStyle(RaisedStyle(base: Palette.green700, fg: Palette.goldSoft, border: Palette.gold, radius: 18))
                    .accessibilityLabel(spokenText("القائمة"))
                    // قارئ الشاشة: الإجراءات (سحب لفوق أو تحت) تفتح الصفحة المطلوبة على طول
                    // كل اللي في القائمة (حسب صلاحيتك: مالك أو منضم)
                    .accessibilityActions {
                        let owner = v.ownerUid == uid
                        Button(tr("اللاعبون")) { menuSheet = .players }
                        if let url = howToURL(v.kind) { Button(tr("كيفية اللعب")) { HowTo.shared.open = url } }
                        if owner && v.playing && v.kind != "chess" && v.allPro && Session.shared.profile?.isPro == true { Button(tr("المؤقت")) { timerOpen = true } }
                        if !conn.local && v.tour == nil {
                            if owner { Button(tr("دعوة صديق")) { menuSheet = .invite } }
                            Button(tr("الأصدقاء")) { menuSheet = .friends }
                            Button(tr("مشاهدة إعلان")) { Ads.watch() }
                        }
                        // البطولة: المتفرج دايم، واللاعب لو سمح المنظّم
                        if !conn.local && (v.tour == nil || v.tour?.player == false || v.tour?.voice == true) {
                            Button(tr(Voice.shared.joined ? "مغادرة المحادثة الصوتية" : "الانضمام للمحادثة الصوتية")) {
                                if Voice.shared.joined { Voice.shared.leave() } else { Voice.shared.join(v.id, uid: uid) }
                            }
                        }
                        Button(tr("الإعدادات")) { menuSheet = .settings }
                        if v.pinnedOwner {
                            Button(tr("من يمكنه رؤية الطاولة")) { menuSheet = .viewers }
                            Button(tr("تغيير كلمة المرور")) { menuSheet = .password }
                        }
                        if owner { Button(tr("تغيير اللعبة")) { menuSheet = .changeGame } }
                        if owner && (v.hasGame || v.seats.contains { $0 != nil }) { Button(tr("إيقاف اللعبة")) { menuSheet = .stop } }
                        Button(tr("مغادرة الطاولة")) { confirmLeave = true }
                    }
                // مكان زر «السجل» محجوز دائماً (في الألعاب اللي ما فيها سجل يبقى مكانه فاضي ومخفي)
                // فزر القائمة واسم الطاولة ما يتحركون لما تتغير اللعبة أو تبدأ
                if v.kind == "baloot" { LogButton { historyOpen = true } }
                else if v.domino != nil { LogButton { dominoLogOpen = true } }
                else if !chess { LogButton {}.hidden().accessibilityHidden(true) }
                if chess {
                    // الشطرنج: الدور بين القائمة والعلامات (فما ياخذ سطر من مساحة الرقعة)
                    let status = v.cards?.status ?? ""
                    Text(trSpoken(status.isEmpty ? " " : status)).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Palette.goldSoft)
                        .lineLimit(1).minimumScaleFactor(0.6).frame(maxWidth: .infinity).accessibilityAddTraits(.isHeader)
                } else if let g = v.game, v.kind == "baloot" {
                    // البلوت: النقاط بين الأزرار فوق (لنا ولهم وتحتها 152)
                    BalootTopScore(v: v, g: g).frame(maxWidth: .infinity).layoutPriority(1)
                } else { Spacer(minLength: 0) }
                topIcons(v)
            }
            // البلوت: شريط فوق له خلفية من طرف الشاشة لطرفها وخط ذهبي تحته (يتلون مع الثيم)
            .background(alignment: .bottom) {
                if v.kind == "baloot" && v.game != nil {
                    VStack(spacing: 0) {
                        Palette.green800.opacity(0.92)
                        Palette.gold.opacity(0.7).frame(height: 1.5)
                    }
                    .padding(.horizontal, -24).padding(.top, -120).padding(.bottom, -7.5)
                    .accessibilityHidden(true)
                }
            }
            // العلامات فوق: اسم الطاولة والمالك سطر صغير فوق النقاط على طول
            // كل شي مكانه ثابت: القفل في أول السطر (مكانه محجوز لو الطاولة مفتوحة)، والكلام يبدأ بعده دايماً من نفس النقطة،
            // فاسم أطول أو أقصر، أو قفل الطاولة وفتحها، ما يحرك شي
            HStack(spacing: 5) {
                Image(systemName: "lock.fill").font(.system(size: 12, weight: .bold)).foregroundColor(Palette.gold)
                    .frame(width: 16, height: 16).opacity(lockText(v).isEmpty ? 0 : 1)
                Text(trSpoken(headline(v))).foregroundColor(Palette.textDim)
                    .font(.system(size: fsT(12))).lineLimit(1).minimumScaleFactor(0.4)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(headline(v) + (lockText(v).isEmpty ? "" : "، \(lockText(v))")))
                .accessibilityAddTraits(.isHeader)
                // سطر صغير بين الأزرار والنقاط: ياخذ ارتفاع ثابت (والخط يبان في المسافة اللي حوله)
                .fixedSize(horizontal: false, vertical: true).frame(height: 1)
            if !v.hasGame {
                // صفحة المقاعد تتمرر داخل مكانها (الطاولة ثابتة)، فما ينقص منها شي
                ScrollView {
                    VStack(spacing: 12) {
                        if v.wait != nil { WaitRoom(v: v, uid: uid) } else if v.tour != nil { TourLobby(v: v, uid: uid, conn: conn) } else if let q = v.quick { QuickWait(v: v, q: q, uid: uid, conn: conn) { conn.send("leave"); exit() } } else { SeatsLobby(v: v, uid: uid, conn: conn) }
                    }
                }
            } else if let d = v.domino {
                DominoBoard(v: v, d: d, conn: conn, isOwner: v.ownerUid == uid) { dominoLogOpen = true }
            } else if let j = v.jackaroo {
                // الجاكارو تملأ المساحة كلها بنفسها
                JackarooBoard(v: v, j: j, conn: conn, isOwner: v.ownerUid == uid)
            } else if let l = v.ludo {
                // اللودو في منتصف الشاشة: مسافة فوقها مثل اللي تحتها
                Spacer(minLength: 0)
                LudoBoard(v: v, l: l, conn: conn, isOwner: v.ownerUid == uid)
            } else if let c = v.cards {
                // ألعاب الورق الجديدة: لوحة وحدة للأربع، تملأ المساحة الباقية
                if let p = c.pool { PoolBoard(v: v, c: c, p: p, conn: conn, isOwner: v.ownerUid == uid) }
                else { CardsBoard(v: v, c: c, conn: conn, isOwner: v.ownerUid == uid) }
            } else if let g = v.game {
                BalootBoard(v: v, g: g, uid: uid, conn: conn).padding(.horizontal, -16)
            }
            if v.hasGame && v.cards == nil && v.game == nil && v.jackaroo == nil && v.domino == nil { Spacer(minLength: 0) }
            // الدومينو: قطعك وتحتها أزرارك
            if let d = v.domino { DominoHand(v: v, d: d, conn: conn) }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            // لوحة الأزرار يكمل لونها لآخر الشاشة
            Color.clear.frame(height: 1).frame(maxWidth: .infinity)
                .background(bar ? BAR_BOTTOM : Color.clear, ignoresSafeAreaEdges: .bottom)
                // اللودو مع VoiceOver: اختيار الرقم والحجر عائم آخر الشاشة (ما يحرك الطاولة)
                .overlay(alignment: .top) {
                    if let l = v.ludo {
                        LudoFloatingChoices(v: v, l: l, conn: conn)
                            .fixedSize(horizontal: false, vertical: true)
                            .frame(maxWidth: .infinity)
                            .alignmentGuide(.top) { $0[.bottom] }
                    }
                }
        }
        // الفقاعة: آخر رسالة لحظات تحت علامة الدردشة فوق، عشان ما تغطي الأزرار ولا الأوراق
        .overlay(alignment: .topTrailing) { if !chatOpen { ChatToast(conn: conn).padding(.top, 54) } }
        // شاشة النقاط بين الجولتين
        .overlay { if let g = v.game { RoundResultLayer(v: v, g: g, demo: tableId.hasPrefix("demo:")) } }
        // القيد الحر: شاشة المسجّل، و«فلان يسجّل» للباقين، وبطاقة النتيجة
        .overlay {
            if let g = v.game { FreeQaidLayer(v: v, g: g, demo: tableId.hasPrefix("demo:")) { conn.send(["type": "action", "action": $0]) } }
        }
        // اللعب السريع خلص: العب مرة ثانية أو خروج
        .overlay(alignment: .bottom) {
            if let q = v.quick, q.phase == "over", v.mySeat != nil { QuickOver(q: q, conn: conn) { conn.send("leave"); exit() }.padding(.bottom, 12) }
        }
        // تنبيه لحظة (مثل حظر المطوّر من الدردشة أو الصوت أو القيد)
        .overlay(alignment: .top) { NoticeBanner().padding(.top, 96) }
        .overlay(alignment: .bottom) { TipBanner().padding(.bottom, 64) }
        // انقطع الاتصال: تنبيه طافي فوق الشاشة (كان سطر داخل الصفحة يدف الطاولة والأوراق لتحت)
        .overlay(alignment: .top) {
            if !conn.connected {
                Note("انقطع الاتصال — جارٍ إعادة المحاولة…")
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(RoundedRectangle(cornerRadius: 10).fill(Palette.green900.opacity(0.92)))
                    .padding(.top, 56)
            }
        }
        .sheet(isPresented: $chatOpen, onDismiss: { conn.chatOpen = false }) { ChatSheet(conn: conn) { chatOpen = false } }
        .sheet(isPresented: $historyOpen) { HistoryView(history: v.history) { historyOpen = false } }
        .sheet(isPresented: $timerOpen) {
            Sheet(title: "إعدادات المباراة") {
                Note("تقدر تغيّر وقت الدور أو توقفه والمباراة شغالة.")
                ForEach(TURN_LIMITS, id: \.self) { s in
                    if v.clockLimit == s { MButton("✓ \(turnLimitLabel(s))", .primary, label: "\(turnLimitLabel(s))، الحالي") { timerOpen = false } }
                    else { MButton(turnLimitLabel(s)) { timerOpen = false; conn.send("turnLimit", ["turnLimit": s]) } }
                }
                if v.game != nil { Note("🔒 إعلان المشاريع \(v.manualProjects ? "يدوي" : "تلقائي")، والقيد والقطع \(v.qaid ? "مفعّل" : "مو مفعّل"): ينضبطون قبل بداية المباراة بس.") }
            }
        }
        .sheet(isPresented: $dominoLogOpen) {
            if let d = (conn.view ?? v).domino { DominoLogView(d: d) { dominoLogOpen = false } }
        }
        // طلب انضمام لطاولتك الخاصة من صديق
        // قبول: يدخل على طول؛ تجاهل: يبقى طلبه معلّق 5 دقائق؛ رفض: ما يقدر يدخل أو يطلب نصف ساعة
        // نافذة في منتصف الشاشة بنفس شكل التطبيق (مثل الأندرويد): فلان طلب الانضمام
        .overlay {
            if let r = conn.joinRequest {
                let answer = { (a: String) in
                    conn.send(["type": "joinAnswer", "uid": r.uid, "answer": a, "accept": a == "accept"])
                    conn.joinRequest = nil
                }
                ZStack {
                    Color.black.opacity(0.55).ignoresSafeArea()
                        .onTapGesture { answer("ignore") }
                        .accessibilityHidden(true)
                    VStack(spacing: 12) {
                        Text(trSpoken("\(r.name) طلب الانضمام"))
                            .font(.system(size: fsT(21), weight: .bold)).foregroundColor(Palette.gold)
                            .multilineTextAlignment(.center).frame(maxWidth: .infinity)
                            .accessibilityAddTraits(.isHeader)
                        MButton("قبول", .primary) { answer("accept") }
                        MButton("تجاهل") { answer("ignore") }
                        MButton("رفض", .danger) { answer("reject") }
                    }
                    .padding(16)
                    .frame(maxWidth: 420)
                    .background(RoundedRectangle(cornerRadius: 14).fill(Palette.green800))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold, lineWidth: 1))
                    .padding(16)
                    .accessibilityElement(children: .contain)
                    .accessibilityAddTraits(.isModal)
                    .accessibilityAction(.escape) { answer("ignore") }
                }
            }
        }
        // الضغط على اسم لاعب: القائمة تنفتح على خياراته
        // كيفية اللعب: تسكّر القائمة أول، بعدين تنفتح صفحة الشرح داخل التطبيق
        .onReceive(HowTo.shared.$open) { u in
            guard let u else { return }
            HowTo.shared.open = nil
            if menuSheet != nil { menuSheet = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { howTo = u } } else { howTo = u }
        }
        .sheet(isPresented: Binding(get: { howTo != nil }, set: { if !$0 { howTo = nil } })) {
            if let u = howTo {
                HowToView(url: u) { howTo = nil }
                    .onAppear { Announcer.gameMuted = true }
                    .onDisappear { Announcer.gameMuted = false }
            }
        }
        .onReceive(PlayerMenu.shared.$open) { u in if let u { menuSheet = .member(u); PlayerMenu.shared.open = nil } }
        .sheet(item: $menuSheet) { start in
            TableMenu(v: conn.view ?? v, uid: uid, conn: conn, onLeave: { menuSheet = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { confirmLeave = true } }, onClose: { menuSheet = nil }, start: start,
                      // المالك المشترك في الباقة الاحترافية: إعداد المؤقت والمباراة شغالة (داخل القائمة)
                      onTimer: v.ownerUid == uid && v.playing && v.kind != "chess" && v.allPro && Session.shared.profile?.isPro == true
                        ? { menuSheet = nil; DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { timerOpen = true } } : nil)
                // والقائمة مفتوحة (وكل صفحاتها): VoiceOver ما يقرأ أحداث اللعب، وترجع أول ما تسكّرها
                .onAppear { Announcer.gameMuted = true }
                .onDisappear { Announcer.gameMuted = false }
        }
        // طاولة بدون نت ورجع النت: نسأله يطلع للرئيسية (يلعب مع أخوياك) أو يكمل (ما يبان متصل لين يطلع)
        .onChange(of: net.online) { on in if on && conn.local && !netAsked { netAsked = true; Announcer.announce("رجع الإنترنت"); netBack = true } }
        .alert(tr("رجع الإنترنت"), isPresented: $netBack) {
            Button(tr("نعم")) { conn.send("leave"); exit() }
            Button(tr("لا"), role: .cancel) {}
        } message: {
            Text(tr("تبي تطلع من الطاولة وترجع للرئيسية عشان تلعب مع أخوياك؟"))
        }
        .confirm("مغادرة الطاولة", isPresented: $confirmLeave,
                 message: v.playing && v.mySeat != nil ? "المباراة جارية — سيحل روبوت مكانك. هل تريد المغادرة؟" : "هل تريد مغادرة الطاولة؟",
                 confirm: "مغادرة") {
            conn.send("leave")
            exit()
        }
    }
}

struct BalootBoard: View {
    let v: TableView
    let g: GameView
    let uid: String
    @ObservedObject var conn: TableConnection
    /// آخر أكلة انتهت مهلة عرضها (بعدها تختفي أوراقها). الحساب فوري في نفس الإطار، فما تختفي الأوراق وترجع
    @State private var releasedTrick: Int?
    /// مؤشر VoiceOver: حين يختفي العنصر اللي ضغطته (ورقة لعبتها، أو أزرار المزايدة) ينتقل لأقرب عنصر
    /// بدل ما يقفز لأعلى الشاشة، وإعلان حركتك يقطع قراءته
    /// بعد ما تضغط زر شراء/دبل: الورقة اللي يروح لها المؤشر لما تختفي الأزرار
    @State private var pendingFocus: Card?
    /// بعد ما تلعب ورقة: المؤشر ينتقل لكلمة «أوراقك» (فوق أوراقك) لما تختفي الورقة
    /// مؤشر قارئ الشاشة على مكان في يدك (مو على ورقة بعينها): المكان يبقى بعد ما تلعب
    @AccessibilityFocusState private var slotFocus: Int?
    /// مكان الورقة اللي لعبتها: لو كانت آخر ورقة في اليد (مكانها يختفي) ننقل المؤشر للي قبلها
    @State private var playedPos: Int?
    /// مؤشر VoiceOver على ورقة من أوراقك (يبقى صحيح حتى لو اختفت الورقة اللي عليها المؤشر)
    @State private var focusInHand = false
    /// البلوت مع إعلان المشاريع يدوي: الورقة الثانية من الشايب والبنت تنتظر جوابك (تعلن بلوت أو لا)
    @State private var balootAsk: Card?
    /// شكل أوراقك من قائمة المظهر (صف واحد أو صفين)
    @ObservedObject private var look = Look.shared
    @State private var prevGame: GameView?
    @State private var lastTurn: String?
    /// هدايا البلوت: نافذة الملصقات، والنار والاهتزاز
    @State private var giftOpen = false
    @ObservedObject private var fx = BalootFx.shared
    @State private var shakeP: CGFloat = 1

    private var mySeat: Int? { v.mySeat }
    private var me: Int { v.mySeat ?? 0 }
    private var myTeam: Int { teamOf(me) }
    private var shownTrick: [PlayedCard] {
        // (التسجيلة تنهي الصكة على طول: ما نرجّع أوراق الأكلة اللي قبل)
        g.trick.isEmpty && g.trickNo > 0 && releasedTrick != g.trickNo && g.qaidCorrect == nil ? (g.lastTrick ?? g.trick) : g.trick
    }
    /// قدام كل لاعب: أوراقه الباقية مكشوفة بعد «سوا» (ثانيتين قبل ما تنحسب الصكة)، وإلا أوراق مشروعه
    private func shownFaces(_ seat: Int) -> [Card] {
        if let h = g.sawaHands, seat < h.count { return h[seat] }
        return text.faces(seat)
    }
    private var text: BalootText { BalootText(view: v, g: g, shownTrick: shownTrick) }

    private func act(_ a: JSON) { conn.send(["type": "action", "action": a]) }

    /// مشروعك (اللفة الثانية): صغير على طرف أوراقك، بعنوان «مشروعك»
    @ViewBuilder private var myProject: some View {
        let f = g.sawaHands == nil ? text.faces(me) : []
        if mySeat != nil && !f.isEmpty {
            VStack(spacing: 2) {
                Text(trSpoken("مشروعك")).font(.system(size: fsT(11), weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1)
                ProjectFaces(sorted: f, maxWidth: 76, onTap: { ProjectSpot.shared.spot = Spot(title: "مشروعك", cards: f) })
            }
            .fixedSize().padding(.horizontal, 2).accessibilityHidden(true)
        }
    }

    private func read(_ dir: SwipeDir) -> Bool {
        // نقرأ من آخر حالة وصلت من الخادم وقت الإيماءة نفسها، فلا تُقرأ حالة قديمة
        let text = conn.view.flatMap { v in v.game.map { BalootText(view: v, g: $0, shownTrick: $0.trick) } } ?? self.text
        switch dir {
        case .left: Announcer.announceCut(text.trick())
        case .right: let c = text.contract(); if !c.isEmpty { Announcer.announceCut(c) }
        case .up: Announcer.announceCut(text.projects())
        case .down: Announcer.announceCut(text.turn())
        }
        return true
    }

    /// المقاسات كلها من المساحة الموجودة، فأي جوال (قصير أو طويل) تطلع فيه الشاشة كاملة بدون تمرير
    private struct BigSizes {
        let w: CGFloat, card: CGFloat, handW: CGFloat, handH: CGFloat, tableW: CGFloat, tableH: CGFloat, trick: CGFloat
        let gap: CGFloat, scores: CGFloat, partner: CGFloat, note: CGFloat, bar: CGFloat
        var cardH: CGFloat { card * 1.45 }
        /// صفين: أربع أوراق قدام، ووراها الباقي طالع نصه الفوق
        let rows: Bool
        /// مقدار ما يطلع من الصف اللي ورا
        var backPeek: CGFloat { cardH * 0.5 }
        init(_ size: CGSize, seated: Bool, rows: Bool = false) {
            w = size.width
            self.rows = rows
            // الجوال القصير: كل شي أضغط شوي، واسم الشريك ينزل على حافة الطاولة
            let short = size.height < 660
            gap = short ? 2 : 6; scores = 0
            partner = short ? 96 : 110; note = short ? 40 : 46; bar = short ? 58 : 72
            if rows {
                // أربع جنب بعض بعرض الشاشة، وطول الصفين (ورقة ونص) ما يزيد عن ثلث الشاشة تقريباً
                card = min((w - 16) / 4 - 4, (size.height * (short ? 0.27 : 0.3) - 16) / 1.45 / 1.5, 150)
                handW = w
                handH = seated ? card * 1.45 * 1.5 + (short ? 12 : 16) : 104
            } else {
                card = min(w * 0.265, size.height * (short ? 0.2 : 0.224) / 1.45, 150)
                handW = min(w, card * 5.2)
                handH = seated ? card * 1.45 + (short ? 12 : 16) : 104
            }
            let rest = max(110, size.height - scores - partner - note - handH - (seated ? bar : 0) - gap * 6)
            tableW = min(w - 68, rest * 1.75, 640)
            tableH = min(rest, tableW * 0.86)
            trick = min(98, max(58, tableH * 0.335))
        }
    }

    var body: some View {
        Group {
            GeometryReader { geo in bigBody(BigSizes(geo.size, seated: mySeat != nil, rows: look.balootRows == 1)) }
        }
        .onAppear { Gestures.shared.set("baloot") { read($0) }; prevGame = g; lastTurn = turnKey(g); releasedTrick = g.trickNo }
        .alert(tr("إعلان مشروع بلوت؟"), isPresented: Binding(get: { balootAsk != nil }, set: { if !$0 { balootAsk = nil } }), presenting: balootAsk) { c in
            Button(tr("نعم")) { balootAsk = nil; act(["type": "declareBaloot"]); sendPlay(c) }
            Button(tr("لا"), role: .cancel) { balootAsk = nil; sendPlay(c) }
        }
        .onDisappear { Gestures.shared.clear("baloot"); fx.fireArmed = false }
        // النار: الطاولة كلها تهتز نص ثانية
        .modifier(ShakeEffect(progress: shakeP))
        .onChange(of: fx.shakeNo) { _ in
            var t = Transaction(); t.disablesAnimations = true
            withTransaction(t) { shakeP = 0 }
            DispatchQueue.main.async { withAnimation(.linear(duration: 0.65)) { shakeP = 1 } }
        }
        .sheet(isPresented: $giftOpen) { GiftSheet(v: v, conn: conn, open: $giftOpen) }
        // بعد آخر ورقة في الأكلة: نبقي الأوراق الأربع ظاهرة لحظة قبل أن تذهب لصاحبها.
        // المهلة مربوطة برقم الأكلة نفسه (مو بوصول رسالة): كانت تفوت أحياناً فتبقى الأوراق معلقة لين يلعب اللي بعده
        .task(id: g.trickNo) {
            let n = g.trickNo
            if releasedTrick != n { try? await Task.sleep(nanoseconds: UInt64(TRICK_HOLD * 1_000_000_000)) }
            if !Task.isCancelled { releasedTrick = n }
        }
        // المؤشر على ورقة: نتذكره. طلع منها وأوراقك موجودة: انتقلت بنفسك لعنصر ثاني
        // (لو أوراقك خلصت فالورقة اختفت من تحته، ونبقيه محسوب عشان ننقله لعنوان «أوراقك»)
        .onChange(of: slotFocus) { f in
            if let f { focusInHand = f >= 0 } else if !g.myHand.isEmpty { focusInHand = false }
        }
        .onChange(of: conn.version) { _ in
            Gestures.shared.set("baloot") { read($0) }
            settleFocus()
            // إعلان "دورك" مرة واحدة عند بداية الدور
            // النغمة أولاً (فورية)، ثم الإعلان
            // الجرس أولاً، ثم "دورك" بعد لحظة: VoiceOver يخفض الأصوات وهو يتكلم فكان يغطي الجرس
            // صوت "دورك" المنطوق يكفي؛ VoiceOver يعلنها فقط إذا كان الصوت مطفأ (الكتم العام)
            let key = turnKey(g)
            if let key, key != lastTurn, Prefs.muted { Announcer.announceGame("دورك") }
            lastTurn = key
            prevGame = g
        }
    }

    private var usLabel: String { mySeat == nil ? "\(text.name(0)) و\(text.name(2))" : "لنا" }
    private var themLabel: String { mySeat == nil ? "\(text.name(1)) و\(text.name(3))" : "لهم" }

    @ViewBuilder private func tag(_ rel: Int, partner: Bool = false, wide: Bool = false, sideWidth: CGFloat = 92, above: Bool = false) -> some View {
        let s = (me + rel) % 4
        PlayerTag(v: v, g: g, seat: s, faces: shownFaces(s), kind: g.sawaHands == nil ? text.kinds(s) : nil, notes: tagNotes(g, s), partner: partner, wide: wide, conn: conn, me: uid,
                  sideWidth: sideWidth, projectAbove: above, side: rel, avatar: 44, fanK: SHORT_SCREEN ? 0.7 : 0.88)
    }

    /// النقاط سطر واحد، والطاولة كبيرة واللاعبين على حوافها، وأوراقك صف واحد بعرض الشاشة، والأزرار تحتها
    private func bigBody(_ z: BigSizes) -> some View {
        VStack(spacing: z.gap) {
            // النقاط فوق في شريط الأزرار (BalootTopScore)
            Spacer(minLength: 0)
            VStack(spacing: 0) {
                // سطر ملاحظته ينزل على حافة الطاولة، فما ياخذ من مساحتها
                tag(2, partner: mySeat != nil, wide: true).frame(height: z.partner, alignment: .top).zIndex(3)
                ZStack {
                    bigTable(z)
                    // مركز صورة اللاعب على حافة الطاولة (وما يطلع برا الشاشة)
                    // (الجوال القصير طاولته صغيرة: اللاعبين لطرف الشاشة، فأوراق مشاريعهم ما تغطي الأوراق الملعوبة)
                    let dx = SHORT_SCREEN ? z.w / 2 - 46 : min(z.tableW / 2 - 12, z.w / 2 - 46)
                    // اللاعب اللي بعدك يمين دايماً (مثل جهة ورقته)، بأي لغة
                    HStack(spacing: 0) {
                        tag(1).frame(width: 92)
                        Spacer(minLength: 0)
                        tag(3).frame(width: 92)
                    }
                    .frame(width: dx * 2 + 92)
                    .environment(\.layoutDirection, .rightToLeft)
                }
                .frame(height: z.tableH)
            }
            .frame(maxWidth: .infinity)
            .overlay(ProjectSpotlight(g: g, text: text, faces: (0..<4).map { text.faces($0) }, flat: v.id == "demo-flat"))
            .overlay { matchOverPanel }
            .zIndex(1)
            Spacer(minLength: 0)

            if let mine = mySeat {
                if z.rows { rowsHand(z) } else { bigHand(card: z.card, handW: z.handW, handH: z.handH) }
                // سطرك تحت أوراقك: صورتك و«أنت» (أو «دورك» وملاحظاتك) في النص، ومستواك يمين، والهدية والنار يسار. ثابت دايماً
                myStrip(mine, h: z.note).frame(height: z.note)
                bar(z).background(BarPanel())
            } else {
                tag(0, wide: true, above: true).frame(height: z.handH)
            }
        }
    }

    /// صف الأزرار: مكانه وطوله محجوز دائماً، فالطاولة وأوراقك ما تتحرك
    private func bar(_ z: BigSizes) -> some View {
        HStack(spacing: 8) { actionButtons }
            .environment(\.barButton, true)
            .padding(.horizontal, 12)
            .frame(maxWidth: 560).frame(maxWidth: .infinity)
            .frame(height: z.bar)
    }

    /// الطاولة الكبيرة: من فوق (بلا ميلان) عشان الأوراق تبان واضحة
    private func bigTable(_ z: BigSizes) -> some View {
        ZStack {
            let shape = Look.shape == 0 ? AnyShape(Ellipse()) : Look.tableShape(Look.shape)
            shape.fill(RadialGradient(colors: Look.rim, center: .center, startRadius: 0, endRadius: z.tableW / 2))
                .shadow(color: .black.opacity(0.6), radius: 12, y: 8)
            // إطار مزخرف على الحافة (خطوط مايلة فاتحة وغامقة)، ياخذ لون الحافة اللي اخترته
            shape.stroke(Color(red: 1, green: 0.945, blue: 0.76).opacity(0.44), style: StrokeStyle(lineWidth: 7, dash: [5, 4])).padding(5.5)
            shape.stroke(Color.black.opacity(0.27), style: StrokeStyle(lineWidth: 7, dash: [4, 5], dashPhase: 4)).padding(5.5)
            shape.stroke(Palette.gold.opacity(0.6), lineWidth: 1).padding(5.5)
            shape.fill(RadialGradient(colors: Look.felt, center: .center, startRadius: 0, endRadius: z.tableW / 2)).padding(11)
            shape.stroke(Palette.gold.opacity(0.4), lineWidth: 1).padding(11)
            if (g.phase == "bidding" || g.phase == "doubling" || g.phase == "waraq"), let q = g.qaba {
                VStack(spacing: 3) {
                    Text(trSpoken("ورقة الأرض")).font(.system(size: fsT(13))).foregroundColor(Palette.text.opacity(0.85))
                    TableCard(card: q, width: z.trick * 1.05, height: z.trick * 1.05 * 1.45, corner: 8)
                }
            }
            let k = z.trick / 74
            ForEach(shownTrick, id: \.seat) { p in
                let rel = (p.seat - me + 4) % 4
                let place: (CGFloat, CGFloat, Double) = rel == 0 ? (0, 36 * k, 3) : rel == 1 ? (47 * k, 2, 9) : rel == 2 ? (0, -36 * k, -4) : (-47 * k, 2, -9)
                TableCard(card: p.card, width: z.trick, height: z.trick * 1.45, corner: 7)
                    .rotationEffect(.degrees(place.2))
                    .offset(x: place.0, y: place.1)
                    .transition(.asymmetric(insertion: .offset(x: place.0 * 1.5, y: place.1 * 1.5).combined(with: .opacity).combined(with: .scale(scale: 0.85)), removal: .opacity))
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .animation(Announcer.readerOn ? nil : .easeOut(duration: 0.35), value: shownTrick.count)
        .frame(width: z.tableW, height: z.tableH)
        .contentShape(Rectangle())
        .onTapGesture { _ = read(.left) }
        .accessibilityHidden(true)
        // مربع قارئ الشاشة بين اسمي اللاعبين على الجنبين (كان بعرض الطاولة كلها ويركب عليهم)
        .overlay {
            Color.clear.frame(width: min(z.tableW, z.w - 180), height: z.tableH)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText("وسط الطاولة: \(text.trick())"))
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { _ = read(.left) }
                .allowsHitTesting(false)
        }
        .overlay(alignment: .bottom) { sawaFaces(me, title: mySeat != nil ? "أوراقك" : "أوراق \(v.seat(me)?.username ?? "")").offset(y: 28) }
        .overlay(alignment: .top) { sawaFaces((me + 2) % 4, title: "أوراق \(v.seat((me + 2) % 4)?.username ?? "")").offset(y: -10) }
    }

    /// بعد «سوا»: أوراق اللاعب مكشوفة قدامه على حافة الطاولة من جهته
    @ViewBuilder private func sawaFaces(_ seat: Int, title: String) -> some View {
        if let sh = g.sawaHands, seat < sh.count, !sh[seat].isEmpty {
            ProjectFaces(sorted: sh[seat], maxWidth: 150, onTap: { ProjectSpot.shared.spot = Spot(title: title, cards: sh[seat]) })
                .fixedSize().accessibilityHidden(true)
        }
    }

    /// أوراقك صف واحد من طرف الشاشة لطرفها، بميلان بسيط، ورمز كل ورقة (زاويتها اليسرى) ظاهر
    private func bigHand(card: CGFloat, handW: CGFloat, handH: CGFloat) -> some View {
        let hand = sortHand(g.myHand)
        let mirror = !I18n.shared.rtl
        let n = hand.count
        // كثرت الأوراق تتداخل، وقلّت تتباعد لين تصير جنب بعض
        let step = n > 1 ? min((handW - 16 - card) / CGFloat(n - 1), card + 6) : 0
        return ZStack(alignment: .top) {
            ForEach(0..<n, id: \.self) { i in
                let c = hand[i]
                let k = (CGFloat(i) - CGFloat(n - 1) / 2) * (mirror ? -1 : 1)
                let legal = g.actions.legal.contains(c)
                let tap = {
                    guard legal else { Sounds.shared.illegal(); Announcer.announceNow("غير متاحة"); return }
                    if UIAccessibility.isVoiceOverRunning { Announcer.interruptNextEvents(); playedPos = i }
                    playCard(c)
                }
                // آخر ورقة يمين هي اللي فوق (تبان كاملة)، والباقي يبان منها قد الخطوة
                let last = i == (mirror ? 0 : n - 1)
                HandCard(card: c, legal: legal, width: card, tap: tap)
                    .rotationEffect(.degrees(Double(k) * (n > 5 ? 1.5 : 2)))
                    .offset(y: k * k * (n > 5 ? 0.75 : 1.7) * card / 104)
                    .modifier(HandStrip(label: c.label, width: last ? card : min(step, card), height: handH, priority: Double(i), actions: cardActions, focus: $slotFocus, id: i, tap: tap))
                    .offset(x: k * step)
                    .zIndex(mirror ? -Double(i) : Double(i))
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: handH, alignment: .top)
        .environment(\.layoutDirection, .leftToRight)
        .overlay(alignment: .topTrailing) { myProject.offset(y: -60) }
        .accessibilityElement(children: .contain)
    }

    /// «صفين» من قائمة المظهر: آخر أربع أوراق قدام كاملة، والباقي وراها طالع نصه الفوق (رقمها وشكلها واضح).
    /// خمس أوراق أو أقل (وقت الشراء، أو آخر الصكة): صف واحد جنب بعض
    private func rowsHand(_ z: BigSizes) -> some View {
        let hand = sortHand(g.myHand)
        let mirror = !I18n.shared.rtl
        let n = hand.count
        let two = n > 5
        // صف واحد: الأوراق جنب بعض، وتصغر شوي لو ما كفت الخمس
        let card = two ? z.card : min(z.card * 1.1, (z.handW - 16) / CGFloat(max(n, 4)) - 4)
        let step = card + 4
        let back = two ? n - 4 : 0
        // الصف اللي ورا فوق، والقدام ينزل عليه ويغطي نصه
        let frontY = two ? z.backPeek : (z.handH - 16 - card * 1.45) / 2
        return ZStack(alignment: .top) {
            ForEach(0..<n, id: \.self) { i in
                let c = hand[i]
                let inBack = i < back
                let row = inBack ? back : n - back
                let j = inBack ? i : i - back
                let x = (CGFloat(j) - CGFloat(row - 1) / 2) * step * (mirror ? -1 : 1)
                let legal = g.actions.legal.contains(c)
                let tap = {
                    guard legal else { Sounds.shared.illegal(); Announcer.announceNow("غير متاحة"); return }
                    if UIAccessibility.isVoiceOverRunning { Announcer.interruptNextEvents(); playedPos = i }
                    playCard(c)
                }
                HandCard(card: c, legal: legal, width: card, tap: tap)
                    .modifier(HandStrip(label: c.label, width: card, height: inBack ? z.backPeek : card * 1.45, priority: Double(i), actions: cardActions, focus: $slotFocus, id: i, tap: tap))
                    .offset(x: x, y: inBack ? 0 : frontY)
                    .zIndex(inBack ? Double(i) : 100 + Double(i))
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: z.handH, alignment: .top)
        .environment(\.layoutDirection, .leftToRight)
        .overlay(alignment: .topTrailing) { myProject.offset(y: -60) }
        .accessibilityElement(children: .contain)
    }

    /// الهدية والنار (البلوت أونلاين): على طرف سطر «أوراقك»، ما تاخذ مكان. وملصقك (لو أحد أرسل لك) جنبها
    @ViewBuilder private func giftButtons(_ mine: Int) -> some View {
        if !conn.local && v.kind == "baloot" && g.phase != "matchOver" {
            HStack(spacing: 6) {
                Button { giftOpen = true } label: { giftIcon("🎁", on: false) }
                    .accessibilityLabel(spokenText("هدية"))
                Button { toggleFire() } label: { giftIcon("🔥", on: fx.fireArmed) }
                    .accessibilityLabel(spokenText(fx.fireArmed ? "النار شغّالة، اضغط لإلغائها" : "النار، ٣٠ عملة"))
            }
            .environment(\.layoutDirection, .leftToRight)
        }
    }

    private func giftIcon(_ e: String, on: Bool) -> some View {
        Text(e).font(.system(size: 17))
            .frame(width: 34, height: 30)
            .background(RoundedRectangle(cornerRadius: 9).fill(on ? Color(red: 0.95, green: 0.45, blue: 0.1) : Palette.green700))
            .overlay(RoundedRectangle(cornerRadius: 9).stroke(on ? Color.orange : Palette.gold.opacity(0.5), lineWidth: on ? 2 : 1))
            .shadow(color: on ? .orange.opacity(0.8) : .clear, radius: 6)
    }

    /// النار: تشتعل (تختار بعدها الورقة) أو تنطفي قبل ما تلعب بدون ما ينخصم شي
    private func toggleFire() {
        if fx.fireArmed { fx.fireArmed = false; Announcer.announceNow("انشالت النار"); return }
        let p = Session.shared.profile
        if p?.unlimited != true, let c = p?.coins, c >= 0, c < Stickers.firePrice { Announcer.announceNow("رصيدك من العملات لا يكفي"); Sounds.shared.illegal(); return }
        fx.fireArmed = true
        Announcer.announceNow("النار شغّالة، اختر الورقة اللي ترميها")
    }

    /// سطرك تحت أوراقك: مستواك، وصورتك مع «أنت» أو «دورك» وملاحظاتك، والهدية والنار
    private func myStrip(_ mine: Int, h: CGFloat) -> some View {
        let turn = g.turn == mine && g.phase != "matchOver"
        let level = v.levels[mine].map { LEVEL_NAMES[min(max($0, 0), LEVEL_NAMES.count - 1)] }
        let notes = tagNotes(g, mine)
        let myTurn = turnKey(g) != nil
        var said = seatNote(g, mine).map { "أوراقك، أنت: \($0)" } ?? (g.myHand.isEmpty ? "أوراقك: ما عندك أوراق" : "أوراقك")
        if let level { said += "، مستواك \(level)" }
        if let id = v.stickers[mine] { said += "، عليك ملصق \(Stickers.names[id] ?? "")" }
        // الهدية والنار يمين، والتصنيف يسار، وأنت في النص
        return HStack(spacing: 0) {
            ZStack { giftButtons(mine) }.frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: 8) {
                TurnAvatar(v: v, seat: mine, turn: turn, uid: v.seatUid(mine), name: v.seat(mine)?.username ?? "", size: h - 8)
                    .overlay { if let id = v.stickers[mine] { StickerCircle(id: id, size: h - 8).allowsHitTesting(false) } }
                if myTurn || !notes.isEmpty {
                    HStack(spacing: 6) {
                        if myTurn { Text(trSpoken("دورك")).font(.system(size: fsT(14), weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1) }
                        NotesLine(notes: notes)
                    }
                } else {
                    Text(trSpoken("أنت")).font(.system(size: fsT(13), weight: .bold)).foregroundColor(Palette.textDim).lineLimit(1)
                }
            }
            // عنوان «أوراقك» ثابت دائماً: لما تختفي آخر ورقة ينتقل له مؤشر VoiceOver بدل ما يقفز لأعلى الشاشة
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(trSpoken(said)))
            .accessibilityAddTraits(.isHeader)
            .accessibilityFocused($slotFocus, equals: -1)
            ZStack {
                if let level {
                    Text(trSpoken(level)).font(.system(size: fsT(11), weight: .bold)).foregroundColor(Color(red: 0.165, green: 0.102, blue: 0)).lineLimit(1)
                        .padding(.horizontal, 7).padding(.vertical, 1)
                        .background(RoundedRectangle(cornerRadius: 6).fill(Palette.goldSoft))
                        .accessibilityHidden(true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .padding(.horizontal, 10)
    }

    /// سطر ملاحظتك (اشتريت، دبلت…): محجوز دائماً فأوراقك ما تتحرك
    private func handTitle(_ note: String?, _ mine: Int, size: CGFloat) -> some View {
        HStack(spacing: 6) {
            if let note { Text(trSpoken(note)).font(.system(size: fsT(size), weight: .bold)).foregroundColor(Palette.goldSoft).lineLimit(1) }
            NotesLine(notes: tagNotes(g, mine))
        }
        .frame(maxWidth: .infinity)
            // عنوان «أوراقك» ثابت دائماً (حتى لو خلصت أوراقك): لما تختفي آخر ورقة (لعبتها، انلعبت تلقائياً، أو «سوا»)
            // ينتقل له مؤشر VoiceOver بدل ما يقفز لأعلى الشاشة ويقطع قراءة الأحداث
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(trSpoken(seatNote(g, mine).map { "أوراقك، أنت: \($0)" } ?? (g.myHand.isEmpty ? "أوراقك: ما عندك أوراق" : "أوراقك"))))
            .accessibilityAddTraits(.isHeader)
            .accessibilityFocused($slotFocus, equals: -1)
    }

    @ViewBuilder private var matchOverPanel: some View {
        if g.phase == "matchOver" && g.outcomeStatus == "won" {
            // المشاهد: اسم الفريق الفائز بس (بلا «فريقك»)
            let w = g.outcomeWinner ?? 0
            VStack(spacing: 10) {
                Text(trSpoken(mySeat == nil ? "فاز فريق \(text.name(w)) و\(text.name(w + 2))" : w == myTeam ? "🎉 فاز فريقك!" : "فاز الفريق الآخر")).font(.system(size: fsT(21), weight: .bold)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
                if v.ownerUid == uid { NewMatchButton(label: "مباراة جديدة", v: v, conn: conn) }
            }
            .padding(.horizontal, 16).padding(.vertical, 12)
            .frame(maxWidth: 300)
            .background(RoundedRectangle(cornerRadius: 18).fill(Color(red: 0.04, green: 0.10, blue: 0.08).opacity(0.93)))
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold, lineWidth: 1.5))
        }
    }

    /// كل الأزرار: الشراء، الدبل، سوا، التسجيلة، المشاريع، ورق
    @ViewBuilder private var actionButtons: some View {
        // أزرار المزايدة
        if !g.actions.bids.isEmpty {
            // صف واحد جنب بعض (ما ينزل لسطر ثاني فالطاولة والأوراق ما تتحرك)
            HStack(spacing: 6) {
                ForEach(g.actions.bids) { b in
                    // اللفة الثانية: "ولا" بدل "بس"
                    let title = b.type == "pass" && g.bidRound == 2 ? "ولا" : b.label
                    let primary = b.type != "pass"
                    Button { toHand(); act(["type": "bid", "bid": b.raw]) } label: {
                        Text(trSpoken(title)).font(.system(size: fs(17), weight: .bold)).lineLimit(1).minimumScaleFactor(0.6)
                            .frame(maxWidth: .infinity, minHeight: 48).padding(.horizontal, 4)
                    }
                    .buttonStyle(RaisedStyle(base: primary ? Palette.gold : Palette.green700, fg: primary ? Palette.onGold : Palette.text, border: primary ? nil : Palette.gold))
                    .accessibilityLabel(spokenText(title))
                }
            }
        }
        // الدبل: الضغطة تعلن الدبل فوراً للجميع، ثم يختار صاحبه مقفل أو مفتوح
        if g.actions.doubleLabel != nil || g.actions.canPassDouble {
            HStack(spacing: 8) {
                // «بس» يمين و«دبل» يسار
                if g.actions.canPassDouble { SmallButton("بس") { toHand(); act(["type": "doublePass"]) } }
                if let label = g.actions.doubleLabel {
                    SmallButton(label, primary: true) {
                        toHand()
                        act(["type": "double"])
                    }
                }
            }
        }
        // سوا (اختياري): كل أوراقك مضمونة تاكل، تنحسب الأكلات الباقية لفريقك وتنتهي الصكة
        // القيد والقطع: تسجيلة، وإعلان مشروع، وسوا (بعد الشراء، مكان أزرار الصن والحكم)
        // (نهاية المباراة: زر التسجيلة يبقى عشر ثواني بعد آخر أكلة)
        // وقت اللعب ثلاث خانات ثابتة (المشروع يمين، تسجيلة في النص، سوا يسار) بحجم واحد، كل زر في مكانه دايماً
        if g.phase == "playing" || g.phase == "matchOver" {
            QaidButtons(v: v, g: g, act: act, onSawa: sawaFocus)
        } else if g.actions.canSawa {
            SmallButton("سوا", primary: true) { sawaFocus(); act(["type": "sawa"]) }
        }
        // إعلان المشاريع يدوي (خيار الباقة الاحترافية): أعلن مشروعك قبل ما تلعب ورقتك، وإلا يروح عليك
        if g.actions.canProject && v.manualProjects && g.phase != "playing" {
            SmallButton("أعلن مشروعك", primary: true) { act(["type": "declareProject"]) }
        }
        // «ورق»: أوراقك الخمس الأولى كلها ٧ و٨ و٩ بس — يعاد التوزيع. بعد الشراء يجيك دورك: بس أو ورق
        if g.actions.waraqDecision {
            HStack(spacing: 8) {
                SmallButton("بس") { toHand(); act(["type": "waraq", "call": false]) }
                SmallButton("ورق", primary: true) { toHand(); act(["type": "waraq", "call": true]) }
            }
        } else if g.actions.canWaraq {
            SmallButton("ورق", primary: true) { toHand(); act(["type": "waraq", "call": true]) }
        }
        if g.actions.chooseLock {
            HStack(spacing: 8) {
                SmallButton("مقفل", primary: true) { toHand(); act(["type": "doubleLock", "locked": true]) }
                SmallButton("مفتوح", primary: true) { toHand(); act(["type": "doubleLock", "locked": false]) }
            }
        }
    }

    /// إجراءات قارئ الشاشة على أوراقك (سحب لفوق أو لتحت والمؤشر على أي ورقة): نفس أزرار الشراء والدبل الظاهرة الحين
    private var cardActions: [(String, () -> Void)] {
        var out: [(String, () -> Void)] = []
        for b in g.actions.bids {
            out.append((b.type == "pass" && g.bidRound == 2 ? "ولا" : b.label, { act(["type": "bid", "bid": b.raw]) }))
        }
        // الدبل: «بس» أول خيار و«دبل» الثاني
        if g.actions.canPassDouble { out.append(("بس", { act(["type": "doublePass"]) })) }
        if let label = g.actions.doubleLabel { out.append((label, { act(["type": "double"]) })) }
        if g.actions.canSawa { out.append(("سوا", { act(["type": "sawa"]) })) }
        if g.actions.canProject && v.manualProjects { out.append(("مشروع", { act(["type": "declareProject"]) })) }
        // القيد: إعلان المشروع بالإيماءة (سحب لفوق أو تحت على أوراقك)، وفرشه، والتسجيلة من الأزرار
        for k in g.actions.declareKinds { out.append(("مشروع \(PROJECT_KIND_NAMES[k] ?? k)", { act(["type": "declareKind", "kind": k]) })) }
        if g.actions.canShowProject { out.append(("فرش المشروع", { if v.pickProject { ProjectPick.shared.open = true } else { act(["type": "showProject"]) } })) }
        if g.actions.waraqDecision { out.append(("بس", { act(["type": "waraq", "call": false]) })) }
        if g.actions.canWaraq { out.append(("ورق", { act(["type": "waraq", "call": true]) })) }
        if g.actions.chooseLock {
            out.append(("مقفل", { act(["type": "doubleLock", "locked": true]) }))
            out.append(("مفتوح", { act(["type": "doubleLock", "locked": false]) }))
        }
        return out
    }

    /// أزرار الشراء والدبل تختفي بعد الضغط: المؤشر ينتقل لأوراقك (لا فوق ولا تحت)
    /// تلعب ورقة: لو هي الثانية من الشايب والبنت (الحكم) مع الإعلان اليدوي، يسألك تعلن بلوت قبل
    private func playCard(_ c: Card) {
        if g.actions.canBaloot, let ct = g.contract, ct.mode == "hokm", c.suit == ct.trump, c.rank == "K" || c.rank == "Q" { balootAsk = c; return }
        sendPlay(c)
    }

    /// يلعب الورقة (ولو النار مشتعلة: تنرمى بقوة، والخادم يخصم ٣٠ عملة)
    private func sendPlay(_ c: Card) {
        let fx = BalootFx.shared
        if fx.fireArmed && v.kind == "baloot" {
            fx.fireArmed = false
            fx.mineSlam = true
            act(["type": "play", "card": c.json, "fire": true])
        } else { fx.mineSlam = false; act(["type": "play", "card": c.json]) }
    }

    private func toHand() { if let t = sortHand(g.myHand).last { pendingFocus = t } }

    /// ضغطت «سوا»: الزر يختفي، فالمؤشر ينتقل لعنوان «أوراقك» الحين (قبل ما توصل قراءة أوراق الكل فما يقطعها)
    private func sawaFocus() {
        guard UIAccessibility.isVoiceOverRunning else { return }
        slotFocus = -1
    }

    /// وصلت الحالة الجديدة
    private func settleFocus() {
        let hand = g.myHand
        // خلصت الأوراق (نهاية الجولة): ننسى مكان المؤشر في اليد. لو بقي محفوظ، أول ما تتوزع الأوراق الجديدة
        // يرجع المؤشر لنفس المكان ويقرأ الورقة، فيقطع قراءة النتيجة
        // ولو كان المؤشر على أوراقك (آخر ورقة انلعبت، أو «سوا»): ننقله لعنوان «أوراقك» الثابت،
        // فما يقفز لأعلى الشاشة (يقطع قراءة أوراق السوا والنتيجة) ولا يرجع لورقة لما تتوزع الأوراق الجديدة
        if hand.isEmpty {
            playedPos = nil
            if focusInHand && UIAccessibility.isVoiceOverRunning {
                focusInHand = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { slotFocus = -1 }
            } else if slotFocus != -1 { slotFocus = nil }
            return
        }
        // لعبت آخر ورقة في اليد: مكانها اختفى، ننقل المؤشر للمكان اللي قبله
        if let p = playedPos, hand.count < p + 1 || hand.count == 0 {
            playedPos = nil
            if hand.count > 0 { DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { slotFocus = hand.count - 1 } }
        } else if playedPos != nil, prevGame.map({ $0.myHand.count != hand.count }) == true { playedPos = nil }
        // أزرار الشراء اختفت: نحط المؤشر على أوراقك
        if let t = pendingFocus, g.actions.bids.isEmpty, g.actions.doubleLabel == nil, !g.actions.canPassDouble, !g.actions.chooseLock {
            pendingFocus = nil
            guard hand.contains(t), UIAccessibility.isVoiceOverRunning else { return }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.06) {
                // إعلان اللعب التالي يقطع قراءة اسم الورقة
                Announcer.interruptNextEvents()
                slotFocus = max(g.myHand.count - 1, 0)
            }
        }
    }

}

/// أصوات اللعب: تُستدعى مع كل حالة تصل من الخادم (لا من الشاشة)، فتشتغل والتطبيق في الخلفية.
/// نقارن الحالة الجديدة بالسابقة لنعرف ما حدث.
final class GameSoundTracker {
    private var prev: GameView?
    private var lastTurn: String?
    private var lastBidTurn: String?
    private var lastDoubleTurn: String?

    func update(_ v: TableView) {
        guard let g = v.game else { prev = nil; lastTurn = nil; return }
        let p = prev
        prev = g
        if let p {
            gameSounds(prev: p, g: g, mySeat: v.mySeat, v: v)
            // «سوا»: انتهى كشف الأوراق، تتجمع وتنحسب الصكة
            if p.sawaHands != nil && g.sawaHands == nil { Sounds.shared.collect() }
            // اكتملت الأكلة: صوت سحبها قبل أن تذهب لصاحبها
            if g.trickNo == p.trickNo + 1, g.lastTrick != nil, g.trick.isEmpty {
                // نفس لحظة انسحاب الأوراق (تختفي بعد TRICK_HOLD بالضبط)
                Sounds.shared.after(TRICK_HOLD) { Sounds.shared.collect() }
            }
        }
        // نغمة الدور (فورية، قبل إعلان "دورك")
        let key = turnKey(g)
        if let key, key != lastTurn { Sounds.shared.turn(soft: Announcer.readerOn) }
        lastTurn = key
        // أثناء الشراء: VoiceOver يقول «دور فلان» لما ينتقل الدور لغيرك (ودورك يقوله التعليق الصوتي).
        // شراء فلان (حكم/صن) ما يعيد «دور فلان» له: نعلن بس لما ينتقل الدور لشخص ثاني
        // بعد التوزيع: «دور فلان» ينتظر لين تخلص مهلة التوزيع (فتنسمع ورقة الأرض كاملة)
        let bidTurn: String? = g.phase == "bidding" && !g.dealing && g.turn != v.mySeat ? "\(g.bidRound)|\(g.turn)" : nil
        if let bidTurn, bidTurn != lastBidTurn {
            let who = v.seat(g.turn)?.username ?? "مقعد \(g.turn + 1)"
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.7) { Announcer.announceGame("دور \(who)") }
        }
        lastBidTurn = bidTurn
        // قرار الدبل: «دور فلان» ثم خياراته (بس أو دبل/ثري/فور/قهوة)
        let deciders = g.phase == "doubling" ? g.doubling.deciders : []
        let dblTurn: String? = deciders.isEmpty ? nil : "\(g.doubling.level)|\(deciders)"
        if let dblTurn, dblTurn != lastDoubleTurn {
            let label = g.doubling.label
            let text: String
            if let me = v.mySeat, deciders.contains(me) { text = "دورك، بس أو \(label)" }
            else {
                let names = deciders.map { v.seat($0)?.username ?? "مقعد \($0 + 1)" }
                text = "دور \(names.joined(separator: " و"))، \(names.count > 1 ? "يختارون" : "يختار") بس أو \(label)"
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.7) { Announcer.announceGame(text) }
        }
        lastDoubleTurn = dblTurn
    }

    private func gameSounds(prev: GameView, g: GameView, mySeat: Int?, v: TableView) {
        let s = Sounds.shared
        let total = { (x: GameView) in x.handCounts.reduce(0, +) }
        if total(g) > total(prev) { s.deal(newHand: total(g) - total(prev) > 12) }
        // الكل قال بس في اللفتين: إعادة توزيع (نفس عدد الأوراق) بصوت التوزيع مثل بداية الجولة
        else if g.phase == "bidding" && g.bidRound == 1 && (prev.bidRound == 2 || prev.dealer != g.dealer) && prev.phase == "bidding" { s.deal(newHand: true) }
        // الورقة الجديدة: آخر ورقة في الأكلة الحالية، أو الرابعة إن اكتملت الأكلة للتو
        var played: (Card, Card, Int)?
        if g.trickNo == prev.trickNo && g.trick.count > prev.trick.count { played = (g.trick.last!.card, g.trick.first!.card, g.trick.last!.seat) }
        // (لو الرابعة كانت ظاهرة قبل — لعبتها أنت لعب فوري — صوتها طلع خلاص)
        else if g.trickNo == prev.trickNo + 1, let lt = g.lastTrick, lt.count == 4, prev.trick.count < 4 { played = (lt[3].card, lt[0].card, lt[3].seat) }
        // النار: رقمها الجديد من الخادم (أو ورقتك اللي لعبتها بالنار): صوت صفقة بدل صوت الورقة، والطاولة تهتز
        let fx = BalootFx.shared
        let newSlam = v.slamNo != nil && v.slamNo != fx.lastSlam
        if let n = v.slamNo { fx.lastSlam = n }
        if let p = played {
            let (card, lead, seat) = p
            let trump = g.contract?.mode == "hokm" ? g.contract?.trump : nil
            _ = lead
            let mine = seat == mySeat && fx.mineSlam
            if mine || (newSlam && v.slamSeat == seat && seat != mySeat) {
                if mine { fx.mineSlam = false }
                s.slam()
                DispatchQueue.main.async { fx.shakeNo += 1 }
            }
            // أي ورقة حكم في الحكم (قطع أو أول ورقة في الأرض): صوت الحكم
            else if let trump, card.suit == trump { s.cut() } else { s.card() }
        }
        // إعلان المشروع (اللفة الأولى): صوت كل مشروع
        // (القيد: صوت المشروع أول ما يختار نوعه، وعند الفرش صوت الكشف بس)
        if g.kindDeclared.count > prev.kindDeclared.count { s.project(g.kindDeclared.dropFirst(prev.kindDeclared.count).map(\.kind)) }
        else if g.kindDeclared.isEmpty && g.declared.count > prev.declared.count { s.project(g.declared.dropFirst(prev.declared.count).flatMap(\.kinds)) }
        // كشف أوراق المشروع (اللفة الثانية)
        if g.declared.filter({ !$0.faces.isEmpty }).count > prev.declared.filter({ !$0.faces.isEmpty }).count { s.projectReveal() }
        if g.balootSeat != nil && prev.balootSeat == nil { s.baloot() }
        // القيد: صوت التسجيلة الصحيحة أو الغلط
        if let c = g.qaidCorrect, prev.qaidCorrect == nil { s.qaid(c) }
        // نهاية الصكة (بعد صوت سحب الأكلة الأخيرة)، ثم نهاية المباراة
        if let r = g.lastHand, prev.lastHand == nil {
            let team = mySeat.map(teamOf)
            var result = "neutral"
            if let team {
                let mine = r.points[safe: team] ?? 0, theirs = r.points[safe: 1 - team] ?? 0
                result = mine > theirs ? "win" : mine < theirs ? "lose" : "neutral"
            }
            s.after(TRICK_HOLD + 0.2) { s.handEnd(result, kaboot: r.kaboot != nil) }
            // المشاهد يسمع صوت الفوز، والخسران بس يسمع صوت الخسارة
            if g.outcomeStatus == "won" {
                let won = team.map { g.outcomeWinner == $0 } ?? true
                s.after(TRICK_HOLD + 1.6) { s.matchEnd(won: won) }
            }
        } else if g.outcomeStatus == "won" && prev.outcomeStatus != "won" {
            // القيد والقطع: النتيجة طلعت بعد مهلة التسجيلة
            let won = mySeat.map { g.outcomeWinner == teamOf($0) } ?? true
            s.after(0.3) { s.matchEnd(won: won) }
        }
        // المزايدة والدبل: أصوات منطوقة يرسلها الخادم مع الإعلان (Sounds.voices)
    }
}

private struct ScoreBox: View {
    let label: String
    let value: Int
    let mine: Bool
    /// سطر واحد: الاسم والرقم جنب بعض
    var slim = false
    /// نقاط الجولة اللي انتهت (جنب المجموع لين تبدأ الجولة الجاية)
    var plus: Int? = nil
    var body: some View {
        let lay = slim ? AnyLayout(HStackLayout(spacing: 12)) : AnyLayout(VStackLayout(spacing: 2))
        lay {
            Text(trSpoken(label)).font(.system(size: fsT(slim ? 14 : 12), weight: .semibold)).foregroundColor(Palette.textDim).lineLimit(slim ? 1 : nil).minimumScaleFactor(slim ? 0.6 : 1)
            // ما تاخذ مكان، فما يتحرك الرقم
            Text(trSpoken("\(value)")).font(.system(size: fsT(24), weight: .bold)).foregroundColor(Palette.gold)
                .overlay(alignment: .trailing) {
                    // مرساة بعرض صفر على طرف الرقم، والنقاط تطلع برا منها (يمين أو يسار حسب اتجاه الواجهة) بدون ما تركب على الرقم
                    if let plus {
                        HStack(spacing: 6) {
                            Color.clear.frame(width: 0, height: 1)
                            Text("\u{200E}+\(plus)").font(.system(size: fsT(13), weight: .bold)).foregroundColor(Color(red: 0.5, green: 0.88, blue: 0.63)).fixedSize()
                        }
                        .fixedSize()
                        .frame(width: 0, alignment: .leading)
                    }
                }
        }
        .padding(.horizontal, slim ? 6 : 0)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .padding(.vertical, 5)
        .background(LinearGradient(colors: [Palette.green700, Palette.green800], startPoint: .top, endPoint: .bottom))
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(mine ? Palette.gold : Palette.green700, lineWidth: 1))
        .shadow(color: .black.opacity(0.45), radius: 5, y: 4)
    }
}

/// تحت اسم اللاعب قبل توزيع بقية الورق: «الموزع»، ونوع ما اشتراه (حكم، صن، أشكل).
/// أول ما تتوزع بقية الأوراق تختفي كلها.
func seatNote(_ g: GameView, _ seat: Int) -> String? {
    let notes = tagNotes(g, seat)
    return notes.isEmpty ? nil : notes.map(\.text).joined(separator: "، ")
}

/// ملاحظة تحت اسم اللاعب. pill: شريط ذهبي واضح (وش اشترى، والدبل)
struct TagNote: Equatable {
    let text: String
    var suit: String? = nil
    var pill = true
}

/// تحت اسم كل لاعب: وش اشترى من أول ما يضغط (حتى قبل ما يتأكد) ويبقى طول الصكة، وآخر دبل عند صاحبه، و«الموزع» وقت الشراء
func tagNotes(_ g: GameView, _ seat: Int) -> [TagNote] {
    var out: [TagNote] = []
    if let c = g.contract {
        if c.buyer == seat {
            if c.mode == "hokm" {
                let suit = SUIT_NAMES[c.trump ?? ""] ?? ""
                out.append(TagNote(text: (g.bidRound == 2 || g.secondHokmSeat == seat ? "حكم ثاني " : "حكم ") + suit, suit: c.trump))
            } else { out.append(TagNote(text: c.qablak ? "قبلك صن" : c.qabaTo != c.buyer ? "أشكل" : "صن")) }
        }
        let d = g.doubling
        // الدبل والفور من المدبّل، والثري والقهوة من المشتري
        let doubler = !d.gahwa && d.level % 2 == 0 ? d.doubler : c.buyer
        if d.level > 1 || d.gahwa, doubler == seat {
            let lock = c.mode == "hokm" && !d.gahwa && d.lockPending == nil ? (d.locked ? " مقفل" : " مفتوح") : ""
            out.append(TagNote(text: (d.gahwa ? "قهوة" : [2: "دبل", 3: "ثري", 4: "فور"][d.level] ?? "") + lock))
        }
    } else if let p = g.pendingBuy, p.seat == seat {
        // ما تأكد بعد: ينكتب من أول ما يضغط
        switch p.kind {
        case "sun": out.append(TagNote(text: "صن"))
        case "ashkal": out.append(TagNote(text: "أشكل"))
        case "qablak": out.append(TagNote(text: "قبلك صن"))
        case "secondHokm": out.append(TagNote(text: "حكم ثاني"))
        default:
            let suit = String((g.hokmBidKey ?? "").dropFirst())
            if let n = SUIT_NAMES[suit] { out.append(TagNote(text: "حكم \(n)", suit: suit)) } else { out.append(TagNote(text: "حكم")) }
        }
    }
    if g.dealer == seat, g.phase == "bidding" || g.phase == "doubling" { out.append(TagNote(text: "الموزع", pill: false)) }
    return out
}

/// على الجنب: «حكم ثاني هاص» أعرض من خانته، فينقسم سطرين (حكم ثاني، وتحته هاص)
private func sideNotes(_ notes: [TagNote]) -> [TagNote] {
    notes.flatMap { n -> [TagNote] in
        let head = "حكم ثاني "
        guard n.suit != nil, n.text.hasPrefix(head) else { return [n] }
        return [TagNote(text: "حكم ثاني"), TagNote(text: String(n.text.dropFirst(head.count)), suit: n.suit)]
    }
}

/// ملاحظات اللاعب: سطر محجوز دائماً. اللاعب على الجنب خانته ضيقة: الثانية تنزل تحت الأولى بدون ما تحرك شي
private struct NotesLine: View {
    let notes: [TagNote]
    var stacked = false
    var body: some View {
        Group {
            if stacked {
                Color.clear.overlay(alignment: .top) {
                    VStack(spacing: 2) { ForEach(sideNotes(notes), id: \.text) { item($0) } }.fixedSize()
                }
            } else {
                HStack(spacing: 5) { ForEach(notes, id: \.text) { item($0) } }
            }
        }
        .frame(height: 18)
    }
    @ViewBuilder private func item(_ n: TagNote) -> some View {
        if n.pill {
            HStack(spacing: 3) {
                Text(trSpoken(n.text)).lineLimit(1)
                if let s = n.suit {
                    Text(SUIT_SYMBOLS[s] ?? "").foregroundColor(s == "H" || s == "D" ? Color(red: 0.72, green: 0.05, blue: 0.05) : Color(red: 0.1, green: 0.06, blue: 0)).accessibilityHidden(true)
                }
            }
            .font(.system(size: fsT(stacked ? 11 : 12), weight: .bold)).foregroundColor(Color(red: 0.165, green: 0.102, blue: 0))
            .padding(.horizontal, stacked ? 6 : 8).frame(height: 18)
            .background(LinearGradient(colors: [Color(red: 0.961, green: 0.843, blue: 0.478), Color(red: 0.788, green: 0.584, blue: 0.18)], startPoint: .top, endPoint: .bottom), in: Capsule())
            .fixedSize()
        } else {
            Text(trSpoken(n.text)).font(.system(size: fsT(12))).foregroundColor(Palette.goldSoft).lineLimit(1).fixedSize()
        }
    }
}

/// أسفل لوحة الأزرار (تكمل لآخر الشاشة بنفس اللون)
private var BAR_BOTTOM: Color { Palette.green900 }

/// خلفية لوحة الأزرار آخر الشاشة
private struct BarPanel: View {
    var body: some View {
        UnevenTop(radius: 22).fill(LinearGradient(colors: [Palette.green800, BAR_BOTTOM], startPoint: .top, endPoint: .bottom))
            .overlay(UnevenTop(radius: 22).stroke(Palette.gold.opacity(0.5), lineWidth: 1)).accessibilityHidden(true)
    }
}

/// لوحة الأزرار تحت الأوراق في كل الألعاب (مثل البلوت): مكانها وطولها محجوزين دايماً، من طرف الشاشة لطرفها
struct ButtonsBar<Content: View>: View {
    static var height: CGFloat { SHORT_SCREEN ? 56 : 66 }
    /// داخل هوامش الصفحة (١٦): تتمدد لطرف الشاشة
    var wide = true
    @ViewBuilder let content: () -> Content
    var body: some View {
        content().padding(.horizontal, 12).frame(maxWidth: 620).frame(maxWidth: .infinity)
            .frame(height: Self.height)
            .background(BarPanel())
            .padding(.horizontal, wide ? -16 : 0)
            // لا تجمعها بـ accessibilityElement(children: .contain): الأزرار تختفي عن اللمس بـVoiceOver (السحب يوصلها بس)
    }
}
/// اختيارات تطلع في لوحة الأزرار تحت (بدل نافذة، وبدون «رجوع»): كلها في صف واحد، وتتمرر جنب لو كثرت.
/// title لـVoiceOver، ومؤشره يروح لأول اختيار
struct BarChoices: View {
    struct Item: Identifiable { let id: Int; let text: String; let go: () -> Void }
    let title: String
    let items: [Item]
    @AccessibilityFocusState private var focus: Int?
    init(_ title: String, _ items: [(String, () -> Void)]) {
        self.title = title
        self.items = items.enumerated().map { Item(id: $0.offset, text: $0.element.0, go: $0.element.1) }
    }
    var body: some View {
        Group {
            if items.count <= 4 && items.reduce(0, { $0 + $1.text.count }) <= 44 { row }
            else { ScrollView(.horizontal, showsIndicators: false) { row.fixedSize(horizontal: true, vertical: false).padding(.horizontal, 2) } }
        }
        .background(Text(trSpoken(title)).font(.system(size: 1)).foregroundColor(.clear).accessibilityAddTraits(.isHeader))
        .task(id: title) {
            guard UIAccessibility.isVoiceOverRunning else { return }
            Announcer.announceNow(title)
            try? await Task.sleep(nanoseconds: 250_000_000); focus = 0
        }
    }
    private var row: some View {
        HStack(spacing: 8) { ForEach(items) { x in RowButton(x.text, primary: true, action: x.go).accessibilityFocused($focus, equals: x.id) } }
    }
}

/// مستطيل زواياه اللي فوق بس مستديرة
private struct UnevenTop: Shape {
    let radius: CGFloat
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: r.minX, y: r.maxY))
        p.addLine(to: CGPoint(x: r.minX, y: r.minY + radius))
        p.addArc(center: CGPoint(x: r.minX + radius, y: r.minY + radius), radius: radius, startAngle: .degrees(180), endAngle: .degrees(270), clockwise: false)
        p.addLine(to: CGPoint(x: r.maxX - radius, y: r.minY))
        p.addArc(center: CGPoint(x: r.maxX - radius, y: r.minY + radius), radius: radius, startAngle: .degrees(270), endAngle: .degrees(0), clockwise: false)
        p.addLine(to: CGPoint(x: r.maxX, y: r.maxY))
        return p
    }
}


private struct PlayerTag: View {
    let v: TableView
    let g: GameView
    let seat: Int
    var faces: [Card] = []
    /// اسم المشروع (سرا، خمسين…) في شريط ذهبي فوق صورته
    var kind: String? = nil
    var notes: [TagNote] = []
    var partner = false
    /// مكان عريض (فوق أو تحت): أوراق المشروع جنب بعض بدون ما تتراكب
    var wide = false
    var conn: TableConnection? = nil
    var me = ""
    /// اللاعب على الجنب: عرض عموده (مكان مشروعه تحت اسمه)
    var sideWidth: CGFloat = 60
    /// اللي تحت (عند المشاهد): مشروعه فوق صورته، بين الطاولة وصورته
    var projectAbove = false
    /// اللاعب على الجنب: ١ أول الصف (بداية السطر)، ٣ آخره
    var side = 1
    var avatar: CGFloat = 40
    /// حجم مروحة المشروع
    var fanK: CGFloat = 1
    var body: some View {
        let s = v.seat(seat)
        let turn = g.turn == seat && g.phase != "matchOver"
        let stickerNote: String = v.stickers[seat].map { "، عليه ملصق " + (Stickers.names[$0] ?? "") } ?? ""
        let levelText: String? = s?.isBot == true ? "روبوت" : v.levels[seat].map { LEVEL_NAMES[min(max($0, 0), LEVEL_NAMES.count - 1)] }
        let levelNote: String = s?.isBot == true ? "" : levelText.map { "، \($0)" } ?? ""
        let label = (s?.username ?? "مقعد \(seat + 1)") + (s?.isBot == true ? " (روبوت)" : "") + (s?.away == true ? " (انقطع الاتصال)" : "") + (partner ? " (شريكك)" : "") + stickerNote + levelNote
        // اللي عليه الدور: إطار على قد اللاعب نفسه (صورته واسمه) — مو على عرض المكان كله،
        // والمؤقت فوق صورته (بحجمها) ويروح للي بعده أول ما يلعب
        // اللي فوق: سطر واحد ثابت فوق صورته: اسمه في النص، وبعده نوع المشترى، وقبله اسم المشروع. كلها ما تحرك شي
        let top = side == 2
        let who = VStack(spacing: top ? 2 : 4) {
            // المشروع مروحة طالعة من صورته لجهة الطاولة (ما ياخذ مكان)، واسم المشروع شريط ذهبي (عند اللي فوق: جنب اسمه)
            let wideSpot = wide || partner
            let fan = !faces.isEmpty && (!wideSpot || g.sawaHands == nil)
            TurnAvatar(v: v, seat: seat, turn: turn, uid: v.seatUid(seat), name: s?.username ?? "", size: avatar)
                // ملصق هدية: داخل دائرة صورته طول الصكة
                .overlay { if let id = v.stickers[seat] { StickerCircle(id: id, size: avatar).allowsHitTesting(false) } }
                .background {
                    // أوراقه المقلوبة ورا صورته (ثابتة دايماً، إلا وقت ما يطلع مشروعه)
                    if !fan && seat != v.mySeat && (g.handCounts[safe: seat] ?? 0) > 0 { BackFan(avatar: avatar, top: top) }
                    if fan {
                        AvatarFan(sorted: faces, dir: wideSpot ? (projectAbove ? 270 : 90) : (side == 3 ? 180 : 0), radius: (top ? 40 : wideSpot ? 44 : 55) * (1 + fanK) / 2, k: fanK,
                                  onTap: { ProjectSpot.shared.spot = Spot(title: "أوراق \(s?.username ?? "اللاعب")", cards: faces) })
                    }
                }
                .overlay {
                    if fan, !top, let kind { kindTag(kind).offset(y: projectAbove ? 34 : -34) }
                }
            if top {
                plate(s?.username, label, levelText)
                    .overlay(alignment: .trailing) { NotesLine(notes: notes, stacked: false).fixedSize().alignmentGuide(.trailing) { $0[.leading] - 5 } }
                    .overlay(alignment: .leading) {
                        if let kind, !faces.isEmpty, g.sawaHands == nil { kindTag(kind).alignmentGuide(.leading) { $0[.trailing] + 5 } }
                    }
                    .frame(height: 40)
            }
            if !top {
                plate(s?.username, label, levelText)
                // ملاحظة اللاعب (الموزع، اشترى، دبل…): سطرها محجوز دائماً تحت اسم كل لاعب، فما يتحرك شي لما تطلع
                NotesLine(notes: notes, stacked: !(wide || partner))
            }
        }
        .padding(.horizontal, 8).padding(.vertical, top ? 2 : 6)
        // إجراءات VoiceOver على اللاعب (سحب لفوق أو لتحت): أوراقه المكشوفة، صداقة، وللمالك كتم الصوت والطرد
        .accessibilityElement(children: .combine)
        .accessibilityAction(named: Text(trSpoken("أوراقه المكشوفة"))) {
            if !faces.isEmpty { Announcer.announceNow("أوراق \(s?.username ?? "اللاعب"): \(faces.map { $0.label }.joined(separator: "، "))") }
            else { Announcer.announceNow("ما عنده أوراق مكشوفة") }
        }
        .modifier(PlayerPeopleActions(v: v, seat: seat, conn: conn, me: me))
        // ميدالية الشهر في هاللعبة: VoiceOver يقرأها بعد الاسم
        .accessibilityValue(Players.shared.medalLabel(v.seatUid(seat)).map { tr($0) } ?? "")
        who
            .padding(.horizontal, 4).padding(.vertical, top ? 0 : 4)
            .frame(maxWidth: .infinity)
    }

    /// بطاقة اللاعب: المستوى فوق، والاسم على شريط أبيض تحته (قارئ الشاشة يقرأ الاسم والباقي)
    private func plate(_ name: String?, _ label: String, _ level: String?) -> some View {
        VStack(spacing: 1) {
            Text(trSpoken(level ?? " ")).font(.system(size: fsT(10))).foregroundColor(Palette.textDim).lineLimit(1).accessibilityHidden(true)
            Text(trSpoken(name ?? "مقعد \(seat + 1)"))
                .font(.system(size: fsT(13), weight: .bold)).foregroundColor(ProLooks.shared.nameColor(v.seatUid(seat), onLight: true) ?? Color(red: 0.1, green: 0.07, blue: 0.03))
                .lineLimit(1).minimumScaleFactor(0.7)
                .padding(.horizontal, 8).padding(.vertical, 1)
                .background(RoundedRectangle(cornerRadius: 6).fill(Color.white.opacity(0.95)))
                .accessibilityLabel(Text(trSpoken(label)))
        }
        .padding(.horizontal, 4).padding(.vertical, 2)
        .background(RoundedRectangle(cornerRadius: 9).fill(Color(red: 0.08, green: 0.04, blue: 0.04).opacity(0.85)))
        .overlay(RoundedRectangle(cornerRadius: 9).stroke(Palette.gold.opacity(0.55), lineWidth: 1))
    }

    private func kindTag(_ kind: String) -> some View {
        Text(trSpoken(kind)).font(.system(size: fsT(12), weight: .bold)).foregroundColor(Color(red: 0.165, green: 0.102, blue: 0)).lineLimit(1)
            .padding(.horizontal, 8).padding(.vertical, 2)
            .background(LinearGradient(colors: [Color(red: 0.961, green: 0.843, blue: 0.478), Color(red: 0.788, green: 0.584, blue: 0.18)], startPoint: .top, endPoint: .bottom), in: Capsule())
            .fixedSize().accessibilityHidden(true)
    }
}

/// ظهر ورقة البلوت: شعار مجلسك في النص، وتحته «مجلسك» بخط صغير
private struct MajliskBack: View {
    let w: CGFloat
    static let logo = UIImage(contentsOfFile: Bundle.main.path(forResource: "logo", ofType: "png", inDirectory: "Media") ?? "")
    var body: some View {
        let cream = Color(red: 0.91, green: 0.85, blue: 0.65)
        // الكتابة والشعار فوق (نص الورقة السفلي وراء صورة اللاعب)
        VStack(spacing: 0) {
            Text(verbatim: "مجلسك").font(.system(size: w * 0.15, weight: .bold)).foregroundColor(cream).lineLimit(1)
            if let img = Self.logo {
                Image(uiImage: img).resizable().scaledToFit().frame(width: w * 0.5, height: w * 0.5)
                    .clipShape(RoundedRectangle(cornerRadius: w * 0.1))
            }
            Spacer(minLength: 0)
        }
        .padding(.top, w * 0.1)
        // أطول من الورقة العادية عشان الشعار يطلع فوق صورة اللاعب
        .frame(width: w, height: w * 1.85)
        .background(RoundedRectangle(cornerRadius: w * 0.1).fill(LinearGradient(colors: [Color(red: 0.48, green: 0.12, blue: 0.17), Color(red: 0.29, green: 0.06, blue: 0.09)], startPoint: .topLeading, endPoint: .bottomTrailing)))
        .overlay(RoundedRectangle(cornerRadius: w * 0.06).stroke(cream.opacity(0.5), lineWidth: 0.5).padding(w * 0.08))
        .overlay(RoundedRectangle(cornerRadius: w * 0.1).stroke(cream, lineWidth: 1.5))
    }
}

/// أسماء المستويات (من نقاط البلوت)
let LEVEL_NAMES = ["مبتدئ", "متوسط", "متقدم", "محترف", "خبير", "نابغة"]

/// ثلاث أوراق مقلوبة ورا صورة اللاعب، طالعة لفوق مثل المروحة (ما تاخذ مكان)
private struct BackFan: View {
    let avatar: CGFloat
    /// اللي فوق: أوراقه أنزل شوي عشان ما تلمس النتيجة
    var top = false
    var body: some View {
        let w = avatar * 0.82
        ZStack {
            ForEach([-24.0, 0.0, 24.0], id: \.self) { r in
                MajliskBack(w: w).rotationEffect(.degrees(r), anchor: .bottom).offset(y: -avatar * (top ? 0.5 : 0.72))
            }
        }
        .frame(width: avatar, height: avatar)
        .accessibilityHidden(true)
    }
}

/// مروحة أوراق المشروع طالعة من صورة اللاعب باتجاه dir (٠ لجهة نهاية السطر، ٩٠ تحت، ١٨٠ لجهة البداية، ٢٧٠ فوق). ما تاخذ مكان
private struct AvatarFan: View {
    let sorted: [Card]
    let dir: Double
    let radius: CGFloat
    var k: CGFloat = 1
    var onTap: (() -> Void)? = nil
    @Environment(\.layoutDirection) private var ld
    var body: some View {
        let faces = I18n.shared.rtl ? sorted : sorted.reversed()
        let n = faces.count
        let spread = min(130, 21 * Double(n))
        // بالعربي (من اليمين) ينعكس الاتجاه، فتطلع المروحة دايماً لجهة الطاولة
        let d0 = ld == .rightToLeft ? 180 - dir : dir
        let w: CGFloat = 36 * k, h: CGFloat = w * 1.45
        ZStack {
            ForEach(0..<n, id: \.self) { i in
                let a = d0 - spread / 2 + spread * (n == 1 ? 0.5 : Double(i) / Double(n - 1))
                let rad = a * .pi / 180
                TableCard(card: faces[i], width: w, height: h)
                    .rotationEffect(.degrees(a + 90))
                    .offset(x: CGFloat(cos(rad)) * radius, y: CGFloat(sin(rad)) * radius)
            }
        }
        .frame(width: 0, height: 0)
        .environment(\.layoutDirection, .leftToRight)
        .onTapGesture { if Look.pro { onTap?() } }
        .accessibilityHidden(true)
    }
}

/// إجراءات VoiceOver على لاعب حقيقي غيرك: صداقة، وللمالك كتم صوته وطرده
private struct PlayerPeopleActions: ViewModifier {
    let v: TableView
    let seat: Int
    let conn: TableConnection?
    let me: String
    func body(content: Content) -> some View {
        let s = v.seat(seat)
        let target = v.seatUid(seat)
        let human = s != nil && s?.isBot != true && !target.isEmpty && target != me
        let owner = conn != nil && v.ownerUid == me
        let blocked = v.voiceBlocked.contains(target)
        if human && owner {
            friend(options(content, target), s?.username ?? "")
                .accessibilityAction(named: Text(trSpoken(blocked ? "إلغاء كتم صوته" : "كتم صوته"))) { conn?.send("voiceBlock", ["uid": target, "blocked": !blocked]) }
                .accessibilityAction(named: Text(trSpoken("طرد"))) { conn?.send("kick", ["uid": target]) }
        } else if human {
            friend(options(content, target), s?.username ?? "")
        } else {
            content
        }
    }

    /// الضغط على اسمه: خياراته (صداقة، إبلاغ…)، ونفسها كإجراء لقارئ الشاشة
    private func options(_ content: Content, _ target: String) -> some View {
        content.contentShape(Rectangle())
            .onTapGesture { PlayerMenu.shared.open = target }
            .accessibilityAction(named: Text(trSpoken("الملف الشخصي"))) { Players.shared.show(target, v.seat(seat)?.username) }
            .accessibilityAction(named: Text(trSpoken("إبلاغ عن اللاعب"))) { PlayerMenu.shared.open = target }
    }

    private func friend(_ content: some View, _ name: String) -> some View {
        content.accessibilityAction(named: Text(trSpoken("إضافة صديق"))) {
            Task {
                do { let f = try await Social.requestFriend(name); Announcer.announceNow(f ? "صرتوا أصدقاء" : "انرسل طلب الصداقة") }
                catch { Announcer.announceNow(Social.error(error)) }
            }
        }
    }
}

/// مشروع اللاعب اللي على الجنب: داخل عموده بالضبط. لين ٣ أوراق سطر واحد، وأكثر سطرين.
/// الأوراق متراكبة بالعرض على قد العمود، وزاوية الرقم والنوع تبقى ظاهرة في كل ورقة
private struct SideProject: View {
    let sorted: [Card]
    let width: CGFloat
    var onTap: (() -> Void)? = nil
    var body: some View {
        let faces = I18n.shared.rtl ? sorted : sorted.reversed()
        let w: CGFloat = 30, h: CGFloat = w * 1.45, rowGap: CGFloat = 22
        let perRow = faces.count <= 3 ? faces.count : (faces.count + 1) / 2
        let step: CGFloat = perRow > 1 ? min(16, max(0, width - w) / CGFloat(perRow - 1)) : 0
        let rows = stride(from: 0, to: faces.count, by: max(1, perRow)).map { Array(faces[$0..<min($0 + perRow, faces.count)]) }
        ZStack(alignment: .top) {
            ForEach(0..<rows.count, id: \.self) { r in
                let row = rows[r]
                ZStack(alignment: .topLeading) {
                    ForEach(0..<row.count, id: \.self) { i in
                        TableCard(card: row[i], width: w, height: h).offset(x: CGFloat(i) * step)
                    }
                }
                .frame(width: w + step * CGFloat(row.count - 1), height: h, alignment: .topLeading)
                .offset(y: CGFloat(r) * rowGap)
            }
        }
        .frame(width: width, height: h + rowGap * CGFloat(max(0, rows.count - 1)), alignment: .top)
        .environment(\.layoutDirection, .leftToRight)
        .contentShape(Rectangle())
        .onTapGesture { if Look.pro { onTap?() } }
        .accessibilityHidden(true)
    }
}

/// أوراق المشروع مكشوفة قدام صاحبه طوال اللفة الثانية (للعرض فقط — قارئ الشاشة يسمعها من الإعلان)
private struct ProjectFaces: View {
    let sorted: [Card]
    /// الإنجليزي والفرنسي: نفس اتجاه اليد (هاص يسار)
    var faces: [Card] { I18n.shared.rtl ? sorted : sorted.reversed() }
    /// أقصى عرض متاح (أسماء اللاعبين على الجنب ضيقة)
    var maxWidth: CGFloat = 200
    /// لمسة على الأوراق الصغيرة تكبّرها وسط الطاولة
    var onTap: (() -> Void)? = nil
    var body: some View {
        // تحت اسم صاحبه: أوراق واضحة جنب بعض بدون تراكب، وتنزل لسطر ثاني لو ما كفّاها المكان
        let w: CGFloat = maxWidth < 100 ? 34 : 38, h: CGFloat = w * 1.45
        let n = faces.count
        let step: CGFloat = n > 1 ? min(maxWidth < 100 ? 14 : 22, (maxWidth - w) / CGFloat(n - 1)) : 0
        let angle = min(12, 40 / Double(max(1, n - 1)))
        Group {
            if true {
                // مروحة لكل اللاعبين (فوق وتحت والجنب) — كل ورقة فوق اللي قبلها ومايلة، ورمزها في الزاوية يبقى ظاهر
                ZStack(alignment: .topLeading) {
                    ForEach(0..<n, id: \.self) { i in
                        TableCard(card: faces[i], width: w, height: h)
                            .rotationEffect(.degrees((Double(i) - Double(n - 1) / 2) * angle), anchor: UnitPoint(x: 0.5, y: 1.3))
                            .offset(x: CGFloat(i) * step, y: 6)
                    }
                }
                .frame(width: w + step * CGFloat(n - 1), height: h + 8, alignment: .topLeading)
            } else {
                FlowLayout(spacing: 4) {
                    ForEach(0..<n, id: \.self) { i in TableCard(card: faces[i], width: w, height: h) }
                }
                .frame(maxWidth: maxWidth)
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .contentShape(Rectangle())
        .onTapGesture { if Look.pro { onTap?() } }
        .accessibilityHidden(true)
    }
}

/// لوحة كشف المشروع: عنوانها وأوراقها
struct Spot: Identifiable {
    let id = UUID()
    let title: String
    let cards: [Card]
}
final class ProjectSpot: ObservableObject {
    static let shared = ProjectSpot()
    @Published var spot: Spot?
    /// مشاريع انكشفت لوحتها (لكل صكة ولاعب): هنا مو داخل الشاشة، فما تنعاد لو انبنت الشاشة من جديد
    private var shown: [String] = []
    func markShown(_ k: String) -> Bool {
        if shown.contains(k) { return false }
        shown.append(k)
        if shown.count > 200 { shown.removeFirst(shown.count - 200) }
        return true
    }
}

/// كشف المشروع: أول ما ينفرش مشروع تطلع أوراقه كبيرة وسط الطاولة في لوحة ذهبية (تنقلب ورقة ورقة)،
/// وبعد ثواني تختفي وتبقى الأوراق الصغيرة تحت اسم صاحبها. للعرض فقط — قارئ الشاشة يسمعها من الإعلان.
private struct ProjectSpotlight: View {
    let g: GameView
    let text: BalootText
    let faces: [[Card]]
    /// للتصوير بس: بدون اللوحة الكبيرة
    var flat = false
    @ObservedObject private var hub = ProjectSpot.shared
    @State private var queue: [Spot] = []
    var body: some View {
        ZStack {
            // ميزة للمشتركين في الباقة الاحترافية بس (غيرهم يشوفون الأوراق الصغيرة تحت الاسم)
            if Look.pro, let spot = hub.spot { SpotPanel(spot: spot).id(spot.id) }
        }
        // task(id:) تاخذ الحالة الجديدة نفسها (onChange تقرأ اللي قبلها، فكانت اللوحة تتأخر)
        .task(id: faces.map(\.count)) {
            #if DEBUG
            if flat { return }
            #endif
            scan()
        }
        .onChange(of: hub.spot?.id) { _ in next() }
    }
    private func scan() {
        // مرة وحدة بس لكل لاعب في الصكة، ووقت اللفة الثانية نفسها بس (ما تنعاد لو انبنت الشاشة أو رجع الاتصال، وما تطلع في الثالثة)
        guard g.phase == "playing", g.trickNo == 1 else { return }
        let hand = "\(text.view.id)|\(g.dealer)|\(g.scores.map(String.init).joined(separator: ","))"
        for (seat, cards) in faces.enumerated() where !cards.isEmpty && hub.markShown("\(hand)|\(seat)") {
            let kinds = g.declared.filter { $0.seat == seat && !$0.faces.isEmpty }.flatMap(\.kinds).map { PROJECT_KIND_NAMES[$0] ?? $0 }
            queue.append(Spot(title: "مشروع \(text.name(seat))" + (kinds.isEmpty ? "" : ": " + kinds.joined(separator: " و")), cards: cards))
        }
        next()
    }
    private func next() {
        if hub.spot == nil, !queue.isEmpty { hub.spot = queue.removeFirst() }
    }
}

private struct SpotPanel: View {
    let spot: Spot
    // تطلع بشكلها الكامل (ثلاثي الأبعاد) على طول: حركة الظهور كانت تعلّقها صغيرة لين آخر اللفة
    var body: some View {
        let w: CGFloat = spot.cards.count >= 5 ? 54 : 62
        // جنب بعض بدون تراكب، خمس في السطر
        let rows = stride(from: 0, to: spot.cards.count, by: 5).map { Array(spot.cards[$0..<min($0 + 5, spot.cards.count)]) }
        let shape = RoundedRectangle(cornerRadius: 20)
        VStack(spacing: 10) {
            Text(trSpoken(spot.title)).font(.system(size: fsT(16), weight: .bold)).foregroundColor(Palette.goldSoft).multilineTextAlignment(.center)
            ForEach(0..<rows.count, id: \.self) { r in
                HStack(spacing: 6) {
                    ForEach(0..<rows[r].count, id: \.self) { i in
                        let mid = CGFloat(rows[r].count - 1) / 2, d = CGFloat(i) - mid
                        TableCard(card: rows[r][i], width: w, height: w * 1.45)
                            // كل ورقة تنقلب على وجهها، وترتاح مايلة شوي كأنها مفروشة باليد
                            .rotationEffect(.degrees(Double(d) * 3))
                            .offset(y: d * d * 2)
                    }
                }
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .padding(.horizontal, 14).padding(.vertical, 12)
        .background(shape.fill(LinearGradient(colors: [Color(red: 0.11, green: 0.17, blue: 0.24), Color(red: 0.04, green: 0.07, blue: 0.11)], startPoint: .top, endPoint: .bottom)).opacity(0.96))
        .overlay(shape.stroke(LinearGradient(colors: [Palette.goldSoft, Palette.gold, Color(red: 0.54, green: 0.42, blue: 0.12)], startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1.5))
        .shadow(color: .black.opacity(0.7), radius: 18, y: 10)
        .fixedSize()
        .onTapGesture { ProjectSpot.shared.spot = nil }
        .accessibilityHidden(true)
        .onAppear {
            let id = spot.id
            DispatchQueue.main.asyncAfter(deadline: .now() + 4.5) { if ProjectSpot.shared.spot?.id == id { ProjectSpot.shared.spot = nil } }
        }
    }
}

/// ورقة بحجم أوراق الطاولة: خلفية بيضاء وزوايا وظل
struct TableCard: View {
    let card: Card
    var width: CGFloat = 58
    var height: CGFloat = 84
    var corner: CGFloat = 6
    var body: some View {
        // سُمك الورقة: حافة رمادية تحتها، وظل أعمق
        CardFace(card: card)
            .frame(width: width, height: height)
            .background(Color.white, ignoresSafeAreaEdges: [])
            .clipShape(RoundedRectangle(cornerRadius: corner))
            .overlay(RoundedRectangle(cornerRadius: corner).stroke(Look.edge, lineWidth: Look.edgeOn ? 2 : 0.5))
            .background(RoundedRectangle(cornerRadius: corner).fill(Color(red: 0.73, green: 0.71, blue: 0.65)).offset(y: 1.5))
            .shadow(color: .black.opacity(0.7), radius: 6, y: 4)
    }
}

/// ورقة في اليد: تبقى قابلة للتركيز حتى وهي غير مسموحة، فلا يقفز مؤشر VoiceOver حين ينتهي دورك
/// ورقة في اليد. لا نعلن "غير متاحة" كحالة (تغيّرها لحظة انتهاء دورك قد يعيد قراءة الورقة المحددة).
/// الاسم والنوع (زر) ثابتين دائماً: تغييرهما وهي محددة كان يخلي VoiceOver يقول «زر» فجأة،
/// وتفريغ الاسم كان يشيلها من قائمة العناصر فيقفز المؤشر لوسط الشاشة.
/// عنصر قارئ الشاشة لورقة متراكبة: مستطيل على الجزء الظاهر منها بس (اللي بعدها ما تغطيه)،
/// فمربع المؤشر والسحب واللمس كلها على الورقة نفسها بدون لخبطة. الرسم تحته مخفي عن القارئ
struct HandStrip: ViewModifier {
    let label: String
    let width: CGFloat, height: CGFloat
    let priority: Double
    var actions: [(String, () -> Void)] = []
    /// فوقها قائمة مفتوحة: ما لها مستطيل قراءة أبداً
    var covered = false
    let focus: AccessibilityFocusState<Int?>.Binding
    let id: Int
    let tap: () -> Void
    func body(content: Content) -> some View {
        content.accessibilityHidden(true).overlay(alignment: .topLeading) {
            if !covered { Color.clear.frame(width: width, height: height)
                .contentShape(Rectangle())
                .onTapGesture(perform: tap)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(spokenText(label))
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { tap() }
                .accessibilityActions { ForEach(Array(actions.map { $0.0 }.enumerated()), id: \.element) { i, name in Button(name) { actions[i].1() } } }
                .accessibilityFocused(focus, equals: id)
                .accessibilitySortPriority(priority) }
        }
    }
}

private struct HandCard: View {
    let card: Card
    let legal: Bool
    /// عرض الورقة على قد الشاشة
    let width: CGFloat
    let tap: () -> Void
    var body: some View {
        let corner: CGFloat = 9
        TableCard(card: card, width: width, height: width * 1.45, corner: corner)
            // المسموح لعبها بإطار ذهبي فقط، فيبقى شكل المروحة واحداً
            .overlay(RoundedRectangle(cornerRadius: corner).stroke(legal ? Palette.goldSoft : .clear, lineWidth: 3))
            .contentShape(Rectangle())
            .onTapGesture { tap() }
    }
}

/// صفوف تلتف للسطر التالي وتتوسط (للأوراق وأزرار المزايدة)
struct FlowLayout: Layout {
    var spacing: CGFloat = 8
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var rows: [CGFloat] = [0], heights: [CGFloat] = [0]
        for v in subviews {
            let sz = v.sizeThatFits(.unspecified)
            if rows[rows.count - 1] > 0 && rows[rows.count - 1] + spacing + sz.width > width { rows.append(0); heights.append(0) }
            rows[rows.count - 1] += (rows[rows.count - 1] > 0 ? spacing : 0) + sz.width
            heights[heights.count - 1] = max(heights[heights.count - 1], sz.height)
        }
        return CGSize(width: proposal.width ?? (rows.max() ?? 0), height: heights.reduce(0, +) + spacing * CGFloat(max(0, heights.count - 1)))
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var lines: [[LayoutSubviews.Element]] = [[]]
        var lineWidth: CGFloat = 0
        for v in subviews {
            let w = v.sizeThatFits(.unspecified).width
            if !lines[lines.count - 1].isEmpty && lineWidth + spacing + w > bounds.width { lines.append([]); lineWidth = 0 }
            lineWidth += (lines[lines.count - 1].isEmpty ? 0 : spacing) + w
            lines[lines.count - 1].append(v)
        }
        var y = bounds.minY
        for line in lines {
            let sizes = line.map { $0.sizeThatFits(.unspecified) }
            let total = sizes.map(\.width).reduce(0, +) + spacing * CGFloat(max(0, line.count - 1))
            let h = sizes.map(\.height).max() ?? 0
            // من اليمين لليسار (الاتجاه العربي)، والسطر في المنتصف
            var x = bounds.midX + total / 2
            for (v, sz) in zip(line, sizes) {
                x -= sz.width
                v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(sz))
                x -= spacing
            }
            y += h + spacing
        }
    }
}

private let PROJECT_KIND_NAMES = ["sira": "سرا", "fifty": "خمسين", "hundred": "مية", "fourHundred": "أربعمية"]
let QAID_OPTIONS: [(String, String)] = [
    ("noRaise", "ما طلع بالحكم"), ("noTrump", "ما دق بالحكم"), ("revoke", "قاطع"),
    ("lockedLead", "تربيع بحكم مقفل"), ("badSawa", "سوا غلط"),
]

/// القيد والقطع: أزرار تسجيلة، وإعلان مشروع، وسوا
private struct QaidButtons: View {
    let v: TableView
    let g: GameView
    let act: (JSON) -> Void
    /// ضغطت «سوا»: الزر بيختفي، فننقل مؤشر VoiceOver لعنوان «أوراقك» قبل ما توصل قراءة الأوراق
    var onSawa: () -> Void = {}
    @State private var qaidOpen = false
    @State private var projectOpen = false
    @ObservedObject private var hub = ProjectSpot.shared
    @ObservedObject private var spread = ProjectPick.shared
    @Environment(\.barButton) private var bar
    /// اسم اللاعب يوقف اللعب عند الكل ويبدأ المؤقت على طول (FreeQaidLayer)، وما فيه تراجع بعده: «تربيع بحكم مقفل» و«سوا غلط» داخل نفس الشاشة
    private func openFree(_ s: Int) { qaidOpen = false; act(["type": "qaidOpen", "target": s]) }
    @ViewBuilder private var empty: some View {
        // الزر اللي مو متاح مكانه يبقى فاضي
        Color.clear.frame(maxWidth: .infinity, maxHeight: 48).accessibilityHidden(true)
    }
    var body: some View {
        // أزرار صغيرة (عشان الطاولة ما تطول وتتحرك فوق وتحت)
        HStack(spacing: 8) {
            // الترتيب ثابت: المشروع يمين (إعلانه، وبعده فرشه في نفس المكان)، وتسجيلة في النص، وسوا يسار
            if !g.actions.declareKinds.isEmpty { SmallButton("إعلان مشروع", primary: true) { projectOpen = true } }
            // فرش المشروع (اللفة الثانية): ضغطة وحدة وينفرش لحاله (أو يحدد أوراقه بنفسه لو الخيار شغال). ما تضغطه = تلعب عادي ويروح المشروع
            else if g.actions.canShowProject { SmallButton("فرش المشروع", primary: true) { if v.pickProject { spread.open = true } else { act(["type": "showProject"]) } } }
            else if g.actions.canProject && v.manualProjects { SmallButton("إعلان مشروع", primary: true) { act(["type": "declareProject"]) } }
            else { empty }
            if !g.actions.qaidTargets.isEmpty { SmallButton("تسجيلة", primary: true) { qaidOpen = true } } else { empty }
            if g.actions.canSawa { SmallButton("سوا", primary: true) { onSawa(); act(["type": "sawa"]) } } else { empty }
        }
        .environment(\.barButton, bar)
        .frame(maxWidth: .infinity)
        .sheet(isPresented: $qaidOpen) {
            Sheet(title: "تسجيلة على مين؟", onBack: { qaidOpen = false }) {
                FlowLayout(spacing: 8) {
                    ForEach(g.actions.qaidTargets, id: \.self) { s in
                        SmallButton(v.seat(s)?.username ?? "لاعب", primary: true) { openFree(s) }
                    }
                }
            }
        }
        .sheet(isPresented: $projectOpen) {
            Sheet(title: "نوع مشروعك", onBack: { projectOpen = false }) {
                FlowLayout(spacing: 8) {
                    ForEach(g.actions.declareKinds, id: \.self) { k in
                        SmallButton(PROJECT_KIND_NAMES[k] ?? k, primary: true) { projectOpen = false; act(["type": "declareKind", "kind": k]) }
                    }
                }
                Note(v.pickProject ? "في اللفة اللي بعدها اضغط «فرش المشروع» وحدد أوراقه بنفسك." : "في اللفة اللي بعدها اضغط «فرش المشروع» وينفرش لحاله.")
            }
        }
        .sheet(isPresented: $spread.open) { ProjectPickSheet(v: v, g: g, act: act) { spread.open = false } }
        // راح وقته: النافذة تقفل
        .onChange(of: g.actions.canShowProject) { can in if !can { spread.open = false } }
        // نوافذها أزرارها عادية (مو عريضة)
        .environment(\.barButton, false)
    }
}

/// رسالة خفيفة أسفل الشاشة: ثانية ونص وتختفي، طافية فوق الطاولة فما تحرك شي ولا تمنع اللمس
struct TipBanner: View {
    @ObservedObject var tip = TableTip.shared
    var body: some View {
        ZStack { if let t = tip.text {
            Text(tr(t)).font(.system(size: fsT(15))).foregroundColor(.white).multilineTextAlignment(.center)
                .padding(.horizontal, 18).padding(.vertical, 11)
                .background(Capsule().fill(Color(red: 0.125, green: 0.14, blue: 0.157).opacity(0.92)))
                .overlay(Capsule().stroke(Palette.gold, lineWidth: 1))
                .padding(.horizontal, 24)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
                .transition(.opacity)
        } }
        .animation(.easeOut(duration: 0.15), value: tip.text)
    }
}

/// تنبيه لحظة فوق الطاولة (٤ ثواني)، وقارئ الشاشة يقرأه من نفسه
struct NoticeBanner: View {
    @ObservedObject var notice = TableNotice.shared
    var body: some View {
        if let t = notice.text {
            Text(trSpoken(t)).font(.system(size: fsT(15), weight: .bold)).foregroundColor(Palette.text).multilineTextAlignment(.center)
                .padding(.horizontal, 14).padding(.vertical, 10)
                .background(RoundedRectangle(cornerRadius: 12).fill(Palette.danger.opacity(0.95)))
                .padding(.horizontal, 24)
                .accessibilityHidden(true)
        }
    }
}


/// قارئ الشاشة: «، متوسط» بعد اسم اللاعب في باقي الألعاب (البلوت يقولها في بطاقته)
func lvlSay(_ v: TableView, _ seat: Int) -> String {
    guard v.kind != "baloot", v.seat(seat)?.isBot != true, let lv = v.levels[seat] else { return "" }
    return "، \(LEVEL_NAMES[safe: lv] ?? "")"
}
func lvlSay(uid: String?) -> String {
    guard let uid, let lv = Players.shared.tableLevels[uid] else { return "" }
    return "، \(LEVEL_NAMES[safe: lv] ?? "")"
}

/// مستوى اللاعبين للشارة تحت صورهم (باقي الألعاب)
func tableLevelsMap(_ v: TableView) -> [String: Int] {
    guard v.kind != "baloot" else { return [:] }
    var m: [String: Int] = [:]
    for (seat, lv) in v.levels { let u = v.seatUid(seat); if !u.isEmpty && !u.hasPrefix("bot-") { m[u] = lv } }
    return m
}
