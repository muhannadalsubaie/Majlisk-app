import Foundation
import AVFoundation
import CallKit
import WebRTC

/**
 * المحادثة الصوتية للطاولة عبر Cloudflare Realtime (WebRTC) — نفس طريقة التطبيق الحالي:
 * كل شخص ينشر ميكروفونه في جلسة خاصة به، ويسحب أصوات بقية المنضمين إلى نفس الاتصال.
 * الخادم (غرفة الطاولة) يمرر الطلبات ويتحقق أن الشخص في الطاولة ويملك جلسته.
 * يبدأ الميكروفون مكتوماً دائماً (استماع فقط)، والكتم محلي دون إعادة تفاوض.
 * الصوت يمر عبر VoiceAudioDevice: ما يخفض أصوات اللعب ولا VoiceOver، حتى والميكروفون مفتوح.
 */
final class Voice: NSObject, ObservableObject, RTCPeerConnectionDelegate {
    enum Mode { case manual, auto, rejoin }
    static let shared = Voice()

    @Published private(set) var joined = false
    @Published private(set) var muted = true
    @Published private(set) var busy = false
    /// إعادة اتصال صامتة بعد انقطاع — الزر يبقى على حاله (لا يظهر "خارج المحادثة")
    @Published private(set) var reconnecting = false

    private lazy var factory: RTCPeerConnectionFactory = {
        RTCInitializeSSL()
        // الصوت من مكبر الجهاز (لا السماعة الصغيرة)، ويمتزج مع VoiceOver
        // سماعات البلوتوث بجودة الأغاني (A2DP) والميكروفون من الجوال، بدل جودة المكالمات الضعيفة
        let cfg = RTCAudioSessionConfiguration.webRTC()
        cfg.categoryOptions = [.defaultToSpeaker, .allowBluetoothA2DP, .mixWithOthers]
        // الاستماع بالوضع العادي: وضع المكالمات يخفض أصوات اللعب كثيراً
        cfg.mode = AVAudioSession.Mode.default.rawValue
        RTCAudioSessionConfiguration.setWebRTC(cfg)
        // جهاز صوت خاص: ما يخفض أصوات اللعب ولا VoiceOver (انظر VoiceAudioDevice)
        return RTCPeerConnectionFactory(encoderFactory: RTCDefaultVideoEncoderFactory(), decoderFactory: RTCDefaultVideoDecoderFactory(), audioDevice: audioDevice)
    }()
    private let audioDevice = VoiceAudioDevice()
    private var tableId: String?
    private var myUid = ""
    private var pc: RTCPeerConnection?
    private var mic: RTCAudioTrack?
    /// اللي يرسل صوت الميكروفون: نبدّل عليه المسار لما يتغير «وضع الميكروفون» (بدون إعادة اتصال)
    private var micSender: RTCRtpSender?
    /// إزالة الضجيج من التطبيق شغالة في مسار الميكروفون الحالي
    private var micNoiseSuppression = true

    /// مسار الميكروفون: إزالة الضجيج، وفلتر الأصوات المنخفضة (هواء/طنين)، وتوازن مستوى الصوت.
    /// إزالة الضجيج من التطبيق مربوطة بـ«وضع الميكروفون» في الجهاز: في الوضع العادي بس (عزل الصوت يعزله الجهاز، والطيف الواسع بدون عزل)
    private func makeMicTrack() -> RTCAudioTrack {
        micNoiseSuppression = VoiceAudioDevice.appNoiseSuppression
        let clean = ["googNoiseSuppression": micNoiseSuppression ? "true" : "false", "googHighpassFilter": "true", "googAutoGainControl": "true", "googEchoCancellation": "true"]
        let source = factory.audioSource(with: RTCMediaConstraints(mandatoryConstraints: clean, optionalConstraints: nil))
        return factory.audioTrack(with: source, trackId: "mic")
    }

