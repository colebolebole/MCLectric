package dev.mclectric.linking;

import dev.mclectric.Services;
import dev.mclectric.core.BlockKey;
import dev.mclectric.core.CableType;
import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.Link;
import dev.mclectric.core.LinkRules;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.Simulator;
import dev.mclectric.items.McItem;
import dev.mclectric.network.NetworkManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The Lineman's Linking Tool: connects and disconnects components with cables taken from the
 * off hand, inspects components, and highlights the pending selection.
 */
public final class LinkingToolListener implements Listener {

    private static final String PERMISSION = "mclectric.use";
    /** How long the tool remembers its selected source without being used. */
    private static final long PENDING_MS = 5 * 60_000L;
    private static final double SAMPLE_STEP = 0.5;

    private final Services s;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private enum Mode { CONNECT, DISCONNECT, INSPECT }

    /** Per-player tool state. */
    private static final class Session {
        Mode mode = Mode.CONNECT;
        UUID pendingId;
        String pendingWorld;
        int pendingCircuit = -1;
        long pendingAt;
        /** Last block right-clicked and the server tick it happened on, to drop duplicate events. */
        String lastClick;
        int lastClickTick = Integer.MIN_VALUE;

        boolean hasPending() { return pendingId != null; }

        void setPending(Node node, int circuit) {
            pendingId = node.id();
            pendingWorld = node.key().world();
            pendingCircuit = circuit;
            pendingAt = System.currentTimeMillis();
        }

        void clearPending() {
            pendingId = null;
            pendingWorld = null;
            pendingCircuit = -1;
        }
    }

    public LinkingToolListener(Services services) {
        this.s = services;
        Bukkit.getScheduler().runTaskTimer(s.plugin, this::pulse, 10L, 10L);
    }

