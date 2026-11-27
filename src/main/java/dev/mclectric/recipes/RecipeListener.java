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

import java.util.List;

/**
 * Unlocks MCLectric recipes for joining players and stops MCLectric items from being used in
 * vanilla recipes (for example, a panel built from an iron trapdoor).
 */
public final class RecipeListener implements Listener {

    private final Services s;
    private final List<NamespacedKey> keys;
    private final String namespace;

    RecipeListener(Services services, List<NamespacedKey> keys) {
        this.s = services;
        this.keys = List.copyOf(keys);
        this.namespace = new NamespacedKey(services.plugin, "probe").getNamespace();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        player.discoverRecipes(keys);
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        Recipe recipe = e.getRecipe();
        if (recipe instanceof Keyed keyed && namespace.equals(keyed.getKey().getNamespace())) return;
        for (ItemStack stack : e.getInventory().getMatrix()) {
            if (s.items.identify(stack).isPresent()) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }
}
