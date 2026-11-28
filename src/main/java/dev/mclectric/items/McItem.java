package dev.mclectric.items;

import dev.mclectric.core.Node;
import dev.mclectric.core.NodeType;
import dev.mclectric.core.generation.BatteryStorage;
import dev.mclectric.core.generation.FuelGenerator;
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
    // ---- generators: every type in tiers 1 (house-scale) .. 3 (power-plant scale) ----
    SOLAR_PANEL("solar_panel", "Solar Panel", Material.DAYLIGHT_DETECTOR, SolarGenerator.ID, 1),
    SOLAR_PANEL_2("solar_panel_2", "Solar Panel", Material.DAYLIGHT_DETECTOR, SolarGenerator.ID, 2),
    SOLAR_PANEL_3("solar_panel_3", "Solar Panel", Material.DAYLIGHT_DETECTOR, SolarGenerator.ID, 3),
    WIND_TURBINE("wind_turbine", "Wind Turbine", Material.LIGHTNING_ROD, WindGenerator.ID, 1),
    WIND_TURBINE_2("wind_turbine_2", "Wind Turbine", Material.LIGHTNING_ROD, WindGenerator.ID, 2),
    WIND_TURBINE_3("wind_turbine_3", "Wind Turbine", Material.LIGHTNING_ROD, WindGenerator.ID, 3),
    GAS_GENERATOR("gas_generator", "Gas Generator", Material.SMOKER, FuelGenerator.GAS, 1),
    GAS_GENERATOR_2("gas_generator_2", "Gas Generator", Material.SMOKER, FuelGenerator.GAS, 2),
    GAS_GENERATOR_3("gas_generator_3", "Gas Generator", Material.SMOKER, FuelGenerator.GAS, 3),
    OIL_GENERATOR("oil_generator", "Oil Generator", Material.BLAST_FURNACE, FuelGenerator.OIL, 1),
    OIL_GENERATOR_2("oil_generator_2", "Oil Generator", Material.BLAST_FURNACE, FuelGenerator.OIL, 2),
    OIL_GENERATOR_3("oil_generator_3", "Oil Generator", Material.BLAST_FURNACE, FuelGenerator.OIL, 3),
    COAL_GENERATOR("coal_generator", "Coal Generator", Material.FURNACE, FuelGenerator.COAL, 1),
    COAL_GENERATOR_2("coal_generator_2", "Coal Generator", Material.FURNACE, FuelGenerator.COAL, 2),
    COAL_GENERATOR_3("coal_generator_3", "Coal Generator", Material.FURNACE, FuelGenerator.COAL, 3),
    GRID_BATTERY("grid_battery", "Grid Battery", Material.LODESTONE, BatteryStorage.ID, 1),
    GRID_BATTERY_2("grid_battery_2", "Grid Battery", Material.LODESTONE, BatteryStorage.ID, 2),
    GRID_BATTERY_3("grid_battery_3", "Grid Battery", Material.LODESTONE, BatteryStorage.ID, 3),
    // ---- power plant ----
    GENERATING_STATION("generating_station", "Generating Station", Material.CHISELED_POLISHED_BLACKSTONE, NodeType.STATION, 0, 0),
    // ---- backup ----
    BATTERY_CHARGER("battery_charger", "Battery Charger", Material.WAXED_CUT_COPPER, NodeType.CHARGER, 240, 0),
    TRANSFER_SWITCH("transfer_switch", "Automatic Transfer Switch", Material.DARK_OAK_SIGN, NodeType.TRANSFER_SWITCH, 240, 0),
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
    // ---- fuel ----
    GAS_CAN("gas_can", "Gas Can", Material.BLAZE_POWDER, null, 0, 0),
    OIL_BARREL("oil_barrel", "Oil Barrel", Material.INK_SAC, null, 0, 0),
    // ---- junk ----
    BURNT_COMPONENT("burnt_component", "Burnt Component", Material.CHARCOAL, null, 0, 0);

    private final String id;
    private final String displayName;
    private final Material defaultMaterial;
    private final NodeType nodeType;
    private final double volts;
    private final int amps;
    /** Generator type id for generator items, else null. */
    private final String genType;
    /** Generator tier 1..3, 0 for non-generators. */
    private final int tier;

    McItem(String id, String displayName, Material defaultMaterial, NodeType nodeType, double volts, int amps) {
        this.id = id;
        this.displayName = displayName;
        this.defaultMaterial = defaultMaterial;
        this.nodeType = nodeType;
        this.volts = volts;
        this.amps = amps;
        this.genType = null;
        this.tier = 0;
    }

    /** A generator item of a given type and tier. */
    McItem(String id, String baseName, Material defaultMaterial, String genType, int tier) {
        this.id = id;
        this.displayName = baseName + " (Tier " + tier + ")";
        this.defaultMaterial = defaultMaterial;
        this.nodeType = NodeType.GENERATOR;
        this.volts = 0;
        this.amps = 0;
        this.genType = genType;
        this.tier = tier;
    }

    /** Stable id stored in item PDC and used in config/commands, e.g. {@code "panel_120"}. */
    public String id() { return id; }
    public String displayName() { return displayName; }
    /** Generator tier 1..3, or 0 for anything that isn't a generator. */
    public int tier() { return tier; }
    public boolean isGenerator() { return genType != null; }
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
            case GENERATOR -> generatorItem(node.generator().typeId(), node.generator().tier());
            case TRANSFER_SWITCH -> TRANSFER_SWITCH;
            case CHARGER -> BATTERY_CHARGER;
            case STATION -> GENERATING_STATION;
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

    /** Generator type id for generator items (null otherwise). */
    public String generatorTypeId() {
        return genType;
    }

    /** Generator items that burn fuel. */
    public boolean isFuelGenerator() {
        return FuelGenerator.is(genType);
    }

    /** The generator item for a type and tier (falls back to Tier 1 solar for unknown types). */
    public static McItem generatorItem(String typeId, int tier) {
        McItem tier1 = null;
        for (McItem m : values()) {
            if (m.genType == null || !m.genType.equals(typeId)) continue;
            if (m.tier == tier) return m;
            if (m.tier == 1) tier1 = m;
        }
        return tier1 != null ? tier1 : SOLAR_PANEL;
    }

    /** The same generator one tier up, or empty at Tier 3 / for non-generators. */
    public Optional<McItem> nextTier() {
        if (genType == null || tier >= 3) return Optional.empty();
        return Optional.of(generatorItem(genType, tier + 1));
    }
}
