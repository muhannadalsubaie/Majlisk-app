namespace Majlisk;
/// <summary>قبل الدخول: تسجيل، تحقق البريد، الشروط، اسم المستخدم، والقفل لو الحساب مفتوح في جهاز ثاني</summary>
public static class Gates
{
    static bool _terms, _signup, _busy, _agree, _verified; static string _name = "", _mail = "", _pass = "", _err = "", _hint = ""; static IDisposable? _check, _poll; static long _sent; static int _n; static bool _browser;
    public static string Key()
    {
        if (Session.P != null && Auth.Uid == null && Demo) return ""; if (!Auth.SignedIn) { _terms = _verified = false; return !Net.Online && !_busy ? "offline" : "auth"; }
        if (Hub.Locked) return "locked"; if (Auth.NeedsVerification && !_verified) return "verify"; var p = Session.P; if (p is not { Loaded: true }) return "loading"; if (p.Terms < 1 && !_terms) return "terms"; return p.Username == "" ? "name" : "";
    }
    public static bool Demo;
    static void Poll() { if (_poll != null) return; void T() => _poll = App.After(4000, () => { if (Key() != "verify") { _poll = null; return; } App.Run(async () => { if (await Auth.CheckVerified()) App.Post(() => { _verified = true; Say.It("تم التحقق من بريدك"); Session.Changed(); }); }); T(); }); _sent = App.Now; T(); }
    static void Fail(string s) { _err = s; Say.Now(s); App.Draw(); }
    static void Go(Func<Task> f) { if (_busy) return; _busy = true; _err = ""; App.Draw(); App.Run(async () => { try { await f(); } catch (Exception e) { App.Post(() => Fail(Auth.Message(e))); } finally { App.Post(() => { _busy = false; _browser = false; App.Draw(); }); } }); }
    static N Lang() => U.Row(8, I18n.Langs.Select(l => (N?)U.Small(l.name, () => I18n.Set(l.code), gold: l.code == I18n.Lang).With(n => { n.Role = Role.Radio; n.Checked = l.code == I18n.Lang; })).ToArray()).With(n => n.Justify = A.Center);
    static void Checks(string v)
    {
        _name = v; _err = ""; _check?.Dispose(); var n = ++_n; if (v.Trim() == "") { _hint = ""; App.Draw(); return; } if (Usernames.Validate(v) is { } bad) { _hint = Usernames.Errors[bad]; App.Draw(); return; } _hint = "جارٍ التحقق…"; App.Draw();
        _check = App.After(450, () => App.Run(async () => { var r = await Api.PostPublic("/username/available", ("username", v)); App.Post(() => { if (n != _n) return; _hint = r.Bool("available") ? "✓ الاسم متاح" : Usernames.Errors.GetValueOrDefault(r.Str("error", "taken")) ?? Usernames.Errors["taken"]; Say.It(_hint); App.Draw(); }); }));
    }
    /// <summary>حقل الاسم مع فحصه (يستخدمه تغيير الاسم بعد)</summary>
    public static N?[] NameField(Action? submit = null) => new N?[] { U.Input("uname", "اسم المستخدم", _name, Checks, submit, 24), _hint == "" ? null : U.Txt(_hint, 14, _hint.StartsWith("✓") ? "#6fdc8c" : Th.Soft) };
    public static string NameValue => _name; public static void NameReset() { _name = _hint = ""; }
    static N Shell(string title, params N?[] c) => new N { Kind = K.Stack, Align = A.Center, Justify = A.Center }.Id("gate").Add(U.Scroll(U.Col(13, U.Row(0, U.Img("img/logo.png", 84, 84).With(n => { n.Radius = 18; n.Clip = true; })).With(n => n.Justify = A.Center), U.Head(title, 24).With(n => n.Center = true)).Add(c).P(30, 24).Look(Th.Side, Th.Edge(.4), 22)).With(n => { n.W = 520; n.Self = A.Center; n.MaxH = Frame.H - 20; }));
    public static N Build(string k)
    {
        var err = _err == "" ? null : Ui.Err(_err); var bye = U.Btn("تسجيل الخروج", Auth.SignedOut, on: !_busy);
        switch (k)
        {
            case "offline": return Shell("تحتاج إنترنت أول مرة", Ui.Body("سجّل دخولك مرة وحدة وأنت متصل، وبعدها تقدر تلعب مع الروبوتات بدون نت."), U.Btn("حاول مرة ثانية", Net.Check, gold: true));
            case "locked": return Shell("حسابك مفتوح في جهاز ثاني", Ui.Body("فتحت حسابك من جهاز ثاني، فتقفل هنا. حسابك ما تسجّل خروجه."), U.Btn("استخدم حسابي هنا", Hub.TakeOver, gold: true), Ui.Note("أي جهاز تفتح فيه التطبيق ياخذ الحساب على طول، والجهاز الثاني يتقفل."), bye);
            case "loading": return Shell("مجلسك", Ui.Body("جارٍ التحميل…"), bye);
            case "verify":
                Poll(); return Shell("تحقق من بريدك", Ui.Body($"أرسلنا رابط تحقق إلى {Auth.Email}. افتح الإيميل واضغط الرابط، ثم ارجع للتطبيق. إذا ما لقيته شوف مجلد الرسائل غير المرغوب فيها."), err,
                    U.Btn("تحققت", () => Go(async () => { if (await Auth.CheckVerified()) App.Post(() => { _verified = true; Say.It("تم التحقق من بريدك"); Session.Changed(); }); else App.Post(() => Fail("ما تم التحقق بعد. اضغط الرابط اللي في الإيميل ثم حاول مرة ثانية.")); }), gold: true, on: !_busy),
                    U.Btn("إعادة إرسال الرابط", () => { if (App.Now - _sent < 60_000) { Fail("انتظر دقيقة قبل إعادة الإرسال."); return; } Go(async () => { await Auth.SendVerification(); _sent = App.Now; Say.It($"أرسلنا الرابط مرة ثانية إلى {Auth.Email}"); }); }, on: !_busy), bye);
            case "terms":
                return Shell("الشروط والأحكام وسياسة الخصوصية", Ui.Body("أهلاً بك في مجلسك. قبل ما تكمل، اقرأ الشروط والأحكام وسياسة الخصوصية ووافق عليها."), U.Btn("📄 الشروط والأحكام", () => App.P.OpenUrl(Api.Site + "/terms.html")), U.Btn("🔒 سياسة الخصوصية", () => App.P.OpenUrl(Api.Site + "/privacy.html")),
                    U.Toggle("قرأت الشروط والأحكام وسياسة الخصوصية وأوافق عليها", _agree, v => { _agree = v; App.Draw(); }), err, U.Btn("أوافق وأكمل", () => Go(async () => { try { await Api.Post("/profile/terms", ("version", 1)); App.Post(() => { _terms = true; Session.Changed(); }); } catch { App.Post(() => Fail("تعذّر حفظ موافقتك، حاول مرة أخرى")); } }), gold: true, on: _agree && !_busy), bye);
            case "name":
                void Save() { if (Usernames.Validate(_name) is { } bad) { Fail(Usernames.Errors[bad]); return; } Go(async () => { await Api.Post("/profile/username", ("username", _name)); Say.It($"تم حجز اسم المستخدم {_name}"); }); }
                return Shell("اختر اسم المستخدم").With(s => s.C[0].C[0].Add(NameField(Save)).Add(err, U.Btn("تأكيد", Save, gold: true, on: !_busy), bye));
        }
        void In() => Go(async () =>
        {
            if (_pass == "") throw new ApiError("missing-password"); if (_signup) { var n = _name.Trim(); await Auth.SignUp(_name, _mail.Trim(), _pass); Say.It($"أهلاً {n}، حصلت على 30 عملة ترحيبية وشهر مجاني من الباقة الذهبية"); } else { await Auth.SignIn(_mail.Trim(), _pass); Say.It("تم تسجيل الدخول"); } App.Post(() => { _pass = ""; NameReset(); });
        });
        void Out(string p) { _browser = true; Go(async () => { await Auth.Browser(p); Say.It("تم تسجيل الدخول"); }); }
        var sh = Shell(_signup ? "حساب جديد" : "تسجيل الدخول", Lang()); var c = sh.C[0].C[0];
        if (_browser) return c.Add(Ui.Body("كمّل الدخول في المتصفح اللي انفتح، وبعدها ترجع هنا لحالك."), U.Btn("إلغاء", Auth.CancelBrowser)).With(_ => { }) == null ? sh : sh;
        if (_signup) c.Add(NameField());
        c.Add(U.Input("mail", "البريد الإلكتروني", _mail, v => _mail = v, max: 120).With(n => n.Ltr = true), U.Input("pass", "كلمة المرور", _pass, v => _pass = v, In, secret: true), err, U.Btn(_signup ? "إنشاء الحساب (+30 🪙)" : "دخول", In, gold: true, on: !_busy),
            U.Row(10, U.Btn("الدخول بحساب Google", () => Out("google"), on: !_busy, size: 15).Fl(), U.Btn("الدخول بحساب Apple", () => Out("apple"), on: !_busy, size: 15).Fl()),
            U.Btn(_signup ? "عندي حساب — تسجيل الدخول" : "ما عندي حساب — حساب جديد", () => { _signup = !_signup; _err = ""; Nav.Serial++; App.Draw(); }, on: !_busy, size: 15),
            _signup ? null : U.Btn("نسيت كلمة المرور", () => Go(async () => { await Auth.ResetPassword(_mail.Trim()); App.Post(() => Fail("أرسلنا رابط استعادة كلمة المرور إلى بريدك")); }), on: !_busy, size: 15), U.Txt("سياسة الخصوصية", 13, Th.Dim).With(n => n.Center = true).On(() => App.P.OpenUrl(Api.Site + "/privacy.html")).With(n => n.Role = Role.Link));
        return sh;
    }
}
