package dev.mclectric.gui;

import dev.mclectric.Services;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.generation.BatteryStorage;
import dev.mclectric.core.generation.FuelGenerator;
import dev.mclectric.core.generation.GeneratorType;
import dev.mclectric.generation.Fuels;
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
import java.util.Locale;

import static dev.mclectric.gui.GuiItems.*;

/** Generator GUI (27 slots): output voltage choice and live watts. */
final class GeneratorGui {

    static final int SIZE = 27;
    static final int INFO_SLOT = 4;
    private static final int ROW_CENTRE = 13;
    /** Buttons are laid out in row 1 (slots 9..17); more than this many values would overflow it. */
    private static final int MAX_BUTTONS = 5;
    /** Row 2: fuel / charge gauge, mode button, refuel-from-inventory. */
    static final int FUEL_SLOT = 20;
    static final int MODE_SLOT = 22;
    static final int FILL_SLOT = 24;

    private final Services s;

    GeneratorGui(Services services) {
        this.s = services;
    }

    private GeneratorType typeOf(Node generator) {
        return s.generators.get(generator.generator().typeId());
    }

    void open(Player p, Node generator) {
        GeneratorType type = typeOf(generator);
        Component title = Component.text(type != null ? type.displayName() : "Generator");
        GuiHolder.Generator holder = new GuiHolder.Generator(generator.key().world(), generator.id());
        Inventory inv = Bukkit.createInventory(holder, SIZE, title);
        holder.bind(inv);
        render(inv, generator);
        p.openInventory(inv);
    }

    void render(Inventory inv, Node generator) {
        GeneratorState gs = generator.generator();
        GeneratorType type = typeOf(generator);
        NodeReport rep = s.network.report(generator);

        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);

        List<Component> lore = new ArrayList<>();
        lore.add(txt("Status: " + rep.status.label(), statusColor(rep.status)));
        lore.add(plain("Output voltage: " + volts(gs.outputVoltage())));
        lore.add(plain("Available: " + watts(rep.availableWatts)));
        lore.add(plain("Delivered: " + watts(rep.deliveredWatts)));
        lore.add(plain("Rated: " + (type == null ? "unknown" : watts(type.ratedWatts(generator)))));
        if (generator.burnt()) lore.add(txt("BURNT OUT - break and replace", NamedTextColor.DARK_RED));
        String name = type != null ? type.displayName() : "Generator";
        inv.setItem(INFO_SLOT, icon(Material.BOOK, txt(name, NamedTextColor.WHITE), lore, false));

        List<Double> values = voltageValues();
        for (int i = 0; i < values.size(); i++) {
            double v = values.get(i);
            boolean selected = Math.abs(v - gs.outputVoltage()) < 0.5;
            List<Component> buttonLore = List.of(
                    txt(selected ? "Selected" : "Click to select", selected ? NamedTextColor.GREEN : NamedTextColor.GRAY),
                    txt("Changing voltage on a live grid can destroy equipment!", NamedTextColor.RED));
            inv.setItem(buttonSlot(i, values.size()), icon(Material.LIGHTNING_ROD,
                    txt("Output: " + volts(v), selected ? NamedTextColor.GREEN : NamedTextColor.WHITE),
                    buttonLore, selected));
        }

