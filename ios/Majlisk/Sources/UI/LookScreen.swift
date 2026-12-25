import SwiftUI

/// خيار واحد: مربع يبين الشكل، واسمه تحته، ويُقرأ «الاسم، مختار»
private struct Choice<Swatch: View>: View {
    let name: String
    let selected: Bool
    let pick: () -> Void
    /// وصف أطول يقراه VoiceOver بعد الاسم (لون الكورة وتفاصيلها مثلاً)
    var desc: String? = nil
    @ViewBuilder let swatch: () -> Swatch
    var body: some View {
        Button {
            pick(); Announcer.announce("اخترت \(name)")
        } label: {
            VStack(spacing: 8) {
                swatch().frame(height: 44)
                Text(trSpoken(name)).font(.system(size: fs(12), weight: .bold)).foregroundColor(selected ? Pro.goldLight : Pro.cream).multilineTextAlignment(.center)
            }
            .frame(width: 86).padding(.vertical, 10).padding(.horizontal, 4)
            .background(Pro.deep).clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(selected ? Pro.gold : Pro.goldLight.opacity(0.2), lineWidth: selected ? 2 : 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(spokenText(name) + Text(verbatim: desc.map { "، \($0)" } ?? ""))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

/// صورة من مجلد Media (صور البولينج)
func mediaImage(_ name: String) -> UIImage? {
    Bundle.main.path(forResource: name, ofType: "png", inDirectory: "Media").flatMap { UIImage(contentsOfFile: $0) }
}

private struct LookRow<Content: View>: View {
    let title: String
    @ViewBuilder let content: () -> Content
    var body: some View {
        SectionTitle(title)
        ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 10) { content() } }
    }
}

/// مقبض العصا بشكله ولونه (من from إلى آخرها)
private struct CueSwatch: View {
    let color: Int, shape: Int
    let width: Double
    var from = 0.56
    var body: some View {
        Image(uiImage: PoolArt.cueButt(width: width, h: 13, color: color, shape: shape, from: from))
            .frame(width: width, height: 24)
    }
}

/// تخصيص الشكل (الباقة الاحترافية): طاولة البلوت وورقها، والدومينو، ولوحة الجاكارو، ونرد اللودو.
/// الاختيار يتحفظ في جوالك ويطلع لك أنت بس.
struct LookScreen: View {
    let onBack: () -> Void
    @ObservedObject private var look = Look.shared
    @ObservedObject private var theme = UiTheme.shared
    private var items: [(String, String)] {
        // ألعاب الخادم التجريبي: بس للي يشوفها
        let sg = Features.shared.stagingGames
        return LookScreen.items + [("lono", "لونو"), ("n99", "99"), ("farkle", "فاركل"), ("scopa", "سكوبا"), ("pool", "بلياردو")].filter { sg.contains($0.0) }
    }
    // «الواجهة»: لون الواجهة الذهبية وخلفيتها (أول تبويب)
    @State private var game: String
    init(start: String = "ui", onBack: @escaping () -> Void) { _game = State(initialValue: start); self.onBack = onBack }
    @State private var menuOpen = false
    static let items = [("ui", "الواجهة"), ("baloot", "بلوت"), ("domino", "دومينو"), ("jackaroo", "جاكارو"), ("ludo", "لودو"),
                        ("tarneeb", "طرنيب"), ("trix", "تريكس"), ("konkan", "كنكان"), ("shayeb", "شايب")]

    var body: some View {
        Screen {
            TopBar("المظهر", onBack: onBack)
            // خيار واحد: تختار منه (الواجهة أو اللعبة)، والصفحة تحته تتغير حسب اختيارك
            let label = items.first { $0.0 == game }?.1 ?? ""
            // القائمة بعرض الزر كامل، تنزل تحته، والأسماء في النص
            Button { withAnimation(.easeOut(duration: 0.2)) { menuOpen.toggle() } } label: {
                Text(trSpoken("تخصيص المظهر: \(label) \(menuOpen ? "▴" : "▾")"))
                    .font(.system(size: fsT(18), weight: .bold)).foregroundColor(Palette.text)
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .background(Palette.green900).clipShape(RoundedRectangle(cornerRadius: 14))
                    .overlay(RoundedRectangle(cornerRadius: 14).stroke(Palette.gold.opacity(0.6), lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityLabel(spokenText("تخصيص المظهر، \(label)"))
            .accessibilityValue(Text(trSpoken(menuOpen ? "مفتوحة" : "مغلقة")))
            if menuOpen {
                VStack(spacing: 0) {
                    ForEach(items, id: \.0) { id, n in
                        Button { game = id; withAnimation(.easeOut(duration: 0.2)) { menuOpen = false } } label: {
                            Text(trSpoken(id == game ? "✓ \(n)" : n)).font(.system(size: fsT(17), weight: id == game ? .bold : .regular))
                                .foregroundColor(id == game ? Pro.goldLight : Palette.text)
                                .frame(maxWidth: .infinity, minHeight: 46)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(id == game ? .isSelected : [])
                        if id != items.last?.0 { Divider().background(Palette.gold.opacity(0.15)) }
                    }
                }
                .background(Palette.green800).clipShape(RoundedRectangle(cornerRadius: 18))
                .overlay(RoundedRectangle(cornerRadius: 18).stroke(Palette.gold.opacity(0.4), lineWidth: 1))
            }
            preview
                .frame(maxWidth: .infinity).frame(height: 170)
                .background(previewBg)
                .clipShape(RoundedRectangle(cornerRadius: 22))
                .accessibilityHidden(true)
            switch game {
            case "ui":
                LookRow(title: "لون الواجهة") {
                    ForEach(UiTheme.colors.indices, id: \.self) { i in
                        let o = UiTheme.colors[i]
                        Choice(name: o.name, selected: theme.color == i, pick: { theme.color = i }) {
                            Circle().fill(LinearGradient(colors: [o.glow, o.deep], startPoint: .topLeading, endPoint: .bottomTrailing))
                                .overlay(Circle().stroke(o.mid, lineWidth: 3)).frame(width: 40, height: 40)
                        }
                    }
                }
                LookRow(title: "الخلفية") {
                    ForEach(UiTheme.backgrounds.indices, id: \.self) { i in
                        Choice(name: UiTheme.backgrounds[i], selected: theme.background == i, pick: { theme.background = i }) {
                            GoldBackdrop(colors: UiTheme.cur, bg: i).frame(width: 48, height: 40).clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                }
            case "baloot":
                LookRow(title: "ترتيب الطاولة") {
                    ForEach(Look.balootLayouts.indices, id: \.self) { i in
                        Choice(name: Look.balootLayouts[i], selected: look.balootLayout == i, pick: { look.balootLayout = i }) { LayoutSwatch(under: i == 1) }
                    }
                }
                LookRow(title: "شكل الطاولة") {
                    ForEach(Look.shapes.indices, id: \.self) { i in
                        Choice(name: Look.shapes[i], selected: look.balootShape == i, pick: { look.balootShape = i }) {
                            Look.tableShape(i).fill(Color(red: 0.11, green: 0.46, blue: 0.34)).overlay(Look.tableShape(i).stroke(Color(red: 0.55, green: 0.35, blue: 0.17), lineWidth: 3)).frame(width: 48, height: 36)
                        }
                    }
                }
                LookRow(title: "لون الطاولة") {
                    ForEach(Look.felts.indices, id: \.self) { i in
                        Choice(name: Look.felts[i].name, selected: look.balootFelt == i, pick: { look.balootFelt = i }) {
                            RoundedRectangle(cornerRadius: 12).fill(RadialGradient(colors: Look.felts[i].colors, center: .center, startRadius: 0, endRadius: 30)).frame(width: 40, height: 40)
                        }
                    }
                }
                LookRow(title: "حافة الطاولة") {
                    ForEach(Look.rims.indices, id: \.self) { i in
                        Choice(name: Look.rims[i].name, selected: look.balootRim == i, pick: { look.balootRim = i }) {
                            Circle().fill(LinearGradient(colors: Look.rims[i].colors, startPoint: .top, endPoint: .bottom)).frame(width: 40, height: 40)
                        }
                    }
                }
                cardLooks("baloot")
            case "domino":
                LookRow(title: "لون الطاولة") {
                    ForEach(Look.felts.indices, id: \.self) { i in
                        Choice(name: Look.felts[i].name, selected: look.dominoFelt == i, pick: { look.dominoFelt = i }) {
                            RoundedRectangle(cornerRadius: 12).fill(RadialGradient(colors: Look.felts[i].colors, center: .center, startRadius: 0, endRadius: 30)).frame(width: 40, height: 40)
                        }
                    }
                }
                LookRow(title: "حافة الطاولة") {
                    ForEach(Look.rims.indices, id: \.self) { i in
                        Choice(name: Look.rims[i].name, selected: look.dominoRim == i, pick: { look.dominoRim = i }) {
                            RoundedRectangle(cornerRadius: 10).fill(LinearGradient(colors: Look.rims[i].colors, startPoint: .top, endPoint: .bottom)).frame(width: 40, height: 40)
                        }
                    }
                }
                LookRow(title: "لون الأحجار") {
                    ForEach(Look.tiles.indices, id: \.self) { i in
                        let t = Look.tiles[i].colors
                        Choice(name: Look.tiles[i].name, selected: look.dominoTile == i, pick: { look.dominoTile = i }) {
                            RoundedRectangle(cornerRadius: 5).fill(t[0]).overlay(RoundedRectangle(cornerRadius: 5).stroke(t[2], lineWidth: 1))
                                .overlay(Circle().fill(t[1]).frame(width: 6, height: 6)).frame(width: 48, height: 24)
                        }
                    }
                }
                LookRow(title: "حجم الأحجار") {
                    ForEach(Look.sizes.indices, id: \.self) { i in
                        let s = Look.sizes[i].1
                        Choice(name: Look.sizes[i].0, selected: look.dominoSize == i, pick: { look.dominoSize = i }) {
                            RoundedRectangle(cornerRadius: 4).fill(Color(red: 0.98, green: 0.97, blue: 0.93)).frame(width: 22 * s, height: 40 * s)
                        }
                    }
                }
            case let g where Look.cardGames.contains(g):
                if Look.wideLook.contains(g) {
                    LookRow(title: "شكل الطاولة") {
                        ForEach(Look.wideShapes.indices, id: \.self) { i in
                            let sh = Look.wideShapeOf(i)
                            Choice(name: Look.wideShapes[i], selected: (look.gameShape[g] ?? 0) == i, pick: { look.gameShape[g] = i }) {
                                sh.fill(Look.feltColors(g, any: true)[1]).overlay(sh.stroke(Look.rimColors(g, any: true)[1], lineWidth: 3)).frame(width: 40, height: 44)
                            }
                        }
                    }
                }
                LookRow(title: "لون الطاولة") {
                    ForEach(Look.felts.indices, id: \.self) { i in
                        Choice(name: Look.felts[i].name, selected: (look.gameFelt[g] ?? 0) == i, pick: { look.gameFelt[g] = i }) {
                            RoundedRectangle(cornerRadius: 12).fill(RadialGradient(colors: Look.felts[i].colors, center: .center, startRadius: 0, endRadius: 30)).frame(width: 40, height: 40)
                        }
                    }
                }
                LookRow(title: "حافة الطاولة") {
                    ForEach(Look.rims.indices, id: \.self) { i in
                        Choice(name: Look.rims[i].name, selected: (look.gameRim[g] ?? 0) == i, pick: { look.gameRim[g] = i }) {
                            Circle().fill(LinearGradient(colors: Look.rims[i].colors, startPoint: .top, endPoint: .bottom)).frame(width: 40, height: 40)
                        }
                    }
                }
                // التريكس: شكل الطاولة (الزوايا بس، والمقاس نفسه)
                if g == "trix" {
                    LookRow(title: "شكل الطاولة") {
                        ForEach(Look.trixShapes.indices, id: \.self) { i in
                            let sh: AnyShape = i == 1 ? AnyShape(RoundedRectangle(cornerRadius: 7)) : i == 2 ? AnyShape(CutCornerShape(cut: 7)) : i == 3 ? AnyShape(RoundedRectangle(cornerRadius: 2)) : AnyShape(RoundedRectangle(cornerRadius: 14))
                            Choice(name: Look.trixShapes[i], selected: look.trixShape == i, pick: { look.trixShape = i }) {
                                sh.fill(Look.felts[min(look.gameFelt[g] ?? 0, Look.felts.count - 1)].colors[1])
                                    .overlay(sh.stroke(Look.rims[min(look.gameRim[g] ?? 0, Look.rims.count - 1)].colors[1], lineWidth: 2))
                                    .frame(width: 52, height: 36)
                            }
                        }
                    }
                }
                // فاركل: لون النرد بدل الورق. لونو ورقها بتصميمها الخاص (ما يتغير وجهها)
                if g == "farkle" {
                    LookRow(title: "لون النرد") {
                        ForEach(Look.dice.indices, id: \.self) { i in
                            let d = Look.dice[i].colors
                            Choice(name: Look.dice[i].name, selected: look.farkleDice == i, pick: { look.farkleDice = i }) {
                                RoundedRectangle(cornerRadius: 9).fill(d[0]).overlay(Circle().fill(d[1]).frame(width: 8, height: 8)).frame(width: 38, height: 38)
                            }
                        }
                    }
                } else if g != "lono" {
                    // وجه الورق وإطاره: لهالعبة بس
                    cardLooks(g)
                }
            case "jackaroo":
                LookRow(title: "لوحة الجاكارو") {
                    ForEach(Look.jkBoards.indices, id: \.self) { i in
                        Choice(name: Look.jkBoards[i].name, selected: look.jkBoard == i, pick: { look.jkBoard = i }) { JkSwatch(c: Look.jkBoards[i].colors, size: 42) }
                    }
                }
                cardLooks("jackaroo")
            case "pool":
                LookRow(title: "لون الطاولة") {
                    ForEach(PoolArt.tables.indices, id: \.self) { i in
                        let o = PoolArt.tables[i]
                        Choice(name: o.name, selected: look.poolTableI == i, pick: { look.poolTableI = i }) {
                            RoundedRectangle(cornerRadius: 7).fill(RadialGradient(colors: [Color(PoolArt.color(o.light)), Color(PoolArt.color(o.dark))], center: .center, startRadius: 0, endRadius: 26))
                                .overlay(RoundedRectangle(cornerRadius: 7).strokeBorder(Color(red: 0.36, green: 0.23, blue: 0.1), lineWidth: 4)).frame(width: 34, height: 44)
                        }
                    }
                }
                LookRow(title: "لون العصا") {
                    ForEach(PoolArt.cues.indices, id: \.self) { i in
                        Choice(name: PoolArt.cues[i].name, selected: look.poolCueI == i, pick: { look.poolCueI = i }) { CueSwatch(color: i, shape: look.poolShapeI, width: 72) }
                    }
                }
                LookRow(title: "شكل العصا") {
                    ForEach(PoolArt.shapes.indices, id: \.self) { i in
                        Choice(name: PoolArt.shapes[i], selected: look.poolShapeI == i, pick: { look.poolShapeI = i }) { CueSwatch(color: look.poolCueI, shape: i, width: 72) }
                    }
                }
            default:
                LookRow(title: "نرد اللودو") {
                    ForEach(Look.dice.indices, id: \.self) { i in
                        let d = Look.dice[i].colors
                        Choice(name: Look.dice[i].name, selected: look.ludoDice == i, pick: { look.ludoDice = i }) {
                            RoundedRectangle(cornerRadius: 9).fill(d[0]).overlay(Circle().fill(d[1]).frame(width: 8, height: 8)).frame(width: 38, height: 38)
                        }
                    }
                }
            }
            // خلفية شاشة الطاولة: لكل لعبة لحالها، ومستقلة عن لون الطاولة
            if Look.bgGames.contains(game) {
                LookRow(title: "خلفية الشاشة") {
                    ForEach(Look.bgs.indices, id: \.self) { i in
                        let o = Look.bgs[i]
                        Choice(name: o.name, selected: (look.gameBg[game] ?? 0) == i, pick: { look.gameBg[game] = i }) {
                            ZStack {
                                if o.colors.isEmpty { GoldBackdrop() } else { RadialGradient(colors: o.colors, center: .center, startRadius: 0, endRadius: 30) }
                            }
                            .frame(width: 48, height: 40).clipShape(RoundedRectangle(cornerRadius: 10))
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.white.opacity(0.2), lineWidth: 1))
                        }
                    }
                }
            }
        }
    }

    /// وجه الورق وإطاره: كل لعبة ورق لها اختيارها لحالها
    @ViewBuilder private func cardLooks(_ g: String) -> some View {
        LookRow(title: "وجه الورق") {
            ForEach(Look.faces.indices, id: \.self) { i in
                let bg: Color = i == 2 ? Color(red: 1, green: 0.97, blue: 0.88) : i == 3 ? Color(red: 0.12, green: 0.16, blue: 0.21) : .white
                let ink: Color = i == 2 ? Color(red: 0.16, green: 0.12, blue: 0.02) : i == 3 ? Color(red: 0.95, green: 0.87, blue: 0.63) : Color(white: 0.07)
                Choice(name: Look.faces[i], selected: look.faceOf(g) == i, pick: { look.setFace(g, i) }) {
                    Text(trSpoken(i == 1 ? "A" : "♠")).font(.system(size: fs(i == 1 ? 20 : 18), weight: .heavy)).foregroundColor(ink)
                        .frame(width: 30, height: 42).background(bg).clipShape(RoundedRectangle(cornerRadius: 5))
                        .overlay(RoundedRectangle(cornerRadius: 5).stroke(i >= 2 ? Color(red: 0.85, green: 0.71, blue: 0.35) : Color(white: 0.8), lineWidth: 1))
                }
            }
        }
        LookRow(title: "إطار الورق") {
            ForEach(Look.cardEdges.indices, id: \.self) { i in
                Choice(name: Look.cardEdges[i].name, selected: look.edgeOf(g) == i, pick: { look.setEdge(g, i) }) {
                    RoundedRectangle(cornerRadius: 5).fill(.white).overlay(RoundedRectangle(cornerRadius: 5).stroke(Look.cardEdges[i].colors[0], lineWidth: 2)).frame(width: 28, height: 40)
                }
            }
        }
    }

    /// المعاينة على خلفية الشاشة المختارة لهاللعبة
    @ViewBuilder private var previewBg: some View {
        if Look.bgGames.contains(game), let c = Look.bgColors(game, any: true) {
            RadialGradient(colors: c, center: .center, startRadius: 0, endRadius: 220)
        } else {
            LinearGradient(colors: [Color(red: 0.137, green: 0.188, blue: 0.24), Pro.night], startPoint: .topLeading, endPoint: .bottomTrailing)
        }
    }

    @ViewBuilder private var preview: some View {
        switch game {
        case "ui":
            // الواجهة: الرئيسية مصغّرة باللون والخلفية المختارة
            VStack(alignment: .leading, spacing: 7) {
                HStack(spacing: 6) {
                    Circle().fill(LinearGradient(colors: [Pro.goldLight, Pro.goldDark], startPoint: .top, endPoint: .bottom)).frame(width: 22, height: 22)
                    RoundedRectangle(cornerRadius: 4).fill(Pro.cream.opacity(0.8)).frame(width: 50, height: 7)
                }
                RoundedRectangle(cornerRadius: 6).fill(UiTheme.card).frame(height: 16)
                HStack(spacing: 6) {
                    RoundedRectangle(cornerRadius: 8).fill(LinearGradient(colors: [Palette.tileTop, Pro.gold, Palette.tileBottom], startPoint: .topLeading, endPoint: .bottomTrailing)).frame(height: 36)
                    RoundedRectangle(cornerRadius: 8).fill(UiTheme.card2).frame(height: 36)
                }
                HStack {
                    ForEach(0..<4, id: \.self) { i in Circle().fill(i == 0 ? Pro.goldLight : Color(red: 0.6, green: 0.65, blue: 0.7)).frame(width: 8, height: 8).frame(maxWidth: .infinity) }
                }
                .frame(height: 22).background(RoundedRectangle(cornerRadius: 8).fill(LinearGradient(colors: [UiTheme.cur.card2, UiTheme.cur.card], startPoint: .top, endPoint: .bottom)))
            }
            .padding(10).frame(width: 150, height: 150)
            .background(GoldBackdrop()).clipShape(RoundedRectangle(cornerRadius: 18))
        case "baloot":
            let shape = Look.tableShape(look.balootShape)
            ZStack {
                shape.fill(RadialGradient(colors: Look.rims[look.balootRim].colors, center: .center, startRadius: 0, endRadius: 80))
                shape.fill(RadialGradient(colors: Look.felts[look.balootFelt].colors, center: .center, startRadius: 0, endRadius: 70)).padding(8)
                RoundedRectangle(cornerRadius: 5).fill(.white).overlay(RoundedRectangle(cornerRadius: 5).stroke(Look.cardEdges[look.edgeOf("baloot")].colors[0], lineWidth: 2)).frame(width: 30, height: 42)
            }
            .frame(width: 140, height: 140)
            .rotation3DEffect(.degrees(40), axis: (x: 1, y: 0, z: 0), perspective: 0.65)
        case "domino":
            let t = Look.tiles[look.dominoTile].colors
            let s = Look.sizes[look.dominoSize].1
            RoundedRectangle(cornerRadius: 14).fill(RadialGradient(colors: Array(Look.felts[look.dominoFelt].colors.prefix(2)), center: .center, startRadius: 0, endRadius: 120))
                .overlay(
                    HStack(spacing: 0) {
                        Circle().fill(t[1]).frame(width: 6, height: 6).frame(maxWidth: .infinity)
                        Rectangle().fill(t[1].opacity(0.8)).frame(width: 1.5, height: 24 * s)
                        HStack { Circle().fill(t[1]).frame(width: 6, height: 6); Circle().fill(t[1]).frame(width: 6, height: 6) }.frame(maxWidth: .infinity)
                    }
                    .frame(width: 64 * s, height: 32 * s).background(t[0]).clipShape(RoundedRectangle(cornerRadius: 6))
                    .overlay(RoundedRectangle(cornerRadius: 6).stroke(t[2], lineWidth: 1))
                )
                .padding(5)
                .background(RoundedRectangle(cornerRadius: 18).fill(LinearGradient(colors: Look.rims[look.dominoRim].colors, startPoint: .top, endPoint: .bottom)))
                .frame(width: 230, height: 130)
        case "trix":
            // التريكس: لوحة صفوف التركس مصغّرة بالشكل واللون المختار
            let g = "trix"
            let felt = Look.felts[Look.felts.indices.contains(look.gameFelt[g] ?? 0) ? (look.gameFelt[g] ?? 0) : 0].colors[1]
            let rim = Look.rims[Look.rims.indices.contains(look.gameRim[g] ?? 0) ? (look.gameRim[g] ?? 0) : 0].colors[1]
            let shape = Look.trixShape(oval: false, any: true)
            VStack(spacing: 6) {
                ForEach([5, 3, 7, 1], id: \.self) { n in
                    HStack(spacing: 2) {
                        ForEach(0..<n, id: \.self) { _ in
                            RoundedRectangle(cornerRadius: 3).fill(.white).overlay(RoundedRectangle(cornerRadius: 3).stroke(Look.cardEdges[look.edgeOf(g)].colors[0], lineWidth: 1)).frame(width: 14, height: 20)
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .frame(width: 230, height: 130)
            .background(shape.fill(felt))
            .overlay(shape.stroke(rim, lineWidth: 3))
        case let g where Look.wideLook.contains(g):
            // ٩٩ وسكوبا وفاركل: الطاولة المجسّمة بشكلها وحافتها ولونها
            let sh = Look.wideShape(g, any: true)
            ZStack {
                if g == "farkle" {
                    let d = Look.dice[Look.dice.indices.contains(look.farkleDice) ? look.farkleDice : 0].colors
                    HStack(spacing: 6) {
                        ForEach(0..<3, id: \.self) { _ in RoundedRectangle(cornerRadius: 6).fill(d[0]).overlay(Circle().fill(d[1]).frame(width: 6, height: 6)).frame(width: 26, height: 26) }
                    }
                } else {
                    RoundedRectangle(cornerRadius: 5).fill(.white).overlay(RoundedRectangle(cornerRadius: 5).stroke(Look.cardEdges[look.edgeOf(g)].colors[0], lineWidth: 2)).frame(width: 30, height: 42)
                }
            }
            .frame(width: 136, height: 126)
            .background(RadialGradient(colors: Look.feltColors(g, any: true), center: .center, startRadius: 0, endRadius: 90))
            .clipShape(sh)
            .padding(7)
            .background(sh.fill(LinearGradient(colors: Look.rimColors(g, any: true), startPoint: .top, endPoint: .bottom)))
            .compositingGroup()
            .shadow(color: .black.opacity(0.5), radius: 8, y: 6)
            .rotation3DEffect(.degrees(26), axis: (x: 1, y: 0, z: 0), perspective: 0.5)
        case "farkle":
            let felt = Look.felts[Look.felts.indices.contains(look.gameFelt["farkle"] ?? 0) ? (look.gameFelt["farkle"] ?? 0) : 0].colors[1]
            let rim = Look.rims[Look.rims.indices.contains(look.gameRim["farkle"] ?? 0) ? (look.gameRim["farkle"] ?? 0) : 0].colors[1]
            let d = Look.dice[Look.dice.indices.contains(look.farkleDice) ? look.farkleDice : 0].colors
            RoundedRectangle(cornerRadius: 65).fill(felt)
                .overlay(RoundedRectangle(cornerRadius: 65).stroke(rim, lineWidth: 3))
                .overlay(HStack(spacing: 8) {
                    ForEach(0..<3, id: \.self) { _ in RoundedRectangle(cornerRadius: 8).fill(d[0]).overlay(Circle().fill(d[1]).frame(width: 7, height: 7)).frame(width: 34, height: 34) }
                })
                .frame(width: 230, height: 130)
        case let g where Look.cardGames.contains(g):
            let felt = Look.felts[Look.felts.indices.contains(look.gameFelt[g] ?? 0) ? (look.gameFelt[g] ?? 0) : 0].colors[1]
            let rim = Look.rims[Look.rims.indices.contains(look.gameRim[g] ?? 0) ? (look.gameRim[g] ?? 0) : 0].colors[1]
            RoundedRectangle(cornerRadius: 65).fill(felt)
                .overlay(RoundedRectangle(cornerRadius: 65).stroke(rim, lineWidth: 3))
                .overlay(RoundedRectangle(cornerRadius: 5).fill(.white).overlay(RoundedRectangle(cornerRadius: 5).stroke(Look.cardEdges[look.edgeOf(g)].colors[0], lineWidth: 2)).frame(width: 30, height: 42))
                .frame(width: 230, height: 130)
        case "pool":
            // البلياردو: الطاولة المختارة، والعصا المختارة قدامها
            HStack(spacing: 14) {
                if let img = PoolArt.table(look.poolTableI) { Image(uiImage: img).resizable().aspectRatio(1200.0 / 2288.0, contentMode: .fit).frame(height: 154) }
                CueSwatch(color: look.poolCueI, shape: look.poolShapeI, width: 210, from: 0.45)
            }
        case "jackaroo":
            HStack(spacing: 18) {
                JkSwatch(c: Look.jkBoards[Look.jkBoards.indices.contains(look.jkBoard) ? look.jkBoard : 0].colors, size: 130)
                RoundedRectangle(cornerRadius: 6).fill(.white).overlay(RoundedRectangle(cornerRadius: 6).stroke(Look.cardEdges[look.edgeOf("jackaroo")].colors[0], lineWidth: 2)).frame(width: 44, height: 62)
            }
        default:
            let d = Look.dice[look.ludoDice].colors
            ZStack {
                RoundedRectangle(cornerRadius: 16).fill(d[0]).shadow(color: .black.opacity(0.5), radius: 8, y: 5)
                Circle().fill(d[1]).frame(width: 10, height: 10).offset(x: -18, y: -18)
                Circle().fill(d[1]).frame(width: 10, height: 10)
                Circle().fill(d[1]).frame(width: 10, height: 10).offset(x: 18, y: 18)
            }
            .frame(width: 70, height: 70)
        }
    }
}

/// صورة مصغرة للوحة الجاكارو: إطارها ووجهها وخانة محفورة
private struct JkSwatch: View {
    let c: [Color]
    let size: CGFloat
    var body: some View {
        ZStack {
            OctagonShape().fill(LinearGradient(colors: [c[2], c[3]], startPoint: .topLeading, endPoint: .bottomTrailing))
            OctagonShape().fill(LinearGradient(colors: [c[0], c[1]], startPoint: .topLeading, endPoint: .bottomTrailing)).padding(size * 0.07)
            HStack(spacing: size * 0.07) {
                ForEach(0..<3, id: \.self) { _ in Circle().fill(LinearGradient(colors: [c[4], c[5]], startPoint: .top, endPoint: .bottom)).frame(width: size * 0.15, height: size * 0.15) }
            }
        }
        .frame(width: size, height: size)
    }
}

/// صورة مصغرة لترتيب شاشة البلوت: الطاولة، وأوراقك، والأزرار
private struct LayoutSwatch: View {
    let under: Bool
    var body: some View {
        VStack(spacing: 2) {
            Ellipse().fill(Color(red: 0.11, green: 0.46, blue: 0.34)).frame(width: 26, height: 13)
            if !under { bar }
            HStack(spacing: -3) {
                ForEach(0..<4, id: \.self) { _ in
                    RoundedRectangle(cornerRadius: 1.5).fill(.white)
                        .overlay(RoundedRectangle(cornerRadius: 1.5).stroke(Color.black.opacity(0.35), lineWidth: 0.5))
                        .frame(width: 12, height: 17)
                }
            }
            if under { bar }
        }
        .frame(width: 46, height: 44)
        .background(RoundedRectangle(cornerRadius: 7).fill(Color.black.opacity(0.35)))
    }
    private var bar: some View { Capsule().fill(Pro.gold).frame(width: 30, height: 4) }
}
