import SwiftUI
import WebKit

/// صفحة «كيفية اللعب» تنفتح داخل التطبيق (بدون متصفح)، ومحتواها من الموقع فيتحدث بدون تحديث التطبيق
final class HowTo: ObservableObject {
    static let shared = HowTo()
    @Published var open: URL?
}

struct HowToView: View {
    let url: URL
    var title = "كيفية اللعب"
    let onClose: () -> Void
    var body: some View {
        ZStack {
            Palette.green800.ignoresSafeArea()
            VStack(spacing: 0) {
                HStack(spacing: 8) {
                    TopBarBack(tabRoot: false, action: onClose)
                    Text(trSpoken(title)).font(.system(size: fs(21), weight: .bold)).foregroundColor(Palette.gold).accessibilityAddTraits(.isHeader)
                        .multilineTextAlignment(.center).frame(maxWidth: .infinity, alignment: .center)
                    Color.clear.frame(width: 44, height: 44).accessibilityHidden(true)
                }.padding(.horizontal, 16).padding(.vertical, 8)
                HowToWeb(url: url)
            }
        }
        .environment(\.layoutDirection, I18n.direction)
        .accessibilityAddTraits(.isModal)
    }
}

private struct HowToWeb: UIViewRepresentable {
    let url: URL
    func makeCoordinator() -> Coordinator { Coordinator(host: url.host) }
    func makeUIView(context: Context) -> WKWebView {
        let cfg = WKWebViewConfiguration()
        cfg.defaultWebpagePreferences.allowsContentJavaScript = false
        let w = WKWebView(frame: .zero, configuration: cfg)
        w.isOpaque = false
        w.backgroundColor = UIColor(red: 0x0a / 255.0, green: 0x22 / 255.0, blue: 0x19 / 255.0, alpha: 1)
        w.navigationDelegate = context.coordinator
        // بلغة التطبيق لو فيه نسخة مترجمة داخل التطبيق، وروابطها على مجلد لغتها في الموقع
        let lang = I18n.shared.lang, name = url.deletingPathExtension().lastPathComponent
        if lang != "ar", let f = Bundle.main.url(forResource: name, withExtension: "html", subdirectory: "HowTo/\(lang)"),
           let html = try? String(contentsOf: f, encoding: .utf8), var c = URLComponents(url: url, resolvingAgainstBaseURL: false) {
            c.path = "/howto/\(lang)/\(name).html"
            w.loadHTMLString(html, baseURL: c.url ?? url)
            return w
        }
        // النسخة اللي داخل التطبيق دائماً (تفتح على طول، مع النت وبدونه). الموقع بس لو الصفحة مو موجودة فيه
        if let f = Bundle.main.url(forResource: url.deletingPathExtension().lastPathComponent, withExtension: "html", subdirectory: "HowTo"),
           let html = try? String(contentsOf: f, encoding: .utf8) {
            w.loadHTMLString(html, baseURL: url)
            return w
        }
        var req = URLRequest(url: url); req.timeoutInterval = 4
        URLSession.shared.dataTask(with: req) { data, resp, _ in
            var html: String? = nil
            if (resp as? HTTPURLResponse)?.statusCode == 200, let data, let t = String(data: data, encoding: .utf8), t.contains("<h1>كيفية اللعب") || t.contains("<h1>دليل استخدام") { html = t }
            if html == nil, let f = Bundle.main.url(forResource: url.deletingPathExtension().lastPathComponent, withExtension: "html", subdirectory: "HowTo") {
                html = try? String(contentsOf: f, encoding: .utf8)
            }
            DispatchQueue.main.async { if let html { w.loadHTMLString(html, baseURL: url) } }
        }.resume()
        return w
    }
    func updateUIView(_ w: WKWebView, context: Context) {}
    final class Coordinator: NSObject, WKNavigationDelegate {
        let host: String?
        init(host: String?) { self.host = host }
        /// الصفحة من ملفات التطبيق: /guide.html و/howto/<لعبة>.html و/howto/<لغة>/<صفحة>.html
        static func bundled(_ u: URL) -> String? {
            let parts = u.path.split(separator: "/").map(String.init).filter { $0 != "howto" }
            guard let last = parts.last else { return nil }
            let dir = (["HowTo"] + parts.dropLast()).joined(separator: "/")
            guard let f = Bundle.main.url(forResource: (last as NSString).deletingPathExtension, withExtension: "html", subdirectory: dir) else { return nil }
            return try? String(contentsOf: f, encoding: .utf8)
        }
        // الروابط داخل الصفحة (المحتويات والرجوع للدليل) تفتح هنا، وأي موقع ثاني (حساباتنا والمتجر) يفتح برا
        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            let u = action.request.url
            let inside = u?.host == host || u?.scheme == "about"
            if !inside, action.navigationType == .linkActivated, let u, u.scheme == "https" { UIApplication.shared.open(u) }
            // روابط الدليل وصفحات الألعاب بينها: من النسخة اللي داخل التطبيق (تفتح بدون نت)
            if inside, action.navigationType == .linkActivated, let u, u.pathExtension == "html", u.path != webView.url?.path, let html = Self.bundled(u) {
                decisionHandler(.cancel)
                webView.loadHTMLString(html, baseURL: u)
                return
            }
            decisionHandler(inside ? .allow : .cancel)
        }
    }
}
