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

/// يفتح البولينج فوق الشاشة الحالية (نسخة تجريبية على فرع البولينج بس).
/// room: غرفة أونلاين من دعوة مقبولة (تنفتح على طول)، watch: دعوة تفرج
func presentBowling(room: String? = nil, watch: Bool = false) {
    guard let top = topViewController() else { return }
    weak var host: UIViewController?
    let online = room.map { code -> BowlingOnline in
        let r = BowlingOnline(code: code, ball: BowlingLooks.ball, watch: watch)
        r.connect()
        return r
    }
    let root = BowlingRoot(close: { host?.dismiss(animated: true) }, initialRoom: online)
        .environment(\.layoutDirection, .rightToLeft)
    let vc = UIHostingController(rootView: root)
    vc.modalPresentationStyle = .fullScreen
    vc.view.backgroundColor = UIColor(red: 0.055, green: 0.043, blue: 0.035, alpha: 1)
    host = vc
    top.present(vc, animated: true)
}

struct BowlingRoot: View {
    let close: () -> Void
    @State private var setup: BowlingSetup? = nil
    @State private var room: BowlingOnline?

    init(close: @escaping () -> Void, initialRoom: BowlingOnline? = nil) {
        self.close = close
        _room = State(initialValue: initialRoom)
    }
    @State private var runId = 0
    var body: some View {
        ZStack {
            bInk.ignoresSafeArea()
            if let s = setup {
                BowlingGameScreen(setup: s, onExit: { setup = nil; room?.close(); room = nil }, onAgain: { runId += 1 })
                    .id(runId)
            } else if let r = room {
                BowlingLobbyScreen(room: r, onLeave: { r.close(); room = nil }, onStart: { st in
                    setup = BowlingSetup(names: st.names, bots: Array(repeating: -1, count: st.names.count), passAndPlay: false,
                                         theme: st.theme, balls: st.balls, local: st.you, online: r)
                })
            } else {
                BowlingSetupScreen(onStart: { setup = $0 }, onOnline: { room = $0 }, onClose: close)
            }
        }
        .statusBarHidden(true)
        .persistentSystemOverlays(.hidden)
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
    let onAgain: () -> Void
    @StateObject private var game: BowlingGame
    @State private var confirmExit = false
    @State private var bannerVisible = false

    init(setup: BowlingSetup, onExit: @escaping () -> Void, onAgain: @escaping () -> Void) {
        self.setup = setup
        self.onExit = onExit
        self.onAgain = onAgain
        _game = StateObject(wrappedValue: BowlingGame(setup: setup))
    }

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
                        .accessibilityHint("انقر مرتين وامسك في الضغطة الثانية: اسحب يمين أو يسار تحرّك الكورة، أو اسحب لفوق للرمي، وسرعة السحب قوة الرمية واتجاهه انحرافها")
                }
                .ignoresSafeArea()
                .allowsHitTesting(false)
            }
            if let err = game.error {
                VStack(spacing: 16) {
                    Text(err).font(.system(size: 18)).foregroundColor(bCream).multilineTextAlignment(.center)
                    BPill("رجوع", onExit)
                }.padding(32)
            } else {
                hud
            }
        }
        .onDisappear { game.stop() }
        .onReceive(setup.online?.$notice.eraseToAnyPublisher() ?? Empty<(text: String, id: Int)?, Never>().eraseToAnyPublisher()) { n in
            if let n { game.show(n.text) }
        }
        .accessibilityAction(.escape) { confirmExit = true }
    }

    private var hud: some View {
        let h = game.hud
        return ZStack {
            VStack(spacing: 6) {
                HStack(spacing: 8) {
                    BRound("✕", "خروج من اللعبة") { confirmExit = true }
                    Text("الجولة \(min(h.frame, 10)) من 10").font(.system(size: 15, weight: .bold)).foregroundColor(bCream)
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
                    .accessibilityAddTraits(.updatesFrequently)
            }

            VStack(spacing: 10) {
                Spacer()
                bottom(h)
            }.padding(16)

            if let w = game.winner { gameOver(h, winner: w) }
        }
        // نفس نافذة «مغادرة الطاولة» في الألعاب الثانية
        .confirm("الخروج من اللعبة", isPresented: $confirmExit,
                 message: setup.online != nil ? "المباراة شغالة مع أخوياك، ولو طلعت يرمي السيرفر عنك. متأكد إنك تبي تطلع؟" : "متأكد إنك تبي تطلع؟ اللعبة ما تنحفظ.",
                 confirm: "اطلع", destructive: true) { game.stop(); onExit() }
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
        } else if h.state == BowlingState.replay {
            BPill("تخطي الإعادة ⏭", label: "تخطي الإعادة البطيئة") { game.skip() }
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
                if setup.online == nil { BPill("العب مرة ثانية") { game.stop(); onAgain() } }
                BPill("خروج", label: "خروج من اللعبة") { game.stop(); onExit() }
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

// ───────────── شاشة الاختيار ─────────────

struct BowlingSetupScreen: View {
    let onStart: (BowlingSetup) -> Void
    let onOnline: (BowlingOnline) -> Void
    let onClose: () -> Void
    @State private var mode = 0        // 0 ضد البوت، 1 أونلاين
    @State private var bots = 1
    @State private var skill = 1
    @State private var joinCode = ""
    @State private var busy = false
    @State private var onlineErr: String? = nil
    /// القاعة من «المظهر» في التطبيق
    private var theme: String { BowlingLooks.hall }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    BRound("✕", "إغلاق", onClose)
                    Text("بولينج 🎳").font(.system(size: 28, weight: .heavy)).foregroundColor(bGold).accessibilityAddTraits(.isHeader)
                    Text("تجريبي").font(.system(size: 11, weight: .bold)).foregroundColor(bInk)
                        .padding(.horizontal, 6).padding(.vertical, 2).background(bGold).clipShape(RoundedRectangle(cornerRadius: 6))
                }
                section("طريقة اللعب")
                choice("ضد البوت", "أنت ضد 1 إلى 3 بوتات", 0)
                choice("أونلاين", "غرفة بأربع مقاعد، تدعو فيها أخوياك يلعبون أو يتفرجون", 1)
                if mode == 0 {
                    section("عدد البوتات")
                    BSegments(items: ["1", "2", "3"], selected: bots - 1) { bots = $0 + 1 }
                    section("مستوى البوت")
                    BSegments(items: ["مبتدئ", "عادي", "محترف", "خارق"], selected: skill) { skill = $0 }
                    BPill("ابدأ اللعب") { start() }.frame(maxWidth: .infinity).padding(.top, 6)
                } else {
                    BPill(busy ? "لحظة…" : "أنشئ غرفة", label: "أنشئ غرفة أونلاين بأربع مقاعد") { createRoom() }
                        .frame(maxWidth: .infinity)
                    section("أو ادخل غرفة بكودها")
                    TextField("كود الغرفة (5 حروف)", text: Binding(get: { joinCode }, set: { joinCode = String($0.uppercased().filter { $0.isLetter || $0.isNumber }.prefix(5)) }))
                        .font(.system(size: 18, weight: .bold)).foregroundColor(bCream)
                        .textInputAutocapitalization(.characters).autocorrectionDisabled()
                        .padding(12).background(bCard).clipShape(RoundedRectangle(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(bGoldDeep.opacity(0.5), lineWidth: 1))
                        .accessibilityLabel("كود الغرفة")
                    BPill("ادخل الغرفة", label: "ادخل الغرفة بالكود") {
                        if joinCode.count == 5 { enter(joinCode) } else { onlineErr = "اكتب كود الغرفة كامل (5 حروف)" }
                    }.frame(maxWidth: .infinity)
                    if let e = onlineErr { Text(e).font(.system(size: 14)).foregroundColor(Color(red: 1, green: 0.54, blue: 0.5)) }
                }
                Text("القاعة والكورة تختارها من «المظهر» في إعدادات التطبيق.").font(.system(size: 13)).foregroundColor(bDim)
            }
            .padding(20)
        }
        .background(LinearGradient(colors: [Color(red: 0.106, green: 0.078, blue: 0.047), bInk], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .onChange(of: onlineErr) { e in if let e { UIAccessibility.post(notification: .announcement, argument: e) } }
    }

    private func start() {
        onStart(BowlingSetup(names: ["أنت"] + (1...bots).map { bots == 1 ? "البوت" : "بوت \($0)" },
                             bots: [-1] + Array(repeating: skill, count: bots), passAndPlay: false, theme: theme, balls: BowlingLooks.ballsFor(1 + bots)))
    }

    private func enter(_ code: String) {
        let r = BowlingOnline(code: code, ball: BowlingLooks.ball)
        r.connect(); onOnline(r)
    }

    private func createRoom() {
        guard !busy else { return }
        busy = true; onlineErr = nil
        Task { @MainActor in
            do { let code = try await BowlingOnline.create(); busy = false; enter(code) }
            catch { busy = false; onlineErr = "ما قدرنا ننشئ الغرفة، تأكد من النت وجرب مرة ثانية" }
        }
    }

    private func section(_ t: String) -> some View {
        Text(t).font(.system(size: 16, weight: .bold)).foregroundColor(bCream).accessibilityAddTraits(.isHeader)
    }

    private func choice(_ title: String, _ sub: String, _ value: Int) -> some View {
        let sel = mode == value
        return Button { mode = value } label: {
            HStack(spacing: 12) {
                ZStack {
                    Circle().stroke(sel ? bGold : bDim, lineWidth: 2).frame(width: 20, height: 20)
                    if sel { Circle().fill(bGold).frame(width: 10, height: 10) }
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.system(size: 16, weight: .bold)).foregroundColor(bCream)
                    Text(sub).font(.system(size: 13)).foregroundColor(bDim)
                }
                Spacer()
            }
            .padding(14)
            .background(sel ? Color(red: 0.18, green: 0.13, blue: 0.063) : bCard)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(sel ? bGold : bGoldDeep.opacity(0.25), lineWidth: sel ? 1.5 : 1))
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(title)، \(sub)")
        .accessibilityAddTraits(sel ? [.isButton, .isSelected] : .isButton)
    }
}

