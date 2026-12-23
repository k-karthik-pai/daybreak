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
