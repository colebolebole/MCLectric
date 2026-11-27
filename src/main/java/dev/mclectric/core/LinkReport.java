package dev.mclectric.core;

/** Snapshot of one cable from the last solve. */
public final class LinkReport {
    public double voltage;
    public double current;
    public double lossWatts;

    public boolean energized() {
        return voltage > 0;
    }
}
