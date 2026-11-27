package dev.mclectric.generation;

import dev.mclectric.core.Node;
import dev.mclectric.core.generation.EnvironmentSample;
import org.bukkit.block.Block;

/** Reads world conditions at a generator block. Main thread; the chunk must be loaded. */
public interface EnvironmentSampler {

    EnvironmentSample sample(Block block, Node node);
}
