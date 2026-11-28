package dev.mclectric.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.mclectric.core.GridGraph;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Persists each world's grid as {@code networks/<world>.json}. Serialization to a string must
 * happen on the main thread ({@link #serialize}); the file write may run async ({@link #write}).
 */
public final class NetworkStore {
    private final Path dir;
    private final Logger log;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    /** Snapshots are numbered when taken; a write never replaces a file with an older snapshot. */
    private final java.util.concurrent.atomic.AtomicLong nextSeq = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.Map<String, Long> written = new java.util.HashMap<>();

    /** A serialized grid and the order it was taken in. */
    public record Snapshot(String json, long seq) { }

    public NetworkStore(Path dir, Logger log) {
        this.dir = dir;
        this.log = log;
    }

    private Path file(String world) {
        return dir.resolve(world.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
    }

    public GridGraph load(String world) {
        Path f = file(world);
        if (!Files.exists(f)) return new GridGraph(world);
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            return GridGraph.fromData(world, gson.fromJson(r, GridGraph.Data.class));
        } catch (Exception e) {
            log.log(Level.SEVERE, "Failed to load grid for world " + world + "; backing it up and starting empty", e);
            try {
                Files.copy(f, f.resolveSibling(f.getFileName() + ".corrupt-" + System.currentTimeMillis()));
            } catch (IOException ignored) {
                // best effort
            }
            return new GridGraph(world);
        }
    }

    /** Main thread: snapshot the graph to JSON. */
    public Snapshot serialize(GridGraph graph) {
        return new Snapshot(gson.toJson(graph.toData()), nextSeq.incrementAndGet());
    }

    /**
     * Any thread: atomically write a snapshot produced by {@link #serialize}. A background save that
     * runs late (for example after the shutdown save) is skipped rather than writing older data.
     */
    public synchronized void write(String world, Snapshot snap) {
        Long last = written.get(world);
        if (last != null && last >= snap.seq()) return;
        String json = snap.json();
        try {
            Files.createDirectories(dir);
            Path f = file(world);
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            written.put(world, snap.seq());
        } catch (IOException e) {
            log.log(Level.SEVERE, "Failed to save grid for world " + world, e);
        }
    }
}
