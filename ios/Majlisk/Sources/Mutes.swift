import Foundation

/// الكتم الشخصي: تكتم لاعب عنك أنت بس (صوته وكتابته) في كل الطاولات، والباقين يسمعونه عادي.
/// يتحفظ على جوالك (المعرّف مع الاسم عشان تشوفهم في الإعدادات وتلغي الكتم)
final class Mutes: ObservableObject {
    static let shared = Mutes()
    private let lock = NSLock()
    private var store: [String: String]
    @Published private(set) var list: [String: String]
    /// لاعبين مباراة البطولة اللي أنت لاعب فيها: ما ينكتمون عنك (اللاعبين ما يكتمون بعض في البطولات)
    private var exemptSet: Set<String> = []

    private init() {
        let d = (UserDefaults.standard.dictionary(forKey: "mutes") as? [String: String]) ?? [:]
        store = d; list = d
    }

    func has(_ uid: String) -> Bool { lock.lock(); defer { lock.unlock() }; return store[uid] != nil }
    /// مكتوم عندك الحين (إلا لو كلكم لاعبين في نفس مباراة البطولة)
    func isMuted(_ uid: String) -> Bool {
        lock.lock(); defer { lock.unlock() }
        return !uid.isEmpty && store[uid] != nil && !exemptSet.contains(uid)
    }

    func setExempt(_ s: Set<String>) {
        lock.lock(); let changed = exemptSet != s; exemptSet = s; lock.unlock()
        if changed { Voice.shared.refreshMutes() }
    }

    func set(_ uid: String, name: String, on: Bool) {
        guard !uid.isEmpty, !uid.hasPrefix("bot-"), uid != "system" else { return }
        lock.lock()
        if on { store[uid] = name } else { store[uid] = nil }
        let copy = store
        lock.unlock()
        UserDefaults.standard.set(copy, forKey: "mutes")
        DispatchQueue.main.async { self.list = copy }
        Voice.shared.refreshMutes()
    }
}
