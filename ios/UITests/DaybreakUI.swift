import XCTest

final class DaybreakUI: XCTestCase {
    @MainActor func testWakeWithScheduledAlarm() throws {
        let app = XCUIApplication()
        app.launch()
        let quick = app.buttons["Test a math alarm in 10 seconds"]
        XCTAssertTrue(quick.waitForExistence(timeout: 15))
        quick.tap()
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        let permission = springboard.alerts.firstMatch
        if permission.waitForExistence(timeout: 4) {
            let allow = permission.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Allow'")).firstMatch
            if allow.exists { allow.tap() }
        }
        if app.alerts.firstMatch.waitForExistence(timeout: 2) {
            let reason = app.alerts.firstMatch.staticTexts.allElementsBoundByIndex.map(\.label).joined(separator: " ")
            XCTFail("Could not schedule on simulator: " + reason)
            return
        }
        let answer = app.textFields["Your answer"]
        if !answer.waitForExistence(timeout: 18) {
            let missions = springboard.buttons["Missions"]
            if missions.exists { missions.tap() }
        }
        XCTAssertTrue(answer.waitForExistence(timeout: 6), "Expected the live math challenge")
        for problem in 1...2 {
            let equation = app.staticTexts.matching(NSPredicate(format: "label MATCHES %@", "[0-9]+ \\+ [0-9]+")).firstMatch
            guard equation.waitForExistence(timeout: 3) else { XCTFail("Missing problem"); return }
            let total = equation.label.components(separatedBy: " + ").compactMap(Int.init).reduce(0,+)
            answer.tap()
            answer.typeText(String(total))
            app.buttons["Check answer"].tap()
            if problem == 1 { XCTAssertTrue(app.staticTexts["Problem 2 of 2"].waitForExistence(timeout: 3)) }
        }
        XCTAssertTrue(quick.waitForExistence(timeout: 8))
    }

    @MainActor func testCustomGoalInPractice() {
        let app = XCUIApplication()
        app.launch()
        let add = app.buttons["Add alarm"]
        XCTAssertTrue(add.waitForExistence(timeout: 15))
        add.tap()
        let goals = app.buttons["Mission goals"]
        XCTAssertTrue(goals.waitForExistence(timeout: 6))
        if !goals.isHittable { app.swipeUp() }
        goals.tap()
        let stepper = app.steppers.firstMatch
        XCTAssertTrue(stepper.waitForExistence(timeout: 6))
        stepper.buttons["Increment"].tap()
        app.buttons["Done"].tap()
        let preview = app.buttons["Preview routine"]
        if !preview.isHittable { app.swipeUp() }
        preview.tap()
        XCTAssertTrue(app.staticTexts["Problem 1 of 3"].waitForExistence(timeout: 5))
        app.buttons["Close"].tap()
        app.buttons["Cancel"].tap()
    }

    @MainActor func testTapPreviewAndEditor() {
        let app = XCUIApplication()
        app.launch()
        let missions = app.tabBars.buttons["Missions"]
        XCTAssertTrue(missions.waitForExistence(timeout: 15))
        missions.tap()
        let tap = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Tap'")).firstMatch
        if !tap.isHittable { app.swipeUp() }
        XCTAssertTrue(tap.waitForExistence(timeout: 5))
        tap.tap()
        let up = app.buttons["I’m up"]
        XCTAssertTrue(up.waitForExistence(timeout: 5))
        up.tap()
        XCTAssertTrue(app.buttons["Done"].waitForExistence(timeout: 5))
        app.buttons["Done"].tap()
        app.tabBars.buttons["Alarms"].tap()
        let add = app.buttons["Add alarm"]
        XCTAssertTrue(add.waitForExistence(timeout: 5))
        add.tap()
        XCTAssertTrue(app.buttons["Save"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Math"].exists)
        app.buttons["Add mission"].tap()
        XCTAssertTrue(app.buttons["Walk"].waitForExistence(timeout: 5))
        XCTAssertFalse(app.buttons["Math"].exists)
        app.buttons["Walk"].tap()
        XCTAssertTrue(app.staticTexts["Walk"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Math"].exists)
        app.buttons["Cancel"].tap()
    }
}