    /// اللاعب غيّر «وضع الميكروفون» والميكروفون مفتوح: نبدّل المسار بمسار جديد بالإعداد الجديد على طول
    func micModeChanged() {
        queue.run { [self] in
            guard let old = mic, let sender = micSender, VoiceAudioDevice.appNoiseSuppression != micNoiseSuppression else { return }
            let track = makeMicTrack()
            track.isEnabled = old.isEnabled
            sender.track = track
            mic = track
        }
    }
    /// قناة بيانات صغيرة تخلّي الاتصال يقوم من أول لحظة (وأنت تسمع بس)، فتسمع الباقين بدون ما تفتح الميكروفون
    private var keep: RTCDataChannel?
    /// محاولات سحب فشلت: نعيدها بعد لحظة بدل ما ننتظر تغيّر قائمة المحادثة
    private var pullRetries = 0
    private var sessionId: String?
    /// من أسحب صوته: uid:session → mid
    private var pulled: [String: String] = [:]
    private var members: [VoiceMember] = []
    private var leaving = false
    /// كنت في المحادثة وما طلعت منها بنفسك: لو قطعتها مكالمة نرجعك لها بعد المكالمة
    private var wanted = false
    /// مكالمة أخذت الصوت منا: نرجع للمحادثة أول ما تخلص
    private var interrupted = false
    private var rejoining = false
    /// جلسة الصوت علقت عند الخدمة (سحب صوت لاعب ما كمل، فصارت ترفض أي طلب بعدها: «renegotiation is expected»):
    /// نبدأ جلسة جديدة ونفتح المايك فيها على طول، مرة وحدة بس
    private var openMicAfterRejoin = false
    /// محظور من المطوّر من فتح المايك (الخادم يقولها أول ما ينضم): يسمع بس
    private var micBanned = false
    private var micRecovered = false
    private var lastPullRejoin = Date.distantPast
    private func recoverMic() {
        if micRecovered { micRecovered = false; Announcer.announce("تعذّر فتح الميكروفون، حاول مرة أخرى"); return }
        micRecovered = true
        openMicAfterRejoin = true
        Announcer.announce("جاري إصلاح الاتصال الصوتي وفتح الميكروفون")
        DispatchQueue.main.async { self.rejoin() }
    }
    private var autoRetries = 0
    /// قلنا له إن المحادثة انقطعت: نقول له لما ترجع
    private var lostSaid = false
    private var missingTask: Task<Void, Never>?
    /// كل عمليات التفاوض متسلسلة (WebRTC لا يقبل عرضين في نفس اللحظة)
    private let queue = SerialQueue()

    private func set(joined: Bool? = nil, muted: Bool? = nil, busy: Bool? = nil) {
        DispatchQueue.main.async {
            if let joined { self.joined = joined }
            if let muted { self.muted = muted }
            if let busy { self.busy = busy }
        }
    }
    private var isJoined = false, isMuted = true, isBusy = false

    private func request(_ body: JSON) async throws -> JSON {
        try await Api.post("/tables/\(tableId ?? "")/voice", body)
    }
    private func desc(_ d: RTCSessionDescription) -> JSON {
        ["type": d.type == .offer ? "offer" : "answer", "sdp": d.sdp]
    }
    private func parseDesc(_ o: JSON?) -> RTCSessionDescription? {
        guard let o, let sdp = o["sdp"] as? String else { return nil }
        return RTCSessionDescription(type: o.str("type") == "offer" ? .offer : .answer, sdp: sdp)
    }

    private func update(joined: Bool? = nil, muted: Bool? = nil, busy: Bool? = nil) {
        if let joined { isJoined = joined }
        if let muted { isMuted = muted }
        if let busy { isBusy = busy }
        set(joined: joined, muted: muted, busy: busy)
    }

    /// الانضمام: جلسة استماع فقط بلا ميكروفون — لا يُطلب إذن الميكروفون حتى تفتحه بنفسك
    /** رمز قصير للخطأ: رمز الخادم، أو نوع الخطأ في الجهاز (مثل انقطاع الشبكة أو انتهاء المهلة) */
    static func errCode(_ error: Error) -> String {
        if let e = error as? ApiError { return e.code }
        let n = error as NSError
        return "\(n.domain) \(n.code)"
    }

