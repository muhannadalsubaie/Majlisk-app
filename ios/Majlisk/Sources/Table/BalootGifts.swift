import SwiftUI
import UIKit

/// هدايا البلوت: الملصقات (على صورة لاعب طول الصكة، بعملتين) والنار (ترمي الورقة بقوة وتهتز الطاولة، بـ٣٠ عملة)
enum Stickers {
    static let ids = ["donkey", "camel", "cow", "sheep", "goat", "chicken", "turkey", "duck", "owl", "monkey",
                      "turtle", "snail", "frog", "penguin", "zebra", "hippo", "bear", "mouse", "fly", "cockroach",
                      "clown", "bottle", "sleepy", "whiteflag", "coffee", "teapot", "egg", "tomato", "zero", "trash"]
    static let names: [String: String] = [
        "donkey": "حمار", "camel": "جمل", "cow": "بقرة", "sheep": "خروف", "goat": "تيس", "chicken": "دجاجة", "turkey": "ديك رومي",
        "duck": "بطة", "owl": "بومة", "monkey": "قرد", "turtle": "سلحفاة", "snail": "حلزون", "frog": "ضفدع", "penguin": "بطريق",
        "zebra": "حمار وحشي", "hippo": "فرس النهر", "bear": "دب", "mouse": "فأر", "fly": "ذبانة", "cockroach": "صرصور",
        "clown": "مهرج", "bottle": "رضّاعة", "sleepy": "نايم", "whiteflag": "ورقة بيضاء", "coffee": "قهوة", "teapot": "بريق شاي",
        "egg": "بيض فاسد", "tomato": "طماطم", "zero": "صفر", "trash": "قمامة",
    ]
    static let price = 2
    static let firePrice = 30
    private static var cache: [String: UIImage] = [:]
    static func image(_ id: String) -> UIImage? {
        if let i = cache[id] { return i }
        guard let url = Bundle.main.url(forResource: id, withExtension: "png", subdirectory: "Media/stickers"),
              let i = UIImage(contentsOfFile: url.path) else { return nil }
        cache[id] = i
        return i
    }
}

/// حالة النار (مشتعلة قبل ما تختار الورقة) والاهتزاز
final class BalootFx: ObservableObject {
    static let shared = BalootFx()
    /// ضغطت النار وما لعبت ورقة للحين
    @Published var fireArmed = false
    /// يزيد مع كل نار: الطاولة تهتز نص ثانية
    @Published var shakeNo = 0
    /// لعبت ورقتك بالنار: أول ورقة لك تطلع على الطاولة صوتها صفقة
    var mineSlam = false
    /// آخر رقم نار سمعناه من الخادم
    var lastSlam: Int?
}

