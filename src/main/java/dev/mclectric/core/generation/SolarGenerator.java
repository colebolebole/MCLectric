package dev.mclectric.core.generation;

import dev.mclectric.core.Node;

/**
 * Photovoltaic panel. Output follows the sun's elevation (sine over the 12000-tick day), is cut by
 * rain and thunderstorms, and needs open sky.
 */
public final class SolarGenerator implements GeneratorType {
    public static final String ID = "solar";

    private final double peakWatts;
    private final double rainFactor;
    private final double thunderFactor;

    public SolarGenerator(double peakWatts, double rainFactor, double thunderFactor) {
        this.peakWatts = peakWatts;
        this.rainFactor = rainFactor;
        this.thunderFactor = thunderFactor;
    }

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Solar Panel"; }
    @Override public double ratedWatts() { return peakWatts; }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        if (!env.skyAccess()) return 0;
        double elevation = sunFactor(env.dayTime());
        if (elevation <= 0) return 0;
        double weather = env.thundering() ? thunderFactor : env.raining() ? rainFactor : 1.0;
        return peakWatts * elevation * weather;
    }

    /** 0 at sunrise/sunset and all night, 1 at noon. */
    public static double sunFactor(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        if (t >= 12000) return 0;
        return Math.sin(Math.PI * t / 12000.0);
    }
}
