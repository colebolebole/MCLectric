package dev.mclectric.recipes;

import dev.mclectric.Services;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

import dev.mclectric.items.McItem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unlocks MCLectric recipes for joining players and stops MCLectric items from being used in
 * vanilla recipes (for example, a panel built from an iron trapdoor).
 */
public final class RecipeListener implements Listener {

    private final Services s;
    private final List<NamespacedKey> keys;
    private final String namespace;
    /** MCLectric items each of our recipes needs (tier upgrades), with how many of each. */
    private final Map<NamespacedKey, Map<McItem, Integer>> required;

    RecipeListener(Services services, List<NamespacedKey> keys, Map<NamespacedKey, Map<McItem, Integer>> required) {
        this.s = services;
        this.keys = List.copyOf(keys);
        this.required = Map.copyOf(required);
        this.namespace = new NamespacedKey(services.plugin, "probe").getNamespace();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        player.discoverRecipes(keys);
    }

    /**
     * Vanilla recipes never accept MCLectric items. Our own recipes accept exactly the MCLectric
     * items they call for (by item id) and no others - so, for example, Underground Cable (a copper
     * ingot) can't stand in for plain copper, and a vanilla smoker can't stand in for a Gas Generator.
     */
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        boolean ours = recipe instanceof Keyed keyed && namespace.equals(keyed.getKey().getNamespace());
        Map<McItem, Integer> need = ours ? required.getOrDefault(((Keyed) recipe).getKey(), Map.of()) : Map.of();
        Map<McItem, Integer> found = new HashMap<>();
        for (ItemStack stack : e.getInventory().getMatrix()) {
            var id = s.items.identify(stack);
            if (id.isPresent()) found.merge(id.get(), 1, Integer::sum);
        }
        if (!found.equals(need)) e.getInventory().setResult(null);
    }

    /** The same rule for the Crafter block, which crafts without a PrepareItemCraftEvent. */
    @EventHandler(ignoreCancelled = true)
    public void onCrafter(org.bukkit.event.block.CrafterCraftEvent e) {
        if (!(e.getBlock().getState(false) instanceof org.bukkit.block.Crafter crafter)) return;
        Recipe recipe = e.getRecipe();
        NamespacedKey key = recipe instanceof Keyed k ? k.getKey() : null;
        boolean ours = key != null && namespace.equals(key.getNamespace());
        Map<McItem, Integer> need = ours ? required.getOrDefault(key, Map.of()) : Map.of();
        Map<McItem, Integer> found = new HashMap<>();
        for (ItemStack stack : crafter.getInventory().getContents()) {
            var id = s.items.identify(stack);
            if (id.isPresent()) found.merge(id.get(), 1, Integer::sum);
        }
        if (!found.equals(need)) e.setCancelled(true);
    }
}
