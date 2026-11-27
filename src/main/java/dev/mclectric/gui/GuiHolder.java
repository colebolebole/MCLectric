package dev.mclectric.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Base holder for every MCLectric inventory. Identify our views with
 * {@code view.getTopInventory().getHolder() instanceof GuiHolder}.
 */
abstract class GuiHolder implements InventoryHolder {

    enum Kind { PANEL, TRANSFORMER, GENERATOR, CIRCUIT_SELECT }

    private final String world;
    private final UUID nodeId;
    private Inventory inventory;

    private GuiHolder(String world, UUID nodeId) {
        this.world = world;
        this.nodeId = nodeId;
    }

    String world() { return world; }
    UUID nodeId() { return nodeId; }
    abstract Kind kind();

    /** Called once right after {@code Bukkit.createInventory(this, ...)}. */
    void bind(Inventory inv) { this.inventory = inv; }

    @Override
    public Inventory getInventory() { return inventory; }

    static final class Panel extends GuiHolder {
        Panel(String world, UUID nodeId) { super(world, nodeId); }
        @Override Kind kind() { return Kind.PANEL; }
    }

    static final class Transformer extends GuiHolder {
        Transformer(String world, UUID nodeId) { super(world, nodeId); }
        @Override Kind kind() { return Kind.TRANSFORMER; }
    }

    static final class Generator extends GuiHolder {
        Generator(String world, UUID nodeId) { super(world, nodeId); }
        @Override Kind kind() { return Kind.GENERATOR; }
    }

    static final class CircuitSelect extends GuiHolder {
        private final IntConsumer onSelect;

        CircuitSelect(String world, UUID nodeId, IntConsumer onSelect) {
            super(world, nodeId);
            this.onSelect = onSelect;
        }

        @Override Kind kind() { return Kind.CIRCUIT_SELECT; }
        IntConsumer onSelect() { return onSelect; }
    }
}
