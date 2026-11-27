package dev.mclectric.core;

import java.util.UUID;

/**
 * Something that happened during a solve and deserves feedback in the world.
 *
 * @param node    node involved (for breaker events: the panel)
 * @param circuit breaker slot for breaker events, {@link #MAIN} for the main breaker, otherwise -1
 * @param value   relevant measurement (volts for BURN, amps for TRIP, kVA for OVERHEAT)
 */
public record SimEvent(Type type, UUID node, int circuit, double value, String reason) {

    public static final int NONE = -1;
    public static final int MAIN = -2;

    public enum Type {
        /** Component destroyed by overvoltage (node, or a breaker when circuit >= 0 / MAIN). */
        BURN,
        /** Breaker tripped on overcurrent. */
        TRIP,
        /** Transformer cooked by sustained overload (followed by a BURN). */
        OVERHEAT
    }
}
