package dev.mclectric.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * All electrical nodes and links of one world. Not thread-safe: main thread only.
 */
public final class GridGraph {
    private final String world;
    private final Map<UUID, Node> nodes = new LinkedHashMap<>();
    private final Map<UUID, Link> links = new LinkedHashMap<>();
    private final Map<BlockKey, UUID> byKey = new HashMap<>();
    private final Map<UUID, List<Link>> adjacency = new HashMap<>();

    public GridGraph(String world) {
        this.world = world;
    }

    public String world() { return world; }

    // ---- nodes -------------------------------------------------------------------------

    public void addNode(Node node) {
        if (byKey.containsKey(node.key())) {
            throw new IllegalStateException("Block already holds a node: " + node.key());
        }
        nodes.put(node.id(), node);
        byKey.put(node.key(), node.id());
        adjacency.put(node.id(), new ArrayList<>());
    }

    /** Removes a node and every link touching it. @return the removed links. */
    public List<Link> removeNode(UUID id) {
        Node node = nodes.remove(id);
        if (node == null) return List.of();
        byKey.remove(node.key());
        List<Link> touching = new ArrayList<>(adjacency.getOrDefault(id, List.of()));
        for (Link l : touching) removeLink(l.id());
        adjacency.remove(id);
        return touching;
    }

    public Node node(UUID id) { return nodes.get(id); }

    public Optional<Node> nodeAt(BlockKey key) {
        UUID id = byKey.get(key);
        return id == null ? Optional.empty() : Optional.of(nodes.get(id));
    }

    public Collection<Node> nodes() { return Collections.unmodifiableCollection(nodes.values()); }

    // ---- links -------------------------------------------------------------------------

    public void addLink(Link link) {
        if (!nodes.containsKey(link.from()) || !nodes.containsKey(link.to())) {
            throw new IllegalArgumentException("Link endpoints must exist");
        }
        links.put(link.id(), link);
        adjacency.get(link.from()).add(link);
        adjacency.get(link.to()).add(link);
    }

    public Link removeLink(UUID linkId) {
        Link l = links.remove(linkId);
        if (l == null) return null;
        List<Link> a = adjacency.get(l.from());
        if (a != null) a.remove(l);
        List<Link> b = adjacency.get(l.to());
        if (b != null) b.remove(l);
        return l;
    }

    public Link link(UUID id) { return links.get(id); }

    public Collection<Link> links() { return Collections.unmodifiableCollection(links.values()); }

    /** All links touching the node (both directions). */
    public List<Link> linksOf(UUID node) {
        return Collections.unmodifiableList(adjacency.getOrDefault(node, List.of()));
    }

    /** Links feeding this node (it is the downstream end). */
    public List<Link> upstreamOf(UUID node) {
        List<Link> out = new ArrayList<>();
        for (Link l : adjacency.getOrDefault(node, List.of())) if (l.to().equals(node)) out.add(l);
        return out;
    }

    /** Links this node feeds (it is the upstream end). */
    public List<Link> downstreamOf(UUID node) {
        List<Link> out = new ArrayList<>();
        for (Link l : adjacency.getOrDefault(node, List.of())) if (l.from().equals(node)) out.add(l);
        return out;
    }

    public Optional<Link> linkBetween(UUID a, UUID b) {
        for (Link l : adjacency.getOrDefault(a, List.of())) {
            if (l.other(a).equals(b)) return Optional.of(l);
        }
        return Optional.empty();
    }

    // ---- persistence -------------------------------------------------------------------

    /** Plain data holder for (de)serialization. */
    public static final class Data {
        public List<Node> nodes = new ArrayList<>();
        public List<Link> links = new ArrayList<>();
    }

    public Data toData() {
        Data d = new Data();
        d.nodes.addAll(nodes.values());
        d.links.addAll(links.values());
        return d;
    }

    public static GridGraph fromData(String world, Data data) {
        GridGraph g = new GridGraph(world);
        if (data == null) return g;
        // Skip damaged entries (two nodes on one block, repeated ids, dangling or repeated links)
        // instead of failing: a failed load would start the world empty and the next save would
        // overwrite the whole grid.
        if (data.nodes != null) {
            for (Node n : data.nodes) {
                if (n == null || n.key() == null || n.id() == null || n.type() == null) continue;
                if ((n.type() == NodeType.GENERATOR && n.generator() == null)
                        || (n.type() == NodeType.TRANSFORMER && n.transformer() == null)
                        || (n.type() == NodeType.PANEL && n.panel() == null)) continue;
                if (g.nodes.containsKey(n.id()) || g.byKey.containsKey(n.key())) continue;
                g.addNode(n);
            }
        }
        if (data.links != null) {
            for (Link l : data.links) {
                if (l == null || l.id() == null || g.links.containsKey(l.id())) continue;
                if (g.nodes.containsKey(l.from()) && g.nodes.containsKey(l.to())) g.addLink(l);
            }
        }
        return g;
    }
}