        if (type instanceof FuelGenerator fg) {
            String fuelName = Fuels.fuelName(fg.id());
            Material fuelIcon = switch (fg.id()) {
                case FuelGenerator.GAS -> s.items.material(McItem.GAS_CAN);
                case FuelGenerator.OIL -> s.items.material(McItem.OIL_BARREL);
                default -> Material.COAL;
            };
            inv.setItem(FUEL_SLOT, icon(fuelIcon, txt(String.format(Locale.ROOT, "Fuel: %.1f / %.0f %s",
                    gs.fuel(), fg.tankUnits(gs.tier()), fuelName), NamedTextColor.GOLD), List.of(
                    plain("Click with " + fuelName + " on your cursor to refuel"),
                    plain("or shift-click them in your inventory."),
                    plain(gs.running() ? String.format(Locale.ROOT, "About %.0f min left at this load",
                            fg.minutesLeft(gs.tier(), gs.fuel(), rep.deliveredWatts)) : "Engine stopped")), false));
            inv.setItem(MODE_SLOT, modeButton(gs.mode(), List.of(
                    "AUTO: starts when a transfer switch loses utility power",
                    "ON: runs all the time (while it has fuel)",
                    "OFF: never runs")));
            inv.setItem(FILL_SLOT, icon(Material.HOPPER, txt("Refuel from inventory", NamedTextColor.WHITE),
                    List.of(plain("Adds all the " + fuelName + " you carry, up to a full tank.")), false));
        } else if (type instanceof BatteryStorage bat) {
            double frac = bat.capacityKwh(generator) <= 0 ? 0 : gs.storedKwh() / bat.capacityKwh(generator);
            inv.setItem(FUEL_SLOT, icon(Material.GLOWSTONE_DUST, txt(String.format(Locale.ROOT,
                    "Charge: %.1f / %.0f kWh (%d%%)", gs.storedKwh(), bat.capacityKwh(generator), Math.round(frac * 100)),
                    NamedTextColor.AQUA), List.of(plain(rep.deliveredWatts < -1 ? "Charging " + watts(-rep.deliveredWatts)
                    : rep.deliveredWatts > 1 ? "Discharging " + watts(rep.deliveredWatts) : "Idle")), false));
            inv.setItem(MODE_SLOT, modeButton(gs.mode(), List.of(
                    "AUTO: charges from surplus, covers shortfalls",
                    "CHARGE: charges only - holds a reserve",
                    "OFF: disconnected")));
        }
    }

    private ItemStack modeButton(String mode, List<String> help) {
        List<Component> lore = new ArrayList<>();
        for (String h : help) lore.add(plain(h));
        lore.add(txt("Click to change", NamedTextColor.YELLOW));
        return icon(Material.COMPARATOR, txt("Mode: " + mode, NamedTextColor.AQUA), lore, false);
    }

    /**
     * Moves fuel from a stack into the generator's tank.
     *
     * @return how many items were used
     */
    int feed(Node generator, ItemStack stack) {
        GeneratorType type = typeOf(generator);
        if (!(type instanceof FuelGenerator fg) || stack == null || stack.isEmpty()) return 0;
        double value = Fuels.value(fg.id(), stack, s.items);
        if (value <= 0) return 0;
        double room = fg.tankUnits(generator.generator().tier()) - generator.generator().fuel();
        int n = (int) Math.min(stack.getAmount(), Math.floor(room / value + 1e-9));
        if (n <= 0) return 0;
        s.network.addFuel(generator, n * value);
        return n;
    }

    /** Shift-click from the player's inventory. @return items used */
    int quickFuel(Player p, Inventory inv, Node generator, ItemStack stack) {
        int used = feed(generator, stack);
        if (used > 0) {
            buttonSound(p);
            render(inv, generator);
        } else if (typeOf(generator) instanceof FuelGenerator fg && Fuels.value(fg.id(), stack, s.items) > 0) {
            error(p, "The tank is full.");
        }
        return used;
    }

    void click(Player p, Inventory inv, Node generator, int slot, ClickType click) {
        GeneratorType type = typeOf(generator);
        if (slot == MODE_SLOT && (type instanceof FuelGenerator || type instanceof BatteryStorage)) {
            String[] modes = type instanceof BatteryStorage
                    ? new String[] {GeneratorState.AUTO, GeneratorState.CHARGE, GeneratorState.OFF}
                    : new String[] {GeneratorState.AUTO, GeneratorState.ON, GeneratorState.OFF};
            int idx = 0;
            for (int i = 0; i < modes.length; i++) if (modes[i].equals(generator.generator().mode())) idx = i;
            generator.generator().setMode(modes[(idx + 1) % modes.length]);
            s.network.markDirty(generator.key().world());
            buttonSound(p);
            render(inv, generator);
            return;
        }
        if (slot == FUEL_SLOT && type instanceof FuelGenerator fg) {
            ItemStack cursor = p.getItemOnCursor();
            if (cursor.isEmpty()) {
                info(p, "Hold " + Fuels.fuelName(fg.id()) + " on your cursor and click here to refuel.");
                return;
            }
            int used = feed(generator, cursor);
            if (used == 0) {
                error(p, Fuels.value(fg.id(), cursor, s.items) > 0 ? "The tank is full."
                        : "That isn't fuel for this generator - it burns " + Fuels.fuelName(fg.id()) + ".");
                return;
            }
            cursor.setAmount(cursor.getAmount() - used);
            p.setItemOnCursor(cursor.getAmount() > 0 ? cursor : null);
            buttonSound(p);
            render(inv, generator);
            return;
        }
        if (slot == FILL_SLOT && type instanceof FuelGenerator) {
            int total = 0;
            ItemStack[] contents = p.getInventory().getStorageContents();
            for (int i = 0; i < contents.length; i++) {
                ItemStack st = contents[i];
                int used = feed(generator, st);
                if (used <= 0) continue;
                total += used;
                st.setAmount(st.getAmount() - used);
                p.getInventory().setItem(i, st.getAmount() > 0 ? st : null);
            }
            if (total == 0) error(p, "No suitable fuel in your inventory, or the tank is full.");
            else buttonSound(p);
            render(inv, generator);
            return;
        }
        List<Double> values = voltageValues();
        for (int i = 0; i < values.size(); i++) {
            if (buttonSlot(i, values.size()) != slot) continue;
            if (generator.burnt()) {
                error(p, "Burnt out - replace the generator.");
                return;
            }
            generator.generator().setOutputVoltage(values.get(i));
            s.network.markDirty(generator.key().world());
            buttonSound(p);
            render(inv, generator);
            return;
        }
    }

    private List<Double> voltageValues() {
        List<Double> all = s.config.generatorVoltages;
        return all.size() > MAX_BUTTONS ? all.subList(0, MAX_BUTTONS) : all;
    }

    /** Slot of button {@code i} of {@code n}, centred in row 1. */
    static int buttonSlot(int i, int n) {
        int spacing = n <= 3 ? 4 : 2;
        return ROW_CENTRE + (int) Math.round((i - (n - 1) / 2.0) * spacing);
    }
}
