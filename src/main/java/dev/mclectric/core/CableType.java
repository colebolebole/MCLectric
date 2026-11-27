package dev.mclectric.core;

public enum CableType {
    /** Neighbourhood distribution line strung between poles; needs line of sight; can be hit by lightning. */
    OVERHEAD,
    /** Buried through solid ground; storm-proof; more expensive. */
    UNDERGROUND,
    /**
     * Long-range transmission line: rated for transmission voltages (69-230 kV), long spans and very
     * low resistance. Overhead, so it needs line of sight and can be hit by lightning.
     */
    HIGH_VOLTAGE;

    /** True for cables strung through the air (drawn as wires, hit by lightning). */
    public boolean aerial() {
        return this != UNDERGROUND;
    }
}
