package dev.mclectric.items;

import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.generation.SolarGenerator;
import dev.mclectric.core.generation.WindGenerator;
import org.bukkit.Material;

import java.util.Locale;
import java.util.Optional;

/**
 * Every custom item in the plugin. Items whose {@link #nodeType()} is non-null are placeable
 * electrical components; the rest (breakers, cables, tool, burnt junk) must never be placed as blocks.
 */
public enum McItem {
    // ---- generation ----
    SOLAR_PANEL("solar_panel", "Solar Panel", Material.DAYLIGHT_DETECTOR, NodeType.GENERATOR, 0, 0),
    WIND_TURBINE("wind_turbine", "Wind Turbine", Material.LIGHTNING_ROD, NodeType.GENERATOR, 0, 0),
    // ---- transmission ----
    UTILITY_POLE("utility_pole", "Utility Pole Insulator", Material.END_ROD, NodeType.POLE, 0, 0),
    TRANSFORMER_STEP_UP("transformer_step_up", "Step-Up Transformer (230V → 7.2kV)", Material.IRON_BLOCK, NodeType.TRANSFORMER, 230, 0),
    TRANSFORMER_STEP_DOWN_120("transformer_step_down_120", "Step-Down Transformer (7.2kV → 120V)", Material.IRON_BLOCK, NodeType.TRANSFORMER, 7200, 0),
    TRANSFORMER_STEP_DOWN_230("transformer_step_down_230", "Step-Down Transformer (7.2kV → 230V)", Material.IRON_BLOCK, NodeType.TRANSFORMER, 7200, 0),
    TRANSFORMER_TRANSMISSION_UP("transformer_transmission_up", "Transmission Step-Up (230V → 138kV)", Material.IRON_BLOCK, NodeType.TRANSFORMER, 230, 0),
    TRANSFORMER_SUBSTATION("transformer_substation", "Substation Transformer (138kV → 7.2kV)", Material.IRON_BLOCK, NodeType.TRANSFORMER, 138000, 0),
    // ---- distribution ----
    PANEL_120("panel_120", "Electrical Panel (120V)", Material.PALE_OAK_SIGN, NodeType.PANEL, 120, 0),
    PANEL_230("panel_230", "Electrical Panel (230V)", Material.PALE_OAK_SIGN, NodeType.PANEL, 230, 0),
    SWITCH_120("switch_120", "Light Switch (120V)", Material.LEVER, NodeType.SWITCH, 120, 0),
    SWITCH_230("switch_230", "Light Switch (230V)", Material.LEVER, NodeType.SWITCH, 230, 0),
    LAMP_120("lamp_120", "Redstone Lamp (120V)", Material.REDSTONE_LAMP, NodeType.LIGHT, 120, 0),
    LAMP_230("lamp_230", "Redstone Lamp (230V)", Material.REDSTONE_LAMP, NodeType.LIGHT, 230, 0),
    // ---- breakers (installed in panel GUI, never placed) ----
    BREAKER_15("breaker_15", "15A Circuit Breaker", Material.STONE_BUTTON, null, 0, 15),
    BREAKER_20("breaker_20", "20A Circuit Breaker", Material.STONE_BUTTON, null, 0, 20),
    BREAKER_30("breaker_30", "30A Circuit Breaker", Material.STONE_BUTTON, null, 0, 30),
    BREAKER_40("breaker_40", "40A Circuit Breaker", Material.STONE_BUTTON, null, 0, 40),
    BREAKER_50("breaker_50", "50A Circuit Breaker", Material.STONE_BUTTON, null, 0, 50),
    MAIN_BREAKER_100("main_breaker_100", "100A Main Breaker", Material.POLISHED_BLACKSTONE_BUTTON, null, 0, 100),
    MAIN_BREAKER_200("main_breaker_200", "200A Main Breaker", Material.POLISHED_BLACKSTONE_BUTTON, null, 0, 200),
    // ---- wiring ----
    CABLE_OVERHEAD("cable_overhead", "Overhead Cable", Material.STRING, null, 0, 0),
    CABLE_UNDERGROUND("cable_underground", "Underground Cable", Material.COPPER_INGOT, null, 0, 0),
    CABLE_HIGH_VOLTAGE("cable_high_voltage", "High-Voltage Cable", Material.IRON_NUGGET, null, 0, 0),
    LINKING_TOOL("linking_tool", "Lineman's Linking Tool", Material.BLAZE_ROD, null, 0, 0),
    // ---- junk ----
    BURNT_COMPONENT("burnt_component", "Burnt Component", Material.CHARCOAL, null, 0, 0);

