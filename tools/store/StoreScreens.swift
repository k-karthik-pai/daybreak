import XCTest

// This file is copied only into the UI test target by the screenshot workflow.
final class StoreScreens: XCTestCase {
    @MainActor private func capture(_ slug: String) {
        Thread.sleep(forTimeInterval: 0.8)
        let data = XCUIScreen.main.screenshot().pngRepresentation
        let image = XCTAttachment(data: data, uniformTypeIdentifier: "public.png")
        image.name = "Daybreak-\(slug).png"
        image.lifetime = .keepAlways
        add(image)
    }

    @MainActor func testCapture() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        let tabs = app.tabBars.buttons
        XCTAssertTrue(tabs["Missions"].waitForExistence(timeout: 20))
        tabs["Missions"].tap()
        XCTAssertTrue(app.navigationBars["Missions"].waitForExistence(timeout: 5))
        capture("01-missions")
        for (prefix, slug) in [("Math", "02-math"), ("Color hunt", "03-color"), ("Memory", "04-memory")] {
            let button = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", prefix)).firstMatch
            XCTAssertTrue(button.waitForExistence(timeout: 5))
            button.tap()
            XCTAssertTrue(app.buttons["Close"].waitForExistence(timeout: 5))
            capture(slug)
            app.buttons["Close"].tap()
        }
        tabs["Sleep"].tap()
        XCTAssertTrue(app.buttons["Start night"].waitForExistence(timeout: 6))
        capture("05-sleep")
        tabs["Alarms"].tap()
        app.buttons["Add alarm"].tap()
        XCTAssertTrue(app.buttons["Save"].waitForExistence(timeout: 6))
        for day in ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday"] {
            app.buttons[day].tap()
        }
        // The form exposes a full-width row, but the actual Menu label is narrower.
        let addMission = app.staticTexts["Add mission"]
        XCTAssertTrue(addMission.waitForExistence(timeout: 5))
        addMission.tap()
        // SwiftUI Menu entries can appear as menu items or buttons on iOS.
        let walk = app.descendants(matching: .any)
            .matching(NSPredicate(format: "label BEGINSWITH 'Walk'")).firstMatch
        guard walk.waitForExistence(timeout: 6) else {
            XCTFail("Walk unavailable in mission menu. " + app.debugDescription)
            return
        }
        walk.tap()
        XCTAssertTrue(app.staticTexts["Walk"].waitForExistence(timeout: 5))
        capture("06-routine")
        app.buttons["Save"].tap()
        let alert = XCUIApplication(bundleIdentifier: "com.apple.springboard").alerts.firstMatch
        if alert.waitForExistence(timeout: 6) {
            let allow = alert.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Allow'")).firstMatch
            if allow.exists { allow.tap() }
        }
        let pair = app.descendants(matching: .any)
            .matching(NSPredicate(format: "label CONTAINS 'Math → Walk'")).firstMatch
        guard pair.waitForExistence(timeout: 10) else {
            XCTFail("Missing saved routine. " + app.debugDescription)
            return
        }
        capture("07-alarms")
    }
}
