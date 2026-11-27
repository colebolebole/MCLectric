package dev.mclectric.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Immutable-by-convention output of one {@link Simulator#solve} call. */
public final class SimulationResult {
    public static final SimulationResult EMPTY = new SimulationResult(Map.of(), Map.of(), List.of(), 0, 0);

    private final Map<UUID, NodeReport> nodes;
    private final Map<UUID, LinkReport> links;
    private final List<SimEvent> events;
    private final double totalSupplyWatts;
    private final double totalDemandWatts;
    private final Set<UUID> startRequests;
    private final boolean resolveSoon;

    public SimulationResult(Map<UUID, NodeReport> nodes, Map<UUID, LinkReport> links, List<SimEvent> events,
                            double totalSupplyWatts, double totalDemandWatts) {
        this(nodes, links, events, totalSupplyWatts, totalDemandWatts, Set.of(), false);
    }

    public SimulationResult(Map<UUID, NodeReport> nodes, Map<UUID, LinkReport> links, List<SimEvent> events,
                            double totalSupplyWatts, double totalDemandWatts, Set<UUID> startRequests,
                            boolean resolveSoon) {
        this.nodes = Collections.unmodifiableMap(new HashMap<>(nodes));
        this.links = Collections.unmodifiableMap(new HashMap<>(links));
        this.events = List.copyOf(events);
        this.totalSupplyWatts = totalSupplyWatts;
        this.totalDemandWatts = totalDemandWatts;
        this.startRequests = Set.copyOf(startRequests);
        this.resolveSoon = resolveSoon;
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

    /** Generators a transfer switch wants running (its utility input is dead). */
    public Set<UUID> startRequests() { return startRequests; }

    /** True when the solve changed switching state and should be re-run on the next tick. */
    public boolean resolveSoon() { return resolveSoon; }
}
