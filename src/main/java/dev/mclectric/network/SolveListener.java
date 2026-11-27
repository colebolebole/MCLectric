package dev.mclectric.network;

import dev.mclectric.core.GridGraph;
import dev.mclectric.core.SimulationResult;
import org.bukkit.World;

/**
 * Called on the main thread after every solve of a world (at least once per second, and on the
 * tick after any topology / switch / breaker change). Implementations should diff against their
 * own state (e.g. spawned display entities) rather than assume what changed.
 */
@FunctionalInterface
public interface SolveListener {
    void onSolved(World world, GridGraph graph, SimulationResult result);
}
