package dev.mclectric.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-node snapshot from the last solve. Fields are public for cheap reads by the UI layer;
 * treat instances as read-only outside {@link Simulator}.
 */
public final class NodeReport {
    public NodeStatus status = NodeStatus.UNPOWERED;
    /** Voltage actually present at the node after sag (V). For transformers: primary side. */
    public double voltage;
    /** Current through the node (A). Panels: main current. Lights/switches: their draw. */
    public double current;
    /** Real power through/at the node (W). */
    public double watts;

    // generator extras
    /** Power the generator could produce right now (W). */
    public double availableWatts;
    /** Power the generator is actually delivering (W). */
    public double deliveredWatts;

    // transformer extras
    /** Secondary voltage before sag (V). */
    public double secondaryVoltage;
    /** Transformer throughput (kVA). */
    public double loadKva;

    // transfer switch extras
    /** Voltage on the utility (main) input and on the generator (backup) input. */
    public double mainVoltage;
    public double backupVoltage;
    /** True while the switch is connected to the backup source. */
    public boolean onBackup;

    // battery extras: deliveredWatts is negative while charging
    /** State of charge, 0..1. */
    public double chargeFraction;

    // panel extras
    public final List<CircuitReport> circuits = new ArrayList<>();

    /** True when the device is doing its job (lamp lit, panel live, generator producing). */
    public boolean powered() {
        return status == NodeStatus.POWERED;
    }

    public CircuitReport circuit(int index) {
        for (CircuitReport c : circuits) if (c.index == index) return c;
        return null;
    }
}
