package dev.mclectric.command;

import dev.mclectric.items.McItem;
import org.bukkit.Material;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Ready-made bundles for every kind of grid, each with step-by-step build instructions.
 * {@code /mcl kit <name>} hands out the items; {@code /mcl guide <name>} prints the steps.
 */
public enum Kits {
    STARTER("starter", "A complete small grid: solar + wind powering one house",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.SOLAR_PANEL, 4), e(McItem.WIND_TURBINE, 1),
                    e(McItem.GENERATING_STATION, 1), e(McItem.TRANSFORMER_STEP_UP, 1), e(McItem.UTILITY_POLE, 8), e(McItem.TRANSFORMER_STEP_DOWN_120, 1),
                    e(McItem.PANEL_120, 1), e(McItem.MAIN_BREAKER_100, 1), e(McItem.BREAKER_15, 2),
                    e(McItem.SWITCH_120, 1), e(McItem.LAMP_120, 6), e(McItem.CABLE_OVERHEAD, 48)),
            List.of("Place the solar panels in the open (clear sky above) and the wind turbine up high.",
                    "Place the Generating Station beside them and link each generator -> station "
                            + "(linking tool: right-click the generator, then the station).",
                    "Place the Step-Up Transformer next to the station and link station -> step-up.",
                    "Put fence posts with a Utility Pole Insulator on top toward your house, up to 32 blocks apart. "
                            + "Link step-up -> pole -> pole ...",
                    "Place the Step-Down (120V) transformer near the house and link the last pole -> step-down.",
                    "Place the Electrical Panel (a sign) inside the house and link step-down -> panel.",
                    "Right-click the panel: put the 100A main breaker in the top slot and 15A breakers in circuits.",
                    "Link panel -> light switch (pick Circuit 1), then switch -> each lamp.",
                    "Right-click the switch. Lights on! Use the tool's INSPECT mode (sneak+left-click) to read any part.")),
    HOME("home", "Wire a house to an existing 7.2 kV neighbourhood line",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.TRANSFORMER_STEP_DOWN_120, 1), e(McItem.UTILITY_POLE, 2),
                    e(McItem.PANEL_120, 1), e(McItem.MAIN_BREAKER_100, 1), e(McItem.BREAKER_15, 3), e(McItem.BREAKER_20, 1),
                    e(McItem.SWITCH_120, 3), e(McItem.LAMP_120, 12), e(McItem.CABLE_OVERHEAD, 24)),
            List.of("Place the Step-Down (7.2kV -> 120V) transformer on a pole near the house.",
                    "Link the nearest live neighbourhood pole -> step-down.",
                    "Place the panel (sign) inside and link step-down -> panel (the line goes through the wall).",
                    "Right-click the panel: main breaker in the top slot, breakers in the circuit slots.",
                    "Link panel -> each switch (pick a circuit for each), then switch -> lamps. "
                            + "A lamp can also go straight on a circuit to be always on.")),
    SOLAR("solar", "Solar farm with a battery to keep the lights on at night",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.SOLAR_PANEL, 8), e(McItem.GRID_BATTERY_2, 1),
                    e(McItem.GENERATING_STATION, 1), e(McItem.UTILITY_POLE, 2), e(McItem.TRANSFORMER_STEP_UP, 1), e(McItem.CABLE_OVERHEAD, 24)),
            List.of("Place the solar panels in full sun and the Generating Station in the middle of them.",
                    "Link every solar panel -> the station, and the Grid Battery -> the station.",
                    "Place the Step-Up (230V -> 7.2kV) and link station -> step-up, then step-up -> your grid.",
                    "By day the panels power the grid and charge the battery; at night the battery takes over.",
                    "Right-click the battery to see its charge or switch it to CHARGE (hold a reserve).")),
    WIND("wind", "Wind farm on high ground",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.WIND_TURBINE, 4), e(McItem.GENERATING_STATION, 1), e(McItem.UTILITY_POLE, 4),
                    e(McItem.TRANSFORMER_STEP_UP, 1), e(McItem.CABLE_OVERHEAD, 32)),
            List.of("Place the turbines as high as you can, with open air around them (blocks nearby steal wind).",
                    "Link each turbine -> the Generating Station, then station -> the Step-Up transformer.",
                    "Run poles from the step-up to your grid. Turbines work day and night and spin faster in storms.")),
    NEIGHBORHOOD("neighborhood", "Substation and distribution poles for several houses",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.TRANSFORMER_SUBSTATION, 1), e(McItem.UTILITY_POLE, 12),
                    e(McItem.TRANSFORMER_STEP_DOWN_120, 4), e(McItem.CABLE_OVERHEAD, 64)),
            List.of("Place the Substation Transformer at the end of a 138kV transmission line (or use a "
                            + "7.2kV step-up's output directly and skip the substation).",
                    "Link substation -> first pole, then string poles along your streets (32 blocks max span).",
                    "At each house put a Step-Down (7.2kV -> 120V) and link a nearby pole -> step-down -> panel.")),
    TRANSMISSION("transmission", "Long-range 138 kV line from a power plant to a town",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.TRANSFORMER_TRANSMISSION_UP, 1),
                    e(McItem.TRANSFORMER_SUBSTATION, 1), e(McItem.UTILITY_POLE, 10), e(McItem.CABLE_HIGH_VOLTAGE, 96)),
            List.of("Link your power plant's Generating Station (generators at 230V) -> the Transmission Step-Up (230V -> 138kV).",
                    "Build tall towers up to 64 blocks apart with an insulator on top.",
                    "Link step-up -> tower -> tower ... -> Substation (138kV -> 7.2kV). The tool picks "
                            + "High-Voltage Cable automatically for 138kV.",
                    "From the substation continue with Overhead Cable as a neighbourhood line.")),
    BACKUP("backup", "Gas generator + automatic transfer switch for a house",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.GAS_GENERATOR, 1), e(McItem.TRANSFER_SWITCH, 1),
                    e(McItem.GAS_CAN, 8), e(McItem.CABLE_OVERHEAD, 8)),
            List.of("Linking tool in DISCONNECT mode: right-click the house's step-down, then its panel.",
                    "Place the Automatic Transfer Switch (a sign) next to the panel.",
                    "CONNECT mode: link step-down -> transfer switch (that is the MAIN input).",
                    "Place the Gas Generator outside and link generator -> transfer switch (the BACKUP input).",
                    "Link transfer switch -> panel.",
                    "Right-click the generator: leave it on AUTO and refuel it with Gas Cans. When utility power "
                            + "fails it starts by itself, and the switch moves the house onto it.")),
    BATTERY("battery", "Grid batteries that charge from surplus and cover shortfalls",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.GRID_BATTERY_2, 2), e(McItem.TRANSFORMER_STEP_UP, 1),
                    e(McItem.GENERATING_STATION, 1), e(McItem.CABLE_OVERHEAD, 16)),
            List.of("Place the Tier 2 batteries and a Generating Station beside them; link each battery -> station.",
                    "Link station -> Step-Up (230V -> 7.2kV) -> your 7.2kV grid.",
                    "Batteries charge from any spare generation on that grid and discharge when demand is higher.",
                    "For a single house's backup, use the battery-backup kit instead.")),
    BATTERY_BACKUP("battery-backup", "Home battery + charger + transfer switch: silent, instant backup",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.GRID_BATTERY, 1), e(McItem.BATTERY_CHARGER, 1),
                    e(McItem.TRANSFER_SWITCH, 1), e(McItem.CABLE_OVERHEAD, 8)),
            List.of("Linking tool in DISCONNECT mode: right-click the house's step-down, then its panel.",
                    "Place the Transfer Switch (a sign) by the panel. CONNECT mode: link step-down -> transfer "
                            + "switch (MAIN input), then transfer switch -> panel.",
                    "Place the Battery Charger and the Tier 1 battery (120V by default).",
                    "Link step-down -> charger, charger -> battery: the charger keeps it full from utility power.",
                    "Link battery -> transfer switch (BACKUP input). When the utility fails the switch moves the "
                            + "house onto the battery at once; when power returns the charger refills it.")),
    POWER_PLANT("power-plant", "Mixed power plant: many solar, wind, gas and battery units exporting at 138 kV",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.GENERATING_STATION, 1), e(McItem.SOLAR_PANEL_2, 8),
                    e(McItem.WIND_TURBINE_2, 4), e(McItem.GAS_GENERATOR_2, 4), e(McItem.GRID_BATTERY_2, 2),
                    e(McItem.UTILITY_POLE, 8), e(McItem.TRANSFORMER_TRANSMISSION_UP, 1), e(McItem.GAS_CAN, 64),
                    e(McItem.CABLE_HIGH_VOLTAGE, 96), e(McItem.CABLE_OVERHEAD, 48)),
            List.of("A power plant is many generators feeding one Generating Station. Place the station in the "
                    + "middle of the plant (every unit here outputs 230V by default).",
                    "Link every solar panel, turbine, gas generator and battery -> the station.",
                    "Link the station -> the Transmission Step-Up (230V -> 138kV), then string High-Voltage "
                            + "Cable on towers to a substation near your towns.",
                    "Set the gas generators to ON. The grid uses solar and wind first, gas only for the rest, "
                            + "and the batteries cover what's left - many plants can feed the same grid.",
                    "The station's screen shows the plant's total output. Refuel the gas generators with Gas Cans.")),
    COAL("coal", "Coal plant: four Tier 2 coal generators (48 kW) on a transmission line",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.COAL_GENERATOR_2, 4), e(McItem.GENERATING_STATION, 1),
                    e(McItem.TRANSFORMER_TRANSMISSION_UP, 1), v(Material.COAL_BLOCK, 32), e(McItem.CABLE_HIGH_VOLTAGE, 32),
                    e(McItem.CABLE_OVERHEAD, 16)),
            List.of("Place the coal generators around a Generating Station; link each generator -> station "
                    + "-> Transmission Step-Up (230V -> 138kV).",
                    "Right-click each generator: set it to ON and add coal (coal blocks are worth 9).",
                    "Point hoppers into the generators to feed them automatically.",
                    "They take 25 s to start. Run High-Voltage Cable from the step-up to a substation.",
                    "Need more power? Add more generators to the station.")),
    OIL("oil", "Oil (diesel) generator for large backup or peaking power",
            List.of(e(McItem.LINKING_TOOL, 1), e(McItem.OIL_GENERATOR, 1), e(McItem.GENERATING_STATION, 1),
                    e(McItem.TRANSFORMER_STEP_UP, 1), e(McItem.OIL_BARREL, 8), e(McItem.CABLE_OVERHEAD, 16)),
            List.of("Place the Oil Generator and link it -> a Generating Station -> a Step-Up (230V -> 7.2kV) "
                    + "-> your grid.",
                    "Right-click it and refuel with Oil Barrels.",
                    "Set it to ON to add 15 kW to the grid, or wire it straight to a transfer switch's backup "
                            + "input and leave it on AUTO."));

    /** One item in a kit: either an MCLectric item or a vanilla material. */
    public record Entry(McItem item, Material vanilla, int amount) { }

    private final String id;
    private final String description;
    private final List<Entry> items;
    private final List<String> steps;

    Kits(String id, String description, List<Entry> items, List<String> steps) {
        this.id = id;
        this.description = description;
        this.items = items;
        this.steps = steps;
    }

    private static Entry e(McItem item, int amount) { return new Entry(item, null, amount); }
    private static Entry v(Material m, int amount) { return new Entry(null, m, amount); }

    public String id() { return id; }
    public String description() { return description; }
    public List<Entry> items() { return items; }
    public List<String> steps() { return steps; }

    public static Optional<Kits> byId(String id) {
        if (id == null) return Optional.empty();
        String n = id.toLowerCase(Locale.ROOT);
        for (Kits k : values()) if (k.id.equals(n)) return Optional.of(k);
        return Optional.empty();
    }
}
