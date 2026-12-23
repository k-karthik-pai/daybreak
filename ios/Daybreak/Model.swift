import Foundation

enum Mission: String, CaseIterable, Codable, Identifiable {
    case math = "Math", memory = "Memory", type = "Typing", shake = "Shake"
    case hunt = "Color hunt"
    case habit = "Habit"
    case walk = "Walk", squat = "Squats", barcode = "Barcode", photo = "Photo", tap = "Tap"
    var id: String { rawValue }
    var icon: String {
        switch self {
        case .hunt: return "paintpalette.fill"
        case .habit: return "checkmark.circle"
        case .math: return "plus.forwardslash.minus"
        case .memory: return "square.grid.3x3.fill"
        case .type: return "textformat"
        case .shake: return "iphone.radiowaves.left.and.right"
        case .walk: return "figure.walk"
        case .squat: return "figure.strengthtraining.functional"
        case .barcode: return "barcode.viewfinder"
        case .photo: return "camera"
        case .tap: return "hand.tap"
        }
    }
    var hint: String {
        switch self {
        case .hunt: return "Find something of the requested color and fill the camera frame."
        case .habit: return "Finish a small habit and track your streak."
        case .math: return "Solve a series of sums."
        case .memory: return "Recall a pattern of amber tiles."
        case .type: return "Retype your morning intention."
        case .shake: return "Grip the phone firmly and shake."
        case .walk: return "Carry the phone as you walk."
        case .squat: return "Hold the phone at your chest and lower, then rise."
        case .barcode: return "Scan the same QR code or product barcode."
        case .photo: return "Photograph the same scene in similar light."
        case .tap: return "Dismiss with a tap."
        }
    }
    static let colors = ["Red", "Yellow", "Green", "Blue"]
    var camera: Bool { self == .barcode || self == .photo }
    var goalLimit: Int {
        switch self {
        case .math: return 20
        case .memory: return 8
        case .walk: return 200
        case .squat: return 30
        case .shake: return 100
        case .type: return 10
        default: return 1
        }
    }

    func goalLabel(_ count: Int) -> String {
        let unit: String
        switch self {
        case .math: unit = "problem"
        case .memory: unit = "tile"
        case .walk: unit = "step"
        case .squat: unit = "squat"
        case .shake: unit = "shake"
        case .type: unit = "phrase"
        default: return ""
        }
        return String(count) + " " + unit + (count == 1 ? "" : "s")
    }

    func target(_ level: Int) -> Int {
        switch self {
        case .math: return level + 2
        case .memory: return level + 3
        case .shake: return [12,22,36][level]
        case .walk: return [10,20,40][level]
        case .squat: return [3,5,10][level]
        default: return 1
        }
    }
}

struct Routine: Identifiable, Codable, Equatable {
    var id = UUID()
    var name = "Morning"
    var hour = 7, minute = 0
    var days = Set<Int>() // Sunday = 1, as in Calendar.weekday
    var enabled = true
    var missions: [Mission] = [.math]
    var level = 0
    var snooze = 5
    // Optional keys preserve routines saved before per-mission goals and adjustable limits.
    var goals: [String:Int]?
    var snoozeLimit: Int?
    var check = 0
    var tone = "first_light"
    var habit: String? = "Drink a glass of water"
    var phrase = "I am ready for the day"
    var code = "", scene = ""
    var gradual: Bool? = false
    var announce: Bool? = false
    var escalate: Bool? = false
    var guardEdits = false
    var fixed: Date?
    var deferredID = UUID()
    var deferred: Date?
    var checkStart: Date?
    var snoozes = 0
    var summary: String { missions.map(\.rawValue).joined(separator: " → ") }
    var maximumSnoozes: Int {
        guard let value = snoozeLimit, (0...10).contains(value) else { return 3 }
        return value
    }
    var canSnooze: Bool {
        (1...60).contains(snooze) && (maximumSnoozes == 0 || snoozes < maximumSnoozes)
    }
    var snoozeLabel: String {
        let title = "Snooze " + String(snooze) + " min"
        return maximumSnoozes == 0 ? title : title + " · " + String(max(0, maximumSnoozes - snoozes)) + " left"
    }
    func target(_ kind: Mission) -> Int {
        if let n = goals?[kind.rawValue], (1...kind.goalLimit).contains(n) { return n }
        return kind.target(min(2, max(0, level)))
    }
    mutating func setGoal(_ kind: Mission, _ value: Int?) {
        if let value, kind.goalLimit > 1, (1...kind.goalLimit).contains(value) {
            if goals == nil { goals = [:] }
            goals?[kind.rawValue] = value
        } else {
            goals?.removeValue(forKey: kind.rawValue)
        }
    }
    var valid: Bool {
        (1...5).contains(missions.count) && Set(missions).count == missions.count
        && (0...2).contains(level) && (0...60).contains(snooze) && (!missions.contains(.barcode) || !code.isEmpty)
        && (!missions.contains(.photo) || !scene.isEmpty)
        && (!missions.contains(.habit) || !(habit ?? "").trimmingCharacters(in: .whitespaces).isEmpty)
        && (!missions.contains(.type) || !phrase.trimmingCharacters(in: .whitespaces).isEmpty)
    }
    var time: Date { Calendar.current.date(bySettingHour: hour, minute: minute, second: 0, of: Date()) ?? Date() }
    func next(after now: Date, calendar: Calendar = .current) -> Date? {
        let later = deferred.flatMap { $0 > now ? $0 : nil }
        guard enabled else { return later }
        var candidates = [later].compactMap { $0 }
        if let fixed {
            if fixed > now { candidates.append(fixed) }
        } else {
            for day in days.isEmpty ? [0] : Array(days) {
                var parts = DateComponents(hour: hour, minute: minute, second: 0)
                if day != 0 { parts.weekday = day }
                if let date = calendar.nextDate(after: now, matching: parts, matchingPolicy: .nextTime) {
                    candidates.append(date)
                }
            }
        }
        return candidates.min()
    }
    func protected(at now: Date) -> Bool {
        if checkStart != nil && deferred != nil { return true }
        guard guardEdits, let fire = next(after: now) else { return false }
        return fire.timeIntervalSince(now) <= 15 * 60
    }
    mutating func setFollowUp(at now: Date, isSnooze: Bool) {
        if isSnooze {
            guard canSnooze else { return }
            snoozes += 1
            deferred = now.addingTimeInterval(Double(snooze * 60))
            checkStart = nil
        } else if check > 0 {
            checkStart = now.addingTimeInterval(Double(check * 60))
            deferred = checkStart?.addingTimeInterval(100)
        } else {
            deferred = nil
            checkStart = nil
        }
    }
    func canConfirm(at now: Date) -> Bool {
        guard let start = checkStart, let deadline = deferred else { return false }
        return now >= start && now < deadline
    }
}

struct MovementCounter {
    private var last: Double = -100
    private var low: Double?
    private var armed = true
    mutating func sample(_ gravity: Double, at now: Double, for kind: Mission) -> Bool {
        if kind == .squat {
            if gravity < 0.86 && low == nil { low = now }
            guard let start = low else { return false }
            if now - start > 4 { low = nil; return false }
            if gravity > 1.14 && now - start >= 0.35 && now - last > 1.1 {
                last = now
                low = nil
                return true
            }
            return false
        }
        let shake = kind == .shake
        if gravity < (shake ? 1.3 : 1.02) { armed = true }
        guard armed, gravity > (shake ? 1.83 : 1.18), now - last > (shake ? 0.26 : 0.32) else { return false }
        last = now
        armed = false
        return true
    }
}
