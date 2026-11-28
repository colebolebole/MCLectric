package dev.mclectric;

import dev.mclectric.command.McCommands;
import dev.mclectric.config.ConfigLoader;
import dev.mclectric.core.ElectricalConfig;
import dev.mclectric.core.generation.GeneratorRegistry;
import dev.mclectric.effects.FailureEffectsImpl;
import dev.mclectric.generation.EnvironmentSamplerImpl;
import dev.mclectric.gui.GuiServiceImpl;
import dev.mclectric.items.ItemServiceImpl;
import dev.mclectric.linking.LinkingToolListener;
import dev.mclectric.listener.BlockListener;
import dev.mclectric.listener.RedstoneListener;
import dev.mclectric.listener.WeatherListener;
import dev.mclectric.network.NetworkManager;
import dev.mclectric.recipes.RecipeRegistry;
import dev.mclectric.render.TurbineAnimatorImpl;
import dev.mclectric.render.WireRendererImpl;
import dev.mclectric.storage.NetworkStore;
import org.bukkit.event.Listener;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class MCLectricPlugin extends JavaPlugin {

    private final Services services = new Services();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dev.mclectric.config.ConfigMigrator.migrate(this);
        services.plugin = this;
        services.config = new ElectricalConfig();
        services.generators = new GeneratorRegistry();
        ConfigLoader.apply(getConfig(), services.config, services.generators);

        services.items = new ItemServiceImpl(services);
        services.effects = new FailureEffectsImpl(services);
        services.sampler = new EnvironmentSamplerImpl(services);
        services.network = new NetworkManager(services, new NetworkStore(getDataFolder().toPath().resolve("networks"), getLogger()));
        services.gui = new GuiServiceImpl(services);
        services.wires = new WireRendererImpl(services);
        services.turbines = new TurbineAnimatorImpl(services);

        services.network.addListener(services.wires);
        services.network.addListener(services.turbines);
        services.network.addListener(services.gui);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(services.network, this);
        register(pm, services.gui);
        register(pm, services.wires);
        register(pm, services.turbines);
        pm.registerEvents(new BlockListener(services), this);
        pm.registerEvents(new RedstoneListener(services), this);
        pm.registerEvents(new LinkingToolListener(services), this);
        pm.registerEvents(new WeatherListener(services), this);
        pm.registerEvents(new dev.mclectric.listener.FuelListener(services), this);

        if (getConfig().getBoolean("recipes.enabled", true)) new RecipeRegistry(services).registerAll();
        McCommands.register(services);

        services.network.start();
        getLogger().info("MCLectric enabled - grid simulation running.");
    }

    @Override
    public void onDisable() {
        if (services.gui != null) services.gui.closeAll();
        if (services.network != null) services.network.shutdown();
        if (services.wires != null) services.wires.shutdown();
        if (services.turbines != null) services.turbines.shutdown();
    }

    /** /mclectric reload: re-reads electrical constants and generator parameters in place. */
    public void reloadSettings() {
        reloadConfig();
        dev.mclectric.config.ConfigMigrator.migrate(this);
        ConfigLoader.apply(getConfig(), services.config, services.generators);
        services.network.markAllDirty();
    }

    public Services services() {
        return services;
    }

    private void register(PluginManager pm, Object maybeListener) {
        if (maybeListener instanceof Listener l) pm.registerEvents(l, this);
    }
}
