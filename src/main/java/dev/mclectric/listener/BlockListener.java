package dev.mclectric.listener;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import io.papermc.paper.event.player.PlayerOpenSignEvent;
import org.bukkit.event.block.SignChangeEvent;
import dev.mclectric.Services;
import dev.mclectric.core.BreakerSlot;
import dev.mclectric.core.CableType;
import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.Link;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.PanelState;
import dev.mclectric.items.McItem;
import dev.mclectric.network.NetworkManager.Removed;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/**
 * Keeps the electrical network in step with the blocks in the world: placing, breaking, explosions,
 * burning and piston/fluid/entity interference, plus right-click handling for switches and panels.
 */
public final class BlockListener implements Listener {

    static final String USE_PERMISSION = "mclectric.use";

    private final Services s;

    public BlockListener(Services services) { this.s = services; }

    // =====================================================================================
    // placement / breaking
    // =====================================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Optional<McItem> id = s.items.identify(e.getItemInHand());
        if (id.isEmpty()) return;
        McItem item = id.get();
        if (!item.placeable()) {
            e.setCancelled(true);
            return;
        }
        Player p = e.getPlayer();
        if (!p.hasPermission(USE_PERMISSION)) {
            e.setCancelled(true);
            p.sendMessage(msg("You need the " + USE_PERMISSION + " permission to place that.", NamedTextColor.RED));
            return;
        }
        if (s.network.nodeAt(e.getBlockPlaced()).isPresent()) e.setCancelled(true);
    }

    /** Registers the node only once no other plugin (protection etc.) has cancelled the placement. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceCommit(BlockPlaceEvent e) {
        Optional<McItem> id = s.items.identify(e.getItemInHand());
        if (id.isEmpty() || !id.get().placeable()) return;
        Block block = e.getBlockPlaced();
        if (s.network.nodeAt(block).isPresent()) return;
        Node placed = s.network.placeNode(block, id.get());
        // Every screen faces whoever placed the part (signs already do, by their own rotation).
        placed.setFacing(e.getPlayer().getFacing().getOppositeFace().name());
        e.getPlayer().sendActionBar(msg("Placed " + id.get().displayName(), NamedTextColor.GREEN));
    }

    /** MONITOR so a break cancelled by a protection plugin never removes the node. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block block = e.getBlock();
        if (s.network.nodeAt(block).isEmpty()) return;
        Removed r = s.network.removeNodeAt(block);
        if (r == null) return;
        e.setDropItems(false);
        Location at = center(block);
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) dropFor(r.node(), r.links(), at);
        s.effects.spark(at);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        stripNodes(e.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        stripNodes(e.blockList());
    }

    /** Pops a lever/trapdoor/rod off by physics: the node goes with it and its item drops. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDestroy(BlockDestroyEvent e) {
        Block block = e.getBlock();
        if (s.network.nodeAt(block).isEmpty()) return;
        e.setWillDrop(false);
        Removed r = s.network.removeNodeAt(block);
        if (r != null) dropFor(r.node(), r.links(), center(block));
    }

    // =====================================================================================
    // interference: nothing may burn, flow, fall or be pushed into a managed block
    // =====================================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (s.network.nodeAt(e.getBlock()).isPresent()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFromTo(BlockFromToEvent e) {
        if (s.network.nodeAt(e.getToBlock()).isPresent()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent e) {
        if (s.network.nodeAt(e.getBlock()).isPresent()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (anyNode(e.getBlocks())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (anyNode(e.getBlocks())) e.setCancelled(true);
    }

    // =====================================================================================
    // panel signs: the plugin writes the faceplate; players never edit it
    // =====================================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpenSign(PlayerOpenSignEvent e) {
        Block block = e.getSign().getBlock();
        boolean placingPanel = e.getCause() == PlayerOpenSignEvent.Cause.PLACE
                && (isPanelItem(e.getPlayer().getInventory().getItemInMainHand())
                    || isPanelItem(e.getPlayer().getInventory().getItemInOffHand()));
        if (placingPanel || s.network.nodeAt(block).isPresent()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent e) {
        if (s.network.nodeAt(e.getBlock()).isPresent()) e.setCancelled(true);
    }

    /** Any MCLectric device that is placed as a sign (panels, transfer switches). */
    private boolean isPanelItem(ItemStack stack) {
        return s.items.identify(stack)
                .map(i -> i.placeable() && org.bukkit.Tag.ALL_SIGNS.isTagged(s.items.material(i)))
                .orElse(false);
    }

    // =====================================================================================
    // right-click: switches toggle, panels/transformers/generators open their GUIs
    // =====================================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Block clicked = e.getClickedBlock();
        if (clicked == null) return;
        Optional<Node> opt = s.network.nodeAt(clicked);
        if (opt.isEmpty()) return;
        Node node = opt.get();
        if (node.type() == NodeType.LIGHT || node.type() == NodeType.POLE) return;

        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (s.items.identify(hand).filter(i -> i == McItem.LINKING_TOOL).isPresent()) return;
        if (p.isSneaking() && !hand.getType().isAir() && hand.getType().isBlock()) return;

        e.setUseInteractedBlock(Event.Result.DENY);
        e.setCancelled(true);

        if (!p.hasPermission(USE_PERMISSION)) {
            p.sendMessage(msg("You need the " + USE_PERMISSION + " permission to use that.", NamedTextColor.RED));
            return;
        }

        switch (node.type()) {
            case SWITCH -> {
                if (node.burnt()) {
                    p.sendActionBar(msg("This switch is burnt out - replace it.", NamedTextColor.RED));
                    return;
                }
                boolean on = !node.switchOn();
                s.network.setSwitch(node, on);
                clicked.getWorld().playSound(center(clicked), Sound.BLOCK_LEVER_CLICK, 1f, on ? 0.9f : 0.6f);
            }
            case PANEL -> s.gui.openPanel(p, node);
            case TRANSFER_SWITCH, CHARGER, STATION -> {
                for (Component line : s.gui.describe(node)) p.sendMessage(line);
            }
            case TRANSFORMER -> s.gui.openTransformer(p, node);
            case GENERATOR -> s.gui.openGenerator(p, node);
            default -> { }
        }
    }

    // =====================================================================================
    // helpers
    // =====================================================================================

    /** Removes every managed node from an explosion's block list, dropping their items. */
    private void stripNodes(List<Block> blocks) {
        Iterator<Block> it = blocks.iterator();
        while (it.hasNext()) {
            Block b = it.next();
            if (s.network.nodeAt(b).isEmpty()) continue;
            it.remove();
            Removed r = s.network.removeNodeAt(b);
            if (r == null) continue;
            Location at = center(b);
            b.setType(Material.AIR);
            dropFor(r.node(), r.links(), at);
        }
    }

    private boolean anyNode(List<Block> blocks) {
        for (Block b : blocks) if (s.network.nodeAt(b).isPresent()) return true;
        return false;
    }

    /**
     * Drops what a removed node is worth: the component (or burnt junk), a panel's installed breakers,
     * and cable refunds for each removed link.
     */
    private void dropFor(Node node, List<Link> removedLinks, Location at) {
        World w = at.getWorld();
        if (w == null) return;

        McItem kind = McItem.forNode(node);
        w.dropItemNaturally(at, node.burnt() ? s.items.createBurnt(kind) : s.items.create(kind, 1));

        if (node.type() == NodeType.PANEL && node.panel() != null) {
            PanelState panel = node.panel();
            dropBreaker(w, at, panel.main(), true);
            for (int i = 0; i < panel.slotCount(); i++) dropBreaker(w, at, panel.circuit(i), false);
        }
        dropFuel(w, at, node);

        java.util.Map<CableType, Integer> refunds = new java.util.EnumMap<>(CableType.class);
        ElectricalConfig cfg = s.config;
        for (Link l : removedLinks) {
            double perItem = cfg.cable(l.cable()).blocksPerItem();
            int n = perItem > 0 ? (int) Math.ceil(l.length() / perItem) : 1;
            refunds.merge(l.cable(), n, Integer::sum);
        }
        refunds.forEach((type, n) -> dropStacks(w, at, McItem.cableFor(type), n));
    }

    /** A fuelled generator's tank empties onto the ground as whole fuel items (part-used fuel is lost). */
    private void dropFuel(World w, Location at, Node node) {
        if (node.type() != NodeType.GENERATOR || node.generator() == null) return;
        int units = (int) Math.floor(node.generator().fuel() + 1e-9);
        if (units <= 0) return;
        switch (node.generator().typeId()) {
            case dev.mclectric.core.generation.FuelGenerator.GAS -> dropStacks(w, at, McItem.GAS_CAN, units);
            case dev.mclectric.core.generation.FuelGenerator.OIL -> dropStacks(w, at, McItem.OIL_BARREL, units);
            case dev.mclectric.core.generation.FuelGenerator.COAL -> {
                for (int left = units; left > 0; left -= 64) {
                    w.dropItemNaturally(at, new ItemStack(Material.COAL, Math.min(64, left)));
                }
            }
            default -> { }
        }
    }

    private void dropBreaker(World w, Location at, BreakerSlot slot, boolean main) {
        if (slot == null) return;
        Optional<McItem> item = McItem.breakerFor(slot.amps(), main);
        if (item.isEmpty()) return;
        w.dropItemNaturally(at, slot.burnt() ? s.items.createBurnt(item.get()) : s.items.create(item.get(), 1));
    }

    /** Drops an amount of an item as natural drops, split into stacks of at most 64. */
    private void dropStacks(World w, Location at, McItem item, int amount) {
        int left = amount;
        while (left > 0) {
            int n = Math.min(64, left);
            w.dropItemNaturally(at, s.items.create(item, n));
            left -= n;
        }
    }

    private static Location center(Block b) {
        return b.getLocation().add(0.5, 0.5, 0.5);
    }

    private static Component msg(String text, NamedTextColor color) {
        return Component.text(text, color);
    }
}
