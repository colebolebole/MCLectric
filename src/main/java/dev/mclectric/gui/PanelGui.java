package dev.mclectric.gui;

import dev.mclectric.Services;
import dev.mclectric.core.BreakerSlot;
import dev.mclectric.core.BreakerState;
import dev.mclectric.core.CircuitReport;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Link;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.PanelState;
import dev.mclectric.core.SimEvent;
import dev.mclectric.items.McItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntConsumer;

import static dev.mclectric.gui.GuiItems.*;

/** Electrical panel GUI (54 slots) and the circuit picker that shares its layout. */
final class PanelGui {

    static final int SIZE = 54;
    static final int INFO_SLOT = 0;
    static final int MAIN_SLOT = 4;
    static final int FIRST_CIRCUIT_SLOT = 18;
    static final int MAX_CIRCUITS = 36;
    private static final int NO_SLOT = Integer.MIN_VALUE;
    private static final Component RENAME_HINT = txt("Q (drop key) or a Name Tag: rename circuit", NamedTextColor.AQUA);
    /** How long a "type the circuit's name in chat" prompt waits. */
    private static final long PROMPT_MS = 60_000L;

    /** A pending chat rename: which panel slot, and until when. */
    private record Prompt(String world, java.util.UUID panel, int slot, long until) { }

    private final java.util.Map<java.util.UUID, Prompt> prompts = new java.util.concurrent.ConcurrentHashMap<>();

    private final Services s;

    PanelGui(Services services) {
        this.s = services;
    }

    // ---- opening -----------------------------------------------------------------------

    void open(Player p, Node panel) {
        GuiHolder.Panel holder = new GuiHolder.Panel(panel.key().world(), panel.id());
        Inventory inv = Bukkit.createInventory(holder, SIZE, title(panel));
        holder.bind(inv);
        render(inv, panel, false);
        p.openInventory(inv);
    }

    void openSelect(Player p, Node panel, IntConsumer onSelect) {
        GuiHolder.CircuitSelect holder = new GuiHolder.CircuitSelect(panel.key().world(), panel.id(), onSelect);
        Inventory inv = Bukkit.createInventory(holder, SIZE, Component.text("Select a circuit"));
        holder.bind(inv);
        render(inv, panel, true);
        p.openInventory(inv);
    }

    private static Component title(Node panel) {
        return Component.text("Electrical Panel (" + Math.round(panel.ratedVoltage()) + "V)");
    }

    // ---- rendering ---------------------------------------------------------------------

    void render(Inventory inv, Node panel, boolean select) {
        PanelState st = panel.panel();
        NodeReport rep = s.network.report(panel);
        GridGraph graph = s.network.graph(panel.key().world());

        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);

        inv.setItem(INFO_SLOT, infoItem(panel, rep, st));
        inv.setItem(MAIN_SLOT, mainIcon(panel, rep, st, select));

