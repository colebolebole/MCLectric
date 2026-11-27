package dev.mclectric.core;

/** Generator configuration. {@code typeId} selects a {@code GeneratorType} from the registry. */
public final class GeneratorState {
    private String typeId;
    private double outputVoltage;

    private GeneratorState() { }

    public GeneratorState(String typeId, double outputVoltage) {
        this.typeId = typeId;
        this.outputVoltage = outputVoltage;
    }

    public String typeId() { return typeId; }
    public double outputVoltage() { return outputVoltage; }
    public void setOutputVoltage(double v) { this.outputVoltage = v; }
}
