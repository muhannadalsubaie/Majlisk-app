import SwiftUI
import Combine
import UIKit

private let bGold = Color(red: 1.0, green: 0.78, blue: 0.40)
private let bGoldDeep = Color(red: 0.79, green: 0.64, blue: 0.15)
private let bInk = Color(red: 0.055, green: 0.043, blue: 0.035)
private let bCard = Color(red: 0.082, green: 0.067, blue: 0.063).opacity(0.9)
private let bCream = Color(red: 0.957, green: 0.937, blue: 0.886)
private let bDim = Color(red: 0.725, green: 0.682, blue: 0.596)

/// إعدادات المباراة اللي يختارها اللاعب قبل البدء
struct BowlingSetup: Equatable {
    var names: [String]
    var bots: [Int]
    var passAndPlay: Bool
    var theme: String
    /// كورة كل مقعد (معرّفات كريم)
    var balls: [String] = []
    /// مقعد هذا الجوال (في الأونلاين)
    var local: Int = 0
    /// غرفة الأونلاين (nil = على نفس الجوال)
    var online: BowlingOnline? = nil

    static func == (a: BowlingSetup, b: BowlingSetup) -> Bool {
        a.names == b.names && a.bots == b.bots && a.passAndPlay == b.passAndPlay && a.theme == b.theme
            && a.balls == b.balls && a.local == b.local && a.online === b.online
    }
}

/// يفتح مباراة البولينج (ثلاثية الأبعاد) فوق الطاولة: الطاولة تبقى متصلة تحتها (الصوت والمقاعد).
/// room = nil: تدريب لوحدك (لفحص الرسم بس)
func presentBowling(table: String, room: String?, uid: String) {
    guard let top = topViewController() else { return }
    if room != nil { bowlingOpened.insert(room!) }
    weak var host: UIViewController?
    let online = room.map { r -> BowlingOnline in
        let o = BowlingOnline(tableId: table, room: r)
        o.connect()
        return o
    }
    let root = BowlingRoot(close: { host?.dismiss(animated: true) }, room: online, table: table, uid: uid)
        .environment(\.layoutDirection, .rightToLeft)
    let vc = UIHostingController(rootView: root)
    // فوق الطاولة بدون ما تختفي: fullScreen يشيل شاشة الطاولة فينقطع اتصالها والصوت (يطلع اللاعب من الطاولة)
    vc.modalPresentationStyle = .overFullScreen
    vc.modalPresentationCapturesStatusBarAppearance = true
    vc.view.backgroundColor = UIColor(red: 0.055, green: 0.043, blue: 0.035, alpha: 1)
    host = vc
    top.present(vc, animated: true)
}

/// المباراة الشغالة داخل شاشة الطاولة نفسها (مدمجة، مو شاشة فوقها): الطاولة تبقى متصلة والصوت شغال
final class BowlingMatchNav: ObservableObject {
    static let shared = BowlingMatchNav()
    @Published private(set) var online: BowlingOnline?
    func open(table: String, room: String) {
        bowlingOpened.insert(room)
        // نفس المباراة ولسا شغالة: ما نسوي شي. انقطعت أو انقفلت: نفتحها من جديد (كان يرجع بدون شي فيعلق الزر)
        if let o = online, o.room == room, !o.finished { return }
        online?.close()
        let o = BowlingOnline(tableId: table, room: room)
        o.connect()
        online = o
    }
    func close() { online?.close(); online = nil }
    /// الخروج من المباراة الشغالة = مغادرة الطاولة (نفس باقي الألعاب، ما فيه «ارجع للمباراة»)
    var leaving = false
    func leave() { leaving = true }
    /// الرجوع داخل المباراة: تنفتح قائمة الطاولة نفسها (نفس باقي الألعاب)، والطاولة تحتها هي اللي تعرضها
    @Published var menuRequest = 0
    func openMenu() { menuRequest += 1 }
}

/// غرف المباريات اللي انفتحت من هالجهاز (ما تنفتح مرة ثانية لحالها لو رجعت منها للطاولة)
var bowlingOpened = Set<String>()