    func join(_ id: String, uid: String, mode: Mode = .manual) {
        queue.run { [self] in
            if isJoined || isBusy { return }
            update(busy: true)
            tableId = id
            myUid = uid
            do {
                configureAudio(listening: true)
                let config = RTCConfiguration()
                config.iceServers = [RTCIceServer(urlStrings: ["stun:stun.cloudflare.com:3478"])]
                config.bundlePolicy = .maxBundle
                config.sdpSemantics = .unifiedPlan
                guard let conn = factory.peerConnection(with: config, constraints: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil), delegate: self) else { throw ApiError(code: "voice-failed") }
                pc = conn
                keep = conn.dataChannel(forLabel: "keep", configuration: RTCDataChannelConfiguration())
                let offer = try await conn.offer(for: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil))
                try await conn.setLocalDescription(offer)
                let r = try await request(["op": "session", "offer": desc(offer)])
                sessionId = r.str("sessionId")
                micBanned = !(r.strOrNil("micBanned") ?? "").isEmpty
                if let answer = parseDesc(r.obj("answer")) {
                    try await conn.setRemoteDescription(answer)
                } else {
                    // خادم قديم ما يرد على العرض: نتراجع عنه ونكمل بالطريقة السابقة
                    try? await conn.setLocalDescription(RTCSessionDescription(type: .rollback, sdp: ""))
                }
                members = members.filter { $0.uid != uid } + [VoiceMember(uid: uid, username: "", sessionId: sessionId!, muted: true, mic: false, blocked: false)]
                update(joined: true, muted: true, busy: false)
                wanted = true
                DispatchQueue.main.async { self.reconnecting = false }
                autoRetries = 0
                if mode != .rejoin { Announcer.announce("أنت في المحادثة الصوتية، والميكروفون مغلق") }
                else if lostSaid { Announcer.announce("رجعت للمحادثة الصوتية، والميكروفون مغلق") }
                lostSaid = false
            } catch {
                cleanup()
                let code = (error as? ApiError)?.code
                // الانضمام التلقائي يفشل بصمت، ويعيد المحاولة بعد قليل إن كان الخطأ عابراً
                // كان في المحادثة وانقطع (النت طوّل): نظل نحاول لين يرجع أو يطلع بنفسه. كان يطلع بعد ٣ محاولات بدون ما يدري
                let back = mode == .rejoin && wanted
                let retry = mode != .manual && code != "voice-not-configured" && code != "voice-limit" && (autoRetries < 3 || back)
                if !retry { DispatchQueue.main.async { self.reconnecting = false } }
                if retry {
                    autoRetries += 1
                    let wait = UInt64(5_000_000_000 * min(autoRetries, 4))
                    if back && autoRetries == 2 && !lostSaid { lostSaid = true; Announcer.announce("انقطعت المحادثة الصوتية، جاري إرجاعك لها") }
                    Task { try? await Task.sleep(nanoseconds: wait); if !self.isJoined && self.tableId == id && (mode != .rejoin || self.wanted) { self.join(id, uid: uid, mode: mode) } }
                }
                if mode == .manual {
                    Announcer.announce(code == "voice-not-configured" ? "المحادثة الصوتية غير مفعّلة بعد"
                        : code == "voice-limit" ? "المحادثة الصوتية وصلت لحدها هذا الشهر، وترجع بداية الشهر الجاي"
                        : "تعذّر الانضمام للمحادثة الصوتية، حاول مرة أخرى. رمز الخطأ: \(Self.errCode(error))")
                }
                return
            }
            self.syncNow()
            // بعد جلسة جديدة بسبب تعليق الجلسة القديمة: نفتح المايك اللي طلبه
            if mode == .rejoin && openMicAfterRejoin {
                openMicAfterRejoin = false
                DispatchQueue.main.async { self.setMuted(false) }
            }
        }
    }

    func leave(quiet: Bool = false) {
        wanted = false
        interrupted = false
        lostSaid = false
        if isJoined { leaving = true } else { DispatchQueue.main.async { self.reconnecting = false } }
        queue.run { [self] in
            defer { leaving = false }
            if !isJoined { return }
            _ = try? await request(["op": "leave"])
            cleanup()
            if !quiet { Announcer.announce("أنت خارج المحادثة الصوتية") }
        }
    }

    /// عند الخروج من شاشة الطاولة: نغادر المحادثة بهدوء
    func dispose() { leave(quiet: true) }

    /// فتح/كتم الميكروفون. أول فتح يطلب إذن الميكروفون وينشره في الجلسة
    func setMuted(_ m: Bool) {
        guard isJoined else { return }
        // كتمه مالك الطاولة (أو حظره المطوّر من الصوت): لا يستطيع فتح الميكروفون
        if !m && members.first(where: { $0.uid == myUid })?.blocked == true {
            Announcer.announce("مايكك مقفول، ما تقدر تفتحه الحين"); return
        }
        if let mic {
            let sid = sessionId
            if m {
                // القفل فوري
                mic.isEnabled = false
                audioDevice.setTalking(false)
                update(muted: true)
                DispatchQueue.main.async { Sounds.shared.micToggle(false) }
                Announcer.announce("الميكروفون مغلق")
                Task { [self] in _ = try? await request(["op": "mute", "sessionId": sid ?? "", "muted": true]) }
                return
            }
            // الفتح فوري: المحظور من المطوّر عرفناه من أول ما انضم (والمكتوم من المالك فوق)، فما ننتظر الخادم
            if micBanned { DispatchQueue.main.async { TableNotice.shared.show("أنت ممنوع من المحادثة الصوتية") }; return }
            mic.isEnabled = true
            audioDevice.setTalking(true)
            update(muted: false)
            DispatchQueue.main.async { Sounds.shared.micToggle(true) }
            Announcer.announce("الميكروفون مفتوح")
            // نبلّغ الخادم بالخلفية (عشان البقية يشوفونه فاتح)
            Task { [self] in
                do {
                    _ = try await request(["op": "mute", "sessionId": sid ?? "", "muted": false])
                    await MainActor.run { micRecovered = false }
                } catch {
                    let code = (error as? ApiError)?.code
                    await MainActor.run {
                        if code == "voice-banned" || code == "voice-blocked" {
                            // انحظر أو انكتم بعد ما انضم: نقفله على طول
                            mic.isEnabled = false
                            audioDevice.setTalking(false)
                            update(muted: true)
                            if code == "voice-banned" { micBanned = true; TableNotice.shared.show("أنت ممنوع من المحادثة الصوتية") }
                            else { Announcer.announce("مايكك مقفول، ما تقدر تفتحه الحين") }
                        } else if code == "bad-session" || code == "not-a-member" {
                            // الخادم ما عرف جلستنا (تغيّرت): البقية ما يسمعونه، فجلسة جديدة ونفتح المايك فيها.
                            // انقطاع نت عابر: المايك يبقى مفتوح
                            recoverMic()
                        }
                    }
                }
            }
            return
        }
        if m { return }
        if micBanned { DispatchQueue.main.async { TableNotice.shared.show("أنت ممنوع من المحادثة الصوتية") }; return }
        queue.run { [self] in
            guard let conn = pc, sessionId != nil, mic == nil else { return }
            update(busy: true)
            let granted = await withCheckedContinuation { c in AVAudioSession.sharedInstance().requestRecordPermission { c.resume(returning: $0) } }
            if !granted {
                update(muted: true, busy: false)
                Announcer.announce("لم يُسمح باستخدام الميكروفون. فعّله من إعدادات الجهاز للتطبيق")
                return
            }
            do {
                configureAudio(listening: false)
                // تنقية صوت الميكروفون: إزالة الضجيج، وفلتر الأصوات المنخفضة (هواء/طنين)، وتوازن مستوى الصوت
                // إزالة الضجيج من التطبيق مربوطة بـ«وضع الميكروفون» في الجهاز: في الوضع العادي بس (عزل الصوت يعزله الجهاز، والطيف الواسع بدون عزل)
                let track = makeMicTrack()
                mic = track
                let initTx = RTCRtpTransceiverInit()
                initTx.direction = .sendOnly
                guard let tx = conn.addTransceiver(with: track, init: initTx) else { throw ApiError(code: "voice-failed") }
                let offer = VoiceSaver.sdp(try await conn.offer(for: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil)))
                try await conn.setLocalDescription(offer)
                let r = try await request(["op": "publish", "sessionId": sessionId ?? "", "offer": desc(offer), "mid": tx.mid])
                // الخادم أنشأ جلسة جديدة (انتهت جلسة الاستماع لخمولها)
                if let s = r.strOrNil("sessionId"), !s.isEmpty { sessionId = s }
                guard let answer = parseDesc(r.obj("answer")) else { throw ApiError(code: "voice-failed") }
                try await conn.setRemoteDescription(VoiceSaver.sdp(answer))
                VoiceSaver.capBitrate(tx.sender)
                micSender = tx.sender
                update(muted: false, busy: false)
                micRecovered = false
                DispatchQueue.main.async { Sounds.shared.micToggle(true) }
                Announcer.announce("الميكروفون مفتوح")
            } catch {
                mic?.isEnabled = false
                mic = nil
                update(muted: true, busy: false)
                // حظر المطوّر من المحادثة الصوتية: رسالة واضحة على الشاشة
                let code = (error as? ApiError)?.code
                if code == "voice-banned" { micBanned = true; DispatchQueue.main.async { TableNotice.shared.show("أنت ممنوع من المحادثة الصوتية") } }
                else if code == "voice-blocked" { Announcer.announce("مايكك مقفول، ما تقدر تفتحه الحين") }
                // غالباً الجلسة علقت عند الخدمة: جلسة جديدة ونعيد المحاولة مرة وحدة
                else { recoverMic() }
            }
        }
    }

    /// تغيّر الكتم الشخصي: نسكّر صوت المكتوم أو نرجع نسحبه
    func refreshMutes() { guard isJoined, !isBusy else { return }; syncNow() }

    /// يطابق الأصوات المسحوبة مع قائمة المنضمين: يسحب الجدد ويغلق من غادر
    func sync(_ list: [VoiceMember], table: String? = nil) {
        if let table, table != tableId { return }
        // نفس القائمة: ما تغيّر شي (إلا لو فيه سحب فشل ينتظر إعادة المحاولة)
        if list == members && pullRetries == 0 && table != nil { return }
        members = list
        guard isJoined, !isBusy else { return }
        // لسنا في قائمة الخادم: قد تكون حالة قديمة، أو أخرجنا الخادم فعلاً — نتحقق بعد مهلة ثم نعود مكتومين
        if !members.contains(where: { $0.uid == myUid }) {
            if !leaving && missingTask == nil {
                missingTask = Task {
                    try? await Task.sleep(nanoseconds: 4_000_000_000)
                    self.missingTask = nil
                    if self.isJoined && !self.isBusy && !self.leaving && !self.members.contains(where: { $0.uid == self.myUid }) { self.rejoin() }
                }
            }
            return
        }
        missingTask?.cancel(); missingTask = nil
        // كتمني المالك (أو حظرني المطوّر من الصوت) وميكروفوني مفتوح: نغلقه فوراً
        if members.first(where: { $0.uid == myUid })?.blocked == true, let mic, !isMuted {
            mic.isEnabled = false
            audioDevice.setTalking(false)
            update(muted: true)
            Announcer.announce("انقفل مايكك في المحادثة الصوتية")
        }
        syncNow()
    }

    private func syncNow() {
        queue.run { [self] in
            guard let conn = pc, sessionId != nil else { return }
            // المفتاح uid + الجلسة: من أعاد الانضمام بجلسة جديدة نسحب صوته من جديد
            var others: [String: VoiceMember] = [:]
            for m in members where m.uid != myUid && m.mic && !m.blocked && !Mutes.shared.isMuted(m.uid) { others["\(m.uid):\(m.sessionId)"] = m }
            let gone = pulled.keys.filter { others[$0] == nil }
            if !gone.isEmpty {
                let mids = gone.compactMap { pulled.removeValue(forKey: $0) }
                _ = try? await request(["op": "close", "sessionId": sessionId ?? "", "mids": mids])
            }
            var failed = false
            // الخدمة تبي الاتصال قايم قبل ما نسحب أي صوت («Session appears to be disconnected»): ننتظره شوي
            for _ in 0..<25 where conn.connectionState != .connected { try? await Task.sleep(nanoseconds: 200_000_000) }
            for (key, m) in others where pulled[key] == nil {
                do {
                    // السحب: الخدمة ترسل عرض (مكان صوته) ونرد بجواب. أي عرض يرجع نجاوب عليه (حتى لو ما قالت لازم)
                    let r = try await request(["op": "pull", "sessionId": sessionId ?? "", "uid": m.uid])
                    if let s = r.strOrNil("sessionId"), !s.isEmpty { sessionId = s }
                    guard let mid = r.objs("tracks").first?.strOrNil("mid"), !mid.isEmpty else { failed = true; continue }
                    if let offer = parseDesc(r.obj("sessionDescription")), offer.type == .offer {
                        try await conn.setRemoteDescription(offer)
                        let answer = try await conn.answer(for: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil))
                        try await conn.setLocalDescription(answer)
                        _ = try await request(["op": "renegotiate", "sessionId": sessionId ?? "", "answer": desc(answer)])
                    }
                    // ما نحسبه مسحوباً إلا بعد ما ينجح كله: لو فشل نعيد المحاولة
                    pulled[key] = mid
                } catch { failed = true }
            }
            if failed && pullRetries < 5 {
                pullRetries += 1
                Task { try? await Task.sleep(nanoseconds: 3_000_000_000); if self.isJoined { self.syncNow() } }
            } else if !failed { pullRetries = 0 }
            else if Date().timeIntervalSince(lastPullRejoin) > 120 {
                // ٥ محاولات فشلت: الجلسة علقت عند الخدمة، نبدأ جلسة جديدة (مرة كل دقيقتين بالكثير)
                lastPullRejoin = Date()
                pullRetries = 0
                // كان مايكه مفتوح: يرجع مفتوح في الجلسة الجديدة
                openMicAfterRejoin = mic != nil && !isMuted
                DispatchQueue.main.async { self.rejoin() }
            }
        }
    }

    /// بعد مكالمة هاتفية قد ينقطع اتصال الصوت: نصلحه عند العودة للتطبيق
    func onForeground() {
        if interrupted { resumeAfterCall(); return }
        guard isJoined, !isBusy else { return }
        if pc == nil || pc?.connectionState == .failed || pc?.connectionState == .closed { rejoin() }
    }

    private let callObserver = CXCallObserver()

    /// خلصت المكالمة: نرجعك للمحادثة الصوتية (الميكروفون مقفل) — الصوت كله انقطع وقتها فنعيد الاتصال من جديد
    private func resumeAfterCall() {
        guard interrupted else { return }
        if callObserver.calls.contains(where: { !$0.hasEnded }) { return }
        interrupted = false
        guard wanted, !leaving, tableId != nil else { return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { [self] in
            guard wanted, !leaving else { return }
            rejoin(force: true)
            Announcer.announce("رجعت للمحادثة الصوتية، والميكروفون مغلق")
        }
    }

    /**
     * شبكت السماعة السلكية أو فصلتها وأنت في المحادثة: الآيفون أحياناً يعلق على الميكروفون القديم فيطلع صوتك بعيد،
     * واللي يصلحها الطلوع والرجوع للمحادثة — فنسويها تلقائياً بهدوء، والميكروفون يرجع مثل ما كان (مفتوح أو مقفل)
     */
    private var wiredWork: DispatchWorkItem?
    private func wiredChanged(_ n: Notification) {
        guard let raw = n.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
              let reason = AVAudioSession.RouteChangeReason(rawValue: raw),
              reason == .newDeviceAvailable || reason == .oldDeviceUnavailable else { return }
        let wired: (AVAudioSessionRouteDescription) -> Bool = { r in
            r.outputs.contains { $0.portType == .headphones } || r.inputs.contains { $0.portType == .headsetMic }
        }
        let prev = n.userInfo?[AVAudioSessionRouteChangePreviousRouteKey] as? AVAudioSessionRouteDescription
        let now = AVAudioSession.sharedInstance().currentRoute
        guard wired(now) || (prev.map(wired) ?? false), isJoined, !leaving else { return }
        let micWasOpen = !muted
        wiredWork?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.wiredRejoin(micWasOpen: micWasOpen, attempt: 0) }
        wiredWork = work
        // شبه لحظي: نجمع التبليغات اللي تجي ورا بعض في نفس اللحظة بس (خُمس ثانية)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.2, execute: work)
    }

    /// الميكروفون اللي لازم يكون الحين: ميكروفون السماعة السلكية لو موصولة
    private var wiredMicMismatch: Bool {
        let s = AVAudioSession.sharedInstance()
        let wiredAvailable = s.availableInputs?.contains { $0.portType == .headsetMic } == true
        let onWired = s.currentRoute.inputs.contains { $0.portType == .headsetMic }
        return wiredAvailable != onWired
    }

    /// نعيد الاتصال، وبعده نتأكد إن الميكروفون صار الصحيح؛ لو الآيفون تأخر وعلق على القديم نعيده مرة ثانية
    private func wiredRejoin(micWasOpen: Bool, attempt: Int) {
        guard tableId != nil, !leaving else { return }
        rejoin(force: true)
        // بعد ما يرجع: الميكروفون مثل ما كان (لو كان مفتوح نفتحه)، وبعدها نتأكد إنه على ميكروفون السماعة
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { [weak self] in
            guard let self, !self.leaving else { return }
            guard micWasOpen else { return }
            if self.isJoined && self.muted { self.setMuted(false) }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { [weak self] in
                guard let self, !self.leaving, attempt < 1, self.wiredMicMismatch else { return }
                self.wiredRejoin(micWasOpen: micWasOpen, attempt: attempt + 1)
            }
        }
    }

    private func rejoin(force: Bool = false) {
        // وسط مكالمة: ما نرجع الحين (كنا ناخذ الصوت من المكالمة)، ننتظر لين تخلص
        if callObserver.calls.contains(where: { !$0.hasEnded }) { interrupted = true; return }
        if force { interrupted = false }
        guard !rejoining, !leaving, let id = tableId else { return }
        rejoining = true
        DispatchQueue.main.async { self.reconnecting = true }
        queue.run { [self] in
            cleanup()
            join(id, uid: myUid, mode: .rejoin)
            rejoining = false
        }
    }

    private func cleanup() {
        missingTask?.cancel(); missingTask = nil
        pulled.removeAll()
        keep?.close(); keep = nil
        pc?.close()
        pc = nil
        mic = nil
        micSender = nil
        sessionId = nil
        update(joined: false, muted: true, busy: false)
        configureAudio(listening: nil)
    }

    /// الميكروفون مفتوح (وضع التسجيل والتشغيل)
    private var micAudio = false

    override init() {
        super.init()
        NotificationCenter.default.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] n in
            self?.keepBluetooth()
            self?.wiredChanged(n)
        }
        // مكالمة قطعت الصوت: لما تخلص نرجعك للمحادثة الصوتية
        NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] n in
            guard let self, let raw = n.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt, let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
            switch type {
            case .began: if self.wanted { self.interrupted = true }
            case .ended: self.resumeAfterCall()
            @unknown default: break
            }
        }
    }

    /// iOS 27: لو اخترت من إعدادات الجوال ميكروفون السماعة، البلوتوث يحتاج وضع المكالمات (HFP)،
    /// وبدونه الصوت ينفصل من السماعة ويرجع لسماعة الجوال. نسمح فيه بس لما ينفصل فعلاً،
    /// فاللي يستخدم ميكروفون الجوال يبقى على جودة الأغاني (A2DP)
    private func keepBluetooth() {
        let s = AVAudioSession.sharedInstance()
        guard micAudio, !s.categoryOptions.contains(.allowBluetooth) else { return }
        let onHeadset = s.currentRoute.outputs.contains { [.headphones, .bluetoothA2DP, .bluetoothLE, .bluetoothHFP].contains($0.portType) }
        guard !onHeadset, let bt = s.availableInputs?.first(where: { $0.portType == .bluetoothHFP }) else { return }
        // نتذكر هالسماعة: المرة الجاية نفتح المايك عليها مباشرة بدون ما ينفصل الصوت أول
        var known = UserDefaults.standard.stringArray(forKey: "hfpHeadsets") ?? []
        if !known.contains(bt.portName) { known.append(bt.portName); UserDefaults.standard.set(known, forKey: "hfpHeadsets") }
        try? s.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetooth, .allowBluetoothA2DP, .mixWithOthers])
        try? s.setActive(true)
    }

    /// سماعة بلوتوث متصلة سبق إن احتاجت وضع المكالمات (مختار لها ميكروفون السماعة)
    private var knownHFPHeadset: Bool {
        let known = UserDefaults.standard.stringArray(forKey: "hfpHeadsets") ?? []
        return AVAudioSession.sharedInstance().availableInputs?.contains { $0.portType == .bluetoothHFP && known.contains($0.portName) } == true
    }

    /// الصوت من مكبر الجهاز، ويمتزج مع VoiceOver دون أن يخفضه أحدهما
    private func configureAudio(listening: Bool?) {
        let s = AVAudioSession.sharedInstance()
        micAudio = listening == false
        // الآيفون يوقف الاهتزاز وقت تسجيل المايك (اهتزاز كور البلياردو): نطلب منه يسمح فيه
        try? s.setAllowHapticsAndSystemSoundsDuringRecording(true)
        if listening == nil {
            try? s.setCategory(.playback, options: [.mixWithOthers])
            return
        }
        // استماع بس (الميكروفون ما انفتح): وضع الوسائط العادي، فالصوت يطلع من السماعتين (فوق وتحت) بجودة كاملة.
        // وضع المكالمات (يحتاجه الميكروفون) يطلّع الصوت من السماعة اللي تحت بس
        if listening == true {
            try? s.setCategory(.playback, mode: .default, options: [.mixWithOthers])
            try? s.setPreferredSampleRate(48_000)
            try? s.setActive(true)
            return
        }
        // استماع فقط (الميكروفون مقفل): الوضع العادي، فتبقى أصوات الورق والتعليق بصوتها الكامل.
        // الميكروفون مفتوح: وضع المكالمات (يلغي الصدى حتى لا يسمعك الباقون مرتين)، وهو يخفض الأصوات شوي
        // الوضع العادي دائماً: إلغاء الصدى من جهاز الصوت نفسه، ووضع المكالمات يخفض الأصوات
        let mode: AVAudioSession.Mode = .default
        let cfg = RTCAudioSessionConfiguration.webRTC()
        cfg.mode = mode.rawValue
        RTCAudioSessionConfiguration.setWebRTC(cfg)
        var opts: AVAudioSession.CategoryOptions = [.defaultToSpeaker, .allowBluetoothA2DP, .mixWithOthers]
        if knownHFPHeadset { opts.insert(.allowBluetooth) }
        try? s.setCategory(.playAndRecord, mode: mode, options: opts)
        // أعلى جودة: 48 كيلوهيرتز (نفس جودة صوت المحادثة Opus)، سلكية أو بلوتوث أو مكبر
        try? s.setPreferredSampleRate(48_000)
        try? s.setActive(true)
        keepBluetooth()
    }

    // ───── RTCPeerConnectionDelegate ─────
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange stateChanged: RTCSignalingState) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didAdd stream: RTCMediaStream) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didRemove stream: RTCMediaStream) {}
    func peerConnectionShouldNegotiate(_ peerConnection: RTCPeerConnection) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceConnectionState) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceGatheringState) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didGenerate candidate: RTCIceCandidate) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didRemove candidates: [RTCIceCandidate]) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didOpen dataChannel: RTCDataChannel) {}
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCPeerConnectionState) {
        // انقطع اتصال الصوت نفسه (تغيّر الشبكة، مكالمة): نعيد الانضمام مكتومين
        if newState == .failed && peerConnection === pc && isJoined && !leaving { rejoin() }
    }
}

