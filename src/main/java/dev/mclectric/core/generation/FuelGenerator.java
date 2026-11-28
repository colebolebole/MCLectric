package dev.mclectric.core.generation;

import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;

/**
 * A generator that burns fuel: gas, oil (diesel) or coal, in three tiers. It produces its full
 * rating while its engine is running and it has fuel; the network manager starts and stops it
 * (manual ON/OFF, or AUTO on request from a transfer switch) after a warm-up delay.
 *
 * <p>Fuel is counted in fuel <em>units</em> (one gas can, one oil barrel, one coal), each holding a
 * fixed amount of energy, so a bigger tier empties its tank faster at full load. A running engine
 * never burns less than an idle fraction of its full-load rate.
 */
public final class FuelGenerator implements GeneratorType {
    public static final String GAS = "gas";
    public static final String OIL = "oil";
    public static final String COAL = "coal";

    /** One tier's size. */
    public record TierSpec(double ratedWatts, double tankUnits, double warmupSeconds) { }

    private final String id;
    private final String displayName;
    private final double kwhPerUnit;
    private final TierSpec[] tiers;
    private final double idleFraction;

    /**
     * @param kwhPerUnit   electrical energy one fuel item yields
     * @param tiers        tiers 1, 2 and 3
     * @param idleFraction minimum burn rate while running, as a fraction of full load
     */
    public FuelGenerator(String id, String displayName, double kwhPerUnit, TierSpec[] tiers, double idleFraction) {
        if (tiers.length != 3) throw new IllegalArgumentException("need 3 tiers");
        this.id = id;
        this.displayName = displayName;
        this.kwhPerUnit = kwhPerUnit;
        this.tiers = tiers.clone();
        this.idleFraction = idleFraction;
    }

    @Override public String id() { return id; }
    @Override public String displayName() { return displayName; }
    @Override public double ratedWatts(int tier) { return spec(tier).ratedWatts(); }

    public TierSpec spec(int tier) { return tiers[GeneratorType.index(tier)]; }
    public double tankUnits(int tier) { return spec(tier).tankUnits(); }
    public double warmupSeconds(int tier) { return spec(tier).warmupSeconds(); }
    public double kwhPerUnit() { return kwhPerUnit; }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        GeneratorState g = node.generator();
        return g.running() && g.fuel() > 0 ? ratedWatts(g.tier()) : 0;
    }

    /** Fuel units a tier burns in {@code seconds} while delivering {@code watts}. */
    public double burn(int tier, double watts, double seconds) {
        double rated = ratedWatts(tier);
        double effective = Math.max(idleFraction * rated, Math.min(rated, Math.max(0, watts)));
        return effective * seconds / 3.6e6 / kwhPerUnit;
    }

    /** Minutes of fuel left at the given output. */
    public double minutesLeft(int tier, double fuelUnits, double watts) {
        double perSecond = burn(tier, watts, 1.0);
        return perSecond <= 0 ? Double.POSITIVE_INFINITY : fuelUnits / perSecond / 60.0;
    }

    public static boolean is(String typeId) {
        return GAS.equals(typeId) || OIL.equals(typeId) || COAL.equals(typeId);
    }
}
