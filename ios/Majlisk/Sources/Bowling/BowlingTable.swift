import SwiftUI

/// طاولة البولينج (الخادم التجريبي): نفس صفحة المقاعد حقت باقي الألعاب بالضبط (نفس التصميم)،
/// ولما تبدأ المباراة تنفتح لكل من في الطاولة
struct BowlingTablePanel: View {
    let v: TableView
    let uid: String
    @ObservedObject var conn: TableConnection

    private var live: Bool { if let b = v.bowling { return !b.over && !b.room.isEmpty }; return false }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                // المباراة تنفتح لحالها لكل من في الطاولة (ما فيه زر رجوع للمباراة، نفس باقي الألعاب)
                if live { Text(trSpoken("جاري فتح المباراة…")).foregroundColor(Palette.goldSoft) }
                // النتيجة (المباراة الشغالة أو اللي خلصت)
                if let b = v.bowling, !b.totals.isEmpty {
                    Text(trSpoken(b.over ? "نتيجة المباراة \(b.no)" : "النتيجة الحين")).foregroundColor(Palette.goldSoft).accessibilityAddTraits(.isHeader)
                    let order = b.names.indices.sorted { (b.totals.indices.contains($0) ? b.totals[$0] : 0) > (b.totals.indices.contains($1) ? b.totals[$1] : 0) }
                    ForEach(Array(order.enumerated()), id: \.offset) { i, k in
                        ItemRow {
                            Text(verbatim: "\(i + 1). \(b.names[k])").foregroundColor(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                            Text(verbatim: "\(b.totals.indices.contains(k) ? b.totals[k] : 0)").bold().foregroundColor(Palette.gold)
                        }
                        .accessibilityElement(children: .combine)
                    }
                }
                // المقاعد والدعوات والروبوت وزر البداية: نفس صفحة المقاعد حقت كل الألعاب
                if !live {
                    SeatsLobby(v: v, uid: uid, conn: conn)
                } else {
                    Text(trSpoken("المشاهدون: " + (v.spectators.isEmpty ? "لا أحد" : v.spectators.map(\.username).joined(separator: "، "))))
                        .font(.system(size: 14)).foregroundColor(Palette.textDim)
                }
            }
        }
        .frame(maxHeight: .infinity)
        // كورتك (من «المظهر»): تنرسل للطاولة وتطلع للاعبين في المباراة
        .onAppear { conn.send("bowlingBall", ["ball": BowlingLooks.ball]) }
        // بدأت المباراة: تنفتح على طول (مرة وحدة لكل مباراة)
        .onAppear { openIfLive() }
        .onChange(of: v.bowling?.room ?? "") { _ in openIfLive() }
        .onChange(of: live) { _ in openIfLive(); preload() }
        // صالتك وكور اللاعبين تتجهز وتبقى جاهزة وأنت في الطاولة، فالمباراة تفتح على طول
        .onAppear { preload() }
        .onChange(of: v.bowlingBalls) { _ in preload() }
        .onDisappear { BowlingPreload.shared.release() }
    }

    private func preload() { if !live { BowlingPreload.shared.ensure(balls: v.bowlingBalls) } }

    private func openIfLive() {
        guard live, let b = v.bowling, BowlingMatchNav.shared.online == nil else { return }
        BowlingMatchNav.shared.open(table: v.id, room: b.room)
    }
}
