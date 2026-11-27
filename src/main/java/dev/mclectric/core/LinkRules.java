package dev.mclectric.core;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Which connections are legal, enforcing Grid -> Transformer -> Panel -> Circuit -> Switch -> Light.
 * Poles may appear anywhere on either side of a transformer.
 */
public final class LinkRules {

    private static final Map<NodeType, Set<NodeType>> ALLOWED = new EnumMap<>(NodeType.class);

    static {
        ALLOWED.put(NodeType.GENERATOR, EnumSet.of(NodeType.POLE, NodeType.TRANSFORMER));
        ALLOWED.put(NodeType.POLE, EnumSet.of(NodeType.POLE, NodeType.TRANSFORMER, NodeType.PANEL));
        ALLOWED.put(NodeType.TRANSFORMER, EnumSet.of(NodeType.POLE, NodeType.TRANSFORMER, NodeType.PANEL));
        ALLOWED.put(NodeType.PANEL, EnumSet.of(NodeType.SWITCH, NodeType.LIGHT));
        ALLOWED.put(NodeType.SWITCH, EnumSet.of(NodeType.LIGHT));
        ALLOWED.put(NodeType.LIGHT, EnumSet.noneOf(NodeType.class));
    }

    /** Node types that may only have a single upstream feed. */
    private static final Set<NodeType> SINGLE_FEED =
            EnumSet.of(NodeType.TRANSFORMER, NodeType.PANEL, NodeType.SWITCH, NodeType.LIGHT);

    private LinkRules() { }

    public static boolean pairAllowed(NodeType upstream, NodeType downstream) {
        return ALLOWED.getOrDefault(upstream, Set.of()).contains(downstream);
    }

    /**
     * Validates a proposed link {@code up -> down}.
     *
     * @param circuit panel slot index when {@code up} is a panel, otherwise ignored
     * @return {@code null} when valid, otherwise a player-facing reason
     */
    public static String validate(GridGraph graph, Node up, Node down, int circuit) {
        if (up.id().equals(down.id())) return "Cannot connect a component to itself.";
        if (!pairAllowed(up.type(), down.type())) {
            return "A " + pretty(up.type()) + " cannot feed a " + pretty(down.type()) + ".";
        }
        if (graph.linkBetween(up.id(), down.id()).isPresent()) return "These are already connected.";
        if (up.type() == NodeType.PANEL) {
            PanelState p = up.panel();
            if (circuit < 0 || circuit >= p.slotCount()) return "Select a circuit in the panel first.";
            if (p.circuit(circuit) == null) return "Install a breaker in circuit " + (circuit + 1) + " first.";
        }
        if (SINGLE_FEED.contains(down.type()) && !graph.upstreamOf(down.id()).isEmpty()) {
            return "That " + pretty(down.type()) + " is already fed from another source.";
        }
        return null;
    }

    public static String pretty(NodeType t) {
        return switch (t) {
            case GENERATOR -> "generator";
            case POLE -> "pole";
            case TRANSFORMER -> "transformer";
            case PANEL -> "panel";
            case SWITCH -> "switch";
            case LIGHT -> "light";
        };
    }
}
