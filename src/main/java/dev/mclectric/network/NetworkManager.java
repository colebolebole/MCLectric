package dev.mclectric.network;

import dev.mclectric.Services;
import dev.mclectric.core.BlockKey;
import dev.mclectric.core.BreakerSlot;
import dev.mclectric.core.CableType;
import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Link;
import dev.mclectric.core.LinkRules;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeReport;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.SimEvent;
import dev.mclectric.core.SimulationResult;
import dev.mclectric.core.Simulator;
import dev.mclectric.core.generation.EnvironmentSample;
import dev.mclectric.core.generation.GeneratorType;
import dev.mclectric.items.McItem;
import dev.mclectric.storage.NetworkStore;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.generation.BatteryStorage;
import dev.mclectric.core.generation.FuelGenerator;
import dev.mclectric.generation.Fuels;
import dev.mclectric.screen.DeviceScreens;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import dev.mclectric.screen.ScreenRenderer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.block.data.Powerable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Owns every world's {@link GridGraph}, runs the {@link Simulator} and applies results to the world.
 *
 * <p><b>Threading:</b> every method must be called on the main thread. Only file writes are async.
 *
 * <p><b>Solve cadence:</b> every world is solved once per second; any mutation through this class
 * (or {@link #markDirty}) schedules an extra solve on the next tick. After each solve, lamps are
 * updated, events are dispatched to {@code FailureEffects}, and all {@link SolveListener}s run.
 */
public final class NetworkManager implements Listener {

    private static final int PERIODIC_TICKS = 20;
    private static final int SAMPLE_TICKS = 100;
    private static final int SAVE_TICKS = 600;

    private final Services s;
    private final ElectricalConfig cfg;
    private final Simulator simulator;
    private final NetworkStore store;

    private final Map<String, WorldState> worlds = new HashMap<>();
    private final List<SolveListener> listeners = new CopyOnWriteArrayList<>();
    /** Status screens on panels and transformers; created in {@link #start()}. */
    private ScreenRenderer screens;
    private BukkitTask task;
    private long tick;

    private static final class WorldState {
        final GridGraph graph;
        SimulationResult result = SimulationResult.EMPTY;
        final Map<UUID, EnvironmentSample> samples = new HashMap<>();
        boolean dirty = true;
        boolean unsaved;
        int lastSolveTick = -1;
        /** Generators transfer switches asked to run in the last solve. */
        Set<UUID> startRequests = Set.of();
        /** Fuel generators warming up (tick the start began) or cooling down (tick the stop began). */
        final Map<UUID, Integer> starting = new HashMap<>();
        final Map<UUID, Integer> stopping = new HashMap<>();

        WorldState(GridGraph graph) { this.graph = graph; }
    }

    /** Outcome of {@link #link}: exactly one of {@code link}/{@code error} is non-null. */
    public record LinkOutcome(Link link, String error) {
        public boolean ok() { return link != null; }
    }

    /** What {@link #removeNodeAt} removed. */
    public record Removed(Node node, List<Link> links) { }

    public NetworkManager(Services services, NetworkStore store) {
        this.s = services;
        this.cfg = services.config;
        this.simulator = new Simulator(cfg);
        this.store = store;
    }

    // =====================================================================================
    // lifecycle
    // =====================================================================================

    public void start() {
        screens = new ScreenRenderer(s.plugin);
        for (World w : Bukkit.getWorlds()) loadWorld(w);
        task = Bukkit.getScheduler().runTaskTimer(s.plugin, this::tick, 1L, 1L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        if (screens != null) screens.removeAll();
        for (Map.Entry<String, WorldState> e : worlds.entrySet()) {
            store.write(e.getKey(), store.serialize(e.getValue().graph));
        }
        worlds.clear();
    }

    public void addListener(SolveListener l) { listeners.add(l); }

    private void loadWorld(World w) {
        worlds.computeIfAbsent(w.getName(), n -> new WorldState(store.load(n)));
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent e) { loadWorld(e.getWorld()); }

    @EventHandler
    public void onWorldSave(WorldSaveEvent e) { saveAsync(e.getWorld().getName()); }

    @EventHandler
    public void onWorldUnload(WorldUnloadEvent e) {
        WorldState ws = worlds.remove(e.getWorld().getName());
        if (ws != null) store.write(e.getWorld().getName(), store.serialize(ws.graph));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent e) {
        WorldState ws = worlds.get(e.getWorld().getName());
        if (ws == null) return;
        Chunk c = e.getChunk();
        for (Node n : ws.graph.nodes()) {
            BlockKey k = n.key();
            if (k.x() >> 4 == c.getX() && k.z() >> 4 == c.getZ()) applyVisual(e.getWorld(), n, ws.result.node(n.id()));
        }
    }

    private void saveAsync(String world) {
        WorldState ws = worlds.get(world);
        if (ws == null || !ws.unsaved) return;
        ws.unsaved = false;
        String json = store.serialize(ws.graph);
        Bukkit.getScheduler().runTaskAsynchronously(s.plugin, () -> store.write(world, json));
    }

    // =====================================================================================
    // queries
    // =====================================================================================

    public static BlockKey key(Block b) {
        return new BlockKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    /** Block centre for a key, or null if the world is not loaded. */
    public static Location center(BlockKey k) {
        World w = Bukkit.getWorld(k.world());
        return w == null ? null : new Location(w, k.x() + 0.5, k.y() + 0.5, k.z() + 0.5);
    }

    /** Graph of a world (created empty if the world has none yet). */
    public GridGraph graph(World world) {
        return state(world.getName()).graph;
    }

    /** Graph by world name, or null if that world is not loaded. */
    public GridGraph graph(String world) {
        WorldState ws = worlds.get(world);
        return ws == null ? null : ws.graph;
    }

    public Optional<Node> nodeAt(Block block) {
        WorldState ws = worlds.get(block.getWorld().getName());
        return ws == null ? Optional.empty() : ws.graph.nodeAt(key(block));
    }

    /** Node by world + id, or null. */
    public Node node(String world, UUID id) {
        WorldState ws = worlds.get(world);
        return ws == null ? null : ws.graph.node(id);
    }

    public SimulationResult result(String world) {
        WorldState ws = worlds.get(world);
        return ws == null ? SimulationResult.EMPTY : ws.result;
    }

    /** Latest report for a node (never null). */
    public NodeReport report(Node node) {
        return result(node.key().world()).node(node.id());
    }

    public ElectricalConfig config() { return cfg; }

    /**
     * For managed lamps: whether the simulation wants it lit. Null if the block is not a managed lamp.
     * Used by the redstone listener to override vanilla redstone behaviour.
     */
    public Boolean desiredLampState(Block block) {
        Optional<Node> n = nodeAt(block);
        if (n.isEmpty() || n.get().type() != NodeType.LIGHT) return null;
        return !n.get().burnt() && report(n.get()).powered();
    }

    // =====================================================================================
    // mutations
    // =====================================================================================

    /**
     * Registers a component for a freshly placed block. The caller has already verified the item is
     * placeable and the block is not already a node.
     */
    public Node placeNode(Block block, McItem item) {
        BlockKey k = key(block);
        double defaultGenV = cfg.generatorVoltages.isEmpty() ? 230 : cfg.generatorVoltages.getLast();
        if (item.isGenerator()) {
            // House-scale backup units (Tier 1 gas generators and batteries) match the standard
            // 120V house; everything else outputs 230V to feed a step-up transformer.
            boolean houseBackup = item.tier() == 1
                    && (item == McItem.GAS_GENERATOR || item == McItem.GRID_BATTERY);
            Node gen = Node.generator(k, item.generatorTypeId(), houseBackup ? 120 : defaultGenV);
            gen.generator().setTier(item.tier());
            // Tier 1 fuelled generators come with a little fuel so they can be tried out straight away.
            if (item == McItem.GAS_GENERATOR) gen.generator().setFuel(2);
            if (item == McItem.OIL_GENERATOR) gen.generator().setFuel(1);
            WorldState ws = state(k.world());
            ws.graph.addNode(gen);
            changed(ws);
            return gen;
        }
        Node node = switch (item) {
            case BATTERY_CHARGER -> Node.charger(k, cfg.chargerRatedVoltage);
            case TRANSFER_SWITCH -> Node.transferSwitch(k, cfg.transferSwitchRatedVoltage);
            case GENERATING_STATION -> Node.station(k);
            case UTILITY_POLE -> Node.pole(k);
            case TRANSFORMER_STEP_UP -> Node.transformer(k, 230, 7200, cfg.transformerDefaultKva);
            case TRANSFORMER_STEP_DOWN_120 -> Node.transformer(k, 7200, 120, cfg.transformerDefaultKva);
            case TRANSFORMER_STEP_DOWN_230 -> Node.transformer(k, 7200, 230, cfg.transformerDefaultKva);
            case TRANSFORMER_TRANSMISSION_UP -> Node.transformer(k, 230, 138000, cfg.transformerDefaultKva * 20);
            case TRANSFORMER_SUBSTATION -> Node.transformer(k, 138000, 7200, cfg.transformerDefaultKva * 20);
            case PANEL_120, PANEL_230 -> Node.panel(k, item.volts(), cfg.panelSlots);
            case SWITCH_120, SWITCH_230 -> Node.lightSwitch(k, item.volts());
            case LAMP_120, LAMP_230 -> Node.light(k, item.volts(), cfg.lightWatts);
            default -> throw new IllegalArgumentException(item + " is not placeable");
        };
        WorldState ws = state(k.world());
        ws.graph.addNode(node);
        changed(ws);
        return node;
    }

    /** Removes the node at a block with all its links. @return what was removed, or null. */
    public Removed removeNodeAt(Block block) {
        WorldState ws = worlds.get(block.getWorld().getName());
        if (ws == null) return null;
        Optional<Node> n = ws.graph.nodeAt(key(block));
        if (n.isEmpty()) return null;
        List<Link> links = ws.graph.removeNode(n.get().id());
        ws.samples.remove(n.get().id());
        if (screens != null) screens.remove(n.get().id());
        changed(ws);
        return new Removed(n.get(), links);
    }

    /**
     * Connects {@code up -> down} after validating {@link LinkRules}. Span/line-of-sight/cable cost
     * checks are the linking tool's job and must happen before calling this.
     */
    public LinkOutcome link(Node up, Node down, int circuit, CableType cable) {
        if (!up.key().world().equals(down.key().world())) return new LinkOutcome(null, "Both ends must be in the same world.");
        WorldState ws = state(up.key().world());
        String err = LinkRules.validate(ws.graph, up, down, circuit);
        if (err != null) return new LinkOutcome(null, err);
        int slot = up.type() == NodeType.PANEL ? circuit
                : down.type() == NodeType.TRANSFER_SWITCH ? LinkRules.transferInputFor(up) : -1;
        Link l = Link.create(up, down, slot, cable);
        ws.graph.addLink(l);
        changed(ws);
        return new LinkOutcome(l, null);
    }

    /** What a generating station is pooling right now. */
    public record StationSummary(int generators, int producing, double deliveredWatts, double ratedWatts) { }

    /** Totals over the generators linked straight into a station. */
    public StationSummary stationSummary(Node station) {
        WorldState ws = worlds.get(station.key().world());
        if (ws == null) return new StationSummary(0, 0, 0, 0);
        int count = 0, producing = 0;
        double delivered = 0, rated = 0;
        for (Link l : ws.graph.linksOf(station.id())) {
            UUID other = l.from().equals(station.id()) ? l.to() : l.from();
            Node gen = ws.graph.node(other);
            if (gen == null || gen.type() != NodeType.GENERATOR) continue;
            count++;
            NodeReport r = report(gen);
            delivered += r.deliveredWatts;
            if (r.deliveredWatts > 1) producing++;
            var type = s.generators.get(gen.generator().typeId());
            if (type != null) rated += type.ratedWatts(gen);
        }
        return new StationSummary(count, producing, delivered, rated);
    }

    /** Removes the link between two nodes (either direction). @return the removed link or null. */
    public Link unlink(Node a, Node b) {
        WorldState ws = worlds.get(a.key().world());
        if (ws == null) return null;
        Optional<Link> l = ws.graph.linkBetween(a.id(), b.id());
        if (l.isEmpty()) return null;
        ws.graph.removeLink(l.get().id());
        changed(ws);
        return l.get();
    }

    /** Removes a specific link (e.g. lightning cut). */
    public Link removeLink(String world, UUID linkId) {
        WorldState ws = worlds.get(world);
        if (ws == null) return null;
        Link l = ws.graph.removeLink(linkId);
        if (l != null) changed(ws);
        return l;
    }

    /** Flips or sets a light switch and updates the lever's look. */
    public void setSwitch(Node sw, boolean on) {
        if (sw.type() != NodeType.SWITCH) return;
        sw.setSwitchOn(on);
        WorldState ws = state(sw.key().world());
        World w = Bukkit.getWorld(sw.key().world());
        if (w != null) applyVisual(w, sw, ws.result.node(sw.id()));
        changed(ws);
    }

    /**
     * Call after mutating node state directly (breaker installed/toggled, taps changed, burnt flag
     * cleared, ...). Schedules a re-solve next tick and a save.
     */
    public void markDirty(String world) {
        WorldState ws = worlds.get(world);
        if (ws != null) changed(ws);
    }

    /**
     * Adds fuel to a fuelled generator, up to its tank size.
     *
     * @return fuel units actually accepted
     */
    public double addFuel(Node gen, double units) {
        if (gen.generator() == null || !(s.generators.get(gen.generator().typeId()) instanceof FuelGenerator fg)) return 0;
        double room = Math.max(0, fg.tankUnits(gen.generator().tier()) - gen.generator().fuel());
        double add = Math.min(room, units);
        if (add <= 0) return 0;
        gen.generator().setFuel(gen.generator().fuel() + add);
        markDirty(gen.key().world());
        return add;
    }

    /** True while a fuelled generator is in its warm-up period. */
    public boolean isStarting(Node gen) {
        WorldState ws = worlds.get(gen.key().world());
        return ws != null && ws.starting.containsKey(gen.id());
    }

    /** Re-solves every world next tick (after config reload). */
    public void markAllDirty() {
        for (WorldState ws : worlds.values()) ws.dirty = true;
    }

    /** Marks a node burnt (e.g. lightning) with effects; re-solve follows. */
    public void burnNode(Node node, String reason) {
        if (node.burnt()) return;
        node.setBurnt(true);
        Location loc = center(node.key());
        if (loc != null && s.effects != null) {
            s.effects.play(new SimEvent(SimEvent.Type.BURN, node.id(), SimEvent.NONE, 0, reason), node, loc);
        }
        markDirty(node.key().world());
    }

    /** Installs or removes (null) a breaker in a panel slot ({@link SimEvent#MAIN} for the main). */
    public void setBreaker(Node panel, int slot, BreakerSlot breaker) {
        if (slot == SimEvent.MAIN) panel.panel().setMain(breaker);
        else panel.panel().setCircuit(slot, breaker);
        markDirty(panel.key().world());
    }

    private WorldState state(String world) {
        return worlds.computeIfAbsent(world, n -> new WorldState(new GridGraph(n)));
    }

    private void changed(WorldState ws) {
        ws.dirty = true;
        ws.unsaved = true;
    }

    // =====================================================================================
    // simulation loop
    // =====================================================================================

    private void tick() {
        tick++;
        int now = Bukkit.getCurrentTick();
        boolean periodic = tick % PERIODIC_TICKS == 0;
        boolean sample = tick % SAMPLE_TICKS == 1;
        for (Map.Entry<String, WorldState> e : worlds.entrySet()) {
            WorldState ws = e.getValue();
            World world = Bukkit.getWorld(e.getKey());
            if (world == null) continue;
            if (sample) sampleGenerators(world, ws);
            if (!periodic && !ws.dirty) continue;
            try {
                solve(world, ws, now);
            } catch (RuntimeException ex) {
                s.plugin.getLogger().log(Level.SEVERE, "Grid solve failed in " + world.getName(), ex);
                ws.dirty = false;
            }
        }
        if (tick % SAVE_TICKS == 0) for (String w : new ArrayList<>(worlds.keySet())) saveAsync(w);
    }

    private void solve(World world, WorldState ws, int now) {
        double dt = ws.lastSolveTick < 0 ? 0 : Math.min(2.0, (now - ws.lastSolveTick) / 20.0);
        ws.lastSolveTick = now;
        ws.dirty = false;

        controlEngines(world, ws, now);

        Map<UUID, Double> available = new HashMap<>();
        for (Node n : ws.graph.nodes()) {
            if (n.type() != NodeType.GENERATOR || n.burnt()) continue;
            GeneratorType type = s.generators.get(n.generator().typeId());
            if (type == null) continue;
            EnvironmentSample env = ws.samples.get(n.id());
            if (env == null) {
                env = EnvironmentSample.fallback(world.getTime(), world.getFullTime(), world.hasStorm(),
                        world.isThundering(), n.key().y(), world.getSeed());
            } else {
                // keep the clock fresh between samples; local conditions come from the cached sample
                env = new EnvironmentSample(world.getTime(), world.getFullTime(), world.hasStorm() && env.raining(),
                        world.isThundering() && env.thundering(), env.skyAccess(), env.y(), env.obstruction(), env.worldSeed());
            }
            available.put(n.id(), type.outputWatts(env, n));
        }

        Set<UUID> burntBefore = new HashSet<>();
        for (Node n : ws.graph.nodes()) if (n.burnt()) burntBefore.add(n.id());

        SimulationResult result = simulator.solve(ws.graph, available, dt);
        ws.result = result;
        ws.startRequests = result.startRequests();
        if (result.resolveSoon()) ws.dirty = true;
        if (!result.events().isEmpty()) ws.unsaved = true;
        burnFuel(world, ws, result, dt);

        for (Node n : ws.graph.nodes()) applyVisual(world, n, result.node(n.id()));
        for (SimEvent ev : result.events()) {
            Node n = ws.graph.node(ev.node());
            Location loc = n == null ? null : center(n.key());
            if (ev.type() == SimEvent.Type.LINE_FAULT && ev.link() != null) {
                // The cable's insulation failed: it is destroyed (no refund). Re-solve without it.
                Link cut = ws.graph.removeLink(ev.link());
                if (cut != null) {
                    changed(ws);
                    Node far = ws.graph.node(cut.to());
                    Location farLoc = far == null ? null : center(far.key());
                    if (farLoc != null && s.effects != null) s.effects.spark(farLoc);
                }
            }
            if (loc != null && s.effects != null) s.effects.play(ev, n, loc);
        }
        for (SolveListener l : listeners) {
            try {
                l.onSolved(world, ws.graph, result);
            } catch (RuntimeException ex) {
                s.plugin.getLogger().log(Level.WARNING, "Solve listener failed: " + l.getClass().getSimpleName(), ex);
            }
        }
    }

    /**
     * Starts and stops fuelled generators. A generator should run when it has fuel and is switched
     * ON, or is on AUTO and a transfer switch asked for it. Starting takes the type's warm-up time;
     * stopping waits a short cool-down so a flickering utility doesn't cycle the engine.
     */
    private void controlEngines(World world, WorldState ws, int now) {
        for (Node n : ws.graph.nodes()) {
            if (n.type() != NodeType.GENERATOR) continue;
            if (!(s.generators.get(n.generator().typeId()) instanceof FuelGenerator fg)) continue;
            GeneratorState gs = n.generator();
            String mode = gs.mode();
            boolean want = !n.burnt() && gs.fuel() > 0
                    && (GeneratorState.ON.equals(mode) || (GeneratorState.AUTO.equals(mode) && ws.startRequests.contains(n.id())));
            if (want && !gs.running()) {
                ws.stopping.remove(n.id());
                Integer since = ws.starting.putIfAbsent(n.id(), now);
                if (since == null) {
                    engineSound(world, n, Sound.BLOCK_PISTON_EXTEND, 0.6f);
                } else if (now - since >= fg.warmupSeconds(gs.tier()) * 20) {
                    ws.starting.remove(n.id());
                    gs.setRunning(true);
                    ws.unsaved = true;
                    engineSound(world, n, Sound.ENTITY_IRON_GOLEM_REPAIR, 0.7f);
                }
            } else if (!want && gs.running()) {
                ws.starting.remove(n.id());
                boolean outOfFuel = gs.fuel() <= 0 || n.burnt() || GeneratorState.OFF.equals(mode);
                Integer since = ws.stopping.putIfAbsent(n.id(), now);
                if (outOfFuel || (since != null && now - since >= 100)) {
                    ws.stopping.remove(n.id());
                    gs.setRunning(false);
                    ws.unsaved = true;
                    engineSound(world, n, Sound.BLOCK_FIRE_EXTINGUISH, 0.6f);
                }
            } else {
                ws.starting.remove(n.id());
                ws.stopping.remove(n.id());
            }
        }
    }

    /** Burns fuel for every running generator according to what it actually delivered. */
    private void burnFuel(World world, WorldState ws, SimulationResult result, double dt) {
        if (dt <= 0) return;
        for (Node n : ws.graph.nodes()) {
            if (n.type() != NodeType.GENERATOR || !n.generator().running()) continue;
            if (!(s.generators.get(n.generator().typeId()) instanceof FuelGenerator fg)) continue;
            GeneratorState gs = n.generator();
            double before = gs.fuel();
            gs.setFuel(before - fg.burn(gs.tier(), result.node(n.id()).deliveredWatts, dt));
            ws.unsaved = true;
            if (before > 0 && gs.fuel() <= 0) {
                gs.setRunning(false);
                ws.dirty = true;
                Location loc = center(n.key());
                if (loc != null) {
                    engineSound(world, n, Sound.BLOCK_FIRE_EXTINGUISH, 0.5f);
                    Component msg = Component.text("⚠ " + fg.displayName() + " at " + n.key().x() + ", "
                            + n.key().y() + ", " + n.key().z() + " ran out of " + Fuels.fuelName(fg.id()) + ".",
                            NamedTextColor.GOLD);
                    for (org.bukkit.entity.Player p : world.getPlayers()) {
                        if (p.getLocation().distanceSquared(loc) <= 32 * 32) p.sendMessage(msg);
                    }
                }
            }
        }
    }

    private static void engineSound(World world, Node n, Sound sound, float pitch) {
        Location loc = center(n.key());
        if (loc != null && world.isChunkLoaded(n.key().x() >> 4, n.key().z() >> 4)) world.playSound(loc, sound, 1f, pitch);
    }

    private void sampleGenerators(World world, WorldState ws) {
        if (s.sampler == null) return;
        for (Node n : ws.graph.nodes()) {
            if (n.type() != NodeType.GENERATOR) continue;
            BlockKey k = n.key();
            if (!world.isChunkLoaded(k.x() >> 4, k.z() >> 4)) continue;
            try {
                ws.samples.put(n.id(), s.sampler.sample(world.getBlockAt(k.x(), k.y(), k.z()), n));
            } catch (RuntimeException ex) {
                s.plugin.getLogger().log(Level.WARNING, "Environment sampling failed at " + k, ex);
            }
        }
    }

    /** Makes the block reflect simulation state: lamp lit/unlit, lever position. Loaded chunks only. */
    private void applyVisual(World world, Node n, NodeReport report) {
        BlockKey k = n.key();
        if (!world.isChunkLoaded(k.x() >> 4, k.z() >> 4)) return;
        Block b = world.getBlockAt(k.x(), k.y(), k.z());
        if (n.type() == NodeType.LIGHT && b.getType() == Material.REDSTONE_LAMP) {
            boolean lit = !n.burnt() && report.powered();
            BlockData data = b.getBlockData();
            if (data instanceof Lightable l && l.isLit() != lit) {
                l.setLit(lit);
                b.setBlockData(l, false);
            }
        } else if ((n.type() == NodeType.PANEL || n.type() == NodeType.TRANSFER_SWITCH) && screens != null) {
            BlockData data = b.getBlockData();
            BlockFace face = Tag.ALL_SIGNS.isTagged(b.getType()) ? ScreenRenderer.signFacing(data) : null;
            var screen = n.type() == NodeType.PANEL ? DeviceScreens.panel(n, report) : DeviceScreens.transferSwitch(n, report);
            if (face == null) {
                screens.remove(n.id()); // legacy trapdoor panel: no screen
            } else if (screens.show(n.id(), b, ScreenRenderer.signMount(data), face, screen)) {
                blankSign(b); // freshly drawn: keep the sign behind empty so its text never shows through
            }
        } else if (n.type() == NodeType.GENERATOR && screens != null
                && s.generators.get(n.generator().typeId()) instanceof FuelGenerator fg) {
            BlockData data = b.getBlockData();
            boolean running = n.generator().running();
            if (data instanceof Lightable l && l.isLit() != running) {
                l.setLit(running);
                b.setBlockData(l, false);
            }
            if (running) {
                b.getWorld().spawnParticle(org.bukkit.Particle.CAMPFIRE_COSY_SMOKE,
                        b.getX() + 0.5, b.getY() + 1.1, b.getZ() + 0.5, 2, 0.1, 0.05, 0.1, 0.01);
            }
            if (n.facing() == null && data instanceof org.bukkit.block.data.Directional d) n.setFacing(d.getFacing().name());
            screens.show(n.id(), b, ScreenRenderer.Mount.BLOCK_FACE, frontOf(n, b),
                    DeviceScreens.fuelGenerator(n, report, fg, isStarting(n)));
        } else if (n.type() == NodeType.GENERATOR && screens != null
                && s.generators.get(n.generator().typeId()) instanceof BatteryStorage bat) {
            screens.show(n.id(), b, ScreenRenderer.Mount.BLOCK_FACE, frontOf(n, b), DeviceScreens.battery(n, report, bat));
        } else if (n.type() == NodeType.TRANSFORMER && screens != null) {
            screens.show(n.id(), b, ScreenRenderer.Mount.BLOCK_FACE, frontOf(n, b), DeviceScreens.transformer(n, report));
        } else if (n.type() == NodeType.STATION && screens != null) {
            StationSummary sum = stationSummary(n);
            screens.show(n.id(), b, ScreenRenderer.Mount.BLOCK_FACE, frontOf(n, b), DeviceScreens.station(n, report,
                    sum.generators(), sum.producing(), sum.deliveredWatts(), sum.ratedWatts()));
        } else if (n.type() == NodeType.CHARGER && screens != null) {
            screens.show(n.id(), b, ScreenRenderer.Mount.BLOCK_FACE, frontOf(n, b), DeviceScreens.charger(n, report));
        } else if (n.type() == NodeType.SWITCH && b.getType() == Material.LEVER) {
            BlockData data = b.getBlockData();
            if (data instanceof Powerable p && p.isPowered() != n.switchOn()) {
                p.setPowered(n.switchOn());
                b.setBlockData(p, false);
            }
        }
    }

    /**
     * The face a block-mounted screen goes on: the side facing whoever placed it. Parts placed before
     * that was recorded adopt the side facing the nearest player once, then keep it.
     */
    private static BlockFace frontOf(Node n, Block b) {
        if (n.facing() != null) {
            try {
                BlockFace f = BlockFace.valueOf(n.facing());
                if (f.getModY() == 0 && (f.getModX() != 0 || f.getModZ() != 0)) return f;
            } catch (IllegalArgumentException ignored) {
                // fall through
            }
        }
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        org.bukkit.entity.Player near = null;
        double best = 32 * 32;
        for (org.bukkit.entity.Player p : b.getWorld().getPlayers()) {
            double d = p.getLocation().distanceSquared(c);
            if (d < best) { best = d; near = p; }
        }
        if (near == null) return BlockFace.SOUTH;
        double dx = near.getLocation().getX() - c.getX(), dz = near.getLocation().getZ() - c.getZ();
        BlockFace f = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? BlockFace.EAST : BlockFace.WEST)
                : (dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
        n.setFacing(f.name());
        return f;
    }

    /** Empties and waxes a panel's sign so nothing shows through its screen and players can't edit it. */
    private static void blankSign(Block b) {
        if (!(b.getState() instanceof Sign sign)) return;
        boolean changed = !sign.isWaxed();
        for (Side side : Side.values()) {
            SignSide ss = sign.getSide(side);
            for (int i = 0; i < 4; i++) {
                if (!PlainTextComponentSerializer.plainText().serialize(ss.line(i)).isEmpty()) {
                    ss.line(i, Component.empty());
                    changed = true;
                }
            }
        }
        if (!changed) return;
        sign.setWaxed(true);
        sign.update(true, false);
    }
}
