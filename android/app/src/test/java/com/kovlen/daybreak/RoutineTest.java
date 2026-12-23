package com.kovlen.daybreak;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.kovlen.daybreak.Alarm.Mission.*;

public class RoutineTest {
    @Test public void routineHasFiveDistinctStagesAndIndependentCameraReferences() {
        Alarm alarm = new Alarm();
        assertFalse(alarm.append(MATH));
        assertTrue(alarm.append(WALK));
        assertTrue(alarm.append(BARCODE));
        assertTrue(alarm.append(PHOTO));
        assertTrue(alarm.append(TYPE));
        assertFalse(alarm.append(SQUAT));
        assertEquals(BARCODE, alarm.missingReference());
        alarm.barcode = "digest";
        assertEquals(PHOTO, alarm.missingReference());
        alarm.photo = "scene";
        assertNull(alarm.missingReference());
    }

    @Test public void individualGoalsFollowTheirMissionAcrossReordering() {
        Alarm alarm = new Alarm();
        alarm.append(WALK);
        alarm.append(TYPE);
        alarm.setGoal(WALK, 57);
        alarm.setGoal(MATH, 1);
        alarm.difficulty = 2;
        assertEquals(1, alarm.target(MATH));
        assertEquals(57, alarm.target(WALK));
        assertEquals(1, alarm.target(TYPE));
        java.util.Collections.swap(alarm.more, 0, 1);
        assertEquals("1 problem · 1 phrase · 57 steps", alarm.goalSummary());
        alarm.goals.clear();
        assertEquals("4 problems · 1 phrase · 40 steps", alarm.goalSummary());
    }

    @Test public void invalidCountsUseTheOldPreset() {
        Alarm alarm = new Alarm();
        alarm.setGoal(MEMORY, 9);
        alarm.setGoal(SHAKE, 0);
        alarm.setGoal(SQUAT, -1);
        alarm.setGoal(HABIT, 10);
        assertEquals(3, alarm.target(MEMORY));
        assertEquals(12, alarm.target(SHAKE));
        assertEquals(3, alarm.target(SQUAT));
        assertEquals(1, alarm.target(HABIT));
        assertTrue(alarm.goals.isEmpty());
        alarm.setGoal(MEMORY, 8);
        assertEquals(8, alarm.target(MEMORY));
    }

    @Test public void snoozeHonorsCustomLimitsAndOffOverridesUnlimited() {
        Alarm alarm = new Alarm();
        AlarmEngine.Ring live = new AlarmEngine.Ring(alarm, 100, 100);
        alarm.snoozes = 3;
        assertFalse(live.canSnooze());
        alarm.snoozeLimit = 10;
        alarm.snoozeMinutes = 60;
        assertTrue(live.canSnooze());
        alarm.snoozes = 10;
        assertFalse(live.canSnooze());
        alarm.snoozeLimit = 0;
        assertTrue(live.canSnooze());
        alarm.snoozeMinutes = 0;
        assertFalse(live.canSnooze());
        alarm.snoozeMinutes = 1;
        alarm.snoozeLimit = 1;
        alarm.snoozes = 1;
        assertFalse(live.canSnooze());
        assertEquals("1 min · Once", alarm.snoozeSummary());
    }

    @Test public void cannotConfirmEarlyOrAfterDeadline() {
        Alarm alarm = new Alarm();
        alarm.checkMinutes = 3;
        alarm.startCheck(1000);
        assertFalse(alarm.canConfirm(180999));
        assertTrue(alarm.canConfirm(181000));
        assertTrue(alarm.canConfirm(280999));
        assertFalse(alarm.canConfirm(281000));
        assertEquals(281000, alarm.upcoming());
        assertTrue(alarm.locked(5000));
    }

    @Test public void huntRejectsDimAndNeutralAndChecksPreviewColor() {
        assertEquals(-1, ColorHunt.classify(40, 0, 0));
        assertEquals(-1, ColorHunt.classify(250, 246, 240));
        assertEquals(1, ColorHunt.classify(240, 205, 30));
        assertEquals(2, ColorHunt.classify(20, 160, 60));
        assertEquals(3, ColorHunt.classify(20, 50, 200));
        byte[] red = new byte[16 * 16 * 3 / 2];
        java.util.Arrays.fill(red, (byte)82);
        for (int i = 256; i < red.length; i += 2) {
            red[i] = (byte)240;
            red[i+1] = (byte)90;
        }
        assertTrue(ColorHunt.matches(red, 16, 16, 0));
        assertFalse(ColorHunt.matches(red, 16, 16, 1));
    }

    @Test public void editLockStartsAtFifteenMinutes() {
        Alarm alarm = new Alarm();
        alarm.protect = true;
        alarm.next = 1_000_000;
        assertFalse(alarm.locked(99_999));
        assertTrue(alarm.locked(100_000));
        assertFalse(alarm.locked(1_000_001));
    }

    @Test public void movementNeedsRecoveryAndCooldown() {
        for (Alarm.Mission mission : new Alarm.Mission[]{WALK, SHAKE}) {
            MovementCounter c = new MovementCounter();
            assertTrue(c.sample(mission, 2, 0));
            assertFalse(c.sample(mission, 2, 400));
            assertFalse(c.sample(mission, 1, 600));
            assertTrue(c.sample(mission, 2, 900));
            assertFalse(c.sample(mission, 1, 920));
            assertFalse(c.sample(mission, 2, 960));
        }
    }

    @Test public void squatNeedsBothDirectionsWithinTimeWindow() {
        MovementCounter c = new MovementCounter();
        assertFalse(c.sample(SQUAT, 1.3, 0));
        assertFalse(c.sample(SQUAT, .77, 100));
        assertFalse(c.sample(SQUAT, 1.3, 200));
        assertTrue(c.sample(SQUAT, 1.3, 600));
        assertFalse(c.sample(SQUAT, .7, 900));
        assertFalse(c.sample(SQUAT, 1.4, 5000));
    }
}