// ───────────── غرفة الانتظار (أونلاين): أربع مقاعد ─────────────

/// مقعد تدعو له صديق (0..3)، أو -1 = يتفرج
private struct InviteTarget: Identifiable { let seat: Int; var id: Int { seat } }

struct BowlingLobbyScreen: View {
    @ObservedObject var room: BowlingOnline
    let onLeave: () -> Void
    let onStart: (BowlingStart) -> Void
    @State private var inviteFor: InviteTarget? = nil
    @State private var cancelFor: BowlingSeatInvite? = nil
    @State private var leaveAsk = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 10) {
                    BRound("✕", "اطلع من الغرفة") { leaveAsk = true }
                    Text("غرفة البولينج").font(.system(size: 26, weight: .heavy)).foregroundColor(bGold).accessibilityAddTraits(.isHeader)
                }
                Text("الكود: \(room.code)").font(.system(size: 22, weight: .heavy)).foregroundColor(bCream)
                    .frame(maxWidth: .infinity).padding(10).background(bCard).clipShape(RoundedRectangle(cornerRadius: 14))
                    .accessibilityLabel("كود الغرفة: \(room.code.map(String.init).joined(separator: " "))")
                if let e = room.error { Text(e).font(.system(size: 15)).foregroundColor(Color(red: 1, green: 0.54, blue: 0.5)) }
                else if !room.connected { Text("جاري الاتصال…").font(.system(size: 15)).foregroundColor(bDim) }
                if let l = room.lobby { seats(l) }
            }
            .padding(20)
        }
        .background(LinearGradient(colors: [Color(red: 0.106, green: 0.078, blue: 0.047), bInk], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .onReceive(room.$start) { s in if let s { onStart(s) } }
        .onChange(of: room.error) { e in if let e { UIAccessibility.post(notification: .announcement, argument: e) } }
        // الرجوع بإيماءة VoiceOver: يسأل أول، مثل الطاولات
        .accessibilityAction(.escape) { leaveAsk = true }
        .confirm("مغادرة الغرفة", isPresented: $leaveAsk, message: "متأكد إنك تبي تطلع من الغرفة؟", confirm: "اطلع", destructive: true) { onLeave() }
        .confirm("إلغاء الدعوة", isPresented: Binding(get: { cancelFor != nil }, set: { if !$0 { cancelFor = nil } }),
                 message: cancelFor.map { "تلغي دعوة \($0.name) للمقعد \($0.slot + 1)؟" } ?? "", confirm: "ألغِ الدعوة") {
            if let c = cancelFor { room.uninvite(slot: c.slot) }
            cancelFor = nil
        }
        .sheet(item: $inviteFor) { t in BowlingInviteSheet(code: room.code, seat: t.seat) { inviteFor = nil } }
    }

    @ViewBuilder private func seats(_ l: BowlingLobby) -> some View {
        let seated = l.you >= 0
        Text("المقاعد").font(.system(size: 16, weight: .bold)).foregroundColor(bCream).accessibilityAddTraits(.isHeader)
        ForEach(0..<4, id: \.self) { slot in
            if let i = l.players.firstIndex(where: { $0.slot == slot }) {
                let p = l.players[i]
                let ball = BowlingLooks.balls.first { $0.id == p.ball }
                let tags = [i == l.host ? "صاحب الغرفة" : nil, i == l.you ? "أنت" : nil, p.online ? nil : "منقطع"].compactMap { $0 }
                seatRow((["المقعد \(slot + 1): \(p.name)"] + tags + ["كورته \(ball?.name ?? "")"]).joined(separator: "، "), nil) {
                    if let b = ball, let path = Bundle.main.path(forResource: b.image, ofType: "png", inDirectory: "Media"), let img = UIImage(contentsOfFile: path) {
                        Image(uiImage: img).resizable().scaledToFit().frame(width: 36, height: 36)
                    }
                    Text(p.name).font(.system(size: 17, weight: .bold)).foregroundColor(p.online ? bCream : bDim)
                    Spacer()
                    if !tags.isEmpty { Text(tags.joined(separator: " · ")).font(.system(size: 13)).foregroundColor(bGold) }
                }
            } else if let inv = l.invites.first(where: { !$0.watch && $0.slot == slot }) {
                let host = l.you == l.host
                seatRow("المقعد \(slot + 1): بانتظار \(inv.name)", host ? "انقر مرتين لإلغاء الدعوة" : nil, host ? { cancelFor = inv } : nil) {
                    Text("⏳").font(.system(size: 22)).accessibilityHidden(true)
                    Text("بانتظار \(inv.name)…").font(.system(size: 16)).foregroundColor(bDim)
                    Spacer()
                }
            } else {
                seatRow("المقعد \(slot + 1) فاضي", seated ? "انقر مرتين لدعوة صديق يلعب فيه" : nil, seated ? { inviteFor = InviteTarget(seat: slot) } : nil) {
                    Text("＋").font(.system(size: 24)).foregroundColor(bGold).accessibilityHidden(true)
                    Text(seated ? "مقعد فاضي — ادعُ صديق" : "مقعد فاضي").font(.system(size: 16)).foregroundColor(bDim)
                    Spacer()
                }
            }
        }
        let watching = l.watchers + l.invites.filter { $0.watch }.map { "\($0.name) (مدعو)" }
        Text("المتفرجين: " + (watching.isEmpty ? "لا أحد" : watching.joined(separator: "، "))).font(.system(size: 14)).foregroundColor(bDim)
        if seated { BPill("ادعُ صديق يتفرج", label: "ادعُ صديق يتفرج على المباراة") { inviteFor = InviteTarget(seat: -1) }.frame(maxWidth: .infinity) }
        if l.watching {
            Text("أنت تتفرج. المباراة تبدأ لما يبدأها صاحب الغرفة.").font(.system(size: 15)).foregroundColor(bCream)
        } else if l.you == l.host {
            Text("القاعة: \(BowlingLooks.halls.first { $0.id == BowlingLooks.hall }?.name ?? "") (من «المظهر»)").font(.system(size: 13)).foregroundColor(bDim)
            if l.players.count >= 2 { BPill("ابدأ المباراة") { room.startGame(theme: BowlingLooks.hall) }.frame(maxWidth: .infinity) }
            else { Text("ادعُ صديق واحد على الأقل عشان تبدأ.").font(.system(size: 14)).foregroundColor(bDim) }
        } else {
            Text("انتظر صاحب الغرفة يبدأ المباراة.").font(.system(size: 14)).foregroundColor(bDim)
        }
    }

    /// مقعد: عنصر واحد يقراه VoiceOver كامل، وزر لو له عمل
    private func seatRow<C: View>(_ label: String, _ hint: String?, _ action: (() -> Void)? = nil, @ViewBuilder _ content: () -> C) -> some View {
        let row = HStack(spacing: 10) { content() }
            .padding(12).frame(maxWidth: .infinity, minHeight: 60).background(bCard).clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(bGoldDeep.opacity(0.3), lineWidth: 1))
        return Group {
            if let action {
                Button(action: action) { row }.buttonStyle(.plain)
                    .accessibilityElement(children: .ignore).accessibilityLabel(label).accessibilityHint(hint ?? "").accessibilityAddTraits(.isButton)
            } else {
                row.accessibilityElement(children: .ignore).accessibilityLabel(label)
            }
        }
    }
}

