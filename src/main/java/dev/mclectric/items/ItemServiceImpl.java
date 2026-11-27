package dev.mclectric.items;

import dev.mclectric.Services;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Creates and recognises MCLectric items. Materials are resolved once at construction from
 * {@code items.<id>.material} in config.yml (falling back to the default material).
 */
public final class ItemServiceImpl implements ItemService {

    private final Services s;
    private final NamespacedKey itemKey;
    private final NamespacedKey burntKey;
    private final Map<McItem, Material> materials = new EnumMap<>(McItem.class);

    public ItemServiceImpl(Services services) {
        this.s = services;
        this.itemKey = new NamespacedKey(services.plugin, "item");
        this.burntKey = new NamespacedKey(services.plugin, "burnt_of");
        for (McItem item : McItem.values()) {
            materials.put(item, resolveMaterial(item));
        }
    }

    private Material resolveMaterial(McItem item) {
        String configured = s.plugin.getConfig().getString("items." + item.id() + ".material");
        if (configured == null) return item.defaultMaterial();
        Material m = Material.matchMaterial(configured);
        if (m != null && m.isItem()) return m;
        s.plugin.getLogger().warning("Invalid material '" + configured + "' for item " + item.id()
                + "; using " + item.defaultMaterial());
        return item.defaultMaterial();
    }

    @Override
    public Material material(McItem item) {
        return materials.get(item);
    }