        int count = Math.min(st.slotCount(), MAX_CIRCUITS);
        for (int i = 0; i < count; i++) {
            inv.setItem(FIRST_CIRCUIT_SLOT + i, circuitIcon(panel, i, rep, graph, select));
        }
    }

    private ItemStack infoItem(Node panel, NodeReport rep, PanelState st) {
        List<Component> lore = new ArrayList<>();
        lore.add(txt("Status: " + rep.status.label(), statusColor(rep.status)));
        lore.add(plain("Live voltage: " + volts(rep.voltage)));
        lore.add(plain("Total amps: " + amps(rep.current)
                + " / main rating: " + (st.main() == null ? "none" : st.main().amps() + "A")));
        lore.add(plain("Rated voltage: " + volts(panel.ratedVoltage())));
        if (panel.burnt()) {
            lore.add(txt("Burnt out - replace the panel", NamedTextColor.RED));
        }
        return icon(Material.BOOK, txt("Electrical panel", NamedTextColor.WHITE), lore, false);
    }

    private ItemStack mainIcon(Node panel, NodeReport rep, PanelState st, boolean select) {
        BreakerSlot main = st.main();
        if (main == null) {
            List<Component> lore = select
                    ? List.of(plain("The main breaker cannot be linked to"))
                    : List.of(plain("Click with a main breaker on your cursor to install"));
            return icon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, txt("Main breaker - empty", NamedTextColor.GRAY), lore, false);
        }
        List<Component> lore = breakerLore(main, rep.current, select);
        return breakerIcon(main, true, "Main breaker (" + main.amps() + "A)", lore);
    }

    private ItemStack circuitIcon(Node panel, int index, NodeReport rep, GridGraph graph, boolean select) {
        BreakerSlot b = panel.panel().circuit(index);
        String label = panel.panel().circuitName(index);
        if (b == null) {
            List<Component> lore = new ArrayList<>(select
                    ? List.of(plain("Install a breaker in that slot first"))
                    : List.of(plain("Click with a breaker on your cursor to install")));
            if (!select) lore.add(RENAME_HINT);
            return icon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, txt(label + " - empty", NamedTextColor.GRAY), lore, false);
        }
        CircuitReport cr = rep.circuit(index);
        double load = cr == null ? 0 : cr.amps;
        List<Component> lore = breakerLore(b, load, select);
        int[] devices = countDevices(graph, panel, index);
        int insertAt = 2; // after "State" and "Load"
        lore.add(insertAt, plain("Devices: " + devices[0] + " switches, " + devices[1] + " lamps"));
        if (!select) lore.add(RENAME_HINT);
        return breakerIcon(b, false, label, lore);
    }

    private List<Component> breakerLore(BreakerSlot b, double load, boolean select) {
        List<Component> lore = new ArrayList<>();
        lore.add(txt("State: " + stateWord(b), stateColor(b)));
        double fraction = b.amps() <= 0 ? 0 : load / b.amps();
        lore.add(plain("Load: " + amps(load) + " / " + b.amps() + "A (" + pct(fraction) + ")"));
        if (select) {
            lore.add(txt("Click to link a cable to this circuit", NamedTextColor.AQUA));
        } else {
            lore.add(plain("Left-click: switch on/off or reset trip"));
            lore.add(plain("Right-click: remove breaker"));
            if (b.burnt()) lore.add(txt("Burnt - right-click to remove it", NamedTextColor.DARK_RED));
        }
        return lore;
    }

    /** Breaker icon: the item itself, or a state-specific stand-in when tripped or burnt. */
    private ItemStack breakerIcon(BreakerSlot b, boolean main, String name, List<Component> lore) {
        ItemStack base;
        if (b.burnt()) {
            base = new ItemStack(Material.CHARCOAL);
        } else if (b.state() == BreakerState.TRIPPED) {
            base = new ItemStack(Material.ORANGE_CONCRETE);
        } else {
            McItem item = McItem.breakerFor(b.amps(), main).orElse(main ? McItem.MAIN_BREAKER_100 : McItem.BREAKER_20);
            base = s.items.create(item, 1);
        }
        boolean glint = !b.burnt() && b.state() == BreakerState.ON;
        return decorate(base, txt(name, NamedTextColor.WHITE), lore, glint);
    }

    private static String stateWord(BreakerSlot b) {
        if (b.burnt()) return "BURNT";
        return switch (b.state()) {
            case ON -> "ON";
            case OFF -> "OFF";
            case TRIPPED -> "TRIPPED";
        };
    }

    private static NamedTextColor stateColor(BreakerSlot b) {
        if (b.burnt()) return NamedTextColor.DARK_RED;
        return switch (b.state()) {
            case ON -> NamedTextColor.GREEN;
            case OFF -> NamedTextColor.GRAY;
            case TRIPPED -> NamedTextColor.GOLD;
        };
    }

    /** Counts switches and lamps fed by one panel circuit (lamps also counted behind switches). */
    private static int[] countDevices(GridGraph graph, Node panel, int circuit) {
        int switches = 0;
        int lamps = 0;
        for (Link l : graph.downstreamOf(panel.id())) {
            if (l.circuit() != circuit) continue;
            Node d = graph.node(l.to());
            if (d == null) continue;
            if (d.type() == NodeType.SWITCH) {
                switches++;
                for (Link behind : graph.downstreamOf(d.id())) {
                    Node x = graph.node(behind.to());
                    if (x != null && x.type() == NodeType.LIGHT) lamps++;
                }
            } else if (d.type() == NodeType.LIGHT) {
                lamps++;
            }
        }
        return new int[] {switches, lamps};
    }

    // ---- clicks ------------------------------------------------------------------------

    /** Maps a top-inventory slot to a breaker slot index, {@link SimEvent#MAIN}, or NO_SLOT. */
    static int slotToIndex(Node panel, int slot) {
        if (slot == MAIN_SLOT) return SimEvent.MAIN;
        int count = Math.min(panel.panel().slotCount(), MAX_CIRCUITS);
        if (slot >= FIRST_CIRCUIT_SLOT && slot < FIRST_CIRCUIT_SLOT + count) return slot - FIRST_CIRCUIT_SLOT;
        return NO_SLOT;
    }

    void click(Player p, Inventory inv, Node panel, int slot, ClickType click) {
        int which = slotToIndex(panel, slot);
        if (which == NO_SLOT) return;
        boolean main = which == SimEvent.MAIN;
        PanelState st = panel.panel();
        BreakerSlot b = main ? st.main() : st.circuit(which);
        ItemStack cursor = p.getItemOnCursor();
        boolean holding = holding(cursor);

        // Renaming a circuit: Q (drop) starts a chat prompt; a named Name Tag applies its name.
        if (!main && (click == ClickType.DROP || click == ClickType.CONTROL_DROP)) {
            prompts.put(p.getUniqueId(), new Prompt(panel.key().world(), panel.id(), which,
                    System.currentTimeMillis() + PROMPT_MS));
            p.closeInventory();
            p.sendMessage(txt("Type a name for " + st.circuitName(which) + " in chat (max "
                    + PanelState.MAX_LABEL + " characters).", NamedTextColor.AQUA));
            info(p, "Type 'clear' to remove its name, or 'cancel' to keep it.");
            return;
        }
        if (!main && holding && cursor.getType() == Material.NAME_TAG) {
            Component tagName = cursor.getItemMeta() == null ? null : cursor.getItemMeta().displayName();
            if (tagName == null) {
                error(p, "Rename the Name Tag in an anvil first, or press Q on the circuit to type a name.");
                return;
            }
            String name = st.setLabel(which, net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                    .plainText().serialize(tagName));
            s.network.markDirty(panel.key().world());
            clickSound(p);
            info(p, "Named " + st.circuitName(which) + (name == null ? " (name cleared)" : ""));
            render(inv, panel, false);
            return;
        }

        if (b == null) {
            if (!holding) {
                info(p, main ? "Hold a main breaker to install here." : "Hold a breaker to install here.");
                return;
            }
            if (tryInstall(p, panel, which, cursor)) {
                takeOneFromCursor(p, cursor);
                render(inv, panel, false);
            }
            return;
        }

        if (holding) {
            error(p, "Empty your cursor to work with an installed breaker.");
            return;
        }

        boolean remove = click.isRightClick() || click.isShiftClick();
        if (remove) {
            Optional<McItem> base = McItem.breakerFor(b.amps(), main);
            if (base.isEmpty()) {
                error(p, "No breaker item matches this slot.");
                return;
            }
            ItemStack give = b.burnt() ? s.items.createBurnt(base.get()) : s.items.create(base.get(), 1);
            s.network.setBreaker(panel, which, null);
            giveOrDrop(p, give);
            clickSound(p);
            render(inv, panel, false);
            return;
        }

        if (b.burnt()) {
            error(p, "Burnt breaker - right-click to remove it.");
            return;
        }
        BreakerState next = switch (b.state()) {
            case ON -> BreakerState.OFF;
            case OFF, TRIPPED -> BreakerState.ON;
        };
        b.setState(next);
        s.network.markDirty(panel.key().world());
        clickSound(p);
        render(inv, panel, false);
    }

    /**
     * Installs one breaker from {@code item} into an empty slot ({@link SimEvent#MAIN} or a circuit).
     * The caller removes the item from wherever it came from when this returns true.
     */
    boolean tryInstall(Player p, Node panel, int which, ItemStack item) {
        boolean main = which == SimEvent.MAIN;
        Optional<McItem> held = s.items.identify(item);
        boolean fits = held.isPresent() && (main ? held.get().isMainBreaker() : held.get().isBreaker());
        if (!fits) {
            if (held.isPresent() && (held.get().isMainBreaker() || held.get().isBreaker())) {
                error(p, main ? "The main slot needs a main breaker (100A/200A)."
                        : "Main breakers go in the top-middle main slot.");
            } else {
                error(p, main ? "That slot needs a main breaker." : "That slot needs a circuit breaker.");
            }
            return false;
        }
        if (panel.burnt()) {
            error(p, "The panel is burnt out - replace it first.");
            return false;
        }
        PanelState st = panel.panel();
        if ((main ? st.main() : st.circuit(which)) != null) {
            error(p, "That slot already has a breaker.");
            return false;
        }
        s.network.setBreaker(panel, which, new BreakerSlot(held.get().amps()));
        clickSound(p);
        return true;
    }

    /**
     * Shift-click from the player's inventory: main breakers go to the main slot, branch breakers
     * to the first empty circuit. @return true if one breaker was installed.
     */
    boolean quickInstall(Player p, Inventory inv, Node panel, ItemStack item) {
        Optional<McItem> held = s.items.identify(item);
        if (held.isEmpty() || !(held.get().isBreaker() || held.get().isMainBreaker())) return false;
        int target = NO_SLOT;
        if (held.get().isMainBreaker()) {
            if (panel.panel().main() == null) target = SimEvent.MAIN;
        } else {
            int count = Math.min(panel.panel().slotCount(), MAX_CIRCUITS);
            for (int i = 0; i < count && target == NO_SLOT; i++) if (panel.panel().circuit(i) == null) target = i;
        }
        if (target == NO_SLOT) {
            error(p, held.get().isMainBreaker() ? "A main breaker is already installed." : "No empty circuit slots.");
            return false;
        }
        boolean ok = tryInstall(p, panel, target, item);
        if (ok) render(inv, panel, false);
        return ok;
    }

    /**
     * Called from the (async) chat event: if this player was asked to name a circuit, takes the
     * message and applies it on the main thread.
     *
     * @return true if the message was consumed as a circuit name
     */
    boolean handleChat(Player p, String text) {
        Prompt pr = prompts.remove(p.getUniqueId());
        if (pr == null || System.currentTimeMillis() > pr.until()) return false;
        Bukkit.getScheduler().runTask(s.plugin, () -> applyName(p, pr, text));
        return true;
    }

    private void applyName(Player p, Prompt pr, String text) {
        Node panel = s.network.node(pr.world(), pr.panel());
        if (panel == null || panel.type() != NodeType.PANEL) {
            error(p, "That panel is gone.");
            return;
        }
        PanelState st = panel.panel();
        String t = text.strip();
        if (t.equalsIgnoreCase("cancel")) {
            info(p, "Rename cancelled.");
        } else {
            String name = st.setLabel(pr.slot(), t.equalsIgnoreCase("clear") || t.equals("-") ? null : t);
            s.network.markDirty(panel.key().world());
            p.sendMessage(txt(name == null ? "Circuit " + (pr.slot() + 1) + " has no name now."
                    : "Named " + st.circuitName(pr.slot()) + ".", NamedTextColor.GREEN));
        }
        if (p.isOnline()) open(p, panel);
    }

    void select(Player p, Node panel, int slot, IntConsumer onSelect) {
        int which = slotToIndex(panel, slot);
        if (which == NO_SLOT) return;
        if (which == SimEvent.MAIN) {
            error(p, "The main breaker cannot be linked to.");
            return;
        }
        if (panel.panel().circuit(which) == null) {
            error(p, "Install a breaker in that slot first.");
            return;
        }
        p.closeInventory();
        Bukkit.getScheduler().runTask(s.plugin, () -> onSelect.accept(which));
    }
}
