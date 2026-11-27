package dev.mclectric.core.generation;

/**
 * World conditions at a generator, captured on the main thread by the Bukkit layer.
 *
 * @param dayTime     world time of day, 0..23999 (0 = sunrise, 6000 = noon, 12000 = sunset)
 * @param fullTime    absolute world ticks (drives the wind field)
 * @param raining     storm/rain at the location
 * @param thundering  thunderstorm
 * @param skyAccess   nothing opaque between the block and the sky
 * @param y           block height
 * @param obstruction number of solid blocks around the hub (wind turbines)
 * @param worldSeed   seed so each world has its own wind pattern
 */
public record EnvironmentSample(long dayTime, long fullTime, boolean raining, boolean thundering,
                                boolean skyAccess, int y, int obstruction, long worldSeed) {

    /** Fallback for generators in chunks that have never been sampled. */
    public static EnvironmentSample fallback(long dayTime, long fullTime, boolean raining, boolean thundering,
                                             int y, long seed) {
        return new EnvironmentSample(dayTime, fullTime, raining, thundering, true, y, 0, seed);
    }
}
