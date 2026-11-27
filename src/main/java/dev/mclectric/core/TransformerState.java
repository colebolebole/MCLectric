package dev.mclectric.core;

/** Transformer taps and thermal state. Output voltage = input * secondary / primary. */
public final class TransformerState {
    private double primaryVoltage;
    private double secondaryVoltage;
    private double kvaRating;
    /** Overload heat accumulator, 0..1. Reaching 1 burns the transformer out. */
    private double heat;

    private TransformerState() { }

    public TransformerState(double primaryVoltage, double secondaryVoltage, double kvaRating) {
        this.primaryVoltage = primaryVoltage;
        this.secondaryVoltage = secondaryVoltage;
        this.kvaRating = kvaRating;
    }

    public double primaryVoltage() { return primaryVoltage; }
    public void setPrimaryVoltage(double v) { this.primaryVoltage = v; }
    public double secondaryVoltage() { return secondaryVoltage; }
    public void setSecondaryVoltage(double v) { this.secondaryVoltage = v; }
    public double kvaRating() { return kvaRating; }
    public void setKvaRating(double kva) { this.kvaRating = kva; }
    public double heat() { return heat; }
    public void setHeat(double heat) { this.heat = heat; }

    public double ratio() { return primaryVoltage <= 0 ? 0 : secondaryVoltage / primaryVoltage; }
    public boolean isStepUp() { return secondaryVoltage > primaryVoltage; }
}
