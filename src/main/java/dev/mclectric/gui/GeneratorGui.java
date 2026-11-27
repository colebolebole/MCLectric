package dev.mclectric.gui;

import dev.mclectric.Services;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.generation.GeneratorType;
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

import static dev.mclectric.gui.GuiItems.*;

/** Generator GUI (27 slots): output voltage choice and live watts. */
final class GeneratorGui {

    static final int SIZE = 27;
    static final int INFO_SLOT = 4;
    private static final int ROW_CENTRE = 13;
    /** Buttons are laid out in row 1 (slots 9..17); more than this many values would overflow it. */
    private static final int MAX_BUTTONS = 5;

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
        lore.add(plain("Rated: " + (type == null ? "unknown" : watts(type.ratedWatts()))));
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
    }

    void click(Player p, Inventory inv, Node generator, int slot, ClickType click) {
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
