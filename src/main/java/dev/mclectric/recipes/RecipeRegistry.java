package dev.mclectric.recipes;

import dev.mclectric.Services;
import dev.mclectric.items.McItem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Registers the crafting recipes for every MCLectric item and the guard that keeps them exclusive. */
public final class RecipeRegistry {

    /** Letters shared by several recipes. Item-specific letters are passed per recipe. */
    private static final Map<Character, Material> COMMON = Map.ofEntries(
            Map.entry('G', Material.GLASS),
            Map.entry('Q', Material.QUARTZ),
            Map.entry('R', Material.REDSTONE),
            Map.entry('X', Material.REDSTONE_BLOCK),
            Map.entry('I', Material.IRON_INGOT),
            Map.entry('C', Material.COPPER_INGOT),
            Map.entry('S', Material.STICK),
            Map.entry('W', Material.BLACK_WOOL),
            Map.entry('B', Material.STONE_BUTTON),
            Map.entry('P', Material.POLISHED_BLACKSTONE_BUTTON),
            Map.entry('O', Material.GOLD_INGOT),
            Map.entry('E', Material.EMERALD),
            Map.entry('D', Material.DIAMOND),
            Map.entry('M', Material.STRING));

    private record Def(McItem item, int yield, String[] shape, Map<Character, Material> extra,
                       Map<Character, McItem> custom) {
        Def(McItem item, int yield, String[] shape, Map<Character, Material> extra) {
            this(item, yield, shape, extra, Map.of());
        }
    }

    private final Services s;

    public RecipeRegistry(Services services) { this.s = services; }

    public void registerAll() {
        List<NamespacedKey> keys = new ArrayList<>();
        Map<NamespacedKey, Map<McItem, Integer>> required = new HashMap<>();
        for (Def def : definitions()) {
            NamespacedKey key = new NamespacedKey(s.plugin, def.item().id());
            ShapedRecipe recipe = new ShapedRecipe(key, s.items.create(def.item(), def.yield()));
            recipe.shape(def.shape());

            Map<Character, Material> letters = new HashMap<>(COMMON);
            letters.putAll(def.extra());
            for (String row : def.shape()) {
                for (char c : row.toCharArray()) {
                    if (c == ' ') continue;
                    McItem part = def.custom().get(c);
                    if (part != null) {
                        // An MCLectric item as ingredient (tier upgrades): matched by material here,
                        // then checked by item id in RecipeListener - so lore or config changes never
                        // stop older items from matching.
                        recipe.setIngredient(c, new RecipeChoice.MaterialChoice(s.items.material(part)));
                        required.computeIfAbsent(key, k -> new HashMap<>()).merge(part, 1, Integer::sum);
                        continue;
                    }
                    Material m = letters.get(c);
                    if (m == null) throw new IllegalStateException("No ingredient for '" + c + "' in " + def.item());
                    recipe.setIngredient(c, m);
                }
            }

            Bukkit.removeRecipe(key);
            Bukkit.addRecipe(recipe);
            keys.add(key);
        }
        s.plugin.getServer().getPluginManager().registerEvents(new RecipeListener(s, keys, required), s.plugin);
    }

    /**
     * Human-readable crafting recipe for an item: the grid rows, then what each letter is.
     * Empty when the item has no recipe.
     */
    public static List<String> recipeText(McItem item) {
        for (Def def : definitions()) {
            if (def.item() != item) continue;
            List<String> out = new ArrayList<>();
            for (String row : def.shape()) out.add("[" + row.replace(' ', '.') + "]");
            Map<Character, String> legend = new java.util.TreeMap<>();
            for (String row : def.shape()) {
                for (char c : row.toCharArray()) {
                    if (c == ' ' || legend.containsKey(c)) continue;
                    McItem part = def.custom().get(c);
                    Material m = def.extra().containsKey(c) ? def.extra().get(c) : COMMON.get(c);
                    legend.put(c, part != null ? part.displayName() : pretty(m));
                }
            }
            legend.forEach((c, name) -> out.add(c + " = " + name));
            if (def.yield() > 1) out.add("Makes " + def.yield());
            return out;
        }
        return List.of();
    }

