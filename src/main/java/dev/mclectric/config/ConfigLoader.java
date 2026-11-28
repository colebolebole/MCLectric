package dev.mclectric.config;

import dev.mclectric.core.CableType;
import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.generation.BatteryStorage;
import dev.mclectric.core.generation.FuelGenerator;
import dev.mclectric.core.generation.GeneratorRegistry;
import dev.mclectric.core.generation.SolarGenerator;
import dev.mclectric.core.generation.WindGenerator;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Copies config.yml values into the (shared, mutable) {@link ElectricalConfig} and generator registry. */
public final class ConfigLoader {
    private ConfigLoader() { }

    public static void apply(FileConfiguration c, ElectricalConfig cfg, GeneratorRegistry gens) {
        cfg.overvoltageTolerance = c.getDouble("electrical.overvoltage-tolerance", cfg.overvoltageTolerance);
        cfg.brownoutThreshold = c.getDouble("electrical.brownout-threshold", cfg.brownoutThreshold);
        cfg.generatorVoltages = doubles(c, "electrical.generator-voltages", cfg.generatorVoltages);
        cfg.transformerVoltages = doubles(c, "electrical.transformer-voltages", cfg.transformerVoltages);
        cfg.distributionVoltages = doubles(c, "electrical.distribution-voltages", cfg.distributionVoltages);

        cfg.breakerInstantMultiple = c.getDouble("breakers.instant-trip-multiple", cfg.breakerInstantMultiple);
        cfg.breakerTripConstant = c.getDouble("breakers.thermal-trip-constant", cfg.breakerTripConstant);
        cfg.breakerCoolTime = c.getDouble("breakers.cool-time", cfg.breakerCoolTime);

        cfg.transformerEfficiency = c.getDouble("transformers.efficiency", cfg.transformerEfficiency);
        cfg.transformerDefaultKva = c.getDouble("transformers.default-kva", cfg.transformerDefaultKva);
        cfg.transformerHeatConstant = c.getDouble("transformers.overheat-constant", cfg.transformerHeatConstant);
        cfg.transformerCoolTime = c.getDouble("transformers.cool-time", cfg.transformerCoolTime);

        cfg.panelSlots = Math.max(1, Math.min(45, c.getInt("panels.circuit-slots", cfg.panelSlots)));
        cfg.lightWatts = c.getDouble("loads.lamp-watts", cfg.lightWatts);

        for (CableType t : CableType.values()) {
            ConfigurationSection sec = c.getConfigurationSection("cables." + t.name().toLowerCase(Locale.ROOT).replace('_', '-'));
            if (sec == null) continue;
            ElectricalConfig.CableSpec d = cfg.cable(t);
            cfg.cables.put(t, new ElectricalConfig.CableSpec(
                    sec.getDouble("ohms-per-block", d.ohmsPerBlock()),
                    sec.getDouble("max-span", d.maxSpan()),
                    Math.max(1, sec.getDouble("blocks-per-item", d.blocksPerItem())),
                    sec.getDouble("max-voltage", d.maxVoltage())));
        }

        gens.register(new SolarGenerator(
                tiers(c, "generators.solar", "rated-watts", 400, 1_600, 6_000),
                c.getDouble("generators.solar.rain-factor", 0.3),
                c.getDouble("generators.solar.thunder-factor", 0.15)));
        gens.register(new WindGenerator(
                tiers(c, "generators.wind", "rated-watts", 2_500, 10_000, 40_000),
                c.getDouble("generators.wind.cut-in-speed", 3),
                c.getDouble("generators.wind.rated-speed", 12),
                c.getDouble("generators.wind.cut-out-speed", 25)));

        // Fuelled generators: kWh per fuel item; per tier rated watts, tank size (items), warm-up (s).
        gens.register(fuel(c, FuelGenerator.GAS, "Gas Generator", 2.0, 0.3,
                new double[] {8_000, 8, 3}, new double[] {60_000, 64, 10}, new double[] {250_000, 256, 20}));
        gens.register(fuel(c, FuelGenerator.OIL, "Oil Generator", 8.0, 0.3,
                new double[] {15_000, 8, 5}, new double[] {100_000, 64, 15}, new double[] {400_000, 256, 30}));
        gens.register(fuel(c, FuelGenerator.COAL, "Coal Generator", 2.5, 0.4,
                new double[] {25_000, 64, 20}, new double[] {150_000, 256, 30}, new double[] {600_000, 1024, 60}));

        cfg.batteryCapacities = tiers(c, "generators.battery", "capacity-kwh", 13.5, 100, 1000);
        cfg.batteryRates = tiers(c, "generators.battery", "rate-watts", 5_000, 25_000, 250_000);
        cfg.batteryEfficiency = c.getDouble("generators.battery.efficiency", cfg.batteryEfficiency);
        gens.register(new BatteryStorage(cfg));
    }

    /** Reads {@code <base>.tier1.<key>} .. {@code tier3}, with defaults. */
    private static double[] tiers(FileConfiguration c, String base, String key, double t1, double t2, double t3) {
        return new double[] {
                c.getDouble(base + ".tier1." + key, t1),
                c.getDouble(base + ".tier2." + key, t2),
                c.getDouble(base + ".tier3." + key, t3)};
    }

    private static FuelGenerator fuel(FileConfiguration c, String id, String name, double kwhPerUnit, double idle,
                                      double[] t1, double[] t2, double[] t3) {
        String p = "generators." + id;
        double[][] defs = {t1, t2, t3};
        FuelGenerator.TierSpec[] specs = new FuelGenerator.TierSpec[3];
        for (int i = 0; i < 3; i++) {
            String t = p + ".tier" + (i + 1) + ".";
            specs[i] = new FuelGenerator.TierSpec(
                    Math.max(1, c.getDouble(t + "rated-watts", defs[i][0])),
                    Math.max(1, c.getDouble(t + "tank-size", defs[i][1])),
                    Math.max(0, c.getDouble(t + "warmup-seconds", defs[i][2])));
        }
        return new FuelGenerator(id, name,
                Math.max(0.01, c.getDouble(p + ".kwh-per-fuel", kwhPerUnit)), specs,
                Math.max(0, Math.min(1, c.getDouble(p + ".idle-burn", idle))));
    }

    private static List<Double> doubles(FileConfiguration c, String path, List<Double> def) {
        if (!c.isList(path)) return def;
        List<Double> out = new ArrayList<>();
        for (Object o : c.getList(path)) {
            if (o instanceof Number n) out.add(n.doubleValue());
        }
        return out.isEmpty() ? def : out;
    }
}
