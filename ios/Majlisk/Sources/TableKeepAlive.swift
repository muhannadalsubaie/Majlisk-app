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
        // تطبيق ثاني شغّل صوت (فيديو، أغاني، مكالمة) وقطع صوتنا: الصوت الصامت يوقف، وiOS يوقف التطبيق بعده
        // فتنقطع أصوات اللعب لين ترجع للتطبيق. أول ما يخلص القطع (أو يرجع النظام الصوت) نشغّله من جديد
        nc.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] n in
            guard let self, let raw = n.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
            if type == .ended { self.restart() }
            // ما وصل «انتهى»: نحاول بعد شوي (بعض التطبيقات ما ترسله)
            else { for d in [2.0, 6.0, 15.0] { DispatchQueue.main.asyncAfter(deadline: .now() + d) { [weak self] in self?.ensure() } } }
        }
        nc.addObserver(forName: AVAudioSession.mediaServicesWereResetNotification, object: nil, queue: .main) { [weak self] _ in self?.restart() }
        nc.addObserver(forName: AVAudioSession.silenceSecondaryAudioHintNotification, object: nil, queue: .main) { [weak self] _ in self?.ensure() }
    }

    /** الصوت الصامت لازم يكون شغّال (في الخلفية مع طاولة) وهو واقف: نرجّعه */
    func ensure() {
        DispatchQueue.main.async {
            guard self.tables > 0, self.background, !self.locked else { return }
            if self.player?.isPlaying != true { self.restart() }
        }
    }

    private func restart() {
        player?.stop()
        player = nil
        update()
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
            let session = AVAudioSession.sharedInstance()
            // ممكن تطبيق ثاني غيّر الإعداد: نرجّع وضع المزج (ما نوقف صوته ولا يوقف صوتنا)
            if session.category != .playback && session.category != .playAndRecord { try? session.setCategory(.playback, options: [.mixWithOthers]) }
            try? session.setActive(true, options: [])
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
