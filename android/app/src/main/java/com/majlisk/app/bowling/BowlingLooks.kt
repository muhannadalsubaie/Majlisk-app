package com.majlisk.app.bowling

import android.content.Context
import com.majlisk.app.R

/**
 * مظهر البولينج (من «المظهر» في التطبيق): قاعتك وكورتك. يتحفظ في جوالك.
 * القاعة تطلع لك وقت اللعب لحالك أو على نفس الجوال، وفي الأونلاين قاعة صاحب الغرفة،
 * والكورة كورتك أنت في كل مباراة (والباقين يشوفونها).
 */
object BowlingLooks {
    /** name: اسم قصير يطلع على الشاشة. desc: وصف كامل للون والتفاصيل يقراه قارئ الشاشة */
    data class Item(val id: String, val name: String, val desc: String, val image: Int)

    val HALLS = listOf(
        Item("dark", "ذهبي", "قاعة داكنة بإضاءة ذهبية دافئة، مسارات خشب بني غامق بحواف سوداء، وشعار مجلسك يضوي ذهبي فوق الدبابيس", R.drawable.bowling_hall_dark),
        Item("violet", "بنفسجي", "قاعة بإضاءة نيون بنفسجية، مسارات خشب فاتح بحواف بنفسجية غامقة، وشعار مجلسك يضوي أبيض", R.drawable.bowling_hall_violet),
        Item("desert", "صحراوي", "قاعة بألوان الرمل، مسارات صفراء ذهبية زاهية بحواف بنية غامقة، وإضاءة ذهبية قوية", R.drawable.bowling_hall_desert),
        Item("royal", "الذهبي الملكي", "قاعة ملكية بجدران كحلية ونقوش ذهبية، مسارات خشب بني غامق لامع، وشعار مجلسك يضوي ذهبي", R.drawable.bowling_hall_royal),
        Item("midnight", "الأسود الليلي", "قاعة سوداء هادية بإضاءة مركزة على الدبابيس، مسارات سوداء لامعة بحواف فضية، وشعار مجلسك يضوي عاجي دافئ", R.drawable.bowling_hall_midnight),
        Item("ivory", "العاجي الفاتح", "قاعة فاتحة بجدران كريمية وإضاءة نهارية، مسارات خشب فاتح بحواف برونزية، وشعار مجلسك ذهبي", R.drawable.bowling_hall_ivory),
    )

    // نفس ترتيب كور كريم (bowling/core Theme.cpp)
    val BALLS = listOf(
        Item("black_gold_marble", "أسود ذهبي", "كورة سوداء لامعة فيها عروق ذهبية متموجة مثل الرخام", R.drawable.bowling_ball_black_gold_marble),
        Item("royal_galaxy", "مجرة ملكية", "كورة بنفسجي غامق مع كحلي، فيها سحب وردية خفيفة ونقاط لامعة مثل النجوم", R.drawable.bowling_ball_royal_galaxy),
        Item("gold_stripes", "خطوط ذهبية", "كورة صفراء ذهبية بخطوط عرضية فاتحة وغامقة", R.drawable.bowling_ball_gold_stripes),
        Item("emerald_crown", "تاج زمرد", "كورة خضراء زمردية غامقة، عليها شبكة خطوط ذهبية متقاطعة ونقوش تيجان ذهبية صغيرة", R.drawable.bowling_ball_emerald_crown),
        Item("violet_marble", "رخام بنفسجي", "كورة بنفسجية غامقة فيها عروق بنفسجية فاتحة متموجة مثل الرخام", R.drawable.bowling_ball_violet_marble),
        Item("violet_galaxy", "مجرة بنفسجية", "كورة بنفسجية فاتحة ووردية لامعة مثل السديم، فيها نقاط مضيئة", R.drawable.bowling_ball_violet_galaxy),
        Item("violet_stripes", "خطوط بنفسجية", "كورة بنفسجية ووردية بخطوط عرضية فاتحة", R.drawable.bowling_ball_violet_stripes),
        Item("violet_crown", "تاج بنفسجي", "كورة بنفسجية عليها شبكة خطوط فضية متقاطعة ونقوش تيجان فضية صغيرة", R.drawable.bowling_ball_violet_crown),
        Item("teal_marble", "رخام بحري", "كورة زرقاء بحرية فيها عروق فيروزية فاتحة مثل الموج", R.drawable.bowling_ball_teal_marble),
        Item("ocean_galaxy", "مجرة المحيط", "كورة زرقاء متدرجة من الغامق للفاتح، فيها نقاط لامعة مثل النجوم", R.drawable.bowling_ball_ocean_galaxy),
        Item("turquoise_stripes", "خطوط فيروزية", "كورة فيروزية فاتحة بخطوط عرضية بيضاء وغامقة", R.drawable.bowling_ball_turquoise_stripes),
        Item("teal_crown", "تاج بحري", "كورة فيروزية مخضرة عليها شبكة خطوط فضية متقاطعة ونقوش تيجان فضية صغيرة", R.drawable.bowling_ball_teal_crown),
        Item("bronze_marble", "رخام برونزي", "كورة برتقالية برونزية فيها عروق ذهبية فاتحة خفيفة", R.drawable.bowling_ball_bronze_marble),
        Item("desert_galaxy", "مجرة الصحراء", "كورة برتقالية نارية متدرجة مثل غبار المجرة، فيها نقاط لامعة صغيرة", R.drawable.bowling_ball_desert_galaxy),
        Item("sand_stripes", "خطوط رملية", "كورة ذهبية بلون الرمل بخطوط عرضية بيضاء رفيعة", R.drawable.bowling_ball_sand_stripes),
        Item("bronze_crown", "تاج برونزي", "كورة برونزية برتقالية عليها شبكة خطوط فضية متقاطعة ونقوش تيجان صغيرة", R.drawable.bowling_ball_bronze_crown),
    )

    private fun sp(c: Context) = c.getSharedPreferences("bowling", Context.MODE_PRIVATE)
    fun ball(c: Context): String = sp(c).getString("ball", BALLS[0].id) ?: BALLS[0].id
    fun hall(c: Context): String = sp(c).getString("theme", HALLS[0].id) ?: HALLS[0].id
    fun setBall(c: Context, id: String) = sp(c).edit().putString("ball", id).apply()
    fun setHall(c: Context, id: String) {
        sp(c).edit().putString("theme", id).apply()
        // وأنت في طاولة بولينج: صالتك الجديدة تتجهز على طول
        if (BowlingNav.conn != null) BowlingPreload.ensure(c, emptyList())
    }

    /** كور البوتات وأخوياك على نفس الجوال: مختلفة عن كورتك وعن بعض */
    fun ballsFor(c: Context, n: Int): List<String> {
        val mine = ball(c)
        val others = BALLS.map { it.id }.filter { it != mine }
        return List(n) { i -> if (i == 0) mine else others[(i * 5) % others.size] }
    }
}
