package dev.mclectric.generation;

import dev.mclectric.Services;
import dev.mclectric.core.GeneratorState;
import dev.mclectric.core.Node;
import dev.mclectric.core.generation.EnvironmentSample;
import dev.mclectric.core.generation.WindGenerator;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Samples weather, time, sky access and turbine obstruction at a generator block. Main thread. */
public final class EnvironmentSamplerImpl implements EnvironmentSampler {
    /** Half-width of the cube scanned for obstructions around a wind turbine hub. */
    private static final int OBSTRUCTION_RADIUS = 4;
    /** Temperatures above this are hot dry biomes (desert, savanna, badlands) where it never rains. */
    private static final double RAIN_MAX_TEMPERATURE = 1.0;

    private final Services s;

    public EnvironmentSamplerImpl(Services services) { this.s = services; }

    @Override
    public EnvironmentSample sample(Block block, Node node) {
        World world = block.getWorld();
        int x = block.getX();
        int y = block.getY();
        int z = block.getZ();

        boolean raining = world.hasStorm() && block.getTemperature() <= RAIN_MAX_TEMPERATURE;
        boolean thundering = world.isThundering() && raining;
        boolean skyAccess = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING) <= y;

        int obstruction = isWindTurbine(node) ? countObstruction(world, x, y, z) : 0;

        return new EnvironmentSample(
                world.getTime(),
                world.getFullTime(),
                raining,
                thundering,
                skyAccess,
                y,
                obstruction,
                world.getSeed());
    }

    private static boolean isWindTurbine(Node node) {
        if (node == null) return false;
        GeneratorState gen = node.generator();
        return gen != null && WindGenerator.ID.equals(gen.typeId());
    }

    /**
     * Counts solid blocks in the cube around the block, excluding the block itself and the tower
     * column directly below it. Cells in unloaded chunks are skipped rather than loading them.
     */
    private static int countObstruction(World world, int x, int y, int z) {
        int count = 0;
        for (int dx = -OBSTRUCTION_RADIUS; dx <= OBSTRUCTION_RADIUS; dx++) {
            for (int dz = -OBSTRUCTION_RADIUS; dz <= OBSTRUCTION_RADIUS; dz++) {
                int bx = x + dx;
                int bz = z + dz;
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                for (int dy = -OBSTRUCTION_RADIUS; dy <= OBSTRUCTION_RADIUS; dy++) {
                    if (dx == 0 && dz == 0 && dy <= 0) continue;
                    if (world.getBlockAt(bx, y + dy, bz).getType().isSolid()) count++;
                }
            }
        }
        return count;
    }
}
