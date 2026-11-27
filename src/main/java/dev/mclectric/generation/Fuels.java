package dev.mclectric.generation;

import dev.mclectric.core.generation.FuelGenerator;
import dev.mclectric.items.ItemService;
import dev.mclectric.items.McItem;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/** Which items fuel which generator, and how many fuel units one item is worth. */
public final class Fuels {
    private Fuels() { }

    /** Fuel units one of {@code stack}'s items gives a generator of {@code typeId}; 0 if it isn't its fuel. */
    public static double value(String typeId, ItemStack stack, ItemService items) {
        if (stack == null || stack.isEmpty()) return 0;
        Optional<McItem> custom = items.identify(stack);
        return switch (typeId) {
            case FuelGenerator.GAS -> custom.filter(m -> m == McItem.GAS_CAN).isPresent() ? 1 : 0;
            case FuelGenerator.OIL -> custom.filter(m -> m == McItem.OIL_BARREL).isPresent() ? 1 : 0;
            case FuelGenerator.COAL -> {
                if (custom.isPresent()) yield 0; // e.g. the Burnt Component junk is charcoal
                Material m = stack.getType();
                yield m == Material.COAL || m == Material.CHARCOAL ? 1 : m == Material.COAL_BLOCK ? 9 : 0;
            }
            default -> 0;
        };
    }

    /** Player-facing name of a generator's fuel. */
    public static String fuelName(String typeId) {
        return switch (typeId) {
            case FuelGenerator.GAS -> "Gas Cans";
            case FuelGenerator.OIL -> "Oil Barrels";
            case FuelGenerator.COAL -> "coal";
            default -> "fuel";
        };
    }
}
