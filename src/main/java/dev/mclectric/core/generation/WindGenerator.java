package dev.mclectric.core.generation;

import dev.mclectric.core.Node;

/**
 * Wind turbine. Hub wind speed = world wind field x height factor x storm boost x obstruction
 * penalty. Standard power curve: cubic between cut-in and rated speed, flat to cut-out, zero above
 * (the turbine feathers its blades in extreme storms).
 */
public final class WindGenerator implements GeneratorType {
    public static final String ID = "wind";

    private final double[] ratedWatts;
    private final double cutIn;
    private final double ratedSpeed;
    private final double cutOut;

    /** @param ratedWatts rated output of tiers 1, 2 and 3 */
    public WindGenerator(double[] ratedWatts, double cutIn, double ratedSpeed, double cutOut) {
        this.ratedWatts = ratedWatts.clone();
        this.cutIn = cutIn;
        this.ratedSpeed = ratedSpeed;
        this.cutOut = cutOut;
    }

    /** Tier 1 rating; tiers 2 and 3 are 4x and 16x. */
    public WindGenerator(double ratedWatts, double cutIn, double ratedSpeed, double cutOut) {
        this(new double[] {ratedWatts, ratedWatts * 4, ratedWatts * 16}, cutIn, ratedSpeed, cutOut);
    }

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Wind Turbine"; }
    @Override public double ratedWatts(int tier) { return ratedWatts[GeneratorType.index(tier)]; }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        return power(hubSpeed(env), ratedWatts(node));
    }

    public double hubSpeed(EnvironmentSample env) {
        double base = WindField.baseSpeed(env.worldSeed(), env.fullTime());
        return base * heightFactor(env.y()) * stormFactor(env) * obstructionFactor(env.obstruction());
    }

    /** 0.4 at sea level (y=63) rising linearly to 1.2 at y=200. */
    public static double heightFactor(int y) {
        double t = Math.max(0, Math.min(1, (y - 63) / 137.0));
        return 0.4 + 0.8 * t;
    }

    static double stormFactor(EnvironmentSample env) {
        return env.thundering() ? 1.6 : env.raining() ? 1.25 : 1.0;
    }

    /** Each solid block near the hub steals 2.5% of the wind, floor at 20%. */
    public static double obstructionFactor(int solidBlocks) {
        return Math.max(0.2, 1.0 - solidBlocks / 40.0);
    }

    /** Tier 1 power curve. */
    public double power(double speed) {
        return power(speed, ratedWatts[0]);
    }

    public double power(double speed, double rated) {
        if (speed < cutIn || speed >= cutOut) return 0;
        if (speed >= ratedSpeed) return rated;
        double t = (speed - cutIn) / (ratedSpeed - cutIn);
        return rated * t * t * t;
    }
}
