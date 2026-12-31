import SwiftUI

/// خيار شكل: اسم يُقرأ، وألوانه
struct LookOption { let name: String; let colors: [Color] }

private func rgb(_ hex: UInt32) -> Color {
    Color(red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255, blue: Double(hex & 0xFF) / 255)
}

/// تخصيص الشكل (الباقة الاحترافية): يتحفظ في الجوال، ويطلع للمشترك بس — غيره يشوف الشكل العادي (الخيار الأول).
/// كل لعبة تقرأ ألوانها من هنا.
final class Look: ObservableObject {
    static let shared = Look()

    static let felts = [
        LookOption(name: "أخضر زمردي", colors: [rgb(0x1E6B4A), rgb(0x145036), rgb(0x0B241B)]),
        LookOption(name: "أزرق ليلي", colors: [rgb(0x3A68AC), rgb(0x1F3B66), rgb(0x0E1C33)]),
        LookOption(name: "عنابي", colors: [rgb(0xA52A3A), rgb(0x6A1420), rgb(0x3A0C13)]),
        LookOption(name: "بنفسجي", colors: [rgb(0x7A4FB0), rgb(0x4A2D70), rgb(0x2A1746)]),
        LookOption(name: "رمادي فحمي", colors: [rgb(0x4A525C), rgb(0x2B3036), rgb(0x15181C)]),
        LookOption(name: "رملي", colors: [rgb(0xD9C08A), rgb(0xB09460), rgb(0x8A6F3A)]),
        // فاتحة (تمشي مع الثيمات الفاتحة)
        LookOption(name: "لؤلؤي", colors: [rgb(0xD6EEDD), rgb(0xA9D3B6), rgb(0x7FB394)]),
        LookOption(name: "سماوي", colors: [rgb(0xD6EAF8), rgb(0xA9CDEB), rgb(0x7EAED8)]),
        LookOption(name: "وردي رملي", colors: [rgb(0xF6E6CF), rgb(0xE3C9A2), rgb(0xC9A97C)]),
        // مع مظهر التطبيق: الأبيض والليلي الذهبي
        LookOption(name: "أبيض", colors: [rgb(0xFFFFFF), rgb(0xEEF0F3), rgb(0xC9CED6)]),
        LookOption(name: "كحلي", colors: [rgb(0x3E5873), rgb(0x2E4256), rgb(0x18232E)]),
    ]
    static let shapes = ["دائرية", "مستطيلة", "ثمانية", "مربعة"]
    /// خلفية شاشة الطاولة (لكل لعبة لحالها، مستقلة عن لون الطاولة): [وسط، أطراف]. الأول = خلفية التطبيق نفسها
    static let bgs = [
        LookOption(name: "خلفية التطبيق", colors: []),
        LookOption(name: "أسود", colors: [rgb(0x1A1A1C), rgb(0x000000)]),
        LookOption(name: "ليلي", colors: [rgb(0x1E2C38), rgb(0x0A1016)]),
        LookOption(name: "كحلي", colors: [rgb(0x1C2A4A), rgb(0x070C18)]),
        LookOption(name: "بني", colors: [rgb(0x33261A), rgb(0x110B06)]),
        LookOption(name: "زيتي", colors: [rgb(0x223326), rgb(0x0A120C)]),
        LookOption(name: "عنابي", colors: [rgb(0x361820), rgb(0x120609)]),
    ]
    /// الألعاب اللي لها خلفية تتغير
    static let bgGames = ["baloot", "domino", "jackaroo", "ludo", "tarneeb", "trix", "konkan", "shayeb", "lono", "n99", "farkle", "scopa", "pool"]
    /// الطاولة المجسّمة للألعاب الجديدة (٩٩ وسكوبا وفاركل): شكلها
    static let wideLook = ["n99", "scopa", "farkle"]
    static let wideShapes = ["بيضاوية", "مستديرة", "ثمانية", "مربعة"]
    static let rims = [
        LookOption(name: "خشب", colors: [rgb(0x8A5A2B), rgb(0x5C3A1A), rgb(0x3B2410)]),
        LookOption(name: "ذهب", colors: [rgb(0xF1DDA0), rgb(0xD9B45A), rgb(0x8A6A22)]),
        LookOption(name: "رخام", colors: [rgb(0xF2F0EA), rgb(0xC8C4BA), rgb(0x8E8A80)]),
        LookOption(name: "أسود", colors: [rgb(0x3A3F46), rgb(0x22262B), rgb(0x0B0F14)]),
        LookOption(name: "خشب فاتح", colors: [rgb(0xEAD3A8), rgb(0xC9A26A), rgb(0x9C7440)]),
        LookOption(name: "سماوي", colors: [rgb(0xFFFFFF), rgb(0xC9D3DD), rgb(0x94A3B4)]),
        LookOption(name: "وردي ذهبي", colors: [rgb(0xF2C9B8), rgb(0xD59C88), rgb(0xA86E5C)]),
    ]
    static let cardEdges = [
        LookOption(name: "كلاسيكي", colors: [Color(white: 0.8)]),
        LookOption(name: "ذهبي", colors: [rgb(0xD9B45A)]),
        LookOption(name: "عنابي", colors: [rgb(0x7A1F2B)]),
        LookOption(name: "أزرق", colors: [rgb(0x2B4C7E)]),
    ]
    /// وجه الورق (البلوت)
    static let faces = ["كلاسيكي", "خط كبير", "ذهبي", "ليلي"]
    static let tiles = [
        LookOption(name: "عادي", colors: [rgb(0xFAF7EE), rgb(0x1A1A1A), rgb(0x9E9886)]),
        LookOption(name: "أسود بنقط ذهبية", colors: [rgb(0x2A2E33), rgb(0xF1DDA0), rgb(0x0B0F14)]),
        LookOption(name: "ذهبي", colors: [rgb(0xF1DDA0), rgb(0x2A1E05), rgb(0x8A6A22)]),
        LookOption(name: "أزرق", colors: [rgb(0x3A68AC), .white, rgb(0x1B3157)]),
    ]
    static let sizes: [(String, CGFloat)] = [("صغير", 0.85), ("وسط", 1), ("كبير", 1.15)]
    /// لوحة الجاكارو (الألوان بس، والشكل واحد): [اللوحة ٢، الإطار ٢، عمق الخانات ٢، الخطوط والأرقام]
    static let jkBoards = [
        LookOption(name: "خشب", colors: [rgb(0xEFC987), rgb(0xD9A55C), rgb(0x8A5A30), rgb(0x5A3517), rgb(0x3F240C), rgb(0x8A5A28), rgb(0x5A3517)]),
        LookOption(name: "زمردي", colors: [rgb(0x1F7A57), rgb(0x0F4A34), rgb(0x8A5A30), rgb(0x4A2D13), rgb(0x03140D), rgb(0x0D3A28), rgb(0xF1DDA0)]),
        LookOption(name: "ليلي وذهب", colors: [rgb(0x2A4673), rgb(0x162A4A), rgb(0xD9B45A), rgb(0x8A6A22), rgb(0x050B16), rgb(0x132544), rgb(0xF1DDA0)]),
        LookOption(name: "أسود وذهب", colors: [rgb(0x343438), rgb(0x1A1A1D), rgb(0xE4C48F), rgb(0x8A6232), rgb(0x000000), rgb(0x0E0E10), rgb(0xE4C48F)]),
        LookOption(name: "عنابي", colors: [rgb(0x8A2A38), rgb(0x4F121C), rgb(0xD9B45A), rgb(0x8A6A22), rgb(0x1E0509), rgb(0x45101A), rgb(0xF1DDA0)]),
        LookOption(name: "رمادي", colors: [rgb(0x66707C), rgb(0x3A414A), rgb(0x23272C), rgb(0x0B0F14), rgb(0x0C0E11), rgb(0x262B31), rgb(0xEEF1F5)]),
        LookOption(name: "لؤلؤي", colors: [rgb(0xFBF6EA), rgb(0xEFE3C8), rgb(0xD8B98A), rgb(0xA9824F), rgb(0xB9A27A), rgb(0xE2D3B3), rgb(0x6E5530)]),
        LookOption(name: "سماوي", colors: [rgb(0xF4F9FE), rgb(0xDDEBF7), rgb(0xC9D3DD), rgb(0x94A3B4), rgb(0x9DB4CC), rgb(0xD2E2F1), rgb(0x2A4A70)]),
        LookOption(name: "وردي رملي", colors: [rgb(0xFFF6F1), rgb(0xF6E0D6), rgb(0xF2C9B8), rgb(0xD59C88), rgb(0xC9A097), rgb(0xEBD1C6), rgb(0x7A3E4A)]),
    ]
    static let dice = [
        LookOption(name: "عادي", colors: [.white, Color(white: 0.1)]),
        LookOption(name: "ذهبي", colors: [rgb(0xF1DDA0), rgb(0x2A1E05)]),
        LookOption(name: "أسود", colors: [rgb(0x2A2E33), rgb(0xF1DDA0)]),
        LookOption(name: "ياقوتي", colors: [rgb(0xC8394B), .white]),
    ]

