package dev.mclectric.core;

/**
 * Generator configuration and running state. {@code typeId} selects a {@code GeneratorType} from the
 * registry. Fuelled generators use {@link #fuel()}/{@link #running()}; batteries use
 * {@link #storedKwh()}. {@link #mode()} means AUTO/ON/OFF for gas generators and AUTO/CHARGE/OFF
 * for batteries; renewables ignore it.
 */
public final class GeneratorState {
    public static final String AUTO = "AUTO";
    public static final String ON = "ON";
    public static final String OFF = "OFF";
    public static final String CHARGE = "CHARGE";

    private String typeId;
    private double outputVoltage;
    private String mode;
    /** Gas cans of fuel in the tank. */
    private double fuel;
    /** Engine running (gas generators). Controlled by the network manager's start/stop logic. */
    private boolean running;
    /** Energy stored (batteries), kWh. */
    private double storedKwh;

    private GeneratorState() { }

    public GeneratorState(String typeId, double outputVoltage) {
        this.typeId = typeId;
        this.outputVoltage = outputVoltage;
        this.mode = AUTO;
    }

    public String typeId() { return typeId; }
    public double outputVoltage() { return outputVoltage; }
    public void setOutputVoltage(double v) { this.outputVoltage = v; }

    public String mode() { return mode == null ? AUTO : mode; }
    public void setMode(String mode) { this.mode = mode; }

    public double fuel() { return fuel; }
    public void setFuel(double fuel) { this.fuel = Math.max(0, fuel); }

    public boolean running() { return running; }
    public void setRunning(boolean running) { this.running = running; }

    public double storedKwh() { return storedKwh; }
    public void setStoredKwh(double kwh) { this.storedKwh = Math.max(0, kwh); }
}
