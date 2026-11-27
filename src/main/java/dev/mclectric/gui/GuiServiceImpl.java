package dev.mclectric.gui;

import dev.mclectric.Services;
import dev.mclectric.core.BlockKey;
import dev.mclectric.core.BreakerSlot;
import dev.mclectric.core.CircuitReport;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.NodeStatus;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.PanelState;
import dev.mclectric.core.SimulationResult;
import dev.mclectric.core.TransformerState;
import dev.mclectric.core.generation.GeneratorType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import static dev.mclectric.gui.GuiItems.*;

/**
 * Inventory GUIs and the inspect readout. Every click in one of our inventories is cancelled;
 * only top-inventory slots are then interpreted.
 */
public final class GuiServiceImpl implements GuiService, Listener {

    private final Services s;
    private final PanelGui panels;
    private final TransformerGui transformers;
    private final GeneratorGui generators;

    public GuiServiceImpl(Services services) {
        this.s = services;
        this.panels = new PanelGui(services);
        this.transformers = new TransformerGui(services);
        this.generators = new GeneratorGui(services);
    }

    // ---- GuiService --------------------------------------------------------------------

    @Override
    public void openPanel(Player player, Node panel) {
        if (panel != null && panel.type() == NodeType.PANEL && panel.panel() != null) panels.open(player, panel);
    }

    @Override
    public void openTransformer(Player player, Node transformer) {
        if (transformer != null && transformer.type() == NodeType.TRANSFORMER && transformer.transformer() != null) {
            transformers.open(player, transformer);
        }
    }

    @Override
    public void openGenerator(Player player, Node generator) {
        if (generator != null && generator.type() == NodeType.GENERATOR && generator.generator() != null) {
            generators.open(player, generator);
        }
    }

    @Override
    public void openCircuitSelect(Player player, Node panel, IntConsumer onSelect) {
        if (panel != null && panel.type() == NodeType.PANEL && panel.panel() != null) {
            panels.openSelect(player, panel, onSelect);
        }
    }

