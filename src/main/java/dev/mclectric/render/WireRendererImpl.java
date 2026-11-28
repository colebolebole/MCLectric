package dev.mclectric.render;

import dev.mclectric.Services;
import dev.mclectric.core.BlockKey;
import dev.mclectric.core.CableType;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Link;
import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.SimulationResult;
import dev.mclectric.items.McItem;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Draws overhead cables as thin black block displays and shows underground / premises runs as
 * dust particles to players holding the linking tool.
 */
public final class WireRendererImpl implements WireRenderer {

    private static final String TAG = "mclectric_wire";
    private static final double GRID_WIDTH = 0.06;
    private static final double PREMISES_WIDTH = 0.04;
    private static final double POLE_TOP = 0.45;
    /** Transmission conductors: thickness and sideways spacing of the outer phases. */
    private static final double HV_WIDTH = 0.09;
    private static final double HV_SPREAD = 0.7;
    private static final double PARTICLE_RANGE = 32.0;
    private static final double PARTICLE_SPACING = 0.75;
    private static final Particle.DustOptions TRAIL = new Particle.DustOptions(Color.fromRGB(176, 96, 32), 0.7f);

    private final Services s;
    private final Map<UUID, Rendered> spawned = new HashMap<>();
    private final BukkitTask pulseTask;

    /** Displays spawned for one link, and the world they live in. */
    private record Rendered(String world, List<BlockDisplay> parts) { }

    public WireRendererImpl(Services services) {
        this.s = services;
        removeLeftovers();
        pulseTask = Bukkit.getScheduler().runTaskTimer(s.plugin, this::pulse, 10L, 10L);
    }

    // =====================================================================================
    // overhead wires
    // =====================================================================================

    @Override
    public void onSolved(World world, GridGraph graph, SimulationResult result) {
        String wname = world.getName();

        Map<UUID, Link> desired = new LinkedHashMap<>();
        for (Link l : graph.links()) {
            if (!l.cable().aerial()) continue;
            Node up = graph.node(l.from());
            Node down = graph.node(l.to());
            if (up == null || down == null) continue;
            // In-house wiring (panel -> switch -> lamp) runs inside walls: never drawn.
            if (!isGridLevel(up)) continue;
            if (!chunkLoaded(world, up.key()) || !chunkLoaded(world, down.key())) continue;
            desired.put(l.id(), l);
        }

        Iterator<Map.Entry<UUID, Rendered>> it = spawned.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Rendered> e = it.next();
            Rendered r = e.getValue();
            if (!r.world().equals(wname)) continue;
            boolean keep = desired.containsKey(e.getKey()) && r.parts().stream().allMatch(Entity::isValid);
            if (!keep) {
                for (BlockDisplay d : r.parts()) if (d.isValid()) d.remove();
                it.remove();
            }
        }