    private static func saved(_ k: String, _ d: Int = 0) -> Int { UserDefaults.standard.object(forKey: "look.\(k)") as? Int ?? d }
    private func save(_ k: String, _ v: Int) { UserDefaults.standard.set(v, forKey: "look.\(k)") }

    @Published var balootFelt = Look.saved("balootFelt") { didSet { save("balootFelt", balootFelt) } }
    /// شكل طاولة البلوت: المستطيلة الأساسية للكل. اللي اختار شكل ثاني قبل (غير الدائرية القديمة) يبقى على اختياره
    @Published var balootShape = Look.firstShape() { didSet { save("balootShape", balootShape) } }
    private static func firstShape() -> Int {
        let d = UserDefaults.standard
        if d.object(forKey: "look.balootShapeV2") != nil { return saved("balootShape") }
        let v = saved("balootShape") == 0 ? 1 : saved("balootShape")
        d.set(v, forKey: "look.balootShape"); d.set(1, forKey: "look.balootShapeV2")
        return v
    }
    @Published var balootRim = Look.saved("balootRim") { didSet { save("balootRim", balootRim) } }
    /// شكل أوراقك في البلوت: 0 صف واحد، 1 صفين (أربع قدام وأربع وراها طالع نصها، والأوراق أكبر)
    @Published var balootRows = Look.saved("balootRows") { didSet { save("balootRows", balootRows) } }
    static let handRows = ["صف واحد", "صفين"]
    @Published var cardEdge = Look.saved("cardEdge") { didSet { save("cardEdge", cardEdge) } }
    @Published var cardFace = Look.saved("cardFace") { didSet { save("cardFace", cardFace) } }
    @Published var dominoFelt = Look.saved("dominoFelt") { didSet { save("dominoFelt", dominoFelt) } }
    @Published var dominoRim = Look.saved("dominoRim") { didSet { save("dominoRim", dominoRim) } }
    @Published var dominoTile = Look.saved("dominoTile") { didSet { save("dominoTile", dominoTile) } }
    @Published var dominoSize = Look.saved("dominoSize", 1) { didSet { save("dominoSize", dominoSize) } }
    @Published var jkBoard = Look.saved("jkBoard") { didSet { save("jkBoard", jkBoard) } }
    @Published var ludoDice = Look.saved("ludoDice") { didSet { save("ludoDice", ludoDice) } }
    /// نرد فاركل (نفس ألوان نرد اللودو، واختياره لحاله)
    @Published var farkleDice = Look.saved("farkleDice") { didSet { save("farkleDice", farkleDice) } }
    /// البلياردو: لون الطاولة، ولون العصا، وشكلها
    @Published var poolTableI = Look.saved("poolTable") { didSet { save("poolTable", poolTableI) } }
    @Published var poolCueI = Look.saved("poolCue") { didSet { save("poolCue", poolCueI) } }
    @Published var poolShapeI = Look.saved("poolCueShape") { didSet { save("poolCueShape", poolShapeI) } }
    /// شكل طاولة التريكس (زواياها وإطارها بس، والمقاس نفسه): دائرية، ناعمة، مثمّنة، حادة
    @Published var trixShape = Look.saved("trixShape") { didSet { save("trixShape", trixShape) } }
    static let trixShapes = ["دائرية", "ناعمة", "مثمّنة", "حادة"]
    /// ألعاب الورق الأربع (طرنيب، تريكس، كنكان، شايب): لون طاولة كل لعبة وحافتها
    static let cardGames = ["tarneeb", "trix", "konkan", "shayeb", "lono", "n99", "farkle", "scopa"]
    /// الألعاب اللي لها وجه ورق وإطار لحالها
    static let faceGames = cardGames + ["jackaroo"]
    @Published var gameFelt: [String: Int] = Dictionary(uniqueKeysWithValues: Look.cardGames.map { ($0, Look.saved("\($0)Felt")) }) {
        didSet { gameFelt.forEach { save("\($0.key)Felt", $0.value) } }
    }
    /// وجه الورق وإطاره لكل لعبة ورق لحالها (البلوت: cardFace/cardEdge). أول مرة: نفس اختيار البلوت
    @Published var gameFace: [String: Int] = Dictionary(uniqueKeysWithValues: Look.faceGames.map { ($0, Look.saved("\($0)Face", Look.saved("cardFace"))) }) {
        didSet { gameFace.forEach { save("\($0.key)Face", $0.value) } }
    }
    @Published var gameEdge: [String: Int] = Dictionary(uniqueKeysWithValues: Look.faceGames.map { ($0, Look.saved("\($0)Edge", Look.saved("cardEdge"))) }) {
        didSet { gameEdge.forEach { save("\($0.key)Edge", $0.value) } }
    }
    func faceOf(_ g: String) -> Int { g == "baloot" ? cardFace : gameFace[g] ?? cardFace }
    func edgeOf(_ g: String) -> Int { g == "baloot" ? cardEdge : gameEdge[g] ?? cardEdge }
    func setFace(_ g: String, _ i: Int) { if g == "baloot" { cardFace = i } else { gameFace[g] = i } }
    func setEdge(_ g: String, _ i: Int) { if g == "baloot" { cardEdge = i } else { gameEdge[g] = i } }
    /// اللعبة اللي على الطاولة الحين (الطاولة تحدده): ورقها يتبع اختيارها
    static var current = "baloot"
    @Published var gameRim: [String: Int] = Dictionary(uniqueKeysWithValues: Look.cardGames.map { ($0, Look.saved("\($0)Rim")) }) {
        didSet { gameRim.forEach { save("\($0.key)Rim", $0.value) } }
    }

