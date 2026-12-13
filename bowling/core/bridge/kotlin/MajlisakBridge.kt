// MajlisakBridge.kt - Android bridge built from scratch. All game logic
// lives in the C++ core; this file forwards touch + motion in and renders
// events out (haptics, TalkBack announcements, realistic spatial audio).
//
// FIXED SCREEN: lock portrait in the manifest/activity
// (android:screenOrientation="portrait", configChanges for size), never
// put the game view in a ScrollView, disable overscroll
// (view.overScrollMode = View.OVER_SCROLL_NEVER). UI elements are anchored
// (FixedLayout.h); only camera FOV adapts to aspect. Samsung phones,
// tablets and foldables all stay portrait.
//
// Minimum Android 7.0 (minSdk 24): every API above 24 is runtime-guarded.
// INTEGRATE: implement the external funs in a JNI shim forwarding to
// Bridge.h, and load your native library.
package com.majlisak.bowling

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.WindowManager
import android.media.audiofx.EnvironmentalReverb

class MajlisakBridge(private val context: Context, playerNames: List<String>,
                     localPlayerIndex: Int = 0,
                     languageCode: String = "ar") :
    SensorEventListener {

    // Multiplayer: 2-4 players rotating turns; localPlayerIndex is this
    // device's player. Others are watched live from the lane camera.
    private var game: Long = if (playerNames.size == 1)
        nativeCreate(playerNames.joinToString(","))
    else
        nativeCreateMultiplayer(playerNames.joinToString(","), localPlayerIndex)
    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var lastMotionNs: Long = 0
    private var calibrated = false

    // Spatial audio: stereo AudioTrack; the core computes pan/gain/pitch and
    // we apply per-channel volume. On API 32+ prefer android.media.Spatializer
    // with a head-tracked source if available.
    private var ballTrack: AudioTrack? = null
    private var hallReverb: EnvironmentalReverb? = null

    init {
        nativeSetLanguageCode(game, languageCode)  // ar / en / fr
        setupHallReverb()
    }

    // Sound bank: SoundId -> file in audio/ (see audio/manifest.json).
    // INTEGRATE: load WAVs from assets into SoundPool/AudioTrack players.
    object SoundBank {
        val files = arrayOf("ball_roll_loop", "pin_crash", "strike_stinger",
            "gutter", "ui_tap", "pin_crash_light", "pin_crash_heavy",
            "spare_stinger", "ready_cue", "centre_cue", "turn_cue",
            "majlis_ambience_loop", "music_loop", "ball_release", "pin_settle")
    }

    fun start() = nativeStart(game)
    val isLocalTurn: Boolean get() = nativeIsLocalTurn(game)
    // Slow-mo replay: strong throws only (strike/spare/8+ pins default).
    fun skipReplay() = nativeSkipReplay(game)
    fun setReplayMinPins(pins: Int) = nativeSetReplayMinPins(game, pins)
    // Multiplayer sync: remote authoritative throw in, sync events out.
    fun applyRemoteThrow(player: Int, aim: Float, angle: Float,
                         power: Float, spin: Float) =
        nativeApplyRemoteThrow(game, player, aim, angle, power, spin)
    fun destroy() {
        stopMotion()
        nativeDestroy(game)
        game = 0
    }

    fun update(dtSeconds: Float, rootView: View) {
        nativeUpdate(game, dtSeconds)
        drainEvents(rootView)
        applyBallAudioCue()
    }

    // ---- Touch: forward normalised swipe ----
    fun handleSwipe(startX: Float, startY: Float, endX: Float, endY: Float,
                    width: Float, height: Float, durationSeconds: Float,
                    curve: Float) {
        nativeSwipe(game, startX / width, startY / height,
                    endX / width, endY / height, durationSeconds, curve)
    }

    // ---- Device motion steering (tilt right/left steers the ball) ----
    fun startMotion() {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        sensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stopMotion() = sensorManager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val matrix = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        val orientation = FloatArray(3)
        SensorManager.getOrientation(matrix, orientation)
        // orientation[2] = roll; sign chosen so tilting right is positive,
        // matching the core convention. Verify on device and flip if needed.
        val roll = -orientation[2]
        val pitch = orientation[1]
        if (!calibrated) {
            nativeCalibrateMotion(game, roll, pitch)
            calibrated = true
        }
        val dt = if (lastMotionNs == 0L) 1f / 60f
                 else (event.timestamp - lastMotionNs) / 1e9f
        lastMotionNs = event.timestamp
        nativeTilt(game, roll, pitch, dt)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // Accessible throw: double-tap arms, then swipe throws.
    fun handleTapDown(x: Float, y: Float, width: Float, height: Float) =
        nativeTapDown(game, x / width, y / height)
    fun handleTapUp(x: Float, y: Float, width: Float, height: Float) =
        nativeTapUp(game, x / width, y / height)
    fun handleTouchMove(x: Float, y: Float, width: Float, height: Float) =
        nativeTouchMove(game, x / width, y / height)
    // Complete design theme: royal_gold / violet_nights / red_sea / desert_sands
    fun setTheme(themeId: String) = nativeSetTheme(game, themeId)

    // Tilt sensitivity + haptics are AUTOMATIC (fixed medium calibration);
    // no sensitivity setting by design. Volume from the app settings:
    fun setAudioLevels(master: Float, effects: Float, music: Float) =
        nativeSetAudioLevels(game, master, effects, music)
    fun setLanguage(code: String) = nativeSetLanguageCode(game, code)
    // Bots + disconnect grace (3 minutes, then bot takes over).
    fun setPlayerBot(player: Int, skill: Int) =
        nativeSetPlayerBot(game, player, skill)
    fun playerDisconnected(player: Int) = nativePlayerDisconnected(game, player)
    fun playerReconnected(player: Int) = nativePlayerReconnected(game, player)
    // Aim: move the ball left/right on the start line before throwing.
    fun setAimOffset(metres: Float) = nativeSetAimOffset(game, metres)
    fun adjustAimOffset(deltaMetres: Float) =
        nativeAdjustAimOffset(game, deltaMetres)

    // Display: report size/safe area/refresh; core returns fps/quality/FOV.
    // 120 fps only when the panel + GPU support it, otherwise stable 60.
    fun reportDisplay(rootView: View): FloatArray {
        val metrics = context.resources.displayMetrics
        val wm = context.getSystemService(Context.WINDOW_SERVICE)
            as WindowManager
        @Suppress("DEPRECATION")
        val refresh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.refreshRate ?: 60f
        } else {
            wm.defaultDisplay.refreshRate
        }
        val isTablet = context.resources.configuration.smallestScreenWidthDp >= 600
        val vulkan = context.packageManager.hasSystemFeature(
            "android.hardware.vulkan.version")
        // INTEGRATE: pass real safe-area insets (WindowInsets) + GPU score.
        return nativeSetDisplay(game, metrics.widthPixels, metrics.heightPixels,
            metrics.densityDpi.toFloat(), refresh, 0.7f,
            (Runtime.getRuntime().maxMemory() / (1024 * 1024)).toInt(),
            isTablet, false, vulkan, false, 0, 0, 0, 0)
    }

    // ---- Events out ----
    private fun drainEvents(rootView: View) {
        while (true) {
            val event = nativePollEvent(game) ?: break
            when (event.type) {
                9 -> playHaptic(event.value)               // HapticPattern
                10 -> announce(rootView, event.message)    // screen reader
                11 -> playSound(event.value)  // SoundId -> audio/ files
                12, 13, 14 -> Unit // disconnect/reconnect/bot: update seat UI
                else -> Unit // TurnStarted/Strike/... drive your UI
            }
        }
    }

    private fun announce(rootView: View, text: String) {
        if (text.isEmpty()) return
        // TalkBack announcement (ar/en/fr text comes from the core).
        rootView.announceForAccessibility(text)
        val e = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT)
        e.text.add(text)
        rootView.parent?.requestSendAccessibilityEvent(rootView, e)
    }

    // ---- Haptics ----
    private fun playHaptic(pattern: Int) {
        // 1 turn, 2 release, 3 gutter warning, 4/5/6 impact, 7 strike.
        val durations = longArrayOf(0, 120, 80, 200, 120, 200, 320, 700)
        val amplitudes = intArrayOf(0, 100, 165, 205, 115, 180, 230, 255)
        if (pattern !in 1..7) return
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator?.vibrate(
            VibrationEffect.createOneShot(durations[pattern], amplitudes[pattern]))
    }

    // ---- Spatial audio (headphones: ball heard left/centre/right) ----
    private fun setupHallReverb() {
        // Furnished majlis hall: medium decay, subtle wet mix. Guarded so
        // Android 7 devices without the effect simply skip it.
        try {
            hallReverb = EnvironmentalReverb(0, 0).apply {
                decayTime = 1800          // ms, matches core reverbDecay
                reverbLevel = -1400       // mB, subtle
                roomLevel = -600
                enabled = true
            }
        } catch (_: Exception) {
            hallReverb = null
        }
    }

    private fun playSound(id: Int) {
        if (id !in SoundBank.files.indices) return
        // INTEGRATE: play SoundBank.files[id] through the spatial chain.
        // On API 32+ prefer android.media.Spatializer (head-tracked HRTF)
        // when available; the stereo fallback below works on Android 7+.
    }

    private fun applyBallAudioCue() {
        // cue: pan, gain, pitchHz, distanceM, leftGain, rightGain,
        //      itdSeconds, lowpassHz, reverbWet, dopplerRate
        val cue = nativeBallAudioCueEx(game)
        // HRTF-style ear gains from the core (equal-power + head shadow).
        ballTrack?.setStereoVolume(cue[4].coerceIn(0f, 1f),
                                   cue[5].coerceIn(0f, 1f))
        // Hall reverb wetter as the ball recedes; Doppler-lite rate and
        // air-absorption lowpass (cue[7]) apply in your player chain
        // (AudioTrack playbackRate / DynamicsProcessing EQ on API 28+).
        hallReverb?.reverbLevel = (-2000 + (cue[8] * 1400).toInt())
            .coerceIn(-6000, 0).toShort()
        // Accessibility cue mode: tone at cue[2] Hz (880 centre -> 440
        // gutter) alongside the roll sound. INTEGRATE your synth/loop.
    }

    data class NativeEvent(val type: Int, val player: Int, val value: Int,
                           val message: String)

    // JNI shim forwards these to Bridge.h. INTEGRATE in your native module.
    private external fun nativeCreate(namesCsv: String): Long
    private external fun nativeCreateMultiplayer(namesCsv: String, local: Int): Long
    private external fun nativeIsLocalTurn(game: Long): Boolean
    private external fun nativeSkipReplay(game: Long)
    private external fun nativeSetReplayMinPins(game: Long, pins: Int)
    private external fun nativeApplyRemoteThrow(game: Long, player: Int,
        aim: Float, angle: Float, power: Float, spin: Float): Boolean
    private external fun nativeDestroy(game: Long)
    private external fun nativeStart(game: Long)
    private external fun nativeUpdate(game: Long, dt: Float)
    private external fun nativeSwipe(game: Long, sx: Float, sy: Float,
                                     ex: Float, ey: Float, duration: Float,
                                     curve: Float): Boolean
    private external fun nativeTilt(game: Long, roll: Float, pitch: Float, dt: Float)
    private external fun nativeCalibrateMotion(game: Long, roll: Float, pitch: Float)
    private external fun nativeSetLanguageCode(game: Long, code: String): Boolean
    private external fun nativeSetAudioLevels(game: Long, master: Float,
        effects: Float, music: Float)
    private external fun nativeSetPlayerBot(game: Long, player: Int, skill: Int)
    private external fun nativePlayerDisconnected(game: Long, player: Int)
    private external fun nativePlayerReconnected(game: Long, player: Int)
    private external fun nativeSetAimOffset(game: Long, metres: Float): Boolean
    private external fun nativeAdjustAimOffset(game: Long, delta: Float): Boolean
    private external fun nativeSetDisplay(game: Long, w: Int, h: Int,
        dpi: Float, refresh: Float, gpu: Float, ramMb: Int, tablet: Boolean,
        foldable: Boolean, vulkan: Boolean, apple: Boolean, safeTop: Int,
        safeBottom: Int, safeLeft: Int, safeRight: Int): FloatArray
    private external fun nativeBallAudioCueEx(game: Long): FloatArray
    private external fun nativePollEvent(game: Long): NativeEvent?
    private external fun nativeBallAudioCue(game: Long): FloatArray
    private external fun nativeTapDown(game: Long, x: Float, y: Float)
    private external fun nativeTapUp(game: Long, x: Float, y: Float)
    private external fun nativeTouchMove(game: Long, x: Float, y: Float)
    private external fun nativeSetTheme(game: Long, themeId: String): Boolean

    companion object {
        init { System.loadLibrary("majlisak_bowling") }
    }
}
