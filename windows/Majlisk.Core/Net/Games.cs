namespace Majlisk;
public static class Games
{
    public static readonly Dictionary<string, string> Names = new() { ["baloot"] = "بلوت", ["domino"] = "دومينو", ["jackaroo"] = "جاكارو", ["ludo"] = "لودو", ["tarneeb"] = "طرنيب", ["trix"] = "تريكس", ["konkan"] = "كنكان", ["shayeb"] = "شايب", ["chess"] = "شطرنج", ["lono"] = "لونو", ["n99"] = "99", ["farkle"] = "فاركل", ["scopa"] = "سكوبا", ["pool"] = "بلياردو" };
    public static readonly string[] Main = { "baloot", "domino", "jackaroo", "ludo" }, Beta = { "tarneeb", "trix", "konkan", "shayeb" }, New = { "chess", "pool", "lono", "n99", "farkle", "scopa" };
    public static string Name(string k) => Names.GetValueOrDefault(k, "بلوت");
    /// <summary>بدون نت كل الألعاب مفتوحة، ومع النت اللي يفتحه الخادم</summary>
    public static IEnumerable<string> Shown => Main.Concat(Beta).Concat(New.Where(g => !Net.Online || Features.New.Contains(g)));
    public static string Title(string kind, string? variant)
    {
        var b = Name(kind);
        return kind switch
        {
            "jackaroo" when variant == "complex" => b + " كمبلكس",
            "trix" => b + (variant is "complex" or "cteams" ? " كمبلكس" : "") + (variant is "teams" or "cteams" ? " فرق" : ""),
            "ludo" or "konkan" or "lono" when variant == "teams" => b + " فرق",
            "n99" => variant == "tricks" ? "99 المجلس" : variant == "move" ? "99 الحركة" : "99 كلاسيك",
            "pool" when variant == "practice" => b + " تدريب",
            "scopa" when variant == "spanish" => "سكوبا الإسبانية",
            _ => b,
        };
    }
    public static string Priced(string s, int coins) => Session.IsPro ? s : $"{s} ({coins} 🪙)";
    public static string PricedSpoken(string s) => Session.IsPro ? s : s + "، عملة واحدة";
    public static readonly string[] Levels = { "مبتدئ", "متوسط", "متقدم", "محترف", "خبير", "نابغة" };
    public static string LimitLabel(int s) => s == 0 ? "بدون وقت" : s + " ثانية";
    public static string ChessLabel(int m) => m == 0 ? "بدون ساعة" : m + " دقيقة";
    public static readonly Dictionary<string, string> TableErrors = new()
    {
        ["needs-update"] = "يجب تحديث التطبيق للانضمام", ["not-enough-coins"] = "رصيدك من العملات لا يكفي", ["no-username"] = "اختر اسم مستخدم أولاً", ["table-full"] = "الطاولة ممتلئة", ["banned"] = "مالك الطاولة حظرك من هذه الطاولة",
        ["join-rejected"] = "رفض مالك الطاولة طلب انضمامك، تقدر تدخل بدعوة منه أو بعد نصف ساعة من طلبك", ["banned-by-owner"] = "مالك هذه الطاولة حظرك، فلا يمكنك دخول طاولاته", ["friends-only"] = "صاحب الطاولة مفعّل خصوصية اللاعب: طاولته للأصدقاء فقط",
        ["kicked"] = "أُخرجت من هذه الطاولة، ويمكنك العودة إليها بعد ساعة من طردك، أو قبلها بدعوة من مالكها. يمكنك دخول أي طاولة أخرى الآن", ["not-found"] = "الطاولة غير موجودة", ["not-a-member"] = "لست عضواً في هذه الطاولة",
        ["private"] = "هذه طاولة خاصة — تحتاج دعوة من مالكها", ["tour-watch"] = "المشاهدة في هالبطولة للمدعوين بس", ["tour-wait"] = "الجولة لم تبدأ، حاول بعد قليل", ["not-owner"] = "هذا الإجراء لمالك الطاولة فقط", ["wrong-password"] = "كلمة المرور غير صحيحة",
        ["too-many-attempts"] = "محاولات كثيرة غلط، جرّب بعد ربع ساعة", ["password-required"] = "هذه الطاولة بكلمة مرور", ["bad-password"] = "كلمة المرور من 4 إلى 20 حرف", ["pro-only"] = "هذي الميزة للمشتركين في الباقة الاحترافية",
        ["bad-title-word"] = "اسم الطاولة فيه كلمة غير لائقة، اختر اسماً آخر", ["bad-title"] = "اسم الطاولة من حرفين إلى ٢٤ حرف: حروف وأرقام ومسافات", ["network"] = "تعذّر الاتصال بالإنترنت",
    };
    public static string Error(Exception e, string fallback) => TableErrors.GetValueOrDefault((e as ApiError)?.Code ?? "") ?? fallback;
}