struct BowlingRoot: View {
    let close: () -> Void
    @StateObject private var room: BowlingOnlineBox
    let table: String
    let uid: String
    @State private var practice: BowlingSetup?

    init(close: @escaping () -> Void, room: BowlingOnline?, table: String, uid: String) {
        self.close = close
        _room = StateObject(wrappedValue: BowlingOnlineBox(room))
        self.table = table
        self.uid = uid
        _practice = State(initialValue: room == nil
            ? BowlingSetup(names: ["أنت"], bots: [-1], passAndPlay: false, theme: BowlingLooks.hall, balls: BowlingLooks.ballsFor(1)) : nil)
    }

    private var setup: BowlingSetup? {
        if let p = practice { return p }
        guard let r = room.online, let st = r.start else { return nil }
        // you = -1: تتفرج. الروبوت: جوال واحد يرمي عنه (يختاره السيرفر)
        return BowlingSetup(names: st.names, bots: st.bots.map { $0 ? 1 : -1 }, passAndPlay: false,
                            // الثيم: اللي أنت مختاره من الإعدادات (كل لاعب ومتفرج يشوف المباراة بصالته)
                            theme: BowlingLooks.hall, balls: st.balls, local: st.you, online: r)
    }

    var body: some View {
        ZStack {
            bInk.ignoresSafeArea()
            if let r = room.online, r.aborted {
                // إيقاف المباراة (من المالك): نفس الطاولات العادية، الكل يرجع لصفحة المقاعد على طول
                Color.clear.onAppear { close() }
            } else if let s = setup {
                BowlingGameScreen(setup: s, onExit: { room.online?.close(); close() })
            } else if let err = room.online?.error {
                message(err)
            } else {
                // ينتظر بداية المباراة من السيرفر: زر رجوع دايم (كان ما فيه أي زر فيبين إنها معلقة)
                VStack(spacing: 16) {
                    ProgressView().tint(bGold).scaleEffect(1.3)
                    Text("جاري الاتصال بالمباراة…").font(.system(size: 17)).foregroundColor(bCream)
                        .accessibilityAddTraits(.updatesFrequently)
                    BPill("القائمة") { BowlingMatchNav.shared.openMenu() }
                }.padding(32)
                .accessibilityAction(.escape) { BowlingMatchNav.shared.openMenu() }
            }
            // المحادثة الصوتية للطاولة: علامة ميكروفون صغيرة في الزاوية تحت يسار (بدون كتابة)
            if room.online != nil {
                VStack { Spacer(); HStack { VoiceButton(tableId: table, uid: uid, iconOnly: true); Spacer() } }
                    .environment(\.layoutDirection, .leftToRight)
                    .padding(12)
            }
        }
        .statusBarHidden(true)
        .persistentSystemOverlays(.hidden)
    }

    private func message(_ t: String) -> some View {
        VStack(spacing: 16) {
            Text(t).font(.system(size: 18)).foregroundColor(bCream).multilineTextAlignment(.center)
            // المباراة وقفت أو ما اتصلت: تطلع من الطاولة (ما فيه رجوع للمباراة)
            if room.online != nil {
                // نفس باقي الألعاب: القائمة (فيها مغادرة الطاولة)، أو ترجع لصفحة الطاولة
                BPill("القائمة") { BowlingMatchNav.shared.openMenu() }
                BPill("رجوع للطاولة") { room.online?.close(); close() }
            } else {
                BPill("رجوع") { close() }
            }
        }.padding(32)
        .accessibilityAction(.escape) { if room.online != nil { BowlingMatchNav.shared.openMenu() } else { close() } }
    }
}

/// يعيد رسم الشاشة لما تتغير حالة الاتصال (البداية، الخطأ، الإيقاف)
final class BowlingOnlineBox: ObservableObject {
    let online: BowlingOnline?
    private var sub: Any?
    init(_ o: BowlingOnline?) {
        online = o
        sub = o?.objectWillChange.sink { [weak self] _ in self?.objectWillChange.send() }
    }
}

