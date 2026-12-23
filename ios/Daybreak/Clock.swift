import AlarmKit
import AppIntents
import SwiftUI
import AVFoundation
import UserNotifications

struct DaybreakMetadata: AlarmMetadata {}

final class ForegroundNotice: NSObject, UNUserNotificationCenterDelegate {
    static let shared = ForegroundNotice()
    static let opened = Notification.Name("daybreak.prompt.opened")

    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                didReceive response: UNNotificationResponse) async {
        await MainActor.run {
            NotificationCenter.default.post(name: Self.opened, object: response.notification.request.identifier)
        }
    }
}

struct StartMission: LiveActivityIntent {
    static var title: LocalizedStringResource = "Start wake-up missions"
    static var openAppWhenRun = true
    @Parameter(title: "Alarm") var key: String
    init() {}
    init(_ id: UUID) { key = id.uuidString }
    @MainActor func perform() async throws -> some IntentResult {
        if let id = UUID(uuidString: key) { Clock.shared.begin(id) }
        return .result()
    }
}

struct Wake: Codable, Identifiable {
    var id = UUID()
    let at: Date
    let snoozes: Int
    let count: Int
    var habit: String?
}

@MainActor
final class Clock: ObservableObject {
    static let shared = Clock()
    static let weekdays: [Locale.Weekday] = [.sunday,.monday,.tuesday,.wednesday,.thursday,.friday,.saturday]
    private let manager = AlarmManager.shared
    private let defaults = UserDefaults.standard
    private var audio: AVAudioPlayer?
    private let voice = AVSpeechSynthesizer()
    private var effects: Task<Void,Never>?
    @Published private(set) var alarms: [Routine] = []
    @Published private(set) var history: [Wake] = []
    @Published var ringing: Routine?
    @Published var error: String?
    @Published private(set) var saving = false

    private init() {
        UNUserNotificationCenter.current().delegate = ForegroundNotice.shared
        alarms = read("routines") ?? []
        history = read("history") ?? []
        if let id = defaults.string(forKey: "active"), let time = defaults.object(forKey: "started") as? Date,
           Date().timeIntervalSince(time) < 600, let item = alarms.first(where: { $0.id.uuidString == id }) {
            ringing = item
            play(item)
        }
    }

    private func read<T: Decodable>(_ key: String) -> T? {
        defaults.data(forKey: key).flatMap { try? JSONDecoder().decode(T.self, from: $0) }
    }

    private func persist() {
        defaults.set(try? JSONEncoder().encode(alarms), forKey: "routines")
        defaults.set(try? JSONEncoder().encode(history), forKey: "history")
    }

    private func schedule(_ item: Routine, deferred: Bool = false) async throws {
        guard try await manager.requestAuthorization() == .authorized else {
            throw NSError(domain: "Daybreak", code: 1, userInfo: [NSLocalizedDescriptionKey: "Allow alarms in Settings to schedule a wake-up."])
        }
        let id = deferred ? item.deferredID : item.id
        let timing: Alarm.Schedule
        if let date = deferred ? item.deferred : item.fixed {
            timing = .fixed(date)
        } else {
            let time = Alarm.Schedule.Relative.Time(hour: item.hour, minute: item.minute)
            let weekdays = item.days.sorted().map { Self.weekdays[$0 - 1] }
            timing = .relative(.init(time: time, repeats: weekdays.isEmpty ? .never : .weekly(weekdays)))
        }
        let open = AlarmButton(text: "Missions", textColor: .black, systemImageName: "sunrise.fill")
        let alert = AlarmPresentation.Alert(title: "\(item.name)",
            stopButton: AlarmButton(text: "Stop", textColor: .white, systemImageName: "stop.fill"),
            secondaryButton: open, secondaryButtonBehavior: .custom)
        let attributes = AlarmAttributes(presentation: AlarmPresentation(alert: alert),
                                         metadata: DaybreakMetadata(), tintColor: .orange)
        let config = AlarmManager.AlarmConfiguration<DaybreakMetadata>.alarm(
            schedule: timing, attributes: attributes, stopIntent: StartMission(id),
            secondaryIntent: StartMission(id), sound: .named(item.tone + ".wav"))
        _ = try await manager.schedule(id: id, configuration: config)
    }

    private func cancel(_ id: UUID) throws {
        if try manager.alarms.contains(where: { $0.id == id }) { try manager.cancel(id: id) }
    }

    func save(_ draft: Routine, remove: Bool = false) async -> Bool {
        guard !saving, draft.valid else { return false }
        let old = alarms.first { $0.id == draft.id }
        guard old?.protected(at: Date()) != true, ringing?.id != draft.id else {
            error = "This alarm is protected until the wake-up is finished."
            return false
        }
        saving = true
        defer { saving = false }
        var item = draft
        item.deferred = nil
        item.checkStart = nil
        item.snoozes = 0
        do {
            if !remove && item.enabled { try await schedule(item) }
            else { try cancel(item.id) }
            if old?.deferred != nil { try cancel(item.deferredID) }
            clearPrompt(item)
            alarms.removeAll { $0.id == item.id }
            if !remove { alarms.append(item) }
            persist()
            return true
        } catch {
            self.error = error.localizedDescription
            return false
        }
    }

    func observe() async {
        foreground()
        for await all in manager.alarmUpdates { receive(all) }
    }

