package dev.mclectric.core.generation;

import dev.mclectric.core.Node;

/**
 * A kind of power source. Implement this and register it in {@link GeneratorRegistry} to add new
 * sources (hydro, coal, nuclear, ...) without touching the simulator.
 */
public interface GeneratorType {

    /** Stable id stored in saved data, e.g. {@code "solar"}. */
    String id();

    String displayName();

    /** Nameplate maximum output (W), for UI. */
    double ratedWatts();

    /** Power this generator can produce right now under the given conditions (W, >= 0). */
    double outputWatts(EnvironmentSample env, Node node);
}
