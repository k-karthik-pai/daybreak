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
