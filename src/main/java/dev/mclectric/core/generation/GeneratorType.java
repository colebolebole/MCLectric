package dev.mclectric.core.generation;

import dev.mclectric.core.Node;

/**
 * A kind of power source. Implement this and register it in {@link GeneratorRegistry} to add new
 * sources (hydro, nuclear, ...) without touching the simulator. Every type comes in three tiers:
 * Tier 1 is house-scale, Tiers 2 and 3 are sized for power plants (a plant is simply many generators).
 */
public interface GeneratorType {

    /** Stable id stored in saved data, e.g. {@code "solar"}. */
    String id();

    String displayName();

    /** Nameplate maximum output (W) of a tier (1..3). */
    double ratedWatts(int tier);

    /** Nameplate output of this particular generator. */
    default double ratedWatts(Node node) {
        return ratedWatts(node.generator() == null ? 1 : node.generator().tier());
    }

    /** Power this generator can produce right now under the given conditions (W, >= 0). */
    double outputWatts(EnvironmentSample env, Node node);

    /** Clamps a tier to 1..3 and turns it into an array index. */
    static int index(int tier) {
        return Math.max(1, Math.min(3, tier)) - 1;
    }
}
