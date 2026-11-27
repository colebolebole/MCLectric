package dev.mclectric.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Electrical panel contents: an optional main breaker and a fixed number of circuit slots.
 * A {@code null} slot means no breaker is installed there. Slot index == circuit index.
 */
public final class PanelState {
    private BreakerSlot main;
    private List<BreakerSlot> circuits;

    private PanelState() { }

    public PanelState(int slots) {
        this.circuits = new ArrayList<>(Collections.nCopies(slots, (BreakerSlot) null));
    }

    public BreakerSlot main() { return main; }
    public void setMain(BreakerSlot main) { this.main = main; }

    public int slotCount() { return circuits.size(); }

    /** @return the breaker in slot {@code i}, or null if empty / out of range. */
    public BreakerSlot circuit(int i) {
        return i >= 0 && i < circuits.size() ? circuits.get(i) : null;
    }

    public void setCircuit(int i, BreakerSlot slot) { circuits.set(i, slot); }
}
