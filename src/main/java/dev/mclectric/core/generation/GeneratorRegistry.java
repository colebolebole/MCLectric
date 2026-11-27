package dev.mclectric.core.generation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Registry of available {@link GeneratorType}s, keyed by id. */
public final class GeneratorRegistry {
    private final Map<String, GeneratorType> types = new LinkedHashMap<>();

    public void register(GeneratorType type) {
        types.put(type.id(), type);
    }

    /** @return the type or null if unknown (e.g. a removed add-on). */
    public GeneratorType get(String id) {
        return id == null ? null : types.get(id);
    }

    public Collection<GeneratorType> all() {
        return Collections.unmodifiableCollection(types.values());
    }
}
