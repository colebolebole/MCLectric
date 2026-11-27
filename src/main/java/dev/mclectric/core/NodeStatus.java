package dev.mclectric.core;

/** Outcome of the last solve for one node (or one panel circuit). */
public enum NodeStatus {
    /** Energized and working. */
    POWERED("Powered"),
    /** No voltage present. */
    UNPOWERED("No power"),
    /** Voltage present but below the brownout threshold; not working, not damaged. */
    BROWNOUT("Brownout"),
    /** Destroyed by overvoltage/overheating. Must be replaced. */
    BURNT("Burnt out"),
    /** A breaker upstream (or this circuit's own breaker) is tripped. */
    TRIPPED("Breaker tripped"),
    /** A switch upstream (or this switch) is off, or a breaker was switched off by hand. */
    OFF("Switched off"),
    /** Panel has no main breaker installed. */
    NO_MAIN_BREAKER("No main breaker"),
    /** Panel is wired directly to generation without a service transformer. */
    NO_SERVICE_TRANSFORMER("Needs a service transformer"),
    /** Transformers form a loop; the affected section is shut down for safety. */
    LOOP_FAULT("Loop fault"),
    /** Generator producing nothing (night, no wind, ...). */
    IDLE("Idle");

    private final String label;

    NodeStatus(String label) { this.label = label; }

    public String label() { return label; }
}
