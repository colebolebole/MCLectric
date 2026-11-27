package dev.mclectric.core;

/** Immutable world block coordinate; the identity of a placed electrical component. */
public record BlockKey(String world, int x, int y, int z) {

    public double distance(BlockKey o) {
        double dx = x - o.x, dy = y - o.y, dz = z - o.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Override
    public String toString() {
        return world + ":" + x + "," + y + "," + z;
    }
}