    private static String pretty(Material m) {
        if (m == null) return "?";
        String n = m.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private static List<Def> definitions() {
        List<Def> d = new ArrayList<>();
        d.add(new Def(McItem.SOLAR_PANEL, 1, new String[]{"GGG", "QRQ", "III"}, Map.of()));
        d.add(new Def(McItem.WIND_TURBINE, 1, new String[]{" I ", "ILI", " X "}, Map.of('L', Material.LIGHTNING_ROD)));
        d.add(new Def(McItem.GAS_GENERATOR, 1, new String[]{"III", "IFI", "CRC"}, Map.of('F', Material.FURNACE)));
        d.add(new Def(McItem.OIL_GENERATOR, 1, new String[]{"III", "IFI", "IXI"}, Map.of('F', Material.BLAST_FURNACE)));
        d.add(new Def(McItem.COAL_GENERATOR, 1, new String[]{"KKK", "KFK", "KXK"},
                Map.of('K', Material.BRICKS, 'F', Material.FURNACE)));
        d.add(new Def(McItem.GRID_BATTERY, 1, new String[]{"ICI", "XXX", "ICI"}, Map.of()));
        d.add(new Def(McItem.BATTERY_CHARGER, 1, new String[]{"CRC", "IXI", "CQC"}, Map.of()));
        // Tier upgrades: a tier is twice the one below, so it takes two of them joined by a gold
        // ingot (Tier 2) or a diamond (Tier 3) - a bigger unit saves space, not resources.
        for (McItem m : McItem.values()) {
            m.nextTier().ifPresent(up -> d.add(new Def(up, 1, new String[]{"AZA"},
                    Map.of('Z', up.tier() == 3 ? Material.DIAMOND : Material.GOLD_INGOT), Map.of('A', m))));
        }
        d.add(new Def(McItem.GENERATING_STATION, 1, new String[]{"CXC", "IRI", "III"}, Map.of()));
        d.add(new Def(McItem.TRANSFER_SWITCH, 1, new String[]{"ILI", "CRC", "III"}, Map.of('L', Material.LEVER)));
        d.add(new Def(McItem.GAS_CAN, 2, new String[]{" I ", "IKI", "III"}, Map.of('K', Material.COAL)));
        d.add(new Def(McItem.OIL_BARREL, 1, new String[]{"IKI", "IKI", "III"}, Map.of('K', Material.DRIED_KELP_BLOCK)));
        d.add(new Def(McItem.UTILITY_POLE, 4, new String[]{"QCQ", " S ", " S "}, Map.of()));
        d.add(new Def(McItem.TRANSFORMER_STEP_UP, 1, new String[]{"CCC", "IXI", "III"}, Map.of()));
        d.add(new Def(McItem.TRANSFORMER_STEP_DOWN_120, 1, new String[]{"III", "IXI", "CCC"}, Map.of()));
        d.add(new Def(McItem.TRANSFORMER_STEP_DOWN_230, 1, new String[]{"III", "IXI", "CQC"}, Map.of()));
        d.add(new Def(McItem.TRANSFORMER_TRANSMISSION_UP, 1, new String[]{"CCC", "XDX", "III"}, Map.of()));
        d.add(new Def(McItem.TRANSFORMER_SUBSTATION, 1, new String[]{"III", "XDX", "CCC"}, Map.of()));
        d.add(new Def(McItem.PANEL_120, 1, new String[]{"III", "IRI", "ICI"}, Map.of()));
        d.add(new Def(McItem.PANEL_230, 1, new String[]{"III", "IRI", "IQI"}, Map.of()));
        d.add(new Def(McItem.SWITCH_120, 1, new String[]{"L", "C"}, Map.of('L', Material.LEVER)));
        d.add(new Def(McItem.SWITCH_230, 1, new String[]{"L", "Q"}, Map.of('L', Material.LEVER)));
        d.add(new Def(McItem.LAMP_120, 1, new String[]{"C", "L"}, Map.of('L', Material.REDSTONE_LAMP)));
        d.add(new Def(McItem.LAMP_230, 1, new String[]{"Q", "L"}, Map.of('L', Material.REDSTONE_LAMP)));
        d.add(new Def(McItem.BREAKER_15, 1, new String[]{"TBT", " R "}, Map.of('T', Material.COPPER_INGOT)));
        d.add(new Def(McItem.BREAKER_20, 1, new String[]{"TBT", " R "}, Map.of('T', Material.IRON_INGOT)));
        d.add(new Def(McItem.BREAKER_30, 1, new String[]{"TBT", " R "}, Map.of('T', Material.GOLD_INGOT)));
        d.add(new Def(McItem.BREAKER_40, 1, new String[]{"TBT", " R "}, Map.of('T', Material.EMERALD)));
        d.add(new Def(McItem.BREAKER_50, 1, new String[]{"TBT", " R "}, Map.of('T', Material.DIAMOND)));
        d.add(new Def(McItem.MAIN_BREAKER_100, 1, new String[]{"OPO", "RRR"}, Map.of()));
        d.add(new Def(McItem.MAIN_BREAKER_200, 1, new String[]{"DPD", "RRR"}, Map.of()));
        // Overhead: string ring around one copper ingot, yields 8.
        d.add(new Def(McItem.CABLE_OVERHEAD, 8, new String[]{"MMM", "MCM", "MMM"}, Map.of()));
        d.add(new Def(McItem.CABLE_UNDERGROUND, 4, new String[]{"WCW"}, Map.of()));
        // High-voltage: steel-reinforced (iron) conductor around copper, yields 8.
        d.add(new Def(McItem.CABLE_HIGH_VOLTAGE, 8, new String[]{"III", "CCC", "III"}, Map.of()));
        d.add(new Def(McItem.LINKING_TOOL, 1, new String[]{" IC", " SI", "S  "}, Map.of()));
        return d;
    }
}