// ───────────── المشهد ─────────────

private struct BowlingSurface: UIViewRepresentable {
    let game: BowlingGame
    func makeUIView(context: Context) -> BowlingMetalView {
        let v = BowlingMetalView(frame: .zero)
        v.game = game
        DispatchQueue.main.async { game.attach(v) }
        return v
    }
    func updateUIView(_ v: BowlingMetalView, context: Context) {}
}

struct BowlingGameScreen: View {
    let setup: BowlingSetup
    let onExit: () -> Void
    @StateObject private var game: BowlingGame
    @State private var confirmExit = false
    @State private var bannerVisible = false

    init(setup: BowlingSetup, onExit: @escaping () -> Void) {
        self.setup = setup
        self.onExit = onExit
        _game = StateObject(wrappedValue: BowlingGame(setup: setup))
    }

    private let aimSteps = 5
    /// آخر مكان اختاره VoiceOver (قبل ما توصل حالة اللعبة الجديدة)
    @State private var aimShown: Int?
    private let aimStepM: Float = 0.42 / 5
    private func aimStep(_ aim: Float) -> Int { max(-aimSteps, min(aimSteps, Int((aim / aimStepM).rounded()))) }
    private func aimLabel(_ step: Int) -> String { step == 0 ? "0" : "\(abs(step)) من \(aimSteps) \(step > 0 ? "يمين" : "يسار")" }

    var body: some View {
        ZStack {
            if game.error == nil { BowlingSurface(game: game).ignoresSafeArea() }
            // قارئ الشاشة: مربع فوق الكورة نفسها (يتبعها). تمرّر إصبعك ولما توصلها يقول «أنت على الكورة»،
            // بعدها تنقر مرتين والثانية تمسكها وتسحب لفوق: VoiceOver يوصّل السحبة للعبة مثل المبصر بالضبط.
            if let b = game.ballSpot, game.hud.state == BowlingState.aiming, game.hud.localTurn {
                GeometryReader { g in
                    let size = max(64, g.size.height * CGFloat(b[2]) * 2.6)
                    Color.clear
                        .frame(width: size, height: size)
                        .position(x: g.size.width * CGFloat(b[0]), y: g.size.height * CGFloat(b[1]))
                        .accessibilityElement()
                        .accessibilityLabel("أنت على الكورة")
                        // اسحب لفوق: الكورة حبة يمين، ولتحت: حبة يسار، 5 خطوات كل جهة («2 من 5 يمين»، والنص «0»)
                        // VoiceOver يقرأ القيمة بنفسه بعد كل سحبة، فاللعبة تسكت (بدون تكرار)، والقيمة تتحدث على طول
                        .accessibilityValue(aimLabel(aimShown ?? aimStep(game.hud.aim)))
                        .accessibilityAdjustableAction { dir in
                            let aim = game.hud.aim
                            let target = max(-aimSteps, min(aimSteps, (aimShown ?? aimStep(aim)) + (dir == .increment ? 1 : -1)))
                            aimShown = target
                            game.nudgeQuiet(Float(target) * aimStepM - aim)
                        }
                        .onChange(of: game.hud.state) { _ in aimShown = nil }
                        .accessibilityHint("اسحب لفوق تتحرك يمين، ولتحت تتحرك يسار. وللرمي انقر مرتين وامسك في الضغطة الثانية واسحب لفوق، وسرعة السحب قوة الرمية واتجاهه انحرافها")
                }
                .ignoresSafeArea()
                .allowsHitTesting(false)
            }
            if let err = game.error {
                VStack(spacing: 16) {
                    Text(err).font(.system(size: 18)).foregroundColor(bCream).multilineTextAlignment(.center)
                    BPill("رجوع", onExit)
                }.padding(32)
            } else if game.loading {
                // القاعة تتجهز (كم ثانية): شاشة واضحة بدل ما تبين الطاولة معلقة
                ZStack {
                    bInk.ignoresSafeArea()
                    VStack(spacing: 14) {
                        ProgressView().tint(bGold).scaleEffect(1.4)
                        Text("جاري تجهيز الصالة…").font(.system(size: 18, weight: .bold)).foregroundColor(bCream)
                        // لو علقت المرة الماضية: وين وقفت (تساعدنا نعرف السبب)
                        if let s = BowlingStage.lastStuck {
                            Text("المرة الماضية وقفت عند: \(s)").font(.system(size: 14)).foregroundColor(bDim).multilineTextAlignment(.center)
                        }
                    }
                    .accessibilityElement(children: .combine)
                }
            } else {
                hud
            }
        }
        // ما نوقف اللعبة مع onDisappear (SwiftUI ممكن يناديها وهي باقية فتتجمد الشاشة):
        // تنوقف لما تطلع بنفسك، أو لما تنمسح الشاشة (deinit)
        .onReceive(setup.online?.$notice.eraseToAnyPublisher() ?? Empty<(text: String, id: Int)?, Never>().eraseToAnyPublisher()) { n in
            if let n { game.show(n.text) }
        }
        .accessibilityAction(.escape) { askExit() }
        // السحب بثلاث أصابع: نفس باقي الألعاب (فوق الدور، تحت النقاط، يسار القوارير، يمين مكان الكورة)
        .onAppear { Gestures.shared.push("bowling") { read($0) } }
        .onDisappear { Gestures.shared.pop("bowling") }
    }

