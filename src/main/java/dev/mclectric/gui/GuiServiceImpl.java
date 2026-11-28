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
import dev.mclectric.core.generation.BatteryStorage;
import dev.mclectric.core.generation.FuelGenerator;
import dev.mclectric.core.generation.GeneratorType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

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
    private final CatalogGui catalog;

    public GuiServiceImpl(Services services) {
        this.s = services;
        this.panels = new PanelGui(services);
        this.transformers = new TransformerGui(services);
        this.generators = new GeneratorGui(services);
        this.catalog = new CatalogGui(services);
    }

    @Override
    public void openCatalog(Player player) {
        catalog.openMain(player);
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
            var holder = p.getOpenInventory().getTopInventory().getHolder();
            if (holder instanceof GuiHolder || holder instanceof CatalogGui.Holder) p.closeInventory();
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
        boolean ours = top.getHolder() instanceof CatalogGui.Holder || top.getHolder() instanceof GuiHolder;
        if (ours && e.getRawSlot() >= top.getSize() && ownInventoryClick(e.getClick())) {
            // Plain clicks in the player's own inventory are theirs: picking up a breaker or fuel to
            // click (or drag) it onto a slot must work. Only clicks that could move items into or
            // out of the window are handled below.
            return;
        }
        if (top.getHolder() instanceof CatalogGui.Holder ch) {
            e.setCancelled(true);
            int raw = e.getRawSlot();
            ClickType click = e.getClick();
            if (raw < 0 || raw >= top.getSize() || !(e.getWhoClicked() instanceof Player cp)) return;
            Bukkit.getScheduler().runTask(s.plugin, () -> {
                if (cp.isOnline() && cp.getOpenInventory().getTopInventory() == top) catalog.click(cp, ch, raw, click);
            });
            return;
        }
        if (!(top.getHolder() instanceof GuiHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;

        int raw = e.getRawSlot();
        ClickType click = e.getClick();

        // Shift-click a breaker in your own inventory: auto-install it into the panel.
        if (raw >= top.getSize() && click.isShiftClick() && holder instanceof GuiHolder.Panel
                && e.getClickedInventory() != null) {
            Inventory from = e.getClickedInventory();
            int fromSlot = e.getSlot();
            later(p, top, holder, node -> {
                ItemStack stack = from.getItem(fromSlot);
                if (stack == null || stack.isEmpty()) return;
                if (panels.quickInstall(p, top, node, stack)) {
                    stack.setAmount(stack.getAmount() - 1);
                    from.setItem(fromSlot, stack.getAmount() > 0 ? stack : null);
                }
            });
            return;
        }
        // Shift-click fuel in your own inventory: pour it into the generator.
        if (raw >= top.getSize() && click.isShiftClick() && holder instanceof GuiHolder.Generator
                && e.getClickedInventory() != null) {
            Inventory from = e.getClickedInventory();
            int fromSlot = e.getSlot();
            later(p, top, holder, node -> {
                ItemStack stack = from.getItem(fromSlot);
                if (stack == null || stack.isEmpty()) return;
                int used = generators.quickFuel(p, top, node, stack);
                if (used > 0) {
                    stack.setAmount(stack.getAmount() - used);
                    from.setItem(fromSlot, stack.getAmount() > 0 ? stack : null);
                }
            });
            return;
        }
        if (raw < 0 || raw >= top.getSize()) return;
        later(p, top, holder, node -> dispatch(p, top, holder, node, raw, click));
    }

    /**
     * Dragging an item onto a single slot is how many players "place" a breaker; treat a drag that
     * touches exactly one panel slot as a left-click on it.
     */
    /** Catches the chat message a player types to name a circuit. Runs async. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        if (panels.handleChat(e.getPlayer(), text)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = false)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder() instanceof CatalogGui.Holder) {
            for (int raw : e.getRawSlots()) if (raw < top.getSize()) e.setCancelled(true);
            return;
        }
        if (!(top.getHolder() instanceof GuiHolder holder)) return;
        int topSlot = -1;
        int topCount = 0;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                topSlot = raw;
                topCount++;
            }
        }
        if (topCount == 0) return;
        e.setCancelled(true); // the cursor is restored to its pre-drag stack
        if (topCount != 1 || !(holder instanceof GuiHolder.Panel)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = topSlot;
        later(p, top, holder, node -> panels.click(p, top, node, slot, ClickType.LEFT));
    }

    private void dispatch(Player p, Inventory top, GuiHolder holder, Node node, int raw, ClickType click) {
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

    /**
     * Runs a GUI action on the next tick. Changing the cursor or inventory inside a cancelled
     * click/drag event is unreliable (the client is resynced afterwards), so all work is deferred.
     */
    private void later(Player p, Inventory top, GuiHolder holder, java.util.function.Consumer<Node> action) {
        Bukkit.getScheduler().runTask(s.plugin, () -> {
            if (!p.isOnline() || p.getOpenInventory().getTopInventory() != top) return;
            Node node = s.network.node(holder.world(), holder.nodeId());
            if (node == null || !expectedType(holder, node)) {
                p.closeInventory();
                return;
            }
            action.accept(node);
        });
    }

    // ---- helpers -----------------------------------------------------------------------

    /**
     * Clicks in the player's own inventory that can't touch the window: everything except
     * shift-clicks (move to the other inventory), double-clicks (collect matching items, which
     * would pull icons out of the window) and other cross-inventory actions.
     */
    private static boolean ownInventoryClick(ClickType click) {
        return switch (click) {
            case LEFT, RIGHT, NUMBER_KEY, DROP, CONTROL_DROP, SWAP_OFFHAND, MIDDLE, CREATIVE -> true;
            default -> false;
        };
    }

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
                out.add(plain("Type: " + (type != null ? type.displayName() : "unknown") + " (Tier " + gs.tier() + ")"
                        + (type != null ? ", rated " + watts(type.ratedWatts(node)) : "")));
                out.add(plain("Output: " + volts(gs.outputVoltage())));
                if (type instanceof BatteryStorage bat) {
                    out.add(plain(String.format(Locale.ROOT, "Charge: %.1f / %.0f kWh (%s)", gs.storedKwh(),
                            bat.capacityKwh(node), pct(r.chargeFraction))));
                    out.add(plain("Mode: " + gs.mode() + ", " + (r.deliveredWatts < 0
                            ? "charging " + watts(-r.deliveredWatts)
                            : r.deliveredWatts > 0 ? "discharging " + watts(r.deliveredWatts) : "idle")));
                } else {
                    if (type instanceof FuelGenerator fg) {
                        out.add(plain(String.format(Locale.ROOT, "Fuel: %.1f / %.0f, mode %s, %s", gs.fuel(),
                                fg.tankUnits(gs.tier()), gs.mode(), gs.running() ? "running" : "stopped")));
                    }
                    out.add(plain("Available: " + watts(r.availableWatts) + ", delivered: " + watts(r.deliveredWatts)));
                }
            }
            case TRANSFER_SWITCH -> {
                out.add(plain("Source: " + (node.onBackup() ? "BACKUP (generator)" : "MAIN (utility)")));
                out.add(plain("Main input: " + volts(r.mainVoltage) + ", backup input: " + volts(r.backupVoltage)));
                out.add(plain("Output: " + volts(r.voltage) + ", load " + watts(r.watts)));
            }
            case CHARGER -> {
                out.add(plain("Input: " + volts(r.voltage) + " (rated " + volts(node.ratedVoltage()) + ")"));
                out.add(plain(r.secondaryVoltage > 0 ? "Charging batteries at " + volts(r.secondaryVoltage)
                        : r.voltage > 0 ? "No battery connected" : "No input power - batteries on their own"));
            }
            case STATION -> {
                var sum = s.network.stationSummary(node);
                out.add(plain("Bus: " + volts(r.voltage)));
                out.add(plain("Generators: " + sum.generators() + " (" + sum.producing() + " producing)"));
                out.add(plain("Output: " + watts(sum.deliveredWatts()) + " of " + watts(sum.ratedWatts()) + " rated"));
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
                    String name = ps.label(i) == null ? "" : " | " + ps.label(i);
                    out.add(plain("#" + (i + 1) + name + "  " + b.amps() + "A " + breakerWord(b) + " " + amps(load)));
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
            case STATION -> "Generating station";
            case POLE -> "Utility pole";
            case TRANSFORMER -> "Transformer";
            case TRANSFER_SWITCH -> "Transfer switch";
            case CHARGER -> "Battery charger";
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
