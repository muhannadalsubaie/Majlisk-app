import XCTest

/// يفتح كل لعبة (وضع العرض) ويطبع مربع كل عنصر كما يشوفه قارئ الشاشة. التحليل في ax-check.py
final class AXFrames: XCTestCase {
    func testFrames() throws {
        continueAfterFailure = true
        let path = Bundle(for: AXFrames.self).path(forResource: "screens", ofType: "txt")!
        for screen in try String(contentsOfFile: path, encoding: .utf8).split(whereSeparator: \.isWhitespace) {
            let app = XCUIApplication()
            app.launchArguments = ["-demo", String(screen), "-demoColor", "0", "-demoBg", "0"]
            app.launch()
            Thread.sleep(forTimeInterval: 4)
            guard let root = try? app.snapshot() else { print("AX|\(screen)|FAILED"); continue }
            let f = root.frame
            print("AX|\(screen)|screen|\(f.minX),\(f.minY),\(f.width),\(f.height)|")
            walk(root, String(screen))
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