    @Published var gameBg: [String: Int] = Dictionary(uniqueKeysWithValues: Look.bgGames.map { ($0, Look.saved("\($0)Bg")) }) {
        didSet { gameBg.forEach { save("\($0.key)Bg", $0.value) } }
    }
    @Published var gameShape: [String: Int] = Dictionary(uniqueKeysWithValues: Look.wideLook.map { ($0, Look.saved("\($0)Shape")) }) {
        didSet { gameShape.forEach { save("\($0.key)Shape", $0.value) } }
    }

    /// المشترك يشوف اختياره، وغيره الشكل العادي
    /// يتحدث من ملف اللاعب (Session) كل ما تغيّر
    static var pro = false
    private static func pick(_ list: [LookOption], _ i: Int) -> [Color] { (pro ? (list.indices.contains(i) ? list[i] : list[0]) : list[freeIdx(list)]).colors }
    /// غير المشترك: طاولات متوافقة مع مظهر التطبيق (أبيض: طاولة فاتحة، ليلي ذهبي: كحلي وذهب)
    private static func freeIdx(_ list: [LookOption]) -> Int {
        let f = UiTheme.shared.free
        guard f > 0, let first = list.first?.name else { return 0 }
        let name: String
        if first == felts[0].name { name = f == 1 ? "أبيض" : "كحلي" }
        else if list.map(\.name) == rims.map(\.name) { name = "ذهب" }
        else if list.map(\.name) == jkBoards.map(\.name) { name = f == 1 ? "لؤلؤي" : "ليلي وذهب" }
        else { return 0 }
        return list.firstIndex { $0.name == name } ?? 0
    }

