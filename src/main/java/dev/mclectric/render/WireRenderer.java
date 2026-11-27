package dev.mclectric.render;

import dev.mclectric.network.SolveListener;

/**
 * Draws cables as non-persistent display entities. Receives every solve via {@link SolveListener}
 * and diffs the world's links against what it has spawned (spawn new, remove stale, respawn after
 * chunk reloads). Must be cheap when nothing changed.
 */
public interface WireRenderer extends SolveListener {

    /** Removes every entity this renderer spawned (plugin disable / reload). */
    void shutdown();
}
