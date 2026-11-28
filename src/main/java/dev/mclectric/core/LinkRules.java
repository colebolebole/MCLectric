package dev.mclectric.core;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Which connections are legal, enforcing Grid -> Transformer -> Panel -> Circuit -> Switch -> Light.
 * Poles may appear anywhere on either side of a transformer. A transfer switch sits between the
 * service (main input) / a generator (backup input) and a panel.
 */
public final class LinkRules {

    private static final Map<NodeType, Set<NodeType>> ALLOWED = new EnumMap<>(NodeType.class);

    static {
        // Generators reach the grid only through a station; a single house unit may still feed a
        // transfer switch's backup input or a charger directly.
        ALLOWED.put(NodeType.GENERATOR, EnumSet.of(NodeType.STATION, NodeType.TRANSFER_SWITCH, NodeType.CHARGER));
        ALLOWED.put(NodeType.STATION, EnumSet.of(NodeType.POLE, NodeType.TRANSFORMER, NodeType.TRANSFER_SWITCH,
                NodeType.CHARGER));
        ALLOWED.put(NodeType.POLE, EnumSet.of(NodeType.POLE, NodeType.TRANSFORMER, NodeType.TRANSFER_SWITCH,
                NodeType.CHARGER, NodeType.PANEL));
        ALLOWED.put(NodeType.TRANSFORMER, EnumSet.of(NodeType.POLE, NodeType.TRANSFORMER, NodeType.TRANSFER_SWITCH,
                NodeType.CHARGER, NodeType.PANEL));
        ALLOWED.put(NodeType.TRANSFER_SWITCH, EnumSet.of(NodeType.PANEL));
        // A charger feeds batteries (generator nodes of type "battery"), checked in validate().
        ALLOWED.put(NodeType.CHARGER, EnumSet.of(NodeType.GENERATOR));
        ALLOWED.put(NodeType.PANEL, EnumSet.of(NodeType.SWITCH, NodeType.LIGHT));
        ALLOWED.put(NodeType.SWITCH, EnumSet.of(NodeType.LIGHT));
        ALLOWED.put(NodeType.LIGHT, EnumSet.noneOf(NodeType.class));
    }

    /**
     * Node types that may only have a single upstream feed. (Transformers may take several: all
     * feeds join the same primary bus, e.g. a row of solar panels into one step-up.)
     */
    private static final Set<NodeType> SINGLE_FEED =
            EnumSet.of(NodeType.PANEL, NodeType.SWITCH, NodeType.LIGHT);

    private LinkRules() { }

    public static boolean pairAllowed(NodeType upstream, NodeType downstream) {
        return ALLOWED.getOrDefault(upstream, Set.of()).contains(downstream);
    }

    /** Which transfer-switch input a feed from {@code up} lands on: generators are the backup. */
    public static int transferInputFor(Node up) {
        return up.type() == NodeType.GENERATOR || up.type() == NodeType.STATION
                ? NodeType.INPUT_BACKUP : NodeType.INPUT_MAIN;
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
            if (up.type() == NodeType.GENERATOR && (down.type() == NodeType.POLE || down.type() == NodeType.TRANSFORMER)) {
                return "Generators export through a Generating Station - link the generator to a station, "
                        + "then the station to the grid.";
            }
            return "A " + pretty(up.type()) + " cannot feed a " + pretty(down.type()) + ".";
        }
        if (graph.linkBetween(up.id(), down.id()).isPresent()) return "These are already connected.";
        if (down.type() == NodeType.GENERATOR
                && !dev.mclectric.core.generation.BatteryStorage.is(down)) {
            return "A charger can only charge a Grid Battery.";
        }
        if (up.type() == NodeType.PANEL) {
            PanelState p = up.panel();
            if (circuit < 0 || circuit >= p.slotCount()) return "Select a circuit in the panel first.";
            if (p.circuit(circuit) == null) return "Install a breaker in " + p.circuitName(circuit) + " first.";
        }
        if (down.type() == NodeType.TRANSFER_SWITCH) {
            int input = transferInputFor(up);
            for (Link l : graph.upstreamOf(down.id())) {
                if (l.circuit() == input) {
                    return "That transfer switch's " + (input == NodeType.INPUT_BACKUP ? "generator (backup)" : "main")
                            + " input is already connected.";
                }
            }
        }
        if (SINGLE_FEED.contains(down.type()) && !graph.upstreamOf(down.id()).isEmpty()) {
            return "That " + pretty(down.type()) + " is already fed from another source.";
        }
        return null;
    }

    public static String pretty(NodeType t) {
        return switch (t) {
            case GENERATOR -> "generator";
            case STATION -> "generating station";
            case POLE -> "pole";
            case TRANSFORMER -> "transformer";
            case TRANSFER_SWITCH -> "transfer switch";
            case CHARGER -> "battery charger";
            case PANEL -> "panel";
            case SWITCH -> "switch";
            case LIGHT -> "light";
        };
    }
}
