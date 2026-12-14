package com.majlisk.app.bowling

import android.view.Surface

/** واجهة محرك البولينج (C++: Filament + Jolt + منطق كريم) — bowling/engine/include/bowling_engine.h */
object BowlingNative {
    @Volatile private var loaded = false

    /** يحمّل المكتبة أول مرة تنفتح اللعبة بس (ما تثقل فتح التطبيق) */
    fun load(): Boolean {
        if (loaded) return true
        return try {
            System.loadLibrary("majlisk_bowling"); loaded = true; true
        } catch (t: Throwable) {
            android.util.Log.e("bowling", "native library failed to load", t); false
        }
    }

    @JvmStatic external fun create(scene: String, theme: String, names: String, bots: String, local: Int, passAndPlay: Boolean,
                                   lang: String, quality: Int, backend: Int, accessible: Boolean,
                                   online: Boolean, skins: String, ballsDir: String): Long
    @JvmStatic external fun createWithHall(scene: String, theme: String, names: String, bots: String, local: Int, passAndPlay: Boolean,
                                   lang: String, quality: Int, backend: Int, accessible: Boolean,
                                   online: Boolean, skins: String, ballsDir: String, hall: Long): Long
    @JvmStatic external fun hallPreload(scene: String, theme: String, quality: Int, backend: Int, ballsDir: String, skins: String): Long
    @JvmStatic external fun hallStep(h: Long): Boolean
    @JvmStatic external fun hallDestroy(h: Long)
    @JvmStatic external fun destroy(h: Long)
    @JvmStatic external fun setSurface(h: Long, surface: Surface?, w: Int, hh: Int): Boolean
    @JvmStatic external fun resize(h: Long, w: Int, hh: Int)
    @JvmStatic external fun frame(h: Long, dt: Double): Int
    @JvmStatic external fun ready(h: Long): Boolean
    @JvmStatic external fun touch(h: Long, action: Int, x: Float, y: Float, t: Double)
    @JvmStatic external fun tilt(h: Long, roll: Float, pitch: Float, dt: Float)
    @JvmStatic external fun calibrate(h: Long, roll: Float, pitch: Float)
    @JvmStatic external fun nudgeAim(h: Long, d: Float)
    /** مكان الكورة على الشاشة وقت دورك (x, y من 0 إلى 1، ونصف القطر من الارتفاع)، false لو مو دورك */
    @JvmStatic external fun ballScreen(h: Long, out: FloatArray): Boolean
    @JvmStatic external fun skip(h: Long)
    @JvmStatic external fun setAccessible(h: Long, on: Boolean)
    @JvmStatic external fun pollEvent(h: Long, ints: IntArray, floats: FloatArray): String?
    @JvmStatic external fun hud(h: Long, ints: IntArray, floats: FloatArray)
    @JvmStatic external fun marks(h: Long, player: Int): String
    // الأونلاين: رسائل الرمية (JSON) من وإلى السيرفر
    @JvmStatic external fun netTake(h: Long): String?
    @JvmStatic external fun netApply(h: Long, json: String)
    @JvmStatic external fun netWaiting(h: Long): Boolean
    // الكور (التخصيص)
    @JvmStatic external fun ballCount(): Int
    @JvmStatic external fun ballId(i: Int): String
    @JvmStatic external fun ballName(i: Int): String
    @JvmStatic external fun ballColour(i: Int): Int

    // حالات اللعبة (GameState في الكود الأساسي)
    const val SEATED = 0; const val MOVE_TO_LANE = 1; const val AIMING = 2; const val ROLLING = 3
    const val PIN_SETTLE = 4; const val SCORING = 5; const val REPLAY = 6; const val GAME_OVER = 7

    const val EV_SOUND = 1; const val EV_HAPTIC = 2; const val EV_ANNOUNCE = 3; const val EV_TURN = 4
    const val EV_RESULT = 5; const val EV_GAME_OVER = 6
}

/** لقطة من حالة اللعبة لكل إطار (للواجهة فوق المشهد) */
data class BowlingHud(
    val state: Int = 0,
    val current: Int = 0,
    val players: Int = 1,
    val frame: Int = 1,
    val ball: Int = 1,
    val localTurn: Boolean = false,
    val isBot: Boolean = false,
    val armed: Boolean = false,
    val standing: Int = 0x3FF,
    val replay: Boolean = false,
    val totals: List<Int> = emptyList(),
    val frameScores: List<List<Int>> = emptyList(),
    val marks: List<String> = emptyList(),
    val aim: Float = 0f,
    val tilt: Float = 0f,
) {
    companion object {
        fun read(h: Long, ints: IntArray, floats: FloatArray): Pair<BowlingHud, FloatArray> {
            BowlingNative.hud(h, ints, floats)
            val n = ints[2].coerceIn(1, 4)
            val hud = BowlingHud(
                state = ints[0], current = ints[1], players = n, frame = ints[3], ball = ints[4],
                localTurn = ints[5] != 0, isBot = ints[6] != 0, armed = ints[7] != 0, standing = ints[8], replay = ints[9] != 0,
                totals = List(n) { ints[10 + it] },
                frameScores = List(n) { p -> List(10) { ints[14 + p * 10 + it] } },
                marks = List(n) { BowlingNative.marks(h, it) },
                aim = floats[0], tilt = floats[4],
            )
            return hud to floats
        }
    }
}
