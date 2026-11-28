package dev.mclectric.core;

/**
 * Kinds of electrical nodes. A circuit breaker is NOT a node: breakers live in a
 * {@link PanelState} slot and each slot is one circuit.
 */
public enum NodeType {
    /** Any power source (solar, wind, gas, battery, future types) - see {@link GeneratorState#typeId()}. */
    GENERATOR,
    /**
     * Generating station: the hub of a power plant. Any number of generators link into it, and the
     * station exports their combined output to the grid. Generators can only reach the grid through
     * a station (or feed a house directly through a transfer switch or charger).
     */
    STATION,
    /** Utility pole insulator / junction. Joins line segments; carries any voltage. */
    POLE,
    /** Step-up or step-down transformer with a primary and secondary side. */
    TRANSFORMER,
    /**
     * Automatic transfer switch: two inputs (utility MAIN and generator BACKUP), one output to a panel.
     * Links into it use {@link Link#circuit()} = {@link #INPUT_MAIN} or {@link #INPUT_BACKUP}.
     */
    TRANSFER_SWITCH,
    /**
     * Battery charger: takes power from its input (utility, a pole, a transformer, even solar) and
     * charges the Grid Batteries it feeds. One-way, so a battery can never backfeed through it.
     */
    CHARGER,
    /** Home electrical panel holding a main breaker and branch circuit breakers. */
    PANEL,
    /** Light switch between a circuit and its lights. */
    SWITCH,
    /** Powered light (Redstone Lamp). */
    LIGHT;

    public static final int INPUT_MAIN = 0;
    public static final int INPUT_BACKUP = 1;

    /** Node types that take part in a "bus" (the part of the grid above the panels). */
    public boolean isBusMember() {
        return this == GENERATOR || this == STATION || this == POLE || this == TRANSFORMER || this == TRANSFER_SWITCH
                || this == CHARGER || this == PANEL;
    }
}