    /// أونلاين: قائمة الطاولة (إيقاف اللعبة، الأصدقاء، الدعوات، الإعدادات، المغادرة). تدريب: سؤال الخروج
    private func askExit() {
        if setup.online != nil { BowlingMatchNav.shared.openMenu() } else { confirmExit = true }
    }

    private func read(_ dir: SwipeDir) -> Bool {
        let h = game.hud
        let text: String
        switch dir {
        case .up:
            text = "\(h.localTurn ? "دورك" : "دور \(game.name(h.current))")، الجولة \(min(h.frame, 10)) من 10، الرمية \(h.ball)"
        case .down:
            text = "النقاط: " + (0..<h.players).map { "\(game.name($0)) \(h.totals.indices.contains($0) ? h.totals[$0] : 0)" }.joined(separator: "، ")
        case .left:
            let n = (0..<10).filter { h.standing & (1 << $0) != 0 }.count
            text = n == 0 ? "طاحت كل القوارير" : "باقي \(n) قوارير واقفة"
        case .right:
            text = h.state == BowlingState.aiming && h.localTurn ? "مكان الكورة: \(aimLabel(aimShown ?? aimStep(h.aim)))" : (h.isBot ? "البوت يرمي" : "انتظر دورك")
        }
        Announcer.announceNow(text)
        return true
    }

