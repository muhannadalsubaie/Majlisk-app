import Foundation
import JavaScriptCore
import Network

/// حالة النت: تتحدث أول ما ينقطع أو يرجع.
/// بدون نت التطبيق يفتح عادي، والطاولات تصير محلية مع روبوتات (مجانية، بدون عملات ولا نقاط).
final class Net: ObservableObject {
    static let shared = Net()
    @Published private(set) var online = true
    private let monitor = NWPathMonitor()

    private init() {
        online = monitor.currentPath.status == .satisfied
        monitor.pathUpdateHandler = { [weak self] path in
            let on = path.status == .satisfied
            DispatchQueue.main.async { if self?.online != on { self?.online = on } }
        }
        monitor.start(queue: .global(qos: .utility))
    }
}

/// طاولة بدون نت: معرّفها «local:اللعبة:النوع»، و«:quick» = اللعب السريع (تبدأ على طول مع الروبوتات)
enum LocalTable {
    static let prefix = "local:"
    static func id(_ kind: String, _ variant: String) -> String { "\(prefix)\(kind):\(variant)" }
    static func quickId(_ kind: String) -> String { "\(prefix)\(kind):classic:quick" }
    static func isQuick(_ id: String) -> Bool { isLocal(id) && id.hasSuffix(":quick") }
    static func isLocal(_ id: String?) -> Bool { id?.hasPrefix(prefix) == true }
    static func parse(_ id: String) -> (kind: String, variant: String) {
        let p = id.dropFirst(prefix.count).split(separator: ":").map(String.init)
        return (p.first ?? "baloot", p.count > 1 ? p[1] : "classic")
    }
}

/// محرك الطاولة المحلي: نفس قوانين الخادم وروبوتاته (ملف JavaScript داخل التطبيق) على JavaScriptCore.
/// كل نداء يرجع رسائل بنفس شكل رسائل الخادم، وكم ملي ثانية للنداء الجاي (للروبوتات والمؤقتات، -1 = ما فيه).
/// كل النداءات على الخيط الرئيسي.
final class LocalEngine {
    static let shared = LocalEngine()
    private var ctx: JSContext?

    private func ensure() -> JSContext? {
        if let ctx { return ctx }
        guard let url = Bundle.main.url(forResource: "engine", withExtension: "js", subdirectory: "Local"),
              let src = try? String(contentsOf: url, encoding: .utf8), let c = JSContext() else { return nil }
        c.evaluateScript(src)
        ctx = c
        return c
    }

    private func call(_ fn: String, _ args: [Any]) -> (msgs: [String], next: Int) {
        guard let c = ensure(), let api = c.objectForKeyedSubscript("MajliskLocal") else { return ([], -1) }
        let out = api.invokeMethod(fn, withArguments: args)?.toString() ?? "[]"
        let next = api.invokeMethod("nextIn", withArguments: [])?.toInt32() ?? -1
        let msgs = (try? JSONSerialization.jsonObject(with: Data(out.utf8))) as? [String] ?? []
        return (msgs, Int(next))
    }

    func create(user: [String: Any], kind: String, variant: String, quick: Bool) -> (msgs: [String], next: Int) {
        let data = (try? JSONSerialization.data(withJSONObject: user)) ?? Data("{}".utf8)
        return call("create", [String(data: data, encoding: .utf8) ?? "{}", kind, variant, quick])
    }
    func message(_ raw: String) -> (msgs: [String], next: Int) { call("message", [raw]) }
    func tick() -> (msgs: [String], next: Int) { call("tick", []) }
    func close() { _ = ctx?.objectForKeyedSubscript("MajliskLocal")?.invokeMethod("close", withArguments: []) }
}

import SwiftUI

/// بدون نت: الزر باهت ومكتوب تحته «يحتاج إنترنت»، والضغط يقولها بس (ما يفتح شي)
let NEEDS_NET = "يحتاج إنترنت"

extension View {
    @ViewBuilder func needsNet(_ off: Bool, _ label: String) -> some View {
        if off {
            VStack(spacing: 2) {
                self.allowsHitTesting(false).accessibilityHidden(true)
                Text(tr(NEEDS_NET)).font(.system(size: fsT(10), weight: .bold)).foregroundColor(Palette.textDim).lineLimit(1).accessibilityHidden(true)
            }
            .opacity(0.45)
            .contentShape(Rectangle())
            .onTapGesture { Announcer.announce(NEEDS_NET) }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(tr("\(label)، \(NEEDS_NET)"))
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { Announcer.announce(NEEDS_NET) }
        } else {
            self
        }
    }
}
