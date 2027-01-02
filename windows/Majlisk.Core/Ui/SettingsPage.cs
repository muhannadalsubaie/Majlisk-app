namespace Majlisk;
public static partial class Pages
{
    static bool? _privacy; static string _ann = "", _annMsg = ""; static int _sec;
    static readonly (string icon, string name)[] Secs = { ("🌐", "اللغة والشاشة"), ("🔊", "الصوت"), ("🎙️", "المحادثة الصوتية"), ("🤖", "سرعة الروبوتات"), ("💬", "الدردشة الكتابية"), ("🔇", "المكتومين عندك"), ("🏷️", "تسميات الأوراق"), ("🔔", "إشعارات ويندوز"), ("🔒", "الخصوصية"), ("⌨️", "اختصارات لوحة المفاتيح"), ("ℹ️", "عن التطبيق") };
    static N Settings()
    {
        var extra = new List<(string icon, string name)>(Secs); var dev = Session.P is { } p && (p.Dev || p.Unlimited); if (Features.Staging || Prefs.Staging) extra.Add(("🧪", "الخادم التجريبي")); if (dev) extra.Add(("📢", "إعلان المطور")); _sec = Math.Clamp(_sec, 0, extra.Count - 1);
        var side = U.Col(6).Sz(270, null); for (var i = 0; i < extra.Count; i++) { var k = i; var on = i == _sec; var n = U.Row(10, U.Txt(extra[i].icon, 18).Hide(), U.Txt(extra[i].name, 15, on ? Th.Soft : Th.Text, 600).Fl()).P(14, 0).Sz(null, 44).Look(on ? Th.Edge(.15) : null, on ? Th.Gold : Th.Edge(.15), 12).On(() => { _sec = k; App.Draw(); }).Say(extra[i].name, $"{i + 1} من {extra.Count}").Id("sec" + i); n.Role = Role.Tab; n.Selected = on; side.Add(n); }
        side.Add(U.Btn("📖 دليل الاستخدام", () => HowTo.Open("guide"), "F1", say: "دليل الاستخدام", size: 15), Ui.Offline ? null : U.Btn("🛟 المساعدة والدعم", () => Nav.Go(Page.Support), say: "المساعدة والدعم", size: 15));
        return U.Col(14, U.Head("الإعدادات", 25), U.Row(22, U.Scroll(side).Sz(286, null), U.Scroll(U.Col(12, U.Head(extra[_sec].name, 20)).Add(Sec(extra[_sec].name)).P(4)).Fl()).With(n => n.Align = A.Stretch).Fl()).P(28, 20);
    }
    public static IEnumerable<N?> Sec(string s)
    {
        void D() => App.Draw();
        switch (s)
        {
            case "اللغة والشاشة": yield return U.Choice("اللغة", I18n.Langs.Select(l => (l.name, l.code == I18n.Lang, (Action)(() => I18n.Set(l.code))))); yield return U.Slide("حجم الشاشة", Prefs.GetInt("zoom", 100), 70, 150, 5, v => { Prefs.Set("zoom", (int)v); D(); }); yield return Ui.Note("يكبّر ويصغّر كل شي في البرنامج. كنترول زائد وناقص يسوون نفس الشي."); break;
            case "الصوت":
                yield return U.Toggle("كتم عام لجميع الأصوات", Prefs.Muted, v => { Prefs.Muted = v; D(); });
                foreach (var (g, label, _) in Sounds.Groups) { yield return U.Toggle(label, Prefs.SoundOn(g), v => { Prefs.SetSoundOn(g, v); if (v) Sounds.Preview(g); D(); }); if (Prefs.SoundOn(g)) yield return U.Slide("المستوى", Prefs.SoundVolume(g), 0, 100, 5, v => { Prefs.SetSoundVolume(g, (int)v); Hear(g); D(); }).With(n => { n.Id("vol" + g); n.C[1].Key = "vol:" + g; n.C[1].Name = "مستوى صوت " + label; }); } break;
            case "المحادثة الصوتية":
                var m = App.P.Audio.Mics(); var sp = App.P.Audio.Speakers(); yield return U.Choice("الميكروفون", m.Select(x => (x.name, Prefs.MicDevice == x.id, (Action)(() => { Prefs.MicDevice = x.id; Voice.DevicesChanged(); D(); }))).Prepend(("الافتراضي في ويندوز", Prefs.MicDevice == null, () => { Prefs.MicDevice = null; Voice.DevicesChanged(); D(); })));
                yield return U.Choice("السماعة", sp.Select(x => (x.name, Prefs.SpeakerDevice == x.id, (Action)(() => { Prefs.SpeakerDevice = x.id; Voice.DevicesChanged(); D(); }))).Prepend(("الافتراضي في ويندوز", Prefs.SpeakerDevice == null, () => { Prefs.SpeakerDevice = null; Voice.DevicesChanged(); D(); })));
                yield return U.Slide("مستوى أصوات اللاعبين", Prefs.VoiceVolume, 0, 200, 10, v => { Prefs.VoiceVolume = (int)v; Voice.VolumeChanged(); D(); }); yield return U.Toggle("إلغاء الصدى", Prefs.GetBool("echoCancel", true), v => { Prefs.Set("echoCancel", v); Voice.DevicesChanged(); D(); }, "يمنع صوت السماعة يرجع في الميكروفون. طفّه لو تستخدم سماعة راس وصوتك مو واضح."); break;
            case "سرعة الروبوتات": yield return U.Choice("السرعة", new[] { ("slow", "بطيء"), ("mid", "متوسط"), ("fast", "سريع") }.Select(x => (x.Item2, Prefs.BotPace == x.Item1, (Action)(() => { Prefs.BotPace = x.Item1; TableConn.Here?.PaceChanged(); D(); })))); break;
            case "الدردشة الكتابية": foreach (var (k, t) in new[] { ("read", "توصلني ويقرأها قارئ الشاشة"), ("silent", "توصلني بدون قراءة (أرجع لها بنفسي)"), ("off", "غير مفعّلة (ما توصلني ولا أرسل)") }) yield return U.Toggle(t, Prefs.ChatMode == k, v => { if (!v) return; Prefs.ChatMode = k; TableConn.Here?.ChatModeChanged(); D(); }); break;
            case "المكتومين عندك": yield return Ui.Body(Mutes.All.Count == 0 ? "ما كتمت أحد. تكتم أي شخص من قائمته في الطاولة (اضغط اسمه)." : "ما تسمعهم ولا تشوف كتابتهم في أي طاولة، وهم ما يدرون."); foreach (var (u, n) in Mutes.All.ToList()) yield return Ui.Person(u, n == "" ? "لاعب" : n, "", U.Small("إلغاء الكتم", () => Mutes.Set(u, n, false), say: $"إلغاء كتم {(n == "" ? "اللاعب" : n)}")); break;
            case "تسميات الأوراق": foreach (var (k, t) in new[] { ("gulf", "تسميات خليجية (أكة، شايب، بنت، ولد…)"), ("levant", "تسميات شامية (قص، كبة، ديناري، بستوني، سنك…)") }) yield return U.Toggle(t, Prefs.CardNames == k, v => { if (v) Prefs.CardNames = k; D(); }); break;
            case "إشعارات ويندوز": yield return U.Toggle("إشعارات ويندوز", Prefs.GetBool("winNotify", true), v => { Prefs.Set("winNotify", v); D(); }, "دعوات الطاولات والبطولات تطلع لك من ويندوز لو البرنامج مو قدامك."); break;
            case "الخصوصية": yield return U.Toggle("خصوصية اللاعب", _privacy == true, v => { _privacy = v; D(); Ui.Do(() => Api.Post("/profile/privacy", ("on", v)), "انحفظ", e => { App.Post(() => { _privacy = !v; D(); }); return "تعذّر الحفظ، حاول مرة ثانية"; }); }, on: _privacy != null); yield return Ui.Body("إذا شغلته: طاولتك العامة ما يدخلها إلا أصدقاؤك. الطاولة الخاصة تبقى بدعوة أو طلب انضمام."); break;
            case "اختصارات لوحة المفاتيح": foreach (var (k, t) in Shortcuts) { var r = U.Row(14, U.Kbd(k, true).With(n => { n.W = 190; n.Justify = A.Center; n.P(6, 4); }), U.Txt(t, 16).Fl()).P(10, 5).With(n => { n.Focusable = true; n.Name = $"{U.KeySay(k)}: {t}"; n.Radius = 8; }); yield return r; } break;
            case "عن التطبيق":
                yield return U.Txt("تابعنا", 17, Th.Soft, 700); yield return U.Row(14).Add(new[] { ("إنستقرام", "social_instagram", "https://www.instagram.com/playmajlisak"), ("منصة إكس", "social_x", "https://x.com/playmajlisak"), ("تيليقرام", "social_telegram", "https://t.me/playmajlisak"), ("موقع مجلسك", "logo", "https://majlisk.app") }.Select(x => (N?)U.Col(6, U.Img($"img/{x.Item2}.png", 46, 46).With(n => n.Self = A.Center), U.Txt(x.Item1, 14).With(n => n.Center = true)).P(12, 10).Look(Th.Panel, Th.Edge(.2), 14).Sz(130, null).On(() => App.P.OpenUrl(x.Item3)).Say(x.Item1)));
                yield return U.Row(10, U.Btn("الشروط والأحكام", () => App.P.OpenUrl(Api.Site + "/terms.html"), size: 15), U.Btn("سياسة الخصوصية", () => App.P.OpenUrl(Api.Site + "/privacy.html"), size: 15)); yield return U.Dim("صور الكروت: Vectorized Playing Cards لكريس أغيلار (Chris Aguilar)، رخصة LGPL-3.0. المؤثرات الصوتية: Kenney، رخصة CC0.", 13);
                yield return U.Row(10, U.Small("مصدر صور الكروت", () => App.P.OpenUrl("https://github.com/richardschneider/cardsJS/tree/master/cards")), U.Small("رخصة صور الكروت", () => App.P.OpenUrl("https://www.gnu.org/licenses/lgpl-3.0.html"))); yield return U.Dim("نسخة ويندوز " + (typeof(Pages).Assembly.GetName().Version?.ToString(3) ?? ""), 13); break;
            case "الخادم التجريبي": yield return U.Toggle("الخادم التجريبي (سري)", Prefs.Staging, v => { Server.Use(v); D(); }); break;
            case "إعلان المطور":
                yield return U.Input("ann", "نص الإعلان", _ann, v => { _ann = v; D(); }, max: 1000).With(n => { n.Multi = true; n.H = 120; }); yield return Ui.Note("يوصل لكل اللي يفتحون التطبيق مرة وحدة (المتصلين الحين واللي يدخلون بعدين)، وما يقدرون يردون عليه.");
                void Send(string t, string ok, string bad) => App.Run(async () => { bool r; try { r = (await Api.Post("/admin/announce", ("text", t))).Bool("ok"); } catch { r = false; } App.Post(() => { _annMsg = r ? ok : bad; if (r) _ann = ""; Say.Now(_annMsg); D(); }); });
                yield return U.Btn("إرسال للكل", () => Ui.Ask("إرسال للكل", _ann.Trim(), "إرسال للكل", () => Send(_ann.Trim(), "انرسل الإعلان", "ما انرسل، جرّب مرة ثانية"), false), gold: true, on: _ann.Trim() != ""); yield return U.Btn("مسح الإعلان الحالي", () => Send("", "انمسح الإعلان، ما بيطلع لأحد بعد الحين", "ما انمسح، جرّب مرة ثانية")); if (_annMsg != "") yield return Ui.Err(_annMsg); break;
        }
    }
    static IDisposable? _hear; static void Hear(SoundGroup g) { _hear?.Dispose(); _hear = App.After(250, () => Sounds.Preview(g)); }
    public static readonly (string k, string t)[] Shortcuts =
    {
        ("Tab", "التنقل بين أجزاء الشاشة"), ("← → ↑ ↓", "التنقل بين الأوراق والأحجار والمربعات والأزرار"), ("1 … 9", "يوديك لورقتك برقمها"), ("Enter", "تلعب الورقة أو تختار الزر"), ("Ctrl ↑", "القراءة السريعة: الدور"), ("Ctrl ←", "القراءة السريعة: أوراق الطاولة"), ("Ctrl →", "القراءة السريعة: المشترى أو النتيجة"), ("Ctrl ↓", "القراءة السريعة: المشاريع أو بقية المعلومات"),
        ("B", "بس"), ("S", "صن"), ("H", "حكم"), ("A", "أشكل"), ("M", "فتح المايك وقفله"), ("T", "الكتابة في الدردشة"), ("L", "السجل"), ("F10", "قائمة الطاولة"), ("F1", "كيفية اللعب"), ("Esc", "رجوع أو إغلاق"), ("Ctrl 1 … 7", "صفحات البرنامج"), ("Q", "اللعب السريع من الرئيسية"), ("D", "طلب التعادل في الشطرنج"), ("R", "الاستسلام في الشطرنج"), ("Shift F10", "خيارات إضافية للعنصر"),
    };
}
