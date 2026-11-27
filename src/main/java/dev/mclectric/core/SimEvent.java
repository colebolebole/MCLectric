package dev.mclectric.core;

import java.util.UUID;

/**
 * Something that happened during a solve and deserves feedback in the world.
 *
 * @param node    node involved (for breaker events: the panel; for LINE_FAULT: the line's upstream end)
 * @param circuit breaker slot for breaker events, {@link #MAIN} for the main breaker, otherwise -1
 * @param value   relevant measurement (volts for BURN/LINE_FAULT, amps for TRIP, kVA for OVERHEAT)
 * @param link    the cable involved (LINE_FAULT only), otherwise null
 */
public record SimEvent(Type type, UUID node, int circuit, double value, String reason, UUID link) {

    public static final int NONE = -1;
    public static final int MAIN = -2;

    public SimEvent(Type type, UUID node, int circuit, double value, String reason) {
        this(type, node, circuit, value, reason, null);
    }

    public enum Type {
        /** Component destroyed by overvoltage (node, or a breaker when circuit >= 0 / MAIN). */
        BURN,
        /** Breaker tripped on overcurrent. */
        TRIP,
        /** Transformer cooked by sustained overload (followed by a BURN). */
        OVERHEAT,
        /** A cable carried more voltage than it is rated for and flashed over; the cable is destroyed. */
        LINE_FAULT,
        /** A transfer switch changed source (value 1 = to backup, 0 = back to main). */
        TRANSFER
    }
}