    private var hud: some View {
        let h = game.hud
        return ZStack {
            VStack(spacing: 6) {
                HStack(spacing: 8) {
                    BRound("☰", setup.online != nil ? "القائمة" : "خروج من اللعبة") { askExit() }
                    Text("الجولة \(min(h.frame, 10)) من 10").font(.system(size: 15, weight: .bold)).foregroundColor(bCream).accessibilityAddTraits(.isHeader)
                    Spacer()
                    PinDiagram(standing: h.standing)
                }
                ScoreStrip(hud: h, game: game)
                Spacer()
            }
            .padding(.horizontal, 12).padding(.vertical, 8)

            if let b = game.banner, bannerVisible {
                Text(b.text).font(.system(size: 34, weight: .heavy)).foregroundColor(bGold).multilineTextAlignment(.center)
                    .padding(.horizontal, 26).padding(.vertical, 14)
                    .background(Color.black.opacity(0.7)).clipShape(RoundedRectangle(cornerRadius: 22))
                    .transition(.scale(scale: 0.8).combined(with: .opacity))
                    // قارئ الشاشة يسمع النتيجة كاملة من إعلان اللعبة (كم طاح وكم باقي)، فاللافتة ما تقاطعه
                    .accessibilityHidden(true)
            }

            VStack(spacing: 10) {
                Spacer()
                bottom(h)
            }.padding(16)

            if let w = game.winner { gameOver(h, winner: w) }
        }
        // نفس نافذة «مغادرة الطاولة» في الألعاب الثانية
        // أونلاين: نفس نافذة «مغادرة الطاولة» حقت باقي الألعاب (الخروج من المباراة يطلّعك من الطاولة)
        .confirm(setup.online != nil ? "مغادرة الطاولة" : "الخروج من اللعبة", isPresented: $confirmExit,
                 message: setup.online != nil ? (setup.local >= 0 ? "المباراة جارية — سيحل روبوت مكانك. هل تريد المغادرة؟" : "هل تريد مغادرة الطاولة؟") : "متأكد إنك تبي تطلع؟ اللعبة ما تنحفظ.",
                 confirm: setup.online != nil ? "مغادرة" : "اطلع", destructive: true) {
            if setup.online != nil { BowlingMatchNav.shared.leave() }
            game.stop(); onExit()
        }
        .onChange(of: game.banner?.id ?? 0) { id in
            guard id > 0 else { return }
            withAnimation(.easeOut(duration: 0.25)) { bannerVisible = true }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.9) {
                if game.banner?.id == id { withAnimation(.easeIn(duration: 0.3)) { bannerVisible = false } }
            }
        }
    }

    @ViewBuilder private func bottom(_ h: BowlingHudState) -> some View {
        if h.state == BowlingState.seated || h.state == BowlingState.moveToLane {
            BPill("تخطي ⏭", label: "تخطي الحركة والذهاب للمسار") { game.skip() }
        } else if h.state == BowlingState.rolling && h.localTurn {
            TiltBar(tilt: h.tilt)
        } else if h.state == BowlingState.aiming && !h.localTurn {
            BHint(h.isBot ? "البوت يجهز رميته…" : "دور \(game.name(h.current))")
        }
    }

    private func gameOver(_ h: BowlingHudState, winner: Int) -> some View {
        ZStack {
            Color.black.opacity(0.6).ignoresSafeArea()
            VStack(spacing: 12) {
                Text(h.players == 1 ? "انتهت اللعبة" : "الفايز: \(game.name(winner)) 🏆")
                    .font(.system(size: 24, weight: .heavy)).foregroundColor(bGold).accessibilityAddTraits(.isHeader)
                let order = (0..<h.players).sorted { (h.totals.indices.contains($0) ? h.totals[$0] : 0) > (h.totals.indices.contains($1) ? h.totals[$1] : 0) }
                ForEach(Array(order.enumerated()), id: \.offset) { i, p in
                    HStack {
                        Text("\(i + 1). \(game.name(p))").font(.system(size: 17)).foregroundColor(bCream)
                        Spacer()
                        Text("\(h.totals.indices.contains(p) ? h.totals[p] : 0)").font(.system(size: 17, weight: .bold)).foregroundColor(bGold)
                    }.frame(width: 240)
                }
                BPill(setup.online != nil ? "رجوع للطاولة" : "خروج") { game.stop(); onExit() }
            }
            .padding(22)
            .background(LinearGradient(colors: [Color(red: 0.14, green: 0.10, blue: 0.055), Color(red: 0.07, green: 0.05, blue: 0.03)], startPoint: .top, endPoint: .bottom))
            .clipShape(RoundedRectangle(cornerRadius: 24))
            .overlay(RoundedRectangle(cornerRadius: 24).stroke(bGold, lineWidth: 1.5))
            .padding(24)
        }
    }
}

