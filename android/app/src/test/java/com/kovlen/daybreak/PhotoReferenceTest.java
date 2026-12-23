package com.kovlen.daybreak;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class PhotoReferenceTest {
    private static final int SIZE = 160;

    @Test public void acceptsSameSceneAfterSmallShiftAndExposureChange() {
        String reference = PhotoReference.encode(scene(false, 0, 0));
        assertTrue(PhotoReference.matches(reference, scene(false, 4, 19)));
        assertFalse(PhotoReference.matches(reference, scene(true, 0, 0)));
    }

    @Test public void rejectsSceneWithoutDetail() {
        byte[] frame = new byte[SIZE * SIZE * 3 / 2];
        Arrays.fill(frame, (byte) 120);
        assertNull(PhotoReference.capture(frame, SIZE, SIZE));
    }

    private byte[] scene(boolean rotate, int shift, int exposure) {
        byte[] frame = new byte[SIZE * SIZE * 3 / 2];
        Arrays.fill(frame, (byte) 128);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int line = rotate ? y : x;
                frame[y * SIZE + x] = (byte) ((line + shift < 76 ? 70 : 170) + exposure);
            }
        }
        return PhotoReference.capture(frame, SIZE, SIZE);
    }
}