/// أصدقاؤك (المتصلين أول): دعوة يلعب في المقعد، أو يتفرج (seat = -1)
private struct BowlingInviteSheet: View {
    let code: String
    let seat: Int
    let onClose: () -> Void
    @State private var friends: [BowlingFriend]? = nil
    @State private var busy = ""
    @State private var msg: String? = nil

    var body: some View {
        Sheet(title: seat < 0 ? "ادعُ صديق يتفرج" : "ادعُ صديق للمقعد \(seat + 1)", onBack: onClose) {
            if friends == nil { BodyText("جاري التحميل…") }
            else if friends?.isEmpty == true { BodyText("ما عندك أصدقاء في الخادم التجريبي. أضفهم من شاشة الأصدقاء، أو أرسل لهم كود الغرفة.") }
            if let m = msg { Text(m).font(.system(size: 15)).foregroundColor(Palette.danger) }
            ForEach(friends ?? []) { f in
                ItemRow {
                    Text("\(f.name)، \(f.online ? "متصل" : "غير متصل")").foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                    SmallButton("دعوة", enabled: busy != f.uid, label: "دعوة \(f.name)" + (seat < 0 ? " يتفرج" : " يلعب في المقعد \(seat + 1)")) { send(f) }
                }
            }
        }
        .task {
            while !Task.isCancelled {
                if let list = try? await BowlingOnline.friends() { friends = list } else if friends == nil { friends = [] }
                try? await Task.sleep(nanoseconds: 10_000_000_000)
            }
        }
    }

    private func send(_ f: BowlingFriend) {
        busy = f.uid; msg = nil
        Task { @MainActor in
            do {
                try await BowlingOnline.invite(code: code, uid: f.uid, seat: seat, watch: seat < 0)
                Announcer.announce("انرسلت الدعوة لـ \(f.name)")
                onClose()
            } catch {
                msg = BowlingOnline.errorOf(error)
                UIAccessibility.post(notification: .announcement, argument: msg)
            }
            busy = ""
        }
    }
}

// ───────────── عناصر صغيرة ─────────────

private struct BSegments: View {
    let items: [String]
    let selected: Int
    let onPick: (Int) -> Void
    var body: some View {
        HStack(spacing: 4) {
            ForEach(Array(items.enumerated()), id: \.offset) { i, t in
                Button { onPick(i) } label: {
                    Text(t).font(.system(size: 14, weight: .bold)).foregroundColor(i == selected ? bInk : bCream)
                        .frame(maxWidth: .infinity).padding(.vertical, 10)
                        .background(i == selected ? bGold : Color.clear).clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(i == selected ? [.isButton, .isSelected] : .isButton)
            }
        }
        .padding(4).background(bCard).clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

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