    static var felt: [Color] { pick(felts, shared.balootFelt) }
    static var shape: Int { pro ? shared.balootShape : 1 }
    static var rim: [Color] { pick(rims, shared.balootRim) }
    static var edge: Color { pick(cardEdges, shared.edgeOf(current))[0] }
    /// إطار مختار (غير الكلاسيكي): يطلع أعرض
    static var edgeOn: Bool { pro && shared.edgeOf(current) > 0 }
    static var face: Int { pro && faces.indices.contains(shared.faceOf(current)) ? shared.faceOf(current) : 0 }
    static var dFelt: [Color] { pick(felts, shared.dominoFelt) }
    static var dRim: [Color] { pick(rims, shared.dominoRim) }
    static var tile: [Color] { pick(tiles, shared.dominoTile) }
    static var tileScale: CGFloat { pro && sizes.indices.contains(shared.dominoSize) ? sizes[shared.dominoSize].1 : 1 }
    static var jk: [Color] { pick(jkBoards, shared.jkBoard) }
    static var diceColors: [Color] { pick(dice, shared.ludoDice) }
    static var farkleDiceColors: [Color] { pick(dice, shared.farkleDice) }
    static var poolTable: Int { pro && PoolArt.tables.indices.contains(shared.poolTableI) ? shared.poolTableI : 0 }
    static var poolCue: Int { pro && PoolArt.cues.indices.contains(shared.poolCueI) ? shared.poolCueI : 0 }
    static var poolCueShape: Int { pro && PoolArt.shapes.indices.contains(shared.poolShapeI) ? shared.poolShapeI : 0 }
    /// طاولة لعبة ورق: لونها (وسطها) وحافتها
    static func cardsFelt(_ game: String) -> Color { pick(felts, shared.gameFelt[game] ?? 0)[1] }
    static func cardsRim(_ game: String) -> Color { pick(rims, shared.gameRim[game] ?? 0)[1] }

