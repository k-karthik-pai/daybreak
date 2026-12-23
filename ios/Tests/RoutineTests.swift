import XCTest
@testable import Daybreak

final class RoutineTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_700_000_000)

    func testChainLimitAndReferences() {
        var item = Routine()
        item.missions = [.math,.memory,.walk,.barcode,.photo]
        XCTAssertFalse(item.valid)
        item.code = "signature"
        item.scene = "signature"
        XCTAssertTrue(item.valid)
        item.missions.append(.squat)
        XCTAssertFalse(item.valid)
    }

    func testFollowUpBoundaries() {
        var item = Routine()
        item.check = 3
        item.enabled = false
        item.setFollowUp(at: now, isSnooze: false)
        XCTAssertFalse(item.canConfirm(at: now.addingTimeInterval(179)))
        XCTAssertTrue(item.canConfirm(at: now.addingTimeInterval(180)))
        XCTAssertTrue(item.canConfirm(at: now.addingTimeInterval(279)))
        XCTAssertFalse(item.canConfirm(at: now.addingTimeInterval(280)))
        XCTAssertEqual(item.next(after: now), now.addingTimeInterval(280))
    }

    func testSnoozeDoesNotStartCheck() {
        var item = Routine()
        item.check = 1
        item.setFollowUp(at: now, isSnooze: true)
        XCTAssertEqual(item.snoozes, 1)
        XCTAssertNil(item.checkStart)
        XCTAssertEqual(item.deferred, now.addingTimeInterval(300))
    }

    func testMissionGoalsSurviveReorderAndCoding() throws {
        var item = Routine()
        item.missions = [.math,.walk,.type,.memory,.shake]
        item.setGoal(.math, 1)
        item.setGoal(.walk, 65)
        item.setGoal(.type, 3)
        item.missions.reverse()
        item.level = 2
        let saved = try JSONDecoder().decode(Routine.self, from: JSONEncoder().encode(item))
        XCTAssertEqual(saved.target(.math), 1)
        XCTAssertEqual(saved.target(.walk), 65)
        XCTAssertEqual(saved.target(.type), 3)
        XCTAssertEqual(saved.target(.shake), 36)
        XCTAssertEqual(saved.target(.memory), 5)
        item.setGoal(.walk, nil)
        XCTAssertEqual(item.target(.walk), 40)
    }

    func testExistingAlarmDefaultsAndInvalidCounts() throws {
        var item = try JSONDecoder().decode(Routine.self, from: JSONEncoder().encode(Routine()))
        XCTAssertNil(item.goals)
        XCTAssertEqual(item.maximumSnoozes, 3)
        item.goals = ["Memory": 50, "Walk": 0, "Math": -2]
        XCTAssertEqual(item.target(.memory), 3)
        XCTAssertEqual(item.target(.walk), 10)
        XCTAssertEqual(item.target(.math), 2)
        item.missions = [.math, .math]
        XCTAssertFalse(item.valid)
    }

    func testCustomSnoozeStopsAtLimitAndDoesNotChangeDeadline() throws {
        var item = Routine()
        item.snooze = 60
        item.snoozeLimit = 1
        item = try JSONDecoder().decode(Routine.self, from: JSONEncoder().encode(item))
        XCTAssertTrue(item.canSnooze)
        item.setFollowUp(at: now, isSnooze: true)
        XCTAssertFalse(item.canSnooze)
        item.setFollowUp(at: now.addingTimeInterval(5), isSnooze: true)
        XCTAssertEqual(item.deferred, now.addingTimeInterval(3600))
        XCTAssertEqual(item.snoozes, 1)
        item.snoozeLimit = 0
        item.snooze = 1
        for _ in 0..<12 { item.setFollowUp(at: now, isSnooze: true) }
        XCTAssertEqual(item.snoozes, 13)
        XCTAssertEqual(item.deferred, now.addingTimeInterval(60))
        XCTAssertTrue(item.canSnooze)
        item.snooze = 0
        XCTAssertFalse(item.canSnooze)
    }

    func testRepeatWeekday() {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        var item = Routine()
        item.days = [2]
        let monday = cal.date(from: DateComponents(year: 2026, month: 2, day: 2, hour: 7))!
        XCTAssertEqual(item.next(after: monday, calendar: cal), monday.addingTimeInterval(7*86400))
    }

    func testHuntRejectsNeutralColors() {
        XCTAssertNil(Fingerprint.classify(220, 220, 220))
        XCTAssertEqual(Fingerprint.classify(220, 50, 25), 0)
        XCTAssertEqual(Fingerprint.classify(240, 205, 30), 1)
        XCTAssertEqual(Fingerprint.classify(30, 159, 60), 2)
        XCTAssertEqual(Fingerprint.classify(20, 56, 210), 3)
    }

    func testCounterRejectsSustainedPeaks() {
        var c = MovementCounter()
        XCTAssertTrue(c.sample(2, at: 0, for: .shake))
        XCTAssertFalse(c.sample(2, at: 1, for: .shake))
        XCTAssertFalse(c.sample(1, at: 2, for: .shake))
        XCTAssertTrue(c.sample(2, at: 3, for: .shake))
        XCTAssertFalse(c.sample(0.8, at: 4, for: .squat))
        XCTAssertTrue(c.sample(1.2, at: 5, for: .squat))
    }

    func testPhotoSimilarityAndBarcode() {
        let pixels = (0..<576).map { UInt8($0 % 200) }
        let ref = Data(pixels).base64EncodedString()
        XCTAssertTrue(Fingerprint.matches(ref, ref, barcode: false))
        XCTAssertFalse(Fingerprint.matches(ref, Data(pixels.reversed()).base64EncodedString(), barcode: false))
        XCTAssertFalse(Fingerprint.matches("a", "b", barcode: true))
    }
}
