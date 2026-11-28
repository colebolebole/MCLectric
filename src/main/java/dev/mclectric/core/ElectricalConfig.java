package dev.mclectric.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Tunable electrical constants. Defaults are sane for play; the Bukkit layer overwrites them
 * from config.yml. Plain mutable fields on purpose (simple to load and to tweak in tests).
 */
public final class ElectricalConfig {

    /** Fractional overvoltage tolerated before a component burns out (0.10 = +10%). */
    public double overvoltageTolerance = 0.10;
    /** Below this fraction of rated voltage a load browns out (stays off, no damage). */
    public double brownoutThreshold = 0.80;

    /** Output voltages a generator may be set to. */
    public List<Double> generatorVoltages = new ArrayList<>(List.of(120.0, 230.0));
    /** Every voltage tap a transformer side may be set to. */
    public List<Double> transformerVoltages = new ArrayList<>(List.of(120.0, 230.0, 7200.0, 14400.0, 69000.0, 138000.0));
    /** Voltage variants for panels, switches and lights. */
    public List<Double> distributionVoltages = new ArrayList<>(List.of(120.0, 230.0));

    public final Map<CableType, CableSpec> cables = new EnumMap<>(CableType.class);

    /** Ratio of rated current at/above which a breaker trips instantly (magnetic trip). */
    public double breakerInstantMultiple = 5.0;
    /** Thermal trip constant (s). Time to trip at ratio r is about constant / (r^2 - 1). */
    public double breakerTripConstant = 30.0;
    /** Seconds for a fully heated breaker to cool completely. */
    public double breakerCoolTime = 20.0;

    public double transformerEfficiency = 0.98;
    public double transformerDefaultKva = 25.0;
    /** Overheat constant (s) for transformers, same curve as breakers. */
    public double transformerHeatConstant = 60.0;
    public double transformerCoolTime = 60.0;

    /** Grid battery tiers 1..3: usable capacity (kWh) and max charge/discharge power (W). */
    public double[] batteryCapacities = {13.5, 100, 1000};
    public double[] batteryRates = {5_000, 25_000, 250_000};
    /** One-way battery efficiency (charging and discharging each lose this much). */
    public double batteryEfficiency = 0.95;

    /** Battery chargers accept up to this input voltage (plus tolerance). */
    public double chargerRatedVoltage = 240.0;

    public double batteryCapacityKwh(int tier) { return batteryCapacities[Math.max(1, Math.min(3, tier)) - 1]; }
    public double batteryRateWatts(int tier) { return batteryRates[Math.max(1, Math.min(3, tier)) - 1]; }

    /** Transfer switches are rated for both home voltages. */
    public double transferSwitchRatedVoltage = 240.0;

    public int panelSlots = 12;
    public double lightWatts = 60.0;

    public ElectricalConfig() {
        cables.put(CableType.OVERHEAD, new CableSpec(0.005, 32, 8, 14400));
        cables.put(CableType.UNDERGROUND, new CableSpec(0.004, 24, 4, 14400));
        cables.put(CableType.HIGH_VOLTAGE, new CableSpec(0.001, 64, 8, 230000));
    }

    public CableSpec cable(CableType t) {
        return cables.get(t);
    }

    /**
     * @param ohmsPerBlock  conductor resistance per block of run (both conductors combined)
     * @param maxSpan       maximum distance in blocks for a single link
     * @param blocksPerItem how many blocks of run one cable item covers
     * @param maxVoltage    highest voltage the cable's insulation is rated for; more flashes it over
     */
    public record CableSpec(double ohmsPerBlock, double maxSpan, double blocksPerItem, double maxVoltage) { }
}
