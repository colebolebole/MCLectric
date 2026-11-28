package dev.mclectric.core;

import java.util.Objects;
import java.util.UUID;

/**
 * A placed electrical component. Type-specific state lives in the matching nullable field
 * ({@link #generator()}, {@link #transformer()}, {@link #panel()}); switches use
 * {@link #switchOn()} and lights use {@link #watts()}.
 *
 * <p>All mutation happens on the server main thread.
 */
public final class Node {
    private UUID id;
    private NodeType type;
    private BlockKey key;
    /** Voltage the component is designed for. Exceeding it by the tolerance burns it out. 0 = unrated. */
    private double ratedVoltage;
    private boolean burnt;

    private GeneratorState generator;
    private TransformerState transformer;
    private PanelState panel;
    private boolean switchOn = true;
    private double watts;
    /** Which way the device's front faces (a compass name such as "NORTH"); null = default. */
    private String facing;
    /** Transfer switches: currently connected to the BACKUP input instead of MAIN. */
    private boolean onBackup;

    private Node() { }

    private Node(NodeType type, BlockKey key, double ratedVoltage) {
        this.id = UUID.randomUUID();
        this.type = Objects.requireNonNull(type);
        this.key = Objects.requireNonNull(key);
        this.ratedVoltage = ratedVoltage;
    }

    // ---- factories ---------------------------------------------------------------------

    public static Node generator(BlockKey key, String generatorTypeId, double outputVoltage) {
        Node n = new Node(NodeType.GENERATOR, key, outputVoltage);
        n.generator = new GeneratorState(generatorTypeId, outputVoltage);
        return n;
    }

    public static Node station(BlockKey key) {
        return new Node(NodeType.STATION, key, 0);
    }

    public static Node pole(BlockKey key) {
        return new Node(NodeType.POLE, key, 0);
    }

    public static Node transformer(BlockKey key, double primaryV, double secondaryV, double kva) {
        Node n = new Node(NodeType.TRANSFORMER, key, primaryV);
        n.transformer = new TransformerState(primaryV, secondaryV, kva);
        return n;
    }

    public static Node charger(BlockKey key, double ratedVoltage) {
        return new Node(NodeType.CHARGER, key, ratedVoltage);
    }

    public static Node transferSwitch(BlockKey key, double ratedVoltage) {
        return new Node(NodeType.TRANSFER_SWITCH, key, ratedVoltage);
    }

    public static Node panel(BlockKey key, double ratedVoltage, int slots) {
        Node n = new Node(NodeType.PANEL, key, ratedVoltage);
        n.panel = new PanelState(slots);
        return n;
    }

    public static Node lightSwitch(BlockKey key, double ratedVoltage) {
        Node n = new Node(NodeType.SWITCH, key, ratedVoltage);
        n.switchOn = false;
        return n;
    }

    public static Node light(BlockKey key, double ratedVoltage, double watts) {
        Node n = new Node(NodeType.LIGHT, key, ratedVoltage);
        n.watts = watts;
        return n;
    }

    // ---- accessors ---------------------------------------------------------------------

    public UUID id() { return id; }
    public NodeType type() { return type; }
    public BlockKey key() { return key; }

    /** Rated voltage. For transformers this is the primary tap; for generators the output voltage. */
    public double ratedVoltage() {
        if (transformer != null) return transformer.primaryVoltage();
        if (generator != null) return generator.outputVoltage();
        return ratedVoltage;
    }

    public void setRatedVoltage(double v) { this.ratedVoltage = v; }
    public boolean burnt() { return burnt; }
    public void setBurnt(boolean burnt) { this.burnt = burnt; }
    public GeneratorState generator() { return generator; }
    public TransformerState transformer() { return transformer; }
    public PanelState panel() { return panel; }
    public boolean switchOn() { return switchOn; }
    public void setSwitchOn(boolean on) { this.switchOn = on; }
    public double watts() { return watts; }
    public void setWatts(double watts) { this.watts = watts; }
    public boolean onBackup() { return onBackup; }
    public void setOnBackup(boolean onBackup) { this.onBackup = onBackup; }
    public String facing() { return facing; }
    public void setFacing(String facing) { this.facing = facing; }

    @Override
    public boolean equals(Object o) {
        return o instanceof Node n && n.id.equals(id);
    }

    @Override
    public int hashCode() { return id.hashCode(); }

    @Override
    public String toString() {
        return type + "@" + key + (burnt ? "[BURNT]" : "");
    }
}
