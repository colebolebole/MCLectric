package dev.mclectric.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Immutable-by-convention output of one {@link Simulator#solve} call. */
public final class SimulationResult {
    public static final SimulationResult EMPTY = new SimulationResult(Map.of(), Map.of(), List.of(), 0, 0);

    private final Map<UUID, NodeReport> nodes;
    private final Map<UUID, LinkReport> links;
    private final List<SimEvent> events;
    private final double totalSupplyWatts;
    private final double totalDemandWatts;

    public SimulationResult(Map<UUID, NodeReport> nodes, Map<UUID, LinkReport> links, List<SimEvent> events,
                            double totalSupplyWatts, double totalDemandWatts) {
        this.nodes = Collections.unmodifiableMap(new HashMap<>(nodes));
        this.links = Collections.unmodifiableMap(new HashMap<>(links));
        this.events = List.copyOf(events);
        this.totalSupplyWatts = totalSupplyWatts;
        this.totalDemandWatts = totalDemandWatts;
    }

    /** @return the node's report; never null (an empty UNPOWERED report if the node is unknown). */
    public NodeReport node(UUID id) {
        NodeReport r = nodes.get(id);
        return r != null ? r : new NodeReport();
    }

    /** @return the link's report; never null. */
    public LinkReport link(UUID id) {
        LinkReport r = links.get(id);
        return r != null ? r : new LinkReport();
    }

    public Map<UUID, NodeReport> nodes() { return nodes; }
    public List<SimEvent> events() { return events; }
    public double totalSupplyWatts() { return totalSupplyWatts; }
    public double totalDemandWatts() { return totalDemandWatts; }
}
