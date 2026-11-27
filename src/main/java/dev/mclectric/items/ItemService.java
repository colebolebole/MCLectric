package dev.mclectric.items;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/**
 * Creates and recognises MCLectric items. Items are tagged with the PDC key
 * {@code mclectric:item} holding {@link McItem#id()}.
 */
public interface ItemService {

    /** A new stack of the item with name, lore and PDC tag. */
    ItemStack create(McItem item, int amount);

    /** @return which MCLectric item this stack is, or empty for vanilla/foreign items and null/air. */
    Optional<McItem> identify(ItemStack stack);

    /** Junk drop for a burnt-out component; named "Burnt &lt;original name&gt;". */
    ItemStack createBurnt(McItem original);

    /** Material actually used for the item (config override or default). */
    Material material(McItem item);
}
