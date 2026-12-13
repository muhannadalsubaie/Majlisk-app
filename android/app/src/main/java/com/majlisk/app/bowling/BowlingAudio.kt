package com.majlisk.app.bowling

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

/**
 * أصوات البولينج (ملفات كريم في bowling/audio): الأصوات القصيرة بـ SoundPool مع توزيع يمين/يسار
 * حسب مكان الكورة والقوارير، وصوت تدحرج الكورة حلقة مستمرة يتغير صوتها ومكانها مع الكورة،
 * وجو المجلس والموسيقى بالخلفية.
 */
class BowlingAudio(private val ctx: Context, private val effects: Float = 1f, private val music: Float = 0.35f) {
    // نفس ترتيب SoundId في الكود الأساسي (bowling/docs/audio_manifest.json)
    private val files = listOf(
        "ball_roll_loop", "pin_crash", "strike_stinger", "gutter", "ui_tap", "pin_crash_light", "pin_crash_heavy",
        "spare_stinger", "ready_cue", "centre_cue", "turn_cue", "majlis_ambience_loop", "music_loop", "ball_release", "pin_settle",
    )
    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val ids = IntArray(files.size) { 0 }
    private var rollStream = 0
    private var ambience: MediaPlayer? = null
    private var musicPlayer: MediaPlayer? = null

    init {
        files.forEachIndexed { i, f ->
            if (i == 11 || i == 12) return@forEachIndexed  // loops below
            runCatching { ctx.assets.openFd("bowling/audio/$f.wav").use { ids[i] = pool.load(it, 1) } }
        }
        ambience = loop("majlis_ambience_loop", 0.5f * effects)
        musicPlayer = loop("music_loop", music)
    }

    private fun loop(name: String, vol: Float): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            ctx.assets.openFd("bowling/audio/$name.wav").use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
            isLooping = true
            setVolume(vol, vol)
            prepare()
            start()
        }
    }.getOrNull()

    /** صوت قصير: gain 0..1، pan -1 يسار .. +1 يمين */
    fun play(id: Int, gain: Float, pan: Float, rate: Float = 1f) {
        val sid = ids.getOrNull(id) ?: return
        if (sid == 0) return
        val (l, r) = panned(gain * effects, pan)
        pool.play(sid, l, r, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    /** حلقة تدحرج الكورة: تتحدث كل إطار */
    fun roll(gain: Float, pan: Float, rate: Float) {
        if (gain <= 0.01f) {
            if (rollStream != 0) { pool.stop(rollStream); rollStream = 0 }
            return
        }
        val (l, r) = panned(gain * effects, pan)
        if (rollStream == 0 && ids[0] != 0) rollStream = pool.play(ids[0], l, r, 2, -1, rate.coerceIn(0.5f, 2f))
        else if (rollStream != 0) { pool.setVolume(rollStream, l, r); pool.setRate(rollStream, rate.coerceIn(0.5f, 2f)) }
    }

    private fun panned(g: Float, pan: Float): Pair<Float, Float> {
        // equal-power pan
        val a = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25f * Math.PI).toFloat()
        return (g * kotlin.math.cos(a) * 1.41f).coerceIn(0f, 1f) to (g * kotlin.math.sin(a) * 1.41f).coerceIn(0f, 1f)
    }

    fun pause() { ambience?.pause(); musicPlayer?.pause(); pool.autoPause() }
    fun resume() { ambience?.start(); musicPlayer?.start(); pool.autoResume() }

    fun release() {
        pool.release()
        ambience?.release(); ambience = null
        musicPlayer?.release(); musicPlayer = null
    }
}
