// JNI bridge: com.majlisk.app.bowling.BowlingNative <-> bowling_engine.h
#include <android/native_window_jni.h>
#include <jni.h>
#include <cstring>
#include <string>
#include "bowling_engine.h"

// Filament's Android backend (EGL platform, external streams) reaches the Java
// VM through VirtualMachineEnv. Filament's own Java library registers it in its
// JNI_OnLoad; we link Filament statically, so we must do it here or the engine
// aborts the moment it is created.
namespace filament {
class VirtualMachineEnv {
public:
    static jint JNI_OnLoad(JavaVM* vm) noexcept;
};
}  // namespace filament

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    filament::VirtualMachineEnv::JNI_OnLoad(vm);
    return JNI_VERSION_1_6;
}

namespace {
struct Handle {
    BowlingSession* s = nullptr;
    ANativeWindow* window = nullptr;
};
Handle* H(jlong h) { return reinterpret_cast<Handle*>(h); }
std::string str(JNIEnv* env, jstring j) {
    if (!j) return {};
    const char* c = env->GetStringUTFChars(j, nullptr);
    std::string s(c ? c : "");
    if (c) env->ReleaseStringUTFChars(j, c);
    return s;
}
// Modified UTF-8 safe: build the Java string from UTF-8 bytes via String(byte[], "UTF-8").
jstring jstr(JNIEnv* env, const char* utf8) {
    jsize n = (jsize)std::strlen(utf8);
    jbyteArray bytes = env->NewByteArray(n);
    env->SetByteArrayRegion(bytes, 0, n, reinterpret_cast<const jbyte*>(utf8));
    jclass cls = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(cls, "<init>", "([BLjava/lang/String;)V");
    jstring enc = env->NewStringUTF("UTF-8");
    auto out = (jstring)env->NewObject(cls, ctor, bytes, enc);
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(enc);
    env->DeleteLocalRef(cls);
    return out;
}
}  // namespace

#define FN(name) Java_com_majlisk_app_bowling_BowlingNative_##name

