package com.kovlen.daybreak;

import org.junit.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.junit.Assert.assertEquals;

public final class AlarmTest {
    @Test public void oneTimeAlarmMovesToTomorrowAfterItsTimePasses() {
        Alarm alarm = new Alarm();
        alarm.hour = 7;
        assertNext(alarm, "Asia/Kolkata", "2026-12-10T01:31:00Z", "2026-12-11T01:30:00Z");
    }

    @Test public void weekdayAlarmSkipsSaturdayAndSunday() {
        Alarm alarm = new Alarm();
        alarm.days = 31;
        assertNext(alarm, "Asia/Kolkata", "2026-12-11T02:00:00Z", "2026-12-14T01:30:00Z");
    }

    @Test public void selectsTheNextWeeklyOccurrenceEvenWhenOnlyTodayIsSelected() {
        Alarm alarm = new Alarm();
        alarm.days = 1 << 3;
        assertNext(alarm, "UTC", "2026-12-10T07:00:00Z", "2026-12-17T07:00:00Z");
    }

    @Test public void movesThroughDaylightSavingGapAndRingsOnceInOverlap() {
        Alarm alarm = new Alarm();
        alarm.hour = 2;
        alarm.minute = 30;
        assertNext(alarm, "America/New_York", "2026-03-08T06:00:00Z", "2026-03-08T07:30:00Z");
        alarm.hour = 1;
        assertNext(alarm, "America/New_York", "2026-11-01T05:31:00Z", "2026-11-02T06:30:00Z");
    }

    @Test public void snoozedOneTimeAlarmStillHasAnUpcomingTime() {
        Alarm alarm = new Alarm();
        alarm.enabled = false;
        alarm.snoozeAt = 300_000L;
        assertEquals(300_000L, alarm.upcoming());
    }

    private void assertNext(Alarm alarm, String zone, String after, String expected) {
        assertEquals(Instant.parse(expected), Instant.ofEpochMilli(alarm.nextAfter(
                Instant.parse(after).toEpochMilli(), ZoneId.of(zone))));
    }
}
