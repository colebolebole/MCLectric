package dev.mclectric.core.generation;

import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;

/**
 * A generator that burns fuel: gas, oil (diesel) or coal. It produces its full rating while its
 * engine is running and it has fuel; the network manager starts and stops it (manual ON/OFF, or AUTO
 * on request from a transfer switch) after a warm-up delay, and burns fuel in proportion to load
 * (never below an idle fraction while running).
 *
 * <p>Fuel is counted in fuel <em>units</em> (one gas can, one oil barrel, one coal).
 */
public final class FuelGenerator implements GeneratorType {
    public static final String GAS = "gas";
    public static final String OIL = "oil";
    public static final String COAL = "coal";

    private final String id;
    private final String displayName;
    private final double ratedWatts;
    private final double minutesPerUnit;
    private final double tankUnits;
    private final double warmupSeconds;
    private final double idleFraction;

    /**
     * @param minutesPerUnit how long one fuel unit lasts at full load
     * @param tankUnits      tank capacity in fuel units
     * @param warmupSeconds  time from start signal to producing power
     * @param idleFraction   minimum burn rate while running, as a fraction of full load
     */
    public FuelGenerator(String id, String displayName, double ratedWatts, double minutesPerUnit,
                         double tankUnits, double warmupSeconds, double idleFraction) {
        this.id = id;
        this.displayName = displayName;
        this.ratedWatts = ratedWatts;
        this.minutesPerUnit = minutesPerUnit;
        this.tankUnits = tankUnits;
        this.warmupSeconds = warmupSeconds;
        this.idleFraction = idleFraction;
    }

    @Override public String id() { return id; }
    @Override public String displayName() { return displayName; }
    @Override public double ratedWatts() { return ratedWatts; }

    public double tankUnits() { return tankUnits; }
    public double warmupSeconds() { return warmupSeconds; }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        GeneratorState g = node.generator();
        return g.running() && g.fuel() > 0 ? ratedWatts : 0;
    }

    /** Fuel units burned in {@code seconds} while delivering {@code watts}. */
    public double burn(double watts, double seconds) {
        double load = Math.max(idleFraction, Math.min(1.0, ratedWatts <= 0 ? 0 : watts / ratedWatts));
        return load * seconds / (minutesPerUnit * 60.0);
    }

    /** Minutes of fuel left at the given output. */
    public double minutesLeft(double fuelUnits, double watts) {
        double perSecond = burn(watts, 1.0);
        return perSecond <= 0 ? Double.POSITIVE_INFINITY : fuelUnits / perSecond / 60.0;
    }
}