extern "C" {

static jlong createImpl(JNIEnv* env, jstring scene, jstring theme, jstring names, jstring bots,
                        jint local, jboolean passAndPlay, jstring lang, jint quality, jint backend,
                        jboolean accessible, jboolean online, jstring skins, jstring ballsDir, BowlingHall* hall) {
    std::string sScene = str(env, scene), sTheme = str(env, theme), sNames = str(env, names), sBots = str(env, bots),
                sLang = str(env, lang), sSkins = str(env, skins), sBallsDir = str(env, ballsDir);
    BowlingConfig c{};
    c.sceneGlb = sScene.c_str();
    c.themeId = sTheme.c_str();
    c.playerNames = sNames.c_str();
    c.botSkills = sBots.c_str();
    c.localPlayer = local;
    c.passAndPlay = passAndPlay;
    c.language = sLang.c_str();
    c.quality = quality;
    c.backend = backend;
    c.accessibleThrow = accessible;
    c.online = online;
    c.ballSkins = sSkins.empty() ? nullptr : sSkins.c_str();
    c.ballsDir = sBallsDir.empty() ? nullptr : sBallsDir.c_str();
    BowlingSession* s = bowling_create_with_hall(&c, hall);
    if (!s) return 0;
    auto* h = new Handle;
    h->s = s;
    return reinterpret_cast<jlong>(h);
}

JNIEXPORT jlong JNICALL FN(create)(JNIEnv* env, jclass, jstring scene, jstring theme, jstring names, jstring bots,
                                   jint local, jboolean passAndPlay, jstring lang, jint quality, jint backend,
                                   jboolean accessible, jboolean online, jstring skins, jstring ballsDir) {
    return createImpl(env, scene, theme, names, bots, local, passAndPlay, lang, quality, backend, accessible, online, skins, ballsDir, nullptr);
}

// The hall preloaded on the table page (0 = none); the session owns it from here.
JNIEXPORT jlong JNICALL FN(createWithHall)(JNIEnv* env, jclass, jstring scene, jstring theme, jstring names, jstring bots,
                                   jint local, jboolean passAndPlay, jstring lang, jint quality, jint backend,
                                   jboolean accessible, jboolean online, jstring skins, jstring ballsDir, jlong hall) {
    return createImpl(env, scene, theme, names, bots, local, passAndPlay, lang, quality, backend, accessible, online, skins, ballsDir,
                      reinterpret_cast<BowlingHall*>(hall));
}

JNIEXPORT jlong JNICALL FN(hallPreload)(JNIEnv* env, jclass, jstring scene, jstring theme, jint quality, jint backend,
                                        jstring ballsDir, jstring skins) {
    std::string sScene = str(env, scene), sTheme = str(env, theme), sDir = str(env, ballsDir), sSkins = str(env, skins);
    return reinterpret_cast<jlong>(bowling_hall_preload(sScene.c_str(), sTheme.c_str(), quality, backend,
                                                        sDir.empty() ? nullptr : sDir.c_str(), sSkins.empty() ? nullptr : sSkins.c_str()));
}
JNIEXPORT jboolean JNICALL FN(hallStep)(JNIEnv*, jclass, jlong h) {
    return h && bowling_hall_step(reinterpret_cast<BowlingHall*>(h)) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL FN(hallDestroy)(JNIEnv*, jclass, jlong h) { if (h) bowling_hall_destroy(reinterpret_cast<BowlingHall*>(h)); }

JNIEXPORT void JNICALL FN(destroy)(JNIEnv*, jclass, jlong h) {
    if (!h) return;
    bowling_set_surface(H(h)->s, nullptr, 0, 0);
    if (H(h)->window) ANativeWindow_release(H(h)->window);
    bowling_destroy(H(h)->s);
    delete H(h);
}

JNIEXPORT jboolean JNICALL FN(setSurface)(JNIEnv* env, jclass, jlong h, jobject surface, jint w, jint hh) {
    if (!h) return JNI_FALSE;
    Handle* x = H(h);
    ANativeWindow* win = surface ? ANativeWindow_fromSurface(env, surface) : nullptr;
    int ok = bowling_set_surface(x->s, win, w, hh);
    if (x->window) ANativeWindow_release(x->window);
    x->window = win;
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL FN(resize)(JNIEnv*, jclass, jlong h, jint w, jint hh) { if (h) bowling_resize(H(h)->s, w, hh); }
JNIEXPORT jint JNICALL FN(frame)(JNIEnv*, jclass, jlong h, jdouble dt) { return h ? bowling_frame(H(h)->s, dt) : -1; }
JNIEXPORT jboolean JNICALL FN(ready)(JNIEnv*, jclass, jlong h) { return h && bowling_ready(H(h)->s) ? JNI_TRUE : JNI_FALSE; }
JNIEXPORT void JNICALL FN(touch)(JNIEnv*, jclass, jlong h, jint a, jfloat x, jfloat y, jdouble t) {
    if (h) bowling_touch(H(h)->s, a, x, y, t);
}
JNIEXPORT void JNICALL FN(tilt)(JNIEnv*, jclass, jlong h, jfloat r, jfloat p, jfloat dt) { if (h) bowling_tilt(H(h)->s, r, p, dt); }
JNIEXPORT void JNICALL FN(calibrate)(JNIEnv*, jclass, jlong h, jfloat r, jfloat p) { if (h) bowling_calibrate(H(h)->s, r, p); }
JNIEXPORT void JNICALL FN(nudgeAim)(JNIEnv*, jclass, jlong h, jfloat d) { if (h) bowling_nudge_aim(H(h)->s, d); }
JNIEXPORT jboolean JNICALL FN(ballScreen)(JNIEnv* env, jclass, jlong h, jfloatArray out) {
    if (!h || !out || env->GetArrayLength(out) < 3) return JNI_FALSE;
    float b[3] = {0, 0, 0};
    if (!bowling_ball_screen(H(h)->s, b)) return JNI_FALSE;
    env->SetFloatArrayRegion(out, 0, 3, b);
    return JNI_TRUE;
}
JNIEXPORT void JNICALL FN(skip)(JNIEnv*, jclass, jlong h) { if (h) bowling_skip(H(h)->s); }
JNIEXPORT void JNICALL FN(setAccessible)(JNIEnv*, jclass, jlong h, jboolean on) { if (h) bowling_set_accessible_throw(H(h)->s, on); }

// ints[6] = type, player, value, pattern, duration, local; floats[3] = gain, pan, rate.
// Returns the text (may be empty) or null when no event is left.
JNIEXPORT jstring JNICALL FN(pollEvent)(JNIEnv* env, jclass, jlong h, jintArray ints, jfloatArray floats) {
    if (!h) return nullptr;
    BowlingEvent e;
    if (!bowling_poll_event(H(h)->s, &e)) return nullptr;
    jint iv[6] = {e.type, e.player, e.value, e.pattern, e.duration, e.local};
    jfloat fv[3] = {e.gain, e.pan, e.rate};
    env->SetIntArrayRegion(ints, 0, 6, iv);
    env->SetFloatArrayRegion(floats, 0, 3, fv);
    return jstr(env, e.text);
}

// ints[58]: state, currentPlayer, playerCount, frame, ball, localTurn, isBot, armed, standing, replay,
//           totals[4] (10..13), frameScores[4][10] (14..53), reserved.
// floats[6]: aim, rollGain, rollPan, rollRate, tilt, reserved.
JNIEXPORT void JNICALL FN(hud)(JNIEnv* env, jclass, jlong h, jintArray ints, jfloatArray floats) {
    if (!h) return;
    BowlingHud d;
    bowling_hud(H(h)->s, &d);
    jint iv[58] = {d.state, d.currentPlayer, d.playerCount, d.frame, d.ball, d.localTurn, d.isBot, d.armed,
                   d.standing, d.replay};
    for (int p = 0; p < 4; p++) iv[10 + p] = d.totals[p];
    for (int p = 0; p < 4; p++)
        for (int f = 0; f < 10; f++) iv[14 + p * 10 + f] = d.frameScores[p][f];
    jfloat fv[6] = {d.aim, d.rollGain, d.rollPan, d.rollRate, d.tilt, 0};
    env->SetIntArrayRegion(ints, 0, 58, iv);
    env->SetFloatArrayRegion(floats, 0, 6, fv);
}

JNIEXPORT jstring JNICALL FN(marks)(JNIEnv* env, jclass, jlong h, jint p) {
    if (!h) return jstr(env, "");
    BowlingHud d;
    bowling_hud(H(h)->s, &d);
    return jstr(env, p >= 0 && p < 4 ? d.marks[p] : "");
}

// ---- online ----
JNIEXPORT jstring JNICALL FN(netTake)(JNIEnv* env, jclass, jlong h) {
    if (!h) return nullptr;
    const char* m = bowling_net_take(H(h)->s);
    return m ? jstr(env, m) : nullptr;
}
JNIEXPORT void JNICALL FN(netApply)(JNIEnv* env, jclass, jlong h, jstring json) {
    if (!h) return;
    std::string j = str(env, json);
    bowling_net_apply(H(h)->s, j.c_str());
}
JNIEXPORT jboolean JNICALL FN(netWaiting)(JNIEnv*, jclass, jlong h) {
    return h && bowling_net_waiting(H(h)->s) ? JNI_TRUE : JNI_FALSE;
}

// ---- balls (customization) ----
JNIEXPORT jint JNICALL FN(ballCount)(JNIEnv*, jclass) { return bowling_ball_count(); }
JNIEXPORT jstring JNICALL FN(ballId)(JNIEnv* env, jclass, jint i) { return jstr(env, bowling_ball_id(i)); }
JNIEXPORT jstring JNICALL FN(ballName)(JNIEnv* env, jclass, jint i) { return jstr(env, bowling_ball_name(i, "ar")); }
JNIEXPORT jint JNICALL FN(ballColour)(JNIEnv*, jclass, jint i) {
    float c[3] = {0, 0, 0};
    bowling_ball_colour(i, c);
    auto b = [](float v) { int x = (int)(v * 255.0f + 0.5f); return x < 0 ? 0 : x > 255 ? 255 : x; };
    return (jint)(0xFF000000u | (b(c[0]) << 16) | (b(c[1]) << 8) | b(c[2]));
}

}  // extern "C"