    @Override
    public ItemStack create(McItem item, int amount) {
        // The linking tool never stacks.
        int count = item == McItem.LINKING_TOOL ? 1 : Math.max(1, Math.min(amount, 64));
        ItemStack stack = new ItemStack(material(item), count);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(item.displayName(), nameColor(item)).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore(item));
        if (item == McItem.LINKING_TOOL) {
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(true);
        }
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, item.id());
        stack.setItemMeta(meta);
        return stack;
    }

    @Override
    public Optional<McItem> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getType().isAir()) return Optional.empty();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return Optional.empty();
        String tag = meta.getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return tag == null ? Optional.empty() : McItem.byId(tag);
    }

    @Override
    public ItemStack createBurnt(McItem original) {
        ItemStack stack = create(McItem.BURNT_COMPONENT, 1);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text("Burnt " + original.displayName(), NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                gray("Destroyed by overvoltage or overheating."),
                gray("It cannot be repaired - craft a replacement.")));
        meta.getPersistentDataContainer().set(burntKey, PersistentDataType.STRING, original.id());
        stack.setItemMeta(meta);
        return stack;
    }

    // ---- presentation ------------------------------------------------------------------

    private static NamedTextColor nameColor(McItem item) {
        return switch (item) {
            case SOLAR_PANEL, WIND_TURBINE, GRID_BATTERY -> NamedTextColor.GREEN;
            case GAS_GENERATOR, OIL_GENERATOR, COAL_GENERATOR, GAS_CAN, OIL_BARREL -> NamedTextColor.RED;
            case TRANSFER_SWITCH -> NamedTextColor.YELLOW;
            case UTILITY_POLE, TRANSFORMER_STEP_UP, TRANSFORMER_STEP_DOWN_120, TRANSFORMER_STEP_DOWN_230 -> NamedTextColor.AQUA;
            case TRANSFORMER_TRANSMISSION_UP, TRANSFORMER_SUBSTATION, CABLE_HIGH_VOLTAGE -> NamedTextColor.DARK_AQUA;
            case PANEL_120, PANEL_230, SWITCH_120, SWITCH_230, LAMP_120, LAMP_230 -> NamedTextColor.YELLOW;
            case BREAKER_15, BREAKER_20, BREAKER_30, BREAKER_40, BREAKER_50, MAIN_BREAKER_100, MAIN_BREAKER_200 -> NamedTextColor.GOLD;
            case CABLE_OVERHEAD, CABLE_UNDERGROUND -> NamedTextColor.GRAY;
            case LINKING_TOOL -> NamedTextColor.LIGHT_PURPLE;
            case BURNT_COMPONENT -> NamedTextColor.DARK_GRAY;
        };
    }

    private static List<Component> lore(McItem item) {
        List<String> lines = new ArrayList<>();
        switch (item) {
            case SOLAR_PANEL -> {
                lines.add("Turns daylight into power.");
                lines.add("Output falls in rain, storms and at night.");
                lines.add("Right-click to configure.");
            }
            case WIND_TURBINE -> {
                lines.add("Turns wind at height into power.");
                lines.add("Produces more in strong winds; storms can shut it down.");
                lines.add("Right-click to configure.");
            }
            case GAS_GENERATOR -> {
                lines.add("8 kW standby generator. Burns Gas Cans.");
                lines.add("Wire it to a Transfer Switch's backup input:");
                lines.add("it starts itself when utility power fails.");
            }
            case OIL_GENERATOR -> {
                lines.add("25 kW diesel generator. Burns Oil Barrels.");
                lines.add("Large backup or peaking power.");
            }
            case COAL_GENERATOR -> {
                lines.add("150 kW power plant. Burns coal, charcoal");
                lines.add("and coal blocks; hoppers can feed it.");
                lines.add("Slow to start (30 s).");
            }
            case GRID_BATTERY -> {
                lines.add("50 kWh storage, 10 kW charge/discharge.");
                lines.add("Charges from surplus, covers shortfalls,");
                lines.add("and is an instant backup on a Transfer Switch.");
            }
            case TRANSFER_SWITCH -> {
                lines.add("Link utility power (main) and a generator");
                lines.add("(backup) into it, then link it to a panel.");
                lines.add("Switches to backup when the utility fails.");
            }
            case GAS_CAN -> {
                lines.add("Fuel for Gas Generators.");
                lines.add("~15 minutes at full load.");
            }
            case OIL_BARREL -> {
                lines.add("Fuel for Oil Generators.");
                lines.add("~20 minutes at full load.");
            }
            case UTILITY_POLE -> {
                lines.add("Carries overhead cable above the ground.");
                lines.add("Lightning can burn it out.");
            }
            case TRANSFORMER_STEP_UP, TRANSFORMER_STEP_DOWN_120, TRANSFORMER_STEP_DOWN_230 -> {
                lines.add("Primary tap: " + volts(item.volts()));
                lines.add(item == McItem.TRANSFORMER_STEP_UP
                        ? "Steps voltage up for long-distance lines."
                        : "Steps voltage down for local distribution.");
                lines.add("Right-click to set taps (only while de-energized).");
            }
            case TRANSFORMER_TRANSMISSION_UP -> {
                lines.add("Power-plant step-up: 230 V to 138 kV.");
                lines.add("Feeds long-range High-Voltage lines.");
                lines.add("Rated 500 kVA.");
            }
            case TRANSFORMER_SUBSTATION -> {
                lines.add("Substation: 138 kV down to 7.2 kV.");
                lines.add("Feeds neighbourhood distribution lines.");
                lines.add("Rated 500 kVA.");
            }
            case CABLE_HIGH_VOLTAGE -> {
                lines.add("Long-range transmission line, rated 230 kV.");
                lines.add("Spans up to 64 blocks with very low losses.");
                lines.add("Hold in off-hand while linking.");
            }
            case PANEL_120, PANEL_230 -> {
                lines.add("Rated " + volts(item.volts()) + ".");
                lines.add("Holds breakers for its circuits.");
                lines.add("Right-click to install and reset breakers.");
            }
            case SWITCH_120, SWITCH_230 -> {
                lines.add("Rated " + volts(item.volts()) + ".");
                lines.add("Switches the load wired to it on and off.");
            }
            case LAMP_120, LAMP_230 -> {
                lines.add("Rated " + volts(item.volts()) + ".");
                lines.add("Lights up when powered at its rated voltage.");
            }
            case BREAKER_15, BREAKER_20, BREAKER_30, BREAKER_40, BREAKER_50 -> {
                lines.add("Rated " + item.amps() + " A branch breaker.");
                lines.add("Install in an Electrical Panel.");
                lines.add("Trips to protect a circuit from overload.");
            }
            case MAIN_BREAKER_100, MAIN_BREAKER_200 -> {
                lines.add("Rated " + item.amps() + " A main breaker.");
                lines.add("Install in an Electrical Panel's main slot.");
                lines.add("Trips to protect the whole panel.");
            }
            case CABLE_OVERHEAD -> {
                lines.add("Neighbourhood distribution line, rated 14.4 kV.");
                lines.add("Spans up to 32 blocks between poles.");
                lines.add("Hold in off-hand while linking.");
            }
            case CABLE_UNDERGROUND -> {
                lines.add("Buried wire, rated 14.4 kV; needs solid ground.");
                lines.add("Hold in off-hand while linking.");
            }
            case LINKING_TOOL -> {
                lines.add("Right-click upstream, then downstream component.");
                lines.add("Hold cable in your off hand.");
                lines.add("Sneak + left-click: change mode.");
            }
            case BURNT_COMPONENT -> lines.add("Junk from a burnt-out component.");
        }
        List<Component> out = new ArrayList<>(lines.size());
        for (String line : lines) out.add(gray(line));
        return out;
    }

    private static Component gray(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    private static String volts(double v) {
        if (v >= 1000) return trim(v / 1000.0) + " kV";
        return trim(v) + " V";
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
