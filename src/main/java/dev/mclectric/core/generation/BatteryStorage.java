package dev.mclectric.core.generation;

import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;

/**
 * Grid battery. In the generator registry it reports what it could discharge right now; the
 * simulator dispatches it: batteries discharge only to cover a shortfall that other generation
 * can't, and charge from surplus generation. Modes: AUTO (charge and discharge), CHARGE (charge
 * only, hold the energy in reserve), OFF.
 */
public final class BatteryStorage implements GeneratorType {
    public static final String ID = "battery";

    private final double capacityKwh;
    private final double rateWatts;

    public BatteryStorage(double capacityKwh, double rateWatts) {
        this.capacityKwh = capacityKwh;
        this.rateWatts = rateWatts;
    }

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Grid Battery"; }
    @Override public double ratedWatts() { return rateWatts; }

    public double capacityKwh() { return capacityKwh; }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        GeneratorState g = node.generator();
        return GeneratorState.AUTO.equals(g.mode()) && g.storedKwh() > 1e-6 ? rateWatts : 0;
    }

    public static boolean is(Node n) {
        return n.generator() != null && ID.equals(n.generator().typeId());
    }
}
