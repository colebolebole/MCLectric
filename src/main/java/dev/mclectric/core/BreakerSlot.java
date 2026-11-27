package dev.mclectric.core;

/** One installed circuit breaker (branch or main). Mutable simulation state. */
public final class BreakerSlot {
    private int amps;
    private BreakerState state = BreakerState.ON;
    /** Thermal trip accumulator, 0..1. Reaching 1 trips the breaker. */
    private double heat;
    private boolean burnt;

    private BreakerSlot() { }

    public BreakerSlot(int amps) {
        this.amps = amps;
    }

    public int amps() { return amps; }
    public BreakerState state() { return state; }
    public double heat() { return heat; }
    public void setHeat(double heat) { this.heat = heat; }
    public boolean burnt() { return burnt; }
    public void setBurnt(boolean burnt) { this.burnt = burnt; }

    /** Sets ON/OFF/TRIPPED. Resetting a trip keeps some residual heat so instant re-trips are realistic. */
    public void setState(BreakerState state) {
        this.state = state;
        if (state != BreakerState.TRIPPED) heat = Math.min(heat, 0.5);
    }

    /** True if current can pass through this breaker right now. */
    public boolean conducting() {
        return !burnt && state == BreakerState.ON;
    }
}