    @Override
    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof GuiHolder) p.closeInventory();
        }
    }

    @Override
    public void onSolved(World world, GridGraph graph, SimulationResult result) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Inventory top = p.getOpenInventory().getTopInventory();
            if (!(top.getHolder() instanceof GuiHolder holder)) continue;
            if (!holder.world().equals(world.getName())) continue;
            Node node = graph.node(holder.nodeId());
            if (node == null || !expectedType(holder, node)) {
                p.closeInventory();
                continue;
            }
            refresh(holder, top, node);
        }
    }

    // ---- listener ----------------------------------------------------------------------

    @EventHandler(ignoreCancelled = false)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof GuiHolder holder)) return;
        e.setCancelled(true);

        int raw = e.getRawSlot();
        if (raw < 0 || raw >= top.getSize()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;

        Node node = s.network.node(holder.world(), holder.nodeId());
        if (node == null || !expectedType(holder, node)) {
            p.closeInventory();
            return;
        }
        ClickType click = e.getClick();
        if (holder instanceof GuiHolder.Panel) {
            panels.click(p, top, node, raw, click);
        } else if (holder instanceof GuiHolder.CircuitSelect cs) {
            panels.select(p, node, raw, cs.onSelect());
        } else if (holder instanceof GuiHolder.Transformer) {
            transformers.click(p, top, node, raw, click);
        } else if (holder instanceof GuiHolder.Generator) {
            generators.click(p, top, node, raw, click);
        }
    }

    @EventHandler(ignoreCancelled = false)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof GuiHolder)) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                e.setCancelled(true);
                return;
            }
        }
    }

    // ---- helpers -----------------------------------------------------------------------

    private static boolean expectedType(GuiHolder holder, Node node) {
        return switch (holder.kind()) {
            case PANEL, CIRCUIT_SELECT -> node.type() == NodeType.PANEL && node.panel() != null;
            case TRANSFORMER -> node.type() == NodeType.TRANSFORMER && node.transformer() != null;
            case GENERATOR -> node.type() == NodeType.GENERATOR && node.generator() != null;
        };
    }

    private void refresh(GuiHolder holder, Inventory top, Node node) {
        switch (holder.kind()) {
            case PANEL -> panels.render(top, node, false);
            case CIRCUIT_SELECT -> panels.render(top, node, true);
            case TRANSFORMER -> transformers.render(top, node);
            case GENERATOR -> generators.render(top, node);
        }
    }

    // ---- describe ----------------------------------------------------------------------

    @Override
    public List<Component> describe(Node node) {
        List<Component> out = new ArrayList<>();
        NodeReport r = s.network.report(node);
        GridGraph graph = s.network.graph(node.key().world());
        NodeStatus status = node.burnt() ? NodeStatus.BURNT : r.status;
        BlockKey k = node.key();

        out.add(txt(typeName(node) + " at " + k.x() + ", " + k.y() + ", " + k.z(), NamedTextColor.WHITE)
                .append(Component.text("  "))
                .append(txt(status.label(), statusColor(status))));
        if (node.burnt()) out.add(txt("BURNT OUT - break and replace", NamedTextColor.DARK_RED));

        switch (node.type()) {
            case GENERATOR -> {
                GeneratorState gs = node.generator();
                GeneratorType type = s.generators.get(gs.typeId());
                out.add(plain("Type: " + (type != null ? type.displayName() : "unknown")));
                out.add(plain("Output: " + volts(gs.outputVoltage())));
                out.add(plain("Available: " + watts(r.availableWatts) + ", delivered: " + watts(r.deliveredWatts)));
            }
            case POLE -> {
                out.add(plain("Voltage: " + volts(r.voltage)));
                out.add(plain("Links: " + graph.linksOf(node.id()).size()));
            }
            case TRANSFORMER -> {
                TransformerState ts = node.transformer();
                String dir = ts.isStepUp() ? "step-up" : "step-down";
                out.add(plain("Taps: " + volts(ts.primaryVoltage()) + " → " + volts(ts.secondaryVoltage()) + " (" + dir + ")"));
                out.add(plain("In: " + volts(r.voltage) + ", out: " + volts(r.secondaryVoltage)));
                out.add(plain(String.format(Locale.ROOT, "Load: %.1f / %.0f kVA", r.loadKva, ts.kvaRating())));
                out.add(plain("Heat: " + pct(ts.heat())));
            }
            case PANEL -> {
                out.add(plain("Rated: " + volts(node.ratedVoltage())));
                out.add(plain("Live: " + volts(r.voltage)));
                PanelState ps = node.panel();
                BreakerSlot main = ps.main();
                out.add(plain("Main breaker: " + (main == null ? "none" : main.amps() + "A " + breakerWord(main))));
                out.add(plain("Total: " + amps(r.current)));
                for (int i = 0; i < ps.slotCount(); i++) {
                    BreakerSlot b = ps.circuit(i);
                    if (b == null) continue;
                    CircuitReport cr = r.circuit(i);
                    double load = cr == null ? 0 : cr.amps;
                    out.add(plain("#" + (i + 1) + " " + b.amps() + "A " + breakerWord(b) + " " + amps(load)));
                }
            }
            case SWITCH -> {
                out.add(plain("Rated: " + volts(node.ratedVoltage())));
                out.add(plain("State: " + (node.switchOn() ? "ON" : "OFF")));
                out.add(plain("Voltage: " + volts(r.voltage)));
                out.add(plain("Load: " + watts(r.watts)));
            }
            case LIGHT -> {
                out.add(plain("Rated: " + volts(node.ratedVoltage())));
                out.add(plain("Applied: " + volts(r.voltage)));
                out.add(plain("Draw: " + watts(r.watts)));
            }
        }
        return out;
    }

    private static String typeName(Node node) {
        return switch (node.type()) {
            case GENERATOR -> "Generator";
            case POLE -> "Utility pole";
            case TRANSFORMER -> "Transformer";
            case PANEL -> "Electrical panel";
            case SWITCH -> "Light switch";
            case LIGHT -> "Redstone lamp";
        };
    }

    private static String breakerWord(BreakerSlot b) {
        if (b.burnt()) return "BURNT";
        return switch (b.state()) {
            case ON -> "ON";
            case OFF -> "OFF";
            case TRIPPED -> "TRIPPED";
        };
    }
}