private struct ScoreStrip: View {
    let hud: BowlingHudState
    let game: BowlingGame
    var body: some View {
        HStack(spacing: 6) {
            ForEach(0..<hud.players, id: \.self) { p in
                let cur = p == hud.current
                let total = hud.totals.indices.contains(p) ? hud.totals[p] : 0
                let marks = (hud.marks.indices.contains(p) ? hud.marks[p] : "").split(separator: "|").suffix(4).joined(separator: "  ")
                VStack(alignment: .leading, spacing: 2) {
                    HStack {
                        Text(game.name(p)).font(.system(size: 13, weight: .bold)).foregroundColor(cur ? bGold : bCream).lineLimit(1)
                        Spacer(minLength: 4)
                        Text("\(total)").font(.system(size: 18, weight: .heavy)).foregroundColor(bCream)
                    }
                    Text(marks.isEmpty ? "—" : marks).font(.system(size: 11)).foregroundColor(bDim).lineLimit(1)
                        .environment(\.layoutDirection, .leftToRight)
                }
                .padding(.horizontal, 8).padding(.vertical, 6)
                .frame(maxWidth: .infinity)
                .background(cur ? AnyView(LinearGradient(colors: [Color(red: 0.23, green: 0.16, blue: 0.06).opacity(0.9), Color(red: 0.125, green: 0.086, blue: 0.03).opacity(0.9)], startPoint: .top, endPoint: .bottom)) : AnyView(bCard))
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(cur ? bGold : bGoldDeep.opacity(0.3), lineWidth: 1))
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("\(game.name(p))، \(total) نقطة")
            }
        }
    }
}

private struct PinDiagram: View {
    let standing: Int
    var body: some View {
        // مثلث القوارير: 7 8 9 10 / 4 5 6 / 2 3 / 1
        let rows = [[7, 8, 9, 10], [4, 5, 6], [2, 3], [1]]
        let count = (0..<10).filter { standing >> $0 & 1 == 1 }.count
        VStack(spacing: 2) {
            ForEach(0..<rows.count, id: \.self) { r in
                HStack(spacing: 3) {
                    ForEach(rows[r], id: \.self) { pin in
                        Circle().fill(standing >> (pin - 1) & 1 == 1 ? bCream : Color.white.opacity(0.2)).frame(width: 8, height: 8)
                    }
                }
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .padding(6).background(bCard).clipShape(RoundedRectangle(cornerRadius: 10))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("باقي \(count) قوارير واقفة")
    }
}

private struct TiltBar: View {
    let tilt: Float
    var body: some View {
        VStack(spacing: 6) {
            Text("أمل الجوال يمين ويسار لتوجيه الكورة").font(.system(size: 14, weight: .bold)).foregroundColor(bCream)
            // الاتجاه على الشاشة: يمين = يمين حتى في واجهة عربية
            GeometryReader { g in
                let x = (g.size.width - 18) * CGFloat((min(max(tilt, -1), 1) + 1) / 2)
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.33))
                    Capsule().fill(bGold).frame(width: 18).offset(x: x)
                }
            }
            .frame(width: 220, height: 10)
            .environment(\.layoutDirection, .leftToRight)
        }
        .accessibilityElement(children: .combine)
    }
}

// ───────────── عناصر صغيرة ─────────────

private struct BPill: View {
    let text: String
    let label: String
    let action: () -> Void
    init(_ text: String, label: String? = nil, _ action: @escaping () -> Void) {
        self.text = text; self.label = label ?? text; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Text(text).font(.system(size: 17, weight: .heavy)).foregroundColor(bInk)
                .padding(.horizontal, 22).padding(.vertical, 12)
                .frame(minWidth: 0)
                .background(LinearGradient(colors: [Color(red: 1, green: 0.886, blue: 0.627), bGold, bGoldDeep], startPoint: .top, endPoint: .bottom))
                .clipShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

private struct BRound: View {
    let text: String
    let label: String
    let action: () -> Void
    init(_ text: String, _ label: String, _ action: @escaping () -> Void) { self.text = text; self.label = label; self.action = action }
    var body: some View {
        Button(action: action) {
            Text(text).font(.system(size: 18)).foregroundColor(bCream)
                .frame(width: 44, height: 44).background(bCard).clipShape(Circle())
                .overlay(Circle().stroke(bGoldDeep.opacity(0.5), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

private struct BHint: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.system(size: 15, weight: .bold)).foregroundColor(bCream).multilineTextAlignment(.center)
            .padding(.horizontal, 16).padding(.vertical, 10)
            .background(Color.black.opacity(0.6)).clipShape(RoundedRectangle(cornerRadius: 14))
    }
}
