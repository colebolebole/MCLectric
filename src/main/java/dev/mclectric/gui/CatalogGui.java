package dev.mclectric.gui;

import dev.mclectric.Services;
import dev.mclectric.command.Kits;
import dev.mclectric.command.McCommands;
import dev.mclectric.items.McItem;
import dev.mclectric.recipes.RecipeRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static dev.mclectric.gui.GuiItems.*;

/**
 * The equipment catalog: every MCLectric item sorted into categories, plus the starter kits.
 * Admins take items with a click (left = 1, right = 8, shift = a stack); everyone else sees each
 * item's crafting recipe.
 */
final class CatalogGui {

    static final String ADMIN = "mclectric.admin";
    private static final int SIZE = 54;
    /** Content slots inside the border, row by row. */
    private static final int[] CONTENT = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};
    private static final int BACK = 45;
    private static final int CLOSE = 49;
    private static final int KITS_SLOT = 40;

    /** Catalog sections. */
    enum Category {
        RENEWABLE("Solar & Wind", Material.DAYLIGHT_DETECTOR, "Tier 1 for a house, Tiers 2-3 for power plants",
                McItem.SOLAR_PANEL, McItem.SOLAR_PANEL_2, McItem.SOLAR_PANEL_3, null,
                McItem.WIND_TURBINE, McItem.WIND_TURBINE_2, McItem.WIND_TURBINE_3),
        FUEL("Fuel Generators", Material.FURNACE, "Gas, oil and coal - each in Tiers 1-3",
                McItem.GAS_GENERATOR, McItem.GAS_GENERATOR_2, McItem.GAS_GENERATOR_3, null,
                McItem.OIL_GENERATOR, McItem.OIL_GENERATOR_2, McItem.OIL_GENERATOR_3,
                McItem.COAL_GENERATOR, McItem.COAL_GENERATOR_2, McItem.COAL_GENERATOR_3, null,
                McItem.GAS_CAN, McItem.OIL_BARREL),
        PLANT("Power Plants", Material.CHISELED_POLISHED_BLACKSTONE, "Generating Station: the hub generators export through",
                McItem.GENERATING_STATION, null, McItem.TRANSFORMER_STEP_UP, McItem.TRANSFORMER_TRANSMISSION_UP),
        STORAGE("Storage & Backup", Material.LODESTONE, "Batteries, chargers and transfer switches",
                McItem.GRID_BATTERY, McItem.GRID_BATTERY_2, McItem.GRID_BATTERY_3, null,
                McItem.BATTERY_CHARGER, McItem.TRANSFER_SWITCH),
        TRANSMISSION("Lines & Transformers", Material.END_ROD, "Poles, transformers and cable",
                McItem.UTILITY_POLE, McItem.TRANSFORMER_STEP_UP, McItem.TRANSFORMER_STEP_DOWN_120,
                McItem.TRANSFORMER_STEP_DOWN_230, McItem.TRANSFORMER_TRANSMISSION_UP, McItem.TRANSFORMER_SUBSTATION, null,
                McItem.CABLE_OVERHEAD, McItem.CABLE_UNDERGROUND, McItem.CABLE_HIGH_VOLTAGE),
        HOME("Home Wiring", Material.PALE_OAK_SIGN, "Panels, switches and lamps",
                McItem.PANEL_120, McItem.PANEL_230, null, McItem.SWITCH_120, McItem.SWITCH_230, null,
                McItem.LAMP_120, McItem.LAMP_230),
        BREAKERS("Breakers", Material.STONE_BUTTON, "Circuit and main breakers",
                McItem.BREAKER_15, McItem.BREAKER_20, McItem.BREAKER_30, McItem.BREAKER_40, McItem.BREAKER_50, null,
                McItem.MAIN_BREAKER_100, McItem.MAIN_BREAKER_200),
        TOOLS("Tools", Material.BLAZE_ROD, "The linking tool and cable",
                McItem.LINKING_TOOL, null, McItem.CABLE_OVERHEAD, McItem.CABLE_UNDERGROUND, McItem.CABLE_HIGH_VOLTAGE);

        final String title;
        final Material icon;
        final String blurb;
        /** Items in display order; null starts a new row. */
        final McItem[] items;

        Category(String title, Material icon, String blurb, McItem... items) {
            this.title = title;
            this.icon = icon;
            this.blurb = blurb;
            this.items = items;
        }
    }

    /** Main page slot of each category. */
    private static final int[] CATEGORY_SLOTS = {20, 21, 22, 23, 24, 30, 31, 32};

    /** Identifies catalog inventories; {@code category} null = main page, {@code kits} = kit page. */
    static final class Holder implements InventoryHolder {
        final Category category;
        final boolean kits;
        /** Content slot -> item shown there (category pages). */
        final McItem[] slotItems = new McItem[SIZE];
        private Inventory inventory;

        Holder(Category category, boolean kits) {
            this.category = category;
            this.kits = kits;
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final Services s;

    CatalogGui(Services services) {
        this.s = services;
    }

    // ---- pages -------------------------------------------------------------------------

    void openMain(Player p) {
        Holder h = new Holder(null, false);
        Inventory inv = Bukkit.createInventory(h, SIZE, Component.text("⚡ MCLectric Equipment"));
        h.inventory = inv;
        frame(inv, false);
        boolean admin = p.hasPermission(ADMIN);
        inv.setItem(4, icon(Material.BOOK, txt("Equipment catalog", NamedTextColor.GOLD), List.of(
                plain("Pick a category to browse."),
                admin ? txt("Click an item to take it: left 1, right 8, shift a stack.", NamedTextColor.GREEN)
                        : txt("Each item shows its crafting recipe.", NamedTextColor.YELLOW),
                plain("Open this any time: /mcl menu, or sneak +"),
                plain("right-click the air with the linking tool.")), false));
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length; i++) {
            Category c = cats[i];
            int count = 0;
            for (McItem m : c.items) if (m != null) count++;
            inv.setItem(CATEGORY_SLOTS[i], icon(c.icon, txt(c.title, NamedTextColor.AQUA),
                    List.of(plain(c.blurb), plain(count + " items"), txt("Click to open", NamedTextColor.YELLOW)), false));
        }
        inv.setItem(KITS_SLOT, icon(Material.CHEST, txt("Starter Kits", NamedTextColor.GOLD), List.of(
                plain("Everything for a whole grid at once,"),
                plain("with step-by-step build instructions."),
                txt("Click to open", NamedTextColor.YELLOW)), true));
        p.openInventory(inv);
    }

    void openCategory(Player p, Category c) {
        Holder h = new Holder(c, false);
        Inventory inv = Bukkit.createInventory(h, SIZE, Component.text(c.title));
        h.inventory = inv;
        frame(inv, true);
        boolean admin = p.hasPermission(ADMIN);
        int row = 0, col = 0;
        for (McItem m : c.items) {
            if (m == null) {
                if (col > 0) { row++; col = 0; }
                continue;
            }
            if (col >= 7) { row++; col = 0; }
            if (row >= 4) break;
            int slot = CONTENT[row * 7 + col];
            inv.setItem(slot, display(m, admin));
            h.slotItems[slot] = m;
            col++;
        }
        p.openInventory(inv);
    }

    void openKits(Player p) {
        Holder h = new Holder(null, true);
        Inventory inv = Bukkit.createInventory(h, SIZE, Component.text("Starter Kits"));
        h.inventory = inv;
        frame(inv, true);
        boolean admin = p.hasPermission(ADMIN);
        Kits[] kits = Kits.values();
        for (int i = 0; i < kits.length && i < CONTENT.length; i++) {
            Kits k = kits[i];
            List<Component> lore = new ArrayList<>();
            lore.add(plain(k.description()));
            lore.add(plain(k.items().size() + " kinds of parts, " + k.steps().size() + " build steps"));
            lore.add(admin ? txt("Click: get the kit (+ build steps)", NamedTextColor.GREEN)
                    : txt("Click: show the build steps", NamedTextColor.YELLOW));
            Material icon = k.items().size() > 1 && k.items().get(1).item() != null
                    ? s.items.material(k.items().get(1).item()) : Material.CHEST;
            inv.setItem(CONTENT[i], icon(icon, txt(k.id(), NamedTextColor.GOLD), lore, false));
        }
        p.openInventory(inv);
    }

    // ---- clicks ------------------------------------------------------------------------

    void click(Player p, Holder h, int slot, ClickType click) {
        if (slot == CLOSE) {
            p.closeInventory();
            return;
        }
        if (slot == BACK && (h.category != null || h.kits)) {
            openMain(p);
            return;
        }
        if (h.category == null && !h.kits) {
            if (slot == KITS_SLOT) {
                openKits(p);
                return;
            }
            Category[] cats = Category.values();
            for (int i = 0; i < cats.length; i++) if (CATEGORY_SLOTS[i] == slot) openCategory(p, cats[i]);
            return;
        }
        if (h.kits) {
            for (int i = 0; i < CONTENT.length && i < Kits.values().length; i++) {
                if (CONTENT[i] != slot) continue;
                Kits k = Kits.values()[i];
                p.closeInventory();
                if (p.hasPermission(ADMIN)) McCommands.giveKit(s, p, List.of(p), k.id());
                else McCommands.guide(p, k.id());
                return;
            }
            return;
        }
        McItem m = slot >= 0 && slot < SIZE ? h.slotItems[slot] : null;
        if (m == null) return;
        if (!p.hasPermission(ADMIN)) {
            p.sendMessage(txt("Craft " + m.displayName() + ":", NamedTextColor.GOLD));
            for (String line : RecipeRegistry.recipeText(m)) p.sendMessage(plain("  " + line));
            return;
        }
        int amount = click.isShiftClick() ? s.items.create(m, 1).getMaxStackSize()
                : click.isRightClick() ? 8 : 1;
        McCommands.handOut(s, p, m, amount);
        buttonSound(p);
        p.sendActionBar(txt("+" + amount + " " + m.displayName(), NamedTextColor.GREEN));
    }

    // ---- helpers -----------------------------------------------------------------------

    private ItemStack display(McItem m, boolean admin) {
        ItemStack base = s.items.create(m, 1);
        List<Component> lore = new ArrayList<>();
        List<Component> existing = base.getItemMeta() == null ? null : base.getItemMeta().lore();
        if (existing != null) lore.addAll(existing);
        lore.add(Component.empty());
        if (admin) {
            lore.add(txt("Left: take 1  ·  Right: 8  ·  Shift: stack", NamedTextColor.GREEN));
        } else {
            List<String> recipe = RecipeRegistry.recipeText(m);
            lore.add(txt(recipe.isEmpty() ? "Not craftable" : "Recipe:", NamedTextColor.YELLOW));
            for (String line : recipe) lore.add(plain(" " + line));
        }
        base.editMeta(meta -> meta.lore(lore));
        return base;
    }

    private void frame(Inventory inv, boolean back) {
        ItemStack border = icon(Material.BLACK_STAINED_GLASS_PANE, Component.empty(), List.of(), false);
        ItemStack fill = icon(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of(), false);
        for (int i = 0; i < SIZE; i++) {
            boolean edge = i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, edge ? border : fill);
        }
        if (back) inv.setItem(BACK, icon(Material.ARROW, txt("Back", NamedTextColor.WHITE), List.of(), false));
        inv.setItem(CLOSE, icon(Material.BARRIER, txt("Close", NamedTextColor.RED), List.of(), false));
    }
}
