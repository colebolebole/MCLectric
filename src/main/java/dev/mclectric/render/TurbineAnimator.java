package dev.mclectric.render;

import dev.mclectric.network.SolveListener;

/**
 * Spinning blades on wind turbines. Diffs the graph's wind generators on each solve, spawning or
 * removing blade displays, and spins them at a speed proportional to output.
 */
public interface TurbineAnimator extends SolveListener {

    void shutdown();
}
