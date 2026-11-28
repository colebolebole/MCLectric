package dev.mclectric.listener;

import dev.mclectric.Services;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.generation.Fuels;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/**
 * Hoppers (and droppers) feeding a fuelled generator: the fuel goes into the generator's tank
 * instead of the furnace block's own slots, so a coal plant can run from a hopper line.
 * Nothing else can be pushed into a generator block.
 */
public final class FuelListener implements Listener {
    private final Services s;

    public FuelListener(Services services) { this.s = services; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent e) {
        Optional<Node> gen = generatorAt(e.getDestination());
        if (gen.isEmpty()) {
            // Never let hoppers pull anything out of a generator block either.
            if (generatorAt(e.getSource()).isPresent()) e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        Node node = gen.get();
        ItemStack moved = e.getItem();
        double value = Fuels.value(node.generator().typeId(), moved, s.items);
        if (value <= 0) return;
        Inventory source = e.getSource();
        // Inventories must not be changed inside the event; take the item on the next tick.
        Bukkit.getScheduler().runTask(s.plugin, () -> {
            Node live = s.network.node(node.key().world(), node.id());
            if (live == null) return;
            ItemStack one = moved.asOne();
            if (!source.containsAtLeast(one, 1)) return;
            // Only take the item if all of it fits: a coal block (9) into a nearly full tank would
            // otherwise be used up for just the room that was left.
            if (!(s.generators.get(live.generator().typeId()) instanceof dev.mclectric.core.generation.FuelGenerator fg)
                    || live.generator().fuel() + value > fg.tankUnits(live.generator().tier()) + 1e-9) return;
            if (s.network.addFuel(live, value) > 0) source.removeItem(one);
        });
    }

    private Optional<Node> generatorAt(Inventory inv) {
        if (inv == null) return Optional.empty();
        InventoryHolder holder = inv.getHolder(false);
        if (!(holder instanceof BlockState state)) return Optional.empty();
        return s.network.nodeAt(state.getBlock()).filter(n -> n.type() == NodeType.GENERATOR);
    }
}
