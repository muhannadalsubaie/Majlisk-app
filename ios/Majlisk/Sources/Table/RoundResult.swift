import SwiftUI

/// كم تبقى شاشة النقاط بين الجولتين
private let ROUND_SHOW: Double = 3
/// بطاقة نتيجة القيد الحر تطلع قبلها
private let QAID_CARD_WAIT: Double = 1.7

/// نقاط الجولة جنب المجموع فوق (بين الجولتين بس)
func roundPlus(_ g: GameView, _ team: Int) -> Int? { g.phase == "matchOver" ? nil : g.roundResult?.points[safe: team] }

/// شاشة النقاط: لوحة ثلاثية الأبعاد بعرض الشاشة تطلع بعد ما تنسحب آخر أكلة وتختفي لحالها.
/// للعرض بس: ما تمنع الضغط، وقارئ الشاشة يسمع نتيجة الصكة من إعلان السيرفر
struct RoundResultLayer: View {
    let v: TableView
    let g: GameView
    let demo: Bool
    @State private var shown: RoundResult?
    @State private var turn = 0
    @State private var ready = false
    @State private var last: RoundResult?
    private var current: RoundResult? { g.phase == "matchOver" ? nil : g.roundResult }

    var body: some View {
        ZStack {
            if let r = shown ?? (demo ? current : nil), g.qaidPick == nil {
                RoundPanel(r: r, team: v.mySeat.map(teamOf) ?? 0, labels: labels)
                    .transition(.scale(scale: 0.8).combined(with: .opacity))
            }
        }
        .animation(.spring(response: 0.4, dampingFraction: 0.75), value: shown)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        // أول ما توصل النتيجة (مو لو دخلت الطاولة بعدها)
        // task(id:) تاخذ الحالة الجديدة نفسها (onChange تقرأ اللي قبلها، فما يعرف إن فيه بطاقة قيد)
        .task(id: current) {
            let r = current
            guard ready, r != last else { ready = true; last = r; return }
            last = r
            turn += 1
            shown = nil
            guard let r else { return }
            let n = turn
            // بعد تسجيلة ما فيه أكلة تنسحب، إلا بطاقة القيد الحر
            let wait = g.qaidShown != nil ? QAID_CARD_WAIT : g.qaidCorrect != nil ? 0.4 : TRICK_HOLD
            DispatchQueue.main.asyncAfter(deadline: .now() + wait) {
                guard turn == n else { return }
                shown = r
                DispatchQueue.main.asyncAfter(deadline: .now() + ROUND_SHOW) { if turn == n { shown = nil } }
            }
        }
    }

    private var labels: (String, String) {
        guard v.mySeat == nil else { return ("لنا", "لهم") }
        let n = (0..<4).map { v.seat($0)?.username ?? "لاعب" }
        return ("\(n[0]) و\(n[2])", "\(n[1]) و\(n[3])")
    }
}

private struct RoundPanel: View {
    let r: RoundResult
    let team: Int
    let labels: (String, String)
    private let shape = RoundedRectangle(cornerRadius: 24)
    private var gold: Color { Color(red: 1, green: 0.88, blue: 0.6) }
    /// نفس عدد السطور للفريقين، فتبقى الأبناط والمجموع قدام بعض
    private var rows: Int { r.projects.map(\.count).max() ?? 0 }

    var body: some View {
        let us = r.points[safe: team] ?? 0, them = r.points[safe: 1 - team] ?? 0
        HStack(spacing: 0) {
            half(team, labels.0, win: us >= them)
            Rectangle().fill(Palette.gold.opacity(0.6)).frame(width: 1)
            half(1 - team, labels.1, win: them > us)
        }
        .fixedSize(horizontal: false, vertical: true)
        .clipShape(shape)
        .overlay(shape.stroke(gold, lineWidth: 2))
        // سُمك اللوحة: حافتين ذهبيتين تحتها
        .background(shape.fill(Color(red: 0.65, green: 0.49, blue: 0.16)).offset(y: 7))
        .background(shape.fill(Color(red: 0.43, green: 0.31, blue: 0.09)).offset(y: 14).shadow(color: .black.opacity(0.8), radius: 18, y: 14))
        .frame(maxWidth: 520)
        .rotation3DEffect(.degrees(16), axis: (x: 1, y: 0, z: 0), perspective: 0.45)
        // الطاولة ثلاثية الأبعاد هي بعد: بدون هذا تتقاطع معها في العمق ويطلع جزء منها فوق اللوحة.
        // نرسمها صورة مسطحة (مع مساحة للظل والحواف عشان ما تنقص)
        .padding(28)
        .drawingGroup()
        .padding(-28)
        .padding(.horizontal, 10)
    }

    private func half(_ t: Int, _ label: String, win: Bool) -> some View {
        let projects = r.projects[safe: t] ?? []
        return VStack(spacing: 5) {
            HStack(spacing: 14) {
                Text(trSpoken(label)).font(.system(size: 21, weight: .heavy)).foregroundColor(Palette.goldSoft).lineLimit(1).minimumScaleFactor(0.5)
                Text("\(r.points[safe: t] ?? 0)").font(.system(size: 46, weight: .heavy)).foregroundColor(gold).fixedSize()
                    .shadow(color: Color(red: 0.49, green: 0.35, blue: 0.1), radius: 0, y: 3)
            }
            .frame(height: 50)
            line
            ForEach(0..<rows, id: \.self) { i in
                if let p = projects[safe: i] { row(p.name, "\u{200E}+\(p.abnat)") } else { row(" ", " ") }
            }
            row("الأبناط", "\(r.cards[safe: t] ?? 0)")
            line
            row("المجموع", "\(r.total[safe: t] ?? 0)", sum: true)
        }
        .padding(.horizontal, 16).padding(.top, 10).padding(.bottom, 12)
        .frame(maxWidth: .infinity)
        .background(LinearGradient(colors: win ? [Color(red: 0.14, green: 0.41, blue: 0.29), Color(red: 0.05, green: 0.16, blue: 0.11)] : [Color(red: 0.14, green: 0.19, blue: 0.25), Color(red: 0.06, green: 0.09, blue: 0.11)], startPoint: .topLeading, endPoint: .bottomTrailing))
    }

    private var line: some View { Rectangle().fill(Palette.gold.opacity(0.45)).frame(height: 1) }

    private func row(_ name: String, _ value: String, sum: Bool = false) -> some View {
        HStack(spacing: 6) {
            Text(trSpoken(name)).font(.system(size: sum ? 17 : 16, weight: sum ? .heavy : .medium)).foregroundColor(sum ? Palette.goldSoft : Palette.text).minimumScaleFactor(0.7)
            Spacer(minLength: 0)
            Text(value).font(.system(size: sum ? 22 : 18, weight: .bold)).foregroundColor(sum ? gold : .white).environment(\.layoutDirection, .leftToRight).fixedSize()
        }
        .lineLimit(1)
        .frame(height: sum ? 26 : 22)
    }
}