    // =====================================================================================
    // events
    // =====================================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!isTool(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        if (!p.hasPermission(PERMISSION)) {
            error(p, "You do not have permission to use the linking tool.");
            return;
        }

        Action action = e.getAction();
        switch (action) {
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> {
                if (p.isSneaking()) cycleMode(p);
                else deselect(p);
            }
            case RIGHT_CLICK_BLOCK -> {
                Block b = e.getClickedBlock();
                if (b != null && !duplicate(p, b)) useOn(p, b);
            }
            case RIGHT_CLICK_AIR -> {
                if (p.isSneaking()) s.gui.openCatalog(p);
                else deselect(p);
            }
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockDamage(BlockDamageEvent e) {
        if (isTool(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        sessions.remove(e.getPlayer().getUniqueId());
    }

    // =====================================================================================
    // interaction
    // =====================================================================================

    /**
     * The client can send one right-click on a block as two interact events (e.g. once per use
     * packet). Handling both made clicking the selected part deselect it and instantly re-select it,
     * so a repeat on the same block within a few ticks is ignored.
     */
    private boolean duplicate(Player p, Block b) {
        Session ses = session(p);
        String key = b.getWorld().getName() + ":" + b.getX() + "," + b.getY() + "," + b.getZ();
        int now = Bukkit.getCurrentTick();
        boolean dup = key.equals(ses.lastClick) && now - ses.lastClickTick < 4;
        ses.lastClick = key;
        ses.lastClickTick = now;
        return dup;
    }

    /** Left-click, or right-click the air: drop the current selection. */
    private void deselect(Player p) {
        Session ses = session(p);
        if (!ses.hasPending()) return;
        ses.clearPending();
        bar(p, "Selection cleared", NamedTextColor.GRAY);
    }

    private void cycleMode(Player p) {
        Session ses = session(p);
        Mode[] modes = Mode.values();
        ses.mode = modes[(ses.mode.ordinal() + 1) % modes.length];
        ses.clearPending();
        bar(p, "Linking tool mode: " + ses.mode.name(), NamedTextColor.AQUA);
    }

    private void useOn(Player p, Block block) {
        Session ses = session(p);
        Optional<Node> hit = s.network.nodeAt(block);
        if (hit.isEmpty()) {
            // Sneak + right-click the ground (any ordinary block): forget the remembered source.
            if (p.isSneaking()) {
                if (ses.hasPending()) {
                    ses.clearPending();
                    bar(p, "Selection cleared - right-click a component to start a new link", NamedTextColor.GRAY);
                } else {
                    bar(p, "Nothing selected", NamedTextColor.GRAY);
                }
                return;
            }
            error(p, "Not an electrical component");
            return;
        }
        Node node = hit.get();
        if (p.isSneaking() && ses.mode != Mode.INSPECT) {
            quickCut(p, ses, node);
            return;
        }
        switch (ses.mode) {
            case INSPECT -> {
                for (Component line : s.gui.describe(node)) p.sendMessage(line);
            }
            case CONNECT -> connect(p, ses, node);
            case DISCONNECT -> disconnect(p, ses, node);
        }
    }

    private void connect(Player p, Session ses, Node clicked) {
        if (!ses.hasPending()) {
            if (clicked.type() == NodeType.LIGHT) {
                error(p, "A lamp is the end of the line - start from the upstream component.");
                return;
            }
            if (clicked.type() == NodeType.PANEL) {
                s.gui.openCircuitSelect(p, clicked, slot -> {
                    ses.setPending(clicked, slot);
                    bar(p, clicked.panel().circuitName(slot) + " selected - now right-click a switch or lamp",
                            NamedTextColor.YELLOW);
                });
                return;
            }
            ses.setPending(clicked, -1);
            bar(p, "Selected " + LinkRules.pretty(clicked.type())
                    + " - right-click the downstream component (sneak + right-click the ground to deselect)",
                    NamedTextColor.YELLOW);
            return;
        }

        if (clicked.id().equals(ses.pendingId)) {
            ses.clearPending();
            bar(p, "Done linking from that " + LinkRules.pretty(clicked.type()) + " - selection cleared", NamedTextColor.GRAY);
            return;
        }

        Node up = s.network.node(ses.pendingWorld, ses.pendingId);
        if (up == null) {
            ses.clearPending();
            error(p, "The selected component no longer exists.");
            return;
        }
        // A generator straight onto the grid: explain the station rule rather than re-selecting.
        if (up.type() == NodeType.GENERATOR
                && (clicked.type() == NodeType.POLE || clicked.type() == NodeType.TRANSFORMER)) {
            error(p, "Generators export through a Generating Station - link this generator to a station first.");
            return;
        }
        // Clicking something the remembered source can't feed starts a new selection from it instead.
        if (!LinkRules.pairAllowed(up.type(), clicked.type()) && clicked.type() != NodeType.LIGHT) {
            ses.clearPending();
            connect(p, ses, clicked);
            return;
        }
        if (!up.key().world().equals(clicked.key().world())) {
            error(p, "Both components must be in the same world.");
            return;
        }

        // Cable: whatever is in the off hand, otherwise the right kind from the inventory.
        McItem cableItem = cableInOffHand(p);
        if (cableItem == null) cableItem = autoCable(p, up, clicked);
        if (cableItem == null) {
            error(p, lineVoltage(up) > s.config.cable(CableType.OVERHEAD).maxVoltage() * (1 + s.config.overvoltageTolerance)
                    ? "You need High-Voltage Cable for this line."
                    : "You have no cable - craft some Overhead Cable (or use /mcl kit).");
            return;
        }
        CableType type = cableItem.cableType();
        ElectricalConfig.CableSpec spec = s.config.cable(type);
        String typeName = switch (type) {
            case OVERHEAD -> "overhead";
            case UNDERGROUND -> "underground";
            case HIGH_VOLTAGE -> "high-voltage";
        };

        // 0. high-voltage cable is for transmission between generators, poles and transformers only
        if (type == CableType.HIGH_VOLTAGE && (!isGridLevel(up) || !isGridLevel(clicked))) {
            error(p, "High-voltage cable is for transmission lines - use Overhead Cable into a house.");
            return;
        }
        // 0b. the cable must be rated for the voltage it will carry
        double lineVolts = lineVoltage(up);
        if (lineVolts > spec.maxVoltage() * (1 + s.config.overvoltageTolerance)) {
            error(p, "This line carries " + Simulator.fmtV(lineVolts) + " - " + cableItem.displayName()
                    + " is only rated for " + Simulator.fmtV(spec.maxVoltage()) + ". Use High-Voltage Cable.");
            return;
        }

        // 1. span
        double distance = up.key().distance(clicked.key());
        if (distance > spec.maxSpan()) {
            error(p, String.format(Locale.ROOT, "Too far: %.1f blocks (max %d for %s cable)",
                    distance, (int) spec.maxSpan(), typeName));
            return;
        }

        // 2. route (grid-level only). The line into a panel is the house's service drop: like a
        //    real service entrance it goes through the wall, so it is not path-checked either.
        boolean gridLevel = isGridLevel(up) && clicked.type() != NodeType.PANEL
                && clicked.type() != NodeType.TRANSFER_SWITCH && clicked.type() != NodeType.CHARGER;
        if (gridLevel) {
            String problem = checkRoute(up, clicked, type, distance);
            if (problem != null) {
                error(p, problem);
                return;
            }
        }

        // 3. cable cost
        int cost = Math.max(1, (int) Math.ceil(distance / spec.blocksPerItem()));
        boolean survival = p.getGameMode() != GameMode.CREATIVE;
        PlayerInventory inv = p.getInventory();
        if (survival) {
            int have = countItem(inv, cableItem);
            if (have < cost) {
                error(p, "Need " + cost + " " + cableItem.displayName() + " (you have " + have + ").");
                return;
            }
        }

        // 4. build
        int circuit = up.type() == NodeType.PANEL ? ses.pendingCircuit : -1;
        NetworkManager.LinkOutcome out = s.network.link(up, clicked, circuit, type);
        if (!out.ok()) {
            error(p, out.error());
            return;
        }

        if (survival) takeItem(inv, cableItem, cost);
        spark(up, clicked);
        String input = clicked.type() == NodeType.TRANSFER_SWITCH
                ? (LinkRules.transferInputFor(up) == NodeType.INPUT_BACKUP ? " backup input" : " main input") : "";
        String done = "Connected " + LinkRules.pretty(up.type()) + " -> " + LinkRules.pretty(clicked.type()) + input
                + " (" + String.format(Locale.ROOT, "%.1f", out.link().length()) + " blocks, " + cost + " "
                + cableItem.displayName() + ")";
        if (clicked.type() == NodeType.POLE) {
            // Stringing a line: carry on from the pole just reached.
            ses.setPending(clicked, -1);
            bar(p, done + " - now continuing from this pole", NamedTextColor.GREEN);
        } else {
            // Fan-out: keep the same source (breaker/switch/transformer) for the next click.
            ses.setPending(up, ses.pendingCircuit);
            bar(p, done + " - still linking from " + sourceName(up, ses.pendingCircuit)
                    + " (click it again to finish)", NamedTextColor.GREEN);
        }
    }

    private static String sourceName(Node n, int circuit) {
        return n.type() == NodeType.PANEL && circuit >= 0 ? n.panel().circuitName(circuit) : "this " + LinkRules.pretty(n.type());
    }

    private void disconnect(Player p, Session ses, Node clicked) {
        if (!ses.hasPending()) {
            ses.setPending(clicked, -1);
            bar(p, "Selected " + LinkRules.pretty(clicked.type())
                    + " - right-click the other end to disconnect", NamedTextColor.YELLOW);
            return;
        }
        if (clicked.id().equals(ses.pendingId)) {
            ses.clearPending();
            bar(p, "Selection cleared", NamedTextColor.GRAY);
            return;
        }
        Node a = s.network.node(ses.pendingWorld, ses.pendingId);
        if (a == null) {
            ses.clearPending();
            error(p, "The selected component no longer exists.");
            return;
        }
        ses.setPending(a, -1); // remembered: unlink several things from the same part in a row
        Link l = s.network.unlink(a, clicked);
        if (l == null) {
            error(p, "Those components are not connected.");
            return;
        }
        int refund = refund(p, l);
        spark(a, clicked);
        bar(p, "Disconnected " + LinkRules.pretty(a.type()) + " -> " + LinkRules.pretty(clicked.type())
                + " (" + String.format(Locale.ROOT, "%.1f", l.length()) + " blocks, " + refund + " cable returned)"
                + " - still on this " + LinkRules.pretty(a.type()), NamedTextColor.GREEN);
    }

    /**
     * Sneak + right-click in any linking mode: cuts a connection without switching modes.
     * <ul>
     *   <li>With a part selected, cuts the line between it and the clicked part (the selection stays).</li>
     *   <li>A part with a single connection has that line cut straight away.</li>
     *   <li>A part with several connections becomes the selection; sneak + right-click the other end.</li>
     * </ul>
     */
    private void quickCut(Player p, Session ses, Node clicked) {
        Node src = ses.hasPending() ? s.network.node(ses.pendingWorld, ses.pendingId) : null;
        if (src != null && !src.id().equals(clicked.id())) {
            Link l = s.network.unlink(src, clicked);
            if (l != null) {
                int refund = refund(p, l);
                spark(src, clicked);
                bar(p, "Cut " + LinkRules.pretty(src.type()) + " - " + LinkRules.pretty(clicked.type())
                        + " (" + refund + " cable returned) - still on " + sourceName(src, ses.pendingCircuit),
                        NamedTextColor.GREEN);
                return;
            }
        }
        List<Link> links = s.network.graph(clicked.key().world()).linksOf(clicked.id());
        if (links.isEmpty()) {
            error(p, "Nothing is connected to this " + LinkRules.pretty(clicked.type()) + ".");
            return;
        }
        if (links.size() == 1) {
            Link only = links.getFirst();
            UUID otherId = only.from().equals(clicked.id()) ? only.to() : only.from();
            Node other = s.network.node(clicked.key().world(), otherId);
            Link l = s.network.removeLink(clicked.key().world(), only.id());
            if (l == null) return;
            int refund = refund(p, l);
            if (other != null) spark(clicked, other);
            if (src != null && src.id().equals(clicked.id())) ses.clearPending();
            bar(p, "Cut the only line to this " + LinkRules.pretty(clicked.type())
                    + (other != null ? " (from the " + LinkRules.pretty(other.type()) + ")" : "")
                    + " - " + refund + " cable returned", NamedTextColor.GREEN);
            return;
        }
        ses.setPending(clicked, -1);
        bar(p, "This " + LinkRules.pretty(clicked.type()) + " has " + links.size()
                + " lines - sneak + right-click the other end of the one to cut", NamedTextColor.YELLOW);
    }

    /** Gives back the cable a removed link used (survival only). @return items refunded */
    private int refund(Player p, Link l) {
        CableType type = l.cable();
        McItem item = McItem.cableFor(type);
        int refund = Math.max(1, (int) Math.ceil(l.length() / s.config.cable(type).blocksPerItem()));
        if (p.getGameMode() != GameMode.CREATIVE) {
            Map<Integer, ItemStack> leftovers = p.getInventory().addItem(s.items.create(item, refund));
            for (ItemStack st : leftovers.values()) p.getWorld().dropItemNaturally(p.getLocation(), st);
        }
        return refund;
    }

    // =====================================================================================
    // route checks
    // =====================================================================================

    /** @return a player-facing problem, or null if the route is clear. */
    private String checkRoute(Node up, Node down, CableType type, double distance) {
        World world = Bukkit.getWorld(up.key().world());
        if (world == null) return "That world is not loaded.";

        BlockKey a = up.key();
        BlockKey b = down.key();
        double ax = a.x() + 0.5, ay = a.y() + 0.5, az = a.z() + 0.5;
        double dx = b.x() - a.x(), dy = b.y() - a.y(), dz = b.z() - a.z();
        int steps = (int) Math.floor(distance / SAMPLE_STEP);

        int solid = 0;
        int total = 0;
        for (int i = 1; i <= steps; i++) {
            double t = Math.min(1.0, i * SAMPLE_STEP / distance);
            int x = (int) Math.floor(ax + dx * t);
            int y = (int) Math.floor(ay + dy * t);
            int z = (int) Math.floor(az + dz * t);
            if (sameBlock(x, y, z, a) || sameBlock(x, y, z, b)) continue;
            // ignore the mounting right at each end (the fence post under a pole insulator, etc.)
            double along = i * SAMPLE_STEP;
            if (along < 1.25 || distance - along < 1.25) continue;

            boolean isSolid = world.getBlockAt(x, y, z).getType().isSolid();
            if (type.aerial()) {
                if (isSolid) return "Overhead line is blocked at " + x + ", " + y + ", " + z;
            } else {
                total++;
                if (isSolid) solid++;
            }
        }

        if (type == CableType.UNDERGROUND && total > 0) {
            double fraction = (double) solid / total;
            double required = s.plugin.getConfig().getDouble("cables.underground.min-solid-fraction", 0.8);
            if (fraction < required) {
                return String.format(Locale.ROOT,
                        "Underground cable must run through solid ground (only %d%% solid)",
                        Math.round(fraction * 100));
            }
        }
        return null;
    }

    private static boolean sameBlock(int x, int y, int z, BlockKey k) {
        return x == k.x() && y == k.y() && z == k.z();
    }

    static boolean isGridLevel(Node n) {
        return n.type() == NodeType.GENERATOR || n.type() == NodeType.STATION || n.type() == NodeType.POLE
                || n.type() == NodeType.TRANSFORMER;
    }

    // =====================================================================================
    // helpers
    // =====================================================================================

    /** Session for the player, creating it if needed; expires a stale pending selection. */
    private Session session(Player p) {
        Session ses = sessions.computeIfAbsent(p.getUniqueId(), id -> new Session());
        expire(ses);
        return ses;
    }

    private static void expire(Session ses) {
        if (ses.hasPending() && System.currentTimeMillis() - ses.pendingAt > PENDING_MS) ses.clearPending();
    }

    private boolean isTool(ItemStack stack) {
        return s.items.identify(stack).map(m -> m == McItem.LINKING_TOOL).orElse(false);
    }

    /** A cable item in the off hand, or null. */
    private McItem cableInOffHand(Player p) {
        Optional<McItem> m = s.items.identify(p.getInventory().getItemInOffHand());
        return m.isPresent() && m.get().cableType() != null ? m.get() : null;
    }

    /**
     * Picks the cable for a link when nothing is in the off hand: High-Voltage for transmission
     * voltages, otherwise Overhead, then Underground (and High-Voltage between grid parts). Survival
     * players get the first kind they actually carry; creative players the first choice.
     */
    private McItem autoCable(Player p, Node up, Node down) {
        double v = lineVoltage(up);
        boolean transmission = v > s.config.cable(CableType.OVERHEAD).maxVoltage() * (1 + s.config.overvoltageTolerance);
        java.util.List<McItem> order = new java.util.ArrayList<>();
        if (transmission) {
            order.add(McItem.CABLE_HIGH_VOLTAGE);
        } else {
            order.add(McItem.CABLE_OVERHEAD);
            order.add(McItem.CABLE_UNDERGROUND);
            if (isGridLevel(up) && isGridLevel(down)) order.add(McItem.CABLE_HIGH_VOLTAGE);
        }
        if (p.getGameMode() == GameMode.CREATIVE) return order.getFirst();
        for (McItem m : order) if (countItem(p.getInventory(), m) > 0) return m;
        return null;
    }

    private int countItem(PlayerInventory inv, McItem item) {
        int n = 0;
        for (ItemStack st : inv.getContents()) {
            if (st != null && s.items.identify(st).filter(m -> m == item).isPresent()) n += st.getAmount();
        }
        return n;
    }

    /** Removes items, off hand first, then the rest of the inventory. */
    private void takeItem(PlayerInventory inv, McItem item, int amount) {
        int left = amount;
        ItemStack off = inv.getItemInOffHand();
        if (s.items.identify(off).filter(m -> m == item).isPresent()) {
            int t = Math.min(left, off.getAmount());
            off.setAmount(off.getAmount() - t);
            inv.setItemInOffHand(off.getAmount() > 0 ? off : null);
            left -= t;
        }
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack st = contents[i];
            if (st == null || s.items.identify(st).filter(m -> m == item).isEmpty()) continue;
            int t = Math.min(left, st.getAmount());
            st.setAmount(st.getAmount() - t);
            inv.setItem(i, st.getAmount() > 0 ? st : null);
            left -= t;
        }
    }

    /**
     * The highest voltage a new line from {@code up} would carry: what is live there now, or what it
     * is set up to put out (generator output, transformer secondary tap) if it isn't live yet.
     */
    private double lineVoltage(Node up) {
        var r = s.network.report(up);
        return switch (up.type()) {
            case GENERATOR -> Math.max(r.voltage, up.generator().outputVoltage());
            case TRANSFORMER -> Math.max(r.secondaryVoltage, up.transformer().secondaryVoltage());
            default -> r.voltage;
        };
    }

    private void spark(Node a, Node b) {
        Location la = NetworkManager.center(a.key());
        Location lb = NetworkManager.center(b.key());
        if (la != null) s.effects.spark(la);
        if (lb != null) s.effects.spark(lb);
    }

    private static void bar(Player p, String text, NamedTextColor color) {
        p.sendActionBar(Component.text(text, color));
    }

    private static void error(Player p, String text) {
        bar(p, text, NamedTextColor.RED);
    }

    /** Yellow dust over the pending node, for every player holding the tool with a selection. */
    private void pulse() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Session ses = sessions.get(p.getUniqueId());
            if (ses == null) continue;
            expire(ses);
            if (!ses.hasPending() || !isTool(p.getInventory().getItemInMainHand())) continue;
            Node node = s.network.node(ses.pendingWorld, ses.pendingId);
            if (node == null) {
                ses.clearPending();
                continue;
            }
            Location loc = NetworkManager.center(node.key());
            if (loc == null) continue;
            p.spawnParticle(Particle.DUST, loc, 6, 0.25, 0.25, 0.25, 0.0,
                    new Particle.DustOptions(Color.YELLOW, 1.0f));
        }
    }
}
