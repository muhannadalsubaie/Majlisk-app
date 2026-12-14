// «مجلسك» bowling — the in-app runtime, C interface for the Android (JNI)
// and iOS (Swift) shells. One session = one game: Filament renders the hall
// (Karim's GLB), Jolt simulates the throw, Karim's core runs the rules.
//
// Threading: call everything from ONE thread (the UI thread on both
// platforms). Filament runs its own driver thread internally.
#pragma once
#ifdef __cplusplus
extern "C" {
#endif

typedef struct BowlingSession BowlingSession;

enum BowlingBackend { BOWLING_BACKEND_DEFAULT = 0, BOWLING_BACKEND_OPENGL = 1,
                      BOWLING_BACKEND_VULKAN = 2, BOWLING_BACKEND_METAL = 3 };

typedef struct BowlingConfig {
    const char* sceneGlb;     // absolute path of the hall GLB for the theme
    const char* themeId;      // "dark" | "violet" | "desert" (lighting preset)
    const char* playerNames;  // UTF-8, comma separated, 1..4 names
    const char* botSkills;    // comma separated per seat: -1 human, 0..3 bot skill (NULL = all human)
    int localPlayer;          // seat of this device (ignored with passAndPlay)
    int passAndPlay;          // 1 = every human seat plays on this device
    const char* language;     // "ar" | "en" | "fr"
    int quality;              // 0 low, 1 medium, 2 high
    int backend;              // BowlingBackend
    int accessibleThrow;      // 1 = screen reader on: double-tap to arm, then swipe
    int online;               // 1 = online room: other seats are remote humans (see bowling_net_*)
    const char* ballSkins;    // comma separated ball id per seat (Karim's 16 balls), NULL = defaults
    const char* ballsDir;     // folder with <id>.ktx2 ball textures, NULL = keep the hall's ball
} BowlingConfig;

BowlingSession* bowling_create(const BowlingConfig* config);

// Seats-page preload: opens the hall (engine, scene, shaders, the players'
// balls) ahead of the match, spread over frames so the page stays smooth.
// Call bowling_hall_step once per frame until it returns 1. Hand it to
// bowling_create_with_hall when the match starts (it takes ownership; a hall
// for another theme or quality is dropped and a fresh one is opened).
typedef struct BowlingHall BowlingHall;
BowlingHall* bowling_hall_preload(const char* sceneGlb, const char* themeId, int quality, int backend,
                                  const char* ballsDir, const char* ballSkinsCsv);
int bowling_hall_step(BowlingHall* h);
void bowling_hall_destroy(BowlingHall* h);
BowlingSession* bowling_create_with_hall(const BowlingConfig* config, BowlingHall* hall);
void bowling_destroy(BowlingSession* s);

// nativeWindow: ANativeWindow* (Android) or CAMetalLayer* (iOS). NULL detaches
// (app in background). Sizes are in pixels.
int bowling_set_surface(BowlingSession* s, void* nativeWindow, int widthPx, int heightPx);
void bowling_resize(BowlingSession* s, int widthPx, int heightPx);

// Advance the game by dt seconds and draw one frame (if a surface is set).
// Returns the core GameState as int.
int bowling_frame(BowlingSession* s, double dtSeconds);
// 1 once the shaders are built and the first frame is drawn. Until then
// bowling_frame only pumps the engine; keep the loading screen up.
int bowling_ready(BowlingSession* s);

// Touch in normalised screen space (0,0 top-left .. 1,1 bottom-right).
enum BowlingTouch { BOWLING_TOUCH_DOWN = 0, BOWLING_TOUCH_MOVE = 1, BOWLING_TOUCH_UP = 2, BOWLING_TOUCH_CANCEL = 3 };
void bowling_touch(BowlingSession* s, int action, float x, float y, double timeSeconds);
// Device tilt (radians): roll + = device tilted right. Every sensor sample.
void bowling_tilt(BowlingSession* s, float rollRad, float pitchRad, float dtSeconds);
void bowling_calibrate(BowlingSession* s, float rollRad, float pitchRad);
// Move the ball left/right on the approach before throwing (metres, delta).
void bowling_nudge_aim(BowlingSession* s, float deltaM);
// Same, without the spoken position (the screen reader already reads its own value).
void bowling_nudge_aim_quiet(BowlingSession* s, float deltaM);
// Skip the seat-to-lane intro or the slow-motion replay.
void bowling_skip(BowlingSession* s);
// Where the ball is on screen while it is this device's turn to aim
// (x, y: 0..1 of the view from the top-left; r: radius, 0..1 of the height).
// Returns 0 when it is not our turn to throw. Used to place the screen
// reader's "you are on the ball" spot over the real ball.
int bowling_ball_screen(BowlingSession* s, float out[3]);
void bowling_set_accessible_throw(BowlingSession* s, int enabled);

enum BowlingEventType {
    BOWLING_EV_SOUND = 1,     // value = sound id (see BowlingSound), gain/pan set
    BOWLING_EV_HAPTIC = 2,    // value = intensity 0..100, duration = ms, pattern = core HapticPattern
    BOWLING_EV_ANNOUNCE = 3,  // text = screen-reader announcement
    BOWLING_EV_TURN = 4,      // player = whose turn, value = frame, local = 1 if this device throws
    BOWLING_EV_RESULT = 5,    // value = pins this roll, pattern = 0 open/1 strike/2 spare/3 gutter/4 split
    BOWLING_EV_GAME_OVER = 6  // player = winner
};
enum BowlingSound {
    BOWLING_SND_ROLL = 0, BOWLING_SND_PIN_CRASH = 1, BOWLING_SND_STRIKE = 2, BOWLING_SND_GUTTER = 3,
    BOWLING_SND_UI_TAP = 4, BOWLING_SND_CRASH_LIGHT = 5, BOWLING_SND_CRASH_HEAVY = 6,
    BOWLING_SND_SPARE = 7, BOWLING_SND_READY = 8, BOWLING_SND_CENTRE = 9, BOWLING_SND_TURN = 10,
    BOWLING_SND_AMBIENCE = 11, BOWLING_SND_MUSIC = 12, BOWLING_SND_RELEASE = 13, BOWLING_SND_PIN_SETTLE = 14
};
typedef struct BowlingEvent {
    int type;
    int player;
    int value;
    int pattern;
    int duration;
    int local;
    float gain;   // 0..1
    float pan;    // -1 left .. +1 right
    float rate;   // playback rate (1 = normal)
    char text[512];
} BowlingEvent;
// Returns 1 while events remain. Drain every frame.
int bowling_poll_event(BowlingSession* s, BowlingEvent* out);

typedef struct BowlingHud {
    int state;            // core GameState
    int currentPlayer;
    int playerCount;
    int frame;            // 1..10 of the current player
    int ball;             // 1 or 2 (3 in the 10th) of the current frame
    int localTurn;        // 1 = this device throws now
    int isBot;            // current player is a bot
    int armed;            // accessible throw armed
    int standing;         // standing pins bitmask (bit 0 = pin 1)
    int replay;           // 1 during slow-motion replay
    int totals[4];        // running totals
    int frameScores[4][10];   // cumulative per frame, -1 = not yet known
    char marks[4][64];    // roll marks per player, frames separated by '|', e.g. "X|7/|9-|..."
    float aim;            // aim offset in metres
    float rollGain, rollPan, rollRate;  // rolling-ball loop (gain 0 = silent)
    float tilt;           // smoothed steering input -1..1 (for the tilt indicator)
} BowlingHud;
void bowling_hud(BowlingSession* s, BowlingHud* out);
// Player name for a seat (UTF-8, valid until the session is destroyed).
const char* bowling_player_name(BowlingSession* s, int player);

// ---- Online (config.online = 1) ----
// Messages are small JSON objects relayed by the server, in order:
//   {"t":"throw","p":seat,"a":aimMm,"g":angleMdeg,"w":powerPermille,"s":spinPermille[,"auto":1]}
//   {"t":"steer","p":seat,"k":startTick,"v":[mm/s^2 per 1/120 s tick...]}
//   {"t":"done","p":seat,"n":totalTicks}
//   {"t":"result","p":seat,"m":standingMaskAfter}
// Outgoing (this device's own throws): take until NULL every frame and send.
// The returned string is valid until the next call.
const char* bowling_net_take(BowlingSession* s);
// Incoming (every relayed message; this device's own echoes are ignored).
void bowling_net_apply(BowlingSession* s, const char* json);
// 1 while a remote throw waits for the thrower's official result.
int bowling_net_waiting(BowlingSession* s);

// Ball ids (Karim's 16) for the customization screen: count, id, Arabic name, colour.
int bowling_ball_count(void);
const char* bowling_ball_id(int index);
const char* bowling_ball_name(int index, const char* language);
void bowling_ball_colour(int index, float rgb[3]);

#ifdef __cplusplus
}
#endif