    /// خلفية شاشة الطاولة: nil = خلفية التطبيق. any: للمعاينة
    static func bgColors(_ game: String, any: Bool = false) -> [Color]? {
        let i = shared.gameBg[game] ?? 0
        let c = any ? (bgs.indices.contains(i) ? bgs[i] : bgs[0]).colors : pick(bgs, i)
        return c.isEmpty ? nil : c
    }
    /// ألوان الطاولة المجسّمة كاملة (المفرش والحافة)
    static func feltColors(_ game: String, any: Bool = false) -> [Color] {
        let i = shared.gameFelt[game] ?? 0
        return any ? (felts.indices.contains(i) ? felts[i] : felts[0]).colors : pick(felts, i)
    }
    static func rimColors(_ game: String, any: Bool = false) -> [Color] {
        let i = shared.gameRim[game] ?? 0
        return any ? (rims.indices.contains(i) ? rims[i] : rims[0]).colors : pick(rims, i)
    }
    /// شكل الطاولة المجسّمة (٩٩ وسكوبا وفاركل)
    static func wideShape(_ game: String, any: Bool = false) -> AnyShape {
        wideShapeOf(any || pro ? shared.gameShape[game] ?? 0 : 0)
    }
    static func wideShapeOf(_ i: Int) -> AnyShape {
        switch i {
        case 1: return AnyShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
        case 2: return AnyShape(CutCornerShape(cut: 24))
        case 3: return AnyShape(RoundedRectangle(cornerRadius: 8))
        default: return AnyShape(RoundedRectangle(cornerRadius: 120, style: .continuous))
        }
    }

    /// شكل طاولة التريكس: يتغير شكل الزوايا بس، والمقاس والمسافات داخلها نفسها (الأوراق ما تتغطى ولا تنقص).
    /// oval: طاولة عقود الأكلات (الأصلية بحواف دائرية كبيرة)، وإلا لوحة صفوف التركس. any: للمعاينة (حتى لغير المشترك)
    static func trixShape(oval: Bool, any: Bool = false) -> AnyShape {
        switch any || pro ? shared.trixShape : 0 {
        case 1: return AnyShape(RoundedRectangle(cornerRadius: 12))
        case 2: return AnyShape(CutCornerShape(cut: 10))
        case 3: return AnyShape(RoundedRectangle(cornerRadius: 4))
        default: return AnyShape(RoundedRectangle(cornerRadius: oval ? 70 : 22))
        }
    }

    /// شكل طاولة البلوت
    static func tableShape(_ i: Int) -> AnyShape {
        switch i {
        case 1: return AnyShape(RoundedRectangle(cornerRadius: 40, style: .continuous))
        case 2: return AnyShape(OctagonShape())
        case 3: return AnyShape(RoundedRectangle(cornerRadius: 10))
        default: return AnyShape(Circle())
        }
    }
}

struct OctagonShape: Shape {
    func path(in r: CGRect) -> Path {
        let c = min(r.width, r.height) * 0.29
        var p = Path()
        p.move(to: CGPoint(x: r.minX + c, y: r.minY)); p.addLine(to: CGPoint(x: r.maxX - c, y: r.minY))
        p.addLine(to: CGPoint(x: r.maxX, y: r.minY + c)); p.addLine(to: CGPoint(x: r.maxX, y: r.maxY - c))
        p.addLine(to: CGPoint(x: r.maxX - c, y: r.maxY)); p.addLine(to: CGPoint(x: r.minX + c, y: r.maxY))
        p.addLine(to: CGPoint(x: r.minX, y: r.maxY - c)); p.addLine(to: CGPoint(x: r.minX, y: r.minY + c))
        p.closeSubpath()
        return p
    }
}

/// زوايا مقصوصة بمسافة ثابتة (طاولة التريكس المثمّنة: القص صغير فما يوصل للأوراق والكتابة)
struct CutCornerShape: Shape {
    var cut: CGFloat
    func path(in r: CGRect) -> Path {
        let c = min(cut, r.width / 2, r.height / 2)
        var p = Path()
        p.move(to: CGPoint(x: r.minX + c, y: r.minY)); p.addLine(to: CGPoint(x: r.maxX - c, y: r.minY))
        p.addLine(to: CGPoint(x: r.maxX, y: r.minY + c)); p.addLine(to: CGPoint(x: r.maxX, y: r.maxY - c))
        p.addLine(to: CGPoint(x: r.maxX - c, y: r.maxY)); p.addLine(to: CGPoint(x: r.minX + c, y: r.maxY))
        p.addLine(to: CGPoint(x: r.minX, y: r.maxY - c)); p.addLine(to: CGPoint(x: r.minX, y: r.minY + c))
        p.closeSubpath()
        return p
    }
}
