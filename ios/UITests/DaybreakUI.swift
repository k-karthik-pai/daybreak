import XCTest

final class DaybreakUI: XCTestCase {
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
        app.buttons["Cancel"].tap()
    }
}
