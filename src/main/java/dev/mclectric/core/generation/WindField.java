package dev.mclectric.core.generation;

/**
 * Deterministic, smoothly varying base wind speed for a world (m/s at sea level, roughly 2..12).
 * Two octaves of 1-D value noise: a slow weather trend (10 min) plus gusts (1 min).
 */
public final class WindField {
    private WindField() { }

    public static double baseSpeed(long seed, long fullTime) {
        double slow = noise(seed, fullTime / 12000.0);
        double gust = noise(seed ^ 0x5DEECE66DL, fullTime / 1200.0);
        return 2.0 + 10.0 * (0.75 * slow + 0.25 * gust);
    }

    private static double noise(long seed, double x) {
        long i = (long) Math.floor(x);
        double f = x - i;
        double a = hash01(seed, i), b = hash01(seed, i + 1);
        double s = (1 - Math.cos(f * Math.PI)) * 0.5;
        return a + (b - a) * s;
    }

    private static double hash01(long seed, long i) {
        long h = seed * 0x9E3779B97F4A7C15L + i * 0xC2B2AE3D27D4EB4FL;
        h ^= (h >>> 33);
        h *= 0xFF51AFD7ED558CCDL;
        h ^= (h >>> 33);
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= (h >>> 33);
        return (h >>> 11) * 0x1.0p-53;
    }
}
