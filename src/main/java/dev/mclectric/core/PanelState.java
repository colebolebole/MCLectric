package dev.mclectric.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Electrical panel contents: an optional main breaker and a fixed number of circuit slots.
 * A {@code null} slot means no breaker is installed there. Slot index == circuit index.
 * Circuits can carry a player-chosen nickname that stays with the slot when breakers are swapped.
 */
public final class PanelState {
    /** Longest nickname allowed, in characters. */
    public static final int MAX_LABEL = 24;

    private BreakerSlot main;
    private List<BreakerSlot> circuits;
    /** Circuit nicknames by slot; null (older saves) or null entries mean unnamed. */
    private List<String> labels;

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

    /** The nickname of circuit {@code i}, or null if it has none. */
    public String label(int i) {
        if (labels == null || i < 0 || i >= labels.size()) return null;
        String l = labels.get(i);
        return l == null || l.isBlank() ? null : l;
    }

    /** Sets (or with null/blank, clears) circuit {@code i}'s nickname. @return the stored name or null */
    public String setLabel(int i, String label) {
        if (i < 0 || i >= circuits.size()) return null;
        String clean = cleanLabel(label);
        if (labels == null) labels = new ArrayList<>(Collections.nCopies(circuits.size(), (String) null));
        while (labels.size() < circuits.size()) labels.add(null);
        labels.set(i, clean);
        return clean;
    }

    /** "Circuit 3" or "Circuit 3 | Basement". */
    public String circuitName(int i) {
        String l = label(i);
        return "Circuit " + (i + 1) + (l == null ? "" : " | " + l);
    }

    /** Trims, strips formatting codes and control characters, and caps the length; null if empty. */
    public static String cleanLabel(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("§.", "").replaceAll("\\p{Cntrl}", "").strip();
        if (s.length() > MAX_LABEL) s = s.substring(0, MAX_LABEL).strip();
        return s.isEmpty() ? null : s;
    }
}
