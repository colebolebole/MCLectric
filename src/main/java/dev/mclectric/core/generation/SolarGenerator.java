package dev.mclectric.core.generation;

import dev.mclectric.core.Node;

/**
 * Photovoltaic array. Output follows the sun's elevation (sine over the 12000-tick day), is cut by
 * rain and thunderstorms, and needs open sky. Tiers are bigger arrays.
 */
public final class SolarGenerator implements GeneratorType {
    public static final String ID = "solar";

    private final double[] peakWatts;
    private final double rainFactor;
    private final double thunderFactor;

    /** @param peakWatts peak output of tiers 1, 2 and 3 */
    public SolarGenerator(double[] peakWatts, double rainFactor, double thunderFactor) {
        this.peakWatts = peakWatts.clone();
        this.rainFactor = rainFactor;
        this.thunderFactor = thunderFactor;
    }

    /** Tier 1 rating; tiers 2 and 3 are 4x and 15x. */
    public SolarGenerator(double peakWatts, double rainFactor, double thunderFactor) {
        this(new double[] {peakWatts, peakWatts * 4, peakWatts * 15}, rainFactor, thunderFactor);
    }

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Solar Panel"; }
    @Override public double ratedWatts(int tier) { return peakWatts[GeneratorType.index(tier)]; }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        if (!env.skyAccess()) return 0;
        double elevation = sunFactor(env.dayTime());
        if (elevation <= 0) return 0;
        double weather = env.thundering() ? thunderFactor : env.raining() ? rainFactor : 1.0;
        return ratedWatts(node) * elevation * weather;
    }

    /** 0 at sunrise/sunset and all night, 1 at noon. */
    public static double sunFactor(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        if (t >= 12000) return 0;
        return Math.sin(Math.PI * t / 12000.0);
    }
}
