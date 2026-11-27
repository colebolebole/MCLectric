package dev.mclectric.gui;

import dev.mclectric.Services;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.TransformerState;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

import static dev.mclectric.gui.GuiItems.*;

/** Transformer GUI (27 slots): tap selection while de-energized and kVA rating. */
final class TransformerGui {

    static final int SIZE = 27;
    static final int INFO_SLOT = 4;
    static final int KVA_SLOT = 13;
    static final int PRIMARY_SLOT = 11;
    static final int SECONDARY_SLOT = 15;
    private static final double[] KVA_RATINGS = {10, 25, 50, 100, 250, 500, 1000};

    private final Services s;

    TransformerGui(Services services) {
        this.s = services;
    }

    void open(Player p, Node transformer) {
        GuiHolder.Transformer holder = new GuiHolder.Transformer(transformer.key().world(), transformer.id());
        Inventory inv = Bukkit.createInventory(holder, SIZE, Component.text("Transformer"));
        holder.bind(inv);
        render(inv, transformer);
        p.openInventory(inv);
    }

    void render(Inventory inv, Node transformer) {
        TransformerState ts = transformer.transformer();
        NodeReport rep = s.network.report(transformer);

        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);

        String direction = ts.isStepUp() ? "step-up" : "step-down";
        List<Component> lore = List.of(
                plain("Taps: " + volts(ts.primaryVoltage()) + " → " + volts(ts.secondaryVoltage()) + " (" + direction + ")"),
                plain(String.format(Locale.ROOT, "Ratio: %.3f", ts.ratio())),
                plain("Primary (live): " + volts(rep.voltage)),
                plain("Secondary (live): " + volts(rep.secondaryVoltage)),
                plain(String.format(Locale.ROOT, "Load: %.1f kVA / %.0f kVA", rep.loadKva, ts.kvaRating())),
                plain("Heat: " + pct(ts.heat())),
                txt("Status: " + rep.status.label(), statusColor(rep.status)),
                transformer.burnt()
                        ? txt("BURNT OUT - break and replace", NamedTextColor.DARK_RED)
                        : plain("Taps change only while de-energized"));
        inv.setItem(INFO_SLOT, icon(Material.BOOK, txt("Transformer", NamedTextColor.WHITE), lore, false));

        inv.setItem(PRIMARY_SLOT, icon(Material.REPEATER,
                txt("Primary tap: " + volts(ts.primaryVoltage()), NamedTextColor.AQUA),
                List.of(plain("Left-click: next value"), plain("Right-click: previous value")), false));
        inv.setItem(SECONDARY_SLOT, icon(Material.COMPARATOR,
                txt("Secondary tap: " + volts(ts.secondaryVoltage()), NamedTextColor.AQUA),
                List.of(plain("Left-click: next value"), plain("Right-click: previous value")), false));
        inv.setItem(KVA_SLOT, icon(Material.IRON_BLOCK,
                txt(String.format(Locale.ROOT, "Rating: %.0f kVA", ts.kvaRating()), NamedTextColor.AQUA),
                List.of(plain("Left-click: next rating"), plain("Right-click: previous rating")), false));
    }

    void click(Player p, Inventory inv, Node transformer, int slot, ClickType click) {
        if (slot != PRIMARY_SLOT && slot != SECONDARY_SLOT && slot != KVA_SLOT) return;
        TransformerState ts = transformer.transformer();
        boolean forward = !click.isRightClick();

        if (slot == KVA_SLOT) {
            int next = cycle(KVA_RATINGS, ts.kvaRating(), forward);
            ts.setKvaRating(KVA_RATINGS[next]);
            finish(p, inv, transformer);
            return;
        }

        if (transformer.burnt()) {
            error(p, "Burnt out - replace the transformer.");
            return;
        }
        boolean requireDeenergized = s.plugin.getConfig().getBoolean("transformers.require-deenergized-to-retap", true);
        if (requireDeenergized && s.network.report(transformer).voltage > 0) {
            error(p, "De-energize the transformer first - disconnect its feed.");
            return;
        }
        double[] taps = s.config.transformerVoltages.stream().mapToDouble(Double::doubleValue).toArray();
        if (taps.length == 0) return;

        if (slot == PRIMARY_SLOT) {
            ts.setPrimaryVoltage(taps[cycle(taps, ts.primaryVoltage(), forward)]);
        } else {
            ts.setSecondaryVoltage(taps[cycle(taps, ts.secondaryVoltage(), forward)]);
        }
        finish(p, inv, transformer);
    }

    private void finish(Player p, Inventory inv, Node transformer) {
        s.network.markDirty(transformer.key().world());
        buttonSound(p);
        render(inv, transformer);
    }

    /** Index of the next (or previous) value after {@code current}; wraps around. */
    static int cycle(double[] values, double current, boolean forward) {
        int n = values.length;
        int idx = -1;
        for (int i = 0; i < n; i++) {
            if (Math.abs(values[i] - current) < 0.5) {
                idx = i;
                break;
            }
        }
        if (idx < 0) idx = forward ? -1 : n;
        return forward ? (idx + 1) % n : (idx - 1 + n) % n;
    }
}