        for (Link l : desired.values()) {
            if (spawned.containsKey(l.id())) continue;
            Node up = graph.node(l.from());
            Node down = graph.node(l.to());
            List<BlockDisplay> parts = l.cable() == CableType.HIGH_VOLTAGE
                    ? spawnTransmission(world, up, down) : spawnLink(world, up, down);
            spawned.put(l.id(), new Rendered(wname, parts));
        }
    }

    private static boolean chunkLoaded(World world, BlockKey k) {
        return world.isChunkLoaded(k.x() >> 4, k.z() >> 4);
    }

    private static boolean isGridLevel(Node n) {
        return n.type() == NodeType.GENERATOR || n.type() == NodeType.STATION || n.type() == NodeType.POLE
                || n.type() == NodeType.TRANSFORMER;
    }

    /** Attach point of a node: block centre, raised to the top of the rod on poles. */
    private static double[] attach(Node n) {
        BlockKey k = n.key();
        double y = k.y() + 0.5 + (n.type() == NodeType.POLE ? POLE_TOP : 0.0);
        return new double[] {k.x() + 0.5, y, k.z() + 0.5};
    }

    private List<BlockDisplay> spawnLink(World world, Node up, Node down) {
        List<BlockDisplay> parts = new ArrayList<>();
        boolean grid = isGridLevel(up);
        double[] a = attach(up);
        double[] b = attach(down);
        double length = Math.sqrt(sq(b[0] - a[0]) + sq(b[1] - a[1]) + sq(b[2] - a[2]));
        if (length < 1e-6) return parts;

        double width = grid ? GRID_WIDTH : PREMISES_WIDTH;
        double sag = grid ? Math.min(1.5, length * 0.03) : 0.0;
        // A service drop into a panel is only drawn up to where it enters the house.
        boolean entrance = down.type() == NodeType.PANEL || down.type() == NodeType.TRANSFER_SWITCH
                || down.type() == NodeType.CHARGER;
        double tEnd = entrance ? visibleUntil(world, a, b, sag, down.key()) : 1.0;
        if (tEnd < 0.02) return parts;
        int segments = grid ? (int) Math.clamp(Math.ceil(length * tEnd / 3.0), 1, 10) : 1;

        double[] prev = point(a, b, sag, 0.0);
        for (int i = 1; i <= segments; i++) {
            double[] next = point(a, b, sag, tEnd * i / segments);
            BlockDisplay d = spawnSegment(world, prev, next, width);
            if (d != null) parts.add(d);
            prev = next;
        }
        return parts;
    }

    /**
     * A transmission line: three parallel conductors (three-phase), spread sideways across the
     * tower top, thicker and silvery, with a deeper sag than distribution lines.
     */
    private List<BlockDisplay> spawnTransmission(World world, Node up, Node down) {
        List<BlockDisplay> parts = new ArrayList<>();
        double[] a = attach(up);
        double[] b = attach(down);
        double hx = b[0] - a[0], hz = b[2] - a[2];
        double hlen = Math.hypot(hx, hz);
        // Horizontal perpendicular to the run: where the three phases sit on the crossarm.
        double px = hlen < 1e-6 ? 1 : -hz / hlen, pz = hlen < 1e-6 ? 0 : hx / hlen;
        double length = Math.sqrt(sq(hx) + sq(b[1] - a[1]) + sq(hz));
        if (length < 1e-6) return parts;
        double sag = Math.min(3.0, length * 0.045);
        int segments = (int) Math.clamp(Math.ceil(length / 3.0), 2, 16);
        for (double offset : new double[] {-HV_SPREAD, 0, HV_SPREAD}) {
            double[] a2 = {a[0] + px * offset, a[1], a[2] + pz * offset};
            double[] b2 = {b[0] + px * offset, b[1], b[2] + pz * offset};
            double[] prev = point(a2, b2, sag, 0.0);
            for (int i = 1; i <= segments; i++) {
                double[] next = point(a2, b2, sag, (double) i / segments);
                BlockDisplay d = spawnSegment(world, prev, next, HV_WIDTH, Material.LIGHT_GRAY_CONCRETE);
                if (d != null) parts.add(d);
                prev = next;
            }
        }
        return parts;
    }

    /**
     * How far along a service drop (0..1) the wire stays visible: up to the first solid block it
     * meets (the house wall), or, if it comes in through an opening, the first point under a roof
     * near the panel. Points inside the upstream block itself are ignored.
     */
    private static double visibleUntil(World world, double[] a, double[] b, double sag, BlockKey panel) {
        double length = Math.sqrt(sq(b[0] - a[0]) + sq(b[1] - a[1]) + sq(b[2] - a[2]));
        int steps = Math.max(1, (int) Math.ceil(length / 0.25));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            if (t * length < 1.0) continue; // still at the upstream mounting
            double[] p = point(a, b, sag, t);
            int x = (int) Math.floor(p[0]), y = (int) Math.floor(p[1]), z = (int) Math.floor(p[2]);
            if (x == panel.x() && y == panel.y() && z == panel.z()) return t;
            if (world.getBlockAt(x, y, z).getType().isSolid()) return t;
            double dx = x - panel.x(), dz = z - panel.z();
            boolean nearHouse = dx * dx + dz * dz <= 64;
            if (nearHouse && world.getHighestBlockYAt(x, z) > y) return t;
        }
        return 1.0;
    }

    /** p(t) = lerp(a, b, t) minus the catenary-style sag. */
    private static double[] point(double[] a, double[] b, double sag, double t) {
        double bend = sag * 4.0 * t * (1.0 - t);
        return new double[] {
                a[0] + (b[0] - a[0]) * t,
                a[1] + (b[1] - a[1]) * t - bend,
                a[2] + (b[2] - a[2]) * t
        };
    }

    private BlockDisplay spawnSegment(World world, double[] p0, double[] p1, double width) {
        return spawnSegment(world, p0, p1, width, Material.BLACK_CONCRETE);
    }

    private BlockDisplay spawnSegment(World world, double[] p0, double[] p1, double width, Material material) {
        Vector3f dir = new Vector3f((float) (p1[0] - p0[0]), (float) (p1[1] - p0[1]), (float) (p1[2] - p0[2]));
        float len = dir.length();
        if (len < 1e-6f) return null;
        dir.normalize();

        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), dir);
        Vector3f translation = new Vector3f((float) -width / 2, (float) -width / 2, 0).rotate(q);
        Vector3f scale = new Vector3f((float) width, (float) width, len);
        Transformation transformation = new Transformation(translation, q, scale, new Quaternionf());
        Location loc = new Location(world, p0[0], p0[1], p0[2], 0f, 0f);

        return world.spawn(loc, BlockDisplay.class, d -> {
            d.setBlock(material.createBlockData());
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setViewRange(1.5f);
            d.setTransformation(transformation);
        });
    }

    private static double sq(double v) { return v * v; }

    // =====================================================================================
    // particles for underground and premises runs
    // =====================================================================================

    private void pulse() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isTool(p.getInventory().getItemInMainHand())) continue;
            GridGraph graph = s.network.graph(p.getWorld().getName());
            if (graph == null) continue;
            for (Link l : graph.links()) {
                Node up = graph.node(l.from());
                Node down = graph.node(l.to());
                if (up == null || down == null) continue;
                boolean premises = !isGridLevel(up);
                if (!inRange(p, up.key()) && !inRange(p, down.key())) continue;
                if (l.cable() == CableType.UNDERGROUND || premises) trail(p, up.key(), down.key());
            }
        }
    }

    private void trail(Player p, BlockKey from, BlockKey to) {
        double ax = from.x() + 0.5, ay = from.y() + 0.5, az = from.z() + 0.5;
        double bx = to.x() + 0.5, by = to.y() + 0.5, bz = to.z() + 0.5;
        double len = Math.sqrt(sq(bx - ax) + sq(by - ay) + sq(bz - az));
        if (len < 1e-6) return;
        int count = Math.max(1, (int) Math.floor(len / PARTICLE_SPACING));
        for (int i = 0; i <= count; i++) {
            double t = (double) i / count;
            p.spawnParticle(Particle.DUST,
                    ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t,
                    1, 0.0, 0.0, 0.0, 0.0, TRAIL);
        }
    }

    private static boolean inRange(Player p, BlockKey k) {
        Location l = p.getLocation();
        double dx = l.getX() - (k.x() + 0.5);
        double dy = l.getY() - (k.y() + 0.5);
        double dz = l.getZ() - (k.z() + 0.5);
        return sq(dx) + sq(dy) + sq(dz) <= PARTICLE_RANGE * PARTICLE_RANGE;
    }

    private boolean isTool(org.bukkit.inventory.ItemStack stack) {
        return s.items.identify(stack).map(m -> m == McItem.LINKING_TOOL).orElse(false);
    }

    // =====================================================================================
    // lifecycle
    // =====================================================================================

    @Override
    public void shutdown() {
        pulseTask.cancel();
        for (Rendered r : spawned.values()) {
            for (BlockDisplay d : r.parts()) if (d.isValid()) d.remove();
        }
        spawned.clear();
        removeLeftovers();
    }

    /** Removes wire displays left behind by a previous run (crash or reload). */
    private void removeLeftovers() {
        for (World w : Bukkit.getWorlds()) {
            for (BlockDisplay d : w.getEntitiesByClass(BlockDisplay.class)) {
                if (d.getScoreboardTags().contains(TAG)) d.remove();
            }
        }
    }
}
