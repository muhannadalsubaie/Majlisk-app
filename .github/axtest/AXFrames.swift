import XCTest

/// يفتح كل لعبة (وضع العرض) ويطبع مربع كل عنصر كما يشوفه قارئ الشاشة. التحليل في ax-check.py
final class AXFrames: XCTestCase {
    func testFrames() throws {
        continueAfterFailure = true
        let path = Bundle(for: AXFrames.self).path(forResource: "screens", ofType: "txt")!
        for screen in try String(contentsOfFile: path, encoding: .utf8).split(whereSeparator: \.isWhitespace) {
            let app = XCUIApplication()
            let order = "/tmp/axorder-\(ProcessInfo.processInfo.environment["SIMULATOR_UDID"] ?? "x")-\(screen).txt"
            // «الشاشة@1»: نسخة مقارنة من لوحة الأزرار (BarContain)
            let part = screen.split(separator: "@")
            app.launchArguments = ["-axVar", part.count > 1 ? String(part[1]) : "", "-demo", String(part[0]), "-demoColor", "0", "-demoBg", "0", "-axOrder", order]
            try? FileManager.default.removeItem(atPath: order)
            app.launch()
            Thread.sleep(forTimeInterval: 4)
            guard let root = try? app.snapshot() else { print("AX|\(screen)|FAILED"); continue }
            let f = root.frame
            print("AX|\(screen)|screen|\(f.minX),\(f.minY),\(f.width),\(f.height)|")
            walk(root, String(screen))
            // الترتيب من داخل التطبيق: ننتظر آخر كتابة (بعد ما اشتغلت شجرة الوصول)
            Thread.sleep(forTimeInterval: 5)
            for l in ((try? String(contentsOfFile: order, encoding: .utf8)) ?? "FAILED").split(separator: "\n") { print("ORD|\(screen)|\(l)") }
            // رأي النظام نفسه: الزر ينلمس في مكانه؟
            for l in ["باس", "نزّل المحدد", "ارمِ المحدد"] { let b = app.buttons[l].firstMatch; if b.exists { print("HITTABLE|\(screen)|\(l)|\(b.isHittable)|\(b.frame)") } }
            let a = XCTAttachment(screenshot: app.screenshot()); a.lifetime = .keepAlways; add(a)
        }
    }
    private func walk(_ e: XCUIElementSnapshot, _ screen: String) {
        if !e.label.isEmpty && e.elementType != .application && e.elementType != .window {
            let f = e.frame
            print("AX|\(screen)|\(e.elementType.rawValue)|\(f.minX),\(f.minY),\(f.width),\(f.height)|\(e.label.replacingOccurrences(of: "\n", with: " "))")
            // العنصر اللي له اسم يغطي اللي داخله
            return
        }
        for c in e.children { walk(c, screen) }
    }
}
