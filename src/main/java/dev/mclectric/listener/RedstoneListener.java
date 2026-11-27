package dev.mclectric.listener;

import dev.mclectric.Services;
import dev.mclectric.core.NodeType;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockRedstoneEvent;

/**
 * Keeps vanilla redstone from fighting the grid: managed lamps are forced to the simulation's
 * verdict, and panel trapdoors ignore redstone entirely.
 */
public final class RedstoneListener implements Listener {
    private final Services s;

    public RedstoneListener(Services services) { this.s = services; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRedstone(BlockRedstoneEvent e) {
        Block block = e.getBlock();
        Boolean want = s.network.desiredLampState(block);
        if (want != null) {
            e.setNewCurrent(want ? 15 : 0);
            return;
        }
        if (s.network.nodeAt(block).filter(n -> n.type() == NodeType.PANEL).isPresent()) {
            e.setNewCurrent(e.getOldCurrent());
        }
    }
}
