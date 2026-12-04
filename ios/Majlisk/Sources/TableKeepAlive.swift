import AVFoundation
import UIKit

/**
 * يبقي الطاولة متصلة والتطبيق في الخلفية (والشاشة مفتوحة): iOS يوقف التطبيق بعد ثواني من الخروج منه
 * إلا لو فيه صوت شغّال، فنشغّل صوت صامت متكرر ما دام فيه طاولة مفتوحة.
 * لما تنقفل الشاشة نوقفه: iOS يوقف التطبيق، والخادم ينتظرك ٣ دقائق قبل ما يطلعك أو يقفل الطاولة.
 */
final class TableKeepAlive {
    static let shared = TableKeepAlive()
    private var tables = 0
    private var background = false
    private var locked = false
    private var player: AVAudioPlayer?

    private init() {
        let nc = NotificationCenter.default
        nc.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in self?.background = true; self?.update() }
        nc.addObserver(forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main) { [weak self] _ in self?.background = false; self?.update() }
        nc.addObserver(forName: UIApplication.protectedDataWillBecomeUnavailableNotification, object: nil, queue: .main) { [weak self] _ in self?.locked = true; self?.update() }
        nc.addObserver(forName: UIApplication.protectedDataDidBecomeAvailableNotification, object: nil, queue: .main) { [weak self] _ in self?.locked = false; self?.update() }
    }

    /** تُستدعى مع فتح اتصال طاولة (true) وإغلاقه (false) */
    func table(_ on: Bool) {
        DispatchQueue.main.async {
            self.tables = max(0, self.tables + (on ? 1 : -1))
            self.update()
        }
    }

    private func update() {
        let want = tables > 0 && background && !locked
        if want, player == nil {
            try? AVAudioSession.sharedInstance().setActive(true, options: [])
            let p = try? AVAudioPlayer(data: Self.silence)
            p?.numberOfLoops = -1
            p?.volume = 0
            p?.play()
            player = p
        } else if !want, let p = player {
            p.stop()
            player = nil
        }
    }

    /** ثانية صمت (WAV أحادي 8 كيلوهرتز 16 بت) */
    private static let silence: Data = {
        let rate: UInt32 = 8000, samples = rate
        let dataSize = samples * 2
        var d = Data()
        func u32(_ v: UInt32) { var x = v.littleEndian; d.append(Data(bytes: &x, count: 4)) }
        func u16(_ v: UInt16) { var x = v.littleEndian; d.append(Data(bytes: &x, count: 2)) }
        d.append("RIFF".data(using: .ascii)!); u32(36 + dataSize); d.append("WAVE".data(using: .ascii)!)
        d.append("fmt ".data(using: .ascii)!); u32(16); u16(1); u16(1); u32(rate); u32(rate * 2); u16(2); u16(16)
        d.append("data".data(using: .ascii)!); u32(dataSize)
        d.append(Data(count: Int(dataSize)))
        return d
    }()
}
