package dev.mclectric.config;

import dev.mclectric.core.CableType;
import dev.mclectric.core.ElectricalConfig;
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
                c.getDouble("generators.solar.peak-watts", 400),
                c.getDouble("generators.solar.rain-factor", 0.3),
                c.getDouble("generators.solar.thunder-factor", 0.15)));
        gens.register(new WindGenerator(
                c.getDouble("generators.wind.rated-watts", 2500),
                c.getDouble("generators.wind.cut-in-speed", 3),
                c.getDouble("generators.wind.rated-speed", 12),
                c.getDouble("generators.wind.cut-out-speed", 25)));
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
