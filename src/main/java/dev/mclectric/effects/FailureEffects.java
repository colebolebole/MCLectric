package dev.mclectric.effects;

import dev.mclectric.core.Node;
import dev.mclectric.core.SimEvent;
import org.bukkit.Location;

/** World feedback (particles, sounds, nearby chat) for simulation events. Main thread only. */
public interface FailureEffects {

    /**
     * Plays effects for an event. BURN: sparks + smoke + extinguish/blast sound and a message to
     * players within 16 blocks. TRIP: click sound + small spark. OVERHEAT: smoke + lava-pop sound.
     *
     * @param node the node the event refers to (for breaker events: the panel)
     * @param loc  centre of that node's block
     */
    void play(SimEvent event, Node node, Location loc);

    /** Small cosmetic spark (used e.g. when a link is made or cut). */
    void spark(Location loc);
}
