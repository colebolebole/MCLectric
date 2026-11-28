package dev.mclectric.core.generation;

import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;

/**
 * Grid battery, in three tiers (home, plant, utility scale). In the generator registry it reports
 * what it could discharge right now; the simulator dispatches it last: it discharges only to cover
 * what other generation can't, and charges from surplus generation (or from a Battery Charger).
 * Modes: AUTO (charge and discharge), CHARGE (charge only, hold the energy in reserve), OFF.
 */
public final class BatteryStorage implements GeneratorType {
    public static final String ID = "battery";

    private final ElectricalConfig cfg;

    public BatteryStorage(ElectricalConfig cfg) {
        this.cfg = cfg;
    }

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Grid Battery"; }
    @Override public double ratedWatts(int tier) { return cfg.batteryRateWatts(tier); }

    public double capacityKwh(int tier) { return cfg.batteryCapacityKwh(tier); }

    public double capacityKwh(Node node) { return capacityKwh(node.generator().tier()); }

    @Override
    public double outputWatts(EnvironmentSample env, Node node) {
        GeneratorState g = node.generator();
        return GeneratorState.AUTO.equals(g.mode()) && g.storedKwh() > 1e-6 ? ratedWatts(g.tier()) : 0;
    }

    public static boolean is(Node n) {
        return n.generator() != null && ID.equals(n.generator().typeId());
    }
}
