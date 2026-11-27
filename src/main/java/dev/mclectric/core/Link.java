package dev.mclectric.core;

import java.util.UUID;

/**
 * A cable between two nodes. Direction matters: {@code from} is upstream (closer to generation),
 * {@code to} is downstream. {@code circuit} is the panel slot index when {@code from} is a panel,
 * otherwise {@code -1}.
 */
public record Link(UUID id, UUID from, UUID to, int circuit, CableType cable, double length) {

    public static Link create(Node from, Node to, int circuit, CableType cable) {
        return new Link(UUID.randomUUID(), from.id(), to.id(), circuit, cable, from.key().distance(to.key()));
    }

    public UUID other(UUID node) {
        return node.equals(from) ? to : from;
    }

    public boolean touches(UUID node) {
        return from.equals(node) || to.equals(node);
    }
}
