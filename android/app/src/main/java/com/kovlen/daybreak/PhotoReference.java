package com.kovlen.daybreak;

import java.util.Base64;

final class PhotoReference {
    private static final int GRID = 24;
    private static final int CELLS = GRID * GRID;

    private PhotoReference() {}

    static byte[] capture(byte[] frame, int width, int height) {
        int side = (int) (Math.min(width, height) * .68f);
        int left = (width - side) / 2;
        int top = (height - side) / 2;
        float[] light = new float[CELLS];
        int step = Math.max(1, side / (GRID * 3));
        double sum = 0;
        double squares = 0;
        int cb = 0;
        int cr = 0;
        for (int y = 0; y < GRID; y++) {
            for (int x = 0; x < GRID; x++) {
                int middleX = left + (2 * x + 1) * side / (2 * GRID);
                int middleY = top + (2 * y + 1) * side / (2 * GRID);
                int value = 0;
                for (int sy = -1; sy <= 1; sy++) {
                    for (int sx = -1; sx <= 1; sx++) {
                        value += frame[(middleY + sy * step) * width + middleX + sx * step] & 255;
                    }
                }
                float average = value / 9f;
                light[y * GRID + x] = average;
                sum += average;
                squares += average * average;
                int chroma = width * height + (middleY / 2) * width + (middleX & ~1);
                cr += frame[chroma] & 255;
                cb += frame[chroma + 1] & 255;
            }
        }
        double mean = sum / CELLS;
        double deviation = Math.sqrt(squares / CELLS - mean * mean);
        if (deviation < 12 || mean < 30 || mean > 235) return null;

        byte[] result = new byte[CELLS + 2];
        for (int index = 0; index < CELLS; index++) {
            result[index] = (byte) Math.round(Math.max(-120, Math.min(120, 39 * (light[index] - mean) / deviation)));
        }
        result[CELLS] = (byte) (cb / CELLS);
        result[CELLS + 1] = (byte) (cr / CELLS);
        return result;
    }

    static String encode(byte[] reference) {
        return Base64.getEncoder().encodeToString(reference);
    }

    static boolean matches(String encoded, byte[] candidate) {
        byte[] reference;
        if (encoded == null) return false;
        try {
            reference = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException error) {
            return false;
        }
        if (reference.length != candidate.length || reference.length != CELLS + 2) return false;
        for (int index = CELLS; index < reference.length; index++) {
            if (Math.abs((reference[index] & 255) - (candidate[index] & 255)) > 24) return false;
        }
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (correlation(reference, candidate, dx, dy) > .84) return true;
            }
        }
        return false;
    }

    private static double correlation(byte[] reference, byte[] candidate, int dx, int dy) {
        double cross = 0;
        double leftEnergy = 0;
        double rightEnergy = 0;
        for (int y = 2; y < GRID - 2; y++) {
            for (int x = 2; x < GRID - 2; x++) {
                int a = reference[y * GRID + x];
                int b = candidate[(y + dy) * GRID + x + dx];
                cross += a * b;
                leftEnergy += a * a;
                rightEnergy += b * b;
            }
        }
        return cross / Math.sqrt(leftEnergy * rightEnergy);
    }
}
