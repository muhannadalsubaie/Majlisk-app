#include "majlisak/bowling/Localization.h"
#include <algorithm>
#include <cctype>

namespace majlisak::bowling {
namespace {

// [language][StringId]. Keep the three columns in the same order.
const char* kStrings[3][static_cast<int>(StringId::Count)] = {
    {  // Arabic
        "دور {name}، الجولة {frame}",
        "دور {name}، الجولة {frame}. نشاهد الرمية من فوق المسار",
        "مرّر إصبعك على الشاشة حتى تسمع «أنت على الكورة»، ثم انقر مرتين وأمسك في النقرة الثانية: اسحب يميناً أو يساراً لتحريك الكورة، أو اسحب للأعلى للرمي: سرعة السحب قوة الرمية واتجاهه انحرافها. وأثناء تدحرج الكرة أمل الجهاز يميناً ويساراً للتوجيه",
        "جاهز للرمي، الكرة في المنتصف. اسحب للأعلى للرمي، سرعة السحب تحدد سرعة الكرة واتجاهه يحدد انحرافها",
        "انقر مرة ثانية لتهيئة الرمية",
        "انتهت مهلة النقرة الثانية، انقر مرتين من جديد",
        "أُلغيت تهيئة الرمية لمرور الوقت، انقر مرتين من جديد",
        "السحب قصير، اسحب للأعلى بقوة أكبر للرمي",
        "انقر مرتين أولاً لتهيئة الرمية ثم اسحب",
        "تم الرمي",
        "ذهبت الكرة إلى المجرى الجانبي ولم تصب أي قارورة",
        "الكرة قريبة من المجرى الأيمن",
        "الكرة قريبة من المجرى الأيسر",
        "ضربة كاملة! سقطت القوارير العشر كلها",
        "لم تصب الكرة أي قارورة",
        "سقطت {pins} قوارير",
        "نقاط {name} بعد الجولة {frame}: {score}",
        "إعادة بالحركة البطيئة لرمية {name}. اضغط في أي مكان للتخطي",
        "تم تخطي الإعادة",
        "انتهت الإعادة",
        "انتهت اللعبة. الفائز {name} بمجموع {score} نقطة",
        "تم تغيير تصميم الصالة إلى {extra}",
        "تم تغيير كرة {name} إلى {extra}",
        "موضع الكرة {extra}",
        "انقطع {name}، وتولى لاعب آلي مكانه",
        "انقطع اتصال {name}، بانتظار عودته",
        "عاد {name} إلى اللعبة",
    },
    {  // English
        "{name}'s turn, frame {frame}",
        "{name}'s turn, frame {frame}. Watching the throw from above the lane",
        "Swipe up to throw, and tilt the device left or right while the ball rolls to steer it",
        "Ready to throw, the ball is centred. Swipe up to throw; swipe speed sets ball speed and swipe direction sets its deviation",
        "Tap again to ready the throw",
        "Second-tap time expired, double-tap again",
        "Throw readiness cancelled after a timeout, double-tap again",
        "Swipe too short, swipe up more firmly to throw",
        "Double-tap first to ready the throw, then swipe",
        "Thrown",
        "The ball went into the gutter and hit no pins",
        "The ball is close to the right gutter",
        "The ball is close to the left gutter",
        "Strike! All ten pins are down",
        "The ball hit no pins",
        "{pins} pins down",
        "{name}'s score after frame {frame}: {score}",
        "Slow-motion replay of {name}'s throw. Tap anywhere to skip",
        "Replay skipped",
        "Replay finished",
        "Game over. {name} wins with {score} points",
        "Hall design changed to {extra}",
        "{name}'s ball changed to {extra}",
        "Ball position {extra}",
        "{name} disconnected and a bot took over",
        "{name} disconnected, waiting for them to return",
        "{name} is back in the game",
    },
    {  // French
        "Au tour de {name}, manche {frame}",
        "Au tour de {name}, manche {frame}. Nous regardons le lancer depuis le dessus de la piste",
        "Balayez vers le haut pour lancer, et inclinez l'appareil à gauche ou à droite pendant que la boule roule pour la guider",
        "Prêt à lancer, la boule est centrée. Balayez vers le haut pour lancer ; la vitesse du balayage définit la vitesse de la boule et sa direction définit sa déviation",
        "Touchez à nouveau pour préparer le lancer",
        "Le délai du second toucher a expiré, touchez deux fois à nouveau",
        "Préparation du lancer annulée après expiration, touchez deux fois à nouveau",
        "Balayage trop court, balayez vers le haut plus fermement pour lancer",
        "Touchez deux fois d'abord pour préparer le lancer, puis balayez",
        "Lancé",
        "La boule est allée dans la rigole et n'a touché aucune quille",
        "La boule est proche de la rigole de droite",
        "La boule est proche de la rigole de gauche",
        "Strike ! Les dix quilles sont tombées",
        "La boule n'a touché aucune quille",
        "{pins} quilles tombées",
        "Score de {name} après la manche {frame} : {score}",
        "Ralenti du lancer de {name}. Touchez n'importe où pour passer",
        "Ralenti passé",
        "Ralenti terminé",
        "Partie terminée. {name} gagne avec {score} points",
        "Décor de la salle changé pour {extra}",
        "Boule de {name} changée pour {extra}",
        "Position de la boule {extra}",
        "{name} s'est déconnecté et un robot a pris sa place",
        "{name} s'est déconnecté, en attente de son retour",
        "{name} est de retour dans la partie",
    },
};

void replaceAll(std::string& text, const char* key, const std::string& value) {
    const std::string token = std::string("{") + key + "}";
    std::size_t pos = 0;
    while ((pos = text.find(token, pos)) != std::string::npos) {
        text.replace(pos, token.size(), value);
        pos += value.size();
    }
}

}  // namespace

bool languageFromCode(const std::string& code, Language& out) {
    std::string c;
    for (char ch : code) {
        if (ch == '-' || ch == '_') break;
        c += static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
    }
    if (c == "ar" || c == "arabic") { out = Language::Arabic; return true; }
    if (c == "en" || c == "english") { out = Language::English; return true; }
    if (c == "fr" || c == "french") { out = Language::French; return true; }
    return false;
}

const char* languageCode(Language language) {
    switch (language) {
        case Language::English: return "en";
        case Language::French: return "fr";
        default: return "ar";
    }
}

const char* tr(Language language, StringId id) {
    int lang = std::clamp(static_cast<int>(language), 0, 2);
    int idx = std::clamp(static_cast<int>(id), 0,
                         static_cast<int>(StringId::Count) - 1);
    return kStrings[lang][idx];
}

std::string formatString(const char* pattern, const std::string& name,
                         int frame, int pins, int score,
                         const std::string& extra) {
    std::string out = pattern ? pattern : "";
    replaceAll(out, "name", name);
    if (frame >= 0) replaceAll(out, "frame", std::to_string(frame));
    if (pins >= 0) replaceAll(out, "pins", std::to_string(pins));
    if (score >= 0) replaceAll(out, "score", std::to_string(score));
    replaceAll(out, "extra", extra);
    replaceAll(out, "theme", extra);
    replaceAll(out, "ball", extra);
    return out;
}

std::string describeStandingPins(Language language, PinMask standing) {
    int total = countPins(standing);
    if (language == Language::English) {
        if (total == 0) return "No pins remaining";
        if (total == 10) return "All ten pins are standing";
    } else if (language == Language::French) {
        if (total == 0) return "Aucune quille restante";
        if (total == 10) return "Les dix quilles sont debout";
    } else {
        if (total == 0) return "لا توجد قوارير متبقية";
        if (total == 10) return "القوارير العشر كلها واقفة";
    }
    int left = 0, centre = 0, right = 0;
    for (int pin = 1; pin <= 10; ++pin) {
        if (!(standing & (1u << (pin - 1)))) continue;
        float x = pinPosition(pin).x;
        if (x < -0.08f) ++left;
        else if (x > 0.08f) ++right;
        else ++centre;
    }
    std::string out;
    const char* leftWord = "يسار";
    const char* centreWord = "في المنتصف";
    const char* rightWord = "يمين";
    if (language == Language::English) {
        out = std::to_string(total) + (total == 1 ? " pin remains:" : " pins remain:");
        leftWord = "left"; centreWord = "centre"; rightWord = "right";
    } else if (language == Language::French) {
        out = "Il reste " + std::to_string(total) +
              (total == 1 ? " quille :" : " quilles :");
        leftWord = "à gauche"; centreWord = "au centre"; rightWord = "à droite";
    } else {
        out = "تبقى " + std::to_string(total) +
              (total == 1 ? " قارورة" : " قوارير") + ":";
    }
    bool first = true;
    auto add = [&](int n, const char* where) {
        if (n == 0) return;
        out += first ? " " : (language == Language::Arabic ? "، " : ", ");
        first = false;
        out += std::to_string(n) + " " + where;
    };
    add(left, leftWord);
    add(centre, centreWord);
    add(right, rightWord);
    return out;
}

std::string announceTurnStart(Language language, const std::string& name, int frame) {
    return formatString(tr(language, StringId::TurnStart), name, frame);
}
std::string announceSpectatorTurn(Language language, const std::string& name, int frame) {
    return formatString(tr(language, StringId::SpectatorTurn), name, frame);
}
std::string announceAiming(Language language, const std::string& name, int frame,
                           PinMask standing) {
    return announceTurnStart(language, name, frame) + ". " +
           describeStandingPins(language, standing) + ". " +
           tr(language, StringId::AimingHint);
}
std::string announceThrowResult(Language language, int pinsHit,
                                PinMask standingAfter, bool gutter) {
    // Gutter: still say how many fell (usually none) and what is left standing.
    if (gutter && pinsHit == 0)
        return std::string(tr(language, StringId::Gutter)) + ". " + describeStandingPins(language, standingAfter);
    if (pinsHit == 10) return tr(language, StringId::Strike);
    if (pinsHit == 0)
        return std::string(tr(language, StringId::NoPinsHit)) + ". " +
               describeStandingPins(language, standingAfter);
    std::string hit = formatString(tr(language, StringId::PinsHit), "", -1, pinsHit);
    // Arabic singular reads better than "1 pins" in Arabic.
    if (language == Language::Arabic && pinsHit == 1) hit = "سقطت قارورة واحدة";
    return hit + ". " + describeStandingPins(language, standingAfter);
}
std::string announceScore(Language language, const std::string& name, int frame,
                          int runningTotal) {
    return formatString(tr(language, StringId::ScoreAfterFrame), name, frame, -1,
                        runningTotal);
}
std::string announceReplayStart(Language language, const std::string& name) {
    return formatString(tr(language, StringId::ReplayStart), name);
}
std::string announceReplayEnd(Language language, bool skipped) {
    return tr(language, skipped ? StringId::ReplaySkipped : StringId::ReplayEnded);
}
std::string announceGameEnd(Language language, const std::string& winner, int score) {
    return formatString(tr(language, StringId::GameEnd), winner, -1, -1, score);
}

}  // namespace majlisak::bowling
