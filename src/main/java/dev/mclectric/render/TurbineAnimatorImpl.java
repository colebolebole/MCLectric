package dev.mclectric.render;

import dev.mclectric.Services;
import dev.mclectric.core.BlockKey;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.GridGraph;
import dev.mclectric.core.Node;
import dev.mclectric.core.SimulationResult;
import dev.mclectric.core.generation.GeneratorType;
import dev.mclectric.core.generation.WindGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Spinning three-blade rotors on wind turbine generators, driven by each turbine's available output. */
public final class TurbineAnimatorImpl implements TurbineAnimator {
    static final String TAG = "mclectric_turbine";

    private static final double TWO_PI = Math.PI * 2;
    /** Rotor centre offset from the block centre: up to the hub height and slightly in front. */
    private static final double HUB_DY = 0.55;
    private static final double HUB_DZ = 0.3;
    private static final int BLADE_COUNT = 3;
    private static final long TICK_PERIOD = 2L;
    /** Seconds per animation step (one step every TICK_PERIOD ticks). */
    private static final double STEP_SECONDS = TICK_PERIOD / 20.0;

    private final Services s;
    private final Map<UUID, Rotor> rotors = new HashMap<>();
    private BukkitTask task;

    public TurbineAnimatorImpl(Services services) {
        this.s = services;
        removeLeftovers();
        task = Bukkit.getScheduler().runTaskTimer(s.plugin, this::tick, TICK_PERIOD, TICK_PERIOD);
    }

    @Override
    public void onSolved(World world, GridGraph graph, SimulationResult result) {
        String worldName = world.getName();
        Set<UUID> present = new HashSet<>();

        for (Node node : graph.nodes()) {
            if (!isWind(node)) continue;
            present.add(node.id());

            BlockKey key = node.key();
            if (!world.isChunkLoaded(key.x() >> 4, key.z() >> 4)) continue;

            Rotor rotor = rotors.get(node.id());
            if (rotor == null) {
                rotor = new Rotor(worldName);
                rotors.put(node.id(), rotor);
                rotor.spawn(world, key);
            } else if (!rotor.valid()) {
                rotor.removeEntities();
                rotor.spawn(world, key);
            }
            rotor.omega = omegaFor(node, result);
        }

        Iterator<Map.Entry<UUID, Rotor>> it = rotors.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Rotor> e = it.next();
            Rotor rotor = e.getValue();
            if (!rotor.world.equals(worldName) || present.contains(e.getKey())) continue;
            rotor.removeEntities();
            it.remove();
        }
    }

    @Override
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Rotor rotor : rotors.values()) rotor.removeEntities();
        rotors.clear();
    }

    // ---- helpers -----------------------------------------------------------------------------

    private static boolean isWind(Node node) {
        GeneratorState gen = node.generator();
        return gen != null && WindGenerator.ID.equals(gen.typeId());
    }

    /** Angular speed in rad/s: one revolution per second at full available output, stopped if burnt. */
    private double omegaFor(Node node, SimulationResult result) {
        if (node.burnt()) return 0;
        GeneratorType type = s.generators.get(WindGenerator.ID);
        double rated = type == null ? 0 : type.ratedWatts(node);
        if (rated <= 0) return 0;
        double ratio = result.node(node.id()).availableWatts / rated;
        ratio = Math.max(0, Math.min(1, ratio));
        return ratio * TWO_PI;
    }

    private void tick() {
        for (Rotor rotor : rotors.values()) {
            if (rotor.omega == 0) continue;
            rotor.angle = (rotor.angle + rotor.omega * STEP_SECONDS) % TWO_PI;
            for (int k = 0; k < BLADE_COUNT; k++) {
                BlockDisplay blade = rotor.blades[k];
                if (blade == null || !blade.isValid()) continue;
                blade.setInterpolationDelay(0);
                blade.setInterpolationDuration((int) TICK_PERIOD);
                blade.setTransformation(bladeTransform(rotor.angle + k * TWO_PI / BLADE_COUNT));
            }
        }
    }

    /** Removes tagged rotor entities left behind by a previous run in every loaded world. */
    private static void removeLeftovers() {
        for (World world : Bukkit.getWorlds()) {
            for (BlockDisplay d : world.getEntitiesByClass(BlockDisplay.class)) {
                if (d.getScoreboardTags().contains(TAG)) d.remove();
            }
        }
    }

    private static Transformation bladeTransform(double angle) {
        Quaternionf q = new Quaternionf().rotationZ((float) angle);
        Vector3f translation = q.transform(new Vector3f(-0.07f, 0.05f, -0.015f));
        return new Transformation(translation, q, new Vector3f(0.14f, 1.3f, 0.03f), new Quaternionf());
    }

    private static Transformation hubTransform() {
        return new Transformation(new Vector3f(-0.1f, -0.1f, -0.1f), new Quaternionf(),
                new Vector3f(0.2f, 0.2f, 0.2f), new Quaternionf());
    }

    /** One turbine's display entities plus its animation state. */
    private static final class Rotor {
        final String world;
        final BlockDisplay[] blades = new BlockDisplay[BLADE_COUNT];
        BlockDisplay hub;
        double angle;
        double omega;

        Rotor(String world) {
            this.world = world;
        }

        boolean valid() {
            if (hub == null || !hub.isValid()) return false;
            for (BlockDisplay b : blades) {
                if (b == null || !b.isValid()) return false;
            }
            return true;
        }

        void spawn(World w, BlockKey key) {
            Location centre = new Location(w, key.x() + 0.5, key.y() + 0.5 + HUB_DY, key.z() + 0.5 + HUB_DZ, 0f, 0f);
            for (int k = 0; k < BLADE_COUNT; k++) {
                Transformation t = bladeTransform(angle + k * TWO_PI / BLADE_COUNT);
                blades[k] = w.spawn(centre, BlockDisplay.class, d -> configure(d, Material.WHITE_CONCRETE, t));
            }
            Transformation hubT = hubTransform();
            hub = w.spawn(centre, BlockDisplay.class, d -> configure(d, Material.LIGHT_GRAY_CONCRETE, hubT));
        }

        void removeEntities() {
            for (int k = 0; k < BLADE_COUNT; k++) {
                if (blades[k] != null && blades[k].isValid()) blades[k].remove();
                blades[k] = null;
            }
            if (hub != null && hub.isValid()) hub.remove();
            hub = null;
        }

        private static void configure(BlockDisplay d, Material material, Transformation t) {
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setBlock(material.createBlockData());
            d.setTransformation(t);
        }
    }
}
