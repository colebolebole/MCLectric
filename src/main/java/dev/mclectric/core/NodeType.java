package dev.mclectric.core;

/**
 * Kinds of electrical nodes. A circuit breaker is NOT a node: breakers live in a
 * {@link PanelState} slot and each slot is one circuit.
 */
public enum NodeType {
    /** Any power source (solar, wind, future types) - see {@link GeneratorState#typeId()}. */
    GENERATOR,
    /** Utility pole insulator / junction. Joins line segments; carries any voltage. */
    POLE,
    /** Step-up or step-down transformer with a primary and secondary side. */
    TRANSFORMER,
    /** Home electrical panel holding a main breaker and branch circuit breakers. */
    PANEL,
    /** Light switch between a circuit and its lights. */
    SWITCH,
    /** Powered light (Redstone Lamp). */
    LIGHT;

    /** Node types that take part in a "bus" (the part of the grid above the panels). */
    public boolean isBusMember() {
        return this == GENERATOR || this == POLE || this == TRANSFORMER || this == PANEL;
    }
}
