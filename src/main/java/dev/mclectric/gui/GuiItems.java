package dev.mclectric.gui;

import dev.mclectric.core.NodeStatus;
import dev.mclectric.core.Simulator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared item, text and feedback helpers for the MCLectric GUIs. */
final class GuiItems {

    private GuiItems() { }

    /** Non-italic text component. */
    static Component txt(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    static Component plain(String text) {
        return txt(text, NamedTextColor.GRAY);
    }

    /** Applies name, lore and glint to a stack (italics explicitly disabled). */
    static ItemStack decorate(ItemStack base, Component name, List<Component> lore, boolean glint) {
        Component cleanName = name.decoration(TextDecoration.ITALIC, false);
        List<Component> cleanLore = lore.stream()
                .map(c -> c.decoration(TextDecoration.ITALIC, false))
                .toList();
        base.editMeta(meta -> {
            meta.displayName(cleanName);
            meta.lore(cleanLore);
            meta.setEnchantmentGlintOverride(glint);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        });
        return base;
    }

    static ItemStack icon(Material material, Component name, List<Component> lore, boolean glint) {
        return decorate(new ItemStack(material), name, lore, glint);
    }

    static ItemStack filler() {
        return icon(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of(), false);
    }

    static NamedTextColor statusColor(NodeStatus status) {
        return switch (status) {
            case POWERED -> NamedTextColor.GREEN;
            case BROWNOUT -> NamedTextColor.YELLOW;
            case BURNT -> NamedTextColor.DARK_RED;
            case TRIPPED -> NamedTextColor.GOLD;
            case OFF, IDLE -> NamedTextColor.GRAY;
            case NO_MAIN_BREAKER, NO_SERVICE_TRANSFORMER, LOOP_FAULT -> NamedTextColor.RED;
            case UNPOWERED -> NamedTextColor.DARK_GRAY;
        };
    }

    static String volts(double v) {
        return Simulator.fmtV(v);
    }

    static String amps(double a) {
        return String.format(Locale.ROOT, "%.1fA", a);
    }

    static String watts(double w) {
        return Math.round(w) + " W";
    }

    static String pct(double fraction) {
        return Math.round(fraction * 100) + "%";
    }

    static void error(Player p, String message) {
        p.sendMessage(txt(message, NamedTextColor.RED));
    }

    static void info(Player p, String message) {
        p.sendMessage(txt(message, NamedTextColor.GRAY));
    }

    static void clickSound(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_LEVER_CLICK, 1f, 1f);
    }

    static void buttonSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
    }

    /** Adds to the player's inventory, dropping whatever does not fit at their feet. */
    static void giveOrDrop(Player p, ItemStack stack) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(stack);
        for (ItemStack rest : left.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
    }

    /** Removes one item from the cursor stack the player is holding. */
    static void takeOneFromCursor(Player p, ItemStack cursor) {
        if (cursor.getAmount() <= 1) {
            p.setItemOnCursor(null);
        } else {
            cursor.setAmount(cursor.getAmount() - 1);
            p.setItemOnCursor(cursor);
        }
    }

    static boolean holding(ItemStack cursor) {
        return cursor != null && !cursor.getType().isAir() && cursor.getAmount() > 0;
    }
}
