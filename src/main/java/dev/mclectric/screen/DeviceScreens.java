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

    // ---- transfer switch -------------------------------------------------------------------

    public static Screen transferSwitch(Node ts, NodeReport r) {
        Screen s = Screen.titled("Transfer Sw", "ATS");
        if (ts.burnt()) {
            return s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
        }
        boolean mainLive = r.mainVoltage > 0, backupLive = r.backupVoltage > 0;
        if (ts.onBackup()) {
            s.tone(new Screen.Tone(0x9A6400, "⚙")).big("GEN", NamedTextColor.GOLD);
        } else if (mainLive) {
            s.tone(Screen.Tone.LIVE).big("MAIN", NamedTextColor.GREEN);
        } else {
            s.tone(Screen.Tone.ALERT).big("OUT", NamedTextColor.RED);
        }
        s.line(Component.text("Utility ", DIM).append(mainLive
                ? Component.text(Simulator.fmtV(r.mainVoltage), NamedTextColor.GREEN)
                : Component.text("out", NamedTextColor.RED)));
        s.line(Component.text("Backup ", DIM).append(backupLive
                ? Component.text(Simulator.fmtV(r.backupVoltage), NamedTextColor.GREEN)
                : Component.text(mainLive ? "standby" : "starting…", NamedTextColor.GRAY)));
        s.line(String.format(Locale.ROOT, "Load %.1fA", r.voltage > 0 ? r.watts / r.voltage : 0), DIM);
        return s;
    }

    // ---- generating station ----------------------------------------------------------------

    public static Screen station(Node st, NodeReport r, int generators, int producing, double watts, double rated) {
        Screen s = Screen.titled("Station", generators + (generators == 1 ? " gen" : " gens"));
        if (st.burnt()) {
            return s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
        }
        if (r.status == NodeStatus.LOOP_FAULT) {
            return s.tone(Screen.Tone.FAULT).big("--", NamedTextColor.GRAY).line("Loop fault", NamedTextColor.RED);
        }
        if (generators == 0) {
            return s.tone(Screen.Tone.ALERT).big("--", NamedTextColor.GRAY)
                    .line("No generators", NamedTextColor.GOLD).line("Link generators in", DIM);
        }
        double use = rated <= 0 ? 0 : Math.max(0, watts) / rated;
        if (watts > 1) {
            s.tone(use > 0.95 ? Screen.Tone.OVERLOAD : Screen.Tone.LIVE).big(kw(watts), NamedTextColor.WHITE);
        } else if (r.voltage > 0) {
            s.tone(Screen.Tone.IDLE).big("0W", NamedTextColor.GRAY);
        } else {
            s.tone(Screen.Tone.IDLE).big("OFF", NamedTextColor.GRAY);
        }
        s.line(producing + "/" + generators + " producing", producing > 0 ? NamedTextColor.GREEN : DIM);
        s.line(Component.text("Output ", DIM).append(Screen.bar(use, 8, loadColor(use))));
        s.line("Capacity " + kw(rated) + (r.voltage > 0 ? " · " + Simulator.fmtV(r.voltage) : ""), DIM);
        return s;
    }

    // ---- battery charger -------------------------------------------------------------------

    public static Screen charger(Node c, NodeReport r) {
        Screen s = Screen.titled("Charger", Simulator.fmtV(c.ratedVoltage()));
        if (c.burnt()) {
            return s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
        }
        if (r.status == NodeStatus.LOOP_FAULT) {
            return s.tone(Screen.Tone.FAULT).big("--", NamedTextColor.GRAY).line("Loop fault", NamedTextColor.RED);
        }
        boolean inputLive = r.voltage > 0;
        if (!inputLive) {
            return s.tone(Screen.Tone.IDLE).big("--", NamedTextColor.GRAY)
                    .line("No input power", DIM).line("Batteries on their own", DIM);
        }
        if (r.secondaryVoltage <= 0) {
            return s.tone(Screen.Tone.ALERT).big("--", NamedTextColor.GRAY)
                    .line("In " + Simulator.fmtV(r.voltage), NamedTextColor.WHITE)
                    .line("No battery linked", NamedTextColor.GOLD);
        }
        if (r.watts > 1) {
            s.tone(new Screen.Tone(0x1F5F9F, "▲")).big(kw(r.watts), NamedTextColor.WHITE)
                    .line("Charging", NamedTextColor.AQUA);
        } else {
            s.tone(Screen.Tone.LIVE).big("FULL", NamedTextColor.GREEN).line("Batteries topped up", NamedTextColor.GREEN);
        }
        s.line("In " + Simulator.fmtV(r.voltage) + " · Out " + Simulator.fmtV(r.secondaryVoltage), DIM);
        return s;
    }

    // ---- fuelled generator -----------------------------------------------------------------

    public static Screen fuelGenerator(Node n, NodeReport r, dev.mclectric.core.generation.FuelGenerator fg,
                                       boolean starting) {
        var gs = n.generator();
        String title = switch (fg.id()) {
            case "coal" -> "Coal Gen";
            case "oil" -> "Oil Gen";
            default -> "Gas Gen";
        };
        Screen s = Screen.titled(title + " T" + gs.tier(), Simulator.fmtV(gs.outputVoltage()));
        double fuelFrac = fg.tankUnits(gs.tier()) <= 0 ? 0 : gs.fuel() / fg.tankUnits(gs.tier());
        if (n.burnt()) {
            return s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
        }
        if (gs.running()) {
            s.tone(Screen.Tone.LIVE).big(kw(r.deliveredWatts), NamedTextColor.WHITE)
                    .line("Running · " + gs.mode(), NamedTextColor.GREEN);
        } else if (starting) {
            s.tone(Screen.Tone.ALERT).big("START", NamedTextColor.GOLD).line("Warming up…", NamedTextColor.GOLD);
        } else if (gs.fuel() <= 0) {
            s.tone(Screen.Tone.FAULT).big("EMPTY", NamedTextColor.RED).line("Out of fuel", NamedTextColor.RED);
        } else {
            s.tone(Screen.Tone.IDLE).big("OFF", NamedTextColor.GRAY)
                    .line(GeneratorStateWords.mode(gs.mode()), DIM);
        }
        s.line(Component.text("Fuel ", DIM).append(Screen.bar(fuelFrac, 8,
                fuelFrac < 0.2 ? NamedTextColor.RED : fuelFrac < 0.5 ? NamedTextColor.YELLOW : NamedTextColor.GREEN)));
        if (gs.running()) {
            double mins = fg.minutesLeft(gs.tier(), gs.fuel(), r.deliveredWatts);
            s.line(Double.isFinite(mins) ? String.format(Locale.ROOT, "%.0f min left", mins) : "", DIM);
        } else {
            s.line("Rated " + kw(fg.ratedWatts(n)), DIM);
        }
        return s;
    }

    // ---- grid battery ----------------------------------------------------------------------

    public static Screen battery(Node n, NodeReport r, dev.mclectric.core.generation.BatteryStorage bat) {
        var gs = n.generator();
        Screen s = Screen.titled("Battery T" + gs.tier(), gs.mode());
        double frac = bat.capacityKwh(n) <= 0 ? 0 : gs.storedKwh() / bat.capacityKwh(n);
        if (n.burnt()) {
            return s.tone(Screen.Tone.FAULT).big("DEAD", NamedTextColor.RED)
                    .line("Burnt out", NamedTextColor.RED).line("Break and replace", DIM);
        }
        double w = r.deliveredWatts;
        if (w > 1) {
            s.tone(new Screen.Tone(0xA8521C, "▼")).line("Discharging " + kw(w), NamedTextColor.GOLD);
        } else if (w < -1) {
            s.tone(new Screen.Tone(0x1F5F9F, "▲")).line("Charging " + kw(-w), NamedTextColor.AQUA);
        } else {
            s.tone(Screen.Tone.IDLE).line(frac >= 0.999 ? "Full · standby" : "Idle", DIM);
        }
        s.big(Math.round(frac * 100) + "%", frac < 0.15 ? NamedTextColor.RED : NamedTextColor.WHITE);
        s.line(Screen.bar(frac, 10, frac < 0.15 ? NamedTextColor.RED : frac < 0.5 ? NamedTextColor.YELLOW : NamedTextColor.GREEN));
        s.line(String.format(Locale.ROOT, "%.1f / %.0f kWh", gs.storedKwh(), bat.capacityKwh(n)), DIM);
        return s;
    }

    private static String kw(double watts) {
        return watts >= 1000 ? String.format(Locale.ROOT, "%.1fkW", watts / 1000) : Math.round(watts) + "W";
    }

    /** Wording for generator modes on screens. */
    private static final class GeneratorStateWords {
        static String mode(String mode) {
            return switch (mode) {
                case "AUTO" -> "Auto · standby";
                case "ON" -> "Manual on";
                default -> "Switched off";
            };
        }
    }

    private static TextColor loadColor(double load) {
        return load < 0.8 ? NamedTextColor.GREEN : load <= 1.0 ? NamedTextColor.YELLOW : NamedTextColor.RED;
    }
}