/// ينفّذ المهام واحدة بعد الأخرى
final class SerialQueue {
    private var tail: Task<Void, Never>?
    func run(_ work: @escaping () async -> Void) {
        let prev = tail
        tail = Task { await prev?.value; await work() }
    }
}

/// توفير استهلاك الصوت (يقلل فاتورة خادم الصوت تقريباً 75%):
/// - DTX: الساكت ما يرسل صوت (إشارة صغيرة كل شوي بس)، ولما يتكلم يرجع الإرسال فوراً. السماع ما يتأثر.
/// - جودة 24 كيلوبت للكلام بدل الافتراضي.
/// للرجوع للإعدادات السابقة: enabled = false
enum VoiceSaver {
    static let enabled = true
    static let maxBitrateBps = 24_000

    static func sdp(_ d: RTCSessionDescription) -> RTCSessionDescription {
        enabled ? RTCSessionDescription(type: d.type, sdp: munge(d.sdp)) : d
    }

    /// يضيف usedtx و maxaveragebitrate لسطر fmtp حق Opus
    static func munge(_ sdp: String) -> String {
        guard let r = sdp.range(of: #"a=rtpmap:(\d+) opus/48000"#, options: [.regularExpression, .caseInsensitive]) else { return sdp }
        let pt = sdp[r].dropFirst("a=rtpmap:".count).prefix { $0.isNumber }
        let nl = sdp.contains("\r\n") ? "\r\n" : "\n"
        return sdp.components(separatedBy: nl).map { line -> String in
            guard line.hasPrefix("a=fmtp:\(pt) ") else { return line }
            let l = line.replacingOccurrences(of: #";?usedtx=\d"#, with: "", options: .regularExpression)
                .replacingOccurrences(of: #";?maxaveragebitrate=\d+"#, with: "", options: .regularExpression)
            return l + ";usedtx=1;maxaveragebitrate=\(maxBitrateBps)"
        }.joined(separator: nl)
    }

    static func capBitrate(_ sender: RTCRtpSender) {
        guard enabled else { return }
        let p = sender.parameters
        for e in p.encodings { e.maxBitrateBps = NSNumber(value: maxBitrateBps) }
        sender.parameters = p
    }
}
