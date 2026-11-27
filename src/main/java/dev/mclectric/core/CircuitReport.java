package dev.mclectric.core;

/** Snapshot of one panel circuit from the last solve. */
public final class CircuitReport {
    public final int index;
    public NodeStatus status = NodeStatus.UNPOWERED;
    public double voltage;
    public double amps;
    public double watts;
    /** Breaker rating (A), 0 if empty. */
    public int rating;

    public CircuitReport(int index) {
        this.index = index;
    }

    /** Load as a fraction of breaker rating (1.0 = at rating). */
    public double loadFraction() {
        return rating <= 0 ? 0 : amps / rating;
    }
}