    private final String id;
    private final String displayName;
    private final Material defaultMaterial;
    private final NodeType nodeType;
    private final double volts;
    private final int amps;

    McItem(String id, String displayName, Material defaultMaterial, NodeType nodeType, double volts, int amps) {
        this.id = id;
        this.displayName = displayName;
        this.defaultMaterial = defaultMaterial;
        this.nodeType = nodeType;
        this.volts = volts;
        this.amps = amps;
    }

    /** Stable id stored in item PDC and used in config/commands, e.g. {@code "panel_120"}. */
    public String id() { return id; }
    public String displayName() { return displayName; }
    /** Default block/item material; may be overridden in config ({@code items.<id>.material}). */
    public Material defaultMaterial() { return defaultMaterial; }
    /** Node type created when placed, or null if this item is not placeable. */
    public NodeType nodeType() { return nodeType; }
    public boolean placeable() { return nodeType != null; }
    /** Rated voltage for panels/switches/lamps, primary tap for transformers, 0 otherwise. */
    public double volts() { return volts; }
    /** Breaker rating (A), 0 for non-breakers. */
    public int amps() { return amps; }
    public boolean isBreaker() { return amps > 0 && !isMainBreaker(); }
    public boolean isMainBreaker() { return this == MAIN_BREAKER_100 || this == MAIN_BREAKER_200; }

    public static Optional<McItem> byId(String id) {
        if (id == null) return Optional.empty();
        String norm = id.toLowerCase(Locale.ROOT);
        for (McItem m : values()) if (m.id.equals(norm)) return Optional.of(m);
        return Optional.empty();
    }

    /** Breaker item matching a rating (branch or main), if one exists. */
    public static Optional<McItem> breakerFor(int amps, boolean main) {
        for (McItem m : values()) {
            if (m.amps == amps && m.isMainBreaker() == main && m.amps > 0) return Optional.of(m);
        }
        return Optional.empty();
    }

    /** The item a placed node drops when broken (its current configuration). */
    public static McItem forNode(Node node) {
        return switch (node.type()) {
            case GENERATOR -> WindGenerator.ID.equals(node.generator().typeId()) ? WIND_TURBINE : SOLAR_PANEL;
            case POLE -> UTILITY_POLE;
            case TRANSFORMER -> {
                var t = node.transformer();
                if (t.secondaryVoltage() >= 69000) yield TRANSFORMER_TRANSMISSION_UP;
                if (t.primaryVoltage() >= 69000) yield TRANSFORMER_SUBSTATION;
                if (t.isStepUp()) yield TRANSFORMER_STEP_UP;
                yield t.secondaryVoltage() <= 120 ? TRANSFORMER_STEP_DOWN_120 : TRANSFORMER_STEP_DOWN_230;
            }
            case PANEL -> node.ratedVoltage() <= 120 ? PANEL_120 : PANEL_230;
            case SWITCH -> node.ratedVoltage() <= 120 ? SWITCH_120 : SWITCH_230;
            case LIGHT -> node.ratedVoltage() <= 120 ? LAMP_120 : LAMP_230;
        };
    }

    /** The cable item for a cable type. */
    public static McItem cableFor(dev.mclectric.core.CableType type) {
        return switch (type) {
            case OVERHEAD -> CABLE_OVERHEAD;
            case UNDERGROUND -> CABLE_UNDERGROUND;
            case HIGH_VOLTAGE -> CABLE_HIGH_VOLTAGE;
        };
    }

    /** The cable type a cable item lays, or null for non-cable items. */
    public dev.mclectric.core.CableType cableType() {
        return switch (this) {
            case CABLE_OVERHEAD -> dev.mclectric.core.CableType.OVERHEAD;
            case CABLE_UNDERGROUND -> dev.mclectric.core.CableType.UNDERGROUND;
            case CABLE_HIGH_VOLTAGE -> dev.mclectric.core.CableType.HIGH_VOLTAGE;
            default -> null;
        };
    }

    /** Generator type id for generator items. */
    public String generatorTypeId() {
        return this == WIND_TURBINE ? WindGenerator.ID : SolarGenerator.ID;
    }
}
