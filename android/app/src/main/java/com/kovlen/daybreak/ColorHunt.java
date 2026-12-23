package com.kovlen.daybreak;

final class ColorHunt {
    static final String[] COLORS = {"red", "yellow", "green", "blue"};

    static int classify(int r, int g, int b) {
        int max = Math.max(r, Math.max(g, b));
        if (max < 55 || max - Math.min(r, Math.min(g, b)) < 36) return -1;
        if (Math.min(r, g) - b > 35 && Math.abs(r - g) < 60) return 1;
        if (r - Math.max(g, b) > 25) return 0;
        if (g - Math.max(r, b) > 18) return 2;
        if (b - Math.max(r, g) > 25) return 3;
        return -1;
    }

    // Sample the center of the NV21 camera preview. No image leaves memory.
    static boolean matches(byte[] data, int w, int h, int target) {
        if (data == null || data.length < w*h*3/2 || w < 16 || h < 16) return false;
        int count = 0;
        for (int j = 4; j < 12; j++) {
            for (int i = 4; i < 12; i++) {
                int x = w * i / 16;
                int y = h * j / 16;
                int offset = w * h + (y / 2) * w + (x & ~1);
                int v = (data[offset] & 255) - 128;
                int u = (data[offset + 1] & 255) - 128;
                int light = 298 * ((data[y * w + x] & 255) - 16);
                int red = (light + 409 * v + 128) >> 8;
                int green = (light - 100 * u - 208 * v + 128) >> 8;
                int blue = (light + 516 * u + 128) >> 8;
                if (classify(red, green, blue) == target) count++;
            }
        }
        return count >= 34;
    }
}