    func foreground() {
        guard let all = try? manager.alarms else { return }
        receive(all)
        // iOS can remove alarms through system UI. Retire elapsed one-offs and
        // follow-ups, allowing time for the alert intent to reach the app first.
        let ids = Set(all.map(\.id))
        let cutoff = Date().addingTimeInterval(-120)
        var changed = false
        for index in alarms.indices {
            let item = alarms[index]
            guard item.id != ringing?.id else { continue }
            if let deadline = item.deferred, deadline < cutoff, !ids.contains(item.deferredID) {
                alarms[index].deferred = nil
                alarms[index].checkStart = nil
                clearPrompt(item)
                changed = true
            }
            if let date = item.fixed, date < cutoff, item.enabled, !ids.contains(item.id) {
                alarms[index].enabled = false
                changed = true
            }
        }
        if changed { persist() }
    }

    private func receive(_ all: [Alarm]) {
        if UIApplication.shared.applicationState == .active, ringing == nil, let active = all.first(where: { $0.state == .alerting }) {
            begin(active.id)
        }
    }

    func begin(_ id: UUID) {
        guard ringing == nil, let i = alarms.firstIndex(where: { $0.id == id || $0.deferredID == id }) else { return }
        var item = alarms[i]
        let followUp = item.deferredID == id
        guard followUp ? item.deferred != nil : item.enabled else { return }
        if !followUp {
            if item.days.isEmpty { item.enabled = false }
            item.snoozes = 0
            try? cancel(item.deferredID)
        }
        item.deferred = nil
        item.checkStart = nil
        clearPrompt(item)
        alarms[i] = item
        ringing = item
        defaults.set(item.id.uuidString, forKey: "active")
        defaults.set(Date(), forKey: "started")
        persist()
        play(item)
        try? manager.stop(id: id)
    }

    private func play(_ item: Routine) {
        NightRecorder.shared.stop()
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        startTone(item.tone, fade: item.gradual == true)
        effects?.cancel()
        let start = defaults.object(forKey: "started") as? Date ?? Date()
        effects = Task {
            var switched = false
            var spokenMinute = -1
            while !Task.isCancelled && ringing?.id == item.id {
                let elapsed = max(0, Date().timeIntervalSince(start))
                if elapsed >= 600 {
                    stopTone()
                    defaults.removeObject(forKey: "active")
                    ringing = nil
                    foreground()
                    return
                }
                if item.escalate == true && !switched && elapsed >= 40 {
                    switched = true
                    startTone("ember", fade: false)
                }
                let minute = Int(elapsed / 60)
                if item.announce == true && minute != spokenMinute {
                    spokenMinute = minute
                    let time = Date.now.formatted(date: .omitted, time: .shortened)
                    voice.speak(AVSpeechUtterance(string: time + ". " + item.name))
                }
                try? await Task.sleep(for: .seconds(1))
            }
        }
    }

    private func startTone(_ name: String, fade: Bool) {
        guard let url = Bundle.main.url(forResource: name, withExtension: "wav"),
              let player = try? AVAudioPlayer(contentsOf: url) else { return }
        player.numberOfLoops = -1
        player.volume = fade ? 0.12 : 1
        player.play()
        if fade { player.setVolume(1, fadeDuration: 30) }
        audio = player
    }

    private func stopTone() {
        effects?.cancel()
        effects = nil
        voice.stopSpeaking(at: .immediate)
        audio?.stop()
        audio = nil
    }

    func finish(snooze: Bool) async {
        guard !saving, var item = ringing, let index = alarms.firstIndex(where: { $0.id == item.id }) else { return }
        saving = true
        defer { saving = false }
        guard !snooze || item.canSnooze else { return }
        item.setFollowUp(at: Date(), isSnooze: snooze)
        if item.deferred != nil {
            do { try await schedule(item, deferred: true) }
            catch {
                self.error = "Could not schedule follow-up. " + error.localizedDescription
                if snooze { return }
                item.checkStart = nil
                item.deferred = nil
            }
        }
        stopTone()
        defaults.removeObject(forKey: "active")
        if !snooze {
            history = Array(([Wake(at: Date(), snoozes: item.snoozes, count: item.missions.count,
                                   habit: item.missions.contains(.habit) ? item.habit : nil)] + history).prefix(60))
        }
        alarms[index] = item
        persist()
        ringing = nil
        if let start = item.checkStart {
            let content = UNMutableNotificationContent()
            content.title = "Still awake?"
            content.body = "Open Daybreak and confirm within 100 seconds to avoid another alarm."
            content.sound = .default
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, start.timeIntervalSinceNow), repeats: false)
            try? await UNUserNotificationCenter.current().add(.init(identifier: item.id.uuidString, content: content, trigger: trigger))
        }
        if let all = try? manager.alarms { receive(all) }
    }

    private func clearPrompt(_ item: Routine) {
        let ids = [item.id.uuidString]
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ids)
        UNUserNotificationCenter.current().removeDeliveredNotifications(withIdentifiers: ids)
    }

    func confirm(_ item: Routine) {
        guard let i = alarms.firstIndex(where: { $0.id == item.id }), alarms[i].canConfirm(at: Date()) else { return }
        do {
            try cancel(item.deferredID)
            clearPrompt(item)
            alarms[i].deferred = nil
            alarms[i].checkStart = nil
            persist()
        } catch { self.error = error.localizedDescription }
    }

    func clearHistory() { history = []; persist() }
}
