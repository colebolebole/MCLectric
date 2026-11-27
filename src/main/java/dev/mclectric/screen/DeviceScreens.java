package dev.mclectric.screen;

import dev.mclectric.core.BreakerSlot;
import dev.mclectric.core.CircuitReport;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.NodeStatus;
import dev.mclectric.core.PanelState;
import dev.mclectric.core.Simulator;
import dev.mclectric.core.TransformerState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.Locale;

/** Builds the {@link Screen} each kind of device shows. Pure. */
public final class DeviceScreens {
    private DeviceScreens() { }

    private static final TextColor DIM = NamedTextColor.GRAY;

    // ---- electrical panel ----------------------------------------------------------------

    public static Screen panel(Node panel, NodeReport r) {
        PanelState ps = panel.panel();
        BreakerSlot main = ps.main();
        NodeStatus st = panel.burnt() ? NodeStatus.BURNT : r.status;

        int installed = 0, tripped = 0;
        for (int i = 0; i < ps.slotCount(); i++) if (ps.circuit(i) != null) installed++;
        for (CircuitReport c : r.circuits) if (c.status == NodeStatus.TRIPPED) tripped++;

        double load = main == null || main.amps() <= 0 ? 0 : r.current / main.amps();
        Screen s = Screen.titled("Panel", Simulator.fmtV(panel.ratedVoltage()))
                .attention(st == NodeStatus.POWERED ? tripped : 0);

        switch (st) {
            case POWERED -> {
                s.tone(load > 0.8 ? Screen.Tone.OVERLOAD : Screen.Tone.LIVE)
                        .big(String.format(Locale.ROOT, "%.1fA", r.current), NamedTextColor.WHITE)
                        .line(Component.text("Load ", DIM).append(Screen.bar(load, 8, loadColor(load))));
                s.line(tripped > 0 ? tripped + " circuit" + (tripped == 1 ? "" : "s") + " tripped" : "All circuits on",
                        tripped > 0 ? NamedTextColor.GOLD : NamedTextColor.GREEN);
            }
            case TRIPPED -> s.tone(Screen.Tone.ALERT).big("TRIP", NamedTextColor.GOLD)
                    .line("Main breaker tripped", NamedTextColor.GOLD).line("Reset it in the panel", DIM);
            case OFF -> s.tone(Screen.Tone.IDLE).big("OFF", NamedTextColor.GRAY)
                    .line("Main breaker off", DIM);
            case NO_MAIN_BREAKER -> s.tone(Screen.Tone.ALERT).big("--", NamedTextColor.GRAY)
                    .line("No main breaker", NamedTextColor.RED).line("Install one to power on", DIM);
            case NO_SERVICE_TRANSFORMER -> s.tone(Screen.Tone.FAULT).big("--", NamedTextColor.GRAY)
                    .line("Needs a transformer", NamedTextColor.RED).line("Feed it via step-down", DIM);
            case LOOP_FAULT -> s.tone(Screen.Tone.FAULT).big("--", NamedTextColor.GRAY)
                    .line("Loop fault upstream", NamedTextColor.RED);
            case BURNT -> s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
            default -> s.tone(Screen.Tone.IDLE).big("--", NamedTextColor.GRAY)
                    .line("No power", DIM);
        }
        s.line((main == null ? "No main" : "Main " + main.amps() + "A") + " · " + installed + "/" + ps.slotCount() + " ckts", DIM);
        return s;
    }

    // ---- transformer -----------------------------------------------------------------------

    public static Screen transformer(Node t, NodeReport r) {
        TransformerState ts = t.transformer();
        String taps = Simulator.fmtV(ts.primaryVoltage()) + " → " + Simulator.fmtV(ts.secondaryVoltage());
        Screen s = Screen.titled("Transformer", ts.isStepUp() ? "Step-up" : "Step-down");
        double load = ts.kvaRating() <= 0 ? 0 : r.loadKva / ts.kvaRating();

        if (t.burnt()) {
            return s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line(taps, NamedTextColor.WHITE).line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
        }
        if (r.status == NodeStatus.LOOP_FAULT) {
            return s.tone(Screen.Tone.FAULT).big("--", NamedTextColor.GRAY)
                    .line(taps, NamedTextColor.WHITE).line("Loop fault", NamedTextColor.RED);
        }
        if (r.status != NodeStatus.POWERED) {
            return s.tone(Screen.Tone.IDLE).big("--", NamedTextColor.GRAY)
                    .line(taps, NamedTextColor.WHITE).line("De-energized", DIM)
                    .line(String.format(Locale.ROOT, "Rated %.0f kVA", ts.kvaRating()), DIM);
        }
        boolean hot = ts.heat() > 0.01;
        s.tone(hot || load > 1.0 ? Screen.Tone.OVERLOAD : Screen.Tone.LIVE)
                .big(String.format(Locale.ROOT, "%.1fkVA", r.loadKva), NamedTextColor.WHITE)
                .line(taps, NamedTextColor.WHITE)
                .line(Component.text("Load ", DIM).append(Screen.bar(load, 8, loadColor(load))))
                .line("In " + Simulator.fmtV(r.voltage) + " · Out " + Simulator.fmtV(r.secondaryVoltage), DIM);
        if (hot) s.line(Component.text("Heat ", NamedTextColor.GOLD).append(Screen.bar(ts.heat(), 8, NamedTextColor.RED)));
        return s;
    }

    private static TextColor loadColor(double load) {
        return load < 0.8 ? NamedTextColor.GREEN : load <= 1.0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
    }
}
