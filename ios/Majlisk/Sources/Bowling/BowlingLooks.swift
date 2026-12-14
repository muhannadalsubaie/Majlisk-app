import Foundation

/// مظهر البولينج (من «المظهر» في التطبيق): قاعتك وكورتك. يتحفظ في جوالك.
/// name: اسم قصير يطلع على الشاشة. desc: وصف كامل للون والتفاصيل يقراه VoiceOver.
enum BowlingLooks {
    struct Item: Identifiable { let id: String; let name: String; let desc: String; let image: String }

    static let halls: [Item] = [
        .init(id: "dark", name: "ذهبي", desc: "قاعة داكنة بإضاءة ذهبية دافئة، مسارات خشب بني غامق بحواف سوداء، وشعار مجلسك يضوي ذهبي فوق الدبابيس", image: "bowling_hall_dark"),
        .init(id: "violet", name: "بنفسجي", desc: "قاعة بإضاءة نيون بنفسجية، مسارات خشب فاتح بحواف بنفسجية غامقة، وشعار مجلسك يضوي أبيض", image: "bowling_hall_violet"),
        .init(id: "desert", name: "صحراوي", desc: "قاعة بألوان الرمل، مسارات صفراء ذهبية زاهية بحواف بنية غامقة، وإضاءة ذهبية قوية", image: "bowling_hall_desert"),
        .init(id: "royal", name: "الذهبي الملكي", desc: "قاعة ملكية بجدران كحلية ونقوش ذهبية، مسارات خشب بني غامق لامع، وشعار مجلسك يضوي ذهبي", image: "bowling_hall_royal"),
        .init(id: "midnight", name: "الأسود الليلي", desc: "قاعة سوداء هادية بإضاءة مركزة على الدبابيس، مسارات سوداء لامعة بحواف فضية، وشعار مجلسك يضوي عاجي دافئ", image: "bowling_hall_midnight"),
        .init(id: "ivory", name: "العاجي الفاتح", desc: "قاعة فاتحة بجدران كريمية وإضاءة نهارية، مسارات خشب فاتح بحواف برونزية، وشعار مجلسك ذهبي", image: "bowling_hall_ivory"),
    ]

    // نفس ترتيب كور كريم (bowling/core Theme.cpp)
    static let balls: [Item] = [
        .init(id: "black_gold_marble", name: "أسود ذهبي", desc: "كورة سوداء لامعة فيها عروق ذهبية متموجة مثل الرخام", image: "bowling_ball_black_gold_marble"),
        .init(id: "royal_galaxy", name: "مجرة ملكية", desc: "كورة بنفسجي غامق مع كحلي، فيها سحب وردية خفيفة ونقاط لامعة مثل النجوم", image: "bowling_ball_royal_galaxy"),
        .init(id: "gold_stripes", name: "خطوط ذهبية", desc: "كورة صفراء ذهبية بخطوط عرضية فاتحة وغامقة", image: "bowling_ball_gold_stripes"),
        .init(id: "emerald_crown", name: "تاج زمرد", desc: "كورة خضراء زمردية غامقة، عليها شبكة خطوط ذهبية متقاطعة ونقوش تيجان ذهبية صغيرة", image: "bowling_ball_emerald_crown"),
        .init(id: "violet_marble", name: "رخام بنفسجي", desc: "كورة بنفسجية غامقة فيها عروق بنفسجية فاتحة متموجة مثل الرخام", image: "bowling_ball_violet_marble"),
        .init(id: "violet_galaxy", name: "مجرة بنفسجية", desc: "كورة بنفسجية فاتحة ووردية لامعة مثل السديم، فيها نقاط مضيئة", image: "bowling_ball_violet_galaxy"),
        .init(id: "violet_stripes", name: "خطوط بنفسجية", desc: "كورة بنفسجية ووردية بخطوط عرضية فاتحة", image: "bowling_ball_violet_stripes"),
        .init(id: "violet_crown", name: "تاج بنفسجي", desc: "كورة بنفسجية عليها شبكة خطوط فضية متقاطعة ونقوش تيجان فضية صغيرة", image: "bowling_ball_violet_crown"),
        .init(id: "teal_marble", name: "رخام بحري", desc: "كورة زرقاء بحرية فيها عروق فيروزية فاتحة مثل الموج", image: "bowling_ball_teal_marble"),
        .init(id: "ocean_galaxy", name: "مجرة المحيط", desc: "كورة زرقاء متدرجة من الغامق للفاتح، فيها نقاط لامعة مثل النجوم", image: "bowling_ball_ocean_galaxy"),
        .init(id: "turquoise_stripes", name: "خطوط فيروزية", desc: "كورة فيروزية فاتحة بخطوط عرضية بيضاء وغامقة", image: "bowling_ball_turquoise_stripes"),
        .init(id: "teal_crown", name: "تاج بحري", desc: "كورة فيروزية مخضرة عليها شبكة خطوط فضية متقاطعة ونقوش تيجان فضية صغيرة", image: "bowling_ball_teal_crown"),
        .init(id: "bronze_marble", name: "رخام برونزي", desc: "كورة برتقالية برونزية فيها عروق ذهبية فاتحة خفيفة", image: "bowling_ball_bronze_marble"),
        .init(id: "desert_galaxy", name: "مجرة الصحراء", desc: "كورة برتقالية نارية متدرجة مثل غبار المجرة، فيها نقاط لامعة صغيرة", image: "bowling_ball_desert_galaxy"),
        .init(id: "sand_stripes", name: "خطوط رملية", desc: "كورة ذهبية بلون الرمل بخطوط عرضية بيضاء رفيعة", image: "bowling_ball_sand_stripes"),
        .init(id: "bronze_crown", name: "تاج برونزي", desc: "كورة برونزية برتقالية عليها شبكة خطوط فضية متقاطعة ونقوش تيجان صغيرة", image: "bowling_ball_bronze_crown"),
    ]

    private static let d = UserDefaults.standard
    static var ball: String {
        get { d.string(forKey: "bowling.ball") ?? balls[0].id }
        set { d.set(newValue, forKey: "bowling.ball") }
    }
    static var hall: String {
        get { d.string(forKey: "bowling.theme") ?? halls[0].id }
        set { d.set(newValue, forKey: "bowling.theme") }
    }

    /// كور البوتات وأخوياك على نفس الجوال: مختلفة عن كورتك وعن بعض
    static func ballsFor(_ n: Int) -> [String] {
        let mine = ball
        let others = balls.map(\.id).filter { $0 != mine }
        return (0..<n).map { $0 == 0 ? mine : others[($0 * 5) % others.count] }
    }
}