/// صورة الملصق داخل دائرة صورة اللاعب
struct StickerCircle: View {
    let id: String
    let size: CGFloat
    var body: some View {
        ZStack {
            Circle().fill(Color.white)
            if let img = Stickers.image(id) { Image(uiImage: img).resizable().scaledToFit().padding(size * 0.1) }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// اهتزاز الطاولة كلها (نص ثانية) لما أحد يرمي ورقة بالنار: progress من ٠ لـ١، يتذبذب ويخف لين يوقف
struct ShakeEffect: GeometryEffect {
    var amount: CGFloat = 14
    var progress: CGFloat
    var animatableData: CGFloat { get { progress } set { progress = newValue } }
    func effectValue(size: CGSize) -> ProjectionTransform {
        // اهتزاز حقيقي: ضربة قوية أول، وبعدها يتذبذب ويهدأ بنعومة (بلا قفزات)
        let p = min(max(progress, 0), 1)
        guard p < 1 else { return ProjectionTransform(.identity) }
        let t = p * 0.65
        let k = exp(-5.5 * p) * sin(min(1, p * 14) * .pi / 2)
        let x = 20 * k * sin(t * 2 * .pi * 11)
        let y = 11 * k * sin(t * 2 * .pi * 13 + 1.3)
        let r = 1.6 * .pi / 180 * k * sin(t * 2 * .pi * 9 + 0.7)
        let c = CGAffineTransform(translationX: size.width / 2, y: size.height / 2).rotated(by: r).translatedBy(x: -size.width / 2, y: -size.height / 2)
        return ProjectionTransform(c.concatenating(CGAffineTransform(translationX: x, y: y)))
    }
}

/// نافذة «إرسال هدية»: أسماء اللاعبين الثلاثة (تختار واحد)، والضغط على الملصق يرسله على طول
struct GiftSheet: View {
    let v: TableView
    @ObservedObject var conn: TableConnection
    @Binding var open: Bool
    @State private var target: Int?
    var body: some View {
        let me = v.mySeat ?? 0
        let others = [(me + 1) % 4, (me + 2) % 4, (me + 3) % 4]
        VStack(spacing: 12) {
            HStack {
                Text(trSpoken("إرسال هدية")).font(.system(size: fs(18), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
                Spacer()
                Button { open = false } label: { Text(trSpoken("إغلاق")).font(.system(size: fs(15), weight: .bold)) }.foregroundColor(Palette.text)
            }
            HStack(spacing: 8) {
                ForEach(others, id: \.self) { s in
                    let name = v.seat(s)?.username ?? "مقعد \(s + 1)"
                    Button { target = s } label: {
                        Text(trSpoken(name)).font(.system(size: fs(14), weight: .bold)).lineLimit(1).minimumScaleFactor(0.6)
                            .frame(maxWidth: .infinity, minHeight: 40)
                            .background(RoundedRectangle(cornerRadius: 10).fill(target == s ? Palette.green700 : Palette.green800))
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(target == s ? Palette.gold : Palette.gold.opacity(0.3), lineWidth: target == s ? 2 : 1))
                    }
                    .foregroundColor(Palette.text)
                    .accessibilityLabel(spokenText(name))
                    .accessibilityAddTraits(target == s ? .isSelected : [])
                }
            }
            ScrollView {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 5), spacing: 8) {
                    ForEach(Stickers.ids, id: \.self) { id in
                        let name = Stickers.names[id] ?? id
                        Button { send(id) } label: {
                            VStack(spacing: 2) {
                                if let img = Stickers.image(id) { Image(uiImage: img).resizable().scaledToFit().frame(height: 40) }
                                Text(trSpoken(name)).font(.system(size: fs(10))).foregroundColor(Palette.textDim).lineLimit(1).minimumScaleFactor(0.6)
                            }
                            .frame(maxWidth: .infinity).padding(.vertical, 6)
                            .background(RoundedRectangle(cornerRadius: 10).fill(Palette.green800))
                        }
                        // قارئ الشاشة: الاسم بس مرة وحدة (مو الصورة والكلمة)
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(spokenText(name))
                        .accessibilityAddTraits(.isButton)
                    }
                }
            }
            Text(trSpoken("اختر الاسم، والملصق ينرسل أول ما تضغطه — بعملتين")).font(.system(size: fs(12))).foregroundColor(Palette.textDim)
        }
        .padding(16)
        .background(Palette.green900.ignoresSafeArea())
    }
    private func send(_ id: String) {
        guard let t = target else { Announcer.announceNow("اختر الاسم أول"); return }
        if let c = Session.shared.profile?.coins, Session.shared.profile?.unlimited != true, c < Stickers.price { Announcer.announceNow("رصيدك من العملات لا يكفي"); return }
        conn.send(["type": "gift", "seat": t, "id": id])
        open = false
    }
}

/// نقاط البلوت فوق بين الأزرار: مربع بإطار ذهبي فيه «لنا» و«لهم» وأرقامها، وتحتها 152
struct BalootTopScore: View {
    let v: TableView
    let g: GameView
    var body: some View {
        let me = v.mySeat ?? 0
        let team = teamOf(me)
        let name = { (i: Int) in v.seat(i % 4)?.username ?? "" }
        let usL = v.mySeat == nil ? "\(name(0)) و\(name(2))" : "لنا"
        let themL = v.mySeat == nil ? "\(name(1)) و\(name(3))" : "لهم"
        let us = g.scores[safe: team] ?? 0, them = g.scores[safe: 1 - team] ?? 0
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                col(usL, us, roundPlus(g, team))
                col(themL, them, roundPlus(g, 1 - team))
            }
            Spacer(minLength: 0)
            Text("152").font(.system(size: fsT(9), weight: .bold)).foregroundColor(Palette.textDim)
        }
        .padding(.horizontal, 8).padding(.vertical, 3)
        .frame(minWidth: 132, maxWidth: 200).frame(height: 56)
        .background(RoundedRectangle(cornerRadius: 12).fill(Color.black.opacity(0.25)))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.gold.opacity(0.8), lineWidth: 1.5))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spokenText("النقاط: \(usL) \(us)، \(themL) \(them). الفوز عند 152"))
    }
    private func col(_ label: String, _ value: Int, _ plus: Int?) -> some View {
        VStack(spacing: 0) {
            Text(trSpoken(label)).font(.system(size: fsT(10), weight: .semibold)).foregroundColor(Palette.textDim).lineLimit(1).minimumScaleFactor(0.5)
            HStack(spacing: 3) {
                Text("\(value)").font(.system(size: fsT(16), weight: .bold)).foregroundColor(Palette.gold).lineLimit(1).minimumScaleFactor(0.6)
                if let plus { Text("\u{200E}+\(plus)").font(.system(size: fsT(10), weight: .bold)).foregroundColor(Color(red: 0.5, green: 0.88, blue: 0.63)).lineLimit(1) }
            }
            .frame(maxWidth: .infinity).frame(height: 24)
            .background(Capsule().fill(Color(red: 0.043, green: 0.024, blue: 0.024).opacity(0.8)))
        }
        .frame(maxWidth: .infinity)
    }
}
